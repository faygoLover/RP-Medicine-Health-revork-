package faygolover.rpmedicine.gametest;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.PatientTraits;
import faygolover.rpmedicine.core.StepInput;
import faygolover.rpmedicine.core.Substance;
import faygolover.rpmedicine.core.Substances;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.SplittableRandom;

import static faygolover.rpmedicine.gametest.MedicalGameTests.T;

/** Вещества по слоям персонажа (06.11): разовая установка перком, RP-время, фазы ломки, след. Без игроков. */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class SubstanceGameTests {
    private SubstanceGameTests() {}

    private static PatientTraits alcoholAddict() {
        PatientTraits t = new PatientTraits(false, false, false, false, false, false, false, false, false, false);
        t.alcoholAddict = true;
        return t;
    }

    /** Прогнать {@code rpHours} RP-часов в сети шагами по минуте (при 3-часовых сутках). */
    private static void live(MedicalState m, PatientTraits traits, double rpHours, MedicalSettings s) {
        StepInput in = new StepInput(60.0 / 8.0);
        in.traits = traits;
        in.rpScale = 8.0;
        in.random = new SplittableRandom(1);
        for (int i = 0; i < Math.round(rpHours * 60); i++) Substances.tick(m, in, s);
    }

    /** Перк ставит зависимость один раз; трезвость её снимает и не возвращает; след — бит; ломка через 24 RP-часа. */
    @GameTest(template = T, timeoutTicks = 20)
    public static void perkAppliesOnceAndSobrietyCures(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = new MedicalState();
        m.reset(s);
        PatientTraits t = alcoholAddict();
        Substances.applyPerks(m, t, true, s);
        Substance a = Substance.ALCOHOL;
        h.assertTrue(Substances.dependent(m, a) && Substances.tolerance(m, a) >= s.alcoholicTolerance - 0.01, "перк поставил зависимость");
        live(m, t, 23, s);
        h.assertFalse(Substances.withdrawal(m, a, s), "до суток ломки нет");
        live(m, t, 2, s);
        h.assertTrue(Substances.withdrawal(m, a, s), "через сутки — ломка");
        live(m, t, s.withdrawalAcuteRpHours, s);
        h.assertFalse(Substances.withdrawal(m, a, s), "острая фаза прошла");
        h.assertTrue(Substances.craving(m, a, s), "осталась тяга");
        live(m, t, 24 * 10, s);
        h.assertFalse(Substances.dependent(m, a), "за 10 RP-суток трезвости вылечился");
        h.assertTrue(Substances.formerAddict(m, a), "бывший зависимый");
        Substances.applyPerks(m, t, true, s);
        h.assertFalse(Substances.dependent(m, a), "перк не вернул зависимость");
        h.succeed();
    }

    /** На паузе RP-времени ничего не идёт и ломка не действует; старые 0.9 сохранения (перк держал) — только отметка. */
    @GameTest(template = T, timeoutTicks = 20)
    public static void pauseStopsWithdrawal(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = new MedicalState();
        m.reset(s);
        PatientTraits t = alcoholAddict();
        int i = Substance.ALCOHOL.ordinal();
        m.tolerance[i] = 75;
        m.dependence |= Substance.ALCOHOL.bit();
        m.sinceDose[i] = 30 * 3600;
        Substances.applyPerks(m, t, true, s);
        h.assertTrue(Math.abs(m.tolerance[i] - 75) < 0.01, "старое сохранение не тронуто");
        h.assertTrue(Substances.withdrawal(m, Substance.ALCOHOL, s), "ломка идёт");
        Substances.applyPerks(m, t, false, s);
        h.assertFalse(Substances.anyWithdrawal(m, s), "на паузе ломки нет");
        StepInput in = new StepInput(60);
        in.traits = t;
        in.rpTime = false;
        double before = m.sinceDose[i];
        Substances.tick(m, in, s);
        h.assertTrue(m.sinceDose[i] == before, "на паузе время с дозы стоит");
        h.succeed();
    }

    /** Одна доза ниже порога излечения не даёт ни зависимости, ни следа. */
    @GameTest(template = T, timeoutTicks = 20)
    public static void firstDoseLeavesNoFalseDependence(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        for (int seed = 0; seed < 2000; seed++) {
            MedicalState m = new MedicalState();
            m.reset(s);
            Substances.dose(m, Substance.ALCOHOL, 1, PatientTraits.NONE, new SplittableRandom(seed), s);
            h.assertFalse(Substances.dependent(m, Substance.ALCOHOL), "первая доза без зависимости");
        }
        h.succeed();
    }

    /** Лечение ГМа не возвращает зависимость перка; новый перк не начинается с ломки. */
    @GameTest(template = T, timeoutTicks = 20)
    public static void gmHealAndNewPerk(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = new MedicalState();
        m.reset(s);
        PatientTraits t = alcoholAddict();
        m.sinceDose[Substance.ALCOHOL.ordinal()] = 100 * 3600;
        Substances.applyPerks(m, t, true, s);
        h.assertFalse(Substances.withdrawal(m, Substance.ALCOHOL, s), "новый перк без ломки");
        m.resetKeepingHistory(s);
        Substances.applyPerks(m, t, true, s);
        h.assertFalse(Substances.dependent(m, Substance.ALCOHOL), "зависимость не вернулась");
        h.succeed();
    }

    /** «Стойкий организм»: пьянеет слабее, лекарства слабее. */
    @GameTest(template = T, timeoutTicks = 20)
    public static void resistantOrganism(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState plain = new MedicalState();
        plain.reset(s);
        MedicalState hard = new MedicalState();
        hard.reset(s);
        PatientTraits t = new PatientTraits(false, false, false, false, false, false, false, true, false, false);
        Substances.applyPerks(hard, t, true, s);
        Substances.dose(plain, Substance.ALCOHOL, 1, PatientTraits.NONE, new SplittableRandom(2), s);
        Substances.dose(hard, Substance.ALCOHOL, 1, t, new SplittableRandom(2), s);
        h.assertTrue(hard.intoxication < plain.intoxication * 0.7, "пьянеет слабее");
        h.assertTrue(Substances.resistance(hard, s) < 1 && Substances.resistance(plain, s) == 1, "лекарства слабее");
        h.assertFalse(Substances.dependent(hard, Substance.ALCOHOL) && hard.tolerance[Substance.ALCOHOL.ordinal()] > 10,
                "толерантность перк не ставит");
        h.succeed();
    }
}
