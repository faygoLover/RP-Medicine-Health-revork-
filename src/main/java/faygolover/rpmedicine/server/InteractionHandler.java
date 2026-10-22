package faygolover.rpmedicine.server;

import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.TreatmentAction;
import faygolover.rpmedicine.data.ItemRules;
import faygolover.rpmedicine.hospital.HospitalBlocks;
import faygolover.rpmedicine.hospital.HospitalService;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.item.GmScannerItem;
import faygolover.rpmedicine.item.MedicalContainerItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * Взаимодействия: лечение предметом по себе и другому (быстрый способ, п. 6.1 ТЗ), СЛР и переноска
 * пустой рукой, запреты для лежачего (п. 5.3) и несущего тело (п. 5.2).
 */
public final class InteractionHandler {
    private InteractionHandler() {}

    public static boolean canUseWeapons(ServerPlayer sp) {
        if (Medical.isDown(sp)) return false;
        MedicalData d = Medical.data(sp);
        return d == null || (!d.carrying && !d.lastMods.armsDisabled);
    }

    /** ПКМ по сущности. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Player p = event.getEntity();
        if (Medical.isDown(p)) {
            cancel(event);
            return;
        }
        if (!(event.getTarget() instanceof LivingEntity target) || !Medical.isPatient(target)) return;
        ItemStack main = p.getMainHandItem();
        boolean carryOnGesture = p.isShiftKeyDown() && main.isEmpty();
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            // Вторая рука: не мешаем, но жест Carry On по людям запрещён.
            if (carryOnGesture && Integrations.carryOn() && ServerConfig.BLOCK_CARRY_ON.get()) cancel(event);
            return;
        }
        if (main.getItem() instanceof GmScannerItem) return;
        if (event.getLevel().isClientSide) {
            // Клиент: жест переноски и медпредметы поглощаем, чтобы не сработали чужие действия.
            // CONSUME, а не SUCCESS: рука не машет на каждый повтор ПКМ (мешок Амбу, замечание 70).
            if (carryOnGesture || main.is(faygolover.rpmedicine.menu.MedicalContainerMenu.MEDICAL_ITEMS)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
            // СЛР пустой рукой: рука вытянута, а не машет на каждый повтор.
            else if (main.isEmpty() && faygolover.rpmedicine.client.ClientInteraction.isDowned(target)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
            return;
        }
        ServerPlayer sp = (ServerPlayer) p;
        // Шланг стойки в руке: подключить к катетеру (замечание 35).
        if (main.isEmpty() && faygolover.rpmedicine.hospital.IvStandService.holdingHose(sp)) {
            if (faygolover.rpmedicine.hospital.IvStandService.onPatient(sp, target)) cancel(event);
            return;
        }
        ItemRules.Spec spec = ItemRules.specFor(main);
        if (spec != null) {
            if (TreatmentService.startWithItem(sp, target, sp.getInventory().selected, null)) cancel(event);
            return;
        }
        if (main.isEmpty() && Medical.isDown(target)) {
            if (sp.isShiftKeyDown()) CarryService.pickUp(sp, target);
            else TreatmentService.hold(sp, target, TreatmentAction.CPR, 0);
            cancel(event);
            return;
        }
        // Carry On не поднимает игроков и тела: у мода своя переноска.
        if (carryOnGesture && Integrations.carryOn() && ServerConfig.BLOCK_CARRY_ON.get()) cancel(event);
    }

    /**
     * Жест Carry On здесь не гасим: игра шлёт серверу обычный ПКМ ({@link #onEntityInteract}) только если этот
     * «точечный» ПКМ не поглощён. Раньше он поглощался — и с Carry On в сборке Shift+ПКМ по лежачему не доходил до
     * сервера, тело нельзя было взять. Carry On слушает только обычный ПКМ на сервере, там его и запрещаем.
     */
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        Player p = event.getEntity();
        if (Medical.isDown(p)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    /** CONSUME, а не SUCCESS: при SUCCESS сервер рассылает ванильный взмах руки (замечание 06.10). */
    private static void cancel(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
    }

    /** ПКМ предметом в воздух: лечение себя. */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player p = event.getEntity();
        if (Medical.isDown(p)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.getItem() instanceof GmScannerItem || stack.getItem() instanceof MedicalContainerItem) return;
        // Шприц в руке, флакон во второй — набрать (решения, п. 1.16). Пустой шприц сам ничего не делает.
        if (event.getHand() == InteractionHand.MAIN_HAND && stack.is(faygolover.rpmedicine.registry.ModItems.SYRINGE.get())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            if (!event.getLevel().isClientSide && faygolover.rpmedicine.server.VialService.canDraw((ServerPlayer) p))
                faygolover.rpmedicine.server.VialService.start((ServerPlayer) p);
            return;
        }
        if (event.getLevel().isClientSide) {
            if (stack.is(faygolover.rpmedicine.menu.MedicalContainerMenu.MEDICAL_ITEMS)) {
                event.setCanceled(true);
                // CONSUME: рука не «бьёт» перед анимацией применения (замечание автора 06.10).
                event.setCancellationResult(InteractionResult.CONSUME);
            }
            return;
        }
        ServerPlayer sp = (ServerPlayer) p;
        if (!canUseWeapons(sp) && stack.getItem() instanceof ProjectileWeaponItem) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        ItemRules.Spec spec = ItemRules.specFor(stack);
        if (spec == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        if (spec.action().target == TreatmentAction.Target.HOLD) return;
        int slot = event.getHand() == InteractionHand.MAIN_HAND ? sp.getInventory().selected : 40;
        TreatmentService.startWithItem(sp, sp, slot, null);
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player p = event.getEntity();
        // Без обеих рук двери, рычаги, сундуки не открыть (замечание живого теста 26).
        // Лечь на койку можно и без рук.
        boolean armlessBlocked = faygolover.rpmedicine.core.Limbs.armless(limbMask(p)) && !HospitalBlocks.isBed(event.getLevel().getBlockState(event.getPos()));
        if (Medical.isDown(p) || armlessBlocked) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        // Лабораторный стол: пробирка в руке (второй этап, п. 3).
        if (p.getMainHandItem().is(faygolover.rpmedicine.registry.ModItems.BLOOD_SAMPLE.get())
                && HospitalBlocks.is(event.getLevel().getBlockState(event.getPos()), faygolover.rpmedicine.hospital.HospitalFunction.LAB)) {
            if (!event.getLevel().isClientSide) LabService.onUseBlock((ServerPlayer) p, event.getPos());
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        // Свой стерилизатор (с инвентарём) — всегда, без карты функций датапака: предмет внутрь, цикл идёт сам.
        if (faygolover.rpmedicine.hospital.HospitalStorageBlockEntity.sterilizable(p.getMainHandItem())
                && event.getLevel().getBlockEntity(event.getPos()) instanceof faygolover.rpmedicine.hospital.HospitalStorageBlockEntity sbe
                && sbe.kind() == faygolover.rpmedicine.hospital.HospitalGeoBlock.Kind.STERILIZER) {
            if (!event.getLevel().isClientSide) putInSterilizer(p, event.getLevel(), event.getPos());
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        // Стерилизатор: грязные шприцы и пробирки (вся стопка) снова чистые.
        if ((p.getMainHandItem().is(faygolover.rpmedicine.registry.ModItems.DIRTY_SYRINGE.get())
                || p.getMainHandItem().is(faygolover.rpmedicine.registry.ModItems.DIRTY_TEST_TUBE.get()))
                && HospitalBlocks.is(event.getLevel().getBlockState(event.getPos()), faygolover.rpmedicine.hospital.HospitalFunction.STERILIZER)) {
            if (!event.getLevel().isClientSide) {
                ItemStack dirty = p.getMainHandItem();
                var clean = dirty.is(faygolover.rpmedicine.registry.ModItems.DIRTY_SYRINGE.get())
                        ? faygolover.rpmedicine.registry.ModItems.SYRINGE.get() : faygolover.rpmedicine.registry.ModItems.TEST_TUBE.get();
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(clean, dirty.getCount()));
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("rpmedicine.msg.sterilized"), true);
                faygolover.rpmedicine.hospital.HospitalGeoBlock.animate(event.getLevel(), event.getPos());
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        // Стерилизатор: инструмент в руке снова стерилен (второй этап, п. 2.1).
        if (p.getMainHandItem().getItem() instanceof faygolover.rpmedicine.item.SurgicalInstrumentItem
                && HospitalBlocks.is(event.getLevel().getBlockState(event.getPos()), faygolover.rpmedicine.hospital.HospitalFunction.STERILIZER)) {
            if (!event.getLevel().isClientSide) {
                faygolover.rpmedicine.item.SurgicalInstrumentItem.setSterile(p.getMainHandItem(), true);
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("rpmedicine.msg.sterilized"), true);
                faygolover.rpmedicine.hospital.HospitalGeoBlock.animate(event.getLevel(), event.getPos());
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        // Несёшь тело: Shift+ПКМ по блоку — положить туда; по койке — на койку.
        boolean carrying = p instanceof ServerPlayer spc ? CarryService.isCarrying(spc) : !p.getPassengers().isEmpty();
        if (carrying && p.isShiftKeyDown() && !HospitalBlocks.isBed(event.getLevel().getBlockState(event.getPos()))) {
            if (!event.getLevel().isClientSide)
                CarryService.dropAt((ServerPlayer) p, event.getPos().relative(event.getFace() != null ? event.getFace() : net.minecraft.core.Direction.UP));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        // Больничная койка: лечь пустой рукой или положить того, кого несёшь (второй этап, п. 2.2).
        if (!carrying && (p.isShiftKeyDown() || !p.getMainHandItem().isEmpty())) return;
        if (!HospitalBlocks.isBed(event.getLevel().getBlockState(event.getPos()))) return;
        boolean handled = !event.getLevel().isClientSide
                ? HospitalService.onUseBlock((ServerPlayer) p, event.getPos())
                : true;
        if (handled) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (Medical.isDown(event.getEntity())) event.setCanceled(true);
    }

    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player p = event.getEntity();
        if (p.level().isClientSide) {
            // Клиент предсказывает ломание сам — те же множители, иначе блок «отскакивает».
            faygolover.rpmedicine.client.ClientInteraction.onBreakSpeed(event);
            return;
        }
        if (Medical.isDown(p)) {
            event.setNewSpeed(0);
            return;
        }
        MedicalData d = p instanceof ServerPlayer sp ? Medical.data(sp) : null;
        if (d != null && d.lastMods.breakSpeed < 1.0) event.setNewSpeed(event.getNewSpeed() * (float) d.lastMods.breakSpeed);
    }

    public static void onAttack(AttackEntityEvent event) {
        Player p = event.getEntity();
        if (p.level().isClientSide) {
            if (faygolover.rpmedicine.client.ClientInteraction.armsDisabled()) event.setCanceled(true);
            return;
        }
        if (Medical.isDown(p)) {
            event.setCanceled(true);
            return;
        }
        MedicalData d = p instanceof ServerPlayer sp ? Medical.data(sp) : null;
        // Обе руки сломаны: не ударить (п. 2.4 ТЗ).
        if (d != null && d.lastMods.armsDisabled) {
            event.setCanceled(true);
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("rpmedicine.msg.arms_disabled"), true);
        }
    }

    public static void onToss(ItemTossEvent event) {
        Player p = event.getPlayer();
        if (!p.level().isClientSide && Medical.isDown(p)) {
            // Лежачий не бросает вещи: возвращаем в инвентарь.
            ItemStack s = event.getEntity().getItem().copy();
            event.setCanceled(true);
            if (!p.getInventory().add(s)) p.drop(s, true, false);
        }
    }

    public static void onPickup(EntityItemPickupEvent event) {
        if (Medical.isDown(event.getEntity()) || faygolover.rpmedicine.core.Limbs.armless(limbMask(event.getEntity()))) event.setCanceled(true);
    }

    /** Отсутствующие части без протеза: на сервере — из состояния, на клиенте — из пакета видимости конечностей. */
    public static int limbMask(Player p) {
        if (p.level().isClientSide) return faygolover.rpmedicine.client.ClientState.MISSING_LIMBS.getOrDefault(p.getId(), 0);
        var m = Medical.state(p);
        return m != null ? PatientTicker.limbMask(m) : 0;
    }

    /** Использование предметов: дольше при плохой руке; лук и арбалет — нельзя лежачему, несущему, без рук. */
    public static void onUseStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player cp && cp.level().isClientSide) {
            faygolover.rpmedicine.client.ClientInteraction.onUseStart(event);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        if (event.getItem().getItem() instanceof ProjectileWeaponItem && !canUseWeapons(sp)) {
            event.setCanceled(true);
            return;
        }
        faygolover.rpmedicine.core.MedicalState ms = Medical.state(sp);
        if (Medical.isDown(sp) || ms != null && ms.restrained) {
            event.setCanceled(true);
        }
    }

    /**
     * Плохая рука: еда и питьё идут медленнее. Длительность не увеличиваем (анимация руки считает её от
     * «родной» длительности предмета: при большей рука опускается, а жевание ещё идёт) — вместо этого
     * часть тиков откатывается назад, одинаково на клиенте и сервере.
     */
    public static void onUseTick(LivingEntityUseItemEvent.Tick event) {
        double factor;
        if (event.getEntity() instanceof Player cp && cp.level().isClientSide) {
            factor = faygolover.rpmedicine.client.ClientInteraction.useTimeFactor(cp);
        } else if (event.getEntity() instanceof ServerPlayer sp) {
            MedicalData d = Medical.data(sp);
            // «Приелось» (ест дольше) — в RP Culinary.
            factor = d != null ? d.lastMods.useTimeFactor : 1.0;
        } else {
            return;
        }
        if (slowTick(event.getEntity().tickCount, factor) && event.getDuration() < event.getItem().getUseDuration())
            event.setDuration(event.getDuration() + 1);
    }

    /** Откатить ли этот тик: доля откатов 1 − 1/factor, равномерно по времени. */
    static boolean slowTick(int tick, double factor) {
        if (factor <= 1.0) return false;
        double k = 1 - 1 / Math.min(factor, 10);
        return Math.floor(tick * k) != Math.floor((tick - 1) * k);
    }

    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof Player cp && cp.level().isClientSide) {
            faygolover.rpmedicine.client.ClientInteraction.onJump(cp);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer sp) {
            MedicalData d = Medical.data(sp);
            if (d != null) d.jumps++;
        }
    }

    /**
     * Свой стерилизатор (блок с инвентарём, замечание 09.10, М3): предмет из руки кладётся внутрь, цикл начнётся сам.
     * Чужие блоки, назначенные стерилизатором в датапаке, стерилизуют сразу (ветки ниже).
     */
    private static boolean putInSterilizer(net.minecraft.world.entity.player.Player p, net.minecraft.world.level.Level level,
                                           net.minecraft.core.BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof faygolover.rpmedicine.hospital.HospitalStorageBlockEntity be)
                || be.kind() != faygolover.rpmedicine.hospital.HospitalGeoBlock.Kind.STERILIZER) return false;
        ItemStack left = be.insert(p.getMainHandItem());
        boolean moved = left.getCount() != p.getMainHandItem().getCount();
        p.setItemInHand(InteractionHand.MAIN_HAND, left);
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable(moved ? "rpmedicine.sterilizer.put" : "rpmedicine.sterilizer.full"), true);
        if (moved) faygolover.rpmedicine.hospital.HospitalGeoBlock.lidSound(level, pos, faygolover.rpmedicine.hospital.HospitalGeoBlock.Kind.STERILIZER, false);
        return true;
    }
}
