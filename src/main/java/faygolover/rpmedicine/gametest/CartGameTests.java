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
import net.minecraft.world.entity.EntityType;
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
}
