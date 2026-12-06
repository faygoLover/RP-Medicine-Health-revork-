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
    void flinchesStartAtThresholdAndStayRare() {
        MedicalSettings s = settings();
        assertEquals(0, PainEffects.flinchPerSecond(inPain(s, s.painFlinchFrom - 1), s));
        assertEquals(s.painFlinchMinPerMinute / 60.0, PainEffects.flinchPerSecond(inPain(s, s.painFlinchFrom), s), 1e-9);
        assertEquals(s.painFlinchMaxPerMinute / 60.0, PainEffects.flinchPerSecond(inPain(s, 100), s), 1e-9);
        assertTrue(s.painFlinchMaxPerMinute <= 1.0, "не чаще раза в минуту");
        MedicalState down = inPain(s, 90);
        down.down = Down.KNOCKDOWN;
        assertEquals(0, PainEffects.flinchPerSecond(down, s), "без сознания не вскрикивает");
    }

    @Test
    void flinchHappensAndBlocksSprint() {
        MedicalSettings s = settings();
        MedicalState m = inPain(s, 95);
        m.part(BodyPart.LEFT_UPPER_ARM).fracture = Fracture.OPEN;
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
    void spikeFeltMinusPainkillers() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        assertEquals(50, PainEffects.feltSpike(m, 50, s), 1e-9, "без лекарств — вся вспышка");
        m.morphineSeconds = 600;
        assertEquals(Math.max(0, 50 - s.morphineStrength), PainEffects.feltSpike(m, 50, s), 1e-9, "морфин глушит");
        MedicalState down = new MedicalState(s);
        down.down = Down.KNOCKDOWN;
        assertEquals(0, PainEffects.feltSpike(down, 90, s), "без сознания не чувствует");
    }

    @Test
    void moanComesFromUsingTheSorePart() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.part(BodyPart.RIGHT_UPPER_ARM).fracture = Fracture.CLOSED;
        assertEquals(s.painMoanChance, PainEffects.moanChance(m, BodyPart.RIGHT_UPPER_ARM, s), 1e-9, "больная рука — стон при действии");
        assertEquals(0, PainEffects.moanChance(m, BodyPart.LEFT_UPPER_ARM, s), "здоровая — нет");
        m.morphineSeconds = 600;
        assertEquals(0, PainEffects.moanChance(m, BodyPart.RIGHT_UPPER_ARM, s), "под морфином не чувствует");

        MedicalState leg = new MedicalState(s);
        leg.part(BodyPart.LEFT_THIGH).fracture = Fracture.CLOSED;
        StepInput still = input(1);
        assertEquals(0, PainEffects.legMoanChance(leg, still, s), "стоит — не стонет");
        StepInput run = input(1);
        run.sprintSeconds = 0.5;
        run.jumps = 1;
        assertTrue(PainEffects.legMoanChance(leg, run, s) > s.painMoanChance, "бег и прыжок на больной ноге — стон");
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
                BodyPartState leg = m.part(BodyPart.LEFT_THIGH);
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
