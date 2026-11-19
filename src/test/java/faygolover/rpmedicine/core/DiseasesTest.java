package faygolover.rpmedicine.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Болезни (docs/18_diseases.md): реестр, постановка по режимам, движки групп, снятие. */
class DiseasesTest {
    private static MedicalState fresh(MedicalSettings s) {
        return new MedicalState(s);
    }

    /** Шаги по 0,5 с: болезни и физиология. */
    private static void run(MedicalState m, MedicalSettings s, double seconds, long seed) {
        TestUtil.run(m, TestUtil.input(seed), s, seconds);
    }

    private static MedicalSettings settings() {
        MedicalSettings s = TestUtil.settings();
        s.diseaseNaturalEnabled = false;
        return s;
    }

    @Test
    void registryHasUniqueIdsAndEveryIdStarts() {
        MedicalSettings s = settings();
        Set<String> ids = new HashSet<>();
        for (Diseases.Disease d : Diseases.all()) {
            assertTrue(ids.add(d.id()), "повтор id " + d.id());
            MedicalState m = fresh(s);
            assertEquals(Diseases.Result.OK, Diseases.start(m, d.id(), 0, 50, s), d.id());
            run(m, s, 5, 1);
        }
        assertEquals(Diseases.Result.UNKNOWN, Diseases.start(fresh(s), "nope", 0, 50, s));
    }

    @Test
    void aliasesSetExistingState() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "sepsis", 0, 55, s);
        Diseases.start(m, "intoxication", 0, 40, s);
        Diseases.start(m, "addiction_opioid", 0, 30, s);
        Diseases.start(m, "concussion", 0, 25, s);
        assertEquals(55, m.sepsis, 1e-9);
        assertEquals(40, m.intoxication, 1e-9);
        assertNotEquals(0, m.dependence & Substance.OPIOID.bit());
        assertEquals(25, m.concussion, 1e-9);
        assertTrue(m.diseases.isEmpty(), "псевдоним не оставляет записи");
    }

    @Test
    void aliasWithDelayWaitsThenApplies() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "seizure", 5, 100, s);
        assertEquals(0, m.seizureSeconds, 1e-9);
        assertTrue(m.diseases.containsKey("seizure"));
        // Шаг идёт, пока болезнь есть (не «спящий» режим): после отсчёта запись исчезает, судороги поставлены.
        Diseases.tick(m, stepIn(0.5, 20), s);
        assertTrue(m.diseases.containsKey("seizure"));
        for (int i = 0; i < 12; i++) Diseases.tick(m, stepIn(0.5, 20), s);
        assertTrue(m.diseases.isEmpty());
        assertTrue(m.seizureSeconds > 0);
    }

    private static StepInput stepIn(double dt, long seed) {
        StepInput in = new StepInput(dt);
        in.random = new Random(seed);
        return in;
    }

    @Test
    void feverRampRaisesTemperatureThenFades() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "fever", 60, 80, s);
        run(m, s, 30, 3);
        double half = m.diseases.get("fever").level;
        assertTrue(half > 0 && half < 80, "растёт, а не прыгает: " + half);
        run(m, s, 600, 3);
        assertTrue(m.bodyTemp > s.normalBodyTemp + 1.0, "температура подтянута: " + m.bodyTemp);
        Diseases.clear(m, "fever");
        run(m, s, 3600, 3);
        assertEquals(s.normalBodyTemp, m.bodyTemp, 0.2);
    }

    @Test
    void hypothermiaLowersTemperature() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "hypothermia", 0, 60, s);
        run(m, s, 1800, 4);
        assertTrue(m.bodyTemp < s.normalBodyTemp - 2, "" + m.bodyTemp);
    }

    @Test
    void courseGrowsOnlyUpwardInGrowthPhase() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "flu", 0, 100, s);
        double prev = -1;
        StepInput in = TestUtil.input(5);
        in.rpScale = 8.0 * 60;
        for (int i = 0; i < 4000 && m.diseases.containsKey("flu"); i++) {
            Physiology.step(m, in, s);
            Diseases.Case c = m.diseases.get("flu");
            if (c == null) break;
            if (c.elapsedSeconds < 16 * 3600) assertTrue(c.level >= prev - 1e-9, "рост без откатов");
            prev = c.level;
        }
        assertTrue(prev > 60, "дошла до пика: " + prev);
    }

    @Test
    void courseEndsAndEntryDisappears() {
        MedicalSettings s = settings();
        s.diseaseComplicationChance = 0;
        MedicalState m = fresh(s);
        Diseases.start(m, "cold", 0, 0, s);
        StepInput in = TestUtil.input(6);
        in.rpScale = 8.0 * 3600;
        for (int i = 0; i < 6000 && !m.diseases.isEmpty(); i++) Physiology.step(m, in, s);
        assertTrue(m.diseases.isEmpty(), "простуда прошла сама");
        Physiology.step(m, in, s);
        assertEquals(0, m.dsTemp, 1e-9);
    }

    @Test
    void untreatedTetanusDamagesBrain() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "tetanus", 0, 0, s);
        StepInput in = TestUtil.input(7);
        in.rpScale = 8.0 * 3600;
        for (int i = 0; i < 20000 && m.brain > 0; i++) {
            Physiology.step(m, in, s);
            if (m.down == MedicalState.Down.CLINICAL) break;
        }
        assertTrue(m.brain < 100 || m.down == MedicalState.Down.CLINICAL, "мозг упал: " + m.brain);
    }

    @Test
    void appendicitisRuptureGoesToPeritonitisAndOperationCures() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "appendicitis", 0, 0, s);
        StepInput in = TestUtil.input(8);
        in.rpScale = 8.0 * 600;
        for (int i = 0; i < 20000 && !m.diseases.containsKey("peritonitis"); i++) Physiology.step(m, in, s);
        assertTrue(m.diseases.containsKey("peritonitis"), "порвался в перитонит");
        assertFalse(m.diseases.containsKey("appendicitis"));
        m.part(BodyPart.ABDOMEN).surgery = BodyPartState.SurgeryStage.OPEN;
        Physiology.step(m, in, s);
        assertFalse(m.diseases.containsKey("peritonitis"), "операция сняла очаг");
    }

    @Test
    void anaphylaxisEndsWithAdrenaline() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "anaphylaxis", 0, 60, s);
        run(m, s, 60, 9);
        assertTrue(m.diseases.get("anaphylaxis").level > 60, "без лечения растёт");
        m.adrenalineSeconds = 600;
        run(m, s, 200, 9);
        assertFalse(m.diseases.containsKey("anaphylaxis"));
    }

    @Test
    void alimentaryFloorKeepsConditionUntilCleared() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "scurvy", 0, 70, s);
        run(m, s, 5, 10);
        assertEquals(0.7, m.cond[NutritionConditions.SCURVY], 0.02);
        // Мода питания нет в тесте, но если Culinary «обнулит» последствие, нижняя граница болезни его держит.
        NutritionConditions.set(m, NutritionConditions.SCURVY, 0, s);
        assertEquals(0.7, m.cond[NutritionConditions.SCURVY], 0.05);
        Diseases.clear(m, "scurvy");
        assertEquals(0, m.cond[NutritionConditions.SCURVY], 1e-9);
    }

    @Test
    void dehydrationLowersPressureAndAnemiaLowersCeiling() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "dehydration", 0, 90, s);
        Diseases.start(m, "anemia", 0, 90, s);
        run(m, s, 120, 11);
        assertTrue(m.pressure < s.normalPressure - 5, "" + m.pressure);
        assertTrue(Physiology.spo2Ceiling(m, s) < s.spo2Normal);
    }

    @Test
    void foodPoisoningClearsFasterWithDrip() {
        MedicalSettings s = settings();
        MedicalState a = fresh(s), b = fresh(s);
        Diseases.start(a, "food_poisoning", 0, 80, s);
        Diseases.start(b, "food_poisoning", 0, 80, s);
        b.saline = 100;
        b.salineDripRemaining = 1000;
        StepInput ia = TestUtil.input(12), ib = TestUtil.input(12);
        ia.rpScale = 8.0 * 600;
        ib.rpScale = 8.0 * 600;
        for (int i = 0; i < 25; i++) {
            Physiology.step(a, ia, s);
            Physiology.step(b, ib, s);
        }
        double la = a.diseases.containsKey("food_poisoning") ? a.diseases.get("food_poisoning").level : 0;
        double lb = b.diseases.containsKey("food_poisoning") ? b.diseases.get("food_poisoning").level : 0;
        assertTrue(lb < la, "капельница ускоряет вывод: " + lb + " < " + la);
    }

    @Test
    void naturalColdOnlyWhenEnabledAndCold() {
        MedicalSettings s = TestUtil.settings();
        s.naturalColdPerHour = 1e6;
        MedicalState m = fresh(s);
        StepInput in = TestUtil.input(13);
        in.ambientTempShift = 0;
        Diseases.natural(m, in, s);
        assertFalse(m.diseases.containsKey("cold"), "тепло — не заболел");
        in.ambientTempShift = -3;
        Diseases.natural(m, in, s);
        assertTrue(m.diseases.containsKey("cold"));
        MedicalState n = fresh(s);
        s.diseaseNaturalEnabled = false;
        Diseases.natural(n, in, s);
        assertTrue(n.diseases.isEmpty(), "выключатель");
    }

    @Test
    void clearResetAndCopy() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "flu", 3, 0, s);
        MedicalState c = m.copy();
        assertEquals(70, c.diseases.get("flu").target, 1e-9);
        c.diseases.get("flu").level = 1;
        assertEquals(0, m.diseases.get("flu").level, 1e-9, "копия глубокая");
        assertFalse(m.isQuiet(s), "болезнь не даёт шагу уснуть");
        assertTrue(Diseases.clear(m, "flu"));
        assertFalse(Diseases.clear(m, "flu"));
        Diseases.start(m, "flu", 0, 0, s);
        m.reset(s);
        assertTrue(m.diseases.isEmpty(), "смерть и лечение ГМа чистят болезни");
    }
}
