package faygolover.rpmedicine.client.render;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.properties.Property;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import faygolover.rpmedicine.config.ClientConfig;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.entity.CorpseEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Тело офлайн-игрока и труп: модель игрока со скином владельца и бронёй, лёжа на спине, без отнятых конечностей.
 * Не проверено визуально — нужна проверка автором.
 */
public class BodyStubRenderer extends LivingEntityRenderer<BodyStubEntity, PlayerModel<BodyStubEntity>> {
    private record Skin(ResourceLocation texture, boolean slim) {}

    /** По самому скину, а не владельцу: труп остаётся в том виде, в каком умер. */
    private static final Map<String, Skin> SKINS = new HashMap<>();

    private final PlayerModel<BodyStubEntity> wide, slim;

    public BodyStubRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), ctx.getModelManager()));
        wide = model;
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new ProstheticLegLayer<>(this, BodyStubRenderer::limbs, BodyStubEntity::sleeves, e -> skin(e).slim));
        addLayer(new StumpLayer<>(this, false, e -> skin(e).slim ? 0 : limbs(e), BodyStubEntity::sleeves, (e, part) -> true));
        addLayer(new StumpLayer<>(this, true, e -> skin(e).slim ? limbs(e) : 0, BodyStubEntity::sleeves, (e, part) -> true));
    }

    private static int limbs(BodyStubEntity e) {
        return ClientConfig.SHOW_MISSING_LIMBS.get() ? e.missingLimbs() : 0;
    }

    @Override
    public void render(BodyStubEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        model = skin(e).slim ? slim : wide;
        model.setAllVisible(true);
        MissingLimbs.hide(model, limbs(e));
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(BodyStubEntity e) {
        return skin(e).texture;
    }

    private static Skin skin(BodyStubEntity e) {
        String key = e.skinValue() != null ? e.skinValue() : e.ownerId().toString();
        Skin cached = SKINS.get(key);
        if (cached != null) return cached;
        ResourceLocation rl = DefaultPlayerSkin.getDefaultSkin(e.ownerId());
        boolean slim = DefaultPlayerSkin.getSkinModelName(e.ownerId()).equals("slim");
        if (e.skinValue() != null) {
            GameProfile profile = new GameProfile(e.ownerId(), e.ownerName());
            profile.getProperties().put("textures", new Property("textures", e.skinValue(), e.skinSignature()));
            var skins = Minecraft.getInstance().getSkinManager().getInsecureSkinInformation(profile);
            MinecraftProfileTexture tex = skins.get(MinecraftProfileTexture.Type.SKIN);
            if (tex != null) {
                rl = Minecraft.getInstance().getSkinManager().registerTexture(tex, MinecraftProfileTexture.Type.SKIN);
                slim = "slim".equals(tex.getMetadata("model"));
            }
        }
        Skin s = new Skin(rl, slim);
        SKINS.put(key, s);
        // Сервер без проверки лицензии скина в профиле не знает: ищем по нику, как игра делает для живых игроков.
        if (e.skinValue() == null && !e.ownerName().isEmpty()) {
            Minecraft.getInstance().getSkinManager().registerSkins(new GameProfile(e.ownerId(), e.ownerName()), (type, loc, tex) -> {
                if (type == MinecraftProfileTexture.Type.SKIN)
                    Minecraft.getInstance().execute(() -> SKINS.put(key, new Skin(loc, "slim".equals(tex.getMetadata("model")))));
            }, false);
        }
        return s;
    }

    @Override
    protected void setupRotations(BodyStubEntity e, PoseStack pose, float ageInTicks, float rotationYaw, float partialTicks) {
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - rotationYaw));
        if (e instanceof CorpseEntity c && c.isHanging()) return;
        // Лёжа на спине, центр тела — в точке сущности (так считает место попадания).
        pose.translate(0, 0.15, -0.9);
        pose.mulPose(Axis.XP.rotationDegrees(90.0f));
    }

    @Override
    protected boolean shouldShowName(BodyStubEntity e) {
        return false;
    }
}
