package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.MedicalState.Down;
import org.junit.jupiter.api.Test;

import static faygolover.rpmedicine.core.TestUtil.*;
import static org.junit.jupiter.api.Assertions.*;

/** Боль как поведение (docs/19_pain.md). */
class PainEffectsTest {

    private static MedicalState inPain(MedicalSettings s, double pain) {
        MedicalState m = new MedicalState(s);
        m.pain = pain;
        m.rawPain = pain;
        return m;
    }

    @Test
    void flinchesAndMoansStartAtThresholdsAndGrowWithPain() {
        MedicalSettings s = settings();
        assertEquals(0, PainEffects.flinchPerSecond(inPain(s, s.painFlinchFrom - 1), s));
        assertEquals(s.painFlinchMinPerMinute / 60.0, PainEffects.flinchPerSecond(inPain(s, s.painFlinchFrom), s), 1e-9);
        assertEquals(s.painFlinchMaxPerMinute / 60.0, PainEffects.flinchPerSecond(inPain(s, 100), s), 1e-9);
        assertEquals(0, PainEffects.moanPerSecond(inPain(s, s.painMoanFrom - 1), s));
        assertTrue(PainEffects.moanPerSecond(inPain(s, 90), s) > PainEffects.moanPerSecond(inPain(s, 60), s));
        MedicalState down = inPain(s, 90);
        down.down = Down.KNOCKDOWN;
        assertEquals(0, PainEffects.flinchPerSecond(down, s), "без сознания не вскрикивает");
    }

    @Test
    void flinchHappensAndBlocksSprint() {
        MedicalSettings s = settings();
        MedicalState m = inPain(s, 95);
        m.part(BodyPart.LEFT_ARM).fracture = Fracture.OPEN;
        StepInput in = input(3);
        boolean seen = false;
        for (int i = 0; i < 2400 && !seen; i++) {
            StepResult r = Physiology.step(m, in, s);
            seen = r.has(StepResult.Event.PAIN_FLINCH);
        }
        assertTrue(seen, "при сильной боли прострелы бывают");
        assertTrue(m.flinchSeconds > 0);
        GameplayEffects.Mods mods = GameplayEffects.compute(m, PatientTraits.NONE, s);
        assertTrue(mods.noSprint, "после прострела не побежать");
        assertTrue(mods.aimSway >= 1.0, "прицел дёргает");
    }

    @Test
    void painkillersMaskTheInjuryAndExertionHurtsMore() {
        MedicalSettings s = settings();
        MedicalState m = inPain(s, 50);
        assertFalse(PainEffects.masked(m, s));
        assertEquals(1.0, PainEffects.exertionFactor(m, s));
        m.pain = 10; // морфин снял 40
        assertTrue(PainEffects.masked(m, s), "обезболивание прячет травму");
        assertEquals(s.painMaskedExertionFactor, PainEffects.exertionFactor(m, s));
    }

    @Test
    void maskedBrokenLegWorsensFasterWhenWalking() {
        MedicalSettings s = settings();
        int worsenedPlain = 0, worsenedMasked = 0;
        for (int seed = 0; seed < 200; seed++) {
            for (boolean masked : new boolean[]{false, true}) {
                MedicalState m = new MedicalState(s);
                BodyPartState leg = m.part(BodyPart.LEFT_LEG);
                leg.fracture = Fracture.CLOSED;
                if (masked) m.morphineSeconds = 600;
                StepInput in = input(seed);
                in.distance = 2;
                Physiology.step(m, in, s); // боль посчитана, обезболивание действует
                in.distance = 4;
                Physiology.step(m, in, s);
                if (leg.fracture == Fracture.OPEN) {
                    if (masked) worsenedMasked++;
                    else worsenedPlain++;
                }
            }
        }
        assertTrue(worsenedMasked > worsenedPlain, "под обезболиванием перелом смещается чаще: " + worsenedMasked + " против " + worsenedPlain);
    }

    @Test
    void ownPainSlowsAndConfusesTheMedic() {
        MedicalSettings s = settings();
        assertEquals(0, PainEffects.workError(s.painWorkFrom, s));
        assertEquals(1.0, PainEffects.workTime(s.painWorkFrom, s));
        assertTrue(PainEffects.workError(90, s) > 0.15, "сильная боль — заметно больше ошибок");
        assertTrue(PainEffects.workTime(90, s) > 1.4, "и дольше");
    }
}
