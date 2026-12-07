package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.BodyPartState.Prosthesis;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static faygolover.rpmedicine.core.TestUtil.settings;
import static org.junit.jupiter.api.Assertions.*;

/** Пятнадцать частей: рука и нога из трёх частей держат тот же баланс, что цельные. */
class BodySegmentsTest {
    private static final InjuryProfile CUT = new InjuryProfile("t", WoundType.CUT, InjuryProfile.Location.HIT_POINT);

    @Test
    void zonesCoverAllPartsOnce() {
        int n = 0;
        for (BodyPart.Zone z : BodyPart.Zone.VALUES) {
            n += z.parts().size();
            assertEquals(1, z.parts().stream().mapToDouble(p -> p.share).sum(), 1e-9, z + ": доли дают единицу");
        }
        assertEquals(BodyPart.VALUES.length, n);
        assertEquals(BodyPart.RIGHT_UPPER_ARM, BodyPart.byId("right_arm").orElseThrow(), "прежний id — вся рука");
        assertEquals(BodyPart.RIGHT_SHIN, BodyPart.LEFT_SHIN.mirror());
    }

    @Test
    void tourniquetStopsOnlyWhatIsBelow() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.part(BodyPart.LEFT_THIGH).arterial = true;
        m.part(BodyPart.LEFT_SHIN).tourniquet = BodyPartState.Tourniquet.CAT;
        assertTrue(Physiology.partExternalBleed(m, m.part(BodyPart.LEFT_THIGH), s) > 0, "жгут на голени бедру не помог");
        assertEquals("tourniquet_not_needed", Treatments.check(m, BodyPart.RIGHT_SHIN, TreatmentAction.TOURNIQUET, s));
        m.part(BodyPart.LEFT_THIGH).tourniquet = BodyPartState.Tourniquet.CAT;
        assertEquals(0, Physiology.partExternalBleed(m, m.part(BodyPart.LEFT_THIGH), s), 1e-9);
        assertEquals("tourniquet_limb_only", Treatments.check(m, BodyPart.LEFT_HAND, TreatmentAction.TOURNIQUET, s));
        MedicalState hand = new MedicalState(s);
        hand.part(BodyPart.LEFT_FOREARM).arterial = true;
        assertEquals(BodyPart.LEFT_UPPER_ARM, Treatments.bestPart(hand, TreatmentAction.TOURNIQUET, s), "быстрым способом — выше раны");
    }

    @Test
    void secondArteryOnTheSameLimbIsWeaker() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.part(BodyPart.LEFT_THIGH).arterial = true;
        m.part(BodyPart.LEFT_SHIN).arterial = true;
        m.part(BodyPart.RIGHT_SHIN).arterial = true;
        assertEquals(s.arterialBleedRate, Physiology.partExternalBleed(m, m.part(BodyPart.LEFT_THIGH), s), 1e-9);
        assertEquals(s.arterialBleedRate * s.arterialSecondFactor, Physiology.partExternalBleed(m, m.part(BodyPart.LEFT_SHIN), s), 1e-9);
        assertEquals(s.arterialBleedRate, Physiology.partExternalBleed(m, m.part(BodyPart.RIGHT_SHIN), s), 1e-9, "другая нога — своя артерия");
    }

    @Test
    void armHoldsAsMuchAsBefore() {
        MedicalSettings s = settings();
        s.fracturesEnabled = false;
        MedicalState m = new MedicalState(s);
        for (int i = 0; i < 30; i++)
            Injuries.hitPart(m, BodyPart.arm(BodyPart.Side.LEFT).get(i % 3), 2, CUT, PatientTraits.NONE, new Random(i), s);
        double sum = 0;
        for (BodyPart p : BodyPart.arm(BodyPart.Side.LEFT)) sum += m.part(p).totalSeverity();
        assertEquals(100, sum, 1e-6, "на всю руку — один запас, излишек ушёл в тело");
        assertEquals(0, Limbs.zoneIntegrity(m, BodyPart.Zone.LEFT_ARM), 1e-6);
    }

    @Test
    void legCountsOnceAndThighStopsWalking() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.part(BodyPart.LEFT_SHIN).fracture = Fracture.CLOSED;
        m.part(BodyPart.LEFT_FOOT).fracture = Fracture.CLOSED;
        var mods = GameplayEffects.compute(m, PatientTraits.NONE, s);
        assertEquals(1 - s.speedPenaltyPerLeg, mods.speed, 1e-9, "голень и стопа одной ноги — один штраф");
        assertFalse(mods.crawl);
        MedicalState t = new MedicalState(s);
        t.part(BodyPart.LEFT_THIGH).fracture = Fracture.CLOSED;
        assertTrue(GameplayEffects.compute(t, PatientTraits.NONE, s).crawl, "бедро без шины не держит");
        t.part(BodyPart.LEFT_THIGH).splint = true;
        assertFalse(GameplayEffects.compute(t, PatientTraits.NONE, s).crawl, "с шиной — хромает");
    }

    @Test
    void forearmHindersLessThanHand() {
        MedicalSettings s = settings();
        MedicalState hand = new MedicalState(s), fore = new MedicalState(s);
        for (BodyPart.Side side : BodyPart.SIDES) {
            hand.part(BodyPart.arm(side).get(2)).fracture = Fracture.CLOSED;
            fore.part(BodyPart.arm(side).get(1)).fracture = Fracture.CLOSED;
        }
        var h = GameplayEffects.compute(hand, PatientTraits.NONE, s);
        var f = GameplayEffects.compute(fore, PatientTraits.NONE, s);
        assertTrue(h.armsDisabled, "обе кисти сломаны — не стрелять");
        assertFalse(f.armsDisabled);
        assertTrue(f.useTimeFactor > 1 && f.useTimeFactor < h.useTimeFactor);
    }

    @Test
    void limbIsLostPieceByPiece() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.down = MedicalState.Down.FAINT;
        Limbs.removePart(m, BodyPart.RIGHT_HAND);
        assertFalse(m.part(BodyPart.RIGHT_FOREARM).missing, "потеряна только кисть");
        assertTrue(Limbs.handGone(m, BodyPart.Side.RIGHT));
        // Потом и предплечье: в отнятом куске кисти уже нет.
        Limbs.Cut cut = Limbs.cut(m, BodyPart.RIGHT_FOREARM);
        assertEquals(new Limbs.Cut(BodyPart.RIGHT_FOREARM, BodyPart.RIGHT_FOREARM), cut);
        Limbs.removePart(m, BodyPart.RIGHT_FOREARM);
        assertEquals(BodyPart.RIGHT_FOREARM, Limbs.stump(m, BodyPart.RIGHT_HAND), "культя — предплечье");
        var hook = new Treatments.Prosthetic(Prosthesis.HOOK);
        assertEquals("prosthesis_not_stump", Treatments.check(m, BodyPart.RIGHT_HAND, TreatmentAction.INSTALL_PROSTHESIS, s, hook));
        assertNull(Treatments.check(m, BodyPart.RIGHT_FOREARM, TreatmentAction.INSTALL_PROSTHESIS, s, hook));
        assertNull(Treatments.check(m, BodyPart.RIGHT_FOREARM, TreatmentAction.REATTACH, s, new Treatments.Limb(cut, true)));
        Surgery.applyTransfer(m, BodyPart.RIGHT_FOREARM, TreatmentAction.REATTACH, false, new Random(1), s, new Treatments.Limb(cut, true), 1);
        assertFalse(m.part(BodyPart.RIGHT_FOREARM).missing, "предплечье пришито");
        assertTrue(m.part(BodyPart.RIGHT_HAND).missing, "кисти как не было, так и нет");
        m.part(BodyPart.RIGHT_HAND).prosthesis = Prosthesis.HOOK;
        assertFalse(Limbs.handGone(m, BodyPart.Side.RIGHT), "крюк держит");
        assertEquals(0, Limbs.missingMask(m) & 0x7FFF, "с протезом нет битов отсутствующих частей");
        assertEquals(3, Limbs.prosthesisCode(Limbs.missingMask(m), BodyPart.Side.RIGHT, true), "код 3D-крюка на кисть");
    }

    @Test
    void oldSaveIsSpreadOverNewParts() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        BodyPartState arm = m.part(BodyPart.LEFT_UPPER_ARM), leg = m.part(BodyPart.RIGHT_THIGH);
        for (int i = 0; i < 4; i++) arm.wounds.add(new Wound(WoundType.CUT, 10 + i));
        arm.trauma = 30;
        double before = Limbs.zoneIntegrity(m, BodyPart.Zone.LEFT_ARM);
        leg.fracture = Fracture.OPEN;
        leg.splint = true;
        m.part(BodyPart.LEFT_THIGH).missing = true;
        m.part(BodyPart.LEFT_FOOT).missing = true;
        m.part(BodyPart.LEFT_THIGH).prosthesis = Prosthesis.PEG_LEG;
        Limbs.splitOldLimbs(m);
        assertEquals(2, arm.wounds.size());
        assertEquals(1, m.part(BodyPart.LEFT_HAND).wounds.size());
        assertEquals(before, Limbs.zoneIntegrity(m, BodyPart.Zone.LEFT_ARM), 1e-9, "рука не стала ни здоровее, ни хуже");
        assertTrue(m.part(BodyPart.RIGHT_SHIN).fracture == Fracture.OPEN && m.part(BodyPart.RIGHT_SHIN).splint && !leg.hasFracture(), "перелом с шиной — в голень");
        assertTrue(m.part(BodyPart.LEFT_SHIN).missing, "отнятая нога отнята целиком");
        assertFalse(Limbs.legGone(m, BodyPart.Side.LEFT), "протез на месте");
    }

    @Test
    void bandageCoversOnlyItsPart() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.part(BodyPart.LEFT_FOREARM).wounds.add(new Wound(WoundType.CUT, 20));
        m.part(BodyPart.LEFT_HAND).wounds.add(new Wound(WoundType.CUT, 20));
        Treatments.apply(m, BodyPart.LEFT_FOREARM, TreatmentAction.BANDAGE, false, new Random(1), s);
        assertTrue(m.part(BodyPart.LEFT_FOREARM).anyDressing());
        assertFalse(m.part(BodyPart.LEFT_HAND).anyDressing());
    }
}
