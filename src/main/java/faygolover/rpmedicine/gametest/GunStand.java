package faygolover.rpmedicine.gametest;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.resource.modifier.AttachmentPropertyManager;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.WoundType;
import faygolover.rpmedicine.integration.zc.ZcCompat;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;
import net.zerocontact.api.armor.HelmetInfoProvider;
import net.zerocontact.api.armor.ICombatArmorItem;
import net.zerocontact.caliber.AmmoInjector;
import net.zerocontact.caliber.CaliberHelper;
import net.zerocontact.caliber.registry.CaliberRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static faygolover.rpmedicine.gametest.MedicalGameTests.*;

/** Выстрелы из настоящих ружей TaCZ патронами Zero Contact. Загружается, только когда оба мода стоят. */
final class GunStand {
    private GunStand() {}

    private static void give(ServerPlayer p, String gun, String variant, FireMode mode) {
        ItemStack stack = GunItemBuilder.create().setId(new ResourceLocation(gun)).setCount(1).setAmmoCount(5).setAmmoInBarrel(true)
                .setFireMode(mode).build();
        AmmoInjector.setAmmoVariantInGun(stack, variant);
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        IGunOperator.fromLivingEntity(p).draw(p::getMainHandItem);
        AttachmentPropertyManager.postChangeEvent(p, stack);
    }

    private static List<EntityKineticBullet> fire(ServerPlayer p, Vec3 at) {
        Vec3 d = at.subtract(p.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        ItemStack stack = p.getMainHandItem();
        ((AbstractGunItem) stack.getItem()).shoot(IGunOperator.fromLivingEntity(p).getDataHolder(), stack, () -> pitch, () -> yaw, p);
        List<EntityKineticBullet> out = new ArrayList<>(p.level().getEntitiesOfClass(EntityKineticBullet.class,
                new AABB(p.position(), p.position()).inflate(4)));
        out.removeIf(b -> b.getOwner() != p);
        return out;
    }

    /** Класс и число дробин — от варианта в ружье, полный урон выстрела от числа дробин не зависит. */
    static void ammoVariants(GameTestHelper h) {
        ServerPlayer p = player(h, 2.5, 2.5);
        h.runAfterDelay(5, () -> {
            for (String[] c : new String[][]{
                    {"tacz:m1014", "tacz:ammo"}, {"tacz:m1014", "zerocontact:12g_ap"}, {"tacz:m1014", "zerocontact:12g_flechette"},
                    {"tacz:glock_17", "tacz:ammo"}, {"tacz:glock_17", "zerocontact:9x19ap"}, {"tacz:glock_17", "zerocontact:9x19rip"}}) {
                give(p, c[0], c[1], FireMode.SEMI);
                List<EntityKineticBullet> shot = fire(p, p.getEyePosition().add(0, 20, 0.1));
                h.assertTrue(!shot.isEmpty(), c[0] + " " + c[1] + ": нет пуль");
                ZcCompat.CaliberData got = ZcCompat.caliberInfo(shot.get(0), 1);
                String id = shot.get(0).getAmmoId().toString();
                CaliberHelper.Caliber want = CaliberRegistry.get(id, c[1]).orElseThrow(() -> new IllegalStateException("нет патрона " + id + " " + c[1]));
                double total = shot.stream().mapToDouble(b -> b.getDamage(b.position())).sum();
                RpMedicine.LOGGER.info("стенд: {} {}: пуль {}, класс {}, плоть x{}, урон выстрела {}", c[0], c[1], shot.size(),
                        got.penetrationClass(), got.fleshFactor(), total);
                h.assertTrue(got.penetrationClass() == want.penetrationClass(), c[1] + ": класс " + got.penetrationClass() + ", надо " + want.penetrationClass());
                h.assertTrue(got.pellets() == shot.size(), c[1] + ": дробин " + got.pellets() + ", вылетело " + shot.size());
                double one = shot.get(0).getDamage(shot.get(0).position());
                h.assertTrue(Math.abs(one * got.pellets() - total) < 0.01, c[1] + ": урон выстрела " + one * got.pellets() + " и " + total);
                h.assertTrue(!c[1].equals("tacz:ammo") || got.fleshFactor() == 1.0, "обычный патрон не меняет силу: " + got.fleshFactor());
                shot.forEach(EntityKineticBullet::discard);
            }
            HitGameTests.quit(h, p);
            h.succeed();
        });
    }

    private static double severity(MedicalState m, BodyPart part) {
        return m.part(part).totalSeverity();
    }

    /** Выстрел в голову: отметка хедшота стрелку всегда, множитель ствола — только по ключу конфига; шлем изнашивается один раз. */
    static void headshot(GameTestHelper h) {
        noDeath(true);
        // У проверочного сервера PvP выключен, пули игроков не ранили бы игроков.
        h.getLevel().getServer().setPvpAllowed(true);
        ServerPlayer shooter = player(h, 2.5, 0.5);
        ServerPlayer target = player(h, 2.5, 4.5);
        List<Boolean> marks = new ArrayList<>();
        Consumer<EntityHurtByGunEvent.Post> listen = e -> {
            if (e.getHurtEntity() == target) marks.add(e.isHeadShot());
        };
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, EntityHurtByGunEvent.Post.class, listen);
        give(shooter, "tacz:glock_17", "tacz:ammo", FireMode.SEMI);
        // Цель стоит дольше всей истории поз: проверочный сервер гонит тики быстрее часов.
        h.runAfterDelay(40, () -> fire(shooter, target.position().add(0, 1.2, 0)));
        h.runAfterDelay(60, () -> {
            h.assertTrue(severity(state(target), BodyPart.CHEST) > 0 && severity(state(target), BodyPart.HEAD) == 0, "пуля в груди");
            h.assertTrue(marks.equals(List.of(false)), "отметки после груди: " + marks);
            fire(shooter, target.position().add(0, 1.64, 0));
        });
        h.runAfterDelay(80, () -> {
            double chest = severity(state(target), BodyPart.CHEST), head = severity(state(target), BodyPart.HEAD);
            RpMedicine.LOGGER.info("стенд: glock_17 грудь {}, голова {}", chest, head);
            h.assertTrue(Math.abs(head / chest - 1) < 0.01, "по умолчанию голова без множителя, а вышло " + head / chest);
            h.assertTrue(marks.equals(List.of(false, true)), "отметка хедшота есть и без множителя: " + marks);
            state(target).part(BodyPart.HEAD).wounds.clear();
            ServerConfig.HEADSHOT_MULTIPLIER_ENABLED.set(true);
            fire(shooter, target.position().add(0, 1.64, 0));
        });
        h.runAfterDelay(100, () -> {
            ServerConfig.HEADSHOT_MULTIPLIER_ENABLED.set(false);
            double ratio = severity(state(target), BodyPart.HEAD) / severity(state(target), BodyPart.CHEST);
            RpMedicine.LOGGER.info("стенд: glock_17 с множителем: голова к груди {}", ratio);
            h.assertTrue(Math.abs(ratio - 1.5) < 0.01, "множитель хедшота Glock 17 — 1,5, а вышло " + ratio);
            state(target).part(BodyPart.HEAD).wounds.clear();
            target.setItemSlot(EquipmentSlot.HEAD, helmet());
            fire(shooter, target.position().add(0, 1.64, 0));
        });
        h.runAfterDelay(120, () -> {
            MinecraftForge.EVENT_BUS.unregister(listen);
            ItemStack worn = target.getItemBySlot(EquipmentSlot.HEAD);
            double chest = severity(state(target), BodyPart.CHEST), head = severity(state(target), BodyPart.HEAD);
            RpMedicine.LOGGER.info("стенд: glock_17 в {}: износ {}, голова {}", worn, worn.getDamageValue(), head);
            h.assertTrue(worn.getDamageValue() == 1, "шлем изношен один раз, а не на " + worn.getDamageValue());
            h.assertTrue(head <= chest + 0.01, "в шлеме не хуже, чем без него: " + head);
            h.assertTrue(marks.equals(List.of(false, true, true, true)), "отметки: " + marks);
            HitGameTests.quit(h, shooter, target);
            h.succeed();
        });
    }

    private static ItemStack helmet() {
        for (Item i : ForgeRegistries.ITEMS) {
            if (i instanceof HelmetInfoProvider && i instanceof ICombatArmorItem a && a.getAbsorb() > 0 && i.getMaxDamage() > 1) return new ItemStack(i);
        }
        throw new IllegalStateException("нет шлемов Zero Contact");
    }

    /** Граната в тело: кроме удара самой гранаты есть раны от взрыва в нескольких частях. */
    static void grenade(GameTestHelper h) {
        noDeath(true);
        // У проверочного сервера PvP выключен, пули игроков не ранили бы игроков.
        h.getLevel().getServer().setPvpAllowed(true);
        ServerPlayer shooter = player(h, 2.5, 0.5);
        ServerPlayer target = player(h, 2.5, 4.5);
        give(shooter, "tacz:m320", "tacz:ammo", FireMode.SEMI);
        h.runAfterDelay(40, () -> fire(shooter, target.position().add(0, 1.2, 0)));
        h.runAfterDelay(70, () -> {
            MedicalState m = state(target);
            StringBuilder b = new StringBuilder();
            int hurt = 0;
            for (BodyPart part : BodyPart.VALUES) {
                if (severity(m, part) <= 0) continue;
                hurt++;
                b.append(part.id).append(' ').append(m.part(part).wounds.stream().map(w -> w.type + ":" + Math.round(w.severity)).toList()).append("; ");
            }
            RpMedicine.LOGGER.info("стенд: m320 {}", b);
            h.assertTrue(m.part(BodyPart.CHEST).wounds.stream().anyMatch(w -> w.type == WoundType.GUNSHOT), "нет раны от самой гранаты: " + b);
            h.assertTrue(hurt >= 2, "взрыв задел частей: " + hurt + " (" + b + ")");
            HitGameTests.quit(h, shooter, target);
            h.succeed();
        });
    }
}
