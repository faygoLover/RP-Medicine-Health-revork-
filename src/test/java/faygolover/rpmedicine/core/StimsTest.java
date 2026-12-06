package faygolover.rpmedicine.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static faygolover.rpmedicine.core.TestUtil.*;
import static org.junit.jupiter.api.Assertions.*;

/** Боевые стимуляторы, Обдолбос и пуля навылет (запрос 26.11, docs/14_combat_stims.md). */
class StimsTest {

    private static Drug.Dose dose(DrugEffect e, double strength, double delay, double seconds) {
        return new Drug.Dose(e, strength, delay, seconds);
    }

    /** Как СТ-1: 180 с силы, с 100 с — голод; предел 2 дозы за 30 минут. */
    private static final Drug ST1 = new Drug("test:st1", Drug.Form.INJECTION,
            List.of(dose(DrugEffect.STRENGTH, 0.25, 0, 180)), 2, 1800, List.of(dose(DrugEffect.HEART_RATE, 30, 0, 120)), 0,
            false, Drug.Special.NONE, null, 0, Drug.Kinetics.AUTO,
            new Drug.Stim(180, List.of(dose(DrugEffect.HUNGER, 6, 100, 180)), 1, 1, null));

    private static Drug lottery(Drug.Outcome only) {
        return new Drug("test:obdolbos", Drug.Form.INJECTION, List.of(), 1, 3600, List.of(), 0, false, Drug.Special.NONE,
                Substance.STIMULANT, 2.8, Drug.Kinetics.AUTO,
                new Drug.Stim(180, List.of(), 1.5, 1.5, new Drug.Lottery(List.of(only),
                        List.of(List.of(dose(DrugEffect.ANALGESIA, 100, 0, 180)), List.of(dose(DrugEffect.STRENGTH, 0.5, 0, 180))),
                        List.of(List.of(dose(DrugEffect.TREMOR, 0.8, 0, 180))))));
    }

    private static Treatments.Result give(MedicalState m, Drug d, MedicalSettings s) {
        return Treatments.apply(m, BodyPart.CHEST, TreatmentAction.DRUG, false, new Random(1), s, d);
    }

    @Test
    void actsThenOwnAndCommonComedown() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        assertNull(Drugs.check(m, BodyPart.CHEST, ST1, s), "стимулятор колют без показаний");
        assertEquals("stim_injected", give(m, ST1, s).key);
        run(m, input(1), s, 10);
        assertEquals(0.25, m.effect(DrugEffect.STRENGTH), 1e-9, "действует сразу");
        assertEquals(0, m.effect(DrugEffect.HUNGER), "свой откат ещё не начался");
        run(m, input(1), s, 100);
        assertEquals(6, m.effect(DrugEffect.HUNGER), 1e-9, "с 100 с — голод");
        run(m, input(1), s, 80);
        assertEquals(0, m.effect(DrugEffect.STRENGTH), "действие кончилось");
        assertTrue(m.effect(DrugEffect.STAMINA_MAX) < 0, "общий откат: потолок выносливости ниже");
        GameplayEffects.Mods mods = GameplayEffects.compute(m, PatientTraits.NONE, s);
        assertTrue(mods.staminaCap < 1, "откат виден в игре");
        run(m, input(1), s, 400);
        assertTrue(m.stims.isEmpty(), "всё прошло — запись снята");
    }

    @Test
    void repeatExtendsByHalfThenOverdose() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        give(m, ST1, s);
        run(m, input(1), s, 60);
        assertEquals("stim_extended", give(m, ST1, s).key);
        assertEquals(180 + 90, m.stims.get(ST1.id()).actionEnd(), 1e-9, "повторная доза — плюс половина");
        assertEquals("stim_overdose", give(m, ST1, s).key, "третья за окно — передозировка");
        assertEquals(180 + 180, m.stims.get(ST1.id()).actionEnd(), 1e-9, "и всё равно продлевает");
        run(m, input(1), s, 1);
        assertTrue(m.effect(DrugEffect.HEART_RATE) >= 30, "передозировка: сердце колотится");
    }

    @Test
    void heartLoadGivesArrhythmia() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        give(m, ST1, s);
        run(m, input(1), s, 1);
        assertEquals(0, m.effect(DrugEffect.ARRHYTHMIA), "один стимулятор — без нагрузки");
        m.adrenalineInjectionSeconds = 120;
        run(m, input(1), s, 1);
        assertTrue(m.effect(DrugEffect.ARRHYTHMIA) > 0, "стимулятор с адреналином — шанс аритмии");
    }

    @Test
    void lotteryGoodAndBadFromOwnLists() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        give(m, lottery(new Drug.Outcome(1, 2, 1, false)), s);
        run(m, input(1), s, 1);
        assertEquals(100, m.effect(DrugEffect.ANALGESIA), 1e-9);
        assertEquals(0.5, m.effect(DrugEffect.STRENGTH), 1e-9);
        assertEquals(0.8, m.effect(DrugEffect.TREMOR), 1e-9);
        assertTrue(Substances.tolerance(m, Substance.STIMULANT) > 30, "привыкание");
    }

    @Test
    void deathOutcomeCannotBeSaved() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        give(m, lottery(new Drug.Outcome(1, 0, 0, true)), s);
        assertTrue(m.doomSeconds >= 0);
        StepInput in = input(2);
        boolean nausea = false, bloody = false, died = false;
        double t = 0;
        while (t < 400 && !died) {
            // Реанимация не помогает: сердце снова и снова запускают, мозг всё равно гибнет.
            if (m.pulseless()) {
                m.heart = MedicalState.Heart.NORMAL;
                m.cprSeconds = 5;
            }
            StepResult r = Physiology.step(m, in, s);
            t += in.dt;
            nausea |= m.nauseaSeconds > 0;
            bloody |= Stims.bloodyVomit(m, s);
            died = r.has(StepResult.Event.DIED);
        }
        assertTrue(nausea, "тошнота");
        assertTrue(bloody, "кровавая рвота");
        assertTrue(died, "смерть, хотя сердце запускали");
        assertTrue(t >= s.doomNauseaMinSeconds + s.doomBrainAfterSeconds + s.doomBrainMinSeconds * 0.5, "не мгновенно");
    }

    @Test
    void woundRemembersThroughOrBlind() {
        MedicalSettings s = settings();
        InjuryProfile gun = new InjuryProfile();
        gun.wound = WoundType.GUNSHOT;
        MedicalState through = new MedicalState(s);
        Injuries.apply(through, gun, 6, BodyPart.LEFT_UPPER_ARM, 0, PatientTraits.NONE, new Random(1), s);
        Wound w = through.part(BodyPart.LEFT_UPPER_ARM).wounds.get(0);
        assertTrue(w.through());
        assertEquals("wound_holes_2", Examination.noviceWound(w), "новичок видит две раны");

        InjuryProfile blind = new InjuryProfile();
        blind.wound = WoundType.GUNSHOT;
        blind.foreignBody = new Chance(0, 1, 1);
        MedicalState inside = new MedicalState(s);
        Injuries.apply(inside, blind, 6, BodyPart.LEFT_UPPER_ARM, 0, PatientTraits.NONE, new Random(1), s);
        BodyPartState ps = inside.part(BodyPart.LEFT_UPPER_ARM);
        assertFalse(ps.wounds.get(0).through());
        assertEquals("wound_holes_1", Examination.noviceWound(ps.wounds.get(0)), "одна рана");
        List<Examination.Line> l1 = new java.util.ArrayList<>();
        Examination.channelLines(l1, ps, ps.wounds.get(0), 1);
        assertEquals("shot_blind", l1.get(0).key(), "с уровня 1 — пуля, похоже, внутри");
        List<Examination.Line> l3 = new java.util.ArrayList<>();
        Examination.channelLines(l3, ps, ps.wounds.get(0), 3);
        assertTrue(l3.isEmpty(), "с уровня 3 — точное число строкой части");
    }
}
