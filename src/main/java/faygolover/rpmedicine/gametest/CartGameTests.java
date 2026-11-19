package faygolover.rpmedicine.gametest;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.entity.MedCartEntity;
import faygolover.rpmedicine.hospital.SurgicalLampBlock;
import faygolover.rpmedicine.registry.ModBlocks;
import faygolover.rpmedicine.registry.ModEntities;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.server.CarryService;
import faygolover.rpmedicine.server.DownedService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import faygolover.rpmedicine.menu.MedicalStorageMenu;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import faygolover.rpmedicine.server.DamageHandler;
import net.minecraftforge.event.entity.living.LivingAttackEvent;

import static faygolover.rpmedicine.gametest.MedicalGameTests.T;
import static faygolover.rpmedicine.gametest.MedicalGameTests.noDeath;
import static faygolover.rpmedicine.gametest.MedicalGameTests.player;
import static faygolover.rpmedicine.gametest.MedicalGameTests.remove;
import static faygolover.rpmedicine.gametest.MedicalGameTests.state;

/** Кресло, каталка, хирургическая лампа (27.10.2026). Клиентское (рендер, звук, поза) здесь не проверить. */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class CartGameTests {
    private CartGameTests() {}

    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    /** Кресло смотрит на +Z (поворот 0): «сзади» — меньше z. */
    private static MedCartEntity cart(GameTestHelper h, EntityType<MedCartEntity> type, double x, double z) {
        MedCartEntity c = type.create(h.getLevel());
        // Верх пола площадки — на высоте 2 (игроки тестов стоят «в полу», им не мешает).
        Vec3 v = h.absoluteVec(new Vec3(x, 2, z));
        c.moveTo(v.x, v.y, v.z, 0, 0);
        h.getLevel().addFreshEntity(c);
        return c;
    }

    /** Сесть спереди, взяться сзади: везёт перед собой, медленнее; Shift — отпустил; забрать — только пустое. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void wheelchairSitPushRelease(GameTestHelper h) {
        noDeath(false);
        MedCartEntity c = cart(h, ModEntities.WHEELCHAIR.get(), 3.5, 3.5);
        ServerPlayer rider = player(h, 3.5, 4.8);
        ServerPlayer pusher = player(h, 3.5, 2.4);
        c.interact(rider, MAIN);
        h.assertTrue(rider.getVehicle() == c, "ПКМ спереди — сел");
        h.assertTrue(c.getControllingPassenger() == rider, "сидящий катится сам");

        double speed0 = pusher.getAttributeValue(Attributes.MOVEMENT_SPEED);
        c.interact(pusher, MAIN);
        h.assertTrue(c.pusher() == pusher && c.getControllingPassenger() == null, "взялся за ручки сзади, сам сидящий не рулит");
        h.assertTrue(pusher.getAttributeValue(Attributes.MOVEMENT_SPEED) < speed0, "везущий идёт медленнее");
        h.assertTrue(MedCartEntity.pushedBy(pusher) == c, "сервер помнит, кто везёт");

        // Везущий шагнул вперёд — кресло на длине рук перед ним, сидящий в кресле.
        pusher.moveTo(pusher.getX(), pusher.getY(), pusher.getZ() + 1.0, 0, 0);
        for (int i = 0; i < 4; i++) c.tick();
        h.assertTrue(Math.abs(c.getZ() - (pusher.getZ() + 1.0)) < 0.15 && Math.abs(c.getX() - pusher.getX()) < 0.15,
                "кресло перед везущим, dz=" + (c.getZ() - pusher.getZ()));
        h.assertTrue(rider.getVehicle() == c, "сидящий не выпал");

        pusher.setShiftKeyDown(true);
        c.tick();
        pusher.setShiftKeyDown(false);
        h.assertTrue(c.pusher() == null && MedCartEntity.pushedBy(pusher) == null, "Shift — отпустил");
        h.assertTrue(Math.abs(pusher.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed0) < 1e-6, "скорость вернулась");

        pusher.setShiftKeyDown(true);
        c.interact(pusher, MAIN);
        h.assertTrue(!c.isRemoved(), "с человеком не забрать");
        rider.stopRiding();
        h.assertTrue(rider.getVehicle() == null, "в сознании встаёт сам");
        c.interact(pusher, MAIN);
        pusher.setShiftKeyDown(false);
        h.assertTrue(c.isRemoved() && pusher.getInventory().contains(ModItems.WHEELCHAIR.get().getDefaultInstance()), "забрал креслом в инвентарь");
        remove(h, rider, pusher);
        h.succeed();
    }

    /** Медик кладёт на каталку того, кого тащит; лежачий сам не слезает; снять — снова волоком. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void stretcherDraggedPatient(GameTestHelper h) {
        noDeath(false);
        MedCartEntity c = cart(h, ModEntities.STRETCHER.get(), 1.5, 3.5);
        ServerPlayer medic = player(h, 3.5, 2.5);
        ServerPlayer patient = player(h, 3.5, 3.5);
        state(patient).down = MedicalState.Down.FAINT;
        state(patient).painShock = true;
        h.assertTrue(CarryService.pickUp(medic, patient), "взял волоком");
        c.interact(medic, MAIN);
        h.assertTrue(patient.getVehicle() == c && !CarryService.isCarrying(medic), "уложил на каталку");
        patient.stopRiding();
        h.assertTrue(patient.getVehicle() == c, "без сознания сам не слезает");
        h.assertTrue(c.getControllingPassenger() == null, "каталкой лежащий не правит");
        h.assertTrue(CarryService.pickUp(medic, patient), "снял волоком");
        h.assertTrue(!patient.isPassenger() && CarryService.isCarrying(medic), "снят с каталки и тащится");
        CarryService.dropCarried(medic);
        remove(h, medic, patient);
        h.succeed();
    }

    /** Потерял сознание в кресле — остаётся сидеть; в кресло — только игрока, тело — на каталку. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void wheelchairFaintStaysSeated(GameTestHelper h) {
        noDeath(false);
        MedCartEntity c = cart(h, ModEntities.WHEELCHAIR.get(), 3.5, 3.5);
        ServerPlayer p = player(h, 3.5, 4.8);
        c.interact(p, MAIN);
        h.assertTrue(p.getVehicle() == c, "сел");
        MedicalState m = state(p);
        m.down = MedicalState.Down.FAINT;
        m.painShock = true;
        DownedService.onWentDown(p, m);
        h.assertTrue(p.getVehicle() == c, "обморок — остался в кресле");
        MedCartEntity.unseat(p);
        h.assertTrue(p.getVehicle() == null, "мод снимает сам");
        remove(h, p);
        h.succeed();
    }

    /**
     * На каталке лежит и на сервере — низкий хитбокс, глаза у ложа (Ж2); удара «в стене» нет (Ж5, G3);
     * за ручками каталка поднимается на 0,6, как кресло (03.11).
     */
    @GameTest(template = T, timeoutTicks = 60)
    public static void stretcherRiderLiesNoWallDamage(GameTestHelper h) {
        noDeath(false);
        MedCartEntity c = cart(h, ModEntities.STRETCHER.get(), 2.5, 3.5);
        ServerPlayer p = player(h, 3.8, 3.5); // сбоку: у торца он взялся бы за ручки
        ServerPlayer pusher = player(h, 2.5, 1.5);
        c.interact(p, MAIN);
        h.assertTrue(p.getVehicle() == c, "лёг");
        h.assertTrue(p.getBbHeight() < 1f && p.getEyeHeight() < 0.5f, "хитбокс лежачего, а не в рост: " + p.getBbHeight());
        // Через само событие: у свежего игрока теста и так неуязвимость после появления.
        var attack = new LivingAttackEvent(p, p.damageSources().inWall(), 1f);
        DamageHandler.onAttack(attack);
        h.assertTrue(attack.isCanceled(), "удара «в стене» нет");
        h.assertTrue(c.grab(pusher, false), "взялся за ручки");
        h.runAfterDelay(2, () -> {
            h.assertTrue(Math.abs(c.maxUpStep() - 0.6f) < 1e-3, "за ручками — уступ 0,6: " + c.maxUpStep());
            c.release();
            MedCartEntity.unseat(p);
            h.assertTrue(p.getBbHeight() > 1.5f, "встал — снова в рост");
            remove(h, p, pusher);
            h.succeed();
        });
    }

    /** Лампа — только под потолком; ПКМ включает (свет 15) и выключает. */
    @GameTest(template = T, timeoutTicks = 40)
    public static void surgicalLampToggle(GameTestHelper h) {
        BlockPos lamp = h.absolutePos(new BlockPos(2, 3, 2));
        BlockState st = ModBlocks.SURGICAL_LAMP.get().defaultBlockState();
        h.assertTrue(!st.canSurvive(h.getLevel(), lamp), "без потолка не висит");
        h.getLevel().setBlockAndUpdate(lamp.above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(st.canSurvive(h.getLevel(), lamp), "под камнем висит");
        h.getLevel().setBlockAndUpdate(lamp, st);
        ServerPlayer p = player(h, 2.5, 3.5);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(lamp), Direction.DOWN, lamp, false);
        h.getLevel().getBlockState(lamp).use(h.getLevel(), p, MAIN, hit);
        BlockState on = h.getLevel().getBlockState(lamp);
        h.assertTrue(on.getValue(SurgicalLampBlock.LIT) && on.getLightEmission() == 15, "включена, свет 15");
        on.use(h.getLevel(), p, MAIN, hit);
        BlockState off = h.getLevel().getBlockState(lamp);
        h.assertTrue(!off.getValue(SurgicalLampBlock.LIT) && off.getLightEmission() == 0, "выключена");
        h.getLevel().setBlockAndUpdate(lamp.above(), Blocks.AIR.defaultBlockState());
        h.assertTrue(h.getLevel().getBlockState(lamp).isAir(), "сняли потолок — упала");
        remove(h, p);
        h.succeed();
    }

    // ------------------------------------------------------------------ грузовая тележка (19.11.2026)

    private static void fill(MedCartEntity c, int slots) {
        for (int i = 0; i < c.cargoInventory().getContainerSize(); i++)
            c.cargoInventory().setItem(i, i < slots ? new ItemStack(Items.COBBLESTONE) : ItemStack.EMPTY);
    }

    /** Шалкеры в инвентарь не кладутся (ни рукой в окне, ни Shift-кликом), остальное — кладётся. */
    @GameTest(template = T, timeoutTicks = 60)
    public static void cargoRefusesShulker(GameTestHelper h) {
        MedCartEntity c = cart(h, ModEntities.CARGO_CART.get(), 3.5, 3.5);
        ServerPlayer p = player(h, 3.5, 2.5);
        var menu = new MedicalStorageMenu(1, p.getInventory(), c.cargoInventory(), 3, MedicalStorageMenu.CARGO);
        h.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(Items.SHULKER_BOX)), "шалкер не ложится");
        h.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(Items.RED_SHULKER_BOX)), "цветной шалкер не ложится");
        h.assertTrue(menu.getSlot(0).mayPlace(new ItemStack(Items.CHEST)) && menu.getSlot(0).mayPlace(new ItemStack(Items.IRON_INGOT)),
                "сундук и слитки ложатся");
        h.assertTrue(!c.cargoInventory().canPlaceItem(0, new ItemStack(Items.SHULKER_BOX)), "и контейнер не принимает");
        remove(h, p);
        c.discard();
        h.succeed();
    }

    /** Коробки: открыта, пока ряд из 9 не полон; полный ряд — закрыта; вручную Shift+ПКМ, автоматика сбрасывает. */
    @GameTest(template = T, timeoutTicks = 60)
    public static void cargoBoxesOpenByRows(GameTestHelper h) {
        MedCartEntity c = cart(h, ModEntities.CARGO_CART.get(), 3.5, 3.5);
        h.assertTrue(c.cargoFilled() == 0 && c.cargoOpenMask() == 0, "пустая: коробок нет");
        fill(c, 1);
        h.assertTrue(c.cargoFilled() == 1 && c.cargoOpenMask() == 0b001, "1 слот: первая открыта");
        fill(c, 8);
        h.assertTrue(c.cargoOpenMask() == 0b001, "8 слотов: первая открыта");
        fill(c, 9);
        h.assertTrue(c.cargoOpenMask() == 0, "полный ряд из 9: закрыта");
        fill(c, 10);
        h.assertTrue(c.cargoOpenMask() == 0b010, "10 слотов: первая закрыта, вторая открыта");
        fill(c, 27);
        h.assertTrue(c.cargoOpenMask() == 0, "27 слотов: все закрыты");
        ServerPlayer p = player(h, 3.5, 2.5);
        p.setShiftKeyDown(true);
        // Верхняя коробка: 0,5 + 14 px = 14,5 px над полом.
        h.assertTrue(MedCartEntity.boxAtHeight(14.5 / 16.0) == 2 && MedCartEntity.boxAtHeight(0.01) == -1, "высота → коробка");
        c.interactAt(p, new Vec3(0, 14.5 / 16.0, 0), MAIN);
        h.assertTrue(c.cargoOpenMask() == 0b100, "Shift+ПКМ по верхней — открыл вручную");
        c.interactAt(p, new Vec3(0, 14.5 / 16.0, 0), MAIN);
        h.assertTrue(c.cargoOpenMask() == 0, "ещё раз — закрыл");
        c.interactAt(p, new Vec3(0, 14.5 / 16.0, 0), MAIN);
        fill(c, 20);
        h.assertTrue(c.cargoOpenMask() == MedCartEntity.autoOpenMask(20), "когда автоматика переключила коробку, ручное сброшено");
        p.setShiftKeyDown(false);
        remove(h, p);
        c.discard();
        h.succeed();
    }

    /** Сохранение: содержимое переживает перезагрузку. */
    @GameTest(template = T, timeoutTicks = 60)
    public static void cargoSaveLoad(GameTestHelper h) {
        MedCartEntity c = cart(h, ModEntities.CARGO_CART.get(), 3.5, 3.5);
        fill(c, 12);
        c.cargoInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
        CompoundTag tag = new CompoundTag();
        c.saveWithoutId(tag);
        MedCartEntity d = ModEntities.CARGO_CART.get().create(h.getLevel());
        d.load(tag);
        h.assertTrue(d.cargoFilled() == 12, "занято 12, а " + d.cargoFilled());
        h.assertTrue(d.cargoInventory().getItem(3).is(Items.DIAMOND) && d.cargoInventory().getItem(3).getCount() == 5, "стопка на месте");
        h.assertTrue(d.cargoOpenMask() == 0b010, "после загрузки вторая коробка открыта");
        c.discard();
        d.discard();
        h.succeed();
    }

    /** Удар ломает: всё выпадает, тележка тоже; держащий ручки не ломает; пустую можно забрать Shift+ПКМ. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void cargoBreakDropsAndPickup(GameTestHelper h) {
        noDeath(false);
        MedCartEntity c = cart(h, ModEntities.CARGO_CART.get(), 3.5, 3.5);
        ServerPlayer p = player(h, 3.5, 2.5);
        fill(c, 5);
        p.setShiftKeyDown(true);
        c.interact(p, MAIN);
        p.setShiftKeyDown(false);
        h.assertTrue(!c.isRemoved(), "с грузом не забрать");
        c.interact(p, MAIN);
        h.assertTrue(c.pusher() == p, "ПКМ пустой рукой сзади — взялся");
        h.assertTrue(!c.hurt(p.damageSources().playerAttack(p), 1f) && !c.isRemoved(), "держащий ручки не ломает");
        c.release();
        h.assertTrue(c.hurt(p.damageSources().playerAttack(p), 1f) && c.isRemoved(), "удар ломает");
        AABB around = new AABB(h.absolutePos(new BlockPos(0, 0, 0)).getCenter(), h.absolutePos(new BlockPos(8, 6, 8)).getCenter());
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, around.inflate(2));
        int stone = 0;
        boolean cartItem = false;
        for (ItemEntity e : drops) {
            if (e.getItem().is(Items.COBBLESTONE)) stone += e.getItem().getCount();
            if (e.getItem().is(ModItems.CARGO_CART.get())) cartItem = true;
        }
        h.assertTrue(stone == 5 && cartItem, "выпали 5 булыжников и тележка: " + stone + " " + cartItem);
        drops.forEach(ItemEntity::discard);

        MedCartEntity e = cart(h, ModEntities.CARGO_CART.get(), 3.5, 3.5);
        p.setShiftKeyDown(true);
        e.interact(p, MAIN);
        p.setShiftKeyDown(false);
        h.assertTrue(e.isRemoved() && p.getInventory().contains(ModItems.CARGO_CART.get().getDefaultInstance()), "пустую забрал предметом");
        remove(h, p);
        h.succeed();
    }

    /** Упёрлись в блок выше 0,6: тележка стоит на месте, не дрожит и не отскакивает; не наезжает на везущего. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void cargoBlockedDoesNotShake(GameTestHelper h) {
        noDeath(false);
        h.setBlock(new BlockPos(3, 2, 6), Blocks.STONE);
        h.setBlock(new BlockPos(3, 3, 6), Blocks.STONE);
        MedCartEntity c = cart(h, ModEntities.CARGO_CART.get(), 3.5, 3.5);
        ServerPlayer p = player(h, 3.5, 2.55);
        fill(c, 10);
        c.interact(p, MAIN);
        h.assertTrue(c.pusher() == p, "взялся за ручки");
        for (int i = 0; i < 4; i++) c.tick();
        h.assertTrue(c.getZ() - p.getZ() >= 0.74, "тележка не наезжает на везущего: dz=" + (c.getZ() - p.getZ()));
        double wallZ = h.absolutePos(new BlockPos(3, 2, 6)).getZ();
        double last = Double.NaN, worst = 0;
        for (int i = 0; i < 80; i++) {
            // Везущий идёт вперёд и вперёд, пока не упрётся (его самого блок не держит — это тест).
            p.moveTo(p.getX(), p.getY(), Math.min(p.getZ() + 0.12, wallZ - 0.6), 0, 0);
            c.tick();
            if (i > 40 && !Double.isNaN(last)) worst = Math.max(worst, Math.abs(c.getZ() - last));
            last = c.getZ();
        }
        h.assertTrue(worst < 1e-3, "стоит на месте, а шаг до " + worst);
        h.assertTrue(c.getZ() < wallZ - 0.4, "в блок не зашла: z=" + c.getZ());
        c.release();
        remove(h, p);
        c.discard();
        h.succeed();
    }

    /** Заезжает на плиту (0,5 ≤ 0,6) за ручки. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void cargoClimbsSlab(GameTestHelper h) {
        noDeath(false);
        h.setBlock(new BlockPos(1, 2, 6), Blocks.STONE_SLAB);
        MedCartEntity c = cart(h, ModEntities.CARGO_CART.get(), 1.5, 3.5);
        ServerPlayer p = player(h, 1.5, 2.55);
        c.interact(p, MAIN);
        double y0 = c.getY(), maxY = y0;
        for (int i = 0; i < 80; i++) {
            p.moveTo(p.getX(), p.getY(), p.getZ() + 0.1, 0, 0);
            c.tick();
            maxY = Math.max(maxY, c.getY());
        }
        h.assertTrue(maxY - y0 > 0.4, "вышла на плиту (0,5), поднялась на " + (maxY - y0));
        c.release();
        remove(h, p);
        c.discard();
        h.succeed();
    }
}
