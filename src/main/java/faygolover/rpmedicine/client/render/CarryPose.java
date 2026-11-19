package faygolover.rpmedicine.client.render;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.client.ClientState;
import faygolover.rpmedicine.client.ItemPoses;
import faygolover.rpmedicine.entity.MedCartEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Волоком как в Carry On (замечание 24): тот, кто тащит, развёрнут телом к лежачему (головой вертеть можно) и тянет к
 * нему обе руки. Тело лежачего — головой к медику ({@link #draggedYaw}, поворот кладёт {@link DownedPose}).
 * Кто кого тащит — {@link ClientState#CARRYING} от сервера.
 */
@Mod.EventBusSubscriber(modid = RpMedicine.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CarryPose {
    private CarryPose() {}

    /** Голова от тела — не дальше этого, градусы. */
    private static final float HEAD_LIMIT = 80f;
    private static final Map<Integer, float[]> SAVED = new HashMap<>();

    /** Куда смотрит «вперёд» лежачего, которого тащат (голова — к медику), или null, если не тащат. */
    @Nullable
    public static Float draggedYaw(Player p, float partial) {
        for (Map.Entry<Integer, Integer> en : ClientState.CARRYING.entrySet()) {
            if (en.getValue() != p.getId()) continue;
            Entity carrier = p.level().getEntity(en.getKey());
            if (carrier == null) return null;
            return yawFrom(carrier.getPosition(partial), p.getPosition(partial));
        }
        return null;
    }

    /** Поворот, при котором «вперёд» — из a в b. */
    private static float yawFrom(Vec3 a, Vec3 b) {
        return (float) Math.toDegrees(Math.atan2(-(b.x - a.x), b.z - a.z));
    }

    @SubscribeEvent
    public static void onRenderPre(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        Long held = MedCartEntity.HANDLES.get(p.getId());
        if (held != null && p.level().getGameTime() - held <= 3 && ItemPoses.push() != null) {
            // Толкает грузовую тележку: руки на ручке.
            PlayerModel<?> m = e.getRenderer().getModel();
            m.rightArmPose = ItemPoses.push();
            m.leftArmPose = ItemPoses.push();
            return;
        }
        Integer carriedId = ClientState.CARRYING.get(p.getId());
        if (carriedId == null || ItemPoses.carry() == null) return;
        Entity body = p.level().getEntity(carriedId);
        if (body == null) return;
        float pt = e.getPartialTick();
        float yaw = yawFrom(p.getPosition(pt), body.getPosition(pt));
        SAVED.put(p.getId(), new float[]{p.yBodyRot, p.yBodyRotO, p.yHeadRot, p.yHeadRotO});
        p.yBodyRot = yaw;
        p.yBodyRotO = yaw;
        p.yHeadRot = yaw + Mth.clamp(Mth.wrapDegrees(p.yHeadRot - yaw), -HEAD_LIMIT, HEAD_LIMIT);
        p.yHeadRotO = yaw + Mth.clamp(Mth.wrapDegrees(p.yHeadRotO - yaw), -HEAD_LIMIT, HEAD_LIMIT);
        PlayerModel<?> model = e.getRenderer().getModel();
        model.rightArmPose = ItemPoses.carry();
        model.leftArmPose = ItemPoses.carry();
    }

    @SubscribeEvent
    public static void onRenderPost(RenderPlayerEvent.Post e) {
        float[] r = SAVED.remove(e.getEntity().getId());
        if (r == null) return;
        Player p = e.getEntity();
        p.yBodyRot = r[0];
        p.yBodyRotO = r[1];
        p.yHeadRot = r[2];
        p.yHeadRotO = r[3];
    }
}
