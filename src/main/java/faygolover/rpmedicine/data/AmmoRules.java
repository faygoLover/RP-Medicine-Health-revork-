package faygolover.rpmedicine.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.config.ServerConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Датапак {@code data/<ns>/rpmedicine/ammo/*.json}: исключения и явные параметры патронов TaCZ
 * (класс пробития P, множитель силы по плоти, флаг пневматики).
 * Если патрона здесь нет — класс берётся из Zero Contact или по формуле {@code round(D)}.
 */
public final class AmmoRules extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().create();
    public static final AmmoRules INSTANCE = new AmmoRules();

    public record Spec(int penetrationClass, double fleshFactor, boolean airgun) {}

    private volatile Map<ResourceLocation, Spec> byAmmo = Map.of();

    private AmmoRules() {
        super(GSON, "rpmedicine/ammo");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> map, ResourceManager rm, ProfilerFiller profiler) {
        Map<ResourceLocation, Spec> loaded = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> e : map.entrySet()) {
            try {
                JsonObject root = e.getValue().getAsJsonObject();
                if (root.has("entries") && root.get("entries").isJsonObject()) {
                    JsonObject entries = root.getAsJsonObject("entries");
                    for (Map.Entry<String, JsonElement> item : entries.entrySet()) {
                        loaded.put(new ResourceLocation(item.getKey()), parseSpec(item.getValue().getAsJsonObject()));
                    }
                } else {
                    ResourceLocation ammoId = root.has("ammo")
                            ? new ResourceLocation(GsonHelper.getAsString(root, "ammo"))
                            : e.getKey();
                    loaded.put(ammoId, parseSpec(root));
                }
            } catch (Exception ex) {
                RpMedicine.LOGGER.error("RP Medicine: ошибка в ammo {}: {}", e.getKey(), ex.getMessage());
            }
        }
        byAmmo = Map.copyOf(loaded);
        RpMedicine.LOGGER.info("RP Medicine: загружено правил патронов: {}", loaded.size());
    }

    private static Spec parseSpec(JsonObject o) {
        int pen = GsonHelper.getAsInt(o, "penetration_class", -1);
        double flesh = GsonHelper.getAsDouble(o, "flesh_factor", 1.0);
        boolean airgun = GsonHelper.getAsBoolean(o, "airgun", false);
        if (airgun && pen < 0) pen = 0;
        return new Spec(pen, flesh, airgun);
    }

    @Nullable
    public Spec find(@Nullable ResourceLocation ammoId) {
        if (ammoId == null) return null;
        Spec s = byAmmo.get(ammoId);
        if (s != null) return s;
        if (ServerConfig.SPEC.isLoaded() && ServerConfig.AIRGUN_AMMO.get().contains(ammoId.toString())) {
            return new Spec(0, 1.0, true);
        }
        return null;
    }

    public boolean isAirgun(@Nullable ResourceLocation ammoId) {
        Spec s = find(ammoId);
        return s != null && s.airgun();
    }
}
