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
import net.minecraftforge.client.model.data.ModelData;

import java.util.List;

/**
 * Кресло и каталка — модели блоков Doomsday Decoration (models/entity), нарисованные целиком в месте сущности.
 * Модель смотрит на север (−Z) — поворачиваем на 180° − поворот сущности. Каталка длиной 2 блока: середина — z = 1.
 */
public class MedCartRenderer extends EntityRenderer<MedCartEntity> {
    public static final ResourceLocation WHEELCHAIR = new ResourceLocation(RpMedicine.MODID, "entity/wheelchair");
    public static final ResourceLocation STRETCHER = new ResourceLocation(RpMedicine.MODID, "entity/stretcher");

    public MedCartRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.5f;
    }

    public static List<ResourceLocation> allModels() {
        return List.of(WHEELCHAIR, STRETCHER);
    }

    @Override
    public void render(MedCartEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(e.lying() ? STRETCHER : WHEELCHAIR);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180f - e.getViewYRot(partial)));
        ps.translate(-0.5, 0, e.lying() ? -1.0 : -0.5);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(ps.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), null, model,
                1f, 1f, 1f, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.cutout());
        ps.popPose();
        super.render(e, yaw, partial, ps, buf, light);
    }

    @Override
    public ResourceLocation getTextureLocation(MedCartEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
