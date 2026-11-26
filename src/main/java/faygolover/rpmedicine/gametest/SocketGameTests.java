package faygolover.rpmedicine.gametest;

import faygolover.rpcore.api.BodyRulesProvider;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.event.RpDeathEvent;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Chance;
import faygolover.rpmedicine.core.InjuryProfile;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.WoundType;
import faygolover.rpmedicine.data.DamageRules;
import faygolover.rpmedicine.integration.CoreBody;
import faygolover.rpmedicine.server.BloodStains;
import faygolover.rpmedicine.server.DamageHandler;
import faygolover.rpmedicine.server.DownedService;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.function.Consumer;

import static faygolover.rpmedicine.gametest.MedicalGameTests.*;

/**
 * Розетки RP Core 0.17 со стороны Medicine (запросы 4 и 7 от 26.11): правила тела и живучесть от других модов,
 * подмена смерти, снимок медсостояния, пятна без поставщика, правило пневматики. Своя пачка: регистрирует поставщиков.
 */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class SocketGameTests {
    private SocketGameTests() {}

    /** Правила тела: запрет перелома и живучесть ×2 от поставщика — перелома нет, рана вдвое легче. */
    @GameTest(template = T, batch = "sockets", timeoutTicks = 60)
    public static void bodyRulesForbidAndToughness(GameTestHelper h) {
        noErrors();
        ServerPlayer a = player(h, 1.5, 1.5);
        ServerPlayer b = player(h, 3.5, 3.5);
        ResourceLocation id = new ResourceLocation(RpMedicine.MODID, "test_rules");
        RpCoreAPI.registerBodyRules(id, new BodyRulesProvider() {
            @Override
            public boolean forbids(Player player, String rule) {
                return player == b && rule.equals("fracture");
            }

            @Override
            public double toughness(Player player) {
                return player == b ? 2.0 : 1.0;
            }
        });
        try {
            InjuryProfile club = new InjuryProfile("test/club", WoundType.BRUISE, InjuryProfile.Location.HIT_POINT);
            club.fracture = new Chance(0, 0, 1.0);
            DamageHandler.applyInjury(a, state(a), club, 12, BodyPart.LEFT_ARM, 0, null);
            DamageHandler.applyInjury(b, state(b), club, 12, BodyPart.LEFT_ARM, 0, null);
            h.assertTrue(state(a).part(BodyPart.LEFT_ARM).hasFracture(), "без правил — перелом");
            h.assertFalse(state(b).part(BodyPart.LEFT_ARM).hasFracture(), "перелом запрещён");
            double sa = severity(state(a), BodyPart.LEFT_ARM), sb = severity(state(b), BodyPart.LEFT_ARM);
            h.assertTrue(Math.abs(sb - sa / 2) < 1e-6, "живучесть ×2: " + sa + " / " + sb);
        } finally {
            RpCoreAPI.registerBodyRules(id, null);
        }
        remove(h, a, b);
        h.succeed();
    }

    /** RpDeathEvent: слушатель отменил — смерти нет, игрок на ногах. */
    @GameTest(template = T, batch = "sockets", timeoutTicks = 60)
    public static void deathEventCanBeCancelled(GameTestHelper h) {
        noErrors();
        ServerPlayer p = player(h, 2.5, 2.5);
        int[] seen = {0};
        Consumer<RpDeathEvent> l = e -> {
            if (e.getEntity() != p) return;
            seen[0]++;
            e.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(l);
        try {
            DownedService.lethal(p, DownedService.FINISHED, null, true);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(l);
        }
        h.assertTrue(seen[0] == 1, "событие пришло один раз: " + seen[0]);
        h.assertTrue(p.isAlive() && !state(p).isDown(), "смерть отменена");
        remove(h, p);
        h.succeed();
    }

    /** Снимок и возврат: раны после снимка уходят, сам снимок возвращается; чужой формат — отказ. */
    @GameTest(template = T, batch = "sockets", timeoutTicks = 60)
    public static void snapshotRestore(GameTestHelper h) {
        noErrors();
        ServerPlayer p = player(h, 2.5, 2.5);
        var body = new CoreBody();
        InjuryProfile cut = new InjuryProfile("test/cut", WoundType.CUT, InjuryProfile.Location.HIT_POINT);
        DamageHandler.applyInjury(p, state(p), cut, 4, BodyPart.LEFT_LEG, 0, null);
        double before = severity(state(p), BodyPart.LEFT_LEG);
        var snap = body.snapshot(p);
        h.assertTrue(snap != null, "снимок есть");
        DamageHandler.applyInjury(p, state(p), cut, 6, BodyPart.RIGHT_ARM, 0, null);
        h.assertTrue(body.restore(p, snap), "вернули");
        MedicalState m = state(p);
        h.assertTrue(Math.abs(severity(m, BodyPart.LEFT_LEG) - before) < 1e-3 && severity(m, BodyPart.RIGHT_ARM) == 0, "состояние как в снимке");
        h.assertFalse(body.restore(p, new net.minecraft.nbt.CompoundTag()), "чужой снимок — отказ");
        remove(h, p);
        h.succeed();
    }

    /** Пятна без поставщика ничего не делают; правило пневматики загружено. */
    @GameTest(template = T, batch = "sockets", timeoutTicks = 40)
    public static void stainsAndAirgunRule(GameTestHelper h) {
        ServerPlayer p = player(h, 2.5, 2.5);
        double[] acc = {0.9};
        if (!RpCoreAPI.stainsAvailable()) {
            int n = BloodStains.drip(p.serverLevel(), p.getX(), p.getY(), p.getZ(), new BloodStains.Acc() {
                public double get() { return acc[0]; }
                public void set(double v) { acc[0] = v; }
            }, 120, 10, false, true, faygolover.rpmedicine.core.MedicalSettings.get(), p.getRandom());
            h.assertTrue(n == 0, "без RP Pollution капель нет");
        }
        h.assertTrue(DamageRules.INSTANCE.byId(DamageRules.GUN_AIRGUN).wound == WoundType.BRUISE, "пневматика — синяк");
        h.assertTrue(DamageRules.INSTANCE.byId(DamageRules.GUN_AIRGUN_OPEN).wound == WoundType.STAB, "потяжелее — неглубокая колотая");
        remove(h, p);
        h.succeed();
    }
}
