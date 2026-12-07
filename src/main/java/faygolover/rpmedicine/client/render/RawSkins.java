package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import faygolover.rpmedicine.RpMedicine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.HttpTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * Скин с прозрачностью как в файле. Игра при загрузке делает нижний слой скина непрозрачным, поэтому для чехла под
 * одежду берём тот же файл из кэша скинов ещё раз. Не вышло (старый скин 64×32, скин по умолчанию) — обычная текстура.
 */
final class RawSkins {
    private RawSkins() {}

    private static final Map<ResourceLocation, ResourceLocation> DONE = new HashMap<>();

    static ResourceLocation of(ResourceLocation skin) {
        ResourceLocation done = DONE.get(skin);
        if (done != null) return done;
        var tm = Minecraft.getInstance().getTextureManager();
        File file = tm.getTexture(skin, null) instanceof HttpTexture http ? file(http) : null;
        // Ещё качается — спросим в следующем кадре.
        if (file != null && !file.isFile()) return skin;
        ResourceLocation out = skin;
        if (file != null) {
            try (FileInputStream in = new FileInputStream(file)) {
                NativeImage img = NativeImage.read(in);
                if (img.getWidth() == img.getHeight()) {
                    out = new ResourceLocation(RpMedicine.MODID, "raw_skin/" + DONE.size());
                    tm.register(out, new DynamicTexture(img));
                } else {
                    img.close();
                }
            } catch (Exception e) {
                // Файл дописывается прямо сейчас: попробуем позже, до тех пор обычный скин.
                if (System.currentTimeMillis() - file.lastModified() < 10_000) return skin;
                RpMedicine.LOGGER.warn("RP Medicine: скин {} не прочитан: {}", skin, e.toString());
            }
        }
        DONE.put(skin, out);
        return out;
    }

    /** Поле с файлом ищем по типу: имя в игре и в разработке разное. */
    private static File file(HttpTexture t) {
        for (Field f : HttpTexture.class.getDeclaredFields()) {
            if (f.getType() != File.class) continue;
            try {
                f.setAccessible(true);
                return (File) f.get(t);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }
}
