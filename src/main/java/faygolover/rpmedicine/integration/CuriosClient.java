package faygolover.rpmedicine.integration;

import com.mojang.blaze3d.vertex.PoseStack;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.registry.ModItems;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;
import faygolover.rpcore.api.Worn;
import net.minecraft.client.model.EntityModel;

/**
 * Хирургические перчатки на руках (замечание 09.10, И37; модель — Ф31): слот Curios «руки». Своя модель — только кисть
 * (куб чуть шире руки, 5 px от кончиков пальцев), под широкую и тонкую руку. От третьего лица — рендерер Curios,
 * от первого — своя рука со скином и кисть поверх. Только клиент и только при установленном Curios.
 * <p>Замечание 12.10: ресурспаки анимаций (Fresh Moves / FA+Player через EMF) сгибают руку от первого лица, а перчатка
 * оставалась там, где была бы прямая рука. Как Zero Contact с кителем: пока перчатки надеты, ванильная рука от первого
 * лица не рисуется (событие отменяется), руку со скином и рукавом рисуем своей моделью — её анимации не трогают.
 */
public final class CuriosClient {
    private CuriosClient() {}

    static final ResourceLocation TEX = new ResourceLocation(RpMedicine.MODID, "textures/models/surgical_gloves_worn.png");
    private static ModelPart wide, slim, wideArms, slimArms;

    /** Кисти: дети right_arm и left_arm — как у модели игрока (точки поворота те же). */
    private static ModelPart hands(boolean thin) {
        if (wide == null) {
            wide = bake(false);
            slim = bake(true);
        }
        return thin ? slim : wide;
    }

    private static ModelPart bake(boolean thin) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation inflate = new CubeDeformation(0.3f);
        float w = thin ? 3 : 4, y = thin ? 2.5f : 2;
        int v = thin ? 16 : 0;
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(0, v).addBox(thin ? -2 : -3, 5, -2, w, 5, 4, inflate),
                PartPose.offset(-5, y, 0));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(0, v).addBox(-1, 5, -2, w, 5, 4, inflate),
                PartPose.offset(5, y, 0));
        return LayerDefinition.create(mesh, 32, 32).bakeRoot();
    }

    /** Рука и рукав со скином — как у модели игрока (те же развёртка и точки поворота). */
    private static ModelPart arms(boolean thin) {
        if (wideArms == null) {
            wideArms = bakeArms(false);
            slimArms = bakeArms(true);
        }
        return thin ? slimArms : wideArms;
    }

    private static ModelPart bakeArms(boolean thin) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        float w = thin ? 3 : 4, y = thin ? 2.5f : 2;
        CubeDeformation sleeve = new CubeDeformation(0.25f);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(thin ? -2 : -3, -2, -2, w, 12, 4), PartPose.offset(-5, y, 0));
        root.addOrReplaceChild("right_sleeve", CubeListBuilder.create().texOffs(40, 32).addBox(thin ? -2 : -3, -2, -2, w, 12, 4, sleeve), PartPose.offset(-5, y, 0));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(32, 48).addBox(-1, -2, -2, w, 12, 4), PartPose.offset(5, y, 0));
        root.addOrReplaceChild("left_sleeve", CubeListBuilder.create().texOffs(48, 48).addBox(-1, -2, -2, w, 12, 4, sleeve), PartPose.offset(5, y, 0));
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    /** Поза руки от первого лица — как в PlayerRenderer.renderHand: setupAnim с нулями (лёгкий наклон 0,1) и xRot = 0. */
    private static void handPose(ModelPart part, boolean right) {
        part.xRot = 0;
        part.yRot = 0;
        part.zRot = right ? 0.1f : -0.1f;
    }

    private static boolean thin(LivingEntity e) {
        return e instanceof AbstractClientPlayer p && "slim".equals(p.getModelName());
    }

    public static void register() {
        CuriosRendererRegistry.register(ModItems.SURGICAL_GLOVES.get(), Gloves::new);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, true, RenderArmEvent.class, CuriosClient::onRenderArm);
    }

    static final class Gloves implements ICurioRenderer {
        @Override
        public <T extends LivingEntity, M extends EntityModel<T>> void render(ItemStack stack, SlotContext ctx,
                PoseStack pose, RenderLayerParent<T, M> parent, MultiBufferSource buffers, int light, float limbSwing, float limbSwingAmount,
                float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
            if (!(parent.getModel() instanceof HumanoidModel<?> body)) return;
            ModelPart m = hands(thin(ctx.entity()));
            var vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEX));
            ModelPart r = m.getChild("right_arm"), l = m.getChild("left_arm");
            r.copyFrom(body.rightArm);
            l.copyFrom(body.leftArm);
            r.render(pose, vc, light, OverlayTexture.NO_OVERLAY);
            l.render(pose, vc, light, OverlayTexture.NO_OVERLAY);
        }
    }

    /** Рука от первого лица в перчатке. Слушатель с низким приоритетом и получает отменённое событие: если руку уже
     *  нарисовал другой мод (китель Zero Contact), рисуем только перчатку поверх. */
    private static void onRenderArm(RenderArmEvent e) {
        AbstractClientPlayer p = e.getPlayer();
        if (Worn.find(p, st -> st.is(ModItems.SURGICAL_GLOVES.get())).isEmpty()) return;
        boolean right = e.getArm() == HumanoidArm.RIGHT, thin = thin(p);
        String side = right ? "right" : "left";
        PoseStack pose = e.getPoseStack();
        MultiBufferSource buffers = e.getMultiBufferSource();
        int light = e.getPackedLight();
        if (!e.isCanceled()) {
            e.setCanceled(true);
            ResourceLocation skin = p.getSkinTextureLocation();
            ModelPart arm = arms(thin).getChild(side + "_arm"), sleeve = arms(thin).getChild(side + "_sleeve");
            handPose(arm, right);
            arm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            if (p.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
                handPose(sleeve, right);
                sleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
            }
        }
        ModelPart glove = hands(thin).getChild(side + "_arm");
        handPose(glove, right);
        glove.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEX)), light, OverlayTexture.NO_OVERLAY);
    }
}
