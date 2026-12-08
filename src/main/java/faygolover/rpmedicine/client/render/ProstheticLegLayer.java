package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Limbs;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * 3D-слой всех протезов рук и ног (тиры 1-4, сегментный рендер по уровню ампутации) на игроке и лежачем теле.
 * Использует точные погранные UV из моделей Blockbench (включая 128x128 атлас тира 3) и читает сгиб через LimbBend.
 */
public class ProstheticLegLayer<T extends LivingEntity> extends RenderLayer<T, PlayerModel<T>> {
    private static final ResourceLocation[] TEX = {
            new ResourceLocation(RpMedicine.MODID, "textures/item/m/tier1_prosthetics.png"),
            new ResourceLocation(RpMedicine.MODID, "textures/item/m/mannequin_prosthetic.png"),
            new ResourceLocation(RpMedicine.MODID, "textures/item/m/mechanical_leg.png"),
            new ResourceLocation(RpMedicine.MODID, "textures/item/m/modern_prosthetic.png")
    };

    private record Quad(float[] v, float nx, float ny, float nz) {}
    private record Rig(Quad[] prox, Quad[] dist, int texIdx, boolean bends) {}

    private final Rig[] legRigs = new Rig[16];
    private final Rig[] armRigs = new Rig[16];
    /** То же без выступающих деталей - под чехол. */
    private final Rig[] legInner = new Rig[16];
    private final Rig[] armInner = new Rig[16];
    private final ToIntFunction<T> maskFn;
    private final ToIntFunction<T> sleeveFn;
    private final Predicate<T> slimFn;

    public static ProstheticLegLayer<AbstractClientPlayer> player(
            RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
        return new ProstheticLegLayer<>(parent, p -> p.isSpectator() ? 0 : MissingLimbs.mask(p), MissingLimbs::sleeves, p -> slim);
    }

    ProstheticLegLayer(RenderLayerParent<T, PlayerModel<T>> parent, ToIntFunction<T> maskFn,
                       ToIntFunction<T> sleeveFn, Predicate<T> slimFn) {
        super(parent);
        this.maskFn = maskFn;
        this.sleeveFn = sleeveFn;
        this.slimFn = slimFn;
        fill(legRigs, armRigs);
        clip = true;
        fill(legInner, armInner);
        clip = false;
    }

    private static void fill(Rig[] legRigs, Rig[] armRigs) {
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

    /** Сборка под чехол: только то, что внутри конечности 4x4. Нужна лишь в конструкторе, поток отрисовки один. */
    private static boolean clip;

    private static float inside(float c) {
        float a = Math.abs(c);
        return a <= 1.85f ? c : Math.signum(c) * (1.85f + Math.min(0.1f, (a - 1.85f) * 0.08f));
    }

    private static void box(List<Quad> out, float pivotY, float x0, float y0, float z0,
                            float x1, float y1, float z1, int mask, float[] uvs) {
        if (clip) {
            if (x0 >= 10 || x1 <= 6 || z0 >= 10 || z1 <= 6 || y1 <= 0.1f || y0 >= 11.9f) return;
            x0 = 8 + inside(x0 - 8);
            x1 = 8 + inside(x1 - 8);
            z0 = 8 + inside(z0 - 8);
            z1 = 8 + inside(z1 - 8);
            y0 = Math.max(y0, 0.1f);
            y1 = Math.min(y1, 11.9f);
        }
        boxRot(out, pivotY, x0, y0, z0, x1, y1, z1, mask, uvs, 0f, 0f, 0f, 0, 0f);
    }

    private static void boxRot(List<Quad> out, float pivotY, float x0, float y0, float z0,
                               float x1, float y1, float z1, int mask, float[] uvs,
                               float ox, float oy, float oz, int axis, float angleDeg) {
        float cos = 1f, sin = 0f;
        if (axis != 0 && angleDeg != 0f) {
            double rad = Math.toRadians(angleDeg);
            cos = (float) Math.cos(rad);
            sin = (float) Math.sin(rad);
            if (clip) {
                for (int i = 0; i < 8; i++) {
                    float px = (i & 1) == 0 ? x0 : x1;
                    float py = (i & 2) == 0 ? y0 : y1;
                    float pz = (i & 4) == 0 ? z0 : z1;
                    float dx = px - ox, dy = py - oy, dz = pz - oz;
                    if (axis == 1) { py = oy + dy * cos - dz * sin; pz = oz + dy * sin + dz * cos; }
                    else if (axis == 2) { px = ox + dx * cos + dz * sin; pz = oz - dx * sin + dz * cos; }
                    else { px = ox + dx * cos - dy * sin; py = oy + dx * sin + dy * cos; }
                    if (Math.abs(px - 8f) > 1.95f || Math.abs(pz - 8f) > 1.95f) return;
                }
            }
        }
        int ui = 0;
        // 0: north (-Z), 1: south (+Z), 2: east (+X), 3: west (-X), 4: up (+Y in BB), 5: down (-Y in BB)
        for (int f = 0; f < 6; f++) {
            if ((mask & (1 << f)) == 0) continue;
            float u0 = uvs[ui++] / 16f, v0 = uvs[ui++] / 16f, u1 = uvs[ui++] / 16f, v1 = uvs[ui++] / 16f;
            float[][] pts;
            float nx, ny, nz;
            switch (f) {
                case 0 -> { pts = new float[][]{{x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}, {x1, y0, z0}}; nx = 0; ny = 0; nz = -1; }
                case 1 -> { pts = new float[][]{{x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}, {x0, y0, z1}}; nx = 0; ny = 0; nz = 1; }
                case 2 -> { pts = new float[][]{{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}, {x1, y0, z1}}; nx = 1; ny = 0; nz = 0; }
                case 3 -> { pts = new float[][]{{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}, {x0, y0, z0}}; nx = -1; ny = 0; nz = 0; }
                case 4 -> { pts = new float[][]{{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}}; nx = 0; ny = 1; nz = 0; }
                default -> { pts = new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}}; nx = 0; ny = -1; nz = 0; }
            }
            float[] qv = new float[20];
            float[] qu = {u0, u1, u1, u0};
            float[] qvCoord = {v0, v0, v1, v1};
            for (int i = 0; i < 4; i++) {
                float px = pts[i][0], py = pts[i][1], pz = pts[i][2];
                if (axis != 0 && angleDeg != 0f) {
                    float dx = px - ox, dy = py - oy, dz = pz - oz;
                    if (axis == 1) { py = oy + dy * cos - dz * sin; pz = oz + dy * sin + dz * cos; }
                    else if (axis == 2) { px = ox + dx * cos + dz * sin; pz = oz - dx * sin + dz * cos; }
                    else { px = ox + dx * cos - dy * sin; py = oy + dx * sin + dy * cos; }
                }
                int b = i * 5;
                qv[b]     = (px - 8f) / 16f;
                qv[b + 1] = (pivotY - py) / 16f;
                qv[b + 2] = (pz - 8f) / 16f;
                qv[b + 3] = qu[i];
                qv[b + 4] = qvCoord[i];
            }
            if (axis != 0 && angleDeg != 0f) {
                float rx = nx, ry = ny, rz = nz;
                if (axis == 1) { ny = ry * cos - rz * sin; nz = ry * sin + rz * cos; }
                else if (axis == 2) { nx = rx * cos + rz * sin; nz = -rx * sin + rz * cos; }
                else { nx = rx * cos - ry * sin; ny = rx * sin + ry * cos; }
            }
            out.add(new Quad(qv, nx, -ny, nz));
        }
    }

    private static void renderQuads(Quad[] quads, PoseStack pose, VertexConsumer vc, int light, int overlay) {
        if (quads.length == 0) return;
        PoseStack.Pose last = pose.last();
        Matrix4f mat = last.pose();
        Matrix3f nmat = last.normal();
        for (Quad q : quads) {
            float[] v = q.v;
            for (int i = 0; i < 4; i++) {
                int b = i * 5;
                vc.vertex(mat, v[b], v[b + 1], v[b + 2])
                        .color(255, 255, 255, 255)
                        .uv(v[b + 3], v[b + 4])
                        .overlayCoords(overlay)
                        .uv2(light)
                        .normal(nmat, q.nx, q.ny, q.nz)
                        .endVertex();
            }
        }
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbAmount,
                       float pt, float age, float headYaw, float headPitch) {
        int mask = maskFn.applyAsInt(entity);
        if ((mask & 0xFFFF0000) == 0 || entity.isInvisible()) return;
        PlayerModel<T> m = getParentModel();
        boolean slim = slimFn.test(entity);
        int sleeves = sleeveFn.applyAsInt(entity);
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0);
        drawLimb(pose, buffers, light, overlay, m.rightLeg, Limbs.prosthesisCode(mask, BodyPart.Side.RIGHT, false), false, false, slim, sleeves);
        drawLimb(pose, buffers, light, overlay, m.leftLeg,  Limbs.prosthesisCode(mask, BodyPart.Side.LEFT,  false), false, true,  slim, sleeves);
        drawLimb(pose, buffers, light, overlay, m.rightArm, Limbs.prosthesisCode(mask, BodyPart.Side.RIGHT, true),  true,  false, slim, sleeves);
        drawLimb(pose, buffers, light, overlay, m.leftArm,  Limbs.prosthesisCode(mask, BodyPart.Side.LEFT,  true),  true,  true,  slim, sleeves);
    }

    /** В моделях рук X<8 - внутренняя сторона к торсу (совпадает с leftArm, правую зеркалим); у ног X<8 - внешняя для rightLeg. */
    private static void place(PoseStack pose, boolean arm, boolean left, boolean slim) {
        if (!arm) {
            if (left) pose.scale(-1f, 1f, 1f);
            return;
        }
        pose.translate(LimbBend.center(true, left, slim) / 16f, 0f, 0f);
        pose.scale((left ? 1f : -1f) * (slim ? 0.75f : 1f), 1f, 1f);
    }

    private void drawLimb(PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                          ModelPart part, int code, boolean arm, boolean left, boolean slim, int sleeves) {
        if (code <= 0) return;
        boolean sleeve = (sleeves & Limbs.sleeveBit(left ? BodyPart.Side.LEFT : BodyPart.Side.RIGHT, arm)) != 0;
        Rig rig = (arm ? sleeve ? armInner : armRigs : sleeve ? legInner : legRigs)[code];
        if (rig == null) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEX[rig.texIdx]));
        pose.pushPose();
        part.translateAndRotate(pose);
        pose.pushPose();
        place(pose, arm, left, slim);
        renderQuads(rig.prox, pose, vc, light, overlay);
        pose.popPose();

        pose.translate(0f, (arm ? LimbBend.ELBOW : LimbBend.KNEE) / 16f, 0f);
        if (rig.bends) LimbBend.rotate(pose, LimbBend.read(part), LimbBend.center(arm, left, slim));
        place(pose, arm, left, slim);
        renderQuads(rig.dist, pose, vc, light, overlay);
        pose.popPose();
    }

    private static Rig build_leg_1() {
        List<Quad> p = new ArrayList<>();
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 6f, 2.5f, 6f, 10f, 4f, 10f, 47, new float[]{8f,0f,12f,1.5f,8f,0f,12f,1.5f,8f,0f,12f,1.5f,8f,0f,12f,1.5f,8f,0f,12f,4f});
        box(d, 6f, 5.75f, 3f, 5.75f, 10.25f, 3.5f, 10.25f, 63, new float[]{12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,4f,12f,0f,16f,4f});
        box(d, 6f, 5.5f, 2.75f, 7.25f, 5.75f, 3.75f, 8.75f, 63, new float[]{8f,4f,8.25f,5f,9.75f,4f,10f,5f,8.25f,4f,9.75f,5f,10f,4f,11.5f,5f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(d, 6f, 6.5f, 2f, 6.5f, 9.5f, 2.5f, 9.5f, 63, new float[]{0f,4f,3f,4.5f,0.995f,4f,3.995f,4.5f,0.998f,4f,3.998f,4.5f,0.992f,4f,3.992f,4.5f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(d, 6f, 6.75f, 1.25f, 6.75f, 9.25f, 2f, 9.25f, 63, new float[]{0f,4f,2.5f,4.75f,0.497f,4f,2.997f,4.75f,0.999f,4f,3.499f,4.75f,1.496f,4f,3.996f,4.75f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 6.5f, 1.5f, 7.75f, 6.75f, 2f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(d, 6f, 9.25f, 1.5f, 7.75f, 9.5f, 2f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(d, 6f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f, 63, new float[]{4f,0f,7.5f,1f,4.487f,0f,7.987f,1f,4.494f,0f,7.994f,1f,4.48f,0f,7.98f,1f,4.5f,0f,8f,3.5f,4.499f,0f,7.999f,3.5f});
        box(d, 6f, 6.5f, 1f, 6.5f, 9.5f, 1.5f, 8.5f, 63, new float[]{12f,0f,15f,0.5f,12.996f,0f,15.996f,0.5f,12.999f,0f,14.999f,0.5f,13.997f,0f,15.997f,0.5f,12.5f,0f,15.5f,2f,13f,0f,16f,2f});
        box(d, 6f, 6.5f, 0.25f, 5.5f, 9.5f, 1f, 6.25f, 63, new float[]{0f,0f,3f,0.75f,0.747f,0f,3.747f,0.75f,3f,0f,3.75f,0.75f,0.248f,0f,0.998f,0.75f,0.5f,0f,3.5f,0.75f,1f,0f,4f,0.75f});
        box(d, 6f, 6.25f, 0f, 6.25f, 9.75f, 0.25f, 9.75f, 63, new float[]{12f,4f,15.5f,4.25f,12.487f,4f,15.987f,4.25f,12.494f,4f,15.994f,4.25f,12.48f,4f,15.98f,4.25f,12.5f,4f,16f,7.5f,12.499f,4f,15.999f,7.5f});
        box(d, 6f, 6.5f, 0f, 5.5f, 9.5f, 0.25f, 6.25f, 63, new float[]{12f,4f,15f,4.25f,12.747f,4f,15.747f,4.25f,15f,4f,15.75f,4.25f,12.248f,4f,12.998f,4.25f,12.5f,4f,15.5f,4.75f,13f,4f,16f,4.75f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 0, true);
    }

    private static Rig build_leg_2() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6f, 6f, 6f, 10f, 8f, 10f, 47, new float[]{8f,0f,12f,2f,8f,0f,12f,2f,8f,0f,12f,2f,8f,0f,12f,2f,8f,0f,12f,4f});
        box(p, 12f, 5.75f, 6.75f, 5.75f, 10.25f, 7.25f, 10.25f, 63, new float[]{12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,4f,12f,0f,16f,4f});
        box(p, 12f, 5.5f, 6.5f, 7.25f, 5.75f, 7.5f, 8.75f, 63, new float[]{8f,4f,8.25f,5f,9.75f,4f,10f,5f,8.25f,4f,9.75f,5f,10f,4f,11.5f,5f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(p, 12f, 6.5f, 5.25f, 6.5f, 9.5f, 6f, 9.5f, 63, new float[]{0f,4f,3f,4.75f,0.995f,4f,3.995f,4.75f,0.998f,4f,3.998f,4.75f,0.992f,4f,3.992f,4.75f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 12f, 7.25f, 2f, 7.25f, 8.75f, 5.25f, 8.75f, 63, new float[]{4f,4f,5.5f,7.25f,4.499f,4f,5.999f,7.25f,5.5f,4f,7f,7.25f,5.999f,4f,7.499f,7.25f,4.5f,4f,6f,5.5f,5f,4f,6.5f,5.5f});
        box(p, 12f, 6.75f, 1.25f, 6.75f, 9.25f, 2f, 9.25f, 63, new float[]{0f,4f,2.5f,4.75f,0.497f,4f,2.997f,4.75f,0.999f,4f,3.499f,4.75f,1.496f,4f,3.996f,4.75f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(p, 12f, 6.5f, 1.5f, 7.75f, 6.75f, 2f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(p, 12f, 9.25f, 1.5f, 7.75f, 9.5f, 2f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(p, 12f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f, 63, new float[]{4f,0f,7.5f,1f,4.487f,0f,7.987f,1f,4.494f,0f,7.994f,1f,4.48f,0f,7.98f,1f,4.5f,0f,8f,3.5f,4.499f,0f,7.999f,3.5f});
        box(p, 12f, 6.5f, 1f, 6.5f, 9.5f, 1.5f, 8.5f, 63, new float[]{12f,0f,15f,0.5f,12.996f,0f,15.996f,0.5f,12.999f,0f,14.999f,0.5f,13.997f,0f,15.997f,0.5f,12.5f,0f,15.5f,2f,13f,0f,16f,2f});
        box(p, 12f, 6.5f, 0.25f, 5.5f, 9.5f, 1f, 6.25f, 63, new float[]{0f,0f,3f,0.75f,0.747f,0f,3.747f,0.75f,3f,0f,3.75f,0.75f,0.248f,0f,0.998f,0.75f,0.5f,0f,3.5f,0.75f,1f,0f,4f,0.75f});
        box(p, 12f, 6.25f, 0f, 6.25f, 9.75f, 0.25f, 9.75f, 63, new float[]{12f,4f,15.5f,4.25f,12.487f,4f,15.987f,4.25f,12.494f,4f,15.994f,4.25f,12.48f,4f,15.98f,4.25f,12.5f,4f,16f,7.5f,12.499f,4f,15.999f,7.5f});
        box(p, 12f, 6.5f, 0f, 5.5f, 9.5f, 0.25f, 6.25f, 63, new float[]{12f,4f,15f,4.25f,12.747f,4f,15.747f,4.25f,15f,4f,15.75f,4.25f,12.248f,4f,12.998f,4.25f,12.5f,4f,15.5f,4.75f,13f,4f,16f,4.75f});
        List<Quad> d = new ArrayList<>();
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 0, false);
    }

    private static Rig build_leg_3() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6f, 5.75f, 6f, 10f, 8f, 10f, 47, new float[]{8f,0f,12f,2.25f,8f,0f,12f,2.25f,8f,0f,12f,2.25f,8f,0f,12f,2.25f,8f,0f,12f,4f});
        box(p, 12f, 5.75f, 6.5f, 5.75f, 10.25f, 7.25f, 10.25f, 63, new float[]{12f,0f,16f,0.75f,12f,0f,16f,0.75f,12f,0f,16f,0.75f,12f,0f,16f,0.75f,12f,0f,16f,4f,12f,0f,16f,4f});
        box(p, 12f, 5.5f, 6.25f, 7.25f, 5.75f, 7.5f, 8.75f, 63, new float[]{8f,4f,8.25f,5.25f,9.75f,4f,10f,5.25f,8.25f,4f,9.75f,5.25f,10f,4f,11.5f,5.25f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(p, 12f, 6.5f, 5f, 6.5f, 9.5f, 5.75f, 9.5f, 63, new float[]{0f,4f,3f,4.75f,0.995f,4f,3.995f,4.75f,0.998f,4f,3.998f,4.75f,0.992f,4f,3.992f,4.75f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 12f, 6.75f, 2.75f, 6.75f, 9.25f, 5f, 9.25f, 63, new float[]{0f,0f,2.5f,2.25f,0.497f,0f,2.997f,2.25f,0.999f,0f,3.499f,2.25f,1.496f,0f,3.996f,2.25f,0.5f,0f,3f,2.5f,1f,0f,3.5f,2.5f});
        box(p, 12f, 6.5f, 2.25f, 6.5f, 9.5f, 2.75f, 9.5f, 63, new float[]{0f,4f,3f,4.5f,0.995f,4f,3.995f,4.5f,0.998f,4f,3.998f,4.5f,0.992f,4f,3.992f,4.5f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 12f, 7f, 1.25f, 7f, 9f, 2.25f, 9f, 63, new float[]{4f,0f,6f,1f,5.999f,0f,7.999f,1f,6f,0f,8f,1f,5.998f,0f,7.998f,1f,4.5f,0f,6.5f,2f,5f,0f,7f,2f});
        box(p, 12f, 6.75f, 0.25f, 6.75f, 9.25f, 1.25f, 9.25f, 63, new float[]{0f,4f,2.5f,5f,0.497f,4f,2.997f,5f,0.999f,4f,3.499f,5f,1.496f,4f,3.996f,5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(p, 12f, 7f, 0f, 7f, 9f, 0.25f, 9f, 63, new float[]{12f,4f,14f,4.25f,13.999f,4f,15.999f,4.25f,14f,4f,16f,4.25f,13.998f,4f,15.998f,4.25f,12.5f,4f,14.5f,6f,13f,4f,15f,6f});
        List<Quad> d = new ArrayList<>();
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 0, false);
    }

    private static Rig build_leg_4() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6f, 9.25f, 6f, 10f, 12f, 10f, 63, new float[]{8f,0f,12f,2.75f,8f,0f,12f,2.75f,8f,0f,12f,2.75f,8f,0f,12f,2.75f,8f,0f,12f,4f,8f,0f,12f,4f});
        box(p, 12f, 5.75f, 11f, 5.75f, 10.25f, 11.5f, 10.25f, 63, new float[]{12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,4f,12f,0f,16f,4f});
        box(p, 12f, 5.75f, 9.75f, 5.75f, 10.25f, 10.25f, 10.25f, 63, new float[]{12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,4f,12f,0f,16f,4f});
        box(p, 12f, 5.5f, 10.75f, 7.25f, 5.75f, 11.75f, 8.75f, 63, new float[]{8f,4f,8.25f,5f,9.75f,4f,10f,5f,8.25f,4f,9.75f,5f,10f,4f,11.5f,5f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(p, 12f, 5.5f, 9.5f, 7.25f, 5.75f, 10.5f, 8.75f, 63, new float[]{8f,4f,8.25f,5f,9.75f,4f,10f,5f,8.25f,4f,9.75f,5f,10f,4f,11.5f,5f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(p, 12f, 6.25f, 8.25f, 6.25f, 9.75f, 9.25f, 9.75f, 63, new float[]{4f,0f,7.5f,1f,4.487f,0f,7.987f,1f,4.494f,0f,7.994f,1f,4.48f,0f,7.98f,1f,4.5f,0f,8f,3.5f,4.499f,0f,7.999f,3.5f});
        box(p, 12f, 6.5f, 7.5f, 6.5f, 9.5f, 8.25f, 9.5f, 63, new float[]{0f,4f,3f,4.75f,0.995f,4f,3.995f,4.75f,0.998f,4f,3.998f,4.75f,0.992f,4f,3.992f,4.75f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 12f, 6.75f, 4.75f, 6.75f, 9.25f, 7.5f, 9.25f, 63, new float[]{0f,0f,2.5f,2.75f,0.497f,0f,2.997f,2.75f,0.999f,0f,3.499f,2.75f,1.496f,0f,3.996f,2.75f,0.5f,0f,3f,2.5f,1f,0f,3.5f,2.5f});
        box(p, 12f, 6.5f, 4.25f, 6.5f, 9.5f, 4.75f, 9.5f, 63, new float[]{0f,4f,3f,4.5f,0.995f,4f,3.995f,4.5f,0.998f,4f,3.998f,4.5f,0.992f,4f,3.992f,4.5f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 12f, 7f, 1.5f, 7f, 9f, 4.25f, 9f, 63, new float[]{4f,0f,6f,2.75f,5.999f,0f,7.999f,2.75f,6f,0f,8f,2.75f,5.998f,0f,7.998f,2.75f,4.5f,0f,6.5f,2f,5f,0f,7f,2f});
        box(p, 12f, 6.75f, 0.5f, 6.75f, 9.25f, 1.5f, 9.25f, 63, new float[]{0f,4f,2.5f,5f,0.497f,4f,2.997f,5f,0.999f,4f,3.499f,5f,1.496f,4f,3.996f,5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(p, 12f, 7f, 0f, 7f, 9f, 0.5f, 9f, 63, new float[]{12f,4f,14f,4.5f,13.999f,4f,15.999f,4.5f,14f,4f,16f,4.5f,13.998f,4f,15.998f,4.5f,12.5f,4f,14.5f,6f,13f,4f,15f,6f});
        List<Quad> d = new ArrayList<>();
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 0, false);
    }

    private static Rig build_leg_5() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6f, 10.75f, 6f, 10f, 12f, 10f, 63, new float[]{12f,4f,16f,5.25f,12f,4f,16f,5.25f,12f,4f,16f,5.25f,12f,4f,16f,5.25f,12f,4f,16f,8f,12f,4f,16f,8f});
        box(p, 12f, 5.75f, 11f, 7.25f, 6f, 11.75f, 8.75f, 63, new float[]{8f,4f,8.25f,4.75f,9.75f,4f,10f,4.75f,8.25f,4f,9.75f,4.75f,10f,4f,11.5f,4.75f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(p, 12f, 10f, 11f, 7.25f, 10.25f, 11.75f, 8.75f, 63, new float[]{8f,4f,8.25f,4.75f,9.75f,4f,10f,4.75f,8.25f,4f,9.75f,4.75f,10f,4f,11.5f,4.75f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(p, 12f, 6.25f, 10.25f, 6.25f, 9.75f, 10.75f, 9.75f, 63, new float[]{8f,0f,11.5f,0.5f,8.487f,0f,11.987f,0.5f,8.494f,0f,11.994f,0.5f,8.48f,0f,11.98f,0.5f,8.5f,0f,12f,3.5f,8.499f,0f,11.999f,3.5f});
        box(p, 12f, 6.25f, 7f, 6.25f, 9.75f, 10.25f, 9.75f, 63, new float[]{0f,0f,3.5f,3.25f,0.487f,0f,3.987f,3.25f,0.494f,0f,3.994f,3.25f,0.48f,0f,3.98f,3.25f,0.5f,0f,4f,3.5f,0.499f,0f,3.999f,3.5f});
        box(p, 12f, 6.5f, 6.5f, 6.5f, 9.5f, 7f, 9.5f, 63, new float[]{0f,4f,3f,4.5f,0.995f,4f,3.995f,4.5f,0.998f,4f,3.998f,4.5f,0.992f,4f,3.992f,4.5f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 12f, 6.5f, 5.5f, 7.25f, 7f, 6.5f, 8.75f, 63, new float[]{4f,4f,4.5f,5f,6f,4f,6.5f,5f,4.5f,4f,6f,5f,6.5f,4f,8f,5f,4.5f,4f,5f,5.5f,5f,4f,5.5f,5.5f});
        box(p, 12f, 9f, 5.5f, 7.25f, 9.5f, 6.5f, 8.75f, 63, new float[]{4f,4f,4.5f,5f,6f,4f,6.5f,5f,4.5f,4f,6f,5f,6.5f,4f,8f,5f,4.5f,4f,5f,5.5f,5f,4f,5.5f,5.5f});
        box(p, 12f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f, 63, new float[]{8f,4f,11.5f,4.5f,8.493f,4f,11.993f,4.5f,11.5f,4f,12f,4.5f,8.498f,4f,8.998f,4.5f,8.5f,4f,12f,4.5f,8.499f,4f,11.999f,4.5f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7f, 5.5f, 7f, 9f, 6.5f, 9f, 63, new float[]{4f,4f,6f,5f,5.999f,4f,7.999f,5f,6f,4f,8f,5f,5.998f,4f,7.998f,5f,4.5f,4f,6.5f,6f,5f,4f,7f,6f});
        box(d, 6f, 6.5f, 5f, 6.5f, 9.5f, 5.5f, 9.5f, 63, new float[]{0f,4f,3f,4.5f,0.995f,4f,3.995f,4.5f,0.998f,4f,3.998f,4.5f,0.992f,4f,3.992f,4.5f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(d, 6f, 6.5f, 2.5f, 6.5f, 9.5f, 5f, 9.5f, 63, new float[]{0f,0f,3f,2.5f,0.995f,0f,3.995f,2.5f,0.998f,0f,3.998f,2.5f,0.992f,0f,3.992f,2.5f,0.5f,0f,3.5f,3f,1f,0f,4f,3f});
        box(d, 6f, 6.75f, 1.75f, 6.75f, 9.25f, 2.5f, 9.25f, 63, new float[]{4f,0f,6.5f,0.75f,4.497f,0f,6.997f,0.75f,4.999f,0f,7.499f,0.75f,5.496f,0f,7.996f,0.75f,4.5f,0f,7f,2.5f,5f,0f,7.5f,2.5f});
        box(d, 6f, 6.75f, 1.25f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 6.5f, 1.25f, 7.75f, 6.75f, 1.75f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(d, 6f, 9.25f, 1.25f, 7.75f, 9.5f, 1.75f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(d, 6f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f, 63, new float[]{8f,0f,11.5f,1f,8.487f,0f,11.987f,1f,8.494f,0f,11.994f,1f,8.48f,0f,11.98f,1f,8.5f,0f,12f,3.5f,8.499f,0f,11.999f,3.5f});
        box(d, 6f, 6.5f, 0.25f, 5.75f, 9.5f, 1f, 6.25f, 63, new float[]{4f,0f,7f,0.75f,4.497f,0f,7.497f,0.75f,7f,0f,7.5f,0.75f,6.999f,0f,7.499f,0.75f,4.5f,0f,7.5f,0.5f,5f,0f,8f,0.5f});
        box(d, 6f, 6.25f, 0f, 5.75f, 9.75f, 0.25f, 9.75f, 63, new float[]{0f,8f,3.5f,8.25f,0.486f,8f,3.986f,8.25f,0f,8f,4f,8.25f,0f,8f,4f,8.25f,0.5f,8f,4f,12f,0.499f,8f,3.999f,12f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 1, true);
    }

    private static Rig build_leg_6() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6.5f, 6.5f, 6.5f, 9.5f, 7f, 9.5f, 63, new float[]{0f,4f,3f,4.5f,0.995f,4f,3.995f,4.5f,0.998f,4f,3.998f,4.5f,0.992f,4f,3.992f,4.5f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 12f, 6.5f, 5.5f, 7.25f, 7f, 6.5f, 8.75f, 63, new float[]{4f,4f,4.5f,5f,6f,4f,6.5f,5f,4.5f,4f,6f,5f,6.5f,4f,8f,5f,4.5f,4f,5f,5.5f,5f,4f,5.5f,5.5f});
        box(p, 12f, 9f, 5.5f, 7.25f, 9.5f, 6.5f, 8.75f, 63, new float[]{4f,4f,4.5f,5f,6f,4f,6.5f,5f,4.5f,4f,6f,5f,6.5f,4f,8f,5f,4.5f,4f,5f,5.5f,5f,4f,5.5f,5.5f});
        box(p, 12f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f, 63, new float[]{8f,4f,11.5f,4.5f,8.493f,4f,11.993f,4.5f,11.5f,4f,12f,4.5f,8.498f,4f,8.998f,4.5f,8.5f,4f,12f,4.5f,8.499f,4f,11.999f,4.5f});
        box(p, 12f, 6f, 7f, 6f, 10f, 8f, 10f, 47, new float[]{12f,4f,16f,5f,12f,4f,16f,5f,12f,4f,16f,5f,12f,4f,16f,5f,12f,4f,16f,8f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7f, 5.5f, 7f, 9f, 6.5f, 9f, 63, new float[]{4f,4f,6f,5f,5.999f,4f,7.999f,5f,6f,4f,8f,5f,5.998f,4f,7.998f,5f,4.5f,4f,6.5f,6f,5f,4f,7f,6f});
        box(d, 6f, 6.5f, 5f, 6.5f, 9.5f, 5.5f, 9.5f, 63, new float[]{0f,4f,3f,4.5f,0.995f,4f,3.995f,4.5f,0.998f,4f,3.998f,4.5f,0.992f,4f,3.992f,4.5f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(d, 6f, 6.5f, 2.5f, 6.5f, 9.5f, 5f, 9.5f, 63, new float[]{0f,0f,3f,2.5f,0.995f,0f,3.995f,2.5f,0.998f,0f,3.998f,2.5f,0.992f,0f,3.992f,2.5f,0.5f,0f,3.5f,3f,1f,0f,4f,3f});
        box(d, 6f, 6.75f, 1.75f, 6.75f, 9.25f, 2.5f, 9.25f, 63, new float[]{4f,0f,6.5f,0.75f,4.497f,0f,6.997f,0.75f,4.999f,0f,7.499f,0.75f,5.496f,0f,7.996f,0.75f,4.5f,0f,7f,2.5f,5f,0f,7.5f,2.5f});
        box(d, 6f, 6.75f, 1.25f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 6.5f, 1.25f, 7.75f, 6.75f, 1.75f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(d, 6f, 9.25f, 1.25f, 7.75f, 9.5f, 1.75f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(d, 6f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f, 63, new float[]{8f,0f,11.5f,1f,8.487f,0f,11.987f,1f,8.494f,0f,11.994f,1f,8.48f,0f,11.98f,1f,8.5f,0f,12f,3.5f,8.499f,0f,11.999f,3.5f});
        box(d, 6f, 6.5f, 0.25f, 5.75f, 9.5f, 1f, 6.25f, 63, new float[]{4f,0f,7f,0.75f,4.497f,0f,7.497f,0.75f,7f,0f,7.5f,0.75f,6.999f,0f,7.499f,0.75f,4.5f,0f,7.5f,0.5f,5f,0f,8f,0.5f});
        box(d, 6f, 6.25f, 0f, 5.75f, 9.75f, 0.25f, 9.75f, 63, new float[]{0f,8f,3.5f,8.25f,0.486f,8f,3.986f,8.25f,0f,8f,4f,8.25f,0f,8f,4f,8.25f,0.5f,8f,4f,12f,0.499f,8f,3.999f,12f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 1, true);
    }

    private static Rig build_leg_7() {
        List<Quad> p = new ArrayList<>();
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 6.75f, 1.25f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 6.5f, 1.25f, 7.75f, 6.75f, 1.75f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(d, 6f, 9.25f, 1.25f, 7.75f, 9.5f, 1.75f, 8.25f, 63, new float[]{8f,4f,8.25f,4.5f,8.75f,4f,9f,4.5f,8.25f,4f,8.75f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,8.75f,4.5f,9f,4f,9.25f,4.5f});
        box(d, 6f, 6.25f, 0.25f, 6.25f, 9.75f, 1.25f, 9.75f, 63, new float[]{8f,0f,11.5f,1f,8.487f,0f,11.987f,1f,8.494f,0f,11.994f,1f,8.48f,0f,11.98f,1f,8.5f,0f,12f,3.5f,8.499f,0f,11.999f,3.5f});
        box(d, 6f, 6.5f, 0.25f, 5.75f, 9.5f, 1f, 6.25f, 63, new float[]{4f,0f,7f,0.75f,4.497f,0f,7.497f,0.75f,7f,0f,7.5f,0.75f,6.999f,0f,7.499f,0.75f,4.5f,0f,7.5f,0.5f,5f,0f,8f,0.5f});
        box(d, 6f, 6.25f, 0f, 5.75f, 9.75f, 0.25f, 9.75f, 63, new float[]{0f,8f,3.5f,8.25f,0.486f,8f,3.986f,8.25f,0f,8f,4f,8.25f,0f,8f,4f,8.25f,0.5f,8f,4f,12f,0.499f,8f,3.999f,12f});
        box(d, 6f, 6f, 1.75f, 6f, 10f, 3f, 10f, 47, new float[]{12f,4f,16f,5.25f,12f,4f,16f,5.25f,12f,4f,16f,5.25f,12f,4f,16f,5.25f,12f,4f,16f,8f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 1, true);
    }

    private static Rig build_leg_8() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6.25f, 10.75f, 6.25f, 9.75f, 12f, 9.75f, 63, new float[]{0f,4.5f,1.75f,5.125f,0f,4.5f,1.75f,5.125f,0f,4.5f,1.75f,5.125f,0f,4.5f,1.75f,5.125f,1.75f,4.5f,3.5f,6.25f,1.75f,4.5f,3.5f,6.25f});
        box(p, 12f, 6f, 11f, 7.25f, 6.25f, 11.75f, 8.75f, 63, new float[]{7.5f,1.25f,7.625f,1.625f,7.5f,1.25f,7.625f,1.625f,7.625f,1.25f,8.375f,1.625f,7.625f,1.25f,8.375f,1.625f,8.375f,1.25f,8.5f,2f,8.375f,1.25f,8.5f,2f});
        box(p, 12f, 9.75f, 11f, 7.25f, 10f, 11.75f, 8.75f, 63, new float[]{7.5f,1.25f,7.625f,1.625f,7.5f,1.25f,7.625f,1.625f,7.625f,1.25f,8.375f,1.625f,7.625f,1.25f,8.375f,1.625f,8.375f,1.25f,8.5f,2f,8.375f,1.25f,8.5f,2f});
        box(p, 12f, 6.75f, 9.25f, 6.75f, 9.25f, 10.75f, 9.25f, 63, new float[]{3.5f,4.5f,4.75f,5.25f,3.5f,4.5f,4.75f,5.25f,3.5f,4.5f,4.75f,5.25f,3.5f,4.5f,4.75f,5.25f,4.75f,4.5f,6f,5.75f,4.75f,4.5f,6f,5.75f});
        box(p, 12f, 7f, 8.75f, 7f, 9f, 9.25f, 9f, 63, new float[]{6f,4.5f,7f,4.75f,6f,4.5f,7f,4.75f,6f,4.5f,7f,4.75f,6f,4.5f,7f,4.75f,2.375f,3.25f,3.375f,4.25f,2.375f,3.25f,3.375f,4.25f});
        box(p, 12f, 7.25f, 6.5f, 7.25f, 8.75f, 8.75f, 8.75f, 63, new float[]{10.625f,0f,11.375f,1.125f,10.625f,0f,11.375f,1.125f,10.625f,0f,11.375f,1.125f,10.625f,0f,11.375f,1.125f,11.375f,0f,12.125f,0.75f,11.375f,0f,12.125f,0.75f});
        box(p, 12f, 7f, 6.75f, 6.75f, 9f, 8.75f, 7.25f, 63, new float[]{13.25f,1.25f,14.25f,2.25f,13.25f,1.25f,14.25f,2.25f,7f,4.5f,7.25f,5.5f,7f,4.5f,7.25f,5.5f,13.375f,0f,14.375f,0.25f,13.375f,0f,14.375f,0.25f});
        box(p, 12f, 6.75f, 5.5f, 7.25f, 7.25f, 6.75f, 8.75f, 63, new float[]{0.75f,1.25f,1f,1.875f,0.75f,1.25f,1f,1.875f,1f,1.25f,1.75f,1.875f,1f,1.25f,1.75f,1.875f,1.75f,1.25f,2f,2f,1.75f,1.25f,2f,2f});
        box(p, 12f, 8.75f, 5.5f, 7.25f, 9.25f, 6.75f, 8.75f, 63, new float[]{0.75f,1.25f,1f,1.875f,0.75f,1.25f,1f,1.875f,1f,1.25f,1.75f,1.875f,1f,1.25f,1.75f,1.875f,1.75f,1.25f,2f,2f,1.75f,1.25f,2f,2f});
        box(p, 12f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f, 63, new float[]{2f,1.25f,3.5f,1.5f,2f,1.25f,3.5f,1.5f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,2f,1.25f,3.5f,1.5f,2f,1.25f,3.5f,1.5f});
        box(p, 12f, 8.75f, 8.25f, 7.75f, 9.5f, 8.75f, 8.25f, 63, new float[]{14.375f,0f,14.75f,0.25f,14.375f,0f,14.75f,0.25f,14.75f,0f,15f,0.25f,14.75f,0f,15f,0.25f,14.375f,0f,14.75f,0.25f,14.375f,0f,14.75f,0.25f});
        box(p, 12f, 9f, 6.75f, 7.5f, 9.75f, 8.25f, 8.5f, 63, new float[]{15f,0f,15.375f,0.75f,15f,0f,15.375f,0.75f,15.375f,0f,15.875f,0.75f,15.375f,0f,15.875f,0.75f,0f,1.25f,0.375f,1.75f,0f,1.25f,0.375f,1.75f});
        box(p, 12f, 9.25f, 6.25f, 7.75f, 9.5f, 6.75f, 8.25f, 63, new float[]{0.375f,1.25f,0.5f,1.5f,0.375f,1.25f,0.5f,1.5f,0.5f,1.25f,0.75f,1.5f,0.5f,1.25f,0.75f,1.5f,0.375f,1.25f,0.5f,1.5f,0.375f,1.25f,0.5f,1.5f});
        box(p, 12f, 6.5f, 8.25f, 7.75f, 7.25f, 8.75f, 8.25f, 63, new float[]{14.375f,0f,14.75f,0.25f,14.375f,0f,14.75f,0.25f,14.75f,0f,15f,0.25f,14.75f,0f,15f,0.25f,14.375f,0f,14.75f,0.25f,14.375f,0f,14.75f,0.25f});
        box(p, 12f, 6.25f, 6.75f, 7.5f, 7f, 8.25f, 8.5f, 63, new float[]{15f,0f,15.375f,0.75f,15f,0f,15.375f,0.75f,15.375f,0f,15.875f,0.75f,15.375f,0f,15.875f,0.75f,0f,1.25f,0.375f,1.75f,0f,1.25f,0.375f,1.75f});
        box(p, 12f, 6.5f, 6.25f, 7.75f, 6.75f, 6.75f, 8.25f, 63, new float[]{0.375f,1.25f,0.5f,1.5f,0.375f,1.25f,0.5f,1.5f,0.5f,1.25f,0.75f,1.5f,0.5f,1.25f,0.75f,1.5f,0.375f,1.25f,0.5f,1.5f,0.375f,1.25f,0.5f,1.5f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7.25f, 5.25f, 7.25f, 8.75f, 6.5f, 8.75f, 63, new float[]{10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10.75f,1.25f,11.5f,2f,10.75f,1.25f,11.5f,2f});
        box(d, 6f, 7.25f, 5f, 6.75f, 8.75f, 5.95f, 7.25f, 63, new float[]{11.5f,1.25f,12.25f,1.75f,11.5f,1.25f,12.25f,1.75f,12.25f,1.25f,12.5f,1.75f,12.25f,1.25f,12.5f,1.75f,12.5f,1.25f,13.25f,1.5f,12.5f,1.25f,13.25f,1.5f});
        box(d, 6f, 7.5f, 1.5f, 7.5f, 8.5f, 5.25f, 8.5f, 63, new float[]{7.25f,4.5f,7.75f,6.375f,7.25f,4.5f,7.75f,6.375f,7.25f,4.5f,7.75f,6.375f,7.25f,4.5f,7.75f,6.375f,7.75f,4.5f,8.25f,5f,7.75f,4.5f,8.25f,5f});
        box(d, 6f, 7.25f, 2f, 7f, 8.75f, 4.75f, 7.5f, 63, new float[]{8.25f,4.5f,9f,5.875f,8.25f,4.5f,9f,5.875f,9f,4.5f,9.25f,5.875f,9f,4.5f,9.25f,5.875f,9.25f,4.5f,10f,4.75f,9.25f,4.5f,10f,4.75f});
        box(d, 6f, 7.25f, 2.25f, 7.75f, 8.75f, 3f, 8.75f, 63, new float[]{10f,4.5f,10.75f,4.875f,10f,4.5f,10.75f,4.875f,10.75f,4.5f,11.25f,4.875f,10.75f,4.5f,11.25f,4.875f,11.25f,4.5f,12f,5f,11.25f,4.5f,12f,5f});
        box(d, 6f, 7.5f, 4.25f, 8.5f, 8.5f, 4.75f, 9.25f, 63, new float[]{12f,4.5f,12.5f,4.75f,12f,4.5f,12.5f,4.75f,14.375f,0f,14.75f,0.25f,14.375f,0f,14.75f,0.25f,12.5f,4.5f,13f,4.875f,12.5f,4.5f,13f,4.875f});
        boxRot(d, 6f, 7.5f, 2.5f, 8.5f, 8.5f, 4.25f, 9.5f, 63, new float[]{13f,4.5f,13.5f,5.375f,13f,4.5f,13.5f,5.375f,13f,4.5f,13.5f,5.375f,13f,4.5f,13.5f,5.375f,13.5f,4.5f,14f,5f,13.5f,4.5f,14f,5f}, 8f, 4.25f, 9f, 1, -6f);
        boxRot(d, 6f, 7.75f, 1.25f, 8.75f, 8.25f, 2.5f, 9.25f, 63, new float[]{14f,4.5f,14.25f,5.125f,14f,4.5f,14.25f,5.125f,14f,4.5f,14.25f,5.125f,14f,4.5f,14.25f,5.125f,0.5f,1.25f,0.75f,1.5f,0.5f,1.25f,0.75f,1.5f}, 8f, 4.25f, 9f, 1, -6f);
        box(d, 6f, 7.5f, 1f, 8.5f, 8.5f, 1.5f, 9f, 63, new float[]{12f,4.5f,12.5f,4.75f,12f,4.5f,12.5f,4.75f,14.75f,0f,15f,0.25f,14.75f,0f,15f,0.25f,12f,4.5f,12.5f,4.75f,12f,4.5f,12.5f,4.75f});
        box(d, 6f, 7.25f, 1f, 7.25f, 8.75f, 1.5f, 8.5f, 63, new float[]{2f,6.375f,2.75f,6.625f,2f,6.375f,2.75f,6.625f,2.75f,6.375f,3.375f,6.625f,2.75f,6.375f,3.375f,6.625f,3.375f,6.375f,4.125f,7f,3.375f,6.375f,4.125f,7f});
        box(d, 6f, 7f, 1f, 7.75f, 7.25f, 1.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 8.75f, 1f, 7.75f, 9f, 1.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 7f, 0.25f, 6.25f, 9f, 1f, 9.5f, 63, new float[]{4.125f,6.375f,5.125f,6.75f,4.125f,6.375f,5.125f,6.75f,5.125f,6.375f,6.75f,6.75f,5.125f,6.375f,6.75f,6.75f,6.75f,6.375f,7.75f,8f,6.75f,6.375f,7.75f,8f});
        box(d, 6f, 7f, 0f, 6.25f, 9f, 0.25f, 9.5f, 63, new float[]{7.75f,6.375f,8.75f,6.5f,7.75f,6.375f,8.75f,6.5f,8.75f,6.375f,10.375f,6.5f,8.75f,6.375f,10.375f,6.5f,10.375f,6.375f,11.375f,8f,10.375f,6.375f,11.375f,8f});
        box(d, 6f, 7.25f, 0.25f, 5.75f, 8.75f, 0.75f, 6.25f, 63, new float[]{11.375f,6.375f,12.125f,6.625f,11.375f,6.375f,12.125f,6.625f,12.125f,6.375f,12.375f,6.625f,12.125f,6.375f,12.375f,6.625f,11.375f,6.375f,12.125f,6.625f,11.375f,6.375f,12.125f,6.625f});
        box(d, 6f, 7.25f, 0f, 5.75f, 8.75f, 0.25f, 6.25f, 63, new float[]{12.375f,6.375f,13.125f,6.5f,12.375f,6.375f,13.125f,6.5f,13.125f,6.375f,13.375f,6.5f,13.125f,6.375f,13.375f,6.5f,12.5f,1.25f,13.25f,1.5f,12.5f,1.25f,13.25f,1.5f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 2, true);
    }

    private static Rig build_leg_9() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6.75f, 5.5f, 7.25f, 7.25f, 6.75f, 8.75f, 63, new float[]{0.75f,1.25f,1f,1.875f,0.75f,1.25f,1f,1.875f,1f,1.25f,1.75f,1.875f,1f,1.25f,1.75f,1.875f,1.75f,1.25f,2f,2f,1.75f,1.25f,2f,2f});
        box(p, 12f, 8.75f, 5.5f, 7.25f, 9.25f, 6.75f, 8.75f, 63, new float[]{0.75f,1.25f,1f,1.875f,0.75f,1.25f,1f,1.875f,1f,1.25f,1.75f,1.875f,1f,1.25f,1.75f,1.875f,1.75f,1.25f,2f,2f,1.75f,1.25f,2f,2f});
        box(p, 12f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f, 63, new float[]{2f,1.25f,3.5f,1.5f,2f,1.25f,3.5f,1.5f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,2f,1.25f,3.5f,1.5f,2f,1.25f,3.5f,1.5f});
        box(p, 12f, 6f, 6.75f, 6f, 10f, 8f, 10f, 47, new float[]{3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,5.5f,1.25f,7.5f,3.25f});
        box(p, 12f, 7.25f, 6.5f, 7.25f, 8.75f, 6.75f, 8.75f, 63, new float[]{8.5f,1.25f,9.25f,1.375f,8.5f,1.25f,9.25f,1.375f,8.5f,1.25f,9.25f,1.375f,8.5f,1.25f,9.25f,1.375f,9.25f,1.25f,10f,2f,9.25f,1.25f,10f,2f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7.25f, 5.25f, 7.25f, 8.75f, 6.5f, 8.75f, 63, new float[]{10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10.75f,1.25f,11.5f,2f,10.75f,1.25f,11.5f,2f});
        box(d, 6f, 7.25f, 5f, 6.75f, 8.75f, 5.95f, 7.25f, 63, new float[]{11.5f,1.25f,12.25f,1.75f,11.5f,1.25f,12.25f,1.75f,12.25f,1.25f,12.5f,1.75f,12.25f,1.25f,12.5f,1.75f,12.5f,1.25f,13.25f,1.5f,12.5f,1.25f,13.25f,1.5f});
        box(d, 6f, 7.5f, 1.5f, 7.5f, 8.5f, 5.25f, 8.5f, 63, new float[]{7.25f,4.5f,7.75f,6.375f,7.25f,4.5f,7.75f,6.375f,7.25f,4.5f,7.75f,6.375f,7.25f,4.5f,7.75f,6.375f,7.75f,4.5f,8.25f,5f,7.75f,4.5f,8.25f,5f});
        box(d, 6f, 7.25f, 2f, 7f, 8.75f, 4.75f, 7.5f, 63, new float[]{8.25f,4.5f,9f,5.875f,8.25f,4.5f,9f,5.875f,9f,4.5f,9.25f,5.875f,9f,4.5f,9.25f,5.875f,9.25f,4.5f,10f,4.75f,9.25f,4.5f,10f,4.75f});
        box(d, 6f, 7.25f, 2.25f, 7.75f, 8.75f, 3f, 8.75f, 63, new float[]{10f,4.5f,10.75f,4.875f,10f,4.5f,10.75f,4.875f,10.75f,4.5f,11.25f,4.875f,10.75f,4.5f,11.25f,4.875f,11.25f,4.5f,12f,5f,11.25f,4.5f,12f,5f});
        box(d, 6f, 7.5f, 4.25f, 8.5f, 8.5f, 4.75f, 9.25f, 63, new float[]{12f,4.5f,12.5f,4.75f,12f,4.5f,12.5f,4.75f,14.375f,0f,14.75f,0.25f,14.375f,0f,14.75f,0.25f,12.5f,4.5f,13f,4.875f,12.5f,4.5f,13f,4.875f});
        boxRot(d, 6f, 7.5f, 2.5f, 8.5f, 8.5f, 4.25f, 9.5f, 63, new float[]{13f,4.5f,13.5f,5.375f,13f,4.5f,13.5f,5.375f,13f,4.5f,13.5f,5.375f,13f,4.5f,13.5f,5.375f,13.5f,4.5f,14f,5f,13.5f,4.5f,14f,5f}, 8f, 4.25f, 9f, 1, -6f);
        boxRot(d, 6f, 7.75f, 1.25f, 8.75f, 8.25f, 2.5f, 9.25f, 63, new float[]{14f,4.5f,14.25f,5.125f,14f,4.5f,14.25f,5.125f,14f,4.5f,14.25f,5.125f,14f,4.5f,14.25f,5.125f,0.5f,1.25f,0.75f,1.5f,0.5f,1.25f,0.75f,1.5f}, 8f, 4.25f, 9f, 1, -6f);
        box(d, 6f, 7.5f, 1f, 8.5f, 8.5f, 1.5f, 9f, 63, new float[]{12f,4.5f,12.5f,4.75f,12f,4.5f,12.5f,4.75f,14.75f,0f,15f,0.25f,14.75f,0f,15f,0.25f,12f,4.5f,12.5f,4.75f,12f,4.5f,12.5f,4.75f});
        box(d, 6f, 7.25f, 1f, 7.25f, 8.75f, 1.5f, 8.5f, 63, new float[]{2f,6.375f,2.75f,6.625f,2f,6.375f,2.75f,6.625f,2.75f,6.375f,3.375f,6.625f,2.75f,6.375f,3.375f,6.625f,3.375f,6.375f,4.125f,7f,3.375f,6.375f,4.125f,7f});
        box(d, 6f, 7f, 1f, 7.75f, 7.25f, 1.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 8.75f, 1f, 7.75f, 9f, 1.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 7f, 0.25f, 6.25f, 9f, 1f, 9.5f, 63, new float[]{4.125f,6.375f,5.125f,6.75f,4.125f,6.375f,5.125f,6.75f,5.125f,6.375f,6.75f,6.75f,5.125f,6.375f,6.75f,6.75f,6.75f,6.375f,7.75f,8f,6.75f,6.375f,7.75f,8f});
        box(d, 6f, 7f, 0f, 6.25f, 9f, 0.25f, 9.5f, 63, new float[]{7.75f,6.375f,8.75f,6.5f,7.75f,6.375f,8.75f,6.5f,8.75f,6.375f,10.375f,6.5f,8.75f,6.375f,10.375f,6.5f,10.375f,6.375f,11.375f,8f,10.375f,6.375f,11.375f,8f});
        box(d, 6f, 7.25f, 0.25f, 5.75f, 8.75f, 0.75f, 6.25f, 63, new float[]{11.375f,6.375f,12.125f,6.625f,11.375f,6.375f,12.125f,6.625f,12.125f,6.375f,12.375f,6.625f,12.125f,6.375f,12.375f,6.625f,11.375f,6.375f,12.125f,6.625f,11.375f,6.375f,12.125f,6.625f});
        box(d, 6f, 7.25f, 0f, 5.75f, 8.75f, 0.25f, 6.25f, 63, new float[]{12.375f,6.375f,13.125f,6.5f,12.375f,6.375f,13.125f,6.5f,13.125f,6.375f,13.375f,6.5f,13.125f,6.375f,13.375f,6.5f,12.5f,1.25f,13.25f,1.5f,12.5f,1.25f,13.25f,1.5f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 2, true);
    }

    private static Rig build_leg_10() {
        List<Quad> p = new ArrayList<>();
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 6f, 1.5f, 6f, 10f, 3f, 10f, 47, new float[]{0f,6.375f,2f,7.125f,0f,6.375f,2f,7.125f,0f,6.375f,2f,7.125f,0f,6.375f,2f,7.125f,5.5f,1.25f,7.5f,3.25f});
        box(d, 6f, 7.25f, 1f, 7.25f, 8.75f, 1.5f, 8.5f, 63, new float[]{2f,6.375f,2.75f,6.625f,2f,6.375f,2.75f,6.625f,2.75f,6.375f,3.375f,6.625f,2.75f,6.375f,3.375f,6.625f,3.375f,6.375f,4.125f,7f,3.375f,6.375f,4.125f,7f});
        box(d, 6f, 7f, 1f, 7.75f, 7.25f, 1.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 8.75f, 1f, 7.75f, 9f, 1.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 7f, 0.25f, 6.25f, 9f, 1f, 9.5f, 63, new float[]{4.125f,6.375f,5.125f,6.75f,4.125f,6.375f,5.125f,6.75f,5.125f,6.375f,6.75f,6.75f,5.125f,6.375f,6.75f,6.75f,6.75f,6.375f,7.75f,8f,6.75f,6.375f,7.75f,8f});
        box(d, 6f, 7f, 0f, 6.25f, 9f, 0.25f, 9.5f, 63, new float[]{7.75f,6.375f,8.75f,6.5f,7.75f,6.375f,8.75f,6.5f,8.75f,6.375f,10.375f,6.5f,8.75f,6.375f,10.375f,6.5f,10.375f,6.375f,11.375f,8f,10.375f,6.375f,11.375f,8f});
        box(d, 6f, 7.25f, 0.25f, 5.75f, 8.75f, 0.75f, 6.25f, 63, new float[]{11.375f,6.375f,12.125f,6.625f,11.375f,6.375f,12.125f,6.625f,12.125f,6.375f,12.375f,6.625f,12.125f,6.375f,12.375f,6.625f,11.375f,6.375f,12.125f,6.625f,11.375f,6.375f,12.125f,6.625f});
        box(d, 6f, 7.25f, 0f, 5.75f, 8.75f, 0.25f, 6.25f, 63, new float[]{12.375f,6.375f,13.125f,6.5f,12.375f,6.375f,13.125f,6.5f,13.125f,6.375f,13.375f,6.5f,13.125f,6.375f,13.375f,6.5f,12.5f,1.25f,13.25f,1.5f,12.5f,1.25f,13.25f,1.5f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 2, true);
    }

    private static Rig build_leg_11() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6.5f, 11f, 6.5f, 9.5f, 12f, 9.5f, 63, new float[]{8f,0f,11f,1f,8f,0f,11f,1f,8f,0f,11f,1f,8f,0f,11f,1f,8f,0f,11f,3f,8f,0f,11f,3f});
        box(p, 12f, 6.25f, 10.5f, 6.25f, 9.75f, 11f, 9.75f, 63, new float[]{0f,4f,3.5f,4.5f,0f,4f,3.5f,4.5f,0f,4f,3.5f,4.5f,0f,4f,3.5f,4.5f,0f,4f,3.5f,7.5f,0f,4f,3.5f,7.5f});
        box(p, 12f, 6.75f, 6.75f, 6.75f, 9.25f, 10.5f, 9.25f, 63, new float[]{0f,0f,2.5f,3.75f,0f,0f,2.5f,3.75f,0.5f,0f,3f,3.75f,0.5f,0f,3f,3.75f,0f,0f,2.5f,2.5f,0f,0f,2.5f,2.5f});
        box(p, 12f, 6.25f, 7.25f, 6f, 9.75f, 10.25f, 6.75f, 63, new float[]{12f,0f,15.5f,3f,12f,0f,15.5f,3f,12.25f,0f,13f,3f,12.5f,0f,13.25f,3f,12f,0f,15.5f,0.75f,12f,0f,15.5f,0.75f});
        box(p, 12f, 7.5f, 7.5f, 9.25f, 8.5f, 10.25f, 9.75f, 63, new float[]{0f,4f,1f,6.75f,0.5f,4f,1.5f,6.75f,0.5f,4f,1f,6.75f,0f,4f,0.5f,6.75f,0f,4f,1f,4.5f,0f,4f,1f,4.5f});
        box(p, 12f, 6.25f, 7f, 6.25f, 9.75f, 7.25f, 9.5f, 63, new float[]{4f,4f,7.5f,4.25f,4f,4f,7.5f,4.25f,4f,4f,7.25f,4.25f,4f,4f,7.25f,4.25f,4f,4f,7.5f,7.25f,4f,4f,7.5f,7.25f});
        box(p, 12f, 6.5f, 5.5f, 7.25f, 7f, 7f, 8.75f, 63, new float[]{4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f,4.5f,0f,6f,1.5f,4.5f,0f,6f,1.5f,4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f});
        box(p, 12f, 9f, 5.5f, 7.25f, 9.5f, 7f, 8.75f, 63, new float[]{4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f,4.5f,0f,6f,1.5f,4.5f,0f,6f,1.5f,4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f});
        box(p, 12f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f, 63, new float[]{8f,0f,11.5f,0.5f,8f,0f,11.5f,0.5f,8.5f,0f,9f,0.5f,8.5f,0f,9f,0.5f,8f,0f,11.5f,0.5f,8f,0f,11.5f,0.5f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7f, 5.25f, 7f, 9f, 6.5f, 9f, 63, new float[]{0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,6f,0f,4f,2f,6f});
        box(d, 6f, 7f, 5.25f, 6.5f, 9f, 6.25f, 7f, 63, new float[]{12f,0f,14f,1f,12.5f,0f,14.5f,1f,12.5f,0f,13f,1f,12f,0f,12.5f,1f,12f,0f,14f,0.5f,12f,0f,14f,0.5f});
        box(d, 6f, 7.25f, 1.75f, 7.25f, 8.75f, 5.25f, 8.75f, 63, new float[]{0f,0f,1.5f,3.5f,0f,0f,1.5f,3.5f,0.5f,0f,2f,3.5f,0.5f,0f,2f,3.5f,0f,0f,1.5f,1.5f,0f,0f,1.5f,1.5f});
        box(d, 6f, 6.75f, 2.25f, 6.5f, 9.25f, 5f, 7.25f, 63, new float[]{12f,0f,14.5f,2.75f,12.75f,0f,15.25f,2.75f,12.25f,0f,13f,2.75f,12.5f,0f,13.25f,2.75f,12f,0f,14.5f,0.75f,12f,0f,14.5f,0.75f});
        box(d, 6f, 7.25f, 1.75f, 8.75f, 7.75f, 4.5f, 9.25f, 63, new float[]{0f,4f,0.5f,6.75f,0f,4f,0.5f,6.75f,0.5f,4f,1f,6.75f,0.5f,4f,1f,6.75f,0f,4f,0.5f,4.5f,0f,4f,0.5f,4.5f});
        box(d, 6f, 8.25f, 1.75f, 8.75f, 8.75f, 4.5f, 9.25f, 63, new float[]{0f,4f,0.5f,6.75f,0f,4f,0.5f,6.75f,0.5f,4f,1f,6.75f,0.5f,4f,1f,6.75f,0f,4f,0.5f,4.5f,0f,4f,0.5f,4.5f});
        box(d, 6f, 7.75f, 1.25f, 8.75f, 8.25f, 3.5f, 9f, 63, new float[]{4f,0f,4.5f,2.25f,4.25f,0f,4.75f,2.25f,4.75f,0f,5f,2.25f,4.5f,0f,4.75f,2.25f,4f,0f,4.5f,0.25f,4f,0f,4.5f,0.25f});
        box(d, 6f, 7f, 1.25f, 7f, 9f, 1.75f, 8.75f, 63, new float[]{4f,0f,6f,0.5f,4.25f,0f,6.25f,0.5f,4.25f,0f,6f,0.5f,4f,0f,5.75f,0.5f,4f,0f,6f,1.75f,4f,0f,6f,1.75f});
        box(d, 6f, 6.5f, 0.25f, 6f, 9.5f, 1f, 9.5f, 63, new float[]{0f,0f,3f,0.75f,0.5f,0f,3.5f,0.75f,0f,0f,3.5f,0.75f,0f,0f,3.5f,0.75f,0f,0f,3f,3.5f,0f,0f,3f,3.5f});
        box(d, 6f, 6.75f, 1f, 6.25f, 9.25f, 1.25f, 8.75f, 63, new float[]{12f,0f,14.5f,0.25f,12f,0f,14.5f,0.25f,12.5f,0f,15f,0.25f,12.5f,0f,15f,0.25f,12f,0f,14.5f,2.5f,12f,0f,14.5f,2.5f});
        box(d, 6f, 6.75f, 0.25f, 5.5f, 9.25f, 0.75f, 6f, 63, new float[]{8f,0f,10.5f,0.5f,8f,0f,10.5f,0.5f,8.5f,0f,9f,0.5f,8.5f,0f,9f,0.5f,8f,0f,10.5f,0.5f,8f,0f,10.5f,0.5f});
        box(d, 6f, 6.5f, 0f, 5.5f, 9.5f, 0.25f, 9.5f, 63, new float[]{0f,4f,3f,4.25f,0f,4f,3f,4.25f,0f,4f,4f,4.25f,0f,4f,4f,4.25f,0f,4f,3f,8f,0f,4f,3f,8f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 3, true);
    }

    private static Rig build_leg_12() {
        List<Quad> p = new ArrayList<>();
        box(p, 12f, 6.5f, 5.5f, 7.25f, 7f, 7f, 8.75f, 63, new float[]{4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f,4.5f,0f,6f,1.5f,4.5f,0f,6f,1.5f,4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f});
        box(p, 12f, 9f, 5.5f, 7.25f, 9.5f, 7f, 8.75f, 63, new float[]{4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f,4.5f,0f,6f,1.5f,4.5f,0f,6f,1.5f,4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f});
        box(p, 12f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f, 63, new float[]{8f,0f,11.5f,0.5f,8f,0f,11.5f,0.5f,8.5f,0f,9f,0.5f,8.5f,0f,9f,0.5f,8f,0f,11.5f,0.5f,8f,0f,11.5f,0.5f});
        box(p, 12f, 6f, 7.5f, 6f, 10f, 8f, 10f, 47, new float[]{8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,4f});
        box(p, 12f, 6.25f, 7f, 6.25f, 9.75f, 7.5f, 9.75f, 63, new float[]{4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,7.5f,4f,4f,7.5f,7.5f});
        box(p, 12f, 7f, 6.5f, 7f, 9f, 7f, 9f, 63, new float[]{0f,0f,2f,0.5f,0f,0f,2f,0.5f,0f,0f,2f,0.5f,0f,0f,2f,0.5f,0f,0f,2f,2f,0f,0f,2f,2f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7f, 5.25f, 7f, 9f, 6.5f, 9f, 63, new float[]{0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,6f,0f,4f,2f,6f});
        box(d, 6f, 7f, 5.25f, 6.5f, 9f, 6.25f, 7f, 63, new float[]{12f,0f,14f,1f,12.5f,0f,14.5f,1f,12.5f,0f,13f,1f,12f,0f,12.5f,1f,12f,0f,14f,0.5f,12f,0f,14f,0.5f});
        box(d, 6f, 7.25f, 1.75f, 7.25f, 8.75f, 5.25f, 8.75f, 63, new float[]{0f,0f,1.5f,3.5f,0f,0f,1.5f,3.5f,0.5f,0f,2f,3.5f,0.5f,0f,2f,3.5f,0f,0f,1.5f,1.5f,0f,0f,1.5f,1.5f});
        box(d, 6f, 6.75f, 2.25f, 6.5f, 9.25f, 5f, 7.25f, 63, new float[]{12f,0f,14.5f,2.75f,12.75f,0f,15.25f,2.75f,12.25f,0f,13f,2.75f,12.5f,0f,13.25f,2.75f,12f,0f,14.5f,0.75f,12f,0f,14.5f,0.75f});
        box(d, 6f, 7.25f, 1.75f, 8.75f, 7.75f, 4.5f, 9.25f, 63, new float[]{0f,4f,0.5f,6.75f,0f,4f,0.5f,6.75f,0.5f,4f,1f,6.75f,0.5f,4f,1f,6.75f,0f,4f,0.5f,4.5f,0f,4f,0.5f,4.5f});
        box(d, 6f, 8.25f, 1.75f, 8.75f, 8.75f, 4.5f, 9.25f, 63, new float[]{0f,4f,0.5f,6.75f,0f,4f,0.5f,6.75f,0.5f,4f,1f,6.75f,0.5f,4f,1f,6.75f,0f,4f,0.5f,4.5f,0f,4f,0.5f,4.5f});
        box(d, 6f, 7.75f, 1.25f, 8.75f, 8.25f, 3.5f, 9f, 63, new float[]{4f,0f,4.5f,2.25f,4.25f,0f,4.75f,2.25f,4.75f,0f,5f,2.25f,4.5f,0f,4.75f,2.25f,4f,0f,4.5f,0.25f,4f,0f,4.5f,0.25f});
        box(d, 6f, 7f, 1.25f, 7f, 9f, 1.75f, 8.75f, 63, new float[]{4f,0f,6f,0.5f,4.25f,0f,6.25f,0.5f,4.25f,0f,6f,0.5f,4f,0f,5.75f,0.5f,4f,0f,6f,1.75f,4f,0f,6f,1.75f});
        box(d, 6f, 6.5f, 0.25f, 6f, 9.5f, 1f, 9.5f, 63, new float[]{0f,0f,3f,0.75f,0.5f,0f,3.5f,0.75f,0f,0f,3.5f,0.75f,0f,0f,3.5f,0.75f,0f,0f,3f,3.5f,0f,0f,3f,3.5f});
        box(d, 6f, 6.75f, 1f, 6.25f, 9.25f, 1.25f, 8.75f, 63, new float[]{12f,0f,14.5f,0.25f,12f,0f,14.5f,0.25f,12.5f,0f,15f,0.25f,12.5f,0f,15f,0.25f,12f,0f,14.5f,2.5f,12f,0f,14.5f,2.5f});
        box(d, 6f, 6.75f, 0.25f, 5.5f, 9.25f, 0.75f, 6f, 63, new float[]{8f,0f,10.5f,0.5f,8f,0f,10.5f,0.5f,8.5f,0f,9f,0.5f,8.5f,0f,9f,0.5f,8f,0f,10.5f,0.5f,8f,0f,10.5f,0.5f});
        box(d, 6f, 6.5f, 0f, 5.5f, 9.5f, 0.25f, 9.5f, 63, new float[]{0f,4f,3f,4.25f,0f,4f,3f,4.25f,0f,4f,4f,4.25f,0f,4f,4f,4.25f,0f,4f,3f,8f,0f,4f,3f,8f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 3, true);
    }

    private static Rig build_leg_13() {
        List<Quad> p = new ArrayList<>();
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 6f, 2.5f, 6f, 10f, 3f, 10f, 47, new float[]{8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,4f});
        box(d, 6f, 6.25f, 2f, 6.25f, 9.75f, 2.5f, 9.75f, 63, new float[]{4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,7.5f,4f,4f,7.5f,7.5f});
        box(d, 6f, 6.75f, 1.25f, 6.75f, 9.25f, 2f, 9.25f, 63, new float[]{0f,0f,2.5f,0.75f,0f,0f,2.5f,0.75f,0.5f,0f,3f,0.75f,0.5f,0f,3f,0.75f,0f,0f,2.5f,2.5f,0f,0f,2.5f,2.5f});
        box(d, 6f, 6.5f, 0.25f, 6f, 9.5f, 1f, 9.5f, 63, new float[]{0f,0f,3f,0.75f,0.5f,0f,3.5f,0.75f,0f,0f,3.5f,0.75f,0f,0f,3.5f,0.75f,0f,0f,3f,3.5f,0f,0f,3f,3.5f});
        box(d, 6f, 6.75f, 1f, 6.25f, 9.25f, 1.25f, 8.75f, 63, new float[]{12f,0f,14.5f,0.25f,12f,0f,14.5f,0.25f,12.5f,0f,15f,0.25f,12.5f,0f,15f,0.25f,12f,0f,14.5f,2.5f,12f,0f,14.5f,2.5f});
        box(d, 6f, 6.75f, 0.25f, 5.5f, 9.25f, 0.75f, 6f, 63, new float[]{8f,0f,10.5f,0.5f,8f,0f,10.5f,0.5f,8.5f,0f,9f,0.5f,8.5f,0f,9f,0.5f,8f,0f,10.5f,0.5f,8f,0f,10.5f,0.5f});
        box(d, 6f, 6.5f, 0f, 5.5f, 9.5f, 0.25f, 9.5f, 63, new float[]{0f,4f,3f,4.25f,0f,4f,3f,4.25f,0f,4f,4f,4.25f,0f,4f,4f,4.25f,0f,4f,3f,8f,0f,4f,3f,8f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 3, true);
    }

    private static Rig build_arm_1() {
        List<Quad> p = new ArrayList<>();
        box(p, 10f, 6.05f, 9.25f, 6.5f, 6.5f, 11.75f, 9.5f, 63, new float[]{0f,4f,0.45f,6.5f,3.45f,4f,3.9f,6.5f,0.45f,4f,3.45f,6.5f,0.897f,4f,3.897f,6.5f,0.5f,4f,0.95f,7f,1f,4f,1.45f,7f});
        box(p, 10f, 6.5f, 9.25f, 6.5f, 9.5f, 11.75f, 9.5f, 63, new float[]{8f,0f,11f,2.5f,8.995f,0f,11.995f,2.5f,8.998f,0f,11.998f,2.5f,8.992f,0f,11.992f,2.5f,8.5f,0f,11.5f,3f,9f,0f,12f,3f});
        box(p, 10f, 9.5f, 10f, 7.5f, 9.75f, 11f, 8.5f, 63, new float[]{8f,4f,8.25f,5f,9.25f,4f,9.5f,5f,8.25f,4f,9.25f,5f,9.5f,4f,10.5f,5f,8.5f,4f,8.75f,5f,9f,4f,9.25f,5f});
        box(p, 10f, 6.75f, 8.5f, 6.75f, 9.25f, 9.25f, 9.25f, 63, new float[]{0f,4f,2.5f,4.75f,0.497f,4f,2.997f,4.75f,0.999f,4f,3.499f,4.75f,1.496f,4f,3.996f,4.75f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(p, 10f, 7f, 4.5f, 7f, 9f, 8.5f, 9f, 63, new float[]{0f,0f,2f,4f,1.999f,0f,3.999f,4f,2f,0f,4f,4f,1.998f,0f,3.998f,4f,0.5f,0f,2.5f,2f,1f,0f,3f,2f});
        box(p, 10f, 6.75f, 6.25f, 6.75f, 9.25f, 6.75f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(p, 10f, 6.75f, 4f, 6.75f, 9.25f, 4.5f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(p, 10f, 6.5f, 3.25f, 6.5f, 9.5f, 4f, 9.5f, 63, new float[]{0f,4f,3f,4.75f,0.995f,4f,3.995f,4.75f,0.998f,4f,3.998f,4.75f,0.992f,4f,3.992f,4.75f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 10f, 7.25f, 2.75f, 7.25f, 8.75f, 3.25f, 8.75f, 63, new float[]{0f,4f,1.5f,4.5f,0.499f,4f,1.999f,4.5f,1.5f,4f,3f,4.5f,1.999f,4f,3.499f,4.5f,0.5f,4f,2f,5.5f,1f,4f,2.5f,5.5f});
        boxRot(p, 10f, 7.75f, 2f, 7.5f, 8.65f, 2.9f, 8.5f, 63, new float[]{4f,4f,4.9f,4.9f,5.9f,4f,6.8f,4.9f,4.9f,4f,5.9f,4.9f,6.8f,4f,7.8f,4.9f,4.5f,4f,5.4f,5f,5f,4f,5.9f,5f}, 8.1f, 2.85f, 8f, 3, 22.5f);
        box(p, 10f, 8.45f, 1f, 7.55f, 9.25f, 2.2f, 8.45f, 63, new float[]{4f,4f,4.8f,5.2f,5.7f,4f,6.5f,5.2f,4.8f,4f,5.7f,5.2f,6.5f,4f,7.4f,5.2f,4.5f,4f,5.3f,4.9f,5f,4f,5.8f,4.9f});
        boxRot(p, 10f, 8f, 0.35f, 7.5f, 8.9f, 1.25f, 8.5f, 63, new float[]{4f,4f,4.9f,4.9f,5.9f,4f,6.8f,4.9f,4.9f,4f,5.9f,4.9f,6.8f,4f,7.8f,4.9f,4.5f,4f,5.4f,5f,5f,4f,5.9f,5f}, 8.75f, 1.05f, 8f, 3, -22.5f);
        box(p, 10f, 7f, 0.25f, 7.55f, 8.5f, 0.95f, 8.45f, 63, new float[]{4f,4f,5.5f,4.7f,6.4f,4f,7.9f,4.7f,5.5f,4f,6.4f,4.7f,4.799f,4f,5.699f,4.7f,4.5f,4f,6f,4.9f,5f,4f,6.5f,4.9f});
        boxRot(p, 10f, 6.3f, 0.5f, 7.6f, 7.2f, 1.45f, 8.4f, 63, new float[]{4f,4f,4.9f,4.95f,5.7f,4f,6.6f,4.95f,4.9f,4f,5.7f,4.95f,6.6f,4f,7.4f,4.95f,4.5f,4f,5.4f,4.8f,5f,4f,5.9f,4.8f}, 7f, 0.75f, 8f, 3, 22.5f);
        box(p, 10f, 6.05f, 1.25f, 7.65f, 6.75f, 2.2f, 8.35f, 63, new float[]{4f,4f,4.7f,4.95f,5.4f,4f,6.1f,4.95f,4.7f,4f,5.4f,4.95f,6.1f,4f,6.8f,4.95f,4.5f,4f,5.2f,4.7f,5f,4f,5.7f,4.7f});
        boxRot(p, 10f, 6.2f, 1.95f, 7.7f, 6.85f, 2.65f, 8.3f, 63, new float[]{8f,4f,8.65f,4.7f,9.25f,4f,9.9f,4.7f,8.65f,4f,9.25f,4.7f,9.9f,4f,10.5f,4.7f,8.5f,4f,9.15f,4.6f,9f,4f,9.65f,4.6f}, 6.35f, 2.15f, 8f, 3, -22.5f);
        boxRot(p, 10f, 6.55f, 2.35f, 7.75f, 7.05f, 2.85f, 8.25f, 63, new float[]{8f,4f,8.5f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,9f,4.5f,9.5f,4f,10f,4.5f,8.5f,4f,9f,4.5f,9f,4f,9.5f,4.5f}, 6.7f, 2.55f, 8f, 3, -45f);
        List<Quad> d = new ArrayList<>();
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 0, false);
    }

    private static Rig build_arm_2() {
        List<Quad> p = new ArrayList<>();
        box(p, 10f, 6f, 5.75f, 6f, 10f, 8f, 10f, 47, new float[]{8f,0f,12f,2.25f,8f,0f,12f,2.25f,8f,0f,12f,2.25f,8f,0f,12f,2.25f,8f,0f,12f,4f});
        box(p, 10f, 5.75f, 7f, 5.75f, 10.25f, 7.5f, 10.25f, 63, new float[]{12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,4f,12f,0f,16f,4f});
        box(p, 10f, 5.75f, 6f, 5.75f, 10.25f, 6.5f, 10.25f, 63, new float[]{12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,4f,12f,0f,16f,4f});
        box(p, 10f, 10.25f, 6.75f, 7.25f, 10.5f, 7.75f, 8.75f, 63, new float[]{8f,4f,8.25f,5f,9.75f,4f,10f,5f,8.25f,4f,9.75f,5f,10f,4f,11.5f,5f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(p, 10f, 6.5f, 5f, 6.5f, 9.5f, 5.75f, 9.5f, 63, new float[]{0f,4f,3f,4.75f,0.995f,4f,3.995f,4.75f,0.998f,4f,3.998f,4.75f,0.992f,4f,3.992f,4.75f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 10f, 6.75f, 4f, 6.75f, 9.25f, 5f, 9.25f, 63, new float[]{0f,0f,2.5f,1f,0.497f,0f,2.997f,1f,0.999f,0f,3.499f,1f,1.496f,0f,3.996f,1f,0.5f,0f,3f,2.5f,1f,0f,3.5f,2.5f});
        box(p, 10f, 6.5f, 3.25f, 6.5f, 9.5f, 4f, 9.5f, 63, new float[]{0f,4f,3f,4.75f,0.995f,4f,3.995f,4.75f,0.998f,4f,3.998f,4.75f,0.992f,4f,3.992f,4.75f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 10f, 7.25f, 2.75f, 7.25f, 8.75f, 3.25f, 8.75f, 63, new float[]{0f,4f,1.5f,4.5f,0.499f,4f,1.999f,4.5f,1.5f,4f,3f,4.5f,1.999f,4f,3.499f,4.5f,0.5f,4f,2f,5.5f,1f,4f,2.5f,5.5f});
        boxRot(p, 10f, 7.75f, 2f, 7.5f, 8.65f, 2.9f, 8.5f, 63, new float[]{4f,4f,4.9f,4.9f,5.9f,4f,6.8f,4.9f,4.9f,4f,5.9f,4.9f,6.8f,4f,7.8f,4.9f,4.5f,4f,5.4f,5f,5f,4f,5.9f,5f}, 8.1f, 2.85f, 8f, 3, 22.5f);
        box(p, 10f, 8.45f, 1f, 7.55f, 9.25f, 2.2f, 8.45f, 63, new float[]{4f,4f,4.8f,5.2f,5.7f,4f,6.5f,5.2f,4.8f,4f,5.7f,5.2f,6.5f,4f,7.4f,5.2f,4.5f,4f,5.3f,4.9f,5f,4f,5.8f,4.9f});
        boxRot(p, 10f, 8f, 0.35f, 7.5f, 8.9f, 1.25f, 8.5f, 63, new float[]{4f,4f,4.9f,4.9f,5.9f,4f,6.8f,4.9f,4.9f,4f,5.9f,4.9f,6.8f,4f,7.8f,4.9f,4.5f,4f,5.4f,5f,5f,4f,5.9f,5f}, 8.75f, 1.05f, 8f, 3, -22.5f);
        box(p, 10f, 7f, 0.25f, 7.55f, 8.5f, 0.95f, 8.45f, 63, new float[]{4f,4f,5.5f,4.7f,6.4f,4f,7.9f,4.7f,5.5f,4f,6.4f,4.7f,4.799f,4f,5.699f,4.7f,4.5f,4f,6f,4.9f,5f,4f,6.5f,4.9f});
        boxRot(p, 10f, 6.3f, 0.5f, 7.6f, 7.2f, 1.45f, 8.4f, 63, new float[]{4f,4f,4.9f,4.95f,5.7f,4f,6.6f,4.95f,4.9f,4f,5.7f,4.95f,6.6f,4f,7.4f,4.95f,4.5f,4f,5.4f,4.8f,5f,4f,5.9f,4.8f}, 7f, 0.75f, 8f, 3, 22.5f);
        box(p, 10f, 6.05f, 1.25f, 7.65f, 6.75f, 2.2f, 8.35f, 63, new float[]{4f,4f,4.7f,4.95f,5.4f,4f,6.1f,4.95f,4.7f,4f,5.4f,4.95f,6.1f,4f,6.8f,4.95f,4.5f,4f,5.2f,4.7f,5f,4f,5.7f,4.7f});
        boxRot(p, 10f, 6.2f, 1.95f, 7.7f, 6.85f, 2.65f, 8.3f, 63, new float[]{8f,4f,8.65f,4.7f,9.25f,4f,9.9f,4.7f,8.65f,4f,9.25f,4.7f,9.9f,4f,10.5f,4.7f,8.5f,4f,9.15f,4.6f,9f,4f,9.65f,4.6f}, 6.35f, 2.15f, 8f, 3, -22.5f);
        boxRot(p, 10f, 6.55f, 2.35f, 7.75f, 7.05f, 2.85f, 8.25f, 63, new float[]{8f,4f,8.5f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,9f,4.5f,9.5f,4f,10f,4.5f,8.5f,4f,9f,4.5f,9f,4f,9.5f,4.5f}, 6.7f, 2.55f, 8f, 3, -45f);
        List<Quad> d = new ArrayList<>();
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 0, false);
    }

    private static Rig build_arm_3() {
        List<Quad> p = new ArrayList<>();
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 6f, 2.75f, 6f, 10f, 4f, 10f, 47, new float[]{8f,0f,12f,1.25f,8f,0f,12f,1.25f,8f,0f,12f,1.25f,8f,0f,12f,1.25f,8f,0f,12f,4f});
        box(d, 6f, 5.75f, 3f, 5.75f, 10.25f, 3.5f, 10.25f, 63, new float[]{12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,0.5f,12f,0f,16f,4f,12f,0f,16f,4f});
        box(d, 6f, 10.25f, 2.75f, 7.25f, 10.5f, 3.75f, 8.75f, 63, new float[]{8f,4f,8.25f,5f,9.75f,4f,10f,5f,8.25f,4f,9.75f,5f,10f,4f,11.5f,5f,8.5f,4f,8.75f,5.5f,9f,4f,9.25f,5.5f});
        box(d, 6f, 6.5f, 2f, 6.5f, 9.5f, 2.75f, 9.5f, 63, new float[]{0f,4f,3f,4.75f,0.995f,4f,3.995f,4.75f,0.998f,4f,3.998f,4.75f,0.992f,4f,3.992f,4.75f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(d, 6f, 7.25f, 1.5f, 7.25f, 8.75f, 2f, 8.75f, 63, new float[]{0f,4f,1.5f,4.5f,0.499f,4f,1.999f,4.5f,1.5f,4f,3f,4.5f,1.999f,4f,3.499f,4.5f,0.5f,4f,2f,5.5f,1f,4f,2.5f,5.5f});
        boxRot(d, 6f, 7.75f, 0.75f, 7.5f, 8.65f, 1.65f, 8.5f, 63, new float[]{4f,4f,4.9f,4.9f,5.9f,4f,6.8f,4.9f,4.9f,4f,5.9f,4.9f,6.8f,4f,7.8f,4.9f,4.5f,4f,5.4f,5f,5f,4f,5.9f,5f}, 8.1f, 1.6f, 8f, 3, 22.5f);
        box(d, 6f, 8.45f, -0.25f, 7.55f, 9.25f, 0.95f, 8.45f, 63, new float[]{4f,4f,4.8f,5.2f,5.7f,4f,6.5f,5.2f,4.8f,4f,5.7f,5.2f,6.5f,4f,7.4f,5.2f,4.5f,4f,5.3f,4.9f,5f,4f,5.8f,4.9f});
        boxRot(d, 6f, 8f, -0.9f, 7.5f, 8.9f, 0f, 8.5f, 63, new float[]{4f,4f,4.9f,4.9f,5.9f,4f,6.8f,4.9f,4.9f,4f,5.9f,4.9f,6.8f,4f,7.8f,4.9f,4.5f,4f,5.4f,5f,5f,4f,5.9f,5f}, 8.75f, -0.2f, 8f, 3, -22.5f);
        box(d, 6f, 7f, -1f, 7.55f, 8.5f, -0.3f, 8.45f, 63, new float[]{4f,4f,5.5f,4.7f,6.4f,4f,7.9f,4.7f,5.5f,4f,6.4f,4.7f,4.799f,4f,5.699f,4.7f,4.5f,4f,6f,4.9f,5f,4f,6.5f,4.9f});
        boxRot(d, 6f, 6.3f, -0.75f, 7.6f, 7.2f, 0.2f, 8.4f, 63, new float[]{4f,4f,4.9f,4.95f,5.7f,4f,6.6f,4.95f,4.9f,4f,5.7f,4.95f,6.6f,4f,7.4f,4.95f,4.5f,4f,5.4f,4.8f,5f,4f,5.9f,4.8f}, 7f, -0.5f, 8f, 3, 22.5f);
        box(d, 6f, 6.05f, 0f, 7.65f, 6.75f, 0.95f, 8.35f, 63, new float[]{4f,4f,4.7f,4.95f,5.4f,4f,6.1f,4.95f,4.7f,4f,5.4f,4.95f,6.1f,4f,6.8f,4.95f,4.5f,4f,5.2f,4.7f,5f,4f,5.7f,4.7f});
        boxRot(d, 6f, 6.2f, 0.7f, 7.7f, 6.85f, 1.4f, 8.3f, 63, new float[]{8f,4f,8.65f,4.7f,9.25f,4f,9.9f,4.7f,8.65f,4f,9.25f,4.7f,9.9f,4f,10.5f,4.7f,8.5f,4f,9.15f,4.6f,9f,4f,9.65f,4.6f}, 6.35f, 0.9f, 8f, 3, -22.5f);
        boxRot(d, 6f, 6.55f, 1.1f, 7.75f, 7.05f, 1.6f, 8.25f, 63, new float[]{8f,4f,8.5f,4.5f,9f,4f,9.5f,4.5f,8.5f,4f,9f,4.5f,9.5f,4f,10f,4.5f,8.5f,4f,9f,4.5f,9f,4f,9.5f,4.5f}, 6.7f, 1.3f, 8f, 3, -45f);
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 0, true);
    }

    private static Rig build_arm_4() {
        List<Quad> p = new ArrayList<>();
        box(p, 10f, 6.05f, 9f, 6.25f, 6.5f, 11.95f, 9.75f, 63, new float[]{4f,4f,4.45f,6.95f,4.399f,4f,4.849f,6.95f,4.45f,4f,7.95f,6.95f,4.392f,4f,7.892f,6.95f,4.5f,4f,4.95f,7.5f,5f,4f,5.45f,7.5f});
        box(p, 10f, 6.5f, 9.25f, 6.5f, 6.75f, 11.75f, 9.5f, 63, new float[]{0f,4f,0.25f,6.5f,3.25f,4f,3.5f,6.5f,0.25f,4f,3.25f,6.5f,0.497f,4f,3.497f,6.5f,0.5f,4f,0.75f,7f,1f,4f,1.25f,7f});
        box(p, 10f, 6.75f, 9.25f, 6.25f, 9.75f, 11.75f, 9.75f, 63, new float[]{4f,0f,7f,2.5f,4.494f,0f,7.494f,2.5f,4.495f,0f,7.995f,2.5f,4.482f,0f,7.982f,2.5f,4.5f,0f,7.5f,3.5f,5f,0f,8f,3.5f});
        box(p, 10f, 6.5f, 11.75f, 6.5f, 9.5f, 12f, 9.5f, 63, new float[]{8f,0f,11f,0.25f,8.995f,0f,11.995f,0.25f,8.998f,0f,11.998f,0.25f,8.992f,0f,11.992f,0.25f,8.5f,0f,11.5f,3f,9f,0f,12f,3f});
        box(p, 10f, 9.75f, 10f, 7.5f, 10f, 11f, 8.5f, 63, new float[]{8f,4f,8.25f,5f,9.25f,4f,9.5f,5f,8.25f,4f,9.25f,5f,9.5f,4f,10.5f,5f,8.5f,4f,8.75f,5f,9f,4f,9.25f,5f});
        box(p, 10f, 6.5f, 8.75f, 6.5f, 9.5f, 9.25f, 9.5f, 63, new float[]{0f,4f,3f,4.5f,0.995f,4f,3.995f,4.5f,0.998f,4f,3.998f,4.5f,0.992f,4f,3.992f,4.5f,0.5f,4f,3.5f,7f,1f,4f,4f,7f});
        box(p, 10f, 6.5f, 7f, 6.5f, 9.5f, 8.75f, 9.5f, 63, new float[]{0f,0f,3f,1.75f,0.995f,0f,3.995f,1.75f,0.998f,0f,3.998f,1.75f,0.992f,0f,3.992f,1.75f,0.5f,0f,3.5f,3f,1f,0f,4f,3f});
        box(p, 10f, 6.75f, 6.5f, 6.75f, 9.25f, 7f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(p, 10f, 6.75f, 5.5f, 7.25f, 7.25f, 6.5f, 8.75f, 63, new float[]{4f,4f,4.5f,5f,6f,4f,6.5f,5f,4.5f,4f,6f,5f,6.5f,4f,8f,5f,4.5f,4f,5f,5.5f,5f,4f,5.5f,5.5f});
        box(p, 10f, 8.75f, 5.5f, 7.25f, 9.25f, 6.5f, 8.75f, 63, new float[]{4f,4f,4.5f,5f,6f,4f,6.5f,5f,4.5f,4f,6f,5f,6.5f,4f,8f,5f,4.5f,4f,5f,5.5f,5f,4f,5.5f,5.5f});
        box(p, 10f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f, 63, new float[]{8f,4f,11f,4.5f,8.497f,4f,11.497f,4.5f,11f,4f,11.5f,4.5f,10.999f,4f,11.499f,4.5f,8.5f,4f,11.5f,4.5f,9f,4f,12f,4.5f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7.25f, 5.5f, 7.25f, 8.75f, 6.5f, 8.75f, 63, new float[]{4f,4f,5.5f,5f,4.499f,4f,5.999f,5f,5.5f,4f,7f,5f,5.999f,4f,7.499f,5f,4.5f,4f,6f,5.5f,5f,4f,6.5f,5.5f});
        box(d, 6f, 6.75f, 5f, 6.75f, 9.25f, 5.5f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 6.75f, 2.75f, 6.75f, 9.25f, 5f, 9.25f, 63, new float[]{0f,0f,2.5f,2.25f,0.497f,0f,2.997f,2.25f,0.999f,0f,3.499f,2.25f,1.496f,0f,3.996f,2.25f,0.5f,0f,3f,2.5f,1f,0f,3.5f,2.5f});
        box(d, 6f, 7f, 2.25f, 7f, 9f, 2.75f, 9f, 63, new float[]{4f,0f,6f,0.5f,5.999f,0f,7.999f,0.5f,6f,0f,8f,0.5f,5.998f,0f,7.998f,0.5f,4.5f,0f,6.5f,2f,5f,0f,7f,2f});
        box(d, 6f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 7.75f, 1.75f, 6.5f, 8.25f, 2.25f, 6.75f, 63, new float[]{8f,4f,8.5f,4.5f,8.75f,4f,9.25f,4.5f,8.5f,4f,8.75f,4.5f,9.25f,4f,9.5f,4.5f,8.5f,4f,9f,4.25f,9f,4f,9.5f,4.25f});
        box(d, 6f, 7.75f, 1.75f, 9.25f, 8.25f, 2.25f, 9.5f, 63, new float[]{8f,4f,8.5f,4.5f,8.75f,4f,9.25f,4.5f,8.5f,4f,8.75f,4.5f,9.25f,4f,9.5f,4.5f,8.5f,4f,9f,4.25f,9f,4f,9.5f,4.25f});
        box(d, 6f, 6.75f, 0.5f, 6.75f, 9f, 1.75f, 9.25f, 63, new float[]{8f,0f,10.25f,1.25f,9.248f,0f,11.498f,1.25f,8.749f,0f,11.249f,1.25f,8.996f,0f,11.496f,1.25f,8.5f,0f,10.75f,2.5f,9f,0f,11.25f,2.5f});
        box(d, 6f, 7f, 0f, 7f, 8.75f, 0.5f, 9f, 63, new float[]{4f,0f,5.75f,0.5f,5.499f,0f,7.249f,0.5f,5.75f,0f,7.75f,0.5f,5.498f,0f,7.498f,0.5f,4.5f,0f,6.25f,2f,5f,0f,6.75f,2f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{4f,0f,5.25f,0.75f,6f,0f,7.25f,0.75f,5.25f,0f,6f,0.75f,7.25f,0f,8f,0.75f,4.5f,0f,5.75f,0.75f,5f,0f,6.25f,0.75f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 1, true);
    }

    private static Rig build_arm_5() {
        List<Quad> p = new ArrayList<>();
        box(p, 10f, 6.75f, 6.5f, 6.75f, 9.25f, 7f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(p, 10f, 6.75f, 5.5f, 7.25f, 7.25f, 6.5f, 8.75f, 63, new float[]{4f,4f,4.5f,5f,6f,4f,6.5f,5f,4.5f,4f,6f,5f,6.5f,4f,8f,5f,4.5f,4f,5f,5.5f,5f,4f,5.5f,5.5f});
        box(p, 10f, 8.75f, 5.5f, 7.25f, 9.25f, 6.5f, 8.75f, 63, new float[]{4f,4f,4.5f,5f,6f,4f,6.5f,5f,4.5f,4f,6f,5f,6.5f,4f,8f,5f,4.5f,4f,5f,5.5f,5f,4f,5.5f,5.5f});
        box(p, 10f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f, 63, new float[]{8f,4f,11f,4.5f,8.497f,4f,11.497f,4.5f,11f,4f,11.5f,4.5f,10.999f,4f,11.499f,4.5f,8.5f,4f,11.5f,4.5f,9f,4f,12f,4.5f});
        box(p, 10f, 6f, 7f, 6f, 10f, 8f, 10f, 47, new float[]{12f,4f,16f,5f,12f,4f,16f,5f,12f,4f,16f,5f,12f,4f,16f,5f,12f,4f,16f,8f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7.25f, 5.5f, 7.25f, 8.75f, 6.5f, 8.75f, 63, new float[]{4f,4f,5.5f,5f,4.499f,4f,5.999f,5f,5.5f,4f,7f,5f,5.999f,4f,7.499f,5f,4.5f,4f,6f,5.5f,5f,4f,6.5f,5.5f});
        box(d, 6f, 6.75f, 5f, 6.75f, 9.25f, 5.5f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 6.75f, 2.75f, 6.75f, 9.25f, 5f, 9.25f, 63, new float[]{0f,0f,2.5f,2.25f,0.497f,0f,2.997f,2.25f,0.999f,0f,3.499f,2.25f,1.496f,0f,3.996f,2.25f,0.5f,0f,3f,2.5f,1f,0f,3.5f,2.5f});
        box(d, 6f, 7f, 2.25f, 7f, 9f, 2.75f, 9f, 63, new float[]{4f,0f,6f,0.5f,5.999f,0f,7.999f,0.5f,6f,0f,8f,0.5f,5.998f,0f,7.998f,0.5f,4.5f,0f,6.5f,2f,5f,0f,7f,2f});
        box(d, 6f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 7.75f, 1.75f, 6.5f, 8.25f, 2.25f, 6.75f, 63, new float[]{8f,4f,8.5f,4.5f,8.75f,4f,9.25f,4.5f,8.5f,4f,8.75f,4.5f,9.25f,4f,9.5f,4.5f,8.5f,4f,9f,4.25f,9f,4f,9.5f,4.25f});
        box(d, 6f, 7.75f, 1.75f, 9.25f, 8.25f, 2.25f, 9.5f, 63, new float[]{8f,4f,8.5f,4.5f,8.75f,4f,9.25f,4.5f,8.5f,4f,8.75f,4.5f,9.25f,4f,9.5f,4.5f,8.5f,4f,9f,4.25f,9f,4f,9.5f,4.25f});
        box(d, 6f, 6.75f, 0.5f, 6.75f, 9f, 1.75f, 9.25f, 63, new float[]{8f,0f,10.25f,1.25f,9.248f,0f,11.498f,1.25f,8.749f,0f,11.249f,1.25f,8.996f,0f,11.496f,1.25f,8.5f,0f,10.75f,2.5f,9f,0f,11.25f,2.5f});
        box(d, 6f, 7f, 0f, 7f, 8.75f, 0.5f, 9f, 63, new float[]{4f,0f,5.75f,0.5f,5.499f,0f,7.249f,0.5f,5.75f,0f,7.75f,0.5f,5.498f,0f,7.498f,0.5f,4.5f,0f,6.25f,2f,5f,0f,6.75f,2f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{4f,0f,5.25f,0.75f,6f,0f,7.25f,0.75f,5.25f,0f,6f,0.75f,7.25f,0f,8f,0.75f,4.5f,0f,5.75f,0.75f,5f,0f,6.25f,0.75f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 1, true);
    }

    private static Rig build_arm_6() {
        List<Quad> p = new ArrayList<>();
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f, 63, new float[]{0f,4f,2.5f,4.5f,0.497f,4f,2.997f,4.5f,0.999f,4f,3.499f,4.5f,1.496f,4f,3.996f,4.5f,0.5f,4f,3f,6.5f,1f,4f,3.5f,6.5f});
        box(d, 6f, 7.75f, 1.75f, 6.5f, 8.25f, 2.25f, 6.75f, 63, new float[]{8f,4f,8.5f,4.5f,8.75f,4f,9.25f,4.5f,8.5f,4f,8.75f,4.5f,9.25f,4f,9.5f,4.5f,8.5f,4f,9f,4.25f,9f,4f,9.5f,4.25f});
        box(d, 6f, 7.75f, 1.75f, 9.25f, 8.25f, 2.25f, 9.5f, 63, new float[]{8f,4f,8.5f,4.5f,8.75f,4f,9.25f,4.5f,8.5f,4f,8.75f,4.5f,9.25f,4f,9.5f,4.5f,8.5f,4f,9f,4.25f,9f,4f,9.5f,4.25f});
        box(d, 6f, 6.75f, 0.5f, 6.75f, 9f, 1.75f, 9.25f, 63, new float[]{8f,0f,10.25f,1.25f,9.248f,0f,11.498f,1.25f,8.749f,0f,11.249f,1.25f,8.996f,0f,11.496f,1.25f,8.5f,0f,10.75f,2.5f,9f,0f,11.25f,2.5f});
        box(d, 6f, 7f, 0f, 7f, 8.75f, 0.5f, 9f, 63, new float[]{4f,0f,5.75f,0.5f,5.499f,0f,7.249f,0.5f,5.75f,0f,7.75f,0.5f,5.498f,0f,7.498f,0.5f,4.5f,0f,6.25f,2f,5f,0f,6.75f,2f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{4f,0f,5.25f,0.75f,6f,0f,7.25f,0.75f,5.25f,0f,6f,0.75f,7.25f,0f,8f,0.75f,4.5f,0f,5.75f,0.75f,5f,0f,6.25f,0.75f});
        box(d, 6f, 6f, 2.25f, 6f, 10f, 3f, 10f, 47, new float[]{12f,4f,16f,4.75f,12f,4f,16f,4.75f,12f,4f,16f,4.75f,12f,4f,16f,4.75f,12f,4f,16f,8f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 1, true);
    }

    private static Rig build_arm_7() {
        List<Quad> p = new ArrayList<>();
        box(p, 10f, 6.05f, 9.5f, 6.75f, 6.5f, 11.75f, 9.25f, 63, new float[]{0f,0f,0.25f,1.125f,0f,0f,0.25f,1.125f,0.25f,0f,1.5f,1.125f,0.25f,0f,1.5f,1.125f,1.5f,0f,1.75f,1.25f,1.5f,0f,1.75f,1.25f});
        box(p, 10f, 6.5f, 9.5f, 6.75f, 9f, 11.5f, 9.25f, 63, new float[]{1.75f,0f,3f,1f,1.75f,0f,3f,1f,1.75f,0f,3f,1f,1.75f,0f,3f,1f,3f,0f,4.25f,1.25f,3f,0f,4.25f,1.25f});
        box(p, 10f, 6.75f, 11.5f, 7f, 9f, 11.75f, 9f, 63, new float[]{4.25f,0f,5.375f,0.125f,4.25f,0f,5.375f,0.125f,5.375f,0f,6.375f,0.125f,5.375f,0f,6.375f,0.125f,6.375f,0f,7.5f,1f,6.375f,0f,7.5f,1f});
        box(p, 10f, 9f, 10.25f, 7.75f, 9.25f, 10.75f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(p, 10f, 7f, 8.75f, 7f, 8.75f, 9.5f, 9f, 63, new float[]{7.875f,0f,8.75f,0.375f,7.875f,0f,8.75f,0.375f,8.75f,0f,9.75f,0.375f,8.75f,0f,9.75f,0.375f,9.75f,0f,10.625f,1f,9.75f,0f,10.625f,1f});
        box(p, 10f, 7.25f, 6.5f, 7.25f, 8.75f, 8.75f, 8.75f, 63, new float[]{10.625f,0f,11.375f,1.125f,10.625f,0f,11.375f,1.125f,10.625f,0f,11.375f,1.125f,10.625f,0f,11.375f,1.125f,11.375f,0f,12.125f,0.75f,11.375f,0f,12.125f,0.75f});
        box(p, 10f, 7f, 7f, 6.75f, 9f, 8.75f, 7.25f, 63, new float[]{12.125f,0f,13.125f,0.875f,12.125f,0f,13.125f,0.875f,13.125f,0f,13.375f,0.875f,13.125f,0f,13.375f,0.875f,13.375f,0f,14.375f,0.25f,13.375f,0f,14.375f,0.25f});
        box(p, 10f, 8.75f, 8.25f, 7.75f, 9.5f, 8.75f, 8.25f, 63, new float[]{14.375f,0f,14.75f,0.25f,14.375f,0f,14.75f,0.25f,14.75f,0f,15f,0.25f,14.75f,0f,15f,0.25f,14.375f,0f,14.75f,0.25f,14.375f,0f,14.75f,0.25f});
        box(p, 10f, 9f, 6.75f, 7.5f, 9.75f, 8.25f, 8.5f, 63, new float[]{15f,0f,15.375f,0.75f,15f,0f,15.375f,0.75f,15.375f,0f,15.875f,0.75f,15.375f,0f,15.875f,0.75f,0f,1.25f,0.375f,1.75f,0f,1.25f,0.375f,1.75f});
        box(p, 10f, 9.25f, 6.25f, 7.75f, 9.5f, 6.75f, 8.25f, 63, new float[]{0.375f,1.25f,0.5f,1.5f,0.375f,1.25f,0.5f,1.5f,0.5f,1.25f,0.75f,1.5f,0.5f,1.25f,0.75f,1.5f,0.375f,1.25f,0.5f,1.5f,0.375f,1.25f,0.5f,1.5f});
        box(p, 10f, 6.75f, 5.5f, 7.25f, 7.25f, 6.75f, 8.75f, 63, new float[]{0.75f,1.25f,1f,1.875f,0.75f,1.25f,1f,1.875f,1f,1.25f,1.75f,1.875f,1f,1.25f,1.75f,1.875f,1.75f,1.25f,2f,2f,1.75f,1.25f,2f,2f});
        box(p, 10f, 8.75f, 5.5f, 7.25f, 9.25f, 6.75f, 8.75f, 63, new float[]{0.75f,1.25f,1f,1.875f,0.75f,1.25f,1f,1.875f,1f,1.25f,1.75f,1.875f,1f,1.25f,1.75f,1.875f,1.75f,1.25f,2f,2f,1.75f,1.25f,2f,2f});
        box(p, 10f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f, 63, new float[]{2f,1.25f,3.5f,1.5f,2f,1.25f,3.5f,1.5f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,2f,1.25f,3.5f,1.5f,2f,1.25f,3.5f,1.5f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7.25f, 5.25f, 7.25f, 8.75f, 6.5f, 8.75f, 63, new float[]{10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10.75f,1.25f,11.5f,2f,10.75f,1.25f,11.5f,2f});
        box(d, 6f, 7.25f, 5.25f, 8.75f, 8.75f, 6.25f, 9.25f, 63, new float[]{11.5f,1.25f,12.25f,1.75f,11.5f,1.25f,12.25f,1.75f,12.25f,1.25f,12.5f,1.75f,12.25f,1.25f,12.5f,1.75f,12.5f,1.25f,13.25f,1.5f,12.5f,1.25f,13.25f,1.5f});
        box(d, 6f, 7f, 4.75f, 7f, 9f, 5.25f, 9f, 63, new float[]{13.375f,0f,14.375f,0.25f,13.375f,0f,14.375f,0.25f,13.375f,0f,14.375f,0.25f,13.375f,0f,14.375f,0.25f,13.25f,1.25f,14.25f,2.25f,13.25f,1.25f,14.25f,2.25f});
        box(d, 6f, 7.5f, 2.5f, 7f, 8.5f, 4.75f, 7.75f, 63, new float[]{14.25f,1.25f,14.75f,2.375f,14.25f,1.25f,14.75f,2.375f,14.75f,1.25f,15.125f,2.375f,14.75f,1.25f,15.125f,2.375f,15.125f,1.25f,15.625f,1.625f,15.125f,1.25f,15.625f,1.625f});
        box(d, 6f, 7.5f, 2.5f, 8.25f, 8.5f, 4.75f, 9f, 63, new float[]{0f,3.25f,0.5f,4.375f,0f,3.25f,0.5f,4.375f,0.5f,3.25f,0.875f,4.375f,0.5f,3.25f,0.875f,4.375f,0.875f,3.25f,1.375f,3.625f,0.875f,3.25f,1.375f,3.625f});
        box(d, 6f, 7f, 1.75f, 7f, 9f, 2.5f, 9f, 63, new float[]{1.375f,3.25f,2.375f,3.625f,1.375f,3.25f,2.375f,3.625f,1.375f,3.25f,2.375f,3.625f,1.375f,3.25f,2.375f,3.625f,2.375f,3.25f,3.375f,4.25f,2.375f,3.25f,3.375f,4.25f});
        box(d, 6f, 6.75f, 2f, 7.75f, 7f, 2.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 9f, 2f, 7.75f, 9.25f, 2.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{3.375f,3.25f,4.375f,3.75f,3.375f,3.25f,4.375f,3.75f,4.375f,3.25f,5.625f,3.75f,4.375f,3.25f,5.625f,3.75f,5.625f,3.25f,6.625f,4.5f,5.625f,3.25f,6.625f,4.5f});
        box(d, 6f, 7.25f, 0.5f, 6.75f, 9.25f, 0.75f, 9f, 63, new float[]{6.625f,3.25f,7.625f,3.375f,6.625f,3.25f,7.625f,3.375f,7.625f,3.25f,8.75f,3.375f,7.625f,3.25f,8.75f,3.375f,8.75f,3.25f,9.75f,4.375f,8.75f,3.25f,9.75f,4.375f});
        box(d, 6f, 7f, 0f, 7f, 9.25f, 0.5f, 9f, 63, new float[]{9.75f,3.25f,10.875f,3.5f,9.75f,3.25f,10.875f,3.5f,10.875f,3.25f,11.875f,3.5f,10.875f,3.25f,11.875f,3.5f,11.875f,3.25f,13f,4.25f,11.875f,3.25f,13f,4.25f});
        box(d, 6f, 6.75f, 0.5f, 7.25f, 7.25f, 1.75f, 8.75f, 63, new float[]{13f,3.25f,13.25f,3.875f,13f,3.25f,13.25f,3.875f,13.25f,3.25f,14f,3.875f,13.25f,3.25f,14f,3.875f,14f,3.25f,14.25f,4f,14f,3.25f,14.25f,4f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{14.25f,3.25f,14.875f,3.625f,14.25f,3.25f,14.875f,3.625f,14.875f,3.25f,15.25f,3.625f,14.875f,3.25f,15.25f,3.625f,14.25f,3.25f,14.875f,3.625f,14.25f,3.25f,14.875f,3.625f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 2, true);
    }

    private static Rig build_arm_8() {
        List<Quad> p = new ArrayList<>();
        box(p, 10f, 6.75f, 5.5f, 7.25f, 7.25f, 6.75f, 8.75f, 63, new float[]{0.75f,1.25f,1f,1.875f,0.75f,1.25f,1f,1.875f,1f,1.25f,1.75f,1.875f,1f,1.25f,1.75f,1.875f,1.75f,1.25f,2f,2f,1.75f,1.25f,2f,2f});
        box(p, 10f, 8.75f, 5.5f, 7.25f, 9.25f, 6.75f, 8.75f, 63, new float[]{0.75f,1.25f,1f,1.875f,0.75f,1.25f,1f,1.875f,1f,1.25f,1.75f,1.875f,1f,1.25f,1.75f,1.875f,1.75f,1.25f,2f,2f,1.75f,1.25f,2f,2f});
        box(p, 10f, 6.5f, 5.75f, 7.75f, 9.5f, 6.25f, 8.25f, 63, new float[]{2f,1.25f,3.5f,1.5f,2f,1.25f,3.5f,1.5f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,2f,1.25f,3.5f,1.5f,2f,1.25f,3.5f,1.5f});
        box(p, 10f, 6f, 6.75f, 6f, 10f, 8f, 10f, 47, new float[]{3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,5.5f,1.25f,7.5f,3.25f});
        box(p, 10f, 5.75f, 7f, 7.25f, 6f, 7.75f, 8.75f, 63, new float[]{7.5f,1.25f,7.625f,1.625f,7.5f,1.25f,7.625f,1.625f,7.625f,1.25f,8.375f,1.625f,7.625f,1.25f,8.375f,1.625f,8.375f,1.25f,8.5f,2f,8.375f,1.25f,8.5f,2f});
        box(p, 10f, 7.25f, 6.5f, 7.25f, 8.75f, 6.75f, 8.75f, 63, new float[]{8.5f,1.25f,9.25f,1.375f,8.5f,1.25f,9.25f,1.375f,8.5f,1.25f,9.25f,1.375f,8.5f,1.25f,9.25f,1.375f,9.25f,1.25f,10f,2f,9.25f,1.25f,10f,2f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7.25f, 5.25f, 7.25f, 8.75f, 6.5f, 8.75f, 63, new float[]{10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10f,1.25f,10.75f,1.875f,10.75f,1.25f,11.5f,2f,10.75f,1.25f,11.5f,2f});
        box(d, 6f, 7.25f, 5.25f, 8.75f, 8.75f, 6.25f, 9.25f, 63, new float[]{11.5f,1.25f,12.25f,1.75f,11.5f,1.25f,12.25f,1.75f,12.25f,1.25f,12.5f,1.75f,12.25f,1.25f,12.5f,1.75f,12.5f,1.25f,13.25f,1.5f,12.5f,1.25f,13.25f,1.5f});
        box(d, 6f, 7f, 4.75f, 7f, 9f, 5.25f, 9f, 63, new float[]{13.375f,0f,14.375f,0.25f,13.375f,0f,14.375f,0.25f,13.375f,0f,14.375f,0.25f,13.375f,0f,14.375f,0.25f,13.25f,1.25f,14.25f,2.25f,13.25f,1.25f,14.25f,2.25f});
        box(d, 6f, 7.5f, 2.5f, 7f, 8.5f, 4.75f, 7.75f, 63, new float[]{14.25f,1.25f,14.75f,2.375f,14.25f,1.25f,14.75f,2.375f,14.75f,1.25f,15.125f,2.375f,14.75f,1.25f,15.125f,2.375f,15.125f,1.25f,15.625f,1.625f,15.125f,1.25f,15.625f,1.625f});
        box(d, 6f, 7.5f, 2.5f, 8.25f, 8.5f, 4.75f, 9f, 63, new float[]{0f,3.25f,0.5f,4.375f,0f,3.25f,0.5f,4.375f,0.5f,3.25f,0.875f,4.375f,0.5f,3.25f,0.875f,4.375f,0.875f,3.25f,1.375f,3.625f,0.875f,3.25f,1.375f,3.625f});
        box(d, 6f, 7f, 1.75f, 7f, 9f, 2.5f, 9f, 63, new float[]{1.375f,3.25f,2.375f,3.625f,1.375f,3.25f,2.375f,3.625f,1.375f,3.25f,2.375f,3.625f,1.375f,3.25f,2.375f,3.625f,2.375f,3.25f,3.375f,4.25f,2.375f,3.25f,3.375f,4.25f});
        box(d, 6f, 6.75f, 2f, 7.75f, 7f, 2.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 9f, 2f, 7.75f, 9.25f, 2.5f, 8.25f, 63, new float[]{7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f,7.625f,0f,7.875f,0.25f,7.625f,0f,7.875f,0.25f,7.5f,0f,7.625f,0.25f,7.5f,0f,7.625f,0.25f});
        box(d, 6f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{3.375f,3.25f,4.375f,3.75f,3.375f,3.25f,4.375f,3.75f,4.375f,3.25f,5.625f,3.75f,4.375f,3.25f,5.625f,3.75f,5.625f,3.25f,6.625f,4.5f,5.625f,3.25f,6.625f,4.5f});
        box(d, 6f, 7.25f, 0.5f, 6.75f, 9.25f, 0.75f, 9f, 63, new float[]{6.625f,3.25f,7.625f,3.375f,6.625f,3.25f,7.625f,3.375f,7.625f,3.25f,8.75f,3.375f,7.625f,3.25f,8.75f,3.375f,8.75f,3.25f,9.75f,4.375f,8.75f,3.25f,9.75f,4.375f});
        box(d, 6f, 7f, 0f, 7f, 9.25f, 0.5f, 9f, 63, new float[]{9.75f,3.25f,10.875f,3.5f,9.75f,3.25f,10.875f,3.5f,10.875f,3.25f,11.875f,3.5f,10.875f,3.25f,11.875f,3.5f,11.875f,3.25f,13f,4.25f,11.875f,3.25f,13f,4.25f});
        box(d, 6f, 6.75f, 0.5f, 7.25f, 7.25f, 1.75f, 8.75f, 63, new float[]{13f,3.25f,13.25f,3.875f,13f,3.25f,13.25f,3.875f,13.25f,3.25f,14f,3.875f,13.25f,3.25f,14f,3.875f,14f,3.25f,14.25f,4f,14f,3.25f,14.25f,4f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{14.25f,3.25f,14.875f,3.625f,14.25f,3.25f,14.875f,3.625f,14.875f,3.25f,15.25f,3.625f,14.875f,3.25f,15.25f,3.625f,14.25f,3.25f,14.875f,3.625f,14.25f,3.25f,14.875f,3.625f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 2, true);
    }

    private static Rig build_arm_9() {
        List<Quad> p = new ArrayList<>();
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 6f, 1.75f, 6f, 10f, 3f, 10f, 47, new float[]{3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,3.5f,1.25f,5.5f,1.875f,5.5f,1.25f,7.5f,3.25f});
        box(d, 6f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{3.375f,3.25f,4.375f,3.75f,3.375f,3.25f,4.375f,3.75f,4.375f,3.25f,5.625f,3.75f,4.375f,3.25f,5.625f,3.75f,5.625f,3.25f,6.625f,4.5f,5.625f,3.25f,6.625f,4.5f});
        box(d, 6f, 7.25f, 0.5f, 6.75f, 9.25f, 0.75f, 9f, 63, new float[]{6.625f,3.25f,7.625f,3.375f,6.625f,3.25f,7.625f,3.375f,7.625f,3.25f,8.75f,3.375f,7.625f,3.25f,8.75f,3.375f,8.75f,3.25f,9.75f,4.375f,8.75f,3.25f,9.75f,4.375f});
        box(d, 6f, 7f, 0f, 7f, 9.25f, 0.5f, 9f, 63, new float[]{9.75f,3.25f,10.875f,3.5f,9.75f,3.25f,10.875f,3.5f,10.875f,3.25f,11.875f,3.5f,10.875f,3.25f,11.875f,3.5f,11.875f,3.25f,13f,4.25f,11.875f,3.25f,13f,4.25f});
        box(d, 6f, 6.75f, 0.5f, 7.25f, 7.25f, 1.75f, 8.75f, 63, new float[]{13f,3.25f,13.25f,3.875f,13f,3.25f,13.25f,3.875f,13.25f,3.25f,14f,3.875f,13.25f,3.25f,14f,3.875f,14f,3.25f,14.25f,4f,14f,3.25f,14.25f,4f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{14.25f,3.25f,14.875f,3.625f,14.25f,3.25f,14.875f,3.625f,14.875f,3.25f,15.25f,3.625f,14.875f,3.25f,15.25f,3.625f,14.25f,3.25f,14.875f,3.625f,14.25f,3.25f,14.875f,3.625f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 2, true);
    }

    private static Rig build_arm_10() {
        List<Quad> p = new ArrayList<>();
        box(p, 10f, 6.05f, 9f, 6.25f, 6.5f, 11.95f, 9.75f, 63, new float[]{8f,0f,8.45f,2.95f,8.05f,0f,8.5f,2.95f,8f,0f,11.5f,2.95f,8f,0f,11.5f,2.95f,8f,0f,8.45f,3.5f,8f,0f,8.45f,3.5f});
        box(p, 10f, 6.5f, 9.25f, 6.5f, 6.75f, 11.75f, 9.5f, 63, new float[]{4f,4f,4.25f,6.5f,4.75f,4f,5f,6.5f,4f,4f,7f,6.5f,4.25f,4f,7.25f,6.5f,4f,4f,4.25f,7f,4f,4f,4.25f,7f});
        box(p, 10f, 6.75f, 9f, 6.25f, 10f, 11.75f, 9.75f, 63, new float[]{12f,0f,15.25f,2.75f,12f,0f,15.25f,2.75f,12f,0f,15.5f,2.75f,12f,0f,15.5f,2.75f,12f,0f,15.25f,3.5f,12f,0f,15.25f,3.5f});
        box(p, 10f, 6.5f, 11.75f, 6.5f, 9.75f, 12f, 9.5f, 63, new float[]{0f,0f,3.25f,0.25f,0f,0f,3.25f,0.25f,0f,0f,3f,0.25f,0.25f,0f,3.25f,0.25f,0f,0f,3.25f,3f,0f,0f,3.25f,3f});
        box(p, 10f, 6.5f, 7f, 6.5f, 9.5f, 9f, 9.5f, 63, new float[]{0f,0f,3f,2f,0f,0f,3f,2f,0f,0f,3f,2f,0f,0f,3f,2f,0f,0f,3f,3f,0f,0f,3f,3f});
        box(p, 10f, 6.5f, 6.75f, 6.25f, 9.5f, 7f, 9.75f, 63, new float[]{4f,4f,7f,4.25f,4.5f,4f,7.5f,4.25f,4f,4f,7.5f,4.25f,4f,4f,7.5f,4.25f,4f,4f,7f,7.5f,4f,4f,7f,7.5f});
        box(p, 10f, 6.5f, 5.5f, 7.25f, 7f, 6.75f, 8.75f, 63, new float[]{4f,0f,4.5f,1.25f,4f,0f,4.5f,1.25f,4.5f,0f,6f,1.25f,4.5f,0f,6f,1.25f,4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f});
        box(p, 10f, 9f, 5.5f, 7.25f, 9.5f, 6.75f, 8.75f, 63, new float[]{4f,0f,4.5f,1.25f,4f,0f,4.5f,1.25f,4.5f,0f,6f,1.25f,4.5f,0f,6f,1.25f,4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f});
        box(p, 10f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f, 63, new float[]{8f,0f,11.5f,0.5f,8f,0f,11.5f,0.5f,8.5f,0f,9f,0.5f,8.5f,0f,9f,0.5f,8f,0f,11.5f,0.5f,8f,0f,11.5f,0.5f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7f, 5.25f, 7f, 9f, 6.5f, 9f, 63, new float[]{0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,6f,0f,4f,2f,6f});
        box(d, 6f, 6.75f, 2.25f, 6.75f, 9.25f, 5.25f, 9.25f, 63, new float[]{0f,0f,2.5f,3f,0f,0f,2.5f,3f,0.5f,0f,3f,3f,0.5f,0f,3f,3f,0f,0f,2.5f,2.5f,0f,0f,2.5f,2.5f});
        box(d, 6f, 9f, 2.75f, 6.5f, 9.75f, 5f, 9.5f, 63, new float[]{12f,0f,12.75f,2.25f,12.25f,0f,13f,2.25f,12f,0f,15f,2.25f,12.75f,0f,15.75f,2.25f,12f,0f,12.75f,3f,12f,0f,12.75f,3f});
        box(d, 6f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f, 63, new float[]{4f,0f,6.5f,0.5f,4f,0f,6.5f,0.5f,4.5f,0f,7f,0.5f,4.5f,0f,7f,0.5f,4f,0f,6.5f,2.5f,4f,0f,6.5f,2.5f});
        box(d, 6f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{12f,0f,14f,1f,12.5f,0f,14.5f,1f,12.5f,0f,15f,1f,12f,0f,14.5f,1f,12f,0f,14f,2.5f,12f,0f,14f,2.5f});
        box(d, 6f, 6.75f, 0.75f, 6.75f, 7.25f, 1.75f, 9f, 63, new float[]{0f,4f,0.5f,5f,0.25f,4f,0.75f,5f,0.75f,4f,3f,5f,0.5f,4f,2.75f,5f,0f,4f,0.5f,6.25f,0f,4f,0.5f,6.25f});
        box(d, 6f, 7f, 0f, 7f, 9.25f, 0.75f, 9f, 63, new float[]{0f,0f,2.25f,0.75f,0.75f,0f,3f,0.75f,0f,0f,2f,0.75f,0.25f,0f,2.25f,0.75f,0f,0f,2.25f,2f,0f,0f,2.25f,2f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{0f,0f,1.25f,0.75f,0f,0f,1.25f,0.75f,0.25f,0f,1f,0.75f,0.25f,0f,1f,0.75f,0f,0f,1.25f,0.75f,0f,0f,1.25f,0.75f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 3, true);
    }

    private static Rig build_arm_11() {
        List<Quad> p = new ArrayList<>();
        box(p, 10f, 6.5f, 5.5f, 7.25f, 7f, 6.75f, 8.75f, 63, new float[]{4f,0f,4.5f,1.25f,4f,0f,4.5f,1.25f,4.5f,0f,6f,1.25f,4.5f,0f,6f,1.25f,4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f});
        box(p, 10f, 9f, 5.5f, 7.25f, 9.5f, 6.75f, 8.75f, 63, new float[]{4f,0f,4.5f,1.25f,4f,0f,4.5f,1.25f,4.5f,0f,6f,1.25f,4.5f,0f,6f,1.25f,4f,0f,4.5f,1.5f,4f,0f,4.5f,1.5f});
        box(p, 10f, 6.25f, 5.75f, 7.75f, 9.75f, 6.25f, 8.25f, 63, new float[]{8f,0f,11.5f,0.5f,8f,0f,11.5f,0.5f,8.5f,0f,9f,0.5f,8.5f,0f,9f,0.5f,8f,0f,11.5f,0.5f,8f,0f,11.5f,0.5f});
        box(p, 10f, 6f, 7.5f, 6f, 10f, 8f, 10f, 47, new float[]{8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,4f});
        box(p, 10f, 6.25f, 7f, 6.25f, 9.75f, 7.5f, 9.75f, 63, new float[]{4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,4.5f,4f,4f,7.5f,7.5f,4f,4f,7.5f,7.5f});
        box(p, 10f, 7f, 6.5f, 7f, 9f, 7f, 9f, 63, new float[]{0f,0f,2f,0.5f,0f,0f,2f,0.5f,0f,0f,2f,0.5f,0f,0f,2f,0.5f,0f,0f,2f,2f,0f,0f,2f,2f});
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 7f, 5.25f, 7f, 9f, 6.5f, 9f, 63, new float[]{0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,5.25f,0f,4f,2f,6f,0f,4f,2f,6f});
        box(d, 6f, 6.75f, 2.25f, 6.75f, 9.25f, 5.25f, 9.25f, 63, new float[]{0f,0f,2.5f,3f,0f,0f,2.5f,3f,0.5f,0f,3f,3f,0.5f,0f,3f,3f,0f,0f,2.5f,2.5f,0f,0f,2.5f,2.5f});
        box(d, 6f, 9f, 2.75f, 6.5f, 9.75f, 5f, 9.5f, 63, new float[]{12f,0f,12.75f,2.25f,12.25f,0f,13f,2.25f,12f,0f,15f,2.25f,12.75f,0f,15.75f,2.25f,12f,0f,12.75f,3f,12f,0f,12.75f,3f});
        box(d, 6f, 6.75f, 1.75f, 6.75f, 9.25f, 2.25f, 9.25f, 63, new float[]{4f,0f,6.5f,0.5f,4f,0f,6.5f,0.5f,4.5f,0f,7f,0.5f,4.5f,0f,7f,0.5f,4f,0f,6.5f,2.5f,4f,0f,6.5f,2.5f});
        box(d, 6f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{12f,0f,14f,1f,12.5f,0f,14.5f,1f,12.5f,0f,15f,1f,12f,0f,14.5f,1f,12f,0f,14f,2.5f,12f,0f,14f,2.5f});
        box(d, 6f, 6.75f, 0.75f, 6.75f, 7.25f, 1.75f, 9f, 63, new float[]{0f,4f,0.5f,5f,0.25f,4f,0.75f,5f,0.75f,4f,3f,5f,0.5f,4f,2.75f,5f,0f,4f,0.5f,6.25f,0f,4f,0.5f,6.25f});
        box(d, 6f, 7f, 0f, 7f, 9.25f, 0.75f, 9f, 63, new float[]{0f,0f,2.25f,0.75f,0.75f,0f,3f,0.75f,0f,0f,2f,0.75f,0.25f,0f,2.25f,0.75f,0f,0f,2.25f,2f,0f,0f,2.25f,2f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{0f,0f,1.25f,0.75f,0f,0f,1.25f,0.75f,0.25f,0f,1f,0.75f,0.25f,0f,1f,0.75f,0f,0f,1.25f,0.75f,0f,0f,1.25f,0.75f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 3, true);
    }

    private static Rig build_arm_12() {
        List<Quad> p = new ArrayList<>();
        List<Quad> d = new ArrayList<>();
        box(d, 6f, 6f, 2.5f, 6f, 10f, 3f, 10f, 47, new float[]{8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,0.5f,8f,0f,12f,4f});
        box(d, 6f, 6.5f, 1.75f, 6.5f, 9.5f, 2.5f, 9.5f, 63, new float[]{4f,4f,7f,4.75f,4f,4f,7f,4.75f,4f,4f,7f,4.75f,4f,4f,7f,4.75f,4f,4f,7f,7f,4f,4f,7f,7f});
        box(d, 6f, 7.25f, 0.75f, 6.75f, 9.25f, 1.75f, 9.25f, 63, new float[]{12f,0f,14f,1f,12.5f,0f,14.5f,1f,12.5f,0f,15f,1f,12f,0f,14.5f,1f,12f,0f,14f,2.5f,12f,0f,14f,2.5f});
        box(d, 6f, 6.75f, 0.75f, 6.75f, 7.25f, 1.75f, 9f, 63, new float[]{0f,4f,0.5f,5f,0.25f,4f,0.75f,5f,0.75f,4f,3f,5f,0.5f,4f,2.75f,5f,0f,4f,0.5f,6.25f,0f,4f,0.5f,6.25f});
        box(d, 6f, 7f, 0f, 7f, 9.25f, 0.75f, 9f, 63, new float[]{0f,0f,2.25f,0.75f,0.75f,0f,3f,0.75f,0f,0f,2f,0.75f,0.25f,0f,2.25f,0.75f,0f,0f,2.25f,2f,0f,0f,2.25f,2f});
        box(d, 6f, 6.75f, 0.75f, 6f, 8f, 1.5f, 6.75f, 63, new float[]{0f,0f,1.25f,0.75f,0f,0f,1.25f,0.75f,0.25f,0f,1f,0.75f,0.25f,0f,1f,0.75f,0f,0f,1.25f,0.75f,0f,0f,1.25f,0.75f});
        return new Rig(p.toArray(new Quad[0]), d.toArray(new Quad[0]), 3, true);
    }
}
