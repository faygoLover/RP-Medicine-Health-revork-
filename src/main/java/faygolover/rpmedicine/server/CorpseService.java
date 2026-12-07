package faygolover.rpmedicine.server;

import faygolover.rpcore.api.ExaminableBody;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.capability.MedicalNbt;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.Autopsy;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.PatientTraits;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.entity.BodyStubEntity.CurioEntry;
import faygolover.rpmedicine.entity.CorpseEntity;
import faygolover.rpmedicine.entity.MedCartEntity;
import faygolover.rpmedicine.hospital.HospitalService;
import faygolover.rpmedicine.hospital.IvStandService;
import faygolover.rpmedicine.integration.CuriosCompat;
import faygolover.rpmedicine.integration.Integrations;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Трупы: тело остаётся на месте смерти игрока с его ранами и вещами ({@link CorpseEntity}), и осмотр чужих трупов
 * ({@link ExaminableBody}, RP Boss).
 * <p>
 * Вещи: в {@code LivingDeathEvent} запоминаем, что где лежало, в {@code LivingDropsEvent} (последними) забираем то, что
 * правда выпало. Что другие моды оставили игроку или убрали, в труп не попадает, поэтому удвоения нет.
 * Пока в сборке стоит мод Corpse, свои трупы не появляются: тел было бы два.
 */
public final class CorpseService {
    private CorpseService() {}

    /** Сколько чужих вещей (которых не было в ячейках) труп держит сверх инвентаря; остальное лежит рядом. */
    private static final int EXTRA = 27;

    private record Pending(ServerPlayer player, MedicalState state, Autopsy.Death death, PatientTraits traits, ItemStack[] items,
                           List<CurioEntry> curios, long hidden, @Nullable BlockPos bed, @Nullable MedCartEntity cart) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    /** Тело уже лежит (убили заглушку): смерть владельца при входе второго не оставляет. */
    private static boolean suppressed;

    public static boolean enabled() {
        return ServerConfig.CORPSES_ENABLED.get() && !Integrations.corpse();
    }

    // ------------------------------------------------------------------ смерть игрока

    /** Смерть случилась (никто не отменил). */
    static void remember(ServerPlayer sp, DamageSource src) {
        MedicalState m = Medical.state(sp);
        if (m == null || suppressed || !enabled() || sp.isSpectator()) return;
        ItemStack[] items = new ItemStack[BodyStubEntity.INV_SIZE];
        for (int i = 0; i < items.length; i++) items[i] = sp.getInventory().getItem(i).copy();
        MedicalState dead = m.copy();
        Autopsy.Death death = death(sp, dead, src);
        PENDING.put(sp.getUUID(), new Pending(sp, dead, death, Medical.traits(sp), items,
                Integrations.curios() ? CuriosCompat.entries(sp) : new ArrayList<>(), SearchService.hiddenSlots(sp),
                HospitalService.bedOf(sp), sp.getVehicle() instanceof MedCartEntity c && c.lying() ? c : null));
    }

    public static void onDeath(LivingDeathEvent e) {
        if (!e.isCanceled() && e.getEntity() instanceof ServerPlayer sp) remember(sp, e.getSource());
    }

    public static void onDrops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        Pending p = PENDING.remove(sp.getUUID());
        if (p == null) return;
        CorpseEntity c = body(p);
        List<ItemEntity> rest = new ArrayList<>();
        for (Iterator<ItemEntity> it = e.getDrops().iterator(); it.hasNext(); ) {
            ItemEntity drop = it.next();
            if (place(c, p, drop.getItem())) it.remove();
            else rest.add(drop);
        }
        // Чего не было в своих ячейках: в свободные, потом сверх инвентаря; не влезло — лежит рядом, как обычно.
        for (ItemEntity drop : rest) if (stow(c, drop.getItem())) e.getDrops().remove(drop);
        spawn(p, c);
    }

    /** Конец тика: выпадение отменил чужой мод — тело всё равно остаётся, без вещей. */
    public static void tick() {
        if (PENDING.isEmpty()) return;
        List<Pending> left = List.copyOf(PENDING.values());
        PENDING.clear();
        for (Pending p : left) if (p.player.isDeadOrDying()) spawn(p, body(p));
    }

    public static void clear() {
        PENDING.clear();
        FOREIGN.clear();
    }

    private static CorpseEntity body(Pending p) {
        CorpseEntity c = CorpseEntity.create(p.player.serverLevel());
        c.initFrom(p.player, p.traits);
        c.state().copyFrom(p.state);
        c.hiddenSlots = p.hidden;
        c.setDeath(p.death);
        return c;
    }

    private static boolean place(CorpseEntity c, Pending p, ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (int i = 0; i < p.items.length; i++) {
            if (p.items[i].isEmpty() || !ItemStack.matches(p.items[i], stack)) continue;
            c.inventory().setItem(i, stack.copy());
            p.items[i] = ItemStack.EMPTY;
            return true;
        }
        for (Iterator<CurioEntry> it = p.curios.iterator(); it.hasNext(); ) {
            CurioEntry e = it.next();
            if (!ItemStack.matches(e.stack(), stack)) continue;
            c.curios.add(new CurioEntry(e.identifier(), e.index(), stack.copy()));
            it.remove();
            return true;
        }
        return false;
    }

    private static boolean stow(CorpseEntity c, ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (int k = 0; k < 36; k++) {
            int i = (k + 9) % 36;
            if ((c.hiddenSlots & 1L << i) != 0 || !c.inventory().getItem(i).isEmpty()) continue;
            c.inventory().setItem(i, stack.copy());
            return true;
        }
        long extra = c.curios.stream().filter(e -> e.identifier().equals("extra")).count();
        if (extra >= EXTRA) return false;
        c.curios.add(new CurioEntry("extra", (int) extra, stack.copy()));
        return true;
    }

    private static void spawn(Pending p, CorpseEntity c) {
        ServerLevel level = p.player.serverLevel();
        IvStandService.detachPatient(p.player);
        level.addFreshEntity(c);
        settle(c, p.player, p.bed, p.cart);
        log(c);
    }

    /** Умер на койке или каталке — там и лежит. */
    private static void settle(CorpseEntity c, Entity was, @Nullable BlockPos bed, @Nullable MedCartEntity cart) {
        if (cart != null && !cart.isRemoved()) {
            MedCartEntity.unseat(was);
            c.startRiding(cart, true);
        } else if (bed != null) {
            HospitalService.placeOnBed(c, bed);
        }
    }

    private static void log(CorpseEntity c) {
        RpMedicine.LOGGER.info("RP Medicine: труп {} ({}) в {} {}", c.ownerName(), c.death().cause(),
                c.level().dimension().location(), c.blockPosition());
    }

    // ------------------------------------------------------------------ убили тело вышедшего

    /** Заглушку убили: на её месте труп с теми же вещами. false — трупы выключены. */
    static boolean replaceStub(BodyStubEntity stub, DamageSource src) {
        if (!enabled()) return false;
        ServerLevel level = (ServerLevel) stub.level();
        CorpseEntity c = CorpseEntity.create(level);
        c.initFrom(stub);
        c.state().copyFrom(stub.state());
        c.setDeath(death(stub, c.state(), src));
        for (int i = 0; i < BodyStubEntity.INV_SIZE; i++) c.inventory().setItem(i, stub.inventory().removeItemNoUpdate(i));
        c.curios.addAll(stub.curios);
        stub.curios.clear();
        CarryService.dropIfCarried(stub);
        IvStandService.detachPatient(stub);
        MedCartEntity cart = stub.getVehicle() instanceof MedCartEntity v ? v : null;
        level.addFreshEntity(c);
        settle(c, stub, stub.bedPos(), cart);
        log(c);
        return true;
    }

    /** Выполнить смерть, которая тела не оставляет: оно уже лежит. */
    static void withoutBody(Runnable kill) {
        suppressed = true;
        try {
            kill.run();
        } finally {
            suppressed = false;
        }
    }

    // ------------------------------------------------------------------ данные о смерти

    /** Переводит состояние в мёртвое и определяет причину. */
    private static Autopsy.Death death(Entity e, MedicalState dead, @Nullable DamageSource src) {
        String cause = Autopsy.cause(dead, hint(src), MedicalSettings.get());
        Autopsy.die(dead);
        return new Autopsy.Death(cause, RpClock.rpSeconds(e.getServer()));
    }

    private static Autopsy.Hint hint(@Nullable DamageSource src) {
        if (src == null) return Autopsy.Hint.NONE;
        if (src.is(DamageTypeTags.IS_EXPLOSION)) return Autopsy.Hint.BLAST;
        if (src.is(DamageTypeTags.IS_FIRE)) return Autopsy.Hint.FIRE;
        if (src.is(DamageTypeTags.IS_FREEZING)) return Autopsy.Hint.COLD;
        if (src.is(DamageTypeTags.IS_DROWNING) || src.is(DamageTypes.IN_WALL)) return Autopsy.Hint.ASPHYXIA;
        return src.is(DamageTypes.STARVE) ? Autopsy.Hint.HUNGER : Autopsy.Hint.NONE;
    }

    /** Запись о смерти или null — это не труп. Сервер. */
    @Nullable
    public static Autopsy.Death deathOf(@Nullable Entity e) {
        if (e instanceof CorpseEntity c) return c.death();
        Foreign f = foreign(e);
        return f != null ? f.death : null;
    }

    /** Труп ли это: свой или чужой, который можно осмотреть. Клиент и сервер. */
    public static boolean isCorpse(@Nullable Entity e) {
        return e instanceof CorpseEntity || e instanceof ExaminableBody b && b.canExamine();
    }

    /** Собственный труп игрока (чтобы не разбирать самого себя на органы и кровь). */
    public static boolean isOwnCorpse(ServerPlayer actor, @Nullable Entity e) {
        return e instanceof CorpseEntity c && actor.getUUID().equals(c.ownerId());
    }

    /** Сколько RP-часов прошло со смерти. */
    static double hoursSince(Entity e, Autopsy.Death d) {
        return Math.max(0, RpClock.rpSeconds(e.getServer()) - d.at()) / 3600;
    }

    /** Имя в осмотре и обыске: лица не узнать — «неизвестный», ведущий видит настоящее. */
    static Component name(Entity e, boolean gm) {
        MedicalState m = isCorpse(e) ? Medical.state(e) : null;
        if (m == null || !Autopsy.faceless(m)) return e.getDisplayName();
        if (!gm) return Component.translatable("rpmedicine.panel.unknown");
        return e instanceof CorpseEntity c ? Component.literal(c.ownerName()) : e.getDisplayName();
    }

    // ------------------------------------------------------------------ чужие трупы (RP Boss)

    private static final int FORMAT = 1;

    private record Foreign(CompoundTag tag, MedicalState state, Autopsy.Death death) {}

    /** Разобранные снимки: тело хранит NBT, разбирать его на каждый взгляд незачем. */
    private static final Map<Entity, Foreign> FOREIGN = new WeakHashMap<>();

    /** Снимок живого игрока как трупа ({@code BodyProvider.corpseSnapshot}); сам игрок не меняется. */
    @Nullable
    public static CompoundTag snapshot(ServerPlayer sp, @Nullable DamageSource src) {
        MedicalState m = Medical.state(sp);
        if (m == null) return null;
        MedicalState dead = m.copy();
        return write(dead, death(sp, dead, src));
    }

    private static CompoundTag write(MedicalState m, Autopsy.Death d) {
        CompoundTag t = new CompoundTag();
        t.putString("body", RpMedicine.MODID);
        t.putInt("corpse_fmt", FORMAT);
        t.put("state", MedicalNbt.write(m));
        t.putString("cause", d.cause());
        t.putDouble("at", d.at());
        return t;
    }

    @Nullable
    private static Foreign foreign(@Nullable Entity e) {
        if (!(e instanceof ExaminableBody b) || e.level().isClientSide || !b.canExamine()) return null;
        CompoundTag t = b.bodySnapshot();
        if (t == null || !RpMedicine.MODID.equals(t.getString("body")) || t.getInt("corpse_fmt") != FORMAT) return null;
        Foreign f = FOREIGN.get(e);
        if (f == null || f.tag != t) {
            MedicalState m = new MedicalState(MedicalSettings.get());
            MedicalNbt.read(m, t.getCompound("state"), MedicalSettings.get());
            f = new Foreign(t, m, new Autopsy.Death(t.getString("cause"), t.getDouble("at")));
            FOREIGN.put(e, f);
        }
        return f;
    }

    @Nullable
    static MedicalState foreignState(Entity e) {
        Foreign f = foreign(e);
        return f != null ? f.state : null;
    }

    /** Состояние чужого трупа изменилось: вернуть снимок сущности, она его сохранит. */
    static void foreignChanged(Entity e) {
        Foreign f = foreign(e);
        if (f == null) return;
        CompoundTag t = write(f.state, f.death);
        FOREIGN.put(e, new Foreign(t, f.state, f.death));
        ((ExaminableBody) e).setBodySnapshot(t);
    }

    // ------------------------------------------------------------------ ведущий

    /** Кнопка «Убрать тело»: ведущему в творческом, только свои трупы (у RP Boss своя кнопка). */
    static boolean canRemove(ServerPlayer sp, Entity e) {
        return e instanceof CorpseEntity && sp.hasPermissions(2) && sp.isCreative();
    }

    /** Убрать свои трупы вокруг точки; возвращает, сколько. */
    public static int removeAround(ServerLevel level, AABB box) {
        List<CorpseEntity> list = level.getEntitiesOfClass(CorpseEntity.class, box);
        list.forEach(CorpseService::remove);
        return list.size();
    }

    static void remove(CorpseEntity c) {
        CarryService.dropIfCarried(c);
        c.removeByGm();
    }
}
