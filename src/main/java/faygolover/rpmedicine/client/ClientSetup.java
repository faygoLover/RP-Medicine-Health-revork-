package faygolover.rpmedicine.client;

import com.mojang.blaze3d.platform.InputConstants;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.client.render.BodyStubRenderer;
import faygolover.rpmedicine.client.screen.MedicalContainerScreen;
import faygolover.rpmedicine.client.screen.SearchScreen;
import faygolover.rpmedicine.registry.ModEntities;
import faygolover.rpmedicine.registry.ModMenus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;
import faygolover.rpmedicine.client.geo.GeoLibrary;
import faygolover.rpmedicine.client.render.HospitalGeoRenderer;
import faygolover.rpmedicine.client.render.IvStandRenderer;
import faygolover.rpmedicine.client.render.MedCartRenderer;
import faygolover.rpmedicine.client.render.StethoscopeLayer;
import faygolover.rpmedicine.client.render.VomitRenderer;
import faygolover.rpmedicine.client.screen.ClientSettingsScreen;
import faygolover.rpmedicine.client.screen.MedicalStorageScreen;
import faygolover.rpmedicine.entity.MedCartEntity;
import faygolover.rpmedicine.integration.CuriosClient;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.item.BloodBagItem;
import faygolover.rpmedicine.item.BodyBagItem;
import faygolover.rpmedicine.item.DeviceScreen;
import faygolover.rpmedicine.item.OrganItem;
import faygolover.rpmedicine.item.SeveredLimbItem;
import faygolover.rpmedicine.item.Wear;
import faygolover.rpmedicine.registry.ModBlocks;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.server.RpClock;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.fml.ModLoadingContext;

/** Регистрация клиентского: клавиши, слои HUD, экраны меню, отрисовка заглушки. */
@Mod.EventBusSubscriber(modid = RpMedicine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    private static final String CATEGORY = "key.categories.rpmedicine";

    /** Панель осмотра: себя или игрока, на которого смотришь. Лежачему — меню лежачего. */
    public static final KeyMapping PANEL = new KeyMapping("key.rpmedicine.panel", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);
    /** Добивание — удерживать. */
    public static final KeyMapping FINISH = new KeyMapping("key.rpmedicine.finish", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent e) {
        // Самое раннее клиентское событие мода: до первой отрисовки моделей.
        ItemPoses.init();
        e.register(PANEL);
        e.register(FINISH);
    }

    @SubscribeEvent
    public static void onOverlays(RegisterGuiOverlaysEvent e) {
        e.registerBelow(VanillaGuiOverlay.HOTBAR.id(), "effects", ScreenEffects::render);
    }

    @SubscribeEvent
    public static void onReloadListeners(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener(GeoLibrary.INSTANCE);
        e.registerReloadListener(HoldPoses.INSTANCE);
    }

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModEntities.BODY_STUB.get(), BodyStubRenderer::new);
        e.registerEntityRenderer(ModEntities.CORPSE.get(), BodyStubRenderer::new);
        e.registerEntityRenderer(ModEntities.VOMIT.get(), VomitRenderer::new);
        e.registerEntityRenderer(ModEntities.WHEELCHAIR.get(), MedCartRenderer::new);
        e.registerEntityRenderer(ModEntities.STRETCHER.get(), MedCartRenderer::new);
        e.registerEntityRenderer(ModEntities.CARGO_CART.get(), MedCartRenderer::new);
        e.registerBlockEntityRenderer(ModBlocks.IV_STAND_BE.get(), IvStandRenderer::new);
        e.registerBlockEntityRenderer(ModBlocks.HOSPITAL_STORAGE_BE.get(), HospitalGeoRenderer::new);
    }

    /** Стетоскоп в руке: трубки от ушей к руке. Остаток отнятой по частям конечности. */
    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onLayers(EntityRenderersEvent.AddLayers e) {
        for (String skin : e.getSkins()) {
            var r = e.getSkin(skin);
            if (r instanceof PlayerRenderer pr) {
                pr.addLayer(new StethoscopeLayer(pr));
                pr.addLayer(faygolover.rpmedicine.client.render.ProstheticLegLayer.player(pr, skin.equals("slim")));
                // После протезов: чехол под одежду просвечивает до них.
                pr.addLayer(faygolover.rpmedicine.client.render.StumpLayer.player(pr, skin.equals("slim")));
            }
        }
    }

    /** Пакеты на стойке капельницы — отдельные модели (рисует IvStandRenderer). */
    @SubscribeEvent
    public static void onModels(ModelEvent.RegisterAdditional e) {
        IvStandRenderer.allModels().forEach(e::register);
        MedCartRenderer.allModels().forEach(e::register);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent e) {
        MedCartEntity.clientTick = CartSound::tick;
        // Какими руками свой игрок толкает ободы кресла (Ж11); чужие сидящие у нас не ведут кресло.
        MedCartEntity.armsFree = p -> p != Minecraft.getInstance().player ? 3
                : (ClientState.self.leftArmOut ? 0 : 1) | (ClientState.self.rightArmOut ? 0 : 2);
        e.enqueueWork(() -> {
            MedicalHud.registerCore();
            MenuScreens.register(ModMenus.MEDICAL_CONTAINER.get(), MedicalContainerScreen::new);
            MenuScreens.register(ModMenus.SEARCH.get(), SearchScreen::new);
            MenuScreens.register(ModMenus.MEDICAL_STORAGE.get(), MedicalStorageScreen::new);
            // Варианты иконок по NBT: какой орган (испорченный — отдельно) и какая конечность.
            ItemProperties.register(ModItems.ORGAN.get(),
                    new ResourceLocation(RpMedicine.MODID, "organ"), (st, level, entity, seed) -> {
                        var o = OrganItem.organ(st);
                        if (o == null) return 0f;
                        var lvl = Minecraft.getInstance().level;
                        if (lvl != null && OrganItem.spoiled(st, RpClock.now(lvl))) return 0.9f;
                        return (o.ordinal() + 1) / 10f;
                    });
            // Грязные перчатки и отсыревшая маска — своя иконка (замечание 09.10, И38).
            for (var it : List.of(ModItems.SURGICAL_GLOVES.get(),
                    ModItems.SURGICAL_MASK.get()))
                ItemProperties.register(it, new ResourceLocation(RpMedicine.MODID, "dirty"),
                        (st, level, entity, seed) -> Wear.dirty(st) ? 1f : 0f);
            // Перчатки на руках (Curios, слот «руки»).
            if (Integrations.curios()) CuriosClient.register();
            // Экран глюкометра и термометра: «-.-» или результат замера (Г7, Т2).
            for (var it : List.of(ModItems.GLUCOMETER.get(), ModItems.THERMOMETER.get()))
                ItemProperties.register(it, new ResourceLocation(RpMedicine.MODID, "reading"),
                        (st, level, entity, seed) -> {
                            var lvl = Minecraft.getInstance().level;
                            return lvl == null ? 0f : DeviceScreen.display(st, lvl.getGameTime());
                        });
            // Испорченная кровь — своя иконка.
            ItemProperties.register(ModItems.BLOOD_BAG.get(),
                    new ResourceLocation(RpMedicine.MODID, "spoiled"), (st, level, entity, seed) -> {
                        var lvl = Minecraft.getInstance().level;
                        return lvl != null && BloodBagItem.isSpoiled(st, RpClock.now(lvl)) ? 1f : 0f;
                    });
            ItemProperties.register(ModItems.BODY_BAG.get(),
                    new ResourceLocation(RpMedicine.MODID, "filled"),
                    (st, level, entity, seed) -> BodyBagItem.hasCorpse(st) ? 1f : 0f);
            ItemProperties.register(ModItems.SEVERED_LIMB.get(),
                    new ResourceLocation(RpMedicine.MODID, "part"), (st, level, entity, seed) -> {
                        var p = SeveredLimbItem.part(st);
                        if (p == null) return 0f;
                        return switch (p.kind) {
                            case ARM -> 0.1f;
                            case LEG -> 0.2f;
                            case FOOT -> 0.3f;
                            default -> 0f;
                        };
                    });
        });
        // Кнопка «Настройки» в списке модов.
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(
                        (mc, parent) -> new ClientSettingsScreen(parent)));
    }
}
