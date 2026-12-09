package faygolover.rpmedicine.gametest;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.data.ArmorRules;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.server.HitResolver;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.function.Consumer;

import static faygolover.rpmedicine.gametest.MedicalGameTests.*;

/**
 * Попадания и броня: износ по зонам, одежда, бегущая цель, а с настоящими TaCZ и Zero Contact — патроны, хедшот, граната.
 * Моды кладёт в {@code libs/guns} скрипт {@code scripts/gun_libs.py}; без них оружейные проверки проходят пустыми.
 */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class HitGameTests {
    private HitGameTests() {}

    static void quit(GameTestHelper h, ServerPlayer... players) {
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
    }

    /** Изношенная грудь не делает дырявым живот; общий износ старого предмета — начало для каждой зоны. */
    @GameTest(template = T, batch = "hits")
    public static void armorWearsByZone(GameTestHelper h) {
        ServerPlayer p = player(h, 2.5, 2.5);
        var spec = new ArmorRules.Spec(6, 0.35f, 0.9f, 0.4f, true, 10, Set.of(BodyPart.CHEST, BodyPart.ABDOMEN));
        ItemStack vest = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorRules.addZoneWear(p, vest, spec, BodyPart.CHEST, 10);
        h.assertTrue(ArmorRules.durabilityRatio(vest, spec, BodyPart.CHEST) == 0, "грудь разбита");
        h.assertTrue(ArmorRules.durabilityRatio(vest, spec, BodyPart.ABDOMEN) == 1, "живот цел, а не "
                + ArmorRules.durabilityRatio(vest, spec, BodyPart.ABDOMEN));
        ItemStack old = new ItemStack(Items.IRON_CHESTPLATE);
        old.getOrCreateTag().putInt(ArmorRules.LEGACY_WEAR_TAG, 4);
        ArmorRules.addZoneWear(p, old, spec, BodyPart.CHEST, 2);
        h.assertTrue(ArmorRules.zoneWear(old, BodyPart.CHEST) == 6 && ArmorRules.zoneWear(old, BodyPart.ABDOMEN) == 4, "старый износ");
        quit(h, p);
        h.succeed();
    }

    /** Одежда без очков брони закрывает от облака весь свой слот. */
    @GameTest(template = T, batch = "hits")
    public static void clothesCoverSkin(GameTestHelper h) {
        ServerPlayer p = player(h, 2.5, 2.5);
        h.assertTrue(HitResolver.exposedParts(p).size() == BodyPart.VALUES.length, "голый открыт весь");
        // Тыква — не броня, очков защиты у неё нет, как у маски или куртки из модов одежды.
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        Set<BodyPart> open = HitResolver.exposedParts(p);
        h.assertFalse(open.contains(BodyPart.HEAD) || open.contains(BodyPart.CHEST) || open.contains(BodyPart.LEFT_HAND), "одетое закрыто: " + open);
        h.assertTrue(open.contains(BodyPart.LEFT_THIGH) && open.contains(BodyPart.RIGHT_FOOT), "ноги открыты: " + open);
        quit(h, p);
        h.succeed();
    }

    /** Бегущий поперёк: игрок попадает туда, где его видел, моб — туда, где цель на сервере. */
    @GameTest(template = T, batch = "hits_run", timeoutTicks = 60)
    public static void runnerHitWhereSeen(GameTestHelper h) {
        ServerPlayer target = player(h, 1.0, 2.5);
        ServerPlayer shooter = player(h, 2.5, 0.5);
        var zombie = h.spawn(EntityType.ZOMBIE, new net.minecraft.core.BlockPos(4, 1, 4));
        zombie.setNoAi(true);
        Vec3 start = target.position();
        double step = 0.281;
        for (int i = 1; i <= 14; i++) {
            int n = i;
            h.runAfterDelay(i, () -> {
                // Проверочный сервер гонит тики без пауз, а история поз идёт по настоящим часам.
                pause(50);
                target.setPos(start.x + step * n, start.y, start.z);
            });
        }
        h.runAfterDelay(15, () -> {
            pause(50);
            Vec3 now = target.position();
            Vec3 seen = now.subtract(step * 3, 0, 0);
            h.assertTrue(hit(target, shooter, seen), "игрок не попал в бегущего там, где его видел");
            h.assertFalse(hit(target, shooter, now.add(step * 2, 0, 0)), "попал перед бегущим");
            h.assertTrue(hit(target, zombie, now), "моб не попал в цель на её месте");
            h.assertFalse(hit(target, zombie, now.subtract(step * 4, 0, 0)), "моб попал в прошлое");
            zombie.discard();
            quit(h, target, shooter);
            h.succeed();
        });
    }

    private static boolean hit(ServerPlayer target, net.minecraft.world.entity.Entity shooter, Vec3 feet) {
        Vec3 chest = feet.add(0, 1.2, 0);
        return HitResolver.traceAsSeen(target, shooter, chest.add(0, 0, -5), chest.add(0, 0, 5), HitResolver.marginBlocks()).hit() != null;
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void withGuns(GameTestHelper h, Consumer<GameTestHelper> test) {
        if (Integrations.tacz() && Integrations.zeroContact()) test.accept(h);
        else h.succeed();
    }

    @GameTest(template = T, batch = "guns_ammo", timeoutTicks = 100)
    public static void gunAmmoVariants(GameTestHelper h) {
        withGuns(h, x -> GunStand.ammoVariants(x));
    }

    @GameTest(template = T, batch = "guns_head", timeoutTicks = 200)
    public static void gunHeadshot(GameTestHelper h) {
        withGuns(h, x -> GunStand.headshot(x));
    }

    @GameTest(template = T, batch = "guns_grenade", timeoutTicks = 200)
    public static void gunGrenade(GameTestHelper h) {
        withGuns(h, x -> GunStand.grenade(x));
    }
}
