package faygolover.rpmedicine.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Холодный пакет и разогревающая мазь (запрос 08.12). */
class BruiseReliefTest {
    private static final BodyPart ARM = BodyPart.RIGHT_UPPER_ARM;
    private final MedicalSettings s = new MedicalSettings();
    private final MedicalState m = new MedicalState();

    private static Drug topical(Drug.Special special) {
        return new Drug("test", Drug.Form.TOPICAL, List.of(), 0, 0, List.of(), 0, false, special);
    }

    @Test
    void coldPackHelpsBruisesOnce() {
        Drug pack = topical(Drug.Special.COLD_PACK);
        BodyPartState ps = m.part(ARM);
        assertEquals("no_bruise", Drugs.check(m, ARM, pack, s));
        Wound cut = new Wound(WoundType.CUT, 20);
        ps.wounds.add(cut);
        assertEquals("no_bruise", Drugs.check(m, ARM, pack, s));

        Wound w = Injuries.mergeWound(ps, WoundType.BRUISE, 20, s);
        double time = Healing.woundHealSeconds(w, ps, s);
        double pain = w.pain(s);
        assertEquals(ARM, Drugs.bestPart(m, pack, s));
        // Ошибка мини-игры ничего не портит.
        assertTrue(Drugs.apply(m, ARM, pack, true, new SplittableRandom(1), s).applied);
        assertEquals(time / 1.5, Healing.woundHealSeconds(w, ps, s), 0.01);
        assertEquals(pain * 0.6, w.pain(s), 0.001);
        assertFalse(cut.cooled);
        assertEquals("already_cooled", Drugs.check(m, ARM, pack, s));

        // Новый удар в то же место: нужен новый пакет.
        Injuries.mergeWound(ps, WoundType.BRUISE, 5, s);
        assertNull(Drugs.check(m, ARM, pack, s));
    }

    @Test
    void ointmentHelpsSoreMusclesOnly() {
        Drug jar = topical(Drug.Special.WARMING_OINTMENT);
        BodyPartState ps = m.part(ARM);
        assertEquals("no_sore_muscle", Drugs.check(m, ARM, jar, s));
        Body.strain(ps, 2, s);
        assertEquals("muscle_too_hurt", Drugs.check(m, ARM, jar, s));

        ps.clear();
        Body.strain(ps, 1, s);
        double pain = Body.musclePain(ps, s);
        // Ран нет, но часть всё равно находится сама.
        assertEquals(ARM, Drugs.bestPart(m, jar, s));
        assertTrue(Drugs.apply(m, ARM, jar, false, new SplittableRandom(1), s).applied);
        assertEquals(pain * 0.6, Body.musclePain(ps, s), 0.001);
        assertEquals("already_warmed", Drugs.check(m, ARM, jar, s));
        Body.healMuscle(ps, s.muscleSoreMinutes * 60 / 1.5 - 1, s);
        assertEquals(1, ps.muscle);
        Body.healMuscle(ps, 2, s);
        assertEquals(0, ps.muscle);
        assertFalse(ps.muscleWarmed);

        // Перегрузил снова: растирать заново.
        Body.strain(ps, 1, s);
        ps.muscleWarmed = true;
        Body.strain(ps, 1, s);
        assertNull(Drugs.check(m, ARM, jar, s));
    }
}
