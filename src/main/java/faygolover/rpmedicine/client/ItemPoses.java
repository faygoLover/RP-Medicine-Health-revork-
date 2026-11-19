package faygolover.rpmedicine.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import faygolover.rpmedicine.client.geo.GeoItemRenderer;

/**
 * Клиентская часть предметов мода: 3D-модели (GeoItemRenderer) и хват (замечание 06.10: инструменты держать
 * как положено). Крупные вещи — двумя руками перед собой; какие и как — {@link HoldPoses} (настраивается в галерее).
 */
public final class ItemPoses {
    private ItemPoses() {}

    private static HumanoidModel.ArmPose twoHands;
    private static HumanoidModel.ArmPose carry;
    private static HumanoidModel.ArmPose push;

    /**
     * Создать позу при запуске клиента: позже нельзя — HumanoidModel уже построил таблицу поз,
     * и новая поза роняет игру (ArrayIndexOutOfBounds в poseRightArm).
     */
    public static void init() {
        if (twoHands != null) return;
        // Обе руки вперёд и чуть внутрь: несёт перед грудью (наклон и разведение — из hold.json предмета).
        twoHands = HumanoidModel.ArmPose.create("RPMEDICINE_TWO_HANDS", true, (model, entity, arm) -> {
            HoldPoses.Hold h = HoldPoses.of(entity.getMainHandItem());
            if (h == null) h = HoldPoses.of(entity.getOffhandItem());
            if (h == null) h = HoldPoses.Hold.DEFAULT;
            model.rightArm.xRot = h.armX() + model.head.xRot * 0.3f;
            model.rightArm.yRot = -h.armY();
            model.leftArm.xRot = h.armX() + model.head.xRot * 0.3f;
            model.leftArm.yRot = h.armY();
        });
        // Волоком, как в Carry On (замечание 24): обе руки вытянуты вперёд-вниз, к телу на земле.
        carry = HumanoidModel.ArmPose.create("RPMEDICINE_CARRY", true, (model, entity, arm) -> {
            model.rightArm.xRot = -0.8f;
            model.rightArm.yRot = -0.12f;
            model.rightArm.zRot = 0f;
            model.leftArm.xRot = -0.8f;
            model.leftArm.yRot = 0.12f;
            model.leftArm.zRot = 0f;
        });
        // Ручка грузовой тележки (19.11.2026): обе руки вперёд и чуть вверх, на перекладину (перекладина выше плеч на ~0,3).
        push = HumanoidModel.ArmPose.create("RPMEDICINE_PUSH", true, (model, entity, arm) -> {
            model.rightArm.xRot = -2.0f;
            model.rightArm.yRot = -0.1f;
            model.rightArm.zRot = 0f;
            model.leftArm.xRot = -2.0f;
            model.leftArm.yRot = 0.1f;
            model.leftArm.zRot = 0f;
        });
    }

    /** Поза рук того, кто толкает грузовую тележку (null до запуска клиента). */
    public static HumanoidModel.ArmPose push() {
        return push;
    }

    /** Поза рук того, кто тащит тело (null до запуска клиента). */
    public static HumanoidModel.ArmPose carry() {
        return carry;
    }

    public static boolean twoHanded(ItemStack stack) {
        return HoldPoses.of(stack) != null;
    }

    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            return GeoItemRenderer.get();
        }

        @Override
        public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
            return twoHands != null && twoHanded(stack) ? twoHands : null;
        }
    };
}
