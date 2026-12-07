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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;

import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

/**
 * Остаток отнятой по частям руки или ноги: укороченный кубик с тем же куском скина, что у целой конечности. Саму
 * конечность прячет {@link MissingLimbs}. Для игрока и для лежащего тела ({@link BodyStubRenderer}).
 */
public class StumpLayer<T extends LivingEntity> extends RenderLayer<T, PlayerModel<T>> {
    /** Сколько точек из 12 остаётся: 0=без голени/предплечья (5 без протеза), 1=без стопы/кисти (9/10), 2=под протез голени/предплечья (4), 3=под протез стопы/кисти (8/9). */
    private static final int[] ARM = {5, 9, 4, 8}, LEG = {5, 10, 4, 9};

    private final ModelPart root;
    private final ToIntFunction<T> missing;
    private final BiPredicate<T, PlayerModelPart> wears;

    /** Слой игрока. */
    public static StumpLayer<AbstractClientPlayer> player(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
        return new StumpLayer<>(parent, slim, p -> p.isSpectator() ? 0 : MissingLimbs.mask(p), AbstractClientPlayer::isModelPartShown);
    }

    /** @param missing чего нет (биты {@link BodyPart}); @param wears виден ли верхний слой скина */
    StumpLayer(RenderLayerParent<T, PlayerModel<T>> parent, boolean slim, ToIntFunction<T> missing, BiPredicate<T, PlayerModelPart> wears) {
        super(parent);
        this.missing = missing;
        this.wears = wears;
        MeshDefinition mesh = new MeshDefinition();
        int w = slim ? 3 : 4;
        for (int i = 0; i < 4; i++) {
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
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T p, float limbSwing, float limbAmount,
                       float pt, float age, float headYaw, float headPitch) {
        int mask = missing.applyAsInt(p);
        if (mask == 0 || p.isInvisible()) return;
        PlayerModel<T> m = getParentModel();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(getTextureLocation(p)));
        int overlay = LivingEntityRenderer.getOverlayCoords(p, 0);
        limb(pose, vc, light, overlay, mask, "right_arm", BodyPart.Side.RIGHT, true, m.rightArm, wears.test(p, PlayerModelPart.RIGHT_SLEEVE));
        limb(pose, vc, light, overlay, mask, "left_arm", BodyPart.Side.LEFT, true, m.leftArm, wears.test(p, PlayerModelPart.LEFT_SLEEVE));
        limb(pose, vc, light, overlay, mask, "right_leg", BodyPart.Side.RIGHT, false, m.rightLeg, wears.test(p, PlayerModelPart.RIGHT_PANTS_LEG));
        limb(pose, vc, light, overlay, mask, "left_leg", BodyPart.Side.LEFT, false, m.leftLeg, wears.test(p, PlayerModelPart.LEFT_PANTS_LEG));
    }

    private void limb(PoseStack pose, VertexConsumer vc, int light, int overlay, int mask, String name, BodyPart.Side side, boolean arm,
                      ModelPart like, boolean wear) {
        int gone = MissingLimbs.firstGone(mask, side, arm);
        int idx = gone > 0 ? gone - 1 : -1;
        if (idx < 0) {
            int pCode = faygolover.rpmedicine.core.Limbs.prosthesisCode(mask, side, arm);
            int lv = faygolover.rpmedicine.core.Limbs.prosthesisLevel(pCode, arm);
            if (lv == 1) idx = 2;      // голень / предплечье: остаются верхние 4 px бедра/плеча
            else if (lv == 2) idx = 3; // стопа / кисть: остаются верхние 8–9 px
        }
        if (idx < 0) return;
        draw(root.getChild(name + idx), like, pose, vc, light, overlay);
        if (wear) draw(root.getChild(name + idx + "_wear"), like, pose, vc, light, overlay);
    }

    private static void draw(ModelPart part, ModelPart like, PoseStack pose, VertexConsumer vc, int light, int overlay) {
        part.copyFrom(like);
        part.render(pose, vc, light, overlay);
    }
}
