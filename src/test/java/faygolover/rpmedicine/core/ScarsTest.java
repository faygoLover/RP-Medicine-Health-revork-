package faygolover.rpmedicine.core;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static faygolover.rpmedicine.core.TestUtil.input;
import static faygolover.rpmedicine.core.TestUtil.settings;
import static org.junit.jupiter.api.Assertions.*;

/** Шрамы и следы травм (П11, docs/15_scars_and_wear.md). */
class ScarsTest {

    private static Wound healedWound(BodyPartState ps, WoundType type, double peak) {
        Wound w = new Wound(type, peak);
        w.peakSeverity = peak;
        ps.wounds.add(w);
        return w;
    }

    private static void healAll(MedicalState m, MedicalSettings s) {
        for (int i = 0; i < 400 && anyWound(m); i++) Healing.advance(m, 3600, new SplittableRandom(1), s);
    }

    private static boolean anyWound(MedicalState m) {
        for (BodyPartState ps : m.parts) if (!ps.wounds.isEmpty() || ps.hasFracture()) return true;
        return false;
    }

    @Test
    void bruiseAndSmallCutLeaveNoScar() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        BodyPartState arm = m.part(BodyPart.RIGHT_UPPER_ARM);
        healedWound(arm, WoundType.BRUISE, 60);
        healedWound(arm, WoundType.CUT, 10);
        healAll(m, s);
        assertEquals(0, arm.trauma, 1e-9);
        assertEquals(0, arm.scars);
    }

    @Test
    void goodSutureLeavesSmallerScarThanOpenWound() {
        MedicalSettings s = settings();
        Wound stitched = new Wound(WoundType.CUT, 50);
        stitched.peakSeverity = 50;
        stitched.sutured = true;
        stitched.sutureQuality = 1.0;
        Wound botched = stitched.copy();
        botched.sutureQuality = 0.4;
        Wound open = new Wound(WoundType.CUT, 50);
        open.peakSeverity = 50;
        double good = Scars.woundScar(stitched, s), bad = Scars.woundScar(botched, s), raw = Scars.woundScar(open, s);
        assertTrue(good < bad && bad < raw, "хороший шов < плохой шов < открытая: " + good + " " + bad + " " + raw);
        open.wasInfected = true;
        assertTrue(Scars.woundScar(open, s) > raw, "заражённая — больше");
    }

    @Test
    void healedWoundBecomesScarAndLowersMaximum() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        BodyPartState leg = m.part(BodyPart.LEFT_THIGH);
        healedWound(leg, WoundType.GUNSHOT, 70);
        healAll(m, s);
        assertTrue(leg.wounds.isEmpty());
        assertTrue(leg.trauma > 20, "огнестрел 70 без швов — заметный след, было " + leg.trauma);
        assertEquals(1, leg.scars);
        assertTrue(leg.maxIntegrity() < 100);
        assertEquals(leg.maxIntegrity(), leg.integrity(), 1e-9, "зажило — целостность на максимуме");
        assertEquals(100, leg.relativeIntegrity(), 1e-9, "от максимума — «вылечено»");
        assertEquals(0, Examination.partColor(m, leg, s), "зажившая часть со шрамом — зелёная");
    }

    @Test
    void gmHealAndDeathResetKeepHistoryWipeClearsIt() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        BodyPartState arm = m.part(BodyPart.RIGHT_UPPER_ARM);
        Scars.set(arm, 50);
        m.healPart(BodyPart.RIGHT_UPPER_ARM);
        assertEquals(50, arm.trauma, 1e-9, "лечение части ГМом следы не снимает");
        m.resetKeepingHistory(s);
        assertEquals(50, arm.trauma, 1e-9, "лечение всего — тоже");
        m.copyFrom(new MedicalState(s));
        assertEquals(0, arm.trauma, 1e-9, "вайп (копия нового состояния) стирает");
    }

    @Test
    void amputationClearsHistory() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        Scars.set(m.part(BodyPart.LEFT_THIGH), 80);
        Scars.set(m.part(BodyPart.LEFT_FOOT), 60);
        Limbs.removePart(m, BodyPart.LEFT_THIGH);
        assertFalse(m.part(BodyPart.LEFT_THIGH).hasHistory());
        assertFalse(m.part(BodyPart.LEFT_FOOT).hasHistory());
    }

    @Test
    void regenerineCutsThirdOfCurrentCommandCutsFlat() {
        MedicalSettings s = settings();
        BodyPartState ps = new BodyPartState(BodyPart.CHEST);
        Scars.set(ps, 90);
        Scars.regenerine(ps, s);
        assertEquals(63, ps.trauma, 1e-9);
        Scars.regenerine(ps, s);
        assertEquals(44.1, ps.trauma, 1e-9, "убывающая отдача");
        Scars.reduce(ps, 40);
        assertEquals(4.1, ps.trauma, 1e-9);
        Scars.reduce(ps, 10);
        assertFalse(ps.hasHistory());
    }

    @Test
    void repeatFractureHealsSlowerAndLeavesTrace() {
        MedicalSettings s = settings();
        BodyPartState leg = new BodyPartState(BodyPart.RIGHT_THIGH);
        leg.fracture = BodyPartState.Fracture.CLOSED;
        leg.splint = true;
        double first = Healing.fractureHealSeconds(leg, s);
        Scars.onFractureHealed(leg, BodyPartState.Fracture.CLOSED, false, new SplittableRandom(1), s);
        Scars.onFractureHealed(leg, BodyPartState.Fracture.CLOSED, false, new SplittableRandom(1), s);
        assertEquals(2, leg.fracturesHealed);
        assertTrue(leg.trauma >= 2 * s.traumaFractureClosed);
        assertEquals(first / 0.64, Healing.fractureHealSeconds(leg, s), 1e-6, "два прежних срастания — ×0,8²");
        for (int i = 0; i < 10; i++) Scars.onFractureHealed(leg, BodyPartState.Fracture.CLOSED, true, new SplittableRandom(1), s);
        assertEquals(first / 0.5, Healing.fractureHealSeconds(leg, s), 1e-6, "не медленнее ×0,5");
    }

    @Test
    void repeatDislocationAndConcussion() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        BodyPartState arm = m.part(BodyPart.LEFT_UPPER_ARM);
        assertEquals(1.0, Scars.dislocationChanceFactor(arm, s), 1e-9);
        for (int i = 0; i < 6; i++) Scars.onDislocationReduced(arm, s);
        assertEquals(2.0, Scars.dislocationChanceFactor(arm, s), 1e-9, "не больше ×2");
        Injuries.addConcussion(m, 10, new SplittableRandom(1), s);
        double first = m.concussion;
        m.concussion = 0;
        Injuries.addConcussion(m, 10, new SplittableRandom(1), s);
        assertEquals(first * s.concussionRepeatFactor, m.concussion, 1e-9, "повторное — тяжелее");
    }

    @Test
    void scarredPerkStartsEveryPartOnceAndThresholdsBite() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        Scars.applyScarredStart(m, s);
        for (BodyPartState ps : m.parts) assertEquals(s.scarredStartTrauma, ps.trauma, 1e-9);
        Scars.reduce(m.part(BodyPart.HEAD), 30);
        Scars.applyScarredStart(m, s);
        assertEquals(0, m.part(BodyPart.HEAD).trauma, 1e-9, "один раз за персонажа");
        // Порог: грудь со следами 70 режет потолок выносливости.
        Scars.set(m.part(BodyPart.CHEST), 75);
        GameplayEffects.Mods r = GameplayEffects.compute(m, PatientTraits.NONE, s);
        assertEquals(s.traumaChestCapSevere, r.staminaCap, 1e-9);
    }

    @Test
    void oldWoundsAcheInCold() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        BodyPartState leg = m.part(BodyPart.RIGHT_THIGH);
        Scars.set(leg, 50);
        assertFalse(m.isQuiet(s), "часть со следами от порога — шаг нужен");
        StepInput in = input(1);
        in.ambientTempShift = -3;
        Physiology.step(m, in, s);
        assertTrue(m.acheSeconds > 0);
        assertEquals(s.achePainMild, Scars.achePain(m, leg, s), 1e-9);
        assertTrue(Examination.complaints(m, s).contains("old_wounds_ache"));
    }

    @Test
    void firstDegreeFrostbiteLeavesNoScarAndHurtsLess() {
        MedicalSettings s = settings();
        Wound first = new Wound(WoundType.FROSTBITE, 20);
        first.peakSeverity = 20;
        assertEquals(1, first.burnDegree(s));
        assertEquals(0, Scars.woundScar(first, s), 1e-9, "обморожение 1 степени без шрама");
        Wound second = new Wound(WoundType.FROSTBITE, 40);
        second.peakSeverity = 40;
        assertEquals(2, second.burnDegree(s));
        assertTrue(Scars.woundScar(second, s) > 0, "обморожение 2 степени шрам оставляет");
        double full = s.painPer(WoundType.FROSTBITE) * 20;
        assertEquals(full * s.frostbitePainDegree1, first.pain(s), 1e-9);
        assertTrue(first.pain(s) < full && second.pain(s) < s.painPer(WoundType.FROSTBITE) * 40);
        Wound third = new Wound(WoundType.FROSTBITE, 80);
        third.peakSeverity = 80;
        assertEquals(Math.min(100.0, s.painPer(WoundType.FROSTBITE) * 80), third.pain(s), 1e-9, "3 степень без смягчения");
    }
}
