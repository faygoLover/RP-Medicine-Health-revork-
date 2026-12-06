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
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.capability.MedicalNbt;
import faygolover.rpmedicine.core.BloodType;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Diagnostics;
import faygolover.rpmedicine.core.DrugEffect;
import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.core.Healing;
import faygolover.rpmedicine.core.Injuries;
import faygolover.rpmedicine.core.StepResult;
import faygolover.rpmedicine.core.TreatmentAction;
import faygolover.rpmedicine.core.Treatments;
import faygolover.rpmedicine.core.Wound;
import faygolover.rpmedicine.core.WoundType;
import faygolover.rpmedicine.hospital.HospitalStorageBlockEntity;
import faygolover.rpmedicine.hospital.IvStandBlockEntity;
import faygolover.rpmedicine.integration.CoreCompat;
import faygolover.rpmedicine.integration.CoreNutrition;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.IvNutrition;
import faygolover.rpmedicine.integration.lso.LsoCompat;
import faygolover.rpmedicine.item.BloodBagItem;
import faygolover.rpmedicine.item.MedcardItem;
import faygolover.rpmedicine.item.SurgicalInstrumentItem;
import faygolover.rpmedicine.medcard.MedcardService;
import faygolover.rpmedicine.medcard.MedcardStore;
import faygolover.rpmedicine.network.GmActionPacket;
import faygolover.rpmedicine.network.MedcardActionPacket;
import faygolover.rpmedicine.network.PanelActionPacket;
import faygolover.rpmedicine.registry.ModBlocks;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.server.ActionManager;
import faygolover.rpmedicine.server.DownedService;
import faygolover.rpmedicine.server.GmPanelService;
import faygolover.rpmedicine.server.LabService;
import faygolover.rpmedicine.server.MedcardHooks;
import faygolover.rpmedicine.server.MinigameService;
import faygolover.rpmedicine.server.PanelActions;
import faygolover.rpmedicine.server.SurvivalService;
import faygolover.rpmedicine.server.TreatmentService;
import faygolover.rpmedicine.server.VanillaEffects;
import faygolover.rpmedicine.stats.History;
import faygolover.rpmedicine.stats.StatsService;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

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
        var restrain = new PanelActionPacket(p.getId(), PanelActionPacket.Kind.RESTRAIN,
                BodyPart.CHEST, -1);
        PanelActions.handle(medic, restrain);
        MedicalState m = state(p);
        h.assertTrue(m.restrained, "зафиксирован");
        HospitalService.tickPlayer(p, data(p));
        h.assertTrue(data(p).onTable, "стол работает как операционный");
        h.assertTrue(Treatments.check(m, BodyPart.HEAD,
                TreatmentAction.AIRWAY, MedicalSettings.get()) == null, "зафиксированному в сознании воздуховод можно");
        p.setShiftKeyDown(true);
        HospitalService.tickPlayer(p, data(p));
        h.assertTrue(table.equals(data(p).bedPos), "зафиксированный не встаёт");
        PanelActions.handle(medic, restrain);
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
        List<BodyStubEntity> stubs = h.getLevel().getEntitiesOfClass(BodyStubEntity.class, new AABB(bed).inflate(2));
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
        state(donor).bloodType = BloodType.A_POS;
        state(patient).bloodType = BloodType.O_POS;
        state(patient).bloodVolume = 3500;
        double donorBefore = state(donor).bloodVolume;
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new ItemStack(ModItems.EMPTY_BLOOD_BAG.get(), 2));
        h.assertTrue(TreatmentService.startWithItem(medic, donor, 0, null), "забор начался");
        h.runAfterDelay(1150, () -> {
            h.assertTrue(state(donor).bloodVolume <= donorBefore - 449, "у донора взяли 450 мл");
            int slot = -1;
            for (int i = 0; i < medic.getInventory().getContainerSize(); i++)
                if (medic.getInventory().getItem(i).is(ModItems.BLOOD_BAG.get())) slot = i;
            h.assertTrue(slot >= 0, "у медика полный пакет");
            var bag = medic.getInventory().getItem(slot);
            h.assertTrue(BloodBagItem.type(bag) == BloodType.A_POS, "пакет подписан группой донора");
            long now = h.getLevel().getGameTime();
            h.assertTrue(!BloodBagItem.isSpoiled(bag, now), "свежий");
            h.assertTrue(BloodBagItem.isSpoiled(bag, now + 3 * 72000), "вне холодильника за 3 часа испортился");
            var cold = bag.copy();
            BloodBagItem.setCold(cold, true, now);
            h.assertTrue(!BloodBagItem.isSpoiled(cold, now + 3 * 72000), "в холодильнике за 3 часа цел");
            h.assertTrue(!BloodBagItem.isSpoiled(cold, now + 8L * 24 * 72000), "в холодильнике порча стоит (решения 1.16)");
            // Переливание несовместимой крови (A+ → O+).
            medic.getInventory().selected = slot < 9 ? slot : 0;
            if (slot >= 9) {
                medic.getInventory().setItem(0, bag.copy());
                medic.getInventory().setItem(slot, ItemStack.EMPTY);
            }
            int use = medic.getInventory().selected;
            h.assertTrue(TreatmentService.startWithItem(medic, patient, use, null), "переливание началось");
            h.runAfterDelay(400, () -> {
                MedicalState pm = state(patient);
                h.assertTrue(pm.bloodDripRemaining > 0 && pm.bloodDripType == BloodType.A_POS, "капает пакет A+");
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
        var w = new Wound(WoundType.BURN, 30);
        w.infectionStage = Wound.Infection.INFECTED;
        w.infection = 50;
        m.part(BodyPart.LEFT_UPPER_ARM).wounds.add(w);
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new ItemStack(ModItems.AMOXICILLIN.get()));
        h.assertTrue(TreatmentService.startWithItem(medic, patient, 0, null), "дать таблетку");
        h.runAfterDelay(120, () -> {
            // Таблетка всасывается 1–2 минуты (решения, п. 1.16).
            Healing.fastForward(m, 150, MedicalSettings.get());
            h.assertTrue(m.hasEffect(DrugEffect.ANTIBIOTIC), "антибиотик действует");
            h.assertTrue(medic.getInventory().getItem(0).getDamageValue() == 1, "одна таблетка из банки потрачена");
            Healing.fastForward(m, 7 * 3600, MedicalSettings.get());
            h.assertTrue(!w.isInfected() || w.infection < 30, "под антибиотиком инфекция спадает (было 50), " + w.infection);
            remove(h, medic, patient);
            h.succeed();
        });
    }

    /** Лечение предметом из стопки тратит одну штуку: остальные остаются целыми (баг 22.11). */
    @GameTest(template = T, timeoutTicks = 400)
    public static void stackedItemSpendsOnlyOne(GameTestHelper h) {
        noDeath(false);
        MedicalGameTests.noErrors();
        ServerPlayer medic = player(h, 3.5, 3.5);
        ServerPlayer patient = player(h, 2.5, 3.5);
        var w = new Wound(WoundType.BURN, 30);
        w.infectionStage = Wound.Infection.INFECTED;
        w.infection = 50;
        state(patient).part(BodyPart.LEFT_UPPER_ARM).wounds.add(w);
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new ItemStack(ModItems.AMOXICILLIN.get(), 3));
        h.assertTrue(TreatmentService.startWithItem(medic, patient, 0, null), "дать таблетку из стопки");
        h.runAfterDelay(120, () -> {
            int total = 0, damaged = 0, intact = 0;
            for (int i = 0; i < medic.getInventory().getContainerSize(); i++) {
                ItemStack st = medic.getInventory().getItem(i);
                if (!st.is(ModItems.AMOXICILLIN.get())) continue;
                total += st.getCount();
                if (st.getDamageValue() > 0) damaged += st.getCount(); else intact += st.getCount();
            }
            h.assertTrue(total == 3, "банок по-прежнему три: " + total);
            h.assertTrue(damaged == 1 && intact == 2, "начата одна, две целые: " + damaged + "/" + intact);
            remove(h, medic, patient);
            h.succeed();
        });
    }

    /** Бинты, досыпанные shift-кликом в стопку подсумка, не пропадают при закрытии (баг 22.11); начатые банки кладутся в ящик. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void pouchKeepsMergedStackAndBoxTakesUsedItems(GameTestHelper h) {
        noDeath(false);
        ServerPlayer p = player(h, 3.5, 3.5);
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, new ItemStack(ModItems.FIRST_AID_KIT.get()));
        var menu = new faygolover.rpmedicine.menu.MedicalContainerMenu(1, p.getInventory(), InteractionHand.MAIN_HAND, 12);
        menu.getSlot(0).set(new ItemStack(ModItems.BANDAGE.get(), 3));
        p.getInventory().setItem(9, new ItemStack(ModItems.BANDAGE.get(), 5));
        menu.quickMoveStack(p, 12);
        menu.removed(p);
        var inv = p.getInventory().getItem(0).getTag().getCompound("Inventory").getList("Items", 10);
        int bandages = 0;
        for (int i = 0; i < inv.size(); i++) bandages += inv.getCompound(i).getInt("Count");
        h.assertTrue(bandages == 8, "в подсумке 8 бинтов, а не " + bandages);
        ItemStack used = new ItemStack(ModItems.AMOXICILLIN.get());
        used.setDamageValue(2);
        h.assertTrue(faygolover.rpmedicine.menu.MedicalStorageMenu.allowed(used, faygolover.rpmedicine.menu.MedicalStorageMenu.MEDICAL),
                "начатая банка таблеток кладётся в ящик");
        ItemStack jar = new ItemStack(ModItems.ANTIBIOTIC_OINTMENT.get());
        jar.setDamageValue(3);
        h.assertTrue(faygolover.rpmedicine.menu.MedicalStorageMenu.allowed(jar, faygolover.rpmedicine.menu.MedicalStorageMenu.MEDICAL),
                "начатая мазь кладётся в ящик");
        remove(h, p);
        h.succeed();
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
        state(patient).bloodType = BloodType.O_POS;
        var inv = medic.getInventory();
        inv.selected = 0;
        inv.setItem(0, new ItemStack(ModItems.HEMOANALYZER.get()));
        TreatmentService.startWithItem(medic, patient, 0, null);
        h.assertTrue(ActionManager.current(medic) == null, "без ланцета гемоанализатор не запускается");
        inv.setItem(0, new ItemStack(ModItems.LANCET.get()));
        // Кровь набирается в пустую пробирку (проверка 05.10): без неё анализа не будет.
        inv.setItem(8, new ItemStack(ModItems.TEST_TUBE.get()));
        h.assertTrue(TreatmentService.startWithItem(medic, patient, 0, null), "забор в пробирку");
        h.runAfterDelay(140, () -> {
            h.assertTrue(!inv.contains(new ItemStack(ModItems.LANCET.get())), "ланцет потрачен");
            int tube = -1;
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ModItems.BLOOD_SAMPLE.get())) tube = i;
            h.assertTrue(tube >= 0, "пробирка у медика");
            var sample = inv.getItem(tube).copy();
            h.assertTrue(patient.getName().getString().equals(LabService.patientName(sample)), "подписана пациентом");
            // Совместимость с пакетом во второй руке: A+ пациенту O+ нельзя.
            var bag = new ItemStack(ModItems.BLOOD_BAG.get());
            BloodBagItem.fill(bag, BloodType.A_POS, h.getLevel().getGameTime(), "donor");
            var m = new MedicalState(MedicalSettings.get());
            MedicalNbt.read(m, sample.getTag().getCompound("Medical"), MedicalSettings.get());
            var lines = LabService.report(sample, Diagnostics.lab(m, MedicalSettings.get()), bag);
            h.assertTrue(lines.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents tc
                    && tc.getKey().equals("rpmedicine.lab.compat_no")), "лаборатория: пакет несовместим");
            int tubeSlot = tube;
            inv.setItem(tubeSlot, ItemStack.EMPTY);
            inv.setItem(0, sample);
            inv.selected = 0;
            // Анализ — с уровня 3 (решения, п. 1.16).
            data(medic).skillOverride = 5;
            h.assertTrue(LabService.onUseBlock(medic, lab), "анализ на лабораторном столе начался");
            h.runAfterDelay(1250, () -> {
                h.assertTrue(!inv.getItem(0).is(ModItems.BLOOD_SAMPLE.get()), "пробирка ушла в анализ");
                h.assertTrue(inv.contains(new ItemStack(ModItems.DIRTY_TEST_TUBE.get())),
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
        m.part(BodyPart.ABDOMEN).bullets = 1;
        m.part(BodyPart.ABDOMEN).wounds.add(new Wound(WoundType.GUNSHOT, 20));
        m.part(BodyPart.LEFT_UPPER_ARM).dislocated = true;
        m.morphineSeconds = 900; // без шока от боли
        var inv = medic.getInventory();
        inv.selected = 0;
        inv.setItem(0, new ItemStack(ModItems.SURGICAL_TWEEZERS.get()));
        h.assertTrue(SurgicalInstrumentItem.isSterile(inv.getItem(0)), "новый пинцет стерилен");
        h.assertTrue(TreatmentService.startWithItem(medic, patient, 0, null), "извлечение началось");
        h.runAfterDelay(300, () -> {
            h.assertTrue(m.part(BodyPart.ABDOMEN).bullets == 0, "пуля извлечена");
            h.assertTrue(!SurgicalInstrumentItem.isSterile(inv.getItem(0)), "пинцет после раны нестерилен");
            var hit = new BlockHitResult(Vec3.atCenterOf(sterilizer), Direction.UP, sterilizer, false);
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(
                    medic, InteractionHand.MAIN_HAND, sterilizer, hit));
            h.assertTrue(SurgicalInstrumentItem.isSterile(inv.getItem(0)), "стерилизатор");
            inv.setItem(0, ItemStack.EMPTY);
            TreatmentService.startHandAction(medic, patient, BodyPart.LEFT_UPPER_ARM,
                    TreatmentAction.REDUCE, 4, 2);
            h.runAfterDelay(200, () -> {
                h.assertTrue(!m.part(BodyPart.LEFT_UPPER_ARM).dislocated, "вывих вправлен");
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
        var w = new Wound(WoundType.CUT, 20);
        m.part(BodyPart.LEFT_UPPER_ARM).wounds.add(w);
        var inv = medic.getInventory();
        inv.selected = 0;
        inv.setItem(0, new ItemStack(ModItems.BANDAGE.get(), 4));
        TreatmentService.startWithItem(medic, patient, 0, null);
        int session = MinigameService.currentSession(medic);
        h.assertTrue(session > 0, "вне боя — мини-игра");
        // Ответ мгновенно — подделка: провал (повязка плохая).
        MinigameService.onResult(medic, session, 1f);
        h.runAfterDelay(40, () -> {
            h.assertTrue(w.isDressed() && w.dressingQuality < 0.75, "слишком быстрый ответ — ошибка, качество " + w.dressingQuality);
            w.removeDressing();
            TreatmentService.startWithItem(medic, patient, 0, null);
            int s2 = MinigameService.currentSession(medic);
            h.assertTrue(s2 > 0, "вторая мини-игра началась: действие " + ActionManager.current(medic)
                    + ", повязка " + w.dressing + ", бинтов " + inv.getItem(0));
            h.runAfterDelay(50, () -> {
                h.assertTrue(MinigameService.currentSession(medic) == s2,
                        "мини-игра ещё идёт, сейчас " + ActionManager.current(medic));
                MinigameService.onResult(medic, s2, 0.9f);
                h.runAfterDelay(40, () -> {
                    h.assertTrue(w.isDressed() && w.dressingQuality > 0.9, "хорошая мини-игра — хорошая повязка, " + w.dressingQuality);
                    w.removeDressing();
                    TreatmentService.startWithItem(medic, patient, 0, null);
                    int s3 = MinigameService.currentSession(medic);
                    MinigameService.onResult(medic, s3, -1f);
                    h.assertTrue(ActionManager.current(medic) != null
                            && MinigameService.currentSession(medic) < 0, "отказ — прогресс-бар");
                    ActionManager.cancel(medic, null);
                    // Бой: пациента только что ранили — сразу прогресс-бар.
                    patient.hurt(patient.damageSources().generic(), 1f);
                    TreatmentService.startWithItem(medic, patient, 0, null);
                    h.assertTrue(MinigameService.currentSession(medic) < 0
                            && ActionManager.current(medic) != null, "в бою — прогресс-бар");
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
        var blank = new ItemStack(ModItems.MEDCARD.get(), 3);
        medic.setItemInHand(InteractionHand.MAIN_HAND, blank);
        blank.getItem().interactLivingEntity(blank, medic, patient, InteractionHand.MAIN_HAND);
        var card = medic.getInventory().items.stream().filter(st -> MedcardItem.owner(st) != null).findFirst();
        h.assertTrue(card.isPresent() && patient.getUUID().equals(MedcardItem.owner(card.get())), "карта привязана к пациенту");
        h.assertTrue(medic.getMainHandItem().getCount() == 2, "из стопки ушла одна карта");

        // Огнестрел в ногу — мод предлагает запись (одну, даже если попаданий несколько).
        var rep = new Injuries.Report();
        var w = new Wound(WoundType.GUNSHOT, 20);
        rep.outcomes.add(Injuries.Outcome.WOUND);
        rep.wounds.add(w);
        MedcardHooks.injury(patient, rep, BodyPart.LEFT_THIGH);
        MedcardHooks.injury(patient, rep, BodyPart.LEFT_THIGH);
        var server = h.getLevel().getServer();
        var mc = MedcardStore.get(server, patient.getUUID());
        // Пока врач с медкартой не осмотрел — в карте ничего (замечание 65).
        h.assertTrue(mc.entries.isEmpty(), "без осмотра врачом записей нет");
        MedcardHooks.examined(medic, patient);
        h.assertTrue(mc.entries.size() == 1 && mc.entries.get(0).proposed && mc.entries.get(0).key.equals("gunshot"), "одно предложение «огнестрел»");
        int id = mc.entries.get(0).id;
        medic.setItemInHand(InteractionHand.MAIN_HAND, card.get().copy());
        MedcardService.onAction(medic, new MedcardActionPacket(
                patient.getUUID(), MedcardActionPacket.Op.EDIT, id, "", List.of("Огнестрел левого бедра, пуля извлечена", "засада у моста", "хромота")));
        h.assertTrue(!mc.entries.get(0).proposed && mc.entries.get(0).text.startsWith("Огнестрел"), "правка принимает запись");
        h.assertTrue(mc.entries.get(0).consequences.equals("хромота") && mc.entries.get(0).circumstances.equals("засада у моста"),
                "обстоятельства и последствия");
        // Титул по форме: позывной, отдел, особые отметки.
        MedcardService.onAction(medic, MedcardActionPacket.set(patient.getUUID(), "callsign", "Скальпель"));
        MedcardService.onAction(medic, MedcardActionPacket.set(patient.getUUID(), "department", "health"));
        MedcardService.onAction(medic, MedcardActionPacket.set(patient.getUUID(), "marks", "5"));
        MedcardService.onAction(medic, MedcardActionPacket.set(patient.getUUID(), "height", "999"));
        h.assertTrue(mc.callsign.equals("Скальпель") && mc.department.equals("health") && mc.marks == 5, "поля титула");
        h.assertTrue(mc.height != 999, "рост с экрана не меняется — только ГМ");
        h.assertTrue(mc.cardNumber.length() == 4, "номер карты из четырёх цифр");
        MedcardService.propose(server, patient, "clinical_death", List.of(), "");
        int id2 = mc.entries.get(1).id;
        MedcardService.onAction(medic, new MedcardActionPacket(
                patient.getUUID(), MedcardActionPacket.Op.DECLINE, id2, "", List.of()));
        h.assertTrue(mc.entries.size() == 1, "отклонённое предложение удалено");
        // Без карты в руках — правка не проходит.
        medic.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        MedcardService.onAction(medic, new MedcardActionPacket(
                patient.getUUID(), MedcardActionPacket.Op.ADD, -1, "", List.of("чужая запись")));
        h.assertTrue(mc.entries.size() == 1, "без карты — нельзя");
        // ГМ меняет группу и вес.
        MedcardService.gmSet(server, patient.getUUID(), patient.getGameProfile().getName(), "blood_type", "ab-");
        MedcardService.gmSet(server, patient.getUUID(), patient.getGameProfile().getName(), "weight", "90");
        h.assertTrue(state(patient).bloodType == BloodType.AB_NEG && state(patient).weightKg == 90, "группа и вес — и в карте, и у персонажа");
        Path file = server.getWorldPath(LevelResource.ROOT)
                .resolve("rpmedicine/cards/" + patient.getUUID() + ".json");
        h.runAfterDelay(20, () -> {
            h.assertTrue(Files.exists(file), "файл медкарты на сервере");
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
        server.getPlayerList().getOps().add(new ServerOpListEntry(gm.getGameProfile(), 4, false));
        // /rpmedicine skill убран (уровень — /rpcore skill): с RP Perks — через Core, без него — свой уровень мода.
        if (!CoreCompat.setMedicine(medic, 6)) data(medic).skillOverride = 6;
        h.assertTrue(Medical.medicineLevel(medic) == 6, "уровень «Медицины» 6, было " + Medical.medicineLevel(medic));
        // Лечение попадает в журнал.
        m(patient).part(BodyPart.LEFT_UPPER_ARM).wounds.add(new Wound(WoundType.CUT, 20));
        medic.getInventory().selected = 0;
        medic.getInventory().setItem(0, new ItemStack(ModItems.BANDAGE.get(), 2));
        TreatmentService.startWithItem(medic, patient, 0, null);
        // История: снимки раз в 10 секунд.
        for (int i = 0; i < 3; i++) History.record(patient.getServer(), patient.getUUID(), m(patient));
        h.runAfterDelay(120, () -> {
            var summary = StatsService.summary(server, medic.getUUID(), medic.getGameProfile().getName(), 1);
            h.assertTrue(summary.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents tc
                    && tc.getKey().equals("rpmedicine.stats.treat_given") && tc.getArgs().length > 0 && ((Integer) tc.getArgs()[0]) >= 1), "в сводке медика есть лечение");
            var graph = History.graph(patient.getUUID(), "p");
            h.assertTrue(graph.size() == 8, "график: заголовок и 7 показателей, было " + graph.size());
            // Панель ГМа: тяжёлый пациент — поднять, затем вылечить.
            m(patient).bloodVolume = 1500;
            m(patient).down = MedicalState.Down.KNOCKDOWN;
            h.assertTrue(GmPanelService.colorOf(patient) == 3, "цвет «лежит»");
            GmPanelService.onAction(gm, new GmActionPacket(patient.getUUID(),
                    GmActionPacket.Action.REVIVE));
            h.assertTrue(!m(patient).isDown(), "поднят");
            GmPanelService.onAction(gm, new GmActionPacket(patient.getUUID(),
                    GmActionPacket.Action.HEAL));
            h.assertTrue(m(patient).isQuiet(MedicalSettings.get()), "вылечен");
            // Не оператор — действия не проходят.
            m(patient).bloodVolume = 3000;
            GmPanelService.onAction(medic, new GmActionPacket(patient.getUUID(),
                    GmActionPacket.Action.HEAL));
            h.assertTrue(m(patient).bloodVolume == 3000, "не оператор — нельзя");
            CoreCompat.setMedicine(medic, -1);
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
        h.getLevel().setBlockAndUpdate(pos, ModBlocks.IV_STAND.get().defaultBlockState());
        var be = (IvStandBlockEntity) h.getLevel().getBlockEntity(pos);
        h.assertTrue(be != null && be.hang(new ItemStack(ModItems.SALINE.get())), "пакет повешен");
        ServerPlayer p = player(h, 3.5, 2.5);
        MedicalState m = state(p);
        m.catheterPart = BodyPart.RIGHT_UPPER_ARM.ordinal();
        be.link(p, m.catheterPart);
        for (int i = 0; i < 10; i++) be.serverTick();
        h.assertTrue(m.salineDripRemaining > 0, "капает со стойки");
        p.teleportTo(p.getX() + 8, p.getY(), p.getZ());
        for (int i = 0; i < 10; i++) be.serverTick();
        h.assertTrue(m.catheterPart < 0 && !be.linked() && m.salineDripRemaining == 0, "катетер вырван, капельница остановлена");
        h.assertTrue(!m.part(BodyPart.RIGHT_UPPER_ARM).wounds.isEmpty(), "рана на руке");
        h.assertTrue(be.kind(0) == IvStandBlockEntity.SALINE, "недокапавшее осталось в пакете");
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
        if (Integrations.lso()) {
            lsoThirstAndFood(h, p, m, s);
            return;
        }
        if (CoreNutrition.provider() != null) {
            culinaryBridge(h, p, m, s);
            return;
        }
        StepInput in = new StepInput(3600);
        SurvivalService.prepareStep(p, data(p), in, 0);
        h.assertTrue(in.hydration == 1.0 && in.satiety == 1.0 && m.thirst == 100, "без мода питания и LSO — сыт и напоен");
        h.assertFalse(m.nutritionKnown, "без мода питания нутриенты неизвестны");
        // /rptime … food: ванильная сытость за 3 часа.
        p.getFoodData().setFoodLevel(20);
        h.assertTrue(MedicalGameTests.command(h, "rptime player add " + p.getGameProfile().getName() + " " + rpFor(3)) == 1, "команда rptime");
        h.assertTrue(p.getFoodData().getFoodLevel() == 20 - (int) Math.round(s.foodLossPerHour * 3), "сытость снята, было " + p.getFoodData().getFoodLevel());
        StepInput in2 = new StepInput(0.5);
        SurvivalService.prepareStep(p, data(p), in2, 0);
        h.assertTrue(in2.satiety < s.hungerThreshold + 0.5, "голод виден физиологии");
        // Офлайн: снимается при входе.
        p.getFoodData().setFoodLevel(20);
        SurvivalService.advanceOffline(m, 2);
        SurvivalService.onLogin(p);
        h.assertTrue(p.getFoodData().getFoodLevel() == 20 - (int) Math.round(s.foodLossPerHour * 2) && m.pendingFoodHours == 0,
                "офлайн-прокрутка снята при входе, сытость " + p.getFoodData().getFoodLevel());
        remove(h, p);
        h.succeed();
    }

    /** Длительность RP для {@code /rptime player add}, равная {@code realHours} реальных часов (по длине RP-суток). */
    static String rpFor(double realHours) {
        return Math.round(realHours * 3600 * 86400 / RpCoreAPI.dayLengthSeconds() / 60) + "m";
    }

    /** С RP Culinary: вода, нутриенты, вес — от него; вес, выставленный в Medicine, уходит к нему; рвота пустит желудок. */
    private static void culinaryBridge(GameTestHelper h, ServerPlayer p, MedicalState m, MedicalSettings s) {
        var n = CoreNutrition.provider();
        StepInput in = new StepInput(0.5);
        SurvivalService.prepareStep(p, data(p), in, 0);
        h.assertTrue(m.nutritionKnown, "нутриенты известны");
        h.assertTrue(Math.abs(in.satiety - Math.min(1, n.satiety(p))) < 1e-9 && Math.abs(in.hydration - n.hydration(p)) < 1e-9,
                "сытость и вода — от Кулинарии");
        h.assertTrue(Math.abs(m.weightKg - n.weightKg(p)) < 1e-6, "вес — от Кулинарии");
        // Вес поменялся в Medicine (команда set … weight при Кулинарии не работает) — Кулинария узнаёт на следующем шаге.
        m.weightKg = 92;
        SurvivalService.prepareStep(p, data(p), new StepInput(0.5), 0);
        h.assertTrue(Math.abs(n.weightKg(p) - 92) < 1e-6 && Math.abs(m.weightKg - 92) < 1e-6, "вес 92 и там, и там: " + n.weightKg(p));
        // /rptime … food — прокрутка Кулинарии (её собственная).
        double sat = n.satiety(p);
        h.assertTrue(MedicalGameTests.command(h, "rptime player add " + p.getGameProfile().getName() + " " + rpFor(2)) == 1, "команда rptime");
        h.assertTrue(n.satiety(p) < sat, "rptime — голоднее: " + n.satiety(p));
        // Рвота: вода уходит через Кулинарию.
        double w = n.hydration(p);
        CoreNutrition.vomit(p, s.vomitThirstLoss);
        h.assertTrue(Math.abs(n.hydration(p) - (w - s.vomitThirstLoss / 100)) < 1e-6, "рвота: минус вода, было " + n.hydration(p));
        // Внутривенное питание: глюкоза с капельницы — не сразу, но аппетит пропадает; физраствор поит.
        h.assertTrue(IvNutrition.isNutrition("rpmedicine:iv_glucose"), "глюкоза — питательная добавка");
        double satBefore = n.satiety(p);
        IvNutrition.deliver(p, m, "rpmedicine:iv_glucose", 10);
        h.assertTrue(n.poorAppetite(p) && Math.abs(n.satiety(p) - satBefore) < 1e-6, "капельница: аппетита нет, сытость растёт не сразу");
        double hyd = n.hydration(p);
        IvNutrition.water(p, 250);
        h.assertTrue(Math.abs(n.hydration(p) - Math.min(1, hyd + 0.25 * s.ivWaterPercentPerLiter / 100)) < 1e-6, "физраствор поит: " + n.hydration(p));
        // Голодный обморок через мод тела.
        h.assertTrue(RpCoreAPI.body().faint(p, 12) && m.faintSeconds == 12, "обморок по вызову");
        m.faintSeconds = 0;
        remove(h, p);
        h.succeed();
    }

    /** С LSO: вода берётся из него, /rptime … food снимает его воду, лихорадка поднимает его температуру. */
    private static void lsoThirstAndFood(GameTestHelper h, ServerPlayer p, MedicalState m, MedicalSettings s) {
        // Классы LSO — только через LsoCompat, чтобы тест загружался и без LSO.
        h.assertTrue(LsoCompat.hydration(p) == 1.0, "новый игрок LSO напоен");
        StepInput in = new StepInput(3600);
        SurvivalService.prepareStep(p, data(p), in, 0);
        h.assertTrue(m.thirst == 100 && in.hydration == 1.0, "своя жажда не убывает, вода из LSO");
        h.assertTrue(MedicalGameTests.command(h, "rptime player add " + p.getGameProfile().getName() + " " + rpFor(2)) == 1, "команда rptime");
        int expected = 20 - (int) Math.round(s.lsoThirstLossPerHour * 2);
        double h20 = LsoCompat.hydration(p) * 20;
        h.assertTrue(Math.abs(h20 - expected) < 1e-6, "вода LSO снята, было " + h20);
        StepInput in2 = new StepInput(0.5);
        SurvivalService.prepareStep(p, data(p), in2, 0);
        h.assertTrue(Math.abs(in2.hydration - expected / 20.0) < 1e-9, "вода LSO во входных данных");
        h.assertTrue(data(p).lastLsoFever == 0, "после входа модификатор LSO перезаписан");
        // Лихорадка: модификатор температуры LSO.
        m.bodyTemp = 39.0;
        SurvivalService.prepareStep(p, data(p), new StepInput(0.5), 0);
        double fever = (39.0 - s.normalBodyTemp - 0.3) * s.feverToLso;
        h.assertTrue(Math.abs(data(p).lastLsoFever - fever) < 1e-9, "лихорадка передана в LSO");
        m.bodyTemp = s.normalBodyTemp;
        SurvivalService.prepareStep(p, data(p), new StepInput(0.5), 0);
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
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 400));
        p.hurt(p.damageSources().magic(), 1.0f);
        h.assertTrue(wounds(m) == 0 && m.nauseaSeconds > 0, "яд: без ран, тошнота");
        h.assertTrue(Examination.complaints(m, s).contains("nausea"), "жалоба «тошнит»");
        VanillaEffects.prepareStep(p, m, s.poisonVomitIntervalSeconds);
        p.removeEffect(MobEffects.POISON);
        // Мгновенный урон: только острая боль (сбрасываем ванильную неуязвимость после тика яда).
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().magic(), 6.0f);
        h.assertTrue(wounds(m) == 0 && m.acutePain >= 30 && m.acutePainSeconds > 0, "мгновенный урон: боль без ран, было " + m.acutePain);
        // Золотое яблоко — адреналин.
        var apple = new ItemStack(Items.GOLDEN_APPLE);
        VanillaEffects.onUseFinish(new LivingEntityUseItemEvent.Finish(p, apple, 0,
                ItemStack.EMPTY));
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
        m.part(BodyPart.RIGHT_THIGH).wounds.add(new Wound(WoundType.CUT, 60));
        m.part(BodyPart.RIGHT_THIGH).arterial = true;
        m.bloodVolume = m.normalBlood(s) * 0.4;
        m.down = MedicalState.Down.KNOCKDOWN;
        var r = new StepResult();
        r.events.add(StepResult.Event.WENT_DOWN);
        // Без тотема — лежит.
        DownedService.onStep(p, m, r);
        h.assertTrue(m.down == MedicalState.Down.KNOCKDOWN, "без тотема лежит");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING, 2));
        DownedService.onStep(p, m, r);
        h.assertTrue(!m.isDown(), "тотем поднял");
        h.assertTrue(Math.abs(m.bloodFraction(s) - s.totemBloodFraction) < 1e-6, "кровь до 60 %");
        h.assertTrue(!m.part(BodyPart.RIGHT_THIGH).arterial, "артерия не кровит");
        h.assertTrue(p.getOffhandItem().getCount() == 1, "тотем израсходован");
        // Мгновенно смертельное попадание — тоже спасает, последний тотем уходит.
        DownedService.lethal(p, DownedService.FINISHED, null);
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
        var w = new Wound(WoundType.CUT, 30);
        w.sutured = true;
        w.sutureQuality = 0.6;
        m.part(BodyPart.LEFT_UPPER_ARM).wounds.add(w);
        MedicalState copy = new MedicalState(s);
        MedicalNbt.read(copy, MedicalNbt.write(m), s);
        var cw = copy.part(BodyPart.LEFT_UPPER_ARM).wounds.get(0);
        h.assertTrue(cw.sutured && Math.abs(cw.sutureQuality - 0.6) < 1e-6, "швы и их качество сохранены");
        h.succeed();
    }

    /** Стерилизатор с инвентарём (замечание 09.10, М3): ПКМ предметом кладёт внутрь, при закрытой крышке цикл всё очищает. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void sterilizerInventoryCycle(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(pos, ModBlocks.STERILIZER.get().defaultBlockState());
        ServerPlayer p = player(h, 2.5, 2.5);
        var scalpel = new ItemStack(ModItems.SCALPEL.get());
        SurgicalInstrumentItem.setSterile(scalpel, false);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DIRTY_SYRINGE.get(), 3));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(
                p, InteractionHand.MAIN_HAND, pos, hit));
        h.assertTrue(p.getMainHandItem().isEmpty(), "шприцы ушли в стерилизатор");
        p.setItemInHand(InteractionHand.MAIN_HAND, scalpel);
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(
                p, InteractionHand.MAIN_HAND, pos, hit));
        var be = (HospitalStorageBlockEntity) h.getLevel().getBlockEntity(pos);
        h.assertTrue(be != null && be.needsWork(), "есть работа");
        int was = MedicalSettings.get().sterilizeSeconds;
        MedicalSettings.get().sterilizeSeconds = 10;     // в тесте — 10 секунд
        h.runAfterDelay(10 * 20 + 20, () -> {
            MedicalSettings.get().sterilizeSeconds = was;
            h.assertTrue(!be.needsWork(), "цикл прошёл");
            h.assertTrue(be.getItem(0).is(ModItems.SYRINGE.get()) && be.getItem(0).getCount() == 3, "шприцы чистые");
            h.assertTrue(SurgicalInstrumentItem.isSterile(be.getItem(1)), "скальпель стерилен");
            h.succeed();
        });
    }
}
