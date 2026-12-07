package faygolover.rpmedicine.server;

import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.RpIds;
import faygolover.rpcore.api.event.RpMoodEvent;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.Autopsy;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.entity.CorpseEntity;
import faygolover.rpmedicine.item.OrganItem;
import faygolover.rpmedicine.integration.CoreCompat;
import faygolover.rpmedicine.item.Perishable;
import faygolover.rpmedicine.item.ProstheticItem;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * Подвес трупа игрока на крюк Butchery ({@code butchery:hook}) и грубая поэтапная разделка ножом и тесаком.
 * Дроп учитывает реальное состояние тела: уже извлечённые органы и отпиленные конечности не выпадают,
 * а испорченные / несвежие части получают отметку {@link Perishable#SPOILED} для RP Culinary.
 */
public final class ButcherService {
    private ButcherService() {}

    private static final ResourceLocation HOOK_ID = new ResourceLocation("butchery", "hook");
    private static final TagKey<Item> KNIFE = ItemTags.create(new ResourceLocation("forge", "skinning_knives"));
    private static final TagKey<Item> C_KNIFE = ItemTags.create(new ResourceLocation("c", "skinning_knives"));
    private static final TagKey<Item> CLEAVER = ItemTags.create(new ResourceLocation("forge", "cleaver"));
    private static final TagKey<Item> C_CLEAVER = ItemTags.create(new ResourceLocation("c", "cleaver"));

    public static boolean isHook(BlockState state) {
        return HOOK_ID.equals(ForgeRegistries.BLOCKS.getKey(state.getBlock()));
    }

    public static boolean isKnife(ItemStack st) {
        return !st.isEmpty() && (st.is(KNIFE) || st.is(C_KNIFE));
    }

    public static boolean isCleaver(ItemStack st) {
        return !st.isEmpty() && (st.is(CLEAVER) || st.is(C_CLEAVER));
    }

    /** Повесить переносимый труп на крюк Butchery. Возвращает true, если действие обработано. */
    public static boolean hang(ServerPlayer carrier, BlockPos hookPos) {
        var carried = CarryService.carried(carrier);
        if (!(carried instanceof CorpseEntity corpse)) return false;
        ServerLevel level = carrier.serverLevel();
        if (!isHook(level.getBlockState(hookPos))) return false;
        if (carrier.distanceToSqr(hookPos.getX() + 0.5, hookPos.getY() + 0.5, hookPos.getZ() + 0.5) > 16.0) return false;
        List<CorpseEntity> occupied = level.getEntitiesOfClass(CorpseEntity.class,
                new AABB(hookPos).inflate(0.5, 1.8, 0.5), c -> hookPos.equals(c.hookPos()));
        if (!occupied.isEmpty()) {
            carrier.displayClientMessage(Component.translatable("rpmedicine.refuse.hook_busy").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        CarryService.dropCarried(carrier);
        corpse.setHookPos(hookPos);
        level.playSound(null, hookPos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8f, 0.9f);
        carrier.displayClientMessage(Component.translatable("rpmedicine.msg.corpse_hung"), true);
        return true;
    }

    /** Сколько секунд идёт каждая стадия: кровь, конечности, органы, мясо. */
    private static final int[] SECONDS = {5, 10, 8, 12};

    /** ПКМ ножом или тесаком по трупу: 4 стадии разделки на крюке (кровь → конечности → органы → мясо), каждая с прогрессом. */
    public static void onInteract(ServerPlayer actor, CorpseEntity corpse, ItemStack tool) {
        // Зажатая ПКМ повторяется каждые 4 тика — идущую разделку не перезапускаем.
        if (ActionManager.current(actor) instanceof ButcherAction cur && cur.corpse == corpse) return;
        String refuse = TreatmentService.actorRefusal(actor, corpse);
        if (refuse != null) {
            actor.displayClientMessage(Component.translatable(refuse).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!corpse.isHanging()) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.butcher_need_hook").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!ServerConfig.CORPSE_SELF_HARVEST.get() && CorpseService.isOwnCorpse(actor, corpse) && !actor.isCreative()) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.own_corpse").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        double hours = CorpseService.hoursSince(corpse, corpse.death());
        if (hours >= 72.0) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.corpse_too_old").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        int stage = corpse.butcherStage();
        boolean wantKnife = stage == 0 || stage == 2;
        if (wantKnife && !isKnife(tool)) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.butcher_need_knife").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!wantKnife && !isCleaver(tool)) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.butcher_need_cleaver").withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        double factor = CoreCompat.workFactor(actor, MedicalSettings.get());
        ActionManager.start(new ButcherAction(actor, corpse, tool.copy(), (int) Math.round(SECONDS[Math.min(stage, 3)] * 20 * factor)));
    }

    private static final class ButcherAction extends ActionManager.TimedAction {
        private final CorpseEntity corpse;
        private final ItemStack tool;
        private final int stage;

        ButcherAction(ServerPlayer actor, CorpseEntity corpse, ItemStack tool, int ticks) {
            super(actor, ticks);
            this.corpse = corpse;
            this.tool = tool;
            this.stage = corpse.butcherStage();
        }

        @Override
        public String label() {
            return "rpmedicine.progress.butcher";
        }

        @Override
        public ItemStack icon() {
            return tool;
        }

        @Override
        public LivingEntity patient() {
            return corpse;
        }

        @Override
        public String checkContinue() {
            // Тело сняли с крюка или эту стадию закончил другой.
            if (corpse.isRemoved() || !corpse.isHanging() || corpse.butcherStage() != stage) return "rpmedicine.action.interrupted";
            if (!ItemStack.isSameItem(actor.getMainHandItem(), tool)) return "rpmedicine.action.item_changed";
            return TreatmentService.actorRefusal(actor, corpse);
        }

        @Override
        public void complete() {
            ButcherService.finishStage(actor, corpse, stage, actor.getMainHandItem());
        }
    }

    /** Итог стадии без проверок (их делает {@link ButcherAction}); открыт для GameTest. */
    public static void finishStage(ServerPlayer actor, CorpseEntity corpse, int stage, ItemStack tool) {
        ServerLevel level = (ServerLevel) corpse.level();
        MedicalState m = corpse.state();
        double hours = CorpseService.hoursSince(corpse, corpse.death());
        boolean spoiled = hours > 24.0 || m.sepsis >= 50 || m.cyanideSeconds >= 0 || m.doomSeconds >= 0;

        // Вещи и броню вытряхиваем на каждой стадии: между ними в тело могли что-то положить.
        dropEquipment(corpse);

        switch (stage) {
            case 0 -> {
                // Спуск крови: лужа на полу, если кровь ещё осталась.
                if (m.bloodVolume > 300 && RpCoreAPI.stainsAvailable()) {
                    for (int i = 0; i < 3; i++) {
                        RpCoreAPI.stain(level, corpse.getX() + (level.random.nextDouble() - 0.5) * 0.6,
                                corpse.getY() + 0.2, corpse.getZ() + (level.random.nextDouble() - 0.5) * 0.6,
                                RpIds.STAIN_BLOOD, 0.9f, 0.45f);
                    }
                }
                m.bloodVolume = Math.min(m.bloodVolume, 200);
                corpse.setButcherStage(1);
                corpse.markChanged();
                level.playSound(null, corpse.blockPosition(), ModSounds.SURGERY_CUT.get(), SoundSource.PLAYERS, 0.8f, 0.9f);
                actor.displayClientMessage(Component.translatable("rpmedicine.msg.butcher_bled"), true);
            }
            case 1 -> {
                // Отделение конечностей: падают только реально оставшиеся на теле + снятые протезы.
                boolean limbSpoiled = Autopsy.limbSpoiled(m, hours);
                for (BodyPart root : new BodyPart[]{BodyPart.RIGHT_UPPER_ARM, BodyPart.LEFT_UPPER_ARM, BodyPart.RIGHT_THIGH, BodyPart.LEFT_THIGH}) {
                    // Протез — первым: removePart стирает всё, что дальше по конечности.
                    for (BodyPart p : root.limb())
                        for (ItemStack st : ProstheticItem.takeOff(m.part(p))) dropStack(corpse, st);
                    if (m.part(root).missing) continue;
                    LimbDrops.drop(corpse, Limbs.cut(m, root), limbSpoiled);
                    Limbs.removePart(m, root);
                }
                corpse.setButcherStage(2);
                corpse.markChanged();
                level.playSound(null, corpse.blockPosition(), ModSounds.BONE_SAW.get(), SoundSource.PLAYERS, 0.9f, 0.85f);
                actor.displayClientMessage(Component.translatable("rpmedicine.msg.butcher_limbs"), true);
            }
            case 2 -> {
                // Грубое потрошение: выпадают только оставшиеся органы (rpmedicine:organ для мясорубки RP Culinary;
                // damage = 100 — пересадить нельзя, Spoiled — только если сам труп несвежий / с сепсисом / ядом).
                long now = RpClock.now(level);
                String donor = corpse.ownerName();
                for (Organ o : Organ.VALUES) {
                    if (!m.hasOrgan(o)) continue;
                    ItemStack st = OrganItem.create(ModItems.ORGAN.get(), o, 100, m.bloodType, donor, now);
                    if (spoiled) Perishable.spoil(st);
                    dropStack(corpse, st);
                    m.organsMissing |= o.bit();
                }
                corpse.setButcherStage(3);
                corpse.markChanged();
                level.playSound(null, corpse.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.8f, 0.8f);
                actor.displayClientMessage(Component.translatable("rpmedicine.msg.butcher_organs"), true);
            }
            default -> {
                // Разделка туловища: стейки человечины RP Culinary (butchery:raw_villager_steak с меткой human)
                // и потери в обрезки по навыку «Кулинария» (порог 7, как в carcasses.json RP Culinary).
                int total = Math.max(3, Math.min(8, (int) Math.round(m.weightKg / 14.0)));
                int skill = RpCoreAPI.skill(actor, RpIds.COOKING).orElse(7);
                int behind = 7 - skill;
                double loss = behind >= 2 ? 0.6 : behind == 1 ? 0.3 : behind == 0 ? 0.1 : 0;
                int scraps = (int) Math.round(total * loss);
                int steaks = Math.max(1, total - scraps);
                Item steakItem = ForgeRegistries.ITEMS.getValue(new ResourceLocation("butchery", "raw_villager_steak"));
                if (steakItem == null || steakItem == Items.AIR) steakItem = Items.ROTTEN_FLESH;
                ItemStack meat = tagHuman(new ItemStack(steakItem, steaks), spoiled);
                dropStack(corpse, meat);
                if (scraps > 0) {
                    Item scrapItem = ForgeRegistries.ITEMS.getValue(new ResourceLocation("butchery", "meat_scraps"));
                    if (scrapItem != null && scrapItem != Items.AIR)
                        dropStack(corpse, tagHuman(new ItemStack(scrapItem, scraps), spoiled));
                }
                dropStack(corpse, new ItemStack(Items.BONE, 3));
                RpCoreAPI.grantXp(actor, RpIds.COOKING, 12);
                level.playSound(null, corpse.blockPosition(), SoundEvents.AXE_STRIP, SoundSource.PLAYERS, 0.9f, 0.8f);
                actor.displayClientMessage(Component.translatable("rpmedicine.msg.butcher_done"), true);
                MinecraftForge.EVENT_BUS.post(new RpMoodEvent(actor, RpMoodEvent.Kind.NIGHTMARE, 1.0));
                corpse.discard();
            }
        }
        if (!actor.isCreative()) tool.hurtAndBreak(1, actor, p -> p.broadcastBreakEvent(InteractionHand.MAIN_HAND));
    }

    private static void dropEquipment(CorpseEntity corpse) {
        Containers.dropContents(corpse.level(), corpse, corpse.inventory());
        // Ячейки не удаляем, а пустеют: тело в это время может обыскивать другой игрок.
        for (int i = 0; i < corpse.curios.size(); i++) {
            BodyStubEntity.CurioEntry c = corpse.curios.get(i);
            dropStack(corpse, c.stack());
            corpse.curios.set(i, new BodyStubEntity.CurioEntry(c.identifier(), c.index(), ItemStack.EMPTY));
            if (corpse.curiosView != null && i < corpse.curiosView.getSlots()) corpse.curiosView.setStackInSlot(i, ItemStack.EMPTY);
        }
    }

    /** Пометить мясо форматом RP Culinary ({@code rpculinary:meat = {human: 1}}, {@code rpculinary:look = "human"}). */
    private static ItemStack tagHuman(ItemStack st, boolean spoiled) {
        CompoundTag t = st.getOrCreateTag();
        CompoundTag meat = new CompoundTag();
        meat.putInt("human", 1);
        t.put("rpculinary:meat", meat);
        t.putString("rpculinary:look", "human");
        if (spoiled) t.putBoolean(Perishable.SPOILED, true);
        return st;
    }

    private static void dropStack(CorpseEntity corpse, ItemStack st) {
        if (st.isEmpty()) return;
        ItemEntity e = new ItemEntity(corpse.level(), corpse.getX(), corpse.getY() + 0.5, corpse.getZ(), st);
        e.setDefaultPickUpDelay();
        corpse.level().addFreshEntity(e);
    }
}
