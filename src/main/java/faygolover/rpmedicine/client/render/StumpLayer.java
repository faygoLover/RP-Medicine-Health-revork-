package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import faygolover.rpmedicine.core.BodyPart;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * Остаток отнятой по частям руки или ноги: укороченный кубик с тем же куском скина, что у целой конечности. Саму
 * конечность прячет {@link MissingLimbs}.
 */
public class StumpLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** Сколько точек из 12 остаётся, когда нет второй и третьей части. */
    private static final int[] ARM = {5, 9}, LEG = {5, 10};

    private final ModelPart root;

    public StumpLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
        super(parent);
        MeshDefinition mesh = new MeshDefinition();
        int w = slim ? 3 : 4;
        for (int i = 0; i < 2; i++) {
            box(mesh, "right_arm" + i, 40, 16, 40, 32, slim ? -2 : -3, -2, w, ARM[i]);
            box(mesh, "left_arm" + i, 32, 48, 48, 48, -1, -2, w, ARM[i]);
            box(mesh, "right_leg" + i, 0, 16, 0, 32, -2, 0, 4, LEG[i]);
            box(mesh, "left_leg" + i, 16, 48, 0, 48, -2, 0, 4, LEG[i]);
        }
        root = LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    /** Кожа и одежда поверх неё (слой скина) — с теми же отступами, что у ванильной модели. */
    private static void box(MeshDefinition mesh, String name, int u, int v, int wu, int wv, int x, int y, int w, int h) {
        mesh.getRoot().addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, -2, w, h, 4), PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild(name + "_wear", CubeListBuilder.create().texOffs(wu, wv).addBox(x, y, -2, w, h, 4, new CubeDeformation(0.25f)), PartPose.ZERO);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing, float limbAmount,
                       float pt, float age, float headYaw, float headPitch) {
        int mask = MissingLimbs.mask(p);
        if (mask == 0 || p.isInvisible() || p.isSpectator()) return;
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(p.getSkinTextureLocation()));
        int overlay = LivingEntityRenderer.getOverlayCoords(p, 0);
        limb(pose, vc, light, overlay, mask, "right_arm", BodyPart.Side.RIGHT, true, m.rightArm, p.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        limb(pose, vc, light, overlay, mask, "left_arm", BodyPart.Side.LEFT, true, m.leftArm, p.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
        limb(pose, vc, light, overlay, mask, "right_leg", BodyPart.Side.RIGHT, false, m.rightLeg, p.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG));
        limb(pose, vc, light, overlay, mask, "left_leg", BodyPart.Side.LEFT, false, m.leftLeg, p.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG));
    }

    private void limb(PoseStack pose, VertexConsumer vc, int light, int overlay, int mask, String name, BodyPart.Side side, boolean arm,
                      ModelPart like, boolean wear) {
        int gone = MissingLimbs.firstGone(mask, side, arm);
        if (gone <= 0) return;
        draw(root.getChild(name + (gone - 1)), like, pose, vc, light, overlay);
        if (wear) draw(root.getChild(name + (gone - 1) + "_wear"), like, pose, vc, light, overlay);
    }

    private static void draw(ModelPart part, ModelPart like, PoseStack pose, VertexConsumer vc, int light, int overlay) {
        part.copyFrom(like);
        part.render(pose, vc, light, overlay);
    }
}
