package faygolover.rpmedicine.client;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.item.Dosing;
import faygolover.rpmedicine.network.ItemInfoPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Подсказка медицинского предмета: под названием короткое описание ({@code item.<ns>.<id>.desc}), затем строки,
 * которые видит медик с нужным уровнем ({@code item.<ns>.<id>.info.<уровень>.<номер>}, тексты — scripts/texts.py),
 * в конце — бледно-красная строка «Медицина N+», только если уровня не хватает. Остаток использований пишет сам
 * предмет ({@code MedicalItem}). Работает и для чужих предметов-аналогов из датапака.
 */
@Mod.EventBusSubscriber(modid = RpMedicine.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ItemTooltips {
    private ItemTooltips() {}

    private static final Style INFO_STYLE = Style.EMPTY.withColor(TextColor.fromRgb(0x9AAAB2));
    private static final Style LEVEL_STYLE = Style.EMPTY.withColor(TextColor.fromRgb(0xE08484));

    private static volatile Map<ResourceLocation, ItemInfoPacket.Info> INFO = Map.of();

    public static void set(ItemInfoPacket p) {
        Map<ResourceLocation, ItemInfoPacket.Info> m = new HashMap<>();
        for (ItemInfoPacket.Info i : p.items()) m.put(i.item(), i);
        INFO = Map.copyOf(m);
    }

    /** Действие предмета по правилам сервера; null — не медицинский. */
    @org.jetbrains.annotations.Nullable
    public static faygolover.rpmedicine.core.TreatmentAction action(net.minecraft.world.item.ItemStack st) {
        ItemInfoPacket.Info info = INFO.get(ForgeRegistries.ITEMS.getKey(st.getItem()));
        return info == null ? null : faygolover.rpmedicine.core.TreatmentAction.byId(info.action()).orElse(null);
    }

    /** Свой уровень медицины; в творческом режиме — всё видно. */
    private static int level() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.isCreative()) return 10;
        return ClientState.self.medLevel;
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent e) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(e.getItemStack().getItem());
        if (id == null) return;
        if (faygolover.rpmedicine.integration.Integrations.zeroContact()) faygolover.rpmedicine.integration.zc.ZcArmorTooltip.add(e);
        ItemInfoPacket.Info info = INFO.get(id);
        boolean analog = info != null && info.analogOf() != null;
        ResourceLocation ourId = analog ? info.analogOf() : id;
        if (!RpMedicine.MODID.equals(ourId.getNamespace())) return;
        Language lang = Language.getInstance();
        List<Component> t = e.getToolTip();
        int lvl = level();
        String base = "item." + ourId.getNamespace() + "." + ourId.getPath();
        int at = Math.min(1, t.size());
        if (analog) {
            Item ours = ForgeRegistries.ITEMS.getValue(ourId);
            if (ours != null) t.add(at++, Component.translatable("rpmedicine.tooltip.analog", Component.translatable(ours.getDescriptionId()))
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
        if (lang.has(base + ".desc")) t.add(at++, Component.translatable(base + ".desc").withStyle(ChatFormatting.GRAY));
        for (int l = 0; l <= lvl; l++) {
            for (int n = 1; n <= 9; n++) {
                String key = base + ".info." + l + "." + n;
                if (!lang.has(key)) break;
                t.add(at++, Component.translatable(key).withStyle(INFO_STYLE));
            }
        }
        // Ручки и флаконы с выбором объёма: сколько мл на 70 кг — тому, кто умеет выбирать объём (Dosing, 26.11).
        Dosing.Spec dosing = Dosing.spec(ourId.getPath());
        if (dosing != null && dosing.choose() && dosing.mlPerDose() > 1 && lvl >= MedicalSettings.get().dosingMinLevel)
            t.add(at++, Component.translatable("rpmedicine.tooltip.per_70kg",
                    String.format(java.util.Locale.ROOT, "%.1f", dosing.mlPerDose()).replace(".0", "").replace('.', ',')).withStyle(INFO_STYLE));
        if (info != null && lvl < info.minLevel())
            t.add(Component.translatable("rpmedicine.tooltip.level", info.minLevel()).withStyle(LEVEL_STYLE));
    }
}
