package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.MedicalState.Down;
import faygolover.rpmedicine.core.MedicalState.Heart;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static faygolover.rpmedicine.core.TestUtil.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Реанимация в одиночку (docs/17_resuscitation.md, раздел 9): медик приходит к телу в клинической смерти
 * (асистолия, крови 45 %, кислорода нет) и действует один: пакет крови, адреналин, СЛР с вдохами Амбу по очереди,
 * разряд, когда асистолия перешла в фибрилляцию. Шанс вытащить зависит от навыка.
 */
class SoloResuscitationTest {

    /** Итог одной попытки: секунды до устойчивого пульса или -1. */
    static double attempt(MedicalSettings s, int level, long seed, double limitSeconds, boolean clinical, double bloodStart) {
        Random rnd = new Random(seed);
        MedicalState m = new MedicalState(s);
        m.bloodVolume = m.normalBlood(s) * bloodStart;
        if (clinical) {
            Physiology.enterClinical(m);
            m.spo2 = 0;
        } else {
            m.down = Down.KNOCKDOWN;
            m.heart = Heart.PEA;
            m.brain = 70;
            m.spo2 = 40;
        }
        StepInput in = input(seed);
        double t = 0;
        double nextBag = 8;
        int bags = 0;
        double nextAdrenaline = 12;
        // Цикл: 15 с компрессий, 2 с сменить руку, два вдоха, 2 с обратно.
        double cycleStart = 15;
        double nextPress = cycleStart;
        double nextBreath = -1;
        double defibAt = -1;
        double beatingSince = -1;
        while (t < limitSeconds) {
            // Капельница: следующий пакет, когда прошлый влит.
            if (t >= nextBag && m.bloodDripRemaining <= 0 && bags < 3) {
                boolean err = rnd.nextDouble() < Skill.errorChance(level, 3, s);
                double vol = s.bloodBagVolume * (err ? 0.5 : 1.0);
                m.bloodDripRemaining = vol;
                m.bloodDripRate = vol / s.transfusionSeconds;
                bags++;
                nextBag = t + 8;
            }
            if (t >= nextAdrenaline && m.pulseless()) {
                boolean err = rnd.nextDouble() < Skill.errorChance(level, 2, s);
                Treatments.apply(m, BodyPart.CHEST, TreatmentAction.ADRENALINE, err, in.random, s);
                nextAdrenaline = t + 120;
            }
            if (m.heart == Heart.FIBRILLATION && defibAt < 0) defibAt = t + 6;
            if (defibAt >= 0 && t >= defibAt) {
                if (m.heart == Heart.FIBRILLATION) {
                    boolean err = rnd.nextDouble() < Skill.errorChance(level, 1, s);
                    m.resusLevel = level;
                    Treatments.apply(m, BodyPart.CHEST, TreatmentAction.DEFIBRILLATOR, err, in.random, s);
                }
                defibAt = -1;
                cycleStart = t + 2;
                nextPress = cycleStart;
            }
            if (m.pulseless() && defibAt < 0) {
                double phase = t - cycleStart;
                if (phase >= 0 && phase < 15) {
                    while (nextPress <= t + in.dt) {
                        double q = 0.5 + 0.5 * rnd.nextDouble();
                        if (rnd.nextDouble() < Skill.errorChance(level, 0, s)) q *= 0.5;
                        m.cprSeconds = Math.max(m.cprSeconds, s.cprPressSeconds);
                        m.cprQuality = q;
                        m.resusLevel = level;
                        nextPress += 0.57;
                    }
                } else if (phase >= 17 && phase < 22) {
                    if (nextBreath < 0) nextBreath = t;
                    while (nextBreath <= t + in.dt && phase < 22) {
                        double q = rnd.nextDouble() < 0.8 ? 1.0 : 0.6;
                        if (rnd.nextDouble() < Skill.errorChance(level, 2, s)) q *= 0.5;
                        m.ambuSeconds = Math.max(m.ambuSeconds, 1.5 + 3.5 * q);
                        m.ventChargeSeconds = Math.min(s.ambuChargeMaxSeconds, m.ventChargeSeconds + s.ambuChargePerBreath * q);
                        nextBreath += 2.5;
                    }
                } else if (phase >= 24) {
                    cycleStart = t;
                    nextPress = t;
                    nextBreath = -1;
                }
            }
            Physiology.step(m, in, s);
            t += in.dt;
            if (m.beating()) {
                if (beatingSince < 0) beatingSince = t;
                if (t - beatingSince >= 30) return beatingSince;
            } else {
                beatingSince = -1;
            }
        }
        return -1;
    }

    /** Доля успехов и медиана времени (секунды) по прогонам. */
    static double[] rate(MedicalSettings s, int level, int runs, double limit, boolean clinical, double blood) {
        double[] times = new double[runs];
        int ok = 0;
        for (int i = 0; i < runs; i++) {
            double tt = attempt(s, level, 1000L * level + i, limit, clinical, blood);
            times[i] = tt < 0 ? Double.MAX_VALUE : tt;
            if (tt >= 0) ok++;
        }
        Arrays.sort(times);
        return new double[]{ok / (double) runs, times[runs / 2]};
    }

    private static MedicalSettings solo() {
        MedicalSettings s = settings();
        s.noDeathMode = true;
        return s;
    }

    @Test
    void reportByLevel() {
        MedicalSettings s = solo();
        StringBuilder b = new StringBuilder("Один медик, клиническая смерть, кровь 45 %, 5 минут:\n");
        for (int lvl = 0; lvl <= 10; lvl++) {
            double[] r = rate(s, lvl, 300, 300, true, 0.45);
            double[] r10 = rate(s, lvl, 300, 600, true, 0.45);
            double[] p = rate(s, lvl, 300, 300, false, 0.48);
            b.append(String.format("  lvl %2d: 5min %3.0f %% med %s | 10min %3.0f %% | freshPEA 5min %3.0f %%%n", lvl, r[0] * 100,
                    r[1] == Double.MAX_VALUE ? "-" : String.format("%.0f", r[1]), r10[0] * 100, p[0] * 100));
        }
        System.out.println(b);
    }

    @Test
    void experiencedMedicAloneRevivesAClinicalBody() {
        MedicalSettings s = solo();
        double[] r = rate(s, 6, 300, 300, true, 0.45);
        assertTrue(r[0] >= 0.75, "навык 6 в одиночку вытаскивает тело из клинической смерти: " + r[0]);
        double[] top = rate(s, 9, 300, 300, true, 0.45);
        assertTrue(top[0] >= 0.9, "навык 9 почти всегда: " + top[0]);
    }

    @Test
    void novicesMostlyFail() {
        MedicalSettings s = solo();
        double[] r = rate(s, 0, 300, 300, true, 0.45);
        assertTrue(r[0] <= 0.35, "новичок в основном не вытаскивает: " + r[0]);
        assertTrue(rate(s, 3, 300, 300, true, 0.45)[0] > r[0], "навык помогает");
    }

    @Test
    void freshPeaWithBloodLossAlsoWorksAlone() {
        MedicalSettings s = solo();
        double[] r = rate(s, 6, 300, 300, false, 0.48);
        assertTrue(r[0] >= 0.7, "свежая ПЭА от кровопотери у навыка 6: " + r[0]);
    }

    @Test
    void ambuBreathsHoldOxygenWhileCompressionsPause() {
        MedicalSettings s = solo();
        MedicalState m = new MedicalState(s);
        Physiology.enterClinical(m);
        m.spo2 = 60;
        m.ventChargeSeconds = s.ambuChargeMaxSeconds;
        m.ambuSeconds = 4;
        StepInput in = input(1);
        run(m, in, s, 3);
        assertEquals(60, m.spo2, 0.5, "вдохи без компрессий: SpO2 держится");
        // Компрессии на заряде лёгких поднимают кислород.
        for (int i = 0; i < 20; i++) {
            m.cprSeconds = s.cprPressSeconds;
            m.cprQuality = 0.8;
            Physiology.step(m, in, s);
        }
        assertTrue(m.spo2 > 65, "СЛР на заряде вдохов разносит кислород: " + m.spo2);
    }

    @Test
    void goodCprWithOxygenAlmostStopsTheBrainTimer() {
        MedicalSettings s = solo();
        s.noDeathMode = false;
        MedicalState idle = new MedicalState(s);
        idle.down = Down.KNOCKDOWN;
        idle.heart = Heart.PEA;
        idle.bloodVolume = idle.normalBlood(s) * 0.48;
        idle.spo2 = 70;
        MedicalState cpr = idle.copy();
        StepInput a = input(2), b = input(2);
        for (int i = 0; i < 60; i++) {
            Physiology.step(idle, a, s);
            cpr.cprSeconds = s.cprPressSeconds;
            cpr.cprQuality = 0.9;
            cpr.ambuSeconds = 3;
            Physiology.step(cpr, b, s);
        }
        double lostIdle = 100 - idle.brain, lostCpr = 100 - cpr.brain;
        assertTrue(lostCpr < lostIdle * 0.4, "хорошая СЛР бережёт мозг: " + lostCpr + " против " + lostIdle);
    }

    @Test
    void bloodLossOnExaminationDependsOnSkill() {
        MedicalSettings s = solo();
        MedicalState m = new MedicalState(s);
        m.bloodVolume = m.normalBlood(s) * 0.6;
        Physiology.enterClinical(m);
        assertNull(Examination.bloodLossLine(m, 2, s), "новичок кровопотерю не оценивает");
        assertEquals("blood_loss_3", Examination.bloodLossLine(m, 3, s).key());
        assertTrue(Examination.bloodLossLine(m, 5, s).key().startsWith("blood_loss_approx_"));
        Examination.Line num = Examination.bloodLossLine(m, 7, s);
        assertEquals("blood_loss_number", num.key());
        assertEquals(0, num.args()[0] % 500);
        Examination.Line exact = Examination.bloodLossLine(m, 9, s);
        assertEquals("blood_loss_exact_bags", exact.key());
        assertEquals(40, exact.args()[1], "40 % объёма");
        assertTrue(exact.args()[2] >= 3, "до безопасного уровня — несколько пакетов");
        boolean shown = Examination.general(m, 7, false, s).stream().anyMatch(l -> l.key().equals("blood_loss_number"));
        assertTrue(shown, "синюшность при остановке строку не прячет");
    }

    @Test
    void asystoleTurnsIntoFibrillationUnderCprAndAdrenaline() {
        MedicalSettings s = solo();
        MedicalState m = new MedicalState(s);
        Physiology.enterClinical(m);
        m.spo2 = 70;
        m.adrenalineInjectionSeconds = s.adrenalineInjectionSeconds;
        m.cprSeconds = 1.2;
        m.cprQuality = 1;
        m.resusLevel = 7;
        assertTrue(Physiology.asystoleToFibrillationChance(m, s) > Physiology.restartChance(m, s) * 3,
                "асистолия чаще уходит в фибрилляцию, чем заводится сразу");
        m.resusLevel = 0;
        double novice = Physiology.asystoleToFibrillationChance(m, s);
        m.resusLevel = 10;
        assertTrue(Physiology.asystoleToFibrillationChance(m, s) > novice * 5, "навык решает");
    }
}
