package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.Examination.Mark;
import faygolover.rpmedicine.core.Examination.PartView;
import org.junit.jupiter.api.Test;

import java.util.List;

import static faygolover.rpmedicine.core.TestUtil.settings;
import static org.junit.jupiter.api.Assertions.*;

/** Рисунок панели: на клиент уходит только то, что осматривающий вправе знать. */
class PanelViewTest {
    private static PartView part(Examination.View v, BodyPart p) {
        return v.parts().get(p.ordinal());
    }

    private static MedicalState shot(MedicalSettings s) {
        MedicalState m = new MedicalState(s);
        Wound w = new Wound(WoundType.GUNSHOT, 50);
        w.entries = 1;
        w.exits = 1;
        w.infection = 70;
        w.infectionStage = Wound.Infection.INFECTED;
        m.part(BodyPart.CHEST).wounds.add(w);
        m.part(BodyPart.CHEST).bullets = 1;
        m.part(BodyPart.CHEST).fracture = Fracture.CLOSED;
        m.part(BodyPart.CHEST).internalBleed = 50;
        m.organs[Organ.LUNGS.ordinal()] = 50;
        return m;
    }

    @Test
    void marksFollowLevel() {
        MedicalSettings s = settings();
        MedicalState m = shot(s);
        PartView v0 = part(Examination.examine(m, 0, false, s), BodyPart.CHEST);
        assertEquals(-1, v0.marks().get(0).type(), "новичок видит просто рану");
        assertFalse(v0.marks().get(0).has(Mark.THROUGH));
        assertEquals(0, v0.flags() & (PartView.FRACTURE | PartView.BULLET | PartView.SUSPECT), "рёбра, пуля и подозрения скрыты");
        PartView v1 = part(Examination.examine(m, 1, false, s), BodyPart.CHEST);
        assertEquals(WoundType.GUNSHOT.ordinal(), v1.marks().get(0).type());
        assertTrue(v1.marks().get(0).has(Mark.THROUGH));
        PartView v2 = part(Examination.examine(m, 2, false, s), BodyPart.CHEST);
        assertTrue(v2.has(PartView.FRACTURE) && v2.has(PartView.SUSPECT) && !v2.has(PartView.BULLET));
        assertFalse(v2.marks().get(0).has(Mark.INFECTED));
        PartView v4 = part(Examination.examine(m, 4, false, s), BodyPart.CHEST);
        assertTrue(v4.has(PartView.BULLET) && v4.marks().get(0).has(Mark.INFECTED));
    }

    @Test
    void marksMatchWoundLines() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        for (WoundType t : WoundType.VALUES) {
            Wound w = new Wound(t, 40);
            w.entries = 1;
            w.sutured = w.canBeSutured();
            w.infection = 70;
            w.infectionStage = Wound.Infection.INFECTED;
            m.part(BodyPart.LEFT_THIGH).wounds.add(w);
        }
        m.part(BodyPart.LEFT_THIGH).wounds.get(1).dressing = Dressing.BANDAGE;
        for (int lvl = 0; lvl <= 10; lvl++) {
            PartView p = part(Examination.examine(m, lvl, false, s), BodyPart.LEFT_THIGH);
            assertEquals(p.marks().size(), p.lines().stream().filter(l -> PartView.startsWound(l.key())).count(), "уровень " + lvl);
        }
    }

    @Test
    void organsKnownOnlyAfterScan() {
        MedicalSettings s = settings();
        MedicalState m = shot(s);
        assertTrue(Examination.examine(m, 10, false, s).organs().stream().allMatch(o -> o == -1), "без снимка органы неизвестны");
        Examination.View v = Examination.examine(m, 0, false, s, 1 << BodyPart.CHEST.ordinal(), PatientTraits.NONE);
        assertEquals(3, v.organs().get(Organ.LUNGS.ordinal()));
        assertEquals(0, v.organs().get(Organ.HEART.ordinal()));
        assertEquals(-1, v.organs().get(Organ.LIVER.ordinal()), "живот не сканировали");
        PartView p = part(v, BodyPart.CHEST);
        assertTrue(p.has(PartView.FRACTURE) && p.has(PartView.BULLET) && !p.has(PartView.SUSPECT));
        assertTrue(p.lines().contains(new Examination.Line("@rpmedicine.word.scan_rib_fracture")));
    }

    @Test
    void causesNameTheLimb() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        assertEquals(new GameplayEffects.Causes(java.util.Set.of(), java.util.Set.of()), GameplayEffects.causes(m, PatientTraits.NONE, s));
        m.part(BodyPart.RIGHT_SHIN).fracture = Fracture.CLOSED;
        m.part(BodyPart.LEFT_HAND).fracture = Fracture.CLOSED;
        Examination.View v = Examination.examine(m, 0, false, s);
        assertEquals(List.of("leg_fracture_right"), v.slow());
        assertEquals(List.of("arm_fracture_left"), v.aim());
        m.down = MedicalState.Down.KNOCKDOWN;
        v = Examination.examine(m, 0, false, s);
        assertTrue(v.slow().isEmpty() && v.aim().isEmpty(), "у лежачего блока «Мешает» нет");
    }

    @Test
    void highlightsSuitablePlaces() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.part(BodyPart.LEFT_SHIN).wounds.add(new Wound(WoundType.CUT, 60));
        m.part(BodyPart.RIGHT_FOREARM).fracture = Fracture.CLOSED;
        Examination.View v = Examination.examine(m, 2, false, s);
        assertTrue(Examination.suits(TreatmentAction.BANDAGE, v, BodyPart.LEFT_SHIN));
        assertFalse(Examination.suits(TreatmentAction.BANDAGE, v, BodyPart.LEFT_THIGH), "бинт закрывает только свою часть");
        assertTrue(Examination.suits(TreatmentAction.TOURNIQUET, v, BodyPart.LEFT_THIGH), "жгут держит всё, что ниже");
        assertFalse(Examination.suits(TreatmentAction.TOURNIQUET, v, BodyPart.RIGHT_THIGH));
        assertTrue(Examination.suits(TreatmentAction.SPLINT, v, BodyPart.RIGHT_FOREARM));
        assertFalse(Examination.suits(TreatmentAction.SPLINT, v, BodyPart.RIGHT_HAND));
        assertTrue(Examination.suits(TreatmentAction.MORPHINE, v, BodyPart.HEAD), "на человека целиком — куда угодно");
    }

    @Test
    void causesRespectMedicineLevel() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.part(BodyPart.RIGHT_SHIN).dislocated = true;
        m.panicSeconds = 30;
        Examination.View v0 = Examination.examine(m, 0, false, s);
        assertEquals(List.of("leg_fracture_right"), v0.slow(), "новичок не различает вывих от перелома");
        assertTrue(v0.aim().isEmpty(), "паника скрыта до ур. 2 при чужом осмотре");
        Examination.View v4 = Examination.examine(m, 4, false, s);
        assertEquals(List.of("leg_dislocation_right"), v4.slow());
        assertEquals(List.of("panic"), v4.aim());
    }

    @Test
    void organsVisibleWhenRetractedOrGm() {
        MedicalSettings s = settings();
        MedicalState m = shot(s);
        m.part(BodyPart.CHEST).surgery = BodyPartState.SurgeryStage.RETRACTED;
        Examination.View v = Examination.examine(m, 4, false, s, 0, PatientTraits.NONE, false);
        assertEquals(3, v.organs().get(Organ.LUNGS.ordinal()), "раскрытая грудь показывает лёгкие");
        assertEquals(-1, v.organs().get(Organ.LIVER.ordinal()), "закрытый живот остаётся серым");
        Examination.View vGm = Examination.examine(m, 0, false, s, 0, PatientTraits.NONE, true);
        assertEquals(3, vGm.organs().get(Organ.LUNGS.ordinal()));
        assertEquals(0, vGm.organs().get(Organ.LIVER.ordinal()), "ГМ видит все органы без сканера");
    }

    @Test
    void suitsHighlightsSurgeryAndOnlyStump() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        Limbs.removePart(m, BodyPart.RIGHT_UPPER_ARM);
        Examination.View v = Examination.examine(m, 4, false, s);
        assertTrue(Examination.suits(TreatmentAction.INSTALL_PROSTHESIS, v, BodyPart.RIGHT_UPPER_ARM), "протез на культю");
        assertFalse(Examination.suits(TreatmentAction.INSTALL_PROSTHESIS, v, BodyPart.RIGHT_FOREARM), "не на отнятую часть ниже культи");
        assertFalse(Examination.suits(TreatmentAction.INSTALL_PROSTHESIS, v, BodyPart.RIGHT_HAND));

        m.part(BodyPart.LEFT_THIGH).surgery = BodyPartState.SurgeryStage.OPEN;
        v = Examination.examine(m, 4, false, s);
        assertTrue(Examination.suits(TreatmentAction.CLAMP, v, BodyPart.LEFT_THIGH));
        assertFalse(Examination.suits(TreatmentAction.INCISE, v, BodyPart.LEFT_THIGH));
    }

    @Test
    void universalProsthesesAndMixedArmsDisabled() {
        MedicalSettings s = settings();
        assertTrue(Limbs.fits(BodyPartState.Prosthesis.FOOT, BodyPart.RIGHT_SHIN), "протез стопы на голень");
        assertTrue(Limbs.fits(BodyPartState.Prosthesis.PEG_LEG, BodyPart.RIGHT_FOOT), "деревянная нога на стопу");
        assertFalse(Limbs.fits(BodyPartState.Prosthesis.FOOT, BodyPart.RIGHT_THIGH));

        MedicalState m = new MedicalState(s);
        Limbs.removePart(m, BodyPart.RIGHT_HAND);
        m.part(BodyPart.LEFT_UPPER_ARM).fracture = Fracture.CLOSED;
        assertTrue(GameplayEffects.compute(m, PatientTraits.NONE, s).armsDisabled, "нет одной кисти + сломана вторая рука");
    }

    @Test
    void forensicBlockShownForDownedBody() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        m.down = MedicalState.Down.KNOCKDOWN;
        m.downSeconds = 120;
        m.bloodVolume = m.normalBlood(s) * 0.5;
        m.part(BodyPart.CHEST).wounds.add(new Wound(WoundType.GUNSHOT, 70));
        Examination.View v = Examination.examine(m, 2, false, s);
        assertTrue(v.general().stream().anyMatch(l -> l.key().equals("forensic_title")));
        assertTrue(v.general().stream().anyMatch(l -> l.key().equals("forensic_down_recent")));
        assertTrue(v.general().stream().anyMatch(l -> l.key().equals("forensic_cause_blood")));
        assertTrue(v.general().stream().anyMatch(l -> l.key().equals("forensic_main_injury") && l.args()[0] == BodyPart.CHEST.ordinal()));
    }
}
