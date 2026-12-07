package faygolover.rpmedicine.server;

import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.capability.MedicalNbt;
import faygolover.rpmedicine.core.Autopsy;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Тела мода Corpse после его удаления из сборки: сущность {@code corpse:corpse} читается как наш труп и переводится
 * при загрузке своего чанка. Вещи переносятся тегами как есть. Ран мод Corpse не хранил, причина смерти неизвестна.
 */
public final class OldCorpses {
    private OldCorpses() {}

    public static void onMissing(MissingMappingsEvent e) {
        for (var m : e.getMappings(ForgeRegistries.Keys.ENTITY_TYPES, "corpse")) {
            if (!m.getKey().getPath().equals("corpse")) continue;
            m.remap(ModEntities.CORPSE.get());
            RpMedicine.LOGGER.info("RP Medicine: тела мода Corpse станут трупами RP Medicine");
        }
    }

    public static boolean is(CompoundTag tag) {
        return tag.contains("Death", Tag.TAG_COMPOUND) && !tag.contains("Inv");
    }

    /** Копия тега в формате {@link faygolover.rpmedicine.entity.CorpseEntity}. */
    public static CompoundTag convert(CompoundTag old, @Nullable MinecraftServer server) {
        CompoundTag tag = old.copy();
        CompoundTag d = old.getCompound("Death");
        tag.remove("Death");
        ListTag[] slots = {d.getList("MainInventory", Tag.TAG_COMPOUND), d.getList("ArmorInventory", Tag.TAG_COMPOUND),
                d.getList("OffHandInventory", Tag.TAG_COMPOUND)};
        int[] from = {0, 36, 40}, size = {36, 4, 1};
        CompoundTag[] inv = new CompoundTag[BodyStubEntity.INV_SIZE];
        ListTag rest = d.getList("Items", Tag.TAG_COMPOUND).copy();
        for (int k = 0; k < slots.length; k++) {
            for (Tag t : slots[k]) {
                CompoundTag item = (CompoundTag) t;
                int i = item.getInt("Slot");
                if (i >= 0 && i < size[k] && inv[from[k] + i] == null) inv[from[k] + i] = item.copy();
                else rest.add(item.copy());
            }
        }
        // «Equipment» — только вид тела, эти вещи уже есть в ячейках. Вещи сверх ячеек: в свободные, потом отдельно.
        ListTag extra = new ListTag();
        for (Tag t : rest) {
            CompoundTag item = (CompoundTag) t;
            if (item.getString("id").equals("minecraft:air") || item.getByte("Count") <= 0) continue;
            int free = -1;
            for (int n = 0; n < 36 && free < 0; n++) if (inv[(n + 9) % 36] == null) free = (n + 9) % 36;
            if (free >= 0) {
                inv[free] = item.copy();
            } else {
                CompoundTag e = item.copy();
                e.putString("Id", "extra");
                e.putInt("Index", extra.size());
                extra.add(e);
            }
        }
        ListTag list = new ListTag();
        for (int i = 0; i < inv.length; i++) {
            if (inv[i] == null) continue;
            inv[i].putByte("Slot", (byte) i);
            list.add(inv[i]);
        }
        tag.put("Inv", list);
        tag.put("Curios", extra);
        if (d.hasUUID("PlayerUuid")) tag.putUUID("Owner", d.getUUID("PlayerUuid"));
        tag.putString("OwnerName", d.getString("PlayerName"));
        MedicalState m = new MedicalState(MedicalSettings.get());
        Autopsy.die(m);
        tag.put("Medical", MedicalNbt.write(m));
        tag.putString("Cause", "unknown");
        if (server != null) {
            double real = Math.max(0, System.currentTimeMillis() - d.getLong("Timestamp")) / 1000.0;
            tag.putDouble("DiedAt", RpClock.rpSeconds(server) - real * Math.max(1, RpCoreAPI.rpPerReal()));
        }
        RpMedicine.LOGGER.info("RP Medicine: тело мода Corpse переведено: {}, вещей {}, {}", d.getString("PlayerName"),
                list.size() + extra.size(), old.getList("Pos", Tag.TAG_DOUBLE));
        return tag;
    }
}
