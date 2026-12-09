package faygolover.rpmedicine.integration.zc;

import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.data.ArmorRules;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * Подсказка брони из единого реестра {@link ArmorRules} (и {@code ballistic_armor}): уровень защиты,
 * снижение запреградного урона и пробития, а также остаток баллистической прочности по наиболее изношенной зоне.
 */
public final class ZcArmorTooltip {
    private ZcArmorTooltip() {}

    public static void add(ItemTooltipEvent e) {
        if (!ServerConfig.SPEC.isLoaded()) return;
        ItemStack stack = e.getItemStack();
        ArmorRules.Spec sp = ZcBallistic.spec(stack);
        if (sp == null || sp.armorClass() <= 0) return;
        List<Component> t = e.getToolTip();
        int at = Math.min(1, t.size());
        t.add(at++, line("tooltip.zerocontact.armor_protection", String.valueOf(sp.armorClass())));
        t.add(at++, line("tooltip.zerocontact.armor_blunt_reduction", percentOff(sp.bluntMult())));
        t.add(at++, line("tooltip.zerocontact.armor_penetrate_reduction", percentOff(sp.penetrateMult())));
        int wear = ArmorRules.maxZoneWear(stack, sp);
        int left = Math.max(0, sp.durability() - wear);
        t.add(at, left > 0
                ? Component.translatable("rpmedicine.tooltip.ballistic_left", left, sp.durability()).withStyle(ChatFormatting.GRAY)
                : Component.translatable("rpmedicine.tooltip.ballistic_worn").withStyle(ChatFormatting.RED));
    }

    private static Component line(String key, String value) {
        return Component.translatable(key).append(": ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(value).withStyle(ChatFormatting.YELLOW));
    }

    private static String percentOff(float mult) {
        return Math.round((1.0F - mult) * 100.0F) + "%";
    }
}
