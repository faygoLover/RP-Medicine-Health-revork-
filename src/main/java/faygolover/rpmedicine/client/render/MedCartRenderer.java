package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.entity.MedCartEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.model.data.ModelData;

import java.util.List;

/**
 * Кресло и каталка — модели блоков Doomsday Decoration (models/entity), нарисованные целиком в месте сущности.
 * Модель смотрит на север (−Z) — поворачиваем на 180° − поворот сущности. Каталка длиной 2 блока: середина — z = 1.
 */
public class MedCartRenderer extends EntityRenderer<MedCartEntity> {
    public static final ResourceLocation WHEELCHAIR = new ResourceLocation(RpMedicine.MODID, "entity/wheelchair");
    public static final ResourceLocation STRETCHER = new ResourceLocation(RpMedicine.MODID, "entity/stretcher");
    /** Колёса кресла отдельно от рамы — крутятся (Ж8; scripts/cart_art.py режет модель Doomsday). */
    public static final ResourceLocation WHEEL_LEFT = new ResourceLocation(RpMedicine.MODID, "entity/wheelchair_wheel_left");
    public static final ResourceLocation WHEEL_RIGHT = new ResourceLocation(RpMedicine.MODID, "entity/wheelchair_wheel_right");
    public static final ResourceLocation CASTERS = new ResourceLocation(RpMedicine.MODID, "entity/wheelchair_casters");

    // Грузовая тележка (19.11.2026): рама, два колеса, коробка (стенки + 4 отгиба + крышка) и закрытая коробка.
    public static final ResourceLocation CARGO = new ResourceLocation(RpMedicine.MODID, "entity/cargo_cart");
    public static final ResourceLocation CARGO_WHEEL_LEFT = new ResourceLocation(RpMedicine.MODID, "entity/cargo_cart_wheel_left");
    public static final ResourceLocation CARGO_WHEEL_RIGHT = new ResourceLocation(RpMedicine.MODID, "entity/cargo_cart_wheel_right");
    public static final ResourceLocation BOX_BODY = new ResourceLocation(RpMedicine.MODID, "entity/cargo_box_body");
    public static final ResourceLocation BOX_CLOSED = new ResourceLocation(RpMedicine.MODID, "entity/cargo_box_closed");
    public static final ResourceLocation BOX_LID = new ResourceLocation(RpMedicine.MODID, "entity/cargo_box_lid");
    private static final ResourceLocation[] FLAPS = {
            new ResourceLocation(RpMedicine.MODID, "entity/cargo_box_flap_0"), new ResourceLocation(RpMedicine.MODID, "entity/cargo_box_flap_1"),
            new ResourceLocation(RpMedicine.MODID, "entity/cargo_box_flap_2"), new ResourceLocation(RpMedicine.MODID, "entity/cargo_box_flap_3")};
    /** Шарниры отгибов (px модели carton2, у верхней кромки), ось и угол открытого положения — как в Doomsday. */
    private static final boolean[] FLAP_AXIS_X = {true, false, false, true};
    private static final float[][] FLAP_PIVOT = {{8, 12, 1}, {15, 12, 8}, {1, 12, 8}, {8, 12, 15}};
    private static final float[] FLAP_OPEN_DEG = {22.5f, 22.5f, -22.5f, -22.5f};
    /** Ручка: перекладина (блоки, в системе модели dolly) — вокруг неё тележка наклоняется, руки остаются на месте. */
    private static final double GRIP_Y = 1.73, GRIP_Z = 0.773, AXLE_Y = 0.125, AXLE_Z = 0.65625;

    public MedCartRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.5f;
    }

    public static List<ResourceLocation> allModels() {
        return List.of(WHEELCHAIR, STRETCHER, WHEEL_LEFT, WHEEL_RIGHT, CASTERS, CARGO, CARGO_WHEEL_LEFT, CARGO_WHEEL_RIGHT,
                BOX_BODY, BOX_CLOSED, BOX_LID, FLAPS[0], FLAPS[1], FLAPS[2], FLAPS[3]);
    }

    @Override
    public void render(MedCartEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        if (e.cargo()) {
            renderCargo(e, partial, ps, buf, light);
            super.render(e, yaw, partial, ps, buf, light);
            return;
        }
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(e.lying() ? STRETCHER : WHEELCHAIR);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180f - e.getViewYRot(partial)));
        ps.translate(-0.5, 0, e.lying() ? -1.0 : -0.5);
        draw(ps, buf, model, light);
        if (!e.lying()) {
            // Оси в координатах модели (px/16): большие колёса — y 5,5, z 10,47; малые — y 1,375, z 2,5625.
            wheel(ps, buf, WHEEL_LEFT, Mth.lerp(partial, e.wheelLO, e.wheelL), 5.5f, 10.47f, light);
            wheel(ps, buf, WHEEL_RIGHT, Mth.lerp(partial, e.wheelRO, e.wheelR), 5.5f, 10.47f, light);
            wheel(ps, buf, CASTERS, Mth.lerp(partial, e.casterO, e.caster), 1.375f, 2.5625f, light);
        }
        ps.popPose();
        super.render(e, yaw, partial, ps, buf, light);
    }

    /**
     * Грузовая: наклон на колёса при езде идёт вокруг перекладины ручки (руки игрока на ней не двигаются), колёса при
     * этом остаются на земле. Коробки по рядам из 9 слотов: падают на площадку; закрытая — отдельная модель с крышкой,
     * открытая — стенки с четырьмя отгибами, которые ходят наружу → вверх → внутрь.
     */
    private static void renderCargo(MedCartEntity e, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        float th = Mth.lerp(partial, e.tiltO, e.tilt);
        double ayp = (AXLE_Y - GRIP_Y) * Math.cos(th) - (AXLE_Z - GRIP_Z) * Math.sin(th);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180f - e.getViewYRot(partial)));
        ps.translate(-0.5, 0, -0.5);
        ps.translate(0.5, GRIP_Y + (AXLE_Y - (GRIP_Y + ayp)), GRIP_Z);
        ps.mulPose(Axis.XP.rotation(th));
        ps.translate(-0.5, -GRIP_Y, -GRIP_Z);
        draw(ps, buf, mm.getModel(CARGO), light);
        float wheel = Mth.lerp(partial, e.wheelLO, e.wheelL);
        wheel(ps, buf, CARGO_WHEEL_LEFT, wheel, 2f, 10.5f, light);
        wheel(ps, buf, CARGO_WHEEL_RIGHT, wheel, 2f, 10.5f, light);
        for (int k = 0; k < MedCartEntity.CARGO_BOXES; k++) {
            float p = Mth.lerp(partial, e.boxPO[k], e.boxP[k]);
            if (p < 0.01f) continue;
            float ease = 1f - (float) Math.pow(1f - p, 3);
            float f = Mth.lerp(partial, e.boxFO[k], e.boxF[k]);
            float s = 0.6f + 0.4f * ease;
            ps.pushPose();
            ps.translate(0.5, (0.5 + 7 * k + 3.5) / 16.0 + (1 - ease) * 0.9, 0.328125);
            ps.scale(9f / 14f * s, 7f / 12f * s, 6.3f / 14f * s);
            ps.translate(-0.5, -0.375, -0.5);
            if (f <= 0f) {
                draw(ps, buf, mm.getModel(BOX_CLOSED), light);
            } else {
                draw(ps, buf, mm.getModel(BOX_BODY), light);
                float ef = f * f * (3 - 2 * f);
                for (int i = 0; i < 4; i++) {
                    float open = (float) Math.toRadians(FLAP_OPEN_DEG[i]);
                    float closed = Math.signum(open) * (float) (Math.PI * 1.5);
                    float a = closed + (open - closed) * ef;
                    float[] pv = FLAP_PIVOT[i];
                    ps.pushPose();
                    ps.translate(pv[0] / 16f, pv[1] / 16f + 0.006f + (i + 1) * 0.002f, pv[2] / 16f);
                    ps.mulPose((FLAP_AXIS_X[i] ? Axis.XP : Axis.ZP).rotation(a));
                    ps.translate(-pv[0] / 16f, -pv[1] / 16f, -pv[2] / 16f);
                    draw(ps, buf, mm.getModel(FLAPS[i]), light);
                    ps.popPose();
                }
                if (f < 0.5f) draw(ps, buf, mm.getModel(BOX_LID), light);
            }
            ps.popPose();
        }
        ps.popPose();
    }

    private static void draw(PoseStack ps, MultiBufferSource buf, BakedModel model, int light) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(ps.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), null, model,
                1f, 1f, 1f, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.cutout());
    }

    /** Колесо — поворот вокруг оси X модели (вперёд кресла — к −Z модели, поэтому знак угла отрицательный при езде вперёд). */
    private static void wheel(PoseStack ps, MultiBufferSource buf, ResourceLocation id, float angle, float y, float z, int light) {
        ps.pushPose();
        ps.translate(0, y / 16f, z / 16f);
        ps.mulPose(Axis.XP.rotation(angle));
        ps.translate(0, -y / 16f, -z / 16f);
        draw(ps, buf, Minecraft.getInstance().getModelManager().getModel(id), light);
        ps.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(MedCartEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
