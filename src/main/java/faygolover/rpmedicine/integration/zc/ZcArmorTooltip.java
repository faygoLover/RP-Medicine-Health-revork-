package faygolover.rpmedicine.integration.zc;

import faygolover.rpmedicine.config.ServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * Подсказка чужой брони из {@code ballistic_armor} (06.12): те же строки, что у предметов Zero Contact (уровень защиты,
 * снижение дробящего урона и пробития, его же ключи перевода), и остаток прочности защиты. Без них броня выглядела
 * так, будто баллистики нет. Значения берутся из серверного конфига (Forge присылает его клиенту при входе).
 */
public final class ZcArmorTooltip {
    private ZcArmorTooltip() {}

    public static void add(ItemTooltipEvent e) {
        if (!ServerConfig.SPEC.isLoaded()) return;
        ItemStack stack = e.getItemStack();
        ZcBallistic.Spec sp = ZcBallistic.spec(stack);
        if (sp == null) return;
        List<Component> t = e.getToolTip();
        int at = Math.min(1, t.size());
        t.add(at++, line("tooltip.zerocontact.armor_protection", String.valueOf(sp.cls())));
        t.add(at++, line("tooltip.zerocontact.armor_blunt_reduction", percentOff(sp.blunt())));
        t.add(at++, line("tooltip.zerocontact.armor_penetrate_reduction", percentOff(sp.penetrate())));
        int wear = stack.getTag() == null ? 0 : stack.getTag().getInt(ZcBallistic.WEAR);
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
