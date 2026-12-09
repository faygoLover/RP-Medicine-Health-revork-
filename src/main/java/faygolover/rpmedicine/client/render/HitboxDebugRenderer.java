package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import faygolover.rpcore.api.hitbox.SkeletonBox;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.network.HitboxDebugPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Отладочная отрисовка серверных 11 коробок анатомического скелета ({@code /rpmedicine hitboxes}).
 */
@Mod.EventBusSubscriber(modid = RpMedicine.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HitboxDebugRenderer {
    private HitboxDebugRenderer() {}

    private static final int[][] EDGES = {
            {0, 1}, {2, 3}, {0, 2}, {1, 3},
            {4, 5}, {6, 7}, {4, 6}, {5, 7},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    private static volatile boolean active;
    private static volatile List<HitboxDebugPacket.WireBox> currentBoxes = List.of();
    private static volatile long lastReceiveMs;

    public static void receive(HitboxDebugPacket packet) {
        active = packet.enabled();
        currentBoxes = packet.enabled() ? packet.boxes() : List.of();
        lastReceiveMs = System.currentTimeMillis();
    }

    public static void clear() {
        active = false;
        currentBoxes = List.of();
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent e) {
        if (!active || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (System.currentTimeMillis() - lastReceiveMs > 3000L) {
            clear();
            return;
        }
        List<HitboxDebugPacket.WireBox> snapshot = currentBoxes;
        if (snapshot.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource bufSrc = mc.renderBuffers().bufferSource();
        VertexConsumer vc = bufSrc.getBuffer(RenderType.lines());

        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = ps.last().pose();
        var norm = ps.last().normal();

        for (HitboxDebugPacket.WireBox wb : snapshot) {
            float[] rgb = colorFor(wb.partOrdinal());
            Vec3[] c = wb.obb().corners(0.0);
            for (int[] edge : EDGES) {
                Vec3 a = c[edge[0]], b = c[edge[1]];
                float nx = (float) (b.x - a.x), ny = (float) (b.y - a.y), nz = (float) (b.z - a.z);
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (len > 1e-5f) { nx /= len; ny /= len; nz /= len; } else { nx = 0f; ny = 1f; nz = 0f; }
                vc.vertex(mat, (float) a.x, (float) a.y, (float) a.z).color(rgb[0], rgb[1], rgb[2], 0.9f).normal(norm, nx, ny, nz).endVertex();
                vc.vertex(mat, (float) b.x, (float) b.y, (float) b.z).color(rgb[0], rgb[1], rgb[2], 0.9f).normal(norm, nx, ny, nz).endVertex();
            }
        }
        ps.popPose();
        bufSrc.endBatch(RenderType.lines());
    }

    private static float[] colorFor(byte ord) {
        if (ord < 0 || ord >= SkeletonBox.COUNT) return new float[]{1f, 1f, 1f};
        return switch (SkeletonBox.VALUES[ord]) {
            case HEAD -> new float[]{1.0f, 0.25f, 0.25f};
            case CHEST -> new float[]{0.2f, 0.95f, 0.45f};
            case ABDOMEN -> new float[]{0.15f, 0.8f, 0.65f};
            case RIGHT_UPPER_ARM, LEFT_UPPER_ARM -> new float[]{1.0f, 0.75f, 0.2f};
            case RIGHT_LOWER_ARM, LEFT_LOWER_ARM -> new float[]{1.0f, 0.55f, 0.15f};
            case RIGHT_UPPER_LEG, LEFT_UPPER_LEG -> new float[]{0.35f, 0.7f, 1.0f};
            case RIGHT_LOWER_LEG, LEFT_LOWER_LEG -> new float[]{0.25f, 0.45f, 1.0f};
        };
    }
}
