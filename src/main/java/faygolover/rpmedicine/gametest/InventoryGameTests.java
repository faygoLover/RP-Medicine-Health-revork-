package faygolover.rpmedicine.gametest;

import faygolover.rpcore.api.InventoryModifier;
import faygolover.rpcore.api.InventoryProvider.Part;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.integration.CoreInventory;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import faygolover.rpcore.api.event.RpCharacterWipeEvent;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.server.Medical;
import java.util.TreeMap;
import net.minecraftforge.common.MinecraftForge;

/**
 * Тело → инвентарь (источник поправок для RP Inventory, {@link CoreInventory}): что закрывается и замораживается.
 * Самого RP Inventory здесь нет — источник спрашиваем напрямую.
 */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class InventoryGameTests {
    private InventoryGameTests() {}

    /** Записывает поправки источника. */
    static final class Recorder implements InventoryModifier.Changes {
        final Map<Part, Integer> limits = new EnumMap<>(Part.class);
        final Set<Part> frozen = EnumSet.noneOf(Part.class);
        final Map<String, Integer> curios = new TreeMap<>();

        @Override
        public void add(Part part, int amount) {}

        @Override
        public void limit(Part part, int max) {
            limits.merge(part, max, Math::min);
        }

        @Override
        public void freeze(Part part) {
            frozen.add(part);
        }

        @Override
        public void addCurios(String type, int amount) {}

        @Override
        public void limitCurios(String type, int max) {
            curios.merge(type, max, Math::min);
        }
    }

    static Recorder record(ServerPlayer p) {
        Recorder r = new Recorder();
        new CoreInventory().apply(p, r);
        return r;
    }

    static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    /** Нет левой руки (правша) — вторая рука снята; обеих рук — ещё и хотбар 1; обеих ног — поножи и ботинки. */
    @GameTest(template = MedicalGameTests.T)
    public static void amputationsCloseSlots(GameTestHelper h) {
        ServerPlayer p = MedicalGameTests.player(h, 1.5, 1.5);
        MedicalState m = MedicalGameTests.state(p);
        check(h, record(p).limits.isEmpty() && record(p).frozen.isEmpty(), "у здорового есть поправки");

        Limbs.removePart(m, BodyPart.LEFT_UPPER_ARM);
        Recorder r = record(p);
        check(h, r.limits.getOrDefault(Part.OFFHAND, 1) == 0, "без левой руки вторая рука не снята");
        check(h, !r.limits.containsKey(Part.HOTBAR), "без одной руки тронут хотбар");

        m.part(BodyPart.LEFT_UPPER_ARM).prosthesis = BodyPartState.Prosthesis.HOOK;
        check(h, !record(p).limits.containsKey(Part.OFFHAND), "с крюком вторая рука снята");
        m.part(BodyPart.LEFT_UPPER_ARM).prosthesis = BodyPartState.Prosthesis.NONE;

        Limbs.removePart(m, BodyPart.RIGHT_UPPER_ARM);
        r = record(p);
        check(h, r.limits.getOrDefault(Part.HOTBAR, 9) == 1, "без обеих рук хотбар не 1");
        check(h, r.curios.getOrDefault("ring", 1) == 0 && r.curios.getOrDefault("hands", 1) == 0, "без обеих рук Curios рук: " + r.curios);

        Limbs.removePart(m, BodyPart.LEFT_THIGH);
        check(h, !record(p).limits.containsKey(Part.LEGS), "без одной ноги сняты поножи");
        Limbs.removePart(m, BodyPart.RIGHT_THIGH);
        r = record(p);
        check(h, r.limits.getOrDefault(Part.LEGS, 1) == 0 && r.limits.getOrDefault(Part.FEET, 1) == 0,
                "без обеих ног не сняты поножи и ботинки");
        check(h, r.curios.getOrDefault("belt", 1) == 0 && r.curios.getOrDefault("boots", 1) == 0, "без обеих ног Curios ног: " + r.curios);
        m.part(BodyPart.RIGHT_THIGH).prosthesis = BodyPartState.Prosthesis.PEG_LEG;
        check(h, !record(p).limits.containsKey(Part.LEGS), "с протезом ноги сняты поножи");

        for (BodyPart bp : new BodyPart[]{BodyPart.LEFT_UPPER_ARM, BodyPart.RIGHT_UPPER_ARM, BodyPart.LEFT_THIGH, BodyPart.RIGHT_THIGH}) {
            Limbs.restore(m, bp);
        }
        MedicalGameTests.remove(h, p);
        h.succeed();
    }

    /** Перелом руки второй руки — она заморожена; руки не работают (обе сломаны) — заморожен и хотбар. */
    @GameTest(template = MedicalGameTests.T)
    public static void fracturesFreezeSlots(GameTestHelper h) {
        ServerPlayer p = MedicalGameTests.player(h, 1.5, 1.5);
        MedicalState m = MedicalGameTests.state(p);
        m.part(BodyPart.LEFT_UPPER_ARM).fracture = BodyPartState.Fracture.CLOSED;
        Recorder r = record(p);
        check(h, r.frozen.contains(Part.OFFHAND) && !r.frozen.contains(Part.HOTBAR), "перелом левой руки: " + r.frozen);
        check(h, r.limits.isEmpty(), "перелом снял ячейки: " + r.limits);

        var d = Medical.data(p);
        d.lastMods.armsDisabled = true;
        r = record(p);
        check(h, r.frozen.contains(Part.HOTBAR) && r.frozen.contains(Part.OFFHAND), "руки не работают: " + r.frozen);
        d.lastMods.armsDisabled = false;

        m.part(BodyPart.LEFT_UPPER_ARM).fracture = BodyPartState.Fracture.NONE;
        MedicalGameTests.remove(h, p);
        h.succeed();
    }


    /** Вайп персонажа: тело как у нового, вес и зависимости не остаются. */
    @GameTest(template = MedicalGameTests.T)
    public static void characterWipeResetsBody(GameTestHelper h) {
        var p = MedicalGameTests.player(h, 2.5, 2.5);
        var m = Medical.state(p);
        m.weightKg = 123;
        m.dependence = 1;
        m.intoxication = 50;
        m.stimulantSeconds = 100;
        MinecraftForge.EVENT_BUS.post(new RpCharacterWipeEvent(p));
        var s = MedicalSettings.get();
        h.assertTrue(m.weightKg == s.defaultWeightKg, "вес обычный: " + m.weightKg);
        h.assertTrue(m.dependence == 0 && m.intoxication == 0 && m.stimulantSeconds == 0, "зависимости и вещества сброшены");
        MedicalGameTests.remove(h, p);
        h.succeed();
    }
}
