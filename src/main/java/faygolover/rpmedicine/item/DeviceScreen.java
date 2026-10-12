package faygolover.rpmedicine.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Экран прибора (замечания 12.10, Г7 и Т2): в покое «-.-», после замера 30 с — результат. Точное число по-прежнему
 * приходит в чат. Модели {@code <прибор>_<код>} выбирает предикат {@code rpmedicine:reading} (scripts/item_models.py,
 * {@code screen_variants}).
 * <ul>
 *   <li>Глюкометр: сахар, округлённый до целого — коды 1–33, 34 — LO, 35 — HI.</li>
 *   <li>Термометр: температура с десятыми, 32,0–42,9 °C — коды 1–110, 111 — LO, 112 — HI.</li>
 * </ul>
 */
public final class DeviceScreen {
    public static final String CODE = "ScreenCode";
    public static final String AT = "ScreenAt";
    public static final int SHOW_TICKS = 30 * 20;

    private DeviceScreen() {
    }

    public static int glucose(double sugar) {
        long r = Math.round(sugar);
        if (r < 1) return 34;
        if (r > 33) return 35;
        return (int) r;
    }

    public static int temperature(double celsius) {
        long t = Math.round(celsius * 10);
        if (t < 320) return 111;
        if (t > 429) return 112;
        return (int) (t - 319);
    }

    public static void show(ItemStack stack, int code, long gameTime) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(CODE, code);
        tag.putLong(AT, gameTime);
    }

    /** Значение предиката модели: 0 — «-.-», иначе (код + 0,5) / 1000. */
    public static float display(ItemStack stack, long gameTime) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(CODE)) return 0f;
        long age = gameTime - tag.getLong(AT);
        if (age < 0 || age > SHOW_TICKS) return 0f;
        return (tag.getInt(CODE) + 0.5f) / 1000f;
    }
}
