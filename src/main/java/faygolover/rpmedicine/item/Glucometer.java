package faygolover.rpmedicine.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Экран глюкометра (замечание 12.10, Г7): в покое «-.-», после замера 30 с — сахар, округлённый до целого
 * (ниже 1 — LO, выше 33 — HI). Точное число по-прежнему приходит в чат. Модели — glucometer_1…35 по предикату
 * {@code rpmedicine:reading} (scripts/item_models.py).
 */
public final class Glucometer {
    public static final String READING = "GlucoseReading";
    public static final String AT = "GlucoseAt";
    public static final int SHOW_TICKS = 30 * 20;

    private Glucometer() {
    }

    /** Код экрана: 1–33 — ммоль/л, 34 — LO, 35 — HI. */
    public static int code(double sugar) {
        long r = Math.round(sugar);
        if (r < 1) return 34;
        if (r > 33) return 35;
        return (int) r;
    }

    public static void show(ItemStack stack, double sugar, long gameTime) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(READING, code(sugar));
        tag.putLong(AT, gameTime);
    }

    /** Значение предиката модели: 0 — «-.-», иначе (код + 0,5) / 100. */
    public static float display(ItemStack stack, long gameTime) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(READING)) return 0f;
        long age = gameTime - tag.getLong(AT);
        if (age < 0 || age > SHOW_TICKS) return 0f;
        return (tag.getInt(READING) + 0.5f) / 100f;
    }
}
