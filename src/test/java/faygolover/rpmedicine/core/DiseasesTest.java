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
        s.diseaseCourseScale = 1.0;   // таблица курсов как в docs/18; по умолчанию в игре 0,25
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

    // ---------------------------------------------------------------- проверка «от и до» (19.11, ревью)

    @Test
    void earlyAntibioticTetanusDoesNotJumpUp() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "tetanus", 0, 0, s);
        StepInput in = TestUtil.input(21);
        in.rpScale = 8.0 * 3600;
        for (int i = 0; i < 20; i++) Physiology.step(m, in, s);
        double before = m.diseases.get("tetanus").level;
        assertTrue(before > 0 && before < 60, "ещё растёт: " + before);
        m.addEffect(DrugEffect.ANTIBIOTIC, 15, 0, 100000);
        Physiology.step(m, in, s);
        double after = m.diseases.get("tetanus").level;
        assertTrue(after <= before + 3, "лечение не делает хуже скачком: " + before + " -> " + after);
        for (int i = 0; i < 6000 && m.diseases.containsKey("tetanus"); i++) {
            double prev = m.diseases.get("tetanus").level;
            Physiology.step(m, in, s);
            Diseases.Case c = m.diseases.get("tetanus");
            if (c != null) assertTrue(c.level <= prev + 1e-9, "после лечения только спад");
        }
        assertFalse(m.diseases.containsKey("tetanus"), "прошёл");
        assertEquals(100, m.brain, 1e-9, "мозг цел: лечили в окне");
    }

    @Test
    void sleepSkipFastForwardsCourse() {
        MedicalSettings s = settings();
        s.diseaseComplicationChance = 0;
        MedicalState m = fresh(s);
        Diseases.start(m, "cold", 0, 0, s);
        // 12 часов тела прокрутки: болезнь заметно выросла и вышла на пик.
        Healing.fastForward(m, 12 * 3600, 8.0, 1.0, s);
        Diseases.Case c = m.diseases.get("cold");
        assertNotNull(c);
        assertTrue(c.level >= 39, "на пике: " + c.level);
        Healing.fastForward(m, 60 * 3600, 8.0, 1.0, s);
        assertFalse(m.diseases.containsKey("cold"), "за двое суток сна простуда прошла");
        assertEquals(s.normalBodyTemp, m.bodyTemp, 0.3);
    }

    @Test
    void clearCuresAliasStatesAndListShowsThem() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "sepsis", 0, 60, s);
        Diseases.start(m, "addiction_alcohol", 0, 40, s);
        Diseases.start(m, "intoxication", 0, 30, s);
        Diseases.start(m, "seizure", 0, 100, s);
        var active = Diseases.activeAliases(m);
        assertTrue(active.containsAll(java.util.List.of("sepsis", "addiction_alcohol", "intoxication", "seizure")), "" + active);
        assertTrue(Diseases.clear(m, "sepsis"));
        assertEquals(0, m.sepsis, 1e-9);
        assertFalse(Diseases.clear(m, "sepsis"), "второй раз снимать нечего");
        assertEquals(3, Diseases.clearAll(m));
        assertEquals(0, m.dependence);
        assertEquals(0, m.seizureSeconds, 1e-9);
        assertTrue(Diseases.activeAliases(m).isEmpty());
    }

    @Test
    void woundInfectionAliasInfectsAndClearHeals() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "wound_infection", 0, 50, s);
        assertTrue(Diseases.activeLevel(m, "wound_infection") > 0);
        Diseases.clear(m, "wound_infection");
        assertEquals(0, Diseases.activeLevel(m, "wound_infection"), 1e-9);
    }

    @Test
    void offlineBodyAndPausedTimeFreezeCourses() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "flu", 0, 0, s);
        StepInput off = TestUtil.input(22);
        off.online = false;
        off.rpScale = 8.0 * 3600;
        for (int i = 0; i < 50; i++) Physiology.step(m, off, s);
        assertEquals(0, m.diseases.get("flu").elapsedSeconds, 1e-9, "вышедший не болеет за спиной");
        StepInput paused = TestUtil.input(23);
        paused.rpTime = false;
        paused.rpScale = 8.0 * 3600;
        for (int i = 0; i < 50; i++) Physiology.step(m, paused, s);
        assertEquals(0, m.diseases.get("flu").elapsedSeconds, 1e-9, "время RP стоит — курс стоит");
    }

    @Test
    void stackedDiseasesAreCapped() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        for (String id : new String[]{"fever", "heatstroke", "flu"}) Diseases.start(m, id, 0, 100, s);
        Diseases.tick(m, stepIn(0.5, 1), s);
        assertTrue(m.dsTemp <= 5.0 + 1e-9, "" + m.dsTemp);
    }

    @Test
    void thermalExtremesGiveHeartFailureAndBrainLoss() {
        MedicalSettings s = settings();
        s.hypothermiaHeartFailurePerHourPerDegree = 1e6;
        MedicalState m = fresh(s);
        m.bodyTemp = 28;
        Physiology.step(m, TestUtil.input(24), s);
        assertEquals(MedicalState.Heart.FIBRILLATION, m.heart);
        MedicalState h = fresh(s);
        h.bodyTemp = 42.5;
        double b0 = h.brain;
        StepInput in = TestUtil.input(25);
        in.rpScale = 8.0 * 60;
        for (int i = 0; i < 20; i++) Physiology.step(h, in, s);
        assertTrue(h.brain < b0, "жар выше 41 жжёт мозг: " + h.brain);
        MedicalState ok = fresh(s);
        ok.bodyTemp = 39;
        for (int i = 0; i < 20; i++) Physiology.step(ok, in, s);
        assertEquals(100, ok.brain, 1e-9, "39 — просто жар");
        assertEquals(MedicalState.Heart.NORMAL, ok.heart);
    }

    @Test
    void dehydrationDrainsWaterOnlyWhileGrowingThenDrinkingHeals() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "dehydration", 20, 60, s);
        run(m, s, 10, 26);
        assertTrue(m.thirst < 100 && m.thirst > 40, "вода падает по мере роста: " + m.thirst);
        run(m, s, 15, 26);
        assertEquals(40, m.thirst, 1.5, "до глубины болезни");
        m.thirst = 100;   // выпил (RP Culinary поднял воду)
        double l0 = m.diseases.get("dehydration").level;
        StepInput in = TestUtil.input(27);
        in.rpScale = 8.0 * 60;
        for (int i = 0; i < 30; i++) Physiology.step(m, in, s);
        assertEquals(100, m.thirst, 1e-9, "больше не тянет воду вниз");
        Diseases.Case c = m.diseases.get("dehydration");
        assertTrue(c == null || c.level < l0, "питьё ускоряет выздоровление");
    }

    @Test
    void hypoglycemiaEndsFasterWhenSugarRaised() {
        MedicalSettings s = settings();
        MedicalState a = fresh(s), b = fresh(s);
        Diseases.start(a, "hypoglycemia", 0, 80, s);
        Diseases.start(b, "hypoglycemia", 0, 80, s);
        StepInput ia = TestUtil.input(28), ib = TestUtil.input(28);
        ia.rpScale = 8.0 * 600;
        ib.rpScale = 8.0 * 600;
        Physiology.step(a, ia, s);
        Physiology.step(b, ib, s);
        for (int i = 0; i < 25; i++) {
            b.bloodSugar = Metabolism.NORMAL_SUGAR + 3;   // глюкоза: сахар подняли
            Physiology.step(a, ia, s);
            Physiology.step(b, ib, s);
        }
        double la = a.diseases.get("hypoglycemia").level, lb = b.diseases.containsKey("hypoglycemia") ? b.diseases.get("hypoglycemia").level : 0;
        assertTrue(lb < la, lb + " < " + la);
    }

    @Test
    void anaphylaxisKillsWithoutAdrenalineAfterMinutes() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "anaphylaxis", 0, 100, s);
        double t = 0;
        while (t < 1200 && m.brain > 0 && m.down != MedicalState.Down.CLINICAL) {
            Physiology.step(m, TestUtil.input(29), s);
            t += 0.5;
        }
        assertTrue(m.brain < 100 || m.down == MedicalState.Down.CLINICAL, "без адреналина за 20 минут мозг пострадал");
    }

    @Test
    void repeatedAllergenDoesNotWeakenRunningAnaphylaxis() {
        MedicalSettings s = settings();
        MedicalState m = fresh(s);
        Diseases.start(m, "anaphylaxis", 0, 100, s);
        Diseases.start(m, "anaphylaxis", 0, 60, s);
        assertEquals(100, m.diseases.get("anaphylaxis").level, 1e-9);
    }

    @Test
    void everyDiseaseOnWoundedPatientKeepsNumbersSane() {
        for (Diseases.Disease d : Diseases.all()) {
            MedicalSettings s = settings();
            MedicalState m = fresh(s);
            m.part(BodyPart.CHEST).wounds.add(new Wound(WoundType.STAB, 30));
            m.part(BodyPart.ABDOMEN).wounds.add(new Wound(WoundType.CUT, 20));
            Diseases.start(m, d.id(), 5, 100, s);
            StepInput in = TestUtil.input(40);
            in.rpScale = 8.0 * 120;
            for (int i = 0; i < 3000; i++) {
                Physiology.step(m, in, s);
                if (m.down == MedicalState.Down.CLINICAL && m.brain <= 0) break;
            }
            for (double v : new double[]{m.pressure, m.heartRate, m.respRate, m.spo2, m.bodyTemp, m.brain, m.bloodVolume,
                    m.bloodSugar, m.consciousness, m.sepsis, m.pain, m.thirst}) {
                assertTrue(Double.isFinite(v), d.id() + ": нечисло в состоянии");
            }
            assertTrue(m.bodyTemp > 25 && m.bodyTemp < 45, d.id() + ": температура " + m.bodyTemp);
            assertTrue(m.spo2 >= 0 && m.spo2 <= 100, d.id() + ": SpO2 " + m.spo2);
            assertTrue(m.dsHeal > 0, d.id());
        }
    }
}
