package faygolover.rpmedicine.gametest;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.StepInput;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.hospital.HospitalBlocks;
import faygolover.rpmedicine.hospital.HospitalFunction;
import faygolover.rpmedicine.hospital.HospitalService;
import faygolover.rpmedicine.server.CarryService;
import faygolover.rpmedicine.server.Medical;
import faygolover.rpmedicine.server.StubService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

import static faygolover.rpmedicine.gametest.MedicalGameTests.T;
import static faygolover.rpmedicine.gametest.MedicalGameTests.noDeath;
import static faygolover.rpmedicine.gametest.MedicalGameTests.player;
import static faygolover.rpmedicine.gametest.MedicalGameTests.remove;
import static faygolover.rpmedicine.gametest.MedicalGameTests.state;
import static faygolover.rpmedicine.gametest.MedicalGameTests.tickPatients;

/**
 * Сценарии второго этапа «Госпиталь» (п. 14 ТЗ второго этапа). Чужих модов с мебелью на тестовом
 * сервере нет, поэтому функции госпиталя назначаются ванильным блокам.
 */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class HospitalGameTests {
    private HospitalGameTests() {}

    /** Койка — белая шерсть, монитор — наблюдатель, стойка — железная решётка, кислород — котёл, операционный стол — гладкий камень. */
    static void testBlocks() {
        HospitalBlocks.set(Map.of(
                HospitalFunction.BED, List.of("minecraft:white_wool"),
                HospitalFunction.MONITOR, List.of("minecraft:observer"),
                HospitalFunction.IV_STAND, List.of("minecraft:iron_bars"),
                HospitalFunction.LAB, List.of("minecraft:crafting_table"),
                HospitalFunction.STERILIZER, List.of("minecraft:furnace"),
                HospitalFunction.OXYGEN, List.of("minecraft:cauldron"),
                HospitalFunction.OPERATING_TABLE, List.of("minecraft:smooth_stone"),
                HospitalFunction.RESTRAINT_TABLE, List.of("minecraft:iron_block")), Map.of());
    }

    private static MedicalData data(ServerPlayer p) {
        return Medical.data(p);
    }

    /** Лечь на койку, поза и хитбокс, ускорение, монитор, встать приседанием. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void bedLieDownMonitorStandUp(GameTestHelper h) {
        noDeath(false);
        testBlocks();
        BlockPos bed = h.absolutePos(new BlockPos(2, 1, 2));
        // Монитор вплотную к койке (замечание живого теста 10: только соседняя койка).
        BlockPos monitor = h.absolutePos(new BlockPos(1, 1, 2));
        BlockPos oxygen = h.absolutePos(new BlockPos(2, 1, 4));
        h.getLevel().setBlockAndUpdate(bed, Blocks.WHITE_WOOL.defaultBlockState());
        h.getLevel().setBlockAndUpdate(monitor, Blocks.OBSERVER.defaultBlockState());
        h.getLevel().setBlockAndUpdate(oxygen, Blocks.CAULDRON.defaultBlockState());
        ServerPlayer p = player(h, 3.5, 2.5);
        h.assertTrue(HospitalService.onUseBlock(p, bed), "ПКМ по койке пустой рукой — лечь");
        h.assertTrue(bed.equals(data(p).bedPos), "игрок на койке");
        h.assertTrue(Math.abs(p.getY() - (bed.getY() + 1.0)) < 0.01, "лежит на верхней грани койки, y=" + p.getY());
        for (int i = 0; i < MedicalSettings.get().stepTicks; i++) tickPatients(p);
        h.assertTrue(p.getForcedPose() == Pose.SLEEPING, "поза на спине (сна), было " + p.getForcedPose());
        p.setPose(Pose.SLEEPING);
        h.assertTrue(Math.abs(p.getBbHeight() - 0.6f) < 0.01 && Math.abs(p.getBbWidth() - 0.6f) < 0.01,
                "хитбокс лежачего на койке 0,6, был " + p.getBbWidth() + "×" + p.getBbHeight());

        StepInput in = new StepInput(0.5);
        HospitalService.applyConditions(data(p), in, MedicalSettings.get());
        h.assertTrue(in.healFactor == MedicalSettings.get().bedHealFactor && in.brainRecoveryFactor == MedicalSettings.get().bedBrainRecoveryFactor,
                "койка ускоряет заживление и мозг");

        HospitalService.tickPlayer(p, data(p));
        h.assertTrue(monitor.equals(data(p).monitorPos), "монитор рядом с койкой найден");
        h.assertTrue(HospitalService.monitorPatient(h.getLevel(), monitor) == p, "монитор показывает этого пациента");
        StepInput in2 = new StepInput(0.5);
        HospitalService.applyConditions(data(p), in2, MedicalSettings.get());
        h.assertTrue(in2.oxygen, "источник кислорода рядом с койкой");

        // Вторым на занятую койку не лечь.
        ServerPlayer other = player(h, 1.5, 2.5);
        HospitalService.onUseBlock(other, bed);
        h.assertTrue(data(other).bedPos == null, "занятая койка");

        p.setShiftKeyDown(true);
        HospitalService.tickPlayer(p, data(p));
        h.assertTrue(data(p).bedPos == null, "присел — встал");
        h.assertTrue(p.blockPosition().distManhattan(bed) <= 2 && !p.blockPosition().equals(bed), "стоит рядом с койкой");
        remove(h, p, other);
        h.succeed();
    }

    /** Стол с фиксацией: медик фиксирует пациента в сознании, тот не встаёт и не действует руками; освободить — встаёт. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void restraintTableHoldsPatient(GameTestHelper h) {
        noDeath(false);
        testBlocks();
        BlockPos table = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().setBlockAndUpdate(table, Blocks.IRON_BLOCK.defaultBlockState());
        ServerPlayer p = player(h, 3.5, 2.5);
        ServerPlayer medic = player(h, 1.5, 2.5);
        h.assertTrue(HospitalService.onUseBlock(p, table), "лечь на стол");
        h.assertTrue(HospitalService.onRestraintTable(p), "стол с фиксацией распознан");
        var restrain = new faygolover.rpmedicine.network.PanelActionPacket(p.getId(), faygolover.rpmedicine.network.PanelActionPacket.Kind.RESTRAIN,
                faygolover.rpmedicine.core.BodyPart.CHEST, -1);
        faygolover.rpmedicine.server.PanelActions.handle(medic, restrain);
        MedicalState m = state(p);
        h.assertTrue(m.restrained, "зафиксирован");
        HospitalService.tickPlayer(p, data(p));
        h.assertTrue(data(p).onTable, "стол работает как операционный");
        h.assertTrue(faygolover.rpmedicine.core.Treatments.check(m, faygolover.rpmedicine.core.BodyPart.HEAD,
                faygolover.rpmedicine.core.TreatmentAction.AIRWAY, MedicalSettings.get()) == null, "зафиксированному в сознании воздуховод можно");
        p.setShiftKeyDown(true);
        HospitalService.tickPlayer(p, data(p));
        h.assertTrue(table.equals(data(p).bedPos), "зафиксированный не встаёт");
        faygolover.rpmedicine.server.PanelActions.handle(medic, restrain);
        h.assertTrue(!m.restrained, "освобождён");
        HospitalService.tickPlayer(p, data(p));
        h.assertTrue(data(p).bedPos == null, "освобождённый встаёт");
        remove(h, p, medic);
        h.succeed();
    }

    /** Несущий кладёт лежачего на койку; поднятый с койки — уже не на ней. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void carryDownedOntoBed(GameTestHelper h) {
        noDeath(false);
        testBlocks();
        BlockPos bed = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().setBlockAndUpdate(bed, Blocks.WHITE_WOOL.defaultBlockState());
        ServerPlayer medic = player(h, 3.5, 3.5);
        ServerPlayer patient = player(h, 3.5, 4.5);
        state(patient).down = MedicalState.Down.FAINT;
        state(patient).painShock = true;
        h.assertTrue(CarryService.pickUp(medic, patient), "поднял");
        h.assertTrue(HospitalService.onUseBlock(medic, bed), "ПКМ по койке с телом");
        h.assertTrue(bed.equals(data(patient).bedPos), "пациент на койке");
        h.assertTrue(!patient.isPassenger() && !CarryService.isCarrying(medic), "несущий больше не несёт");
        // Подняли снова — уже не на койке.
        h.assertTrue(CarryService.pickUp(medic, patient), "поднял с койки");
        HospitalService.tickPlayer(patient, data(patient));
        h.assertTrue(data(patient).bedPos == null, "унесли с койки");
        CarryService.dropCarried(medic);
        remove(h, medic, patient);
        h.succeed();
    }

    /** Выход на койке в сознании оставляет заглушку на койке; при входе игрок снова на ней. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void logoutOnBedLeavesStubOnBed(GameTestHelper h) {
        noDeath(false);
        testBlocks();
        BlockPos bed = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().setBlockAndUpdate(bed, Blocks.WHITE_WOOL.defaultBlockState());
        ServerPlayer p = player(h, 3.5, 2.5);
        HospitalService.onUseBlock(p, bed);
        StubService.onLogout(p);
        List<BodyStubEntity> stubs = h.getLevel().getEntitiesOfClass(BodyStubEntity.class, new net.minecraft.world.phys.AABB(bed).inflate(2));
        h.assertTrue(stubs.size() == 1, "заглушка осталась, было " + stubs.size());
        BodyStubEntity stub = stubs.get(0);
        h.assertTrue(bed.equals(stub.bedPos()), "заглушка на койке");
        h.assertTrue(HospitalService.isOnBed(stub), "тело числится на койке (его покажет монитор)");
        h.runAfterDelay(3, () -> {
            StubService.onLogin(p);
            h.assertTrue(stub.isRemoved(), "заглушка исчезла");
            h.assertTrue(bed.equals(data(p).bedPos), "игрок снова на койке");
            remove(h, p);
            h.succeed();
        });
    }

    /** Забор крови у донора: пакет подписан его группой; переливание; порча вне холодильника. */
    @GameTest(template = T, timeoutTicks = 2400)
    public static void bloodDonationAndTransfusion(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        ServerPlayer medic = player(h, 3.5, 3.5);
        ServerPlayer donor = player(h, 2.5, 3.5);
        ServerPlayer patient = player(h, 4.5, 3.5);
        state(donor).bloodType = faygolover.rpmedicine.core.BloodType.A_POS;
        state(patient).bloodType = faygolover.rpmedicine.core.BloodType.O_POS;
        state(patient).bloodVolume = 3500;
        double donorBefore = state(donor).bloodVolume;
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.EMPTY_BLOOD_BAG.get(), 2));
        h.assertTrue(faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, donor, 0, null), "забор начался");
        h.runAfterDelay(1150, () -> {
            h.assertTrue(state(donor).bloodVolume <= donorBefore - 449, "у донора взяли 450 мл");
            int slot = -1;
            for (int i = 0; i < medic.getInventory().getContainerSize(); i++)
                if (medic.getInventory().getItem(i).is(faygolover.rpmedicine.registry.ModItems.BLOOD_BAG.get())) slot = i;
            h.assertTrue(slot >= 0, "у медика полный пакет");
            var bag = medic.getInventory().getItem(slot);
            h.assertTrue(faygolover.rpmedicine.item.BloodBagItem.type(bag) == faygolover.rpmedicine.core.BloodType.A_POS, "пакет подписан группой донора");
            long now = h.getLevel().getGameTime();
            h.assertTrue(!faygolover.rpmedicine.item.BloodBagItem.isSpoiled(bag, now), "свежий");
            h.assertTrue(faygolover.rpmedicine.item.BloodBagItem.isSpoiled(bag, now + 3 * 72000), "вне холодильника за 3 часа испортился");
            var cold = bag.copy();
            faygolover.rpmedicine.item.BloodBagItem.setCold(cold, true, now);
            h.assertTrue(!faygolover.rpmedicine.item.BloodBagItem.isSpoiled(cold, now + 3 * 72000), "в холодильнике за 3 часа цел");
            h.assertTrue(!faygolover.rpmedicine.item.BloodBagItem.isSpoiled(cold, now + 8L * 24 * 72000), "в холодильнике порча стоит (решения 1.16)");
            // Переливание несовместимой крови (A+ → O+).
            medic.getInventory().selected = slot < 9 ? slot : 0;
            if (slot >= 9) {
                medic.getInventory().setItem(0, bag.copy());
                medic.getInventory().setItem(slot, net.minecraft.world.item.ItemStack.EMPTY);
            }
            int use = medic.getInventory().selected;
            h.assertTrue(faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, use, null), "переливание началось");
            h.runAfterDelay(400, () -> {
                MedicalState pm = state(patient);
                h.assertTrue(pm.bloodDripRemaining > 0 && pm.bloodDripType == faygolover.rpmedicine.core.BloodType.A_POS, "капает пакет A+");
                remove(h, medic, donor, patient);
                h.succeed();
            });
        });
    }

    /** Заражённая рана и антибиотик из датапака drugs: таблетка даёт эффект, инфекция спадает (−6 % в час). */
    @GameTest(template = T, timeoutTicks = 400)
    public static void infectionTreatedWithAntibiotic(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        ServerPlayer medic = player(h, 3.5, 3.5);
        ServerPlayer patient = player(h, 2.5, 3.5);
        MedicalState m = state(patient);
        var w = new faygolover.rpmedicine.core.Wound(faygolover.rpmedicine.core.WoundType.BURN, 30);
        w.infectionStage = faygolover.rpmedicine.core.Wound.Infection.INFECTED;
        w.infection = 50;
        m.part(faygolover.rpmedicine.core.BodyPart.LEFT_ARM).wounds.add(w);
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.AMOXICILLIN.get()));
        h.assertTrue(faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null), "дать таблетку");
        h.runAfterDelay(120, () -> {
            // Таблетка всасывается 1–2 минуты (решения, п. 1.16).
            faygolover.rpmedicine.core.Healing.fastForward(m, 150, MedicalSettings.get());
            h.assertTrue(m.hasEffect(faygolover.rpmedicine.core.DrugEffect.ANTIBIOTIC), "антибиотик действует");
            h.assertTrue(medic.getInventory().getItem(0).getDamageValue() == 1, "одна таблетка из банки потрачена");
            faygolover.rpmedicine.core.Healing.fastForward(m, 7 * 3600, MedicalSettings.get());
            h.assertTrue(!w.isInfected() || w.infection < 30, "под антибиотиком инфекция спадает (было 50), " + w.infection);
            remove(h, medic, patient);
            h.succeed();
        });
    }

    /** Приборы и лаборатория: гемоанализатор без ланцета не работает; шприц — пробирка; анализ на столе. */
    @GameTest(template = T, timeoutTicks = 2000)
    public static void diagnosticsAndLab(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        testBlocks();
        BlockPos lab = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(lab, Blocks.CRAFTING_TABLE.defaultBlockState());
        ServerPlayer medic = player(h, 2.5, 2.5);
        ServerPlayer patient = player(h, 3.5, 2.5);
        state(patient).bloodType = faygolover.rpmedicine.core.BloodType.O_POS;
        var inv = medic.getInventory();
        inv.selected = 0;
        inv.setItem(0, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.HEMOANALYZER.get()));
        faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null);
        h.assertTrue(faygolover.rpmedicine.server.ActionManager.current(medic) == null, "без ланцета гемоанализатор не запускается");
        inv.setItem(0, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.LANCET.get()));
        // Кровь набирается в пустую пробирку (проверка 05.10): без неё анализа не будет.
        inv.setItem(8, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.TEST_TUBE.get()));
        h.assertTrue(faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null), "забор в пробирку");
        h.runAfterDelay(140, () -> {
            h.assertTrue(!inv.contains(new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.LANCET.get())), "ланцет потрачен");
            int tube = -1;
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(faygolover.rpmedicine.registry.ModItems.BLOOD_SAMPLE.get())) tube = i;
            h.assertTrue(tube >= 0, "пробирка у медика");
            var sample = inv.getItem(tube).copy();
            h.assertTrue(patient.getName().getString().equals(faygolover.rpmedicine.server.LabService.patientName(sample)), "подписана пациентом");
            // Совместимость с пакетом во второй руке: A+ пациенту O+ нельзя.
            var bag = new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.BLOOD_BAG.get());
            faygolover.rpmedicine.item.BloodBagItem.fill(bag, faygolover.rpmedicine.core.BloodType.A_POS, h.getLevel().getGameTime(), "donor");
            var m = new MedicalState(MedicalSettings.get());
            faygolover.rpmedicine.capability.MedicalNbt.read(m, sample.getTag().getCompound("Medical"), MedicalSettings.get());
            var lines = faygolover.rpmedicine.server.LabService.report(sample, faygolover.rpmedicine.core.Diagnostics.lab(m, MedicalSettings.get()), bag);
            h.assertTrue(lines.stream().anyMatch(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("rpmedicine.lab.compat_no")), "лаборатория: пакет несовместим");
            int tubeSlot = tube;
            inv.setItem(tubeSlot, net.minecraft.world.item.ItemStack.EMPTY);
            inv.setItem(0, sample);
            inv.selected = 0;
            // Анализ — с уровня 3 (решения, п. 1.16).
            data(medic).skillOverride = 5;
            h.assertTrue(faygolover.rpmedicine.server.LabService.onUseBlock(medic, lab), "анализ на лабораторном столе начался");
            h.runAfterDelay(1250, () -> {
                h.assertTrue(!inv.getItem(0).is(faygolover.rpmedicine.registry.ModItems.BLOOD_SAMPLE.get()), "пробирка ушла в анализ");
                h.assertTrue(inv.contains(new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.DIRTY_TEST_TUBE.get())),
                        "после анализа осталась использованная пробирка");
                remove(h, medic, patient);
                h.succeed();
            });
        });
    }

    /** Пинцет: пуля извлечена, инструмент нестерилен, стерилизатор возвращает стерильность; вправление вывиха с панели. */
    @GameTest(template = T, timeoutTicks = 800)
    public static void tweezersSterilizerAndReduction(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        testBlocks();
        BlockPos sterilizer = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(sterilizer, Blocks.FURNACE.defaultBlockState());
        ServerPlayer medic = player(h, 2.5, 2.5);
        ServerPlayer patient = player(h, 3.5, 2.5);
        MedicalState m = state(patient);
        m.part(faygolover.rpmedicine.core.BodyPart.ABDOMEN).bullets = 1;
        m.part(faygolover.rpmedicine.core.BodyPart.ABDOMEN).wounds.add(new faygolover.rpmedicine.core.Wound(faygolover.rpmedicine.core.WoundType.GUNSHOT, 20));
        m.part(faygolover.rpmedicine.core.BodyPart.LEFT_ARM).dislocated = true;
        m.morphineSeconds = 900; // без шока от боли
        var inv = medic.getInventory();
        inv.selected = 0;
        inv.setItem(0, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.SURGICAL_TWEEZERS.get()));
        h.assertTrue(faygolover.rpmedicine.item.SurgicalInstrumentItem.isSterile(inv.getItem(0)), "новый пинцет стерилен");
        h.assertTrue(faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null), "извлечение началось");
        h.runAfterDelay(300, () -> {
            h.assertTrue(m.part(faygolover.rpmedicine.core.BodyPart.ABDOMEN).bullets == 0, "пуля извлечена");
            h.assertTrue(!faygolover.rpmedicine.item.SurgicalInstrumentItem.isSterile(inv.getItem(0)), "пинцет после раны нестерилен");
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(sterilizer), net.minecraft.core.Direction.UP, sterilizer, false);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                    medic, net.minecraft.world.InteractionHand.MAIN_HAND, sterilizer, hit));
            h.assertTrue(faygolover.rpmedicine.item.SurgicalInstrumentItem.isSterile(inv.getItem(0)), "стерилизатор");
            inv.setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
            faygolover.rpmedicine.server.TreatmentService.startHandAction(medic, patient, faygolover.rpmedicine.core.BodyPart.LEFT_ARM,
                    faygolover.rpmedicine.core.TreatmentAction.REDUCE, 4, 2);
            h.runAfterDelay(200, () -> {
                h.assertTrue(!m.part(faygolover.rpmedicine.core.BodyPart.LEFT_ARM).dislocated, "вывих вправлен");
                remove(h, medic, patient);
                h.succeed();
            });
        });
    }

    /** Мини-игра вне боя: качество из ответа клиента, слишком быстрый ответ — провал, отказ — прогресс-бар; в бою — сразу прогресс-бар. */
    @GameTest(template = T, batch = "minigames", timeoutTicks = 600)
    public static void minigameOutsideCombat(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        MedicalSettings.get().minigamesEnabled = true;
        ServerPlayer medic = player(h, 2.5, 2.5);
        ServerPlayer patient = player(h, 3.5, 2.5);
        MedicalState m = state(patient);
        var w = new faygolover.rpmedicine.core.Wound(faygolover.rpmedicine.core.WoundType.CUT, 20);
        m.part(faygolover.rpmedicine.core.BodyPart.LEFT_ARM).wounds.add(w);
        var inv = medic.getInventory();
        inv.selected = 0;
        inv.setItem(0, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.BANDAGE.get(), 4));
        faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null);
        int session = faygolover.rpmedicine.server.MinigameService.currentSession(medic);
        h.assertTrue(session > 0, "вне боя — мини-игра");
        // Ответ мгновенно — подделка: провал (повязка плохая).
        faygolover.rpmedicine.server.MinigameService.onResult(medic, session, 1f);
        h.runAfterDelay(40, () -> {
            h.assertTrue(w.isDressed() && w.dressingQuality < 0.75, "слишком быстрый ответ — ошибка, качество " + w.dressingQuality);
            w.removeDressing();
            faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null);
            int s2 = faygolover.rpmedicine.server.MinigameService.currentSession(medic);
            h.assertTrue(s2 > 0, "вторая мини-игра началась: действие " + faygolover.rpmedicine.server.ActionManager.current(medic)
                    + ", повязка " + w.dressing + ", бинтов " + inv.getItem(0));
            h.runAfterDelay(50, () -> {
                h.assertTrue(faygolover.rpmedicine.server.MinigameService.currentSession(medic) == s2,
                        "мини-игра ещё идёт, сейчас " + faygolover.rpmedicine.server.ActionManager.current(medic));
                faygolover.rpmedicine.server.MinigameService.onResult(medic, s2, 0.9f);
                h.runAfterDelay(40, () -> {
                    h.assertTrue(w.isDressed() && w.dressingQuality > 0.9, "хорошая мини-игра — хорошая повязка, " + w.dressingQuality);
                    w.removeDressing();
                    faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null);
                    int s3 = faygolover.rpmedicine.server.MinigameService.currentSession(medic);
                    faygolover.rpmedicine.server.MinigameService.onResult(medic, s3, -1f);
                    h.assertTrue(faygolover.rpmedicine.server.ActionManager.current(medic) != null
                            && faygolover.rpmedicine.server.MinigameService.currentSession(medic) < 0, "отказ — прогресс-бар");
                    faygolover.rpmedicine.server.ActionManager.cancel(medic, null);
                    // Бой: пациента только что ранили — сразу прогресс-бар.
                    patient.hurt(patient.damageSources().generic(), 1f);
                    faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null);
                    h.assertTrue(faygolover.rpmedicine.server.MinigameService.currentSession(medic) < 0
                            && faygolover.rpmedicine.server.ActionManager.current(medic) != null, "в бою — прогресс-бар");
                    MedicalSettings.get().minigamesEnabled = false;
                    remove(h, medic, patient);
                    h.succeed();
                });
            });
        });
    }

    /** Медкарта: привязка пустой карты, предложение после огнестрела, принять и отклонить, команда ГМа, файл на сервере. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void medcardProposalsAndGmFields(GameTestHelper h) {
        noDeath(false);
        ServerPlayer medic = player(h, 2.5, 2.5);
        ServerPlayer patient = player(h, 3.5, 2.5);
        var blank = new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.MEDCARD.get(), 3);
        medic.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, blank);
        blank.getItem().interactLivingEntity(blank, medic, patient, net.minecraft.world.InteractionHand.MAIN_HAND);
        var card = medic.getInventory().items.stream().filter(st -> faygolover.rpmedicine.item.MedcardItem.owner(st) != null).findFirst();
        h.assertTrue(card.isPresent() && patient.getUUID().equals(faygolover.rpmedicine.item.MedcardItem.owner(card.get())), "карта привязана к пациенту");
        h.assertTrue(medic.getMainHandItem().getCount() == 2, "из стопки ушла одна карта");

        // Огнестрел в ногу — мод предлагает запись (одну, даже если попаданий несколько).
        var rep = new faygolover.rpmedicine.core.Injuries.Report();
        var w = new faygolover.rpmedicine.core.Wound(faygolover.rpmedicine.core.WoundType.GUNSHOT, 20);
        rep.outcomes.add(faygolover.rpmedicine.core.Injuries.Outcome.WOUND);
        rep.wounds.add(w);
        faygolover.rpmedicine.server.MedcardHooks.injury(patient, rep, faygolover.rpmedicine.core.BodyPart.LEFT_LEG);
        faygolover.rpmedicine.server.MedcardHooks.injury(patient, rep, faygolover.rpmedicine.core.BodyPart.LEFT_LEG);
        var server = h.getLevel().getServer();
        var mc = faygolover.rpmedicine.medcard.MedcardStore.get(server, patient.getUUID());
        // Пока врач с медкартой не осмотрел — в карте ничего (замечание 65).
        h.assertTrue(mc.entries.isEmpty(), "без осмотра врачом записей нет");
        faygolover.rpmedicine.server.MedcardHooks.examined(medic, patient);
        h.assertTrue(mc.entries.size() == 1 && mc.entries.get(0).proposed && mc.entries.get(0).key.equals("gunshot"), "одно предложение «огнестрел»");
        int id = mc.entries.get(0).id;
        medic.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, card.get().copy());
        faygolover.rpmedicine.medcard.MedcardService.onAction(medic, new faygolover.rpmedicine.network.MedcardActionPacket(
                patient.getUUID(), faygolover.rpmedicine.network.MedcardActionPacket.Op.EDIT, id, "", List.of("Огнестрел левого бедра, пуля извлечена", "засада у моста", "хромота")));
        h.assertTrue(!mc.entries.get(0).proposed && mc.entries.get(0).text.startsWith("Огнестрел"), "правка принимает запись");
        h.assertTrue(mc.entries.get(0).consequences.equals("хромота") && mc.entries.get(0).circumstances.equals("засада у моста"),
                "обстоятельства и последствия");
        // Титул по форме: позывной, отдел, особые отметки.
        faygolover.rpmedicine.medcard.MedcardService.onAction(medic, faygolover.rpmedicine.network.MedcardActionPacket.set(patient.getUUID(), "callsign", "Скальпель"));
        faygolover.rpmedicine.medcard.MedcardService.onAction(medic, faygolover.rpmedicine.network.MedcardActionPacket.set(patient.getUUID(), "department", "health"));
        faygolover.rpmedicine.medcard.MedcardService.onAction(medic, faygolover.rpmedicine.network.MedcardActionPacket.set(patient.getUUID(), "marks", "5"));
        faygolover.rpmedicine.medcard.MedcardService.onAction(medic, faygolover.rpmedicine.network.MedcardActionPacket.set(patient.getUUID(), "height", "999"));
        h.assertTrue(mc.callsign.equals("Скальпель") && mc.department.equals("health") && mc.marks == 5, "поля титула");
        h.assertTrue(mc.height != 999, "рост с экрана не меняется — только ГМ");
        h.assertTrue(mc.cardNumber.length() == 4, "номер карты из четырёх цифр");
        faygolover.rpmedicine.medcard.MedcardService.propose(server, patient, "clinical_death", List.of(), "");
        int id2 = mc.entries.get(1).id;
        faygolover.rpmedicine.medcard.MedcardService.onAction(medic, new faygolover.rpmedicine.network.MedcardActionPacket(
                patient.getUUID(), faygolover.rpmedicine.network.MedcardActionPacket.Op.DECLINE, id2, "", List.of()));
        h.assertTrue(mc.entries.size() == 1, "отклонённое предложение удалено");
        // Без карты в руках — правка не проходит.
        medic.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        faygolover.rpmedicine.medcard.MedcardService.onAction(medic, new faygolover.rpmedicine.network.MedcardActionPacket(
                patient.getUUID(), faygolover.rpmedicine.network.MedcardActionPacket.Op.ADD, -1, "", List.of("чужая запись")));
        h.assertTrue(mc.entries.size() == 1, "без карты — нельзя");
        // ГМ меняет группу и вес.
        faygolover.rpmedicine.medcard.MedcardService.gmSet(server, patient.getUUID(), patient.getGameProfile().getName(), "blood_type", "ab-");
        faygolover.rpmedicine.medcard.MedcardService.gmSet(server, patient.getUUID(), patient.getGameProfile().getName(), "weight", "90");
        h.assertTrue(state(patient).bloodType == faygolover.rpmedicine.core.BloodType.AB_NEG && state(patient).weightKg == 90, "группа и вес — и в карте, и у персонажа");
        java.nio.file.Path file = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("rpmedicine/cards/" + patient.getUUID() + ".json");
        h.runAfterDelay(20, () -> {
            h.assertTrue(java.nio.file.Files.exists(file), "файл медкарты на сервере");
            remove(h, medic, patient);
            h.succeed();
        });
    }

    /** ГМ: уровень «Медицины» командой, журнал и сводка, история и график, панель (вылечить, поднять). */
    @GameTest(template = T, timeoutTicks = 300)
    public static void gmSkillStatsHistoryPanel(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        var server = h.getLevel().getServer();
        ServerPlayer gm = player(h, 1.5, 1.5);
        ServerPlayer medic = player(h, 2.5, 2.5);
        ServerPlayer patient = player(h, 3.5, 2.5);
        // Тестовый сервер даёт операторам уровень 0 — задаём уровень явно.
        server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(gm.getGameProfile(), 4, false));
        // /rpmedicine skill убран (уровень — /rpcore skill): с RP Perks — через Core, без него — свой уровень мода.
        if (!faygolover.rpmedicine.integration.CoreCompat.setMedicine(medic, 6)) data(medic).skillOverride = 6;
        h.assertTrue(Medical.medicineLevel(medic) == 6, "уровень «Медицины» 6, было " + Medical.medicineLevel(medic));
        // Лечение попадает в журнал.
        m(patient).part(faygolover.rpmedicine.core.BodyPart.LEFT_ARM).wounds.add(new faygolover.rpmedicine.core.Wound(faygolover.rpmedicine.core.WoundType.CUT, 20));
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.BANDAGE.get(), 2));
        faygolover.rpmedicine.server.TreatmentService.startWithItem(medic, patient, 0, null);
        // История: снимки раз в 10 секунд.
        for (int i = 0; i < 3; i++) faygolover.rpmedicine.stats.History.record(patient.getServer(), patient.getUUID(), m(patient));
        h.runAfterDelay(120, () -> {
            var summary = faygolover.rpmedicine.stats.StatsService.summary(server, medic.getUUID(), medic.getGameProfile().getName(), 1);
            h.assertTrue(summary.stream().anyMatch(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("rpmedicine.stats.treat_given") && tc.getArgs().length > 0 && ((Integer) tc.getArgs()[0]) >= 1), "в сводке медика есть лечение");
            var graph = faygolover.rpmedicine.stats.History.graph(patient.getUUID(), "p");
            h.assertTrue(graph.size() == 8, "график: заголовок и 7 показателей, было " + graph.size());
            // Панель ГМа: тяжёлый пациент — поднять, затем вылечить.
            m(patient).bloodVolume = 1500;
            m(patient).down = MedicalState.Down.KNOCKDOWN;
            h.assertTrue(faygolover.rpmedicine.server.GmPanelService.colorOf(patient) == 3, "цвет «лежит»");
            faygolover.rpmedicine.server.GmPanelService.onAction(gm, new faygolover.rpmedicine.network.GmActionPacket(patient.getUUID(),
                    faygolover.rpmedicine.network.GmActionPacket.Action.REVIVE));
            h.assertTrue(!m(patient).isDown(), "поднят");
            faygolover.rpmedicine.server.GmPanelService.onAction(gm, new faygolover.rpmedicine.network.GmActionPacket(patient.getUUID(),
                    faygolover.rpmedicine.network.GmActionPacket.Action.HEAL));
            h.assertTrue(m(patient).isQuiet(MedicalSettings.get()), "вылечен");
            // Не оператор — действия не проходят.
            m(patient).bloodVolume = 3000;
            faygolover.rpmedicine.server.GmPanelService.onAction(medic, new faygolover.rpmedicine.network.GmActionPacket(patient.getUUID(),
                    faygolover.rpmedicine.network.GmActionPacket.Action.HEAL));
            h.assertTrue(m(patient).bloodVolume == 3000, "не оператор — нельзя");
            faygolover.rpmedicine.integration.CoreCompat.setMedicine(medic, -1);
            data(medic).skillOverride = -1;
            server.getPlayerList().getOps().remove(gm.getGameProfile());
            remove(h, gm, medic, patient);
            h.succeed();
        });
    }

    private static MedicalState m(ServerPlayer p) {
        return state(p);
    }

    /** Капельница идёт на ходу, пока рядом стойка. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void ivStandLetsDripRunWhileMoving(GameTestHelper h) {
        noDeath(false);
        testBlocks();
        BlockPos stand = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().setBlockAndUpdate(stand, Blocks.IRON_BARS.defaultBlockState());
        ServerPlayer p = player(h, 3.5, 2.5);
        MedicalState m = state(p);
        m.salineDripRemaining = 500;
        m.salineDripRate = 5;
        HospitalService.tickPlayer(p, data(p));
        h.assertTrue(data(p).nearIvStand, "стойка рядом найдена");
        StepInput in = new StepInput(0.5);
        in.still = false;
        HospitalService.applyConditions(data(p), in, MedicalSettings.get());
        h.assertTrue(in.still, "со стойкой капельница не требует стоять на месте");
        remove(h, p);
        h.succeed();
    }

    /** Своя стойка капельницы (замечание 35): пакет капает через катетер; отошёл дальше шланга — катетер вырван, рана. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void ivStandHoseDripAndTear(GameTestHelper h) {
        noDeath(false);
        BlockPos pos = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().setBlockAndUpdate(pos, faygolover.rpmedicine.registry.ModBlocks.IV_STAND.get().defaultBlockState());
        var be = (faygolover.rpmedicine.hospital.IvStandBlockEntity) h.getLevel().getBlockEntity(pos);
        h.assertTrue(be != null && be.hang(new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.SALINE.get())), "пакет повешен");
        ServerPlayer p = player(h, 3.5, 2.5);
        MedicalState m = state(p);
        m.catheterPart = faygolover.rpmedicine.core.BodyPart.RIGHT_ARM.ordinal();
        be.link(p, m.catheterPart);
        for (int i = 0; i < 10; i++) be.serverTick();
        h.assertTrue(m.salineDripRemaining > 0, "капает со стойки");
        p.teleportTo(p.getX() + 8, p.getY(), p.getZ());
        for (int i = 0; i < 10; i++) be.serverTick();
        h.assertTrue(m.catheterPart < 0 && !be.linked() && m.salineDripRemaining == 0, "катетер вырван, капельница остановлена");
        h.assertTrue(!m.part(faygolover.rpmedicine.core.BodyPart.RIGHT_ARM).wounds.isEmpty(), "рана на руке");
        h.assertTrue(be.kind(0) == faygolover.rpmedicine.hospital.IvStandBlockEntity.SALINE, "недокапавшее осталось в пакете");
        remove(h, p);
        h.succeed();
    }

    /**
     * Голод и жажда: с 0.3.0 их ведёт RP Culinary (через RP Core). Без него — ванильная сытость, воды нет (или LSO);
     * /rptime прокручивает и вышедших. С ним — Medicine берёт сытость, воду, нутриенты и вес у него.
     */
    @GameTest(template = T, timeoutTicks = 100)
    public static void hungerThirstAndFoodCommand(GameTestHelper h) {
        noDeath(false);
        MedicalSettings s = MedicalSettings.get();
        ServerPlayer p = player(h, 2.5, 2.5);
        MedicalState m = state(p);
        if (faygolover.rpmedicine.integration.Integrations.lso()) {
            lsoThirstAndFood(h, p, m, s);
            return;
        }
        if (faygolover.rpmedicine.integration.CoreNutrition.provider() != null) {
            culinaryBridge(h, p, m, s);
            return;
        }
        StepInput in = new StepInput(3600);
        faygolover.rpmedicine.server.SurvivalService.prepareStep(p, data(p), in, 0);
        h.assertTrue(in.hydration == 1.0 && in.satiety == 1.0 && m.thirst == 100, "без мода питания и LSO — сыт и напоен");
        h.assertFalse(m.nutritionKnown, "без мода питания нутриенты неизвестны");
        // /rptime … food: ванильная сытость за 3 часа.
        p.getFoodData().setFoodLevel(20);
        h.assertTrue(MedicalGameTests.command(h, "rptime player add " + p.getGameProfile().getName() + " " + rpFor(3)) == 1, "команда rptime");
        h.assertTrue(p.getFoodData().getFoodLevel() == 20 - (int) Math.round(s.foodLossPerHour * 3), "сытость снята, было " + p.getFoodData().getFoodLevel());
        StepInput in2 = new StepInput(0.5);
        faygolover.rpmedicine.server.SurvivalService.prepareStep(p, data(p), in2, 0);
        h.assertTrue(in2.satiety < s.hungerThreshold + 0.5, "голод виден физиологии");
        // Офлайн: снимается при входе.
        p.getFoodData().setFoodLevel(20);
        faygolover.rpmedicine.server.SurvivalService.advanceOffline(m, 2);
        faygolover.rpmedicine.server.SurvivalService.onLogin(p);
        h.assertTrue(p.getFoodData().getFoodLevel() == 20 - (int) Math.round(s.foodLossPerHour * 2) && m.pendingFoodHours == 0,
                "офлайн-прокрутка снята при входе, сытость " + p.getFoodData().getFoodLevel());
        remove(h, p);
        h.succeed();
    }

    /** Длительность RP для {@code /rptime player add}, равная {@code realHours} реальных часов (по длине RP-суток). */
    static String rpFor(double realHours) {
        return Math.round(realHours * 3600 * 86400 / faygolover.rpcore.api.RpCoreAPI.dayLengthSeconds() / 60) + "m";
    }

    /** С RP Culinary: вода, нутриенты, вес — от него; вес, выставленный в Medicine, уходит к нему; рвота пустит желудок. */
    private static void culinaryBridge(GameTestHelper h, ServerPlayer p, MedicalState m, MedicalSettings s) {
        var n = faygolover.rpmedicine.integration.CoreNutrition.provider();
        StepInput in = new StepInput(0.5);
        faygolover.rpmedicine.server.SurvivalService.prepareStep(p, data(p), in, 0);
        h.assertTrue(m.nutritionKnown, "нутриенты известны");
        h.assertTrue(Math.abs(in.satiety - Math.min(1, n.satiety(p))) < 1e-9 && Math.abs(in.hydration - n.hydration(p)) < 1e-9,
                "сытость и вода — от Кулинарии");
        h.assertTrue(Math.abs(m.weightKg - n.weightKg(p)) < 1e-6, "вес — от Кулинарии");
        // Вес поменялся в Medicine (команда set … weight при Кулинарии не работает) — Кулинария узнаёт на следующем шаге.
        m.weightKg = 92;
        faygolover.rpmedicine.server.SurvivalService.prepareStep(p, data(p), new StepInput(0.5), 0);
        h.assertTrue(Math.abs(n.weightKg(p) - 92) < 1e-6 && Math.abs(m.weightKg - 92) < 1e-6, "вес 92 и там, и там: " + n.weightKg(p));
        // /rptime … food — прокрутка Кулинарии (её собственная).
        double sat = n.satiety(p);
        h.assertTrue(MedicalGameTests.command(h, "rptime player add " + p.getGameProfile().getName() + " " + rpFor(2)) == 1, "команда rptime");
        h.assertTrue(n.satiety(p) < sat, "rptime — голоднее: " + n.satiety(p));
        // Рвота: вода уходит через Кулинарию.
        double w = n.hydration(p);
        faygolover.rpmedicine.integration.CoreNutrition.vomit(p, s.vomitThirstLoss);
        h.assertTrue(Math.abs(n.hydration(p) - (w - s.vomitThirstLoss / 100)) < 1e-6, "рвота: минус вода, было " + n.hydration(p));
        // Внутривенное питание: глюкоза с капельницы — не сразу, но аппетит пропадает; физраствор поит.
        h.assertTrue(faygolover.rpmedicine.integration.IvNutrition.isNutrition("rpmedicine:iv_glucose"), "глюкоза — питательная добавка");
        double satBefore = n.satiety(p);
        faygolover.rpmedicine.integration.IvNutrition.deliver(p, m, "rpmedicine:iv_glucose", 10);
        h.assertTrue(n.poorAppetite(p) && Math.abs(n.satiety(p) - satBefore) < 1e-6, "капельница: аппетита нет, сытость растёт не сразу");
        double hyd = n.hydration(p);
        faygolover.rpmedicine.integration.IvNutrition.water(p, 250);
        h.assertTrue(Math.abs(n.hydration(p) - Math.min(1, hyd + 0.25 * s.ivWaterPercentPerLiter / 100)) < 1e-6, "физраствор поит: " + n.hydration(p));
        // Голодный обморок через мод тела.
        h.assertTrue(faygolover.rpcore.api.RpCoreAPI.body().faint(p, 12) && m.faintSeconds == 12, "обморок по вызову");
        m.faintSeconds = 0;
        remove(h, p);
        h.succeed();
    }

    /** С LSO: вода берётся из него, /rptime … food снимает его воду, лихорадка поднимает его температуру. */
    private static void lsoThirstAndFood(GameTestHelper h, ServerPlayer p, MedicalState m, MedicalSettings s) {
        // Классы LSO — только через LsoCompat, чтобы тест загружался и без LSO.
        h.assertTrue(faygolover.rpmedicine.integration.lso.LsoCompat.hydration(p) == 1.0, "новый игрок LSO напоен");
        StepInput in = new StepInput(3600);
        faygolover.rpmedicine.server.SurvivalService.prepareStep(p, data(p), in, 0);
        h.assertTrue(m.thirst == 100 && in.hydration == 1.0, "своя жажда не убывает, вода из LSO");
        h.assertTrue(MedicalGameTests.command(h, "rptime player add " + p.getGameProfile().getName() + " " + rpFor(2)) == 1, "команда rptime");
        int expected = 20 - (int) Math.round(s.lsoThirstLossPerHour * 2);
        double h20 = faygolover.rpmedicine.integration.lso.LsoCompat.hydration(p) * 20;
        h.assertTrue(Math.abs(h20 - expected) < 1e-6, "вода LSO снята, было " + h20);
        StepInput in2 = new StepInput(0.5);
        faygolover.rpmedicine.server.SurvivalService.prepareStep(p, data(p), in2, 0);
        h.assertTrue(Math.abs(in2.hydration - expected / 20.0) < 1e-9, "вода LSO во входных данных");
        h.assertTrue(data(p).lastLsoFever == 0, "после входа модификатор LSO перезаписан");
        // Лихорадка: модификатор температуры LSO.
        m.bodyTemp = 39.0;
        faygolover.rpmedicine.server.SurvivalService.prepareStep(p, data(p), new StepInput(0.5), 0);
        double fever = (39.0 - s.normalBodyTemp - 0.3) * s.feverToLso;
        h.assertTrue(Math.abs(data(p).lastLsoFever - fever) < 1e-9, "лихорадка передана в LSO");
        m.bodyTemp = s.normalBodyTemp;
        faygolover.rpmedicine.server.SurvivalService.prepareStep(p, data(p), new StepInput(0.5), 0);
        h.assertTrue(data(p).lastLsoFever == 0, "лихорадка снята");
        remove(h, p);
        h.succeed();
    }

    /** Ванилла (второй этап, п. 13): отравление, мгновенный урон, золотое яблоко, взрыв. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void vanillaPoisonHarmAppleExplosion(GameTestHelper h) {
        noDeath(false);
        MedicalSettings s = MedicalSettings.get();
        ServerPlayer p = player(h, 2.5, 2.5);
        MedicalState m = state(p);
        // Отравление: тик яда — без ран, тошнота; через интервал — рвота.
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 400));
        p.hurt(p.damageSources().magic(), 1.0f);
        h.assertTrue(wounds(m) == 0 && m.nauseaSeconds > 0, "яд: без ран, тошнота");
        h.assertTrue(faygolover.rpmedicine.core.Examination.complaints(m, s).contains("nausea"), "жалоба «тошнит»");
        faygolover.rpmedicine.server.VanillaEffects.prepareStep(p, m, s.poisonVomitIntervalSeconds);
        p.removeEffect(net.minecraft.world.effect.MobEffects.POISON);
        // Мгновенный урон: только острая боль (сбрасываем ванильную неуязвимость после тика яда).
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().magic(), 6.0f);
        h.assertTrue(wounds(m) == 0 && m.acutePain >= 30 && m.acutePainSeconds > 0, "мгновенный урон: боль без ран, было " + m.acutePain);
        // Золотое яблоко — адреналин.
        var apple = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE);
        faygolover.rpmedicine.server.VanillaEffects.onUseFinish(new net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish(p, apple, 0,
                net.minecraft.world.item.ItemStack.EMPTY));
        h.assertTrue(m.adrenalineSeconds == s.goldenAppleAdrenalineSeconds, "золотое яблоко — адреналин");
        // Взрыв — раны и глухота.
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().explosion(null, null), 10.0f);
        h.assertTrue(m.deafSeconds >= s.explosionDeafMinSeconds && m.deafSeconds <= s.explosionDeafMaxSeconds, "взрыв оглушил, " + m.deafSeconds);
        h.assertTrue(wounds(m) > 0, "взрыв ранит");
        remove(h, p);
        h.succeed();
    }

    /** Тотем бессмертия в руке поднимает из нокдауна и спасает от смертельного попадания. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void totemRescuesFromKnockdown(GameTestHelper h) {
        noDeath(false);
        MedicalSettings s = MedicalSettings.get();
        ServerPlayer p = player(h, 2.5, 2.5);
        MedicalState m = state(p);
        m.part(faygolover.rpmedicine.core.BodyPart.RIGHT_LEG).wounds.add(new faygolover.rpmedicine.core.Wound(faygolover.rpmedicine.core.WoundType.CUT, 60));
        m.part(faygolover.rpmedicine.core.BodyPart.RIGHT_LEG).arterial = true;
        m.bloodVolume = m.normalBlood(s) * 0.4;
        m.down = MedicalState.Down.KNOCKDOWN;
        var r = new faygolover.rpmedicine.core.StepResult();
        r.events.add(faygolover.rpmedicine.core.StepResult.Event.WENT_DOWN);
        // Без тотема — лежит.
        faygolover.rpmedicine.server.DownedService.onStep(p, m, r);
        h.assertTrue(m.down == MedicalState.Down.KNOCKDOWN, "без тотема лежит");
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING, 2));
        faygolover.rpmedicine.server.DownedService.onStep(p, m, r);
        h.assertTrue(!m.isDown(), "тотем поднял");
        h.assertTrue(Math.abs(m.bloodFraction(s) - s.totemBloodFraction) < 1e-6, "кровь до 60 %");
        h.assertTrue(!m.part(faygolover.rpmedicine.core.BodyPart.RIGHT_LEG).arterial, "артерия не кровит");
        h.assertTrue(p.getOffhandItem().getCount() == 1, "тотем израсходован");
        // Мгновенно смертельное попадание — тоже спасает, последний тотем уходит.
        faygolover.rpmedicine.server.DownedService.lethal(p, faygolover.rpmedicine.server.DownedService.FINISHED, null);
        h.assertTrue(p.isAlive() && !m.isDown() && p.getOffhandItem().isEmpty(), "спас от смерти, тотемов не осталось");
        remove(h, p);
        h.succeed();
    }

    private static double wounds(MedicalState m) {
        double t = 0;
        for (var ps : m.parts) t += ps.totalSeverity();
        return t;
    }

    /** Швы сохраняются вместе с раной (выход из игры, перезапуск сервера). */
    @GameTest(template = T, timeoutTicks = 20)
    public static void suturesSurviveSave(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = new MedicalState(s);
        var w = new faygolover.rpmedicine.core.Wound(faygolover.rpmedicine.core.WoundType.CUT, 30);
        w.sutured = true;
        w.sutureQuality = 0.6;
        m.part(faygolover.rpmedicine.core.BodyPart.LEFT_ARM).wounds.add(w);
        MedicalState copy = new MedicalState(s);
        faygolover.rpmedicine.capability.MedicalNbt.read(copy, faygolover.rpmedicine.capability.MedicalNbt.write(m), s);
        var cw = copy.part(faygolover.rpmedicine.core.BodyPart.LEFT_ARM).wounds.get(0);
        h.assertTrue(cw.sutured && Math.abs(cw.sutureQuality - 0.6) < 1e-6, "швы и их качество сохранены");
        h.succeed();
    }

    /** Стерилизатор с инвентарём (замечание 09.10, М3): ПКМ предметом кладёт внутрь, при закрытой крышке цикл всё очищает. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void sterilizerInventoryCycle(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(pos, faygolover.rpmedicine.registry.ModBlocks.STERILIZER.get().defaultBlockState());
        ServerPlayer p = player(h, 2.5, 2.5);
        var scalpel = new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.SCALPEL.get());
        faygolover.rpmedicine.item.SurgicalInstrumentItem.setSterile(scalpel, false);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(faygolover.rpmedicine.registry.ModItems.DIRTY_SYRINGE.get(), 3));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                p, net.minecraft.world.InteractionHand.MAIN_HAND, pos, hit));
        h.assertTrue(p.getMainHandItem().isEmpty(), "шприцы ушли в стерилизатор");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, scalpel);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                p, net.minecraft.world.InteractionHand.MAIN_HAND, pos, hit));
        var be = (faygolover.rpmedicine.hospital.HospitalStorageBlockEntity) h.getLevel().getBlockEntity(pos);
        h.assertTrue(be != null && be.needsWork(), "есть работа");
        int was = faygolover.rpmedicine.core.MedicalSettings.get().sterilizeSeconds;
        faygolover.rpmedicine.core.MedicalSettings.get().sterilizeSeconds = 10;     // в тесте — 10 секунд
        h.runAfterDelay(10 * 20 + 20, () -> {
            faygolover.rpmedicine.core.MedicalSettings.get().sterilizeSeconds = was;
            h.assertTrue(!be.needsWork(), "цикл прошёл");
            h.assertTrue(be.getItem(0).is(faygolover.rpmedicine.registry.ModItems.SYRINGE.get()) && be.getItem(0).getCount() == 3, "шприцы чистые");
            h.assertTrue(faygolover.rpmedicine.item.SurgicalInstrumentItem.isSterile(be.getItem(1)), "скальпель стерилен");
            h.succeed();
        });
    }
}
