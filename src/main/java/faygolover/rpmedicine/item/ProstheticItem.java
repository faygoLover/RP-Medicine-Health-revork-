package faygolover.rpmedicine.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.BodyPartState.Prosthesis;
import faygolover.rpmedicine.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Протез (ТЗ третьего этапа, п. 6.2): ставит медик на зажившую культю, снимается на панели. */
public class ProstheticItem extends MedicalItem {
    public final Prosthesis type;
    /** Деревянная нога в руке бьёт как деревянный топор: урон 7, скорость 0,8 (замечание 12.10). Копать ей нельзя. */
    private final Multimap<Attribute, AttributeModifier> club;

    public ProstheticItem(Prosthesis type, Properties props) {
        super(props);
        this.type = type;
        this.club = type != Prosthesis.PEG_LEG ? null : ImmutableMultimap.of(
                Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Peg leg", 6.0, AttributeModifier.Operation.ADDITION),
                Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Peg leg", -3.2, AttributeModifier.Operation.ADDITION));
    }

    /** Прочность снятого протеза 0–100; нет метки — новый. */
    private static final String DURABILITY = "RpmProsthesisDurability";

    public static double durability(ItemStack st) {
        return st.getTag() != null && st.getTag().contains(DURABILITY) ? st.getTag().getFloat(DURABILITY) : 100.0;
    }

    /** Предмет снятого протеза с его износом; сломанный или пустой — ничего. */
    public static ItemStack removed(BodyPartState ps) {
        if (ps.prosthesisBroken()) return ItemStack.EMPTY;
        ItemStack st = switch (ps.prosthesis) {
            case NONE -> ItemStack.EMPTY;
            case FOOT -> new ItemStack(ModItems.PROSTHETIC_FOOT.get());
            case PEG_LEG -> new ItemStack(ModItems.PEG_LEG.get());
            case HOOK -> new ItemStack(ModItems.PROSTHETIC_HOOK.get());
            case MANNEQUIN_LEG -> new ItemStack(ModItems.MANNEQUIN_LEG.get());
            case MANNEQUIN_ARM -> new ItemStack(ModItems.MANNEQUIN_ARM.get());
            case MECHANICAL_LEG -> new ItemStack(ModItems.MECHANICAL_LEG.get());
            case MECHANICAL_ARM -> new ItemStack(ModItems.MECHANICAL_ARM.get());
            case MODERN_LEG -> new ItemStack(ModItems.MODERN_LEG.get());
            case MODERN_ARM -> new ItemStack(ModItems.MODERN_ARM.get());
        };
        if (!st.isEmpty() && ps.prosthesisDurability < 100) st.getOrCreateTag().putFloat(DURABILITY, (float) ps.prosthesisDurability);
        return st;
    }

    /** Снять протез с культи: сам протез и чехол, если был. Сломанный не возвращается. */
    public static List<ItemStack> takeOff(BodyPartState ps) {
        List<ItemStack> out = new ArrayList<>();
        ItemStack st = removed(ps);
        if (!st.isEmpty()) {
            out.add(st);
            if (ps.prosthesisCovered) out.add(new ItemStack(ModItems.PROSTHETIC_COVER.get()));
            if (ps.prosthesisSleeve) out.add(new ItemStack(ModItems.PROSTHETIC_SLEEVE.get()));
        }
        ps.prosthesis = Prosthesis.NONE;
        ps.prosthesisDurability = 100.0;
        ps.prosthesisCovered = false;
        ps.prosthesisSleeve = false;
        return out;
    }

    @Override
    public boolean isBarVisible(ItemStack st) {
        return durability(st) < 100;
    }

    @Override
    public int getBarWidth(ItemStack st) {
        return Math.max(1, (int) Math.round(13 * durability(st) / 100));
    }

    @Override
    public int getBarColor(ItemStack st) {
        return Mth.hsvToRgb((float) (durability(st) / 300), 1, 1);
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(st, level, tooltip, flag);
        if (durability(st) < 100)
            tooltip.add(Component.translatable("rpmedicine.tooltip.prosthesis_durability", Math.max(1, Math.round(durability(st))))
                    .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    @SuppressWarnings("deprecation")
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return club != null && slot == EquipmentSlot.MAINHAND ? club : super.getDefaultAttributeModifiers(slot);
    }
}
