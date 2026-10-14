package faygolover.rpmedicine.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import faygolover.rpmedicine.RpMedicine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Как персонаж держит предметы двумя руками ({@code assets/rpmedicine/hold.json}; настраивается в галерее моделей,
 * пишет {@code scripts/item_models.py}). Предметов, которых там нет, держат одной рукой, как обычно.
 * <ul>
 *   <li>{@code arms} — руки от 3-го лица: наклон вперёд и разведение, градусы;</li>
 *   <li>{@code fp} — предмет между руками от 1-го лица: сдвиг (пиксели), поворот (градусы), размер.</li>
 * </ul>
 */
public final class HoldPoses implements ResourceManagerReloadListener {
    public static final HoldPoses INSTANCE = new HoldPoses();
    private static final ResourceLocation FILE = new ResourceLocation(RpMedicine.MODID, "hold.json");

    /** Двумя руками: руки (рад) и вид от 1-го лица. */
    public record Hold(float armX, float armY, float[] translation, float[] rotation, float[] scale) {
        public static final Hold DEFAULT = new Hold(-0.85f, 0.35f, new float[]{0, -1.92f, -1.92f}, new float[]{0, 0, 0},
                new float[]{0.55f, 0.55f, 0.55f});
    }

    private static volatile Map<String, Hold> holds = Map.of();

    private HoldPoses() {}

    /** Хват предмета двумя руками или null — одной рукой. */
    @Nullable
    public static Hold of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || !id.getNamespace().equals(RpMedicine.MODID)) return null;
        return holds.get(id.getPath());
    }

    @Override
    public void onResourceManagerReload(ResourceManager rm) {
        Map<String, Hold> map = new HashMap<>();
        var res = rm.getResource(FILE);
        if (res.isPresent()) {
            try (Reader r = res.get().openAsReader()) {
                JsonObject two = JsonParser.parseReader(r).getAsJsonObject().getAsJsonObject("two_handed");
                if (two != null) for (var en : two.entrySet()) map.put(en.getKey(), parse(en.getValue().getAsJsonObject()));
            } catch (Exception e) {
                RpMedicine.LOGGER.warn("RP Medicine: hold.json не читается: {}", e.toString());
            }
        }
        holds = Map.copyOf(map);
    }

    private static Hold parse(JsonObject o) {
        Hold d = Hold.DEFAULT;
        float[] arms = vec(o.get("arms"), new float[]{(float) Math.toDegrees(d.armX), (float) Math.toDegrees(d.armY)}, 2);
        JsonObject fp = o.has("fp") ? o.getAsJsonObject("fp") : new JsonObject();
        return new Hold((float) Math.toRadians(arms[0]), (float) Math.toRadians(arms[1]),
                vec(fp.get("translation"), d.translation, 3), vec(fp.get("rotation"), d.rotation, 3), vec(fp.get("scale"), d.scale, 3));
    }

    private static float[] vec(@Nullable JsonElement e, float[] def, int n) {
        if (e == null || !e.isJsonArray() || e.getAsJsonArray().size() < n) return def.clone();
        float[] v = new float[n];
        for (int i = 0; i < n; i++) v[i] = e.getAsJsonArray().get(i).getAsFloat();
        return v;
    }
}
