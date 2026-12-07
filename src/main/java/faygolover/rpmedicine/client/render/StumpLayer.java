package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Limbs;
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
    /** Сколько точек из 12 остаётся: 0=без голени/предплечья (5 без протеза), 1=без стопы/кисти (9/10), 2=под протез голени/предплечья (4), 3=под протез стопы/кисти (8/9), 4=под деревянную стопу (8, у неё манжета выше). */
    private static final int[] ARM = {5, 9, 4, 8, 8}, LEG = {5, 10, 4, 9, 8};
    /** Точек от начала конечности до сустава. */
    private static final int JOINT = 6;

    private final ModelPart root;
    private final boolean slim;
    private final ToIntFunction<T> missing, sleeves;
    private final BiPredicate<T, PlayerModelPart> wears;

    /** Слой игрока. */
    public static StumpLayer<AbstractClientPlayer> player(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
        return new StumpLayer<>(parent, slim, p -> p.isSpectator() ? 0 : MissingLimbs.mask(p), MissingLimbs::sleeves, AbstractClientPlayer::isModelPartShown);
    }

    /** @param missing чего нет (биты {@link BodyPart}); @param wears виден ли верхний слой скина */
    StumpLayer(RenderLayerParent<T, PlayerModel<T>> parent, boolean slim, ToIntFunction<T> missing, ToIntFunction<T> sleeves, BiPredicate<T, PlayerModelPart> wears) {
        super(parent);
        this.slim = slim;
        this.missing = missing;
        this.sleeves = sleeves;
        this.wears = wears;
        MeshDefinition mesh = new MeshDefinition();
        int w = slim ? 3 : 4;
        for (int i = 0; i < ARM.length; i++) {
            box(mesh, "right_arm" + i, 40, 16, 40, 32, slim ? -2 : -3, -2, w, ARM[i]);
            box(mesh, "left_arm" + i, 32, 48, 48, 48, -1, -2, w, ARM[i]);
            box(mesh, "right_leg" + i, 0, 16, 0, 32, -2, 0, 4, LEG[i]);
            box(mesh, "left_leg" + i, 16, 48, 0, 48, -2, 0, 4, LEG[i]);
        }
        root = LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    /** Кожа и одежда поверх неё (слой скина) — с теми же отступами, что у ванильной модели. */
    private static void box(MeshDefinition mesh, String name, int u, int v, int wu, int wv, int x, int y, int w, int h) {
        piece(mesh, name, u, v, x, y, w, h, 0);
        piece(mesh, name + "_wear", wu, wv, x, y, w, h, 0.25f);
        if (h <= JOINT) return;
        // Остаток длиннее сустава: для согнутой конечности — две половины. Нижняя чуть уже, чтобы грани не спорили на сгибе.
        piece(mesh, name + "_up", u, v, x, y, w, JOINT, 0);
        piece(mesh, name + "_wear_up", wu, wv, x, y, w, JOINT, 0.25f);
        piece(mesh, name + "_low", u, v + JOINT, x, 0, w, h - JOINT, -0.02f);
        piece(mesh, name + "_wear_low", wu, wv + JOINT, x, 0, w, h - JOINT, 0.23f);
    }

    private static void piece(MeshDefinition mesh, String name, int u, int v, int x, int y, int w, int h, float grow) {
        mesh.getRoot().addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, -2, w, h, 4, new CubeDeformation(grow)), PartPose.ZERO);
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
        int on = sleeves.applyAsInt(p);
        if (on == 0) return;
        // Слой стоит после протезов: протез под чехлом уже нарисован, прозрачные места скина его открывают.
        VertexConsumer raw = buffers.getBuffer(RenderType.entityTranslucent(RawSkins.of(getTextureLocation(p))));
        sleeve(pose, raw, light, overlay, mask, on, BodyPart.Side.RIGHT, true, m.rightArm, 40, 16, 40, 32, wears.test(p, PlayerModelPart.RIGHT_SLEEVE));
        sleeve(pose, raw, light, overlay, mask, on, BodyPart.Side.LEFT, true, m.leftArm, 32, 48, 48, 48, wears.test(p, PlayerModelPart.LEFT_SLEEVE));
        sleeve(pose, raw, light, overlay, mask, on, BodyPart.Side.RIGHT, false, m.rightLeg, 0, 16, 0, 32, wears.test(p, PlayerModelPart.RIGHT_PANTS_LEG));
        sleeve(pose, raw, light, overlay, mask, on, BodyPart.Side.LEFT, false, m.leftLeg, 16, 48, 0, 48, wears.test(p, PlayerModelPart.LEFT_PANTS_LEG));
    }

    /** Чехол под одежду: скин конечности от культи до конца, с прозрачностью самого файла скина. */
    private void sleeve(PoseStack pose, VertexConsumer vc, int light, int overlay, int mask, int on, BodyPart.Side side, boolean arm,
                        ModelPart like, int u, int v, int wu, int wv, boolean wear) {
        int code = Limbs.prosthesisCode(mask, side, arm);
        if (code == 0 || (on & Limbs.sleeveBit(side, arm)) == 0) return;
        int lv = Limbs.prosthesisLevel(code, arm);
        int from = lv <= 0 ? 0 : (arm ? ARM : LEG)[lv + 1];
        boolean left = side == BodyPart.Side.LEFT;
        int w = arm && slim ? 3 : 4;
        float x = !arm ? -2 : left ? -1 : slim ? -2 : -3;
        float[] bend = LimbBend.read(like);
        pose.pushPose();
        like.translateAndRotate(pose);
        pose.translate(0, (arm ? LimbBend.ELBOW : LimbBend.KNEE) / 16f, 0);
        for (int half = 0; half < 2; half++) {
            int a = half == 0 ? from : Math.max(from, JOINT), b = half == 0 ? JOINT : 12;
            if (half == 1) LimbBend.rotate(pose, bend, LimbBend.center(arm, left, slim));
            if (a >= b) continue;
            float thin = half == 1 && bend != null ? -0.02f : 0;
            SkinTube.draw(pose, vc, light, overlay, u, v, x, w, a, b, JOINT, thin);
            if (wear) SkinTube.draw(pose, vc, light, overlay, wu, wv, x, w, a, b, JOINT, 0.25f + thin);
        }
        pose.popPose();
    }

    private void limb(PoseStack pose, VertexConsumer vc, int light, int overlay, int mask, String name, BodyPart.Side side, boolean arm,
                      ModelPart like, boolean wear) {
        int gone = MissingLimbs.firstGone(mask, side, arm);
        int idx = gone > 0 ? gone - 1 : -1;
        if (idx < 0) {
            int pCode = Limbs.prosthesisCode(mask, side, arm);
            int lv = Limbs.prosthesisLevel(pCode, arm);
            if (lv == 1) idx = 2;      // голень / предплечье: остаются верхние 4 px бедра/плеча
            else if (lv == 2) idx = !arm && pCode == 1 ? 4 : 3; // стопа / кисть: остаются верхние 8–9 px
        }
        if (idx < 0) return;
        boolean joint = (arm ? ARM : LEG)[idx] > JOINT;
        float[] bend = joint ? LimbBend.read(like) : null;
        draw(name + idx, like, bend, side, arm, pose, vc, light, overlay);
        if (wear) draw(name + idx + "_wear", like, bend, side, arm, pose, vc, light, overlay);
    }

    private void draw(String name, ModelPart like, float[] bend, BodyPart.Side side, boolean arm,
                      PoseStack pose, VertexConsumer vc, int light, int overlay) {
        pose.pushPose();
        like.translateAndRotate(pose);
        if (bend == null) {
            root.getChild(name).render(pose, vc, light, overlay);
        } else {
            root.getChild(name + "_up").render(pose, vc, light, overlay);
            pose.translate(0, (arm ? LimbBend.ELBOW : LimbBend.KNEE) / 16f, 0);
            LimbBend.rotate(pose, bend, LimbBend.center(arm, side == BodyPart.Side.LEFT, slim));
            root.getChild(name + "_low").render(pose, vc, light, overlay);
        }
        pose.popPose();
    }
}
