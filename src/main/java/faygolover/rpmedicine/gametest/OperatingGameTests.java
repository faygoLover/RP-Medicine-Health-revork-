package faygolover.rpmedicine.gametest;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.capability.MedicalNbt;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Diagnostics;
import faygolover.rpmedicine.core.InjuryProfile;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.core.Organs;
import faygolover.rpmedicine.core.WoundType;
import faygolover.rpmedicine.server.DamageHandler;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.DrugEffect;
import faygolover.rpmedicine.core.StepInput;
import faygolover.rpmedicine.hospital.HospitalService;
import faygolover.rpmedicine.item.OrganItem;
import faygolover.rpmedicine.item.SurgicalInstrumentItem;
import faygolover.rpmedicine.item.Wear;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.server.ActionManager;
import faygolover.rpmedicine.server.Medical;
import faygolover.rpmedicine.server.MinigameService;
import faygolover.rpmedicine.server.SurgeryService;
import faygolover.rpmedicine.server.TreatmentService;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import static faygolover.rpmedicine.gametest.MedicalGameTests.T;
import static faygolover.rpmedicine.gametest.MedicalGameTests.noDeath;
import static faygolover.rpmedicine.gametest.MedicalGameTests.player;
import static faygolover.rpmedicine.gametest.MedicalGameTests.remove;
import static faygolover.rpmedicine.gametest.MedicalGameTests.state;

/** Сценарии третьего этапа «Операционная» (п. 13 ТЗ третьего этапа). */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class OperatingGameTests {
    private OperatingGameTests() {}

    /** Огнестрел в живот — урон органу; сканер, лаборатория, команда, сохранение. Своя пачка: меняет общий шанс. */
    @GameTest(template = T, batch = "organs", timeoutTicks = 100)
    public static void gunshotDamagesOrganScannerSeesIt(GameTestHelper h) {
        noDeath(false);
        MedicalSettings s = MedicalSettings.get();
        double chance = s.gunshotOrganChance;
        s.gunshotOrganChance = 1.0;
        try {
            ServerPlayer p = player(h, 2.5, 2.5);
            MedicalState m = state(p);
            InjuryProfile gun = new InjuryProfile("test/gunshot", WoundType.GUNSHOT, InjuryProfile.Location.HIT_POINT);
            DamageHandler.applyInjury(p, m, gun, 8, BodyPart.ABDOMEN, 0, null);
            h.assertTrue(Organs.worst(m) > 0, "орган задет");
            Organ hit = null;
            for (Organ o : Organ.VALUES) if (m.organ(o) > 0) hit = o;
            h.assertTrue(hit != null && hit.part == BodyPart.ABDOMEN, "орган живота");
            var words = Diagnostics.scanPart(m, BodyPart.ABDOMEN);
            Organ found = hit;
            h.assertTrue(words.stream().anyMatch(w -> w.startsWith("scan_" + found.id + "_")), "сканер видит: " + words);
            // Сохранение и чтение.
            MedicalState copy = new MedicalState(s);
            MedicalNbt.read(copy, MedicalNbt.write(m), s);
            h.assertTrue(Math.abs(copy.organ(hit) - m.organ(hit)) < 0.01, "органы сохраняются");
            // Команда ГМа.
            h.assertTrue(MedicalGameTests.command(h, "rpmedicine set " + p.getGameProfile().getName() + " organ heart 55") == 1, "set organ");
            h.assertTrue(m.organ(Organ.HEART) == 55, "сердце 55");
            h.assertTrue(Diagnostics.lab(m, s).troponin() > 14, "тропонин выше нормы");
            MedicalGameTests.command(h, "rpmedicine heal " + p.getGameProfile().getName());
            h.assertTrue(Organs.worst(m) == 0, "heal лечит органы");
            remove(h, p);
            h.succeed();
        } finally {
            s.gunshotOrganChance = chance;
        }
    }

    /** Операционный стол: аппарат ИВЛ и монитор; интубация без ларингоскопа нельзя, с ним — трубка стоит, SpO2 держится. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void intubationOnOperatingTable(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        HospitalGameTests.testBlocks();
        MedicalSettings s = MedicalSettings.get();
        BlockPos table = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().setBlockAndUpdate(table, Blocks.SMOOTH_STONE.defaultBlockState());
        ServerPlayer patient = player(h, 3.5, 2.5);
        ServerPlayer medic = player(h, 3.5, 3.5);
        h.assertTrue(HospitalService.onUseBlock(patient, table), "лечь на стол");
        var d = Medical.data(patient);
        HospitalService.tickPlayer(patient, d);
        h.assertTrue(d.onTable && table.equals(d.monitorPos), "на столе, стол — монитор");
        h.assertTrue(HospitalService.monitorPatient(h.getLevel(), table) == patient, "стол показывает пациента");
        StepInput in = new StepInput(0.5);
        HospitalService.applyConditions(d, in, s);
        h.assertTrue(in.ventilator && in.oxygen, "аппарат и кислород");
        // Пропофол: наркоз, дыхание угнетено.
        MedicalState m = state(patient);
        m.addEffect(DrugEffect.ANESTHESIA, 1, 0, 600);
        m.addEffect(DrugEffect.RESP_DEPRESSION, 0.6, 0, 600);
        m.down = MedicalState.Down.FAINT;
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new ItemStack(ModItems.ENDOTRACHEAL_TUBE.get(), 2));
        TreatmentService.startWithItem(medic, patient, 0, null);
        h.assertTrue(ActionManager.current(medic) == null, "без ларингоскопа не начать");
        medic.getInventory().setItem(5, new ItemStack(ModItems.LARYNGOSCOPE.get()));
        TreatmentService.startWithItem(medic, patient, 0, null);
        h.assertTrue(ActionManager.current(medic) != null, "интубация началась");
        h.runAfterDelay(300, () -> {
            h.assertTrue(m.intubated, "трубка стоит");
            h.assertTrue(medic.getInventory().getItem(0).getCount() == 1, "трубка потрачена");
            // Минута физиологии на столе под пропофолом.
            for (int i = 0; i < 60 * 20; i++) MedicalGameTests.tickPatients(patient);
            h.assertTrue(m.down == MedicalState.Down.FAINT && m.intubated, "под наркозом, трубка на месте");
            h.assertTrue(m.spo2 >= s.spo2Normal - 3, "на столе дышит аппарат, SpO2 " + m.spo2);
            remove(h, patient, medic);
            h.succeed();
        });
    }

    /** Операция на столе: маска и перчатки, место — стол; скальпель вскрывает живот и становится нестерильным. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void incisionOnOperatingTable(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        HospitalGameTests.testBlocks();
        MedicalSettings s = MedicalSettings.get();
        BlockPos table = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().setBlockAndUpdate(table, Blocks.SMOOTH_STONE.defaultBlockState());
        ServerPlayer patient = player(h, 3.5, 2.5);
        ServerPlayer medic = player(h, 3.5, 3.5);
        Medical.data(medic).skillOverride = 10;
        var scalpel = new ItemStack(ModItems.SCALPEL.get());
        // Без стола, маски и перчаток — «пол», заражение выше.
        var floor = SurgeryService.context(medic, patient, scalpel);
        h.assertTrue(SurgeryService.place(medic, patient) == SurgeryService.Place.FLOOR, "место — пол");
        h.assertTrue(Math.abs(floor.infectionFactor() - s.surgeryFloorInfection * s.surgeryNoMaskFactor * s.surgeryNoGlovesFactor) < 1e-6, "пол без маски и перчаток");
        h.assertTrue(HospitalService.onUseBlock(patient, table), "лечь на стол");
        medic.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.SURGICAL_MASK.get()));
        medic.getInventory().setItem(8, new ItemStack(ModItems.SURGICAL_GLOVES.get()));
        var ctx = SurgeryService.context(medic, patient, scalpel);
        h.assertTrue(Math.abs(ctx.infectionFactor() - s.surgeryTableInfection) < 1e-6 && ctx.successFactor() == s.surgeryTableSuccess, "стол, маска, перчатки: " + ctx);
        MedicalState m = state(patient);
        m.down = MedicalState.Down.FAINT;
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, scalpel);
        h.assertTrue(TreatmentService.startWithItem(medic, patient, 0, BodyPart.ABDOMEN), "вскрытие началось");
        h.runAfterDelay(250, () -> {
            var ps = m.part(BodyPart.ABDOMEN);
            h.assertTrue(ps.surgery == BodyPartState.SurgeryStage.OPEN, "живот вскрыт, было " + ps.surgery);
            h.assertTrue(Math.abs(ps.surgeryContamination - s.surgeryTableInfection) < 1e-6, "загрязнение операции по месту: " + ps.surgeryContamination);
            h.assertTrue(!SurgicalInstrumentItem.isSterile(medic.getInventory().getItem(0)), "скальпель нестерилен");
            // Сохранение хода операции.
            MedicalState copy = new MedicalState(s);
            MedicalNbt.read(copy, MedicalNbt.write(m), s);
            h.assertTrue(copy.part(BodyPart.ABDOMEN).surgery == ps.surgery && copy.part(BodyPart.ABDOMEN).wounds.stream().anyMatch(w -> w.surgical),
                    "операция сохраняется");
            remove(h, patient, medic);
            h.succeed();
        });
    }

    /** Операция — всегда мини-игра на сцене тела, даже в бою; хорошее качество — шаг сделан. */
    @GameTest(template = T, batch = "minigames", timeoutTicks = 200)
    public static void surgeryStepIsAlwaysMinigame(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        MedicalSettings.get().minigamesEnabled = true;
        ServerPlayer patient = player(h, 3.5, 2.5);
        ServerPlayer medic = player(h, 2.5, 2.5);
        Medical.data(medic).skillOverride = 10;
        MedicalState m = state(patient);
        m.down = MedicalState.Down.FAINT;
        // «Бой»: пациента только что ранили — обычное лечение шло бы прогресс-баром, операция — нет.
        patient.hurt(patient.damageSources().generic(), 1f);
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new ItemStack(ModItems.SCALPEL.get()));
        TreatmentService.startWithItem(medic, patient, 0, BodyPart.ABDOMEN);
        int session = MinigameService.currentSession(medic);
        h.assertTrue(session > 0, "разрез — мини-игра, даже в бою");
        h.runAfterDelay(50, () -> {
            MinigameService.onResult(medic, session, 0.95f);
            h.runAfterDelay(3, () -> {
                h.assertTrue(m.part(BodyPart.ABDOMEN).surgery == BodyPartState.SurgeryStage.OPEN, "вскрыто после мини-игры");
                MedicalSettings.get().minigamesEnabled = false;
                remove(h, patient, medic);
                h.succeed();
            });
        });
    }

    /** Изъятие органа: выбор органа, контейнер с органом у хирурга; пересадка обратно возвращает пустой контейнер. */
    @GameTest(template = T, timeoutTicks = 1200)
    public static void organRemovalAndTransplant(GameTestHelper h) {
        noDeath(true);
        MedicalGameTests.noErrors();
        ServerPlayer patient = player(h, 3.5, 2.5);
        ServerPlayer medic = player(h, 2.5, 2.5);
        Medical.data(medic).skillOverride = 10;
        MedicalState m = state(patient);
        m.down = MedicalState.Down.FAINT;
        m.part(BodyPart.CHEST).surgery = BodyPartState.SurgeryStage.RETRACTED;
        var inv = medic.getInventory();
        inv.selected = 0;
        inv.setItem(0, new ItemStack(ModItems.ORGAN_CONTAINER.get(), 2));
        // Связки режет скальпель — без него изъятие не начать.
        inv.setItem(7, new ItemStack(ModItems.SCALPEL.get()));
        // В груди два органа — сначала выбор, действия ещё нет.
        TreatmentService.startWithItem(medic, patient, 0, BodyPart.CHEST);
        h.assertTrue(ActionManager.current(medic) == null, "ждём выбора органа");
        TreatmentService.onOrganChoice(medic, patient.getId(), 0, BodyPart.CHEST, "lungs");
        h.assertTrue(ActionManager.current(medic) != null, "изъятие началось");
        h.runAfterDelay(500, () -> {
            h.assertTrue(!m.hasOrgan(Organ.LUNGS) && m.hasOrgan(Organ.HEART), "изъяты лёгкие");
            int organSlot = -1;
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ModItems.ORGAN.get())) organSlot = i;
            h.assertTrue(organSlot >= 0 && OrganItem.organ(inv.getItem(organSlot)) == Organ.LUNGS, "лёгкие в контейнере у хирурга");
            h.assertTrue(inv.getItem(0).getCount() == 1, "один контейнер потрачен");
            var organ = inv.getItem(organSlot).copy();
            inv.setItem(organSlot, ItemStack.EMPTY);
            inv.setItem(0, organ);
            inv.setItem(1, new ItemStack(ModItems.ORGAN_CONTAINER.get()));
            TreatmentService.startWithItem(medic, patient, 0, BodyPart.CHEST);
            h.assertTrue(ActionManager.current(medic) != null, "пересадка началась");
            h.runAfterDelay(600, () -> {
                h.assertTrue(m.hasOrgan(Organ.LUNGS), "лёгкие на месте");
                int containers = 0;
                for (int i = 0; i < inv.getContainerSize(); i++)
                    if (inv.getItem(i).is(ModItems.ORGAN_CONTAINER.get())) containers += inv.getItem(i).getCount();
                h.assertTrue(containers == 2, "пустой контейнер вернулся, было " + containers);
                remove(h, patient, medic);
                h.succeed();
            });
        });
    }

    /** Износ перчаток (замечание 09.10, И38): после шага у одного пациента на другом они грязные и хуже, чем без них. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void glovesGetDirtyBetweenPatients(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        ServerPlayer a = player(h, 3.5, 2.5);
        ServerPlayer b = player(h, 1.5, 2.5);
        ServerPlayer medic = player(h, 3.5, 3.5);
        var gloves = new ItemStack(ModItems.SURGICAL_GLOVES.get());
        medic.getInventory().setItem(8, gloves);
        var scalpel = new ItemStack(ModItems.SCALPEL.get());
        double clean = SurgeryService.context(medic, a, scalpel).infectionFactor();
        SurgeryService.stepDone(medic, a);
        h.assertTrue(!Wear.dirty(medic.getInventory().getItem(8)), "после шага у того же пациента — чистые");
        double other = SurgeryService.context(medic, b, scalpel).infectionFactor();
        h.assertTrue(Math.abs(other - clean * s.surgeryNoGlovesFactor * s.dirtyGlovesFactor) < 1e-6, "на другом пациенте — грязные: " + clean + " -> " + other);
        SurgeryService.stepDone(medic, b);
        h.assertTrue(Wear.dirty(medic.getInventory().getItem(8)) && !SurgeryService.hasGloves(medic),
                "перчатки помечены грязными");
        remove(h, a, b, medic);
        h.succeed();
    }
}
