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

    public MedCartRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.5f;
    }

    public static List<ResourceLocation> allModels() {
        return List.of(WHEELCHAIR, STRETCHER, WHEEL_LEFT, WHEEL_RIGHT, CASTERS);
    }

    @Override
    public void render(MedCartEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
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
