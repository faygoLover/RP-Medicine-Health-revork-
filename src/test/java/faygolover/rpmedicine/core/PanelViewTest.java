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
        assertFalse(Limbs.fits(BodyPartState.Prosthesis.PEG_LEG, BodyPart.RIGHT_FOOT), "деревянная нога не ставится на стопу");
        assertTrue(Limbs.fits(BodyPartState.Prosthesis.PEG_LEG, BodyPart.RIGHT_SHIN), "деревянная нога на голень");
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

    @Test
    void fullScarsHalveMaxIntegrity() {
        MedicalSettings s = settings();
        BodyPartState ps = new BodyPartState(BodyPart.RIGHT_UPPER_ARM);
        Scars.set(ps, 100);
        assertEquals(50.0, ps.maxIntegrity(), 1e-6, "100% шрамов = 50% максимума");
    }

    @Test
    void gmNoOverflowAndCombatOverflowSkipsMissing() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        InjuryProfile gm = new InjuryProfile("command/bruise", WoundType.BRUISE, InjuryProfile.Location.HIT_POINT);
        gm.overflow = false;
        Injuries.apply(m, gm, 40, BodyPart.RIGHT_UPPER_ARM, 0, PatientTraits.NONE, new java.util.SplittableRandom(1), s);
        for (BodyPartState ps : m.parts) {
            if (ps.part != BodyPart.RIGHT_UPPER_ARM)
                assertTrue(ps.wounds.isEmpty(), "GM bruise без overflow не должен попадать в " + ps.part);
        }

        // Перелив урона в бою не должен ставить ушибы на ампутированную конечность с протезом.
        Limbs.removePart(m, BodyPart.LEFT_THIGH);
        m.part(BodyPart.LEFT_THIGH).prosthesis = BodyPartState.Prosthesis.PEG_LEG;
        InjuryProfile combat = new InjuryProfile("test/bruise", WoundType.BRUISE, InjuryProfile.Location.HIT_POINT);
        Injuries.apply(m, combat, 50, BodyPart.RIGHT_THIGH, 0, PatientTraits.NONE, new java.util.SplittableRandom(2), s);
        for (BodyPart p : BodyPart.leg(BodyPart.Side.LEFT)) {
            assertTrue(m.part(p).wounds.isEmpty(), "перелив не должен ранить отсутствующую часть/протез " + p);
        }
    }

    @Test
    void prosthesisLosesDurabilityAndBreaksWithoutWounds() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        Limbs.removePart(m, BodyPart.RIGHT_UPPER_ARM);
        BodyPartState stump = m.part(BodyPart.RIGHT_UPPER_ARM);
        stump.prosthesis = BodyPartState.Prosthesis.HOOK;
        stump.prosthesisDurability = 100;
        assertFalse(Limbs.handGone(m, BodyPart.Side.RIGHT));

        InjuryProfile hit = new InjuryProfile("test/bruise", WoundType.BRUISE, InjuryProfile.Location.HIT_POINT);
        Injuries.Report rep1 = Injuries.hitPart(m, BodyPart.RIGHT_HAND, 10, hit, PatientTraits.NONE, new java.util.SplittableRandom(1), s);
        assertTrue(rep1.has(Injuries.Outcome.PROSTHESIS_HIT));
        assertTrue(stump.wounds.isEmpty(), "протез не получает ушиб");
        assertTrue(m.part(BodyPart.RIGHT_HAND).wounds.isEmpty());
        assertTrue(stump.prosthesisDurability < 100 && stump.prosthesisDurability > 0);

        // Добиваем протез до поломки.
        Injuries.Report rep2 = Injuries.hitPart(m, BodyPart.RIGHT_FOREARM, 40, hit, PatientTraits.NONE, new java.util.SplittableRandom(2), s);
        assertTrue(rep2.has(Injuries.Outcome.PROSTHESIS_BROKEN));
        assertTrue(stump.prosthesisBroken());
        assertTrue(Limbs.handGone(m, BodyPart.Side.RIGHT), "сломанный крюк не работает");
        assertEquals("prosthesis_broken_first", Treatments.check(m, BodyPart.RIGHT_UPPER_ARM, TreatmentAction.INSTALL_PROSTHESIS, s,
                new Treatments.Prosthetic(BodyPartState.Prosthesis.HOOK)), "сначала нужно снять обломок");
    }

    @Test
    void palpationRevealsClosedFractureBulletExitAndSimilarWounds() {
        MedicalSettings s = settings();
        MedicalState m = new MedicalState(s);
        BodyPartState leg = m.part(BodyPart.LEFT_THIGH);
        leg.fracture = Fracture.CLOSED;
        leg.bullets = 1;
        Wound shot = new Wound(WoundType.GUNSHOT, 30);
        shot.entries = 1;
        shot.exits = 1;
        leg.wounds.add(shot);

        // Осмотр себя: закрытый перелом виден сразу.
        PartView selfView = part(Examination.examine(m, 2, true, s, 0, 0, PatientTraits.NONE, false), BodyPart.LEFT_THIGH);
        assertTrue(selfView.has(PartView.FRACTURE), "себе закрытый перелом виден");

        // Врач уровня 3 без пальпации: не видит закрытый перелом, пулю, выходное и точный тип раны.
        PartView eye3 = part(Examination.examine(m, 3, false, s, 0, 0, PatientTraits.NONE, false), BodyPart.LEFT_THIGH);
        assertFalse(eye3.has(PartView.FRACTURE), "врач на глаз не видит закрытый перелом");
        assertFalse(eye3.has(PartView.BULLET), "врач на глаз не видит пулю внутри");
        assertEquals(-1, eye3.marks().get(0).type(), "на глаз ур. 3 огнестрел не отличим от похожих ран");
        assertFalse(eye3.marks().get(0).has(Mark.THROUGH), "на глаз выходное отверстие не видно");

        // Врач уровня 6 на глаз отличает тип раны, но всё равно не видит закрытый перелом и пулю без пальпации.
        PartView eye6 = part(Examination.examine(m, 6, false, s, 0, 0, PatientTraits.NONE, false), BodyPart.LEFT_THIGH);
        assertEquals(WoundType.GUNSHOT.ordinal(), eye6.marks().get(0).type(), "опытный медик различает рану на глаз");
        assertFalse(eye6.has(PartView.FRACTURE));
        assertFalse(eye6.has(PartView.BULLET));

        // После пальпации врач уровня 3 видит и перелом, и пулю, и выходное, и тип раны.
        PartView palp3 = part(Examination.examine(m, 3, false, s, 0, 1 << BodyPart.LEFT_THIGH.ordinal(), PatientTraits.NONE, false), BodyPart.LEFT_THIGH);
        assertTrue(palp3.has(PartView.FRACTURE));
        assertTrue(palp3.has(PartView.BULLET));
        assertEquals(WoundType.GUNSHOT.ordinal(), palp3.marks().get(0).type());
        assertTrue(palp3.has(PartView.BULLET));
        assertTrue(palp3.marks().get(0).has(Mark.THROUGH));
    }

    @Test
    void corpseHarvestHighlightAndFreshness() {
        MedicalSettings s = settings();
        MedicalState m = shot(s);
        Autopsy.die(m);
        Examination.View v = Autopsy.examine(m, 4, s, 0, false, new Autopsy.Death("blood", 0), 2);
        assertTrue(Examination.suits(TreatmentAction.SCANNER, v, BodyPart.CHEST), "сканер подходит к трупу");
        assertTrue(Examination.suits(TreatmentAction.TWEEZERS, v, BodyPart.CHEST), "пинцет подходит к пуле в трупе");
        assertTrue(Examination.suits(TreatmentAction.INCISE, v, BodyPart.ABDOMEN), "скальпель подходит для вскрытия трупа");
        assertTrue(Examination.suits(TreatmentAction.BLOOD_COLLECT, v, BodyPart.CHEST), "забор крови доступен на трупе");
        assertFalse(Examination.suits(TreatmentAction.BANDAGE, v, BodyPart.CHEST), "бинт на трупе не подсвечивается");
        assertFalse(Examination.suits(TreatmentAction.MORPHINE, v, BodyPart.HEAD), "лекарства на трупе не подсвечиваются");

        // Окна свежести
        assertNull(Autopsy.harvestCheck(m, BodyPart.CHEST, TreatmentAction.BLOOD_COLLECT, 0.25, s));
        assertEquals("corpse_blood_clotted", Autopsy.harvestCheck(m, BodyPart.CHEST, TreatmentAction.BLOOD_COLLECT, 1.0, s));
        assertNull(Autopsy.harvestCheck(m, BodyPart.CHEST, TreatmentAction.BLOOD_SAMPLE, 3.0, s));
        assertEquals("corpse_blood_clotted", Autopsy.harvestCheck(m, BodyPart.CHEST, TreatmentAction.BLOOD_SAMPLE, 8.0, s));
        assertFalse(Autopsy.organSpoiled(m, 1.5));
        assertTrue(Autopsy.organSpoiled(m, 3.0));
        assertFalse(Autopsy.limbSpoiled(m, 3.0));
        assertTrue(Autopsy.limbSpoiled(m, 5.0));

        // Замёрзший труп сохраняется дольше
        m.bodyTemp = 25;
        assertNull(Autopsy.harvestCheck(m, BodyPart.CHEST, TreatmentAction.BLOOD_COLLECT, 1.5, s));
        assertFalse(Autopsy.organSpoiled(m, 5.0));
        assertFalse(Autopsy.limbSpoiled(m, 10.0));
    }
}
