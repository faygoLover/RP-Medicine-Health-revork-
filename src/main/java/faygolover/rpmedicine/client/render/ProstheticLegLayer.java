package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Limbs;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * 3D-слой всех протезов рук и ног (тиры 1–4, сегментный рендер по уровню ампутации) на игроке и лежачем теле.
 * Читает угол и ось сгиба колена/локтя из BendyLib (если установлен).
 */
public class ProstheticLegLayer<T extends LivingEntity> extends RenderLayer<T, PlayerModel<T>> {
    private static final ResourceLocation[] TEX = {
            new ResourceLocation(RpMedicine.MODID, "textures/item/m/tier1_prosthetics.png"),
            new ResourceLocation(RpMedicine.MODID, "textures/item/m/mannequin_prosthetic.png"),
            new ResourceLocation(RpMedicine.MODID, "textures/item/m/mechanical_leg.png"),
            new ResourceLocation(RpMedicine.MODID, "textures/item/m/modern_prosthetic.png")
    };

    private record Rig(ModelPart prox, ModelPart dist, int texIdx, boolean bends) {}

    private final Rig[] legRigs = new Rig[16];
    private final Rig[] armRigs = new Rig[16];
    private final ToIntFunction<T> maskFn;
    private final Predicate<T> slimFn;

    public static ProstheticLegLayer<AbstractClientPlayer> player(
            RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
        return new ProstheticLegLayer<>(parent, p -> p.isSpectator() ? 0 : MissingLimbs.mask(p), p -> slim);
    }

    ProstheticLegLayer(RenderLayerParent<T, PlayerModel<T>> parent, ToIntFunction<T> maskFn, Predicate<T> slimFn) {
        super(parent);
        this.maskFn = maskFn;
        this.slimFn = slimFn;
        legRigs[1] = build_leg_1();
        legRigs[2] = build_leg_2();
        legRigs[3] = build_leg_3();
        legRigs[4] = build_leg_4();
        legRigs[5] = build_leg_5();
        legRigs[6] = build_leg_6();
        legRigs[7] = build_leg_7();
        legRigs[8] = build_leg_8();
        legRigs[9] = build_leg_9();
        legRigs[10] = build_leg_10();
        legRigs[11] = build_leg_11();
        legRigs[12] = build_leg_12();
        legRigs[13] = build_leg_13();
        armRigs[1] = build_arm_1();
        armRigs[2] = build_arm_2();
        armRigs[3] = build_arm_3();
        armRigs[4] = build_arm_4();
        armRigs[5] = build_arm_5();
        armRigs[6] = build_arm_6();
        armRigs[7] = build_arm_7();
        armRigs[8] = build_arm_8();
        armRigs[9] = build_arm_9();
        armRigs[10] = build_arm_10();
        armRigs[11] = build_arm_11();
        armRigs[12] = build_arm_12();
    }

    private static void bbBox(CubeListBuilder b, int tx, int ty, float pivotY,
                              float x0, float y0, float z0, float x1, float y1, float z1) {
        b.texOffs(tx, ty).addBox(x0 - 8f, pivotY - y1, z0 - 8f, x1 - x0, y1 - y0, z1 - z0);
    }

    private static void rotChild(PartDefinition parent, String name, int tx, int ty,
                                 float bx, float by, float bz, float dx, float dy, float dz,
                                 float ox, float oy, float oz, float rx, float ry, float rz) {
        CubeListBuilder b = CubeListBuilder.create().texOffs(tx, ty).addBox(bx, by, bz, dx, dy, dz);
        parent.addOrReplaceChild(name, b, PartPose.offsetAndRotation(ox, oy, oz, rx, ry, rz));
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbAmount,
                       float pt, float age, float headYaw, float headPitch) {
        int mask = maskFn.applyAsInt(entity);
        if ((mask & 0xFFFF0000) == 0 || entity.isInvisible()) return;
        PlayerModel<T> m = getParentModel();
        boolean slim = slimFn.test(entity);
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0);
        drawLimb(pose, buffers, light, overlay, m.rightLeg, Limbs.prosthesisCode(mask, BodyPart.Side.RIGHT, false), false, false, slim);
        drawLimb(pose, buffers, light, overlay, m.leftLeg,  Limbs.prosthesisCode(mask, BodyPart.Side.LEFT,  false), false, true, slim);
        drawLimb(pose, buffers, light, overlay, m.rightArm, Limbs.prosthesisCode(mask, BodyPart.Side.RIGHT, true),  true,  false, slim);
        drawLimb(pose, buffers, light, overlay, m.leftArm,  Limbs.prosthesisCode(mask, BodyPart.Side.LEFT,  true),  true,  true, slim);
    }

    /** Рука смещена от своей оси; модели сделаны на правую широкую — левая зеркальна, у тонких рук 3 точки вместо 4. */
    private static void place(PoseStack pose, boolean arm, boolean left, boolean slim) {
        if (!arm) return;
        pose.translate(LimbBend.center(true, left, slim) / 16f, 0f, 0f);
        pose.scale((left ? -1f : 1f) * (slim ? 0.75f : 1f), 1f, 1f);
    }

    private void drawLimb(PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                          ModelPart part, int code, boolean arm, boolean left, boolean slim) {
        if (code <= 0) return;
        Rig rig = arm ? armRigs[code] : legRigs[code];
        if (rig == null) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEX[rig.texIdx]));
        pose.pushPose();
        part.translateAndRotate(pose);
        pose.pushPose();
        place(pose, arm, left, slim);
        rig.prox.render(pose, vc, light, overlay);
        pose.popPose();

        pose.translate(0f, (arm ? LimbBend.ELBOW : LimbBend.KNEE) / 16f, 0f);
        if (rig.bends) LimbBend.rotate(pose, LimbBend.read(part), LimbBend.center(arm, left, slim));
        place(pose, arm, left, slim);
        rig.dist.render(pose, vc, light, overlay);
        pose.popPose();
    }

    private static Rig build_leg_1() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 32, 0, 6.0f, 6.0f, 2.5f, 6.0f, 10.0f, 4.0f, 10.0f);
        bbBox(d, 48, 0, 6.0f, 5.75f, 3.0f, 5.75f, 10.25f, 3.5f, 10.25f);
        bbBox(d, 32, 16, 6.0f, 5.5f, 2.75f, 7.25f, 5.75f, 3.75f, 8.75f);
        bbBox(d, 0, 16, 6.0f, 6.5f, 2.0f, 6.5f, 9.5f, 2.5f, 9.5f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 1.25f, 6.75f, 9.25f, 2.0f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 6.5f, 1.5f, 7.75f, 6.75f, 2.0f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 9.25f, 1.5f, 7.75f, 9.5f, 2.0f, 8.25f);
        bbBox(d, 16, 0, 6.0f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f);
        bbBox(d, 48, 0, 6.0f, 6.5f, 1.0f, 6.5f, 9.5f, 1.5f, 8.5f);
        bbBox(d, 0, 0, 6.0f, 6.5f, 0.25f, 5.5f, 9.5f, 1.0f, 6.25f);
        bbBox(d, 48, 16, 6.0f, 6.25f, 0.0f, 6.25f, 9.75f, 0.25f, 9.75f);
        bbBox(d, 48, 16, 6.0f, 6.5f, 0.0f, 5.5f, 9.5f, 0.25f, 6.25f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 0, true);
    }

    private static Rig build_leg_2() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 32, 0, 12.0f, 6.0f, 6.0f, 6.0f, 10.0f, 8.0f, 10.0f);
        bbBox(p, 48, 0, 12.0f, 5.75f, 6.75f, 5.75f, 10.25f, 7.25f, 10.25f);
        bbBox(p, 32, 16, 12.0f, 5.5f, 6.5f, 7.25f, 5.75f, 7.5f, 8.75f);
        bbBox(p, 0, 16, 12.0f, 6.5f, 5.25f, 6.5f, 9.5f, 6.0f, 9.5f);
        bbBox(p, 16, 16, 12.0f, 7.25f, 2.0f, 7.25f, 8.75f, 5.25f, 8.75f);
        bbBox(p, 0, 16, 12.0f, 6.75f, 1.25f, 6.75f, 9.25f, 2.0f, 9.25f);
        bbBox(p, 32, 16, 12.0f, 6.5f, 1.5f, 7.75f, 6.75f, 2.0f, 8.25f);
        bbBox(p, 32, 16, 12.0f, 9.25f, 1.5f, 7.75f, 9.5f, 2.0f, 8.25f);
        bbBox(p, 16, 0, 12.0f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f);
        bbBox(p, 48, 0, 12.0f, 6.5f, 1.0f, 6.5f, 9.5f, 1.5f, 8.5f);
        bbBox(p, 0, 0, 12.0f, 6.5f, 0.25f, 5.5f, 9.5f, 1.0f, 6.25f);
        bbBox(p, 48, 16, 12.0f, 6.25f, 0.0f, 6.25f, 9.75f, 0.25f, 9.75f);
        bbBox(p, 48, 16, 12.0f, 6.5f, 0.0f, 5.5f, 9.5f, 0.25f, 6.25f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 0, false);
    }

    private static Rig build_leg_3() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 32, 0, 12.0f, 6.0f, 5.75f, 6.0f, 10.0f, 8.0f, 10.0f);
        bbBox(p, 48, 0, 12.0f, 5.75f, 6.5f, 5.75f, 10.25f, 7.25f, 10.25f);
        bbBox(p, 32, 16, 12.0f, 5.5f, 6.25f, 7.25f, 5.75f, 7.5f, 8.75f);
        bbBox(p, 0, 16, 12.0f, 6.5f, 5.0f, 6.5f, 9.5f, 5.75f, 9.5f);
        bbBox(p, 0, 0, 12.0f, 6.75f, 2.75f, 6.75f, 9.25f, 5.0f, 9.25f);
        bbBox(p, 0, 16, 12.0f, 6.5f, 2.25f, 6.5f, 9.5f, 2.75f, 9.5f);
        bbBox(p, 16, 0, 12.0f, 7.0f, 1.25f, 7.0f, 9.0f, 2.25f, 9.0f);
        bbBox(p, 0, 16, 12.0f, 6.75f, 0.25f, 6.75f, 9.25f, 1.25f, 9.25f);
        bbBox(p, 48, 16, 12.0f, 7.0f, 0.0f, 7.0f, 9.0f, 0.25f, 9.0f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 0, false);
    }

    private static Rig build_leg_4() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 32, 0, 12.0f, 6.0f, 9.25f, 6.0f, 10.0f, 12.0f, 10.0f);
        bbBox(p, 48, 0, 12.0f, 5.75f, 11.0f, 5.75f, 10.25f, 11.5f, 10.25f);
        bbBox(p, 48, 0, 12.0f, 5.75f, 9.75f, 5.75f, 10.25f, 10.25f, 10.25f);
        bbBox(p, 32, 16, 12.0f, 5.5f, 10.75f, 7.25f, 5.75f, 11.75f, 8.75f);
        bbBox(p, 32, 16, 12.0f, 5.5f, 9.5f, 7.25f, 5.75f, 10.5f, 8.75f);
        bbBox(p, 16, 0, 12.0f, 6.25f, 8.25f, 6.25f, 9.75f, 9.25f, 9.75f);
        bbBox(p, 0, 16, 12.0f, 6.5f, 7.5f, 6.5f, 9.5f, 8.25f, 9.5f);
        bbBox(p, 0, 0, 12.0f, 6.75f, 4.75f, 6.75f, 9.25f, 7.5f, 9.25f);
        bbBox(p, 0, 16, 12.0f, 6.5f, 4.25f, 6.5f, 9.5f, 4.75f, 9.5f);
        bbBox(p, 16, 0, 12.0f, 7.0f, 1.5f, 7.0f, 9.0f, 4.25f, 9.0f);
        bbBox(p, 0, 16, 12.0f, 6.75f, 0.5f, 6.75f, 9.25f, 1.5f, 9.25f);
        bbBox(p, 48, 16, 12.0f, 7.0f, 0.0f, 7.0f, 9.0f, 0.5f, 9.0f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 0, false);
    }

    private static Rig build_leg_5() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 48, 16, 12.0f, 6.0f, 10.75f, 6.0f, 10.0f, 12.0f, 10.0f);
        bbBox(p, 32, 16, 12.0f, 5.75f, 11.0f, 7.25f, 6.0f, 11.75f, 8.75f);
        bbBox(p, 32, 16, 12.0f, 10.0f, 11.0f, 7.25f, 10.25f, 11.75f, 8.75f);
        bbBox(p, 32, 0, 12.0f, 6.25f, 10.25f, 6.25f, 9.75f, 10.75f, 9.75f);
        bbBox(p, 0, 0, 12.0f, 6.25f, 7.0f, 6.25f, 9.75f, 10.25f, 9.75f);
        bbBox(p, 16, 0, 12.0f, 6.75f, 7.25f, 6.0f, 9.25f, 10.0f, 6.25f);
        bbBox(p, 0, 16, 12.0f, 6.25f, 6.5f, 6.25f, 9.75f, 7.0f, 9.75f);
        bbBox(p, 16, 16, 12.0f, 6.25f, 5.5f, 7.0f, 6.75f, 6.5f, 9.0f);
        bbBox(p, 16, 16, 12.0f, 9.25f, 5.5f, 7.0f, 9.75f, 6.5f, 9.0f);
        bbBox(p, 32, 16, 12.0f, 6.0f, 5.75f, 7.75f, 10.0f, 6.25f, 8.25f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 16, 16, 6.0f, 6.75f, 5.25f, 6.75f, 9.25f, 6.5f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 5.25f, 6.25f, 9.0f, 6.25f, 6.75f);
        bbBox(d, 0, 16, 6.0f, 6.5f, 4.75f, 6.5f, 9.5f, 5.25f, 9.5f);
        bbBox(d, 0, 0, 6.0f, 6.5f, 2.5f, 6.5f, 9.5f, 4.75f, 9.5f);
        bbBox(d, 16, 0, 6.0f, 6.75f, 1.75f, 6.75f, 9.25f, 2.5f, 9.25f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 1.25f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 6.5f, 1.25f, 7.75f, 6.75f, 1.75f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 9.25f, 1.25f, 7.75f, 9.5f, 1.75f, 8.25f);
        bbBox(d, 32, 0, 6.0f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f);
        bbBox(d, 16, 0, 6.0f, 6.5f, 0.25f, 5.75f, 9.5f, 1.0f, 6.25f);
        bbBox(d, 0, 32, 6.0f, 6.25f, 0.0f, 5.75f, 9.75f, 0.25f, 9.75f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 1, true);
    }

    private static Rig build_leg_6() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 0, 16, 12.0f, 6.25f, 6.5f, 6.25f, 9.75f, 7.0f, 9.75f);
        bbBox(p, 16, 16, 12.0f, 6.25f, 5.5f, 7.0f, 6.75f, 6.5f, 9.0f);
        bbBox(p, 16, 16, 12.0f, 9.25f, 5.5f, 7.0f, 9.75f, 6.5f, 9.0f);
        bbBox(p, 32, 16, 12.0f, 6.0f, 5.75f, 7.75f, 10.0f, 6.25f, 8.25f);
        bbBox(p, 48, 16, 12.0f, 6.0f, 7.0f, 6.0f, 10.0f, 8.0f, 10.0f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 16, 16, 6.0f, 6.75f, 5.25f, 6.75f, 9.25f, 6.5f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 5.25f, 6.25f, 9.0f, 6.25f, 6.75f);
        bbBox(d, 0, 16, 6.0f, 6.5f, 4.75f, 6.5f, 9.5f, 5.25f, 9.5f);
        bbBox(d, 0, 0, 6.0f, 6.5f, 2.5f, 6.5f, 9.5f, 4.75f, 9.5f);
        bbBox(d, 16, 0, 6.0f, 6.75f, 1.75f, 6.75f, 9.25f, 2.5f, 9.25f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 1.25f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 6.5f, 1.25f, 7.75f, 6.75f, 1.75f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 9.25f, 1.25f, 7.75f, 9.5f, 1.75f, 8.25f);
        bbBox(d, 32, 0, 6.0f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f);
        bbBox(d, 16, 0, 6.0f, 6.5f, 0.25f, 5.75f, 9.5f, 1.0f, 6.25f);
        bbBox(d, 0, 32, 6.0f, 6.25f, 0.0f, 5.75f, 9.75f, 0.25f, 9.75f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 1, true);
    }

    private static Rig build_leg_7() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 0, 16, 6.0f, 6.75f, 1.25f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 6.5f, 1.25f, 7.75f, 6.75f, 1.75f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 9.25f, 1.25f, 7.75f, 9.5f, 1.75f, 8.25f);
        bbBox(d, 32, 0, 6.0f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f);
        bbBox(d, 16, 0, 6.0f, 6.5f, 0.25f, 5.75f, 9.5f, 1.0f, 6.25f);
        bbBox(d, 0, 32, 6.0f, 6.25f, 0.0f, 5.75f, 9.75f, 0.25f, 9.75f);
        bbBox(d, 48, 16, 6.0f, 6.0f, 1.75f, 6.0f, 10.0f, 3.0f, 10.0f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 1, true);
    }

    private static Rig build_leg_8() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 16, 16, 12.0f, 6.25f, 10.75f, 6.25f, 9.75f, 12.0f, 9.75f);
        bbBox(p, 32, 16, 12.0f, 6.0f, 11.0f, 7.25f, 6.25f, 11.75f, 8.75f);
        bbBox(p, 32, 16, 12.0f, 9.75f, 11.0f, 7.25f, 10.0f, 11.75f, 8.75f);
        bbBox(p, 16, 0, 12.0f, 6.75f, 9.25f, 6.75f, 9.25f, 10.75f, 9.25f);
        bbBox(p, 0, 0, 12.0f, 7.0f, 8.75f, 7.0f, 9.0f, 9.25f, 9.0f);
        bbBox(p, 32, 0, 12.0f, 7.25f, 6.5f, 7.25f, 8.75f, 8.75f, 8.75f);
        bbBox(p, 0, 0, 12.0f, 7.0f, 6.75f, 6.75f, 9.0f, 8.75f, 7.25f);
        bbBox(p, 0, 0, 12.0f, 6.75f, 5.5f, 7.25f, 7.25f, 6.75f, 8.75f);
        bbBox(p, 0, 0, 12.0f, 8.75f, 5.5f, 7.25f, 9.25f, 6.75f, 8.75f);
        bbBox(p, 32, 16, 12.0f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f);
        bbBox(p, 0, 0, 12.0f, 8.75f, 8.25f, 7.75f, 9.5f, 8.75f, 8.25f);
        bbBox(p, 0, 32, 12.0f, 9.0f, 6.75f, 7.5f, 9.75f, 8.25f, 8.5f);
        bbBox(p, 48, 16, 12.0f, 9.25f, 6.25f, 7.75f, 9.5f, 6.75f, 8.25f);
        bbBox(p, 0, 0, 12.0f, 6.5f, 8.25f, 7.75f, 7.25f, 8.75f, 8.25f);
        bbBox(p, 0, 32, 12.0f, 6.25f, 6.75f, 7.5f, 7.0f, 8.25f, 8.5f);
        bbBox(p, 48, 16, 12.0f, 6.5f, 6.25f, 7.75f, 6.75f, 6.75f, 8.25f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 48, 0, 6.0f, 7.25f, 5.25f, 7.25f, 8.75f, 6.5f, 8.75f);
        bbBox(d, 0, 16, 6.0f, 7.25f, 5.0f, 6.75f, 8.75f, 5.95f, 7.25f);
        bbBox(d, 16, 0, 6.0f, 7.5f, 1.5f, 7.5f, 8.5f, 5.25f, 8.5f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 2.0f, 7.0f, 8.75f, 4.75f, 7.5f);
        bbBox(d, 48, 0, 6.0f, 7.25f, 2.25f, 7.75f, 8.75f, 3.0f, 8.75f);
        bbBox(d, 0, 0, 6.0f, 7.5f, 4.25f, 8.5f, 8.5f, 4.75f, 9.25f);
        bbBox(d, 0, 0, 6.0f, 7.5f, 1.0f, 8.5f, 8.5f, 1.5f, 9.0f);
        bbBox(d, 48, 0, 6.0f, 7.25f, 1.0f, 7.25f, 8.75f, 1.5f, 8.5f);
        bbBox(d, 32, 16, 6.0f, 7.0f, 1.0f, 7.75f, 7.25f, 1.5f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 8.75f, 1.0f, 7.75f, 9.0f, 1.5f, 8.25f);
        bbBox(d, 0, 0, 6.0f, 7.0f, 0.25f, 6.25f, 9.0f, 1.0f, 9.5f);
        bbBox(d, 0, 16, 6.0f, 7.0f, 0.0f, 6.25f, 9.0f, 0.25f, 9.5f);
        bbBox(d, 32, 0, 6.0f, 7.25f, 0.25f, 5.75f, 8.75f, 0.75f, 6.25f);
        bbBox(d, 0, 16, 6.0f, 7.25f, 0.0f, 5.75f, 8.75f, 0.25f, 6.25f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        rotChild(dDef, "r_1_rear_damper", 0, 32, -0.5000f, 0.0000f, -0.5000f, 1.0000f, 1.7500f, 1.0000f, 0.0000f, 1.7500f, 1.0000f, (float) Math.toRadians(6), 0f, 0f);
        rotChild(dDef, "r_2_rear_rod", 48, 16, -0.2500f, 1.7500f, -0.2500f, 0.5000f, 1.2500f, 0.5000f, 0.0000f, 1.7500f, 1.0000f, (float) Math.toRadians(6), 0f, 0f);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 2, true);
    }

    private static Rig build_leg_9() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 0, 0, 12.0f, 6.75f, 5.5f, 7.25f, 7.25f, 6.75f, 8.75f);
        bbBox(p, 0, 0, 12.0f, 8.75f, 5.5f, 7.25f, 9.25f, 6.75f, 8.75f);
        bbBox(p, 32, 16, 12.0f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f);
        bbBox(p, 16, 16, 12.0f, 6.0f, 6.75f, 6.0f, 10.0f, 8.0f, 10.0f);
        bbBox(p, 0, 0, 12.0f, 7.25f, 6.5f, 7.25f, 8.75f, 6.75f, 8.75f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 48, 0, 6.0f, 7.25f, 5.25f, 7.25f, 8.75f, 6.5f, 8.75f);
        bbBox(d, 0, 16, 6.0f, 7.25f, 5.0f, 6.75f, 8.75f, 5.95f, 7.25f);
        bbBox(d, 16, 0, 6.0f, 7.5f, 1.5f, 7.5f, 8.5f, 5.25f, 8.5f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 2.0f, 7.0f, 8.75f, 4.75f, 7.5f);
        bbBox(d, 48, 0, 6.0f, 7.25f, 2.25f, 7.75f, 8.75f, 3.0f, 8.75f);
        bbBox(d, 0, 0, 6.0f, 7.5f, 4.25f, 8.5f, 8.5f, 4.75f, 9.25f);
        bbBox(d, 0, 0, 6.0f, 7.5f, 1.0f, 8.5f, 8.5f, 1.5f, 9.0f);
        bbBox(d, 48, 0, 6.0f, 7.25f, 1.0f, 7.25f, 8.75f, 1.5f, 8.5f);
        bbBox(d, 32, 16, 6.0f, 7.0f, 1.0f, 7.75f, 7.25f, 1.5f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 8.75f, 1.0f, 7.75f, 9.0f, 1.5f, 8.25f);
        bbBox(d, 0, 0, 6.0f, 7.0f, 0.25f, 6.25f, 9.0f, 1.0f, 9.5f);
        bbBox(d, 0, 16, 6.0f, 7.0f, 0.0f, 6.25f, 9.0f, 0.25f, 9.5f);
        bbBox(d, 32, 0, 6.0f, 7.25f, 0.25f, 5.75f, 8.75f, 0.75f, 6.25f);
        bbBox(d, 0, 16, 6.0f, 7.25f, 0.0f, 5.75f, 8.75f, 0.25f, 6.25f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        rotChild(dDef, "r_1_rear_damper", 0, 32, -0.5000f, 0.0000f, -0.5000f, 1.0000f, 1.7500f, 1.0000f, 0.0000f, 1.7500f, 1.0000f, (float) Math.toRadians(6), 0f, 0f);
        rotChild(dDef, "r_2_rear_rod", 48, 16, -0.2500f, 1.7500f, -0.2500f, 0.5000f, 1.2500f, 0.5000f, 0.0000f, 1.7500f, 1.0000f, (float) Math.toRadians(6), 0f, 0f);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 2, true);
    }

    private static Rig build_leg_10() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 48, 0, 6.0f, 7.25f, 1.0f, 7.25f, 8.75f, 1.5f, 8.5f);
        bbBox(d, 32, 16, 6.0f, 7.0f, 1.0f, 7.75f, 7.25f, 1.5f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 8.75f, 1.0f, 7.75f, 9.0f, 1.5f, 8.25f);
        bbBox(d, 0, 0, 6.0f, 7.0f, 0.25f, 6.25f, 9.0f, 1.0f, 9.5f);
        bbBox(d, 0, 16, 6.0f, 7.0f, 0.0f, 6.25f, 9.0f, 0.25f, 9.5f);
        bbBox(d, 32, 0, 6.0f, 7.25f, 0.25f, 5.75f, 8.75f, 0.75f, 6.25f);
        bbBox(d, 0, 16, 6.0f, 7.25f, 0.0f, 5.75f, 8.75f, 0.25f, 6.25f);
        bbBox(d, 16, 16, 6.0f, 6.0f, 1.5f, 6.0f, 10.0f, 3.0f, 10.0f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 2, true);
    }

    private static Rig build_leg_11() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 32, 0, 12.0f, 6.5f, 11.0f, 6.5f, 9.5f, 12.0f, 9.5f);
        bbBox(p, 0, 16, 12.0f, 6.25f, 10.5f, 6.25f, 9.75f, 11.0f, 9.75f);
        bbBox(p, 0, 0, 12.0f, 6.75f, 6.75f, 6.75f, 9.25f, 10.5f, 9.25f);
        bbBox(p, 48, 0, 12.0f, 6.25f, 7.25f, 6.0f, 9.75f, 10.25f, 6.75f);
        bbBox(p, 0, 0, 12.0f, 6.5f, 7.5f, 9.25f, 9.5f, 10.25f, 9.75f);
        bbBox(p, 16, 16, 12.0f, 6.25f, 7.0f, 6.25f, 9.75f, 7.25f, 9.5f);
        bbBox(p, 16, 0, 12.0f, 6.5f, 5.5f, 7.25f, 7.0f, 7.0f, 8.75f);
        bbBox(p, 16, 0, 12.0f, 9.0f, 5.5f, 7.25f, 9.5f, 7.0f, 8.75f);
        bbBox(p, 32, 0, 12.0f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 0, 16, 6.0f, 7.0f, 5.25f, 7.0f, 9.0f, 6.5f, 9.0f);
        bbBox(d, 48, 0, 6.0f, 7.0f, 5.25f, 6.5f, 9.0f, 6.25f, 7.0f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 1.75f, 7.25f, 8.75f, 5.25f, 8.75f);
        bbBox(d, 48, 0, 6.0f, 6.75f, 2.25f, 6.5f, 9.25f, 5.0f, 7.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 1.25f, 7.0f, 9.0f, 1.75f, 8.75f);
        bbBox(d, 0, 0, 6.0f, 6.5f, 0.25f, 6.0f, 9.5f, 1.0f, 9.5f);
        bbBox(d, 48, 0, 6.0f, 6.75f, 1.0f, 6.25f, 9.25f, 1.25f, 8.75f);
        bbBox(d, 32, 0, 6.0f, 6.75f, 0.25f, 5.5f, 9.25f, 0.75f, 6.0f);
        bbBox(d, 0, 16, 6.0f, 6.5f, 0.0f, 5.5f, 9.5f, 0.25f, 9.5f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        rotChild(dDef, "r_1_shin_spring_back", 0, 0, -0.7500f, 0.0000f, -0.2500f, 1.5000f, 3.0000f, 0.7500f, 0.0000f, 1.7500f, 1.0000f, (float) Math.toRadians(5), 0f, 0f);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 3, true);
    }

    private static Rig build_leg_12() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 16, 0, 12.0f, 6.5f, 5.5f, 7.25f, 7.0f, 7.0f, 8.75f);
        bbBox(p, 16, 0, 12.0f, 9.0f, 5.5f, 7.25f, 9.5f, 7.0f, 8.75f);
        bbBox(p, 32, 0, 12.0f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f);
        bbBox(p, 32, 0, 12.0f, 6.0f, 7.5f, 6.0f, 10.0f, 8.0f, 10.0f);
        bbBox(p, 16, 16, 12.0f, 6.25f, 7.0f, 6.25f, 9.75f, 7.5f, 9.75f);
        bbBox(p, 0, 0, 12.0f, 7.0f, 6.5f, 7.0f, 9.0f, 7.0f, 9.0f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 0, 16, 6.0f, 7.0f, 5.25f, 7.0f, 9.0f, 6.5f, 9.0f);
        bbBox(d, 48, 0, 6.0f, 7.0f, 5.25f, 6.5f, 9.0f, 6.25f, 7.0f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 1.75f, 7.25f, 8.75f, 5.25f, 8.75f);
        bbBox(d, 48, 0, 6.0f, 6.75f, 2.25f, 6.5f, 9.25f, 5.0f, 7.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 1.25f, 7.0f, 9.0f, 1.75f, 8.75f);
        bbBox(d, 0, 0, 6.0f, 6.5f, 0.25f, 6.0f, 9.5f, 1.0f, 9.5f);
        bbBox(d, 48, 0, 6.0f, 6.75f, 1.0f, 6.25f, 9.25f, 1.25f, 8.75f);
        bbBox(d, 32, 0, 6.0f, 6.75f, 0.25f, 5.5f, 9.25f, 0.75f, 6.0f);
        bbBox(d, 0, 16, 6.0f, 6.5f, 0.0f, 5.5f, 9.5f, 0.25f, 9.5f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        rotChild(dDef, "r_1_shin_spring_back", 0, 0, -0.7500f, 0.0000f, -0.2500f, 1.5000f, 3.0000f, 0.7500f, 0.0000f, 1.7500f, 1.0000f, (float) Math.toRadians(5), 0f, 0f);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 3, true);
    }

    private static Rig build_leg_13() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 32, 0, 6.0f, 6.0f, 2.5f, 6.0f, 10.0f, 3.0f, 10.0f);
        bbBox(d, 16, 16, 6.0f, 6.25f, 2.0f, 6.25f, 9.75f, 2.5f, 9.75f);
        bbBox(d, 0, 0, 6.0f, 6.75f, 1.25f, 6.75f, 9.25f, 2.0f, 9.25f);
        bbBox(d, 0, 0, 6.0f, 6.5f, 0.25f, 6.0f, 9.5f, 1.0f, 9.5f);
        bbBox(d, 48, 0, 6.0f, 6.75f, 1.0f, 6.25f, 9.25f, 1.25f, 8.75f);
        bbBox(d, 32, 0, 6.0f, 6.75f, 0.25f, 5.5f, 9.25f, 0.75f, 6.0f);
        bbBox(d, 0, 16, 6.0f, 6.5f, 0.0f, 5.5f, 9.5f, 0.25f, 9.5f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 3, true);
    }

    private static Rig build_arm_1() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 32, 0, 10.0f, 6.0f, 9.25f, 6.0f, 10.0f, 12.0f, 10.0f);
        bbBox(p, 48, 0, 10.0f, 5.75f, 11.0f, 5.75f, 10.25f, 11.5f, 10.25f);
        bbBox(p, 48, 0, 10.0f, 5.75f, 9.75f, 5.75f, 10.25f, 10.25f, 10.25f);
        bbBox(p, 32, 16, 10.0f, 10.25f, 10.75f, 7.25f, 10.5f, 11.75f, 8.75f);
        bbBox(p, 0, 16, 10.0f, 6.5f, 8.5f, 6.5f, 9.5f, 9.25f, 9.5f);
        bbBox(p, 0, 0, 10.0f, 6.75f, 4.5f, 6.75f, 9.25f, 8.5f, 9.25f);
        bbBox(p, 0, 16, 10.0f, 6.5f, 6.25f, 6.5f, 9.5f, 6.75f, 9.5f);
        bbBox(p, 0, 16, 10.0f, 6.5f, 4.0f, 6.5f, 9.5f, 4.5f, 9.5f);
        bbBox(p, 0, 16, 10.0f, 6.5f, 3.25f, 6.5f, 9.5f, 4.0f, 9.5f);
        bbBox(p, 0, 16, 10.0f, 7.25f, 2.75f, 7.25f, 8.75f, 3.25f, 8.75f);
        bbBox(p, 16, 16, 10.0f, 7.5f, 1.5f, 7.5f, 8.5f, 2.75f, 8.5f);
        bbBox(p, 16, 16, 10.0f, 5.75f, 0.25f, 7.5f, 8.0f, 1.0f, 8.5f);
        bbBox(p, 16, 16, 10.0f, 5.0f, 1.25f, 7.6f, 5.75f, 2.25f, 8.4f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        rotChild(pDef, "r_1_hook_s2_heel", 16, 16, -0.7500f, -0.2500f, -0.4500f, 1.0000f, 1.0000f, 0.9000f, 0.0000f, 8.5000f, 0.0000f, 0f, 0f, (float) Math.toRadians(22.5));
        rotChild(pDef, "r_2_hook_s4_arc_low", 16, 16, -0.7500f, -0.7500f, -0.4500f, 1.0000f, 1.0000f, 0.9000f, -2.0000f, 9.2500f, 0.0000f, 0f, 0f, (float) Math.toRadians(-22.5));
        rotChild(pDef, "r_3_hook_s6_rise", 32, 16, -0.2500f, -0.5000f, -0.3500f, 0.7500f, 0.7500f, 0.7000f, -2.5000f, 7.7500f, 0.0000f, 0f, 0f, (float) Math.toRadians(22.5));
        rotChild(pDef, "r_4_hook_s7_point", 32, 16, 0.0000f, -0.5000f, -0.2500f, 0.5000f, 0.5000f, 0.5000f, -2.2500f, 7.5000f, 0.0000f, 0f, 0f, (float) Math.toRadians(45.0));
        CubeListBuilder d = CubeListBuilder.create();
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 0, false);
    }

    private static Rig build_arm_2() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 32, 0, 10.0f, 6.0f, 5.75f, 6.0f, 10.0f, 8.0f, 10.0f);
        bbBox(p, 48, 0, 10.0f, 5.75f, 7.0f, 5.75f, 10.25f, 7.5f, 10.25f);
        bbBox(p, 48, 0, 10.0f, 5.75f, 6.0f, 5.75f, 10.25f, 6.5f, 10.25f);
        bbBox(p, 32, 16, 10.0f, 10.25f, 6.75f, 7.25f, 10.5f, 7.75f, 8.75f);
        bbBox(p, 0, 16, 10.0f, 6.5f, 5.0f, 6.5f, 9.5f, 5.75f, 9.5f);
        bbBox(p, 0, 0, 10.0f, 6.75f, 4.0f, 6.75f, 9.25f, 5.0f, 9.25f);
        bbBox(p, 0, 16, 10.0f, 6.5f, 3.25f, 6.5f, 9.5f, 4.0f, 9.5f);
        bbBox(p, 0, 16, 10.0f, 7.25f, 2.75f, 7.25f, 8.75f, 3.25f, 8.75f);
        bbBox(p, 16, 16, 10.0f, 7.5f, 1.5f, 7.5f, 8.5f, 2.75f, 8.5f);
        bbBox(p, 16, 16, 10.0f, 5.75f, 0.25f, 7.5f, 8.0f, 1.0f, 8.5f);
        bbBox(p, 16, 16, 10.0f, 5.0f, 1.25f, 7.6f, 5.75f, 2.25f, 8.4f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        rotChild(pDef, "r_1_hook_s2_heel", 16, 16, -0.7500f, -0.2500f, -0.4500f, 1.0000f, 1.0000f, 0.9000f, 0.0000f, 8.5000f, 0.0000f, 0f, 0f, (float) Math.toRadians(22.5));
        rotChild(pDef, "r_2_hook_s4_arc_low", 16, 16, -0.7500f, -0.7500f, -0.4500f, 1.0000f, 1.0000f, 0.9000f, -2.0000f, 9.2500f, 0.0000f, 0f, 0f, (float) Math.toRadians(-22.5));
        rotChild(pDef, "r_3_hook_s6_rise", 32, 16, -0.2500f, -0.5000f, -0.3500f, 0.7500f, 0.7500f, 0.7000f, -2.5000f, 7.7500f, 0.0000f, 0f, 0f, (float) Math.toRadians(22.5));
        rotChild(pDef, "r_4_hook_s7_point", 32, 16, 0.0000f, -0.5000f, -0.2500f, 0.5000f, 0.5000f, 0.5000f, -2.2500f, 7.5000f, 0.0000f, 0f, 0f, (float) Math.toRadians(45.0));
        CubeListBuilder d = CubeListBuilder.create();
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 0, false);
    }

    private static Rig build_arm_3() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 32, 0, 6.0f, 6.0f, 2.75f, 6.0f, 10.0f, 4.0f, 10.0f);
        bbBox(d, 48, 0, 6.0f, 5.75f, 3.0f, 5.75f, 10.25f, 3.5f, 10.25f);
        bbBox(d, 32, 16, 6.0f, 10.25f, 2.75f, 7.25f, 10.5f, 3.75f, 8.75f);
        bbBox(d, 0, 16, 6.0f, 6.5f, 2.0f, 6.5f, 9.5f, 2.75f, 9.5f);
        bbBox(d, 0, 16, 6.0f, 7.25f, 1.5f, 7.25f, 8.75f, 2.0f, 8.75f);
        bbBox(d, 16, 16, 6.0f, 7.5f, 0.25f, 7.5f, 8.5f, 1.5f, 8.5f);
        bbBox(d, 16, 16, 6.0f, 5.75f, -1.0f, 7.5f, 8.0f, -0.25f, 8.5f);
        bbBox(d, 16, 16, 6.0f, 5.0f, 0.0f, 7.6f, 5.75f, 1.0f, 8.4f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        rotChild(dDef, "r_1_hook_s2_heel", 16, 16, -0.7500f, -0.2500f, -0.4500f, 1.0000f, 1.0000f, 0.9000f, 0.0000f, 5.7500f, 0.0000f, 0f, 0f, (float) Math.toRadians(22.5));
        rotChild(dDef, "r_2_hook_s4_arc_low", 16, 16, -0.7500f, -0.7500f, -0.4500f, 1.0000f, 1.0000f, 0.9000f, -2.0000f, 6.5000f, 0.0000f, 0f, 0f, (float) Math.toRadians(-22.5));
        rotChild(dDef, "r_3_hook_s6_rise", 32, 16, -0.2500f, -0.5000f, -0.3500f, 0.7500f, 0.7500f, 0.7000f, -2.5000f, 5.0000f, 0.0000f, 0f, 0f, (float) Math.toRadians(22.5));
        rotChild(dDef, "r_4_hook_s7_point", 32, 16, 0.0000f, -0.5000f, -0.2500f, 0.5000f, 0.5000f, 0.5000f, -2.2500f, 4.7500f, 0.0000f, 0f, 0f, (float) Math.toRadians(45.0));
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 0, true);
    }

    private static Rig build_arm_4() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 48, 16, 10.0f, 6.0f, 10.75f, 6.0f, 10.0f, 12.0f, 10.0f);
        bbBox(p, 32, 16, 10.0f, 10.0f, 11.0f, 7.25f, 10.25f, 11.75f, 8.75f);
        bbBox(p, 32, 0, 10.0f, 6.5f, 10.25f, 6.5f, 9.5f, 10.75f, 9.5f);
        bbBox(p, 0, 0, 10.0f, 6.5f, 7.0f, 6.5f, 9.5f, 10.25f, 9.5f);
        bbBox(p, 0, 16, 10.0f, 6.5f, 6.5f, 6.5f, 9.5f, 7.0f, 9.5f);
        bbBox(p, 16, 16, 10.0f, 6.5f, 5.5f, 7.25f, 7.0f, 6.5f, 8.75f);
        bbBox(p, 16, 16, 10.0f, 9.0f, 5.5f, 7.25f, 9.5f, 6.5f, 8.75f);
        bbBox(p, 32, 16, 10.0f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 16, 16, 6.0f, 7.0f, 5.25f, 7.0f, 9.0f, 6.5f, 9.0f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 4.75f, 6.75f, 9.25f, 5.25f, 9.25f);
        bbBox(d, 0, 0, 6.0f, 6.75f, 2.75f, 6.75f, 9.25f, 4.75f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 2.25f, 7.0f, 9.0f, 2.75f, 9.0f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 7.75f, 1.75f, 6.5f, 8.25f, 2.25f, 6.75f);
        bbBox(d, 32, 16, 6.0f, 7.75f, 1.75f, 9.25f, 8.25f, 2.25f, 9.5f);
        bbBox(d, 32, 0, 6.0f, 6.75f, 0.5f, 6.75f, 9.0f, 1.75f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 0.0f, 7.0f, 8.75f, 0.5f, 9.0f);
        bbBox(d, 16, 0, 6.0f, 6.5f, 0.75f, 6.25f, 7.5f, 1.5f, 7.0f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 1, true);
    }

    private static Rig build_arm_5() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 0, 16, 10.0f, 6.5f, 6.5f, 6.5f, 9.5f, 7.0f, 9.5f);
        bbBox(p, 16, 16, 10.0f, 6.5f, 5.5f, 7.25f, 7.0f, 6.5f, 8.75f);
        bbBox(p, 16, 16, 10.0f, 9.0f, 5.5f, 7.25f, 9.5f, 6.5f, 8.75f);
        bbBox(p, 32, 16, 10.0f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f);
        bbBox(p, 48, 16, 10.0f, 6.0f, 7.0f, 6.0f, 10.0f, 8.0f, 10.0f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 16, 16, 6.0f, 7.0f, 5.25f, 7.0f, 9.0f, 6.5f, 9.0f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 4.75f, 6.75f, 9.25f, 5.25f, 9.25f);
        bbBox(d, 0, 0, 6.0f, 6.75f, 2.75f, 6.75f, 9.25f, 4.75f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 2.25f, 7.0f, 9.0f, 2.75f, 9.0f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 7.75f, 1.75f, 6.5f, 8.25f, 2.25f, 6.75f);
        bbBox(d, 32, 16, 6.0f, 7.75f, 1.75f, 9.25f, 8.25f, 2.25f, 9.5f);
        bbBox(d, 32, 0, 6.0f, 6.75f, 0.5f, 6.75f, 9.0f, 1.75f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 0.0f, 7.0f, 8.75f, 0.5f, 9.0f);
        bbBox(d, 16, 0, 6.0f, 6.5f, 0.75f, 6.25f, 7.5f, 1.5f, 7.0f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 1, true);
    }

    private static Rig build_arm_6() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 0, 16, 6.0f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 7.75f, 1.75f, 6.5f, 8.25f, 2.25f, 6.75f);
        bbBox(d, 32, 16, 6.0f, 7.75f, 1.75f, 9.25f, 8.25f, 2.25f, 9.5f);
        bbBox(d, 32, 0, 6.0f, 6.75f, 0.5f, 6.75f, 9.0f, 1.75f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.0f, 0.0f, 7.0f, 8.75f, 0.5f, 9.0f);
        bbBox(d, 16, 0, 6.0f, 6.5f, 0.75f, 6.25f, 7.5f, 1.5f, 7.0f);
        bbBox(d, 48, 16, 6.0f, 6.0f, 2.25f, 6.0f, 10.0f, 3.0f, 10.0f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 1, true);
    }

    private static Rig build_arm_7() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 16, 16, 10.0f, 6.0f, 10.75f, 6.0f, 10.0f, 12.0f, 10.0f);
        bbBox(p, 32, 16, 10.0f, 5.75f, 11.0f, 7.25f, 6.0f, 11.75f, 8.75f);
        bbBox(p, 32, 16, 10.0f, 10.0f, 11.0f, 7.25f, 10.25f, 11.75f, 8.75f);
        bbBox(p, 16, 0, 10.0f, 6.75f, 9.5f, 6.75f, 9.25f, 10.75f, 9.25f);
        bbBox(p, 0, 0, 10.0f, 7.0f, 9.0f, 7.0f, 9.0f, 9.5f, 9.0f);
        bbBox(p, 32, 0, 10.0f, 7.25f, 6.5f, 7.25f, 8.75f, 9.0f, 8.75f);
        bbBox(p, 0, 0, 10.0f, 7.0f, 7.0f, 6.75f, 9.0f, 9.0f, 7.25f);
        bbBox(p, 0, 0, 10.0f, 6.5f, 8.5f, 7.75f, 7.25f, 9.0f, 8.25f);
        bbBox(p, 0, 32, 10.0f, 6.25f, 7.0f, 7.5f, 7.0f, 8.5f, 8.5f);
        bbBox(p, 48, 16, 10.0f, 6.5f, 6.25f, 7.75f, 6.75f, 7.0f, 8.25f);
        bbBox(p, 0, 0, 10.0f, 6.75f, 5.5f, 7.25f, 7.25f, 6.75f, 8.75f);
        bbBox(p, 0, 0, 10.0f, 8.75f, 5.5f, 7.25f, 9.25f, 6.75f, 8.75f);
        bbBox(p, 32, 16, 10.0f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 48, 0, 6.0f, 7.25f, 5.25f, 7.25f, 8.75f, 6.5f, 8.75f);
        bbBox(d, 0, 16, 6.0f, 7.25f, 5.25f, 8.75f, 8.75f, 6.25f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.5f, 2.25f, 7.5f, 8.5f, 5.25f, 8.5f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 2.75f, 7.0f, 8.75f, 4.75f, 7.5f);
        bbBox(d, 0, 32, 6.0f, 7.5f, 2.75f, 8.5f, 8.5f, 4.5f, 9.25f);
        bbBox(d, 48, 16, 6.0f, 7.75f, 2.25f, 8.75f, 8.25f, 2.75f, 9.25f);
        bbBox(d, 48, 0, 6.0f, 7.0f, 1.75f, 7.0f, 9.0f, 2.5f, 9.0f);
        bbBox(d, 32, 16, 6.0f, 6.75f, 2.0f, 7.75f, 7.0f, 2.5f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 9.0f, 2.0f, 7.75f, 9.25f, 2.5f, 8.25f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 7.25f, 0.5f, 6.75f, 9.25f, 0.75f, 9.0f);
        bbBox(d, 32, 0, 6.0f, 7.0f, 0.0f, 7.0f, 9.25f, 0.5f, 9.0f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 0.5f, 7.25f, 7.25f, 1.75f, 8.75f);
        bbBox(d, 16, 0, 6.0f, 6.75f, 0.75f, 6.0f, 8.0f, 1.5f, 6.75f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 2, true);
    }

    private static Rig build_arm_8() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 0, 0, 10.0f, 6.75f, 5.5f, 7.25f, 7.25f, 6.75f, 8.75f);
        bbBox(p, 0, 0, 10.0f, 8.75f, 5.5f, 7.25f, 9.25f, 6.75f, 8.75f);
        bbBox(p, 32, 16, 10.0f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f);
        bbBox(p, 16, 16, 10.0f, 6.0f, 6.75f, 6.0f, 10.0f, 8.0f, 10.0f);
        bbBox(p, 32, 16, 10.0f, 5.75f, 7.0f, 7.25f, 6.0f, 7.75f, 8.75f);
        bbBox(p, 0, 0, 10.0f, 7.25f, 6.5f, 7.25f, 8.75f, 6.75f, 8.75f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 48, 0, 6.0f, 7.25f, 5.25f, 7.25f, 8.75f, 6.5f, 8.75f);
        bbBox(d, 0, 16, 6.0f, 7.25f, 5.25f, 8.75f, 8.75f, 6.25f, 9.25f);
        bbBox(d, 16, 0, 6.0f, 7.5f, 2.25f, 7.5f, 8.5f, 5.25f, 8.5f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 2.75f, 7.0f, 8.75f, 4.75f, 7.5f);
        bbBox(d, 0, 32, 6.0f, 7.5f, 2.75f, 8.5f, 8.5f, 4.5f, 9.25f);
        bbBox(d, 48, 16, 6.0f, 7.75f, 2.25f, 8.75f, 8.25f, 2.75f, 9.25f);
        bbBox(d, 48, 0, 6.0f, 7.0f, 1.75f, 7.0f, 9.0f, 2.5f, 9.0f);
        bbBox(d, 32, 16, 6.0f, 6.75f, 2.0f, 7.75f, 7.0f, 2.5f, 8.25f);
        bbBox(d, 32, 16, 6.0f, 9.0f, 2.0f, 7.75f, 9.25f, 2.5f, 8.25f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 7.25f, 0.5f, 6.75f, 9.25f, 0.75f, 9.0f);
        bbBox(d, 32, 0, 6.0f, 7.0f, 0.0f, 7.0f, 9.25f, 0.5f, 9.0f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 0.5f, 7.25f, 7.25f, 1.75f, 8.75f);
        bbBox(d, 16, 0, 6.0f, 6.75f, 0.75f, 6.0f, 8.0f, 1.5f, 6.75f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 2, true);
    }

    private static Rig build_arm_9() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 16, 16, 6.0f, 6.0f, 1.75f, 6.0f, 10.0f, 3.0f, 10.0f);
        bbBox(d, 0, 0, 6.0f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 32, 16, 6.0f, 7.25f, 0.5f, 6.75f, 9.25f, 0.75f, 9.0f);
        bbBox(d, 32, 0, 6.0f, 7.0f, 0.0f, 7.0f, 9.25f, 0.5f, 9.0f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 0.5f, 7.25f, 7.25f, 1.75f, 8.75f);
        bbBox(d, 16, 0, 6.0f, 6.75f, 0.75f, 6.0f, 8.0f, 1.5f, 6.75f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 2, true);
    }

    private static Rig build_arm_10() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 32, 0, 10.0f, 6.05f, 9.0f, 6.25f, 6.5f, 11.95f, 9.75f);
        bbBox(p, 16, 16, 10.0f, 6.5f, 9.25f, 6.5f, 6.75f, 11.75f, 9.5f);
        bbBox(p, 48, 0, 10.0f, 6.75f, 9.0f, 6.25f, 10.0f, 11.75f, 9.75f);
        bbBox(p, 0, 0, 10.0f, 6.5f, 11.75f, 6.5f, 9.75f, 12.0f, 9.5f);
        bbBox(p, 0, 0, 10.0f, 6.5f, 7.0f, 6.5f, 9.5f, 9.0f, 9.5f);
        bbBox(p, 16, 16, 10.0f, 6.5f, 6.75f, 6.25f, 9.5f, 7.0f, 9.75f);
        bbBox(p, 16, 0, 10.0f, 6.5f, 5.5f, 7.25f, 7.0f, 6.75f, 8.75f);
        bbBox(p, 16, 0, 10.0f, 9.0f, 5.5f, 7.25f, 9.5f, 6.75f, 8.75f);
        bbBox(p, 32, 0, 10.0f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 0, 16, 6.0f, 7.0f, 5.25f, 7.0f, 9.0f, 6.5f, 9.0f);
        bbBox(d, 0, 0, 6.0f, 6.75f, 2.25f, 6.75f, 9.25f, 5.25f, 9.25f);
        bbBox(d, 48, 0, 6.0f, 9.0f, 2.75f, 6.5f, 9.75f, 5.0f, 9.5f);
        bbBox(d, 16, 0, 6.0f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f);
        bbBox(d, 48, 0, 6.0f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 0.75f, 6.75f, 7.25f, 1.75f, 9.0f);
        bbBox(d, 0, 0, 6.0f, 7.0f, 0.0f, 7.0f, 9.25f, 0.75f, 9.0f);
        bbBox(d, 0, 0, 6.0f, 6.75f, 0.75f, 6.0f, 8.0f, 1.5f, 6.75f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 3, true);
    }

    private static Rig build_arm_11() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        bbBox(p, 16, 0, 10.0f, 6.5f, 5.5f, 7.25f, 7.0f, 6.75f, 8.75f);
        bbBox(p, 16, 0, 10.0f, 9.0f, 5.5f, 7.25f, 9.5f, 6.75f, 8.75f);
        bbBox(p, 32, 0, 10.0f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f);
        bbBox(p, 32, 0, 10.0f, 6.0f, 7.5f, 6.0f, 10.0f, 8.0f, 10.0f);
        bbBox(p, 16, 16, 10.0f, 6.25f, 7.0f, 6.25f, 9.75f, 7.5f, 9.75f);
        bbBox(p, 0, 0, 10.0f, 7.0f, 6.5f, 7.0f, 9.0f, 7.0f, 9.0f);
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 0, 16, 6.0f, 7.0f, 5.25f, 7.0f, 9.0f, 6.5f, 9.0f);
        bbBox(d, 0, 0, 6.0f, 6.75f, 2.25f, 6.75f, 9.25f, 5.25f, 9.25f);
        bbBox(d, 48, 0, 6.0f, 9.0f, 2.75f, 6.5f, 9.75f, 5.0f, 9.5f);
        bbBox(d, 16, 0, 6.0f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f);
        bbBox(d, 48, 0, 6.0f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 0.75f, 6.75f, 7.25f, 1.75f, 9.0f);
        bbBox(d, 0, 0, 6.0f, 7.0f, 0.0f, 7.0f, 9.25f, 0.75f, 9.0f);
        bbBox(d, 0, 0, 6.0f, 6.75f, 0.75f, 6.0f, 8.0f, 1.5f, 6.75f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 3, true);
    }

    private static Rig build_arm_12() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder p = CubeListBuilder.create();
        PartDefinition pDef = root.addOrReplaceChild("p", p, PartPose.ZERO);
        CubeListBuilder d = CubeListBuilder.create();
        bbBox(d, 32, 0, 6.0f, 6.0f, 2.5f, 6.0f, 10.0f, 3.0f, 10.0f);
        bbBox(d, 16, 16, 6.0f, 6.5f, 1.75f, 6.5f, 9.5f, 2.5f, 9.5f);
        bbBox(d, 48, 0, 6.0f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f);
        bbBox(d, 0, 16, 6.0f, 6.75f, 0.75f, 6.75f, 7.25f, 1.75f, 9.0f);
        bbBox(d, 0, 0, 6.0f, 7.0f, 0.0f, 7.0f, 9.25f, 0.75f, 9.0f);
        bbBox(d, 0, 0, 6.0f, 6.75f, 0.75f, 6.0f, 8.0f, 1.5f, 6.75f);
        PartDefinition dDef = root.addOrReplaceChild("d", d, PartPose.ZERO);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new Rig(baked.getChild("p"), baked.getChild("d"), 3, true);
    }
}
