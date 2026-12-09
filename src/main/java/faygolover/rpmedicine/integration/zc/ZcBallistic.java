package faygolover.rpmedicine.integration.zc;

import faygolover.rpmedicine.data.ArmorRules;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Обёртка совместимости над единым реестром {@link ArmorRules} (ранее считала чужую броню через Zero Contact).
 * Оставлена для подсказок предметов ({@link ZcArmorTooltip}) и чтения параметров брони вне Zero Contact.
 */
public final class ZcBallistic {
    private ZcBallistic() {}

    public static final String WEAR = ArmorRules.LEGACY_WEAR_TAG;

    @Nullable
    public static ArmorRules.Spec spec(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (faygolover.rpmedicine.integration.Integrations.zeroContact() && ZcCompat.isZcCombatItem(stack)) return null;
        return ArmorRules.INSTANCE.find(stack);
    }
}
