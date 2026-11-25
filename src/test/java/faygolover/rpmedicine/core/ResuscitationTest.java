package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.MedicalState.Heart;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static faygolover.rpmedicine.core.TestUtil.*;
import static org.junit.jupiter.api.Assertions.*;

/** Ритмы сердца и порядок реанимации (docs/17_resuscitation.md). */
class ResuscitationTest {

    private static MedicalState arrest(MedicalSettings s, Heart h) {
        MedicalState m = new MedicalState(s);
        m.heart = h;
        return m;
    }

    private static void addEffect(MedicalState m, DrugEffect e, double strength) {
        m.effects.put(e, new DrugEffect.Active(strength, 0, 3600));
    }

    @Test
    void defibrillatorReadsTheRhythmAndRefusesNonShockable() {
        MedicalSettings s = settings();
        assertNull(Treatments.check(arrest(s, Heart.FIBRILLATION), BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, s));
        assertEquals("no_shockable_asystole", Treatments.check(arrest(s, Heart.ARREST), BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, s));
        assertEquals("no_shockable_pea", Treatments.check(arrest(s, Heart.PEA), BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, s));
        assertEquals("no_shockable", Treatments.check(arrest(s, Heart.NORMAL), BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, s));
        // Отказы можно продавить (осознанная ошибка), но разряд по асистолии сердце не запускает.
        assertTrue(Treatments.FORCEABLE.contains("no_shockable_asystole"));
        MedicalState m = arrest(s, Heart.ARREST);
        Treatments.applyForced(m, BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, new Random(1), s, null);
        assertEquals(Heart.ARREST, m.heart, "разряд по асистолии не запускает сердце");
    }

    @Test
    void arrestRhythmFollowsTheCause() {
        MedicalSettings s = settings();
        s.noDeathMode = true;
        MedicalState bleed = new MedicalState(s);
        bleed.bloodVolume = bleed.normalBlood(s) * 0.45;
        run(bleed, input(1), s, 5);
        assertEquals(Heart.PEA, bleed.heart, "кровопотеря — ПЭА");

        MedicalState dead = new MedicalState(s);
        dead.setOrgan(Organ.HEART, 100);
        run(dead, input(2), s, 1);
        assertEquals(Heart.ARREST, dead.heart, "разрушенное сердце — асистолия");
    }

    @Test
    void peaDegradesToAsystole() {
        MedicalSettings s = settings();
        s.noDeathMode = true;
        MedicalState m = arrest(s, Heart.PEA);
        m.brain = 1000; // мозг не должен умереть за время теста: клиническая смерть сама ставит асистолию
        run(m, input(3), s, s.peaToAsystoleSeconds - 20);
        assertEquals(Heart.PEA, m.heart);
        run(m, input(3), s, 40);
        assertEquals(Heart.ARREST, m.heart, "ПЭА без запуска вырождается в асистолию");
    }

    @Test
    void shockChanceGrowsWithAdjunctsAndFallsWithSeverity() {
        MedicalSettings s = settings();
        MedicalState plain = arrest(s, Heart.FIBRILLATION);
        double base = Physiology.shockChance(plain, s);
        assertEquals(s.defibSuccessChance, base, 1e-9);

        MedicalState adr = arrest(s, Heart.FIBRILLATION);
        adr.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        assertTrue(Physiology.shockChance(adr, s) > base, "адреналин усиливает разряд");

        MedicalState lido = arrest(s, Heart.FIBRILLATION);
        addEffect(lido, DrugEffect.ANTIARRHYTHMIC, 1);
        assertEquals(base + s.defibLidocaineBonus, Physiology.shockChance(lido, s), 1e-9, "лидокаин усиливает разряд");

        MedicalState hypoxic = arrest(s, Heart.FIBRILLATION);
        hypoxic.spo2 = 30;
        assertEquals(base * s.restartHypoxiaFloor, Physiology.shockChance(hypoxic, s), 1e-9, "тяжёлая гипоксия режет шанс");

        MedicalState mild = arrest(s, Heart.FIBRILLATION);
        mild.spo2 = 55;
        double chance = Physiology.shockChance(mild, s);
        assertTrue(chance < base && chance > base * s.restartHypoxiaFloor, "лёгкая гипоксия режет слабее тяжёлой");

        MedicalState all = arrest(s, Heart.FIBRILLATION);
        all.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds * 3;
        addEffect(all, DrugEffect.ANTIARRHYTHMIC, 1.5);
        all.cprSeconds = 1.2;
        assertTrue(Physiology.shockChance(all, s) <= s.defibMaxChance + 1e-9, "потолок шанса");

        assertEquals(0, Physiology.shockChance(arrest(s, Heart.ARREST), s), "асистолию разряд не лечит");
    }

    @Test
    void restartChanceNeedsSupportAndRespectsCauses() {
        MedicalSettings s = settings();
        MedicalState bare = arrest(s, Heart.ARREST);
        assertEquals(0, Physiology.restartChance(bare, s), 1e-9, "без СЛР и адреналина запуска нет");

        MedicalState full = arrest(s, Heart.ARREST);
        full.cprSeconds = 1.5;
        full.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        assertEquals(s.cprRestartChance, Physiology.restartChance(full, s), 1e-9, "полная поддержка — базовый шанс");

        MedicalState cprOnly = arrest(s, Heart.ARREST);
        cprOnly.cprSeconds = 1.5;
        double only = Physiology.restartChance(cprOnly, s);
        assertTrue(only > 0 && only < s.cprRestartChance / 2, "одна СЛР помогает, но слабо");

        MedicalState pea = arrest(s, Heart.PEA);
        pea.cprSeconds = 1.5;
        pea.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        assertEquals(s.restartPeaChance, Physiology.restartChance(pea, s), 1e-9);

        // Причины множат шанс по тяжести.
        MedicalState hypoxic = arrest(s, Heart.ARREST);
        hypoxic.cprSeconds = 1.5;
        hypoxic.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        hypoxic.spo2 = 30;
        assertEquals(s.cprRestartChance * s.restartHypoxiaFloor, Physiology.restartChance(hypoxic, s), 1e-9);
        assertEquals("hypoxia", Physiology.restartBlocker(hypoxic, s));

        MedicalState tension = arrest(s, Heart.PEA);
        tension.cprSeconds = 1.5;
        tension.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        tension.pneumo = MedicalState.Pneumo.TENSION;
        assertEquals(s.restartPeaChance * s.restartTensionFactor, Physiology.restartChance(tension, s), 1e-9);
        assertEquals("tension_pneumo", Physiology.restartBlocker(tension, s));

        MedicalState drained = arrest(s, Heart.PEA);
        drained.cprSeconds = 1.5;
        drained.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        drained.bloodVolume = drained.normalBlood(s) * (1 - s.arrestBloodLossFraction);
        assertEquals(0, Physiology.restartChance(drained, s), 1e-9, "кровь на пороге — запуск невозможен");
        assertEquals("low_blood", Physiology.restartBlocker(drained, s));

        MedicalState healthy = arrest(s, Heart.ARREST);
        healthy.cprSeconds = 1.5;
        healthy.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        assertNull(Physiology.restartBlocker(healthy, s), "нет причин — нет подсказки");
    }

    @Test
    void ventilationHelpsTheHeartRestartInSevereHypoxia() {
        MedicalSettings s = settings();
        MedicalState m = arrest(s, Heart.ARREST);
        m.spo2 = 32;
        m.cprSeconds = 1.5;
        m.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        double before = Physiology.restartChance(m, s);
        m.spo2 = 85;
        double after = Physiology.restartChance(m, s);
        assertTrue(after > before * 2, "кислород поднимает шанс: " + before + " → " + after);
    }

    @Test
    void cprWithAdrenalineAndVentilationRestartsAsystole() {
        MedicalSettings s = settings();
        s.noDeathMode = true;
        MedicalState m = arrest(s, Heart.ARREST);
        StepInput in = input(5);
        double t = runUntil(m, in, s, 400, st -> {
            st.cprSeconds = Math.max(st.cprSeconds, 1.5);
            st.ambuSeconds = Math.max(st.ambuSeconds, 5);
            if (st.adrenalineInjectionSeconds <= 0) Treatments.apply(st, BodyPart.CHEST, TreatmentAction.ADRENALINE, false, in.random, s);
            // Асистолия переходит в фибрилляцию — её бьёт разряд.
            if (st.heart == Heart.FIBRILLATION) Treatments.apply(st, BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, false, in.random, s);
            return st.heart == Heart.NORMAL;
        });
        assertTrue(t > 0, "СЛР, адреналин, вентиляция и разряд при фибрилляции запускают асистолию");
    }

    @Test
    void adrenalineDosesStackWithoutRefusalAndLevelIsCapped() {
        MedicalSettings s = settings();
        MedicalState m = arrest(s, Heart.ARREST);
        Random rnd = new Random(1);
        for (int i = 1; i <= 6; i++) {
            assertNull(Treatments.check(m, BodyPart.CHEST, TreatmentAction.ADRENALINE, s), "повтор не запрещён");
            Treatments.apply(m, BodyPart.CHEST, TreatmentAction.ADRENALINE, false, rnd, s);
            double expected = Math.min(i, s.adrenalineMaxLevel) * s.adrenalineInjectionSeconds;
            assertEquals(expected, m.adrenalineInjectionSeconds, 1e-6);
        }
        // Повторные дозы остановки не «наказываются»: шанс запуска не падает с ростом уровня.
        MedicalState one = arrest(s, Heart.ARREST);
        one.cprSeconds = 1.5;
        one.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        MedicalState many = arrest(s, Heart.ARREST);
        many.cprSeconds = 1.5;
        many.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds * 3;
        assertTrue(Physiology.restartChance(many, s) >= Physiology.restartChance(one, s));
    }

    @Test
    void highAdrenalineLevelBreaksTheRhythmOfABeatingHeart() {
        MedicalSettings s = settings();
        s.adrenalineToxicVtPerSecond = 1.0;
        MedicalState m = new MedicalState(s);
        m.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds * s.adrenalineMaxLevel;
        run(m, input(6), s, 10);
        assertEquals(Heart.VT, m.heart, "передозировка адреналина — ЖТ");

        MedicalState normalDose = new MedicalState(s);
        normalDose.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        run(normalDose, input(6), s, 60);
        assertEquals(Heart.NORMAL, normalDose.heart, "стандартная доза ритм не срывает");
    }

    @Test
    void ventricularTachycardiaHasPulseAndIsTreatedByLidocaineOrCardioversion() {
        MedicalSettings s = settings();
        MedicalState m = arrest(s, Heart.VT);
        run(m, input(7), s, 40);
        assertEquals(Heart.VT, m.heart, "стабильная ЖТ за 40 с сама не проходит (шанс в час мал)");
        assertTrue(m.heartRate > 120, "ЖТ — частый пульс, было " + m.heartRate);
        assertTrue(m.pressure < s.normalPressure - 20, "ЖТ снижает давление, было " + m.pressure);

        // Лидокаин снимает ЖТ.
        MedicalState lido = arrest(s, Heart.VT);
        s.lidocaineVtConversionPerSecond = 1.0;
        addEffect(lido, DrugEffect.ANTIARRHYTHMIC, 1);
        run(lido, input(8), s, 5);
        assertEquals(Heart.NORMAL, lido.heart, "лидокаин снимает ЖТ");

        // Нестабильная ЖТ: кардиоверсия.
        MedicalState unstable = arrest(s, Heart.VT);
        unstable.pressure = 50;
        assertNull(Treatments.check(unstable, BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, s));
        s.cardioversionChance = 1.0;
        Treatments.apply(unstable, BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, false, new Random(1), s);
        assertEquals(Heart.NORMAL, unstable.heart, "кардиоверсия");

        // Стабильную ЖТ разряд не показан.
        MedicalState stable = arrest(s, Heart.VT);
        stable.pressure = 100;
        assertEquals("no_shockable_vt", Treatments.check(stable, BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, s));
    }

    @Test
    void unstableTachycardiaDegradesToFibrillation() {
        MedicalSettings s = settings();
        MedicalState m = arrest(s, Heart.VT);
        m.pressure = 20;
        m.bloodVolume = m.normalBlood(s) * 0.6;
        boolean fib = runUntil(m, input(9), s, 120, st -> st.heart == Heart.FIBRILLATION) > 0;
        assertTrue(fib, "ЖТ с давлением ниже порога срывается в фибрилляцию");
    }

    @Test
    void cprSlowsFibrillationAging() {
        MedicalSettings s = settings();
        MedicalState free = arrest(s, Heart.FIBRILLATION);
        MedicalState cpr = arrest(s, Heart.FIBRILLATION);
        StepInput a = input(10);
        StepInput b = input(10);
        for (int i = 0; i < 200; i++) {
            Physiology.step(free, a, s);
            cpr.cprSeconds = 1.0;
            Physiology.step(cpr, b, s);
        }
        assertTrue(cpr.fibrillationSeconds < free.fibrillationSeconds * 0.75, "СЛР замедляет вырождение: " + cpr.fibrillationSeconds + " против " + free.fibrillationSeconds);
    }

    @Test
    void diagnosticsKnowNewRhythms() {
        MedicalSettings s = settings();
        assertEquals("heart_none", Diagnostics.heartSound(arrest(s, Heart.PEA)));
        assertEquals("heart_none", Diagnostics.heartSound(arrest(s, Heart.ARREST)));
        assertEquals("heart_fast", Diagnostics.heartSound(arrest(s, Heart.VT)));
        assertTrue(arrest(s, Heart.VT).beating());
        assertTrue(arrest(s, Heart.PEA).pulseless());
        assertEquals(Heart.ARREST, Heart.byOrdinal(2), "старый ARREST читается как асистолия");
    }
}
