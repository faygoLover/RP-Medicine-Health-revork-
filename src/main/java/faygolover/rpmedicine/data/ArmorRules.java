package faygolover.rpmedicine.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.BodyPart;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Датапак {@code data/<ns>/rpmedicine/armor/*.json}: единая таблица параметров и защищаемых зон брони
 * (плюс совместимость со списком {@code ballistic_armor} из серверного конфига).
 * Износ хранится на предмете по 15 зонам в NBT {@link #ZONE_WEAR_TAG} (разбитое место теряет класс локально).
 */
public final class ArmorRules extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().create();
    public static final ArmorRules INSTANCE = new ArmorRules();

    public static final String LEGACY_WEAR_TAG = "RpmBallisticWear";
    public static final String ZONE_WEAR_TAG = "RpmZoneWear";

    public record Spec(
            int armorClass,
            float ricochetMult,
            float penetrateMult,
            float bluntMult,
            boolean canRicochet,
            int durability,
            Set<BodyPart> zones
    ) {
        public boolean covers(BodyPart part) {
            return zones.contains(part);
        }
    }

    private volatile Map<ResourceLocation, Spec> datapackSpecs = Map.of();
    private static List<? extends String> cachedConfigList;
    private static Map<ResourceLocation, Spec> configSpecs = Map.of();

    private ArmorRules() {
        super(GSON, "rpmedicine/armor");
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
                        ResourceLocation itemId = new ResourceLocation(item.getKey());
                        loaded.put(itemId, parseSpec(itemId, item.getValue().getAsJsonObject()));
                    }
                } else {
                    ResourceLocation itemId = root.has("item")
                            ? new ResourceLocation(GsonHelper.getAsString(root, "item"))
                            : e.getKey();
                    loaded.put(itemId, parseSpec(itemId, root));
                }
            } catch (Exception ex) {
                RpMedicine.LOGGER.error("RP Medicine: ошибка в armor {}: {}", e.getKey(), ex.getMessage());
            }
        }
        datapackSpecs = Map.copyOf(loaded);
        RpMedicine.LOGGER.info("RP Medicine: загружено правил брони: {}", loaded.size());
    }

    private static Spec parseSpec(ResourceLocation itemId, JsonObject o) {
        int cls = GsonHelper.getAsInt(o, "armor_class", 0);
        float ric = GsonHelper.getAsFloat(o, "ricochet_mult", 0.35f);
        float pen = GsonHelper.getAsFloat(o, "penetrate_mult", 0.90f);
        float blunt = GsonHelper.getAsFloat(o, "blunt_mult", 0.40f);
        boolean canRic = GsonHelper.getAsBoolean(o, "can_ricochet", cls >= 3);
        int dur = Math.max(1, GsonHelper.getAsInt(o, "durability", 144));
        Set<BodyPart> zones = parseZones(itemId, o.get("zones"));
        return new Spec(cls, ric, pen, blunt, canRic, dur, zones);
    }

    private static Set<BodyPart> parseZones(ResourceLocation itemId, @Nullable JsonElement el) {
        if (el != null && el.isJsonArray()) {
            EnumSet<BodyPart> set = EnumSet.noneOf(BodyPart.class);
            JsonArray arr = el.getAsJsonArray();
            for (JsonElement z : arr) {
                String name = z.getAsString().trim();
                switch (name) {
                    case "torso" -> { set.add(BodyPart.CHEST); set.add(BodyPart.ABDOMEN); }
                    case "shoulders" -> { set.add(BodyPart.RIGHT_UPPER_ARM); set.add(BodyPart.LEFT_UPPER_ARM); }
                    case "arms" -> {
                        set.addAll(BodyPart.arm(BodyPart.Side.RIGHT));
                        set.addAll(BodyPart.arm(BodyPart.Side.LEFT));
                    }
                    case "legs" -> {
                        set.add(BodyPart.RIGHT_THIGH); set.add(BodyPart.RIGHT_SHIN);
                        set.add(BodyPart.LEFT_THIGH); set.add(BodyPart.LEFT_SHIN);
                    }
                    case "feet" -> { set.add(BodyPart.RIGHT_FOOT); set.add(BodyPart.LEFT_FOOT); }
                    default -> BodyPart.byId(name).ifPresent(set::add);
                }
            }
            if (!set.isEmpty()) return Set.copyOf(set);
        }
        return defaultZonesForItem(itemId);
    }

    /** Зоны по умолчанию для слота предмета: плитники и жилеты больше не закрывают предплечья и кисти. */
    public static Set<BodyPart> defaultZonesForItem(ResourceLocation id) {
        Item item = ForgeRegistries.ITEMS.getValue(id);
        EquipmentSlot slot = slotOf(item, id);
        return switch (slot) {
            case HEAD -> Set.of(BodyPart.HEAD);
            case CHEST -> {
                String p = id.getPath();
                if (p.contains("juggernaut") || p.contains("swat") || p.contains("riot")) {
                    yield Set.of(BodyPart.CHEST, BodyPart.ABDOMEN, BodyPart.RIGHT_UPPER_ARM, BodyPart.LEFT_UPPER_ARM);
                }
                yield Set.of(BodyPart.CHEST, BodyPart.ABDOMEN);
            }
            case LEGS -> Set.of(BodyPart.RIGHT_THIGH, BodyPart.RIGHT_SHIN, BodyPart.LEFT_THIGH, BodyPart.LEFT_SHIN);
            case FEET -> Set.of(BodyPart.RIGHT_FOOT, BodyPart.LEFT_FOOT);
            default -> Set.of(BodyPart.CHEST, BodyPart.ABDOMEN);
        };
    }

    private static EquipmentSlot slotOf(@Nullable Item item, ResourceLocation id) {
        if (item instanceof ArmorItem ai) return ai.getEquipmentSlot();
        String p = id.getPath();
        if (p.contains("helmet") || p.contains("mask") || p.contains("hat")) return EquipmentSlot.HEAD;
        if (p.contains("leggings") || p.contains("pants")) return EquipmentSlot.LEGS;
        if (p.contains("boots") || p.contains("shoes")) return EquipmentSlot.FEET;
        return EquipmentSlot.CHEST;
    }

    @Nullable
    public Spec find(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return null;
        Spec dp = datapackSpecs.get(id);
        if (dp != null) return dp;
        return configMap().get(id);
    }

    private static Map<ResourceLocation, Spec> configMap() {
        if (!ServerConfig.SPEC.isLoaded()) return Map.of();
        List<? extends String> l = ServerConfig.BALLISTIC_ARMOR.get();
        if (l != cachedConfigList) {
            Map<ResourceLocation, Spec> m = new HashMap<>();
            for (String s : l) {
                try {
                    String[] kv = s.split("=", 2);
                    ResourceLocation id = new ResourceLocation(kv[0].trim());
                    String[] v = kv[1].split(",");
                    int cls = Integer.parseInt(v[0].trim());
                    float ric = Float.parseFloat(v[1].trim());
                    float pen = Float.parseFloat(v[2].trim());
                    float blunt = Float.parseFloat(v[3].trim());
                    int dur = Math.max(1, Integer.parseInt(v[4].trim()));
                    m.put(id, new Spec(cls, ric, pen, blunt, cls >= 3, dur, defaultZonesForItem(id)));
                } catch (RuntimeException ignored) {
                }
            }
            configSpecs = Map.copyOf(m);
            cachedConfigList = l;
        }
        return configSpecs;
    }

    public static EquipmentSlot slotForPart(BodyPart part) {
        return switch (part.kind) {
            case HEAD -> EquipmentSlot.HEAD;
            case TORSO, ARM -> EquipmentSlot.CHEST;
            case LEG -> EquipmentSlot.LEGS;
            case FOOT -> EquipmentSlot.FEET;
        };
    }

    /** Остаток прочности [0..1] на конкретной зоне предмета. */
    public static double durabilityRatio(ItemStack stack, Spec spec, BodyPart part) {
        if (spec.durability() <= 0) return 0.0;
        int wear = zoneWear(stack, part);
        return Math.max(0.0, Math.min(1.0, (spec.durability() - wear) / (double) spec.durability()));
    }

    /** Худший износ по всем закрытым зонам предмета (для строки остатка в подсказке). */
    public static int maxZoneWear(ItemStack stack, Spec spec) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return 0;
        int legacy = tag.getInt(LEGACY_WEAR_TAG);
        if (!tag.contains(ZONE_WEAR_TAG, CompoundTag.TAG_COMPOUND)) return legacy;
        CompoundTag zw = tag.getCompound(ZONE_WEAR_TAG);
        int max = legacy;
        for (BodyPart p : spec.zones()) {
            max = Math.max(max, zw.getInt(p.id));
        }
        return max;
    }

    public static int zoneWear(ItemStack stack, BodyPart part) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return 0;
        if (tag.contains(ZONE_WEAR_TAG, CompoundTag.TAG_COMPOUND)) {
            CompoundTag zw = tag.getCompound(ZONE_WEAR_TAG);
            if (zw.contains(part.id)) return zw.getInt(part.id);
        }
        return tag.getInt(LEGACY_WEAR_TAG);
    }

    public static void addZoneWear(LivingEntity holder, ItemStack stack, Spec spec, BodyPart part, int amount) {
        if (amount <= 0 || stack.isEmpty()) return;
        if (holder instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().instabuild) return;
        CompoundTag root = stack.getOrCreateTag();
        CompoundTag zw = root.contains(ZONE_WEAR_TAG, CompoundTag.TAG_COMPOUND)
                ? root.getCompound(ZONE_WEAR_TAG) : new CompoundTag();
        int cur = zoneWear(stack, part);
        int next = Math.min(spec.durability(), cur + amount);
        zw.putInt(part.id, next);
        root.put(ZONE_WEAR_TAG, zw);
        // Поддерживаем старый ключ как максимум для обратной совместимости.
        if (next > root.getInt(LEGACY_WEAR_TAG)) root.putInt(LEGACY_WEAR_TAG, next);
    }
}
