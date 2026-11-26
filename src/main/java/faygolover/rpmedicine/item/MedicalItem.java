package faygolover.rpmedicine.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import faygolover.rpmedicine.client.ItemPoses;
import faygolover.rpmedicine.hospital.IvStandBlockEntity;
import faygolover.rpmedicine.registry.ModItems;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * Медицинский предмет. Применение (ПКМ по себе или по игроку, перетаскивание на панели) обрабатывает
 * {@code TreatmentManager} через события — так же работают и чужие предметы-аналоги из датапака.
 */
public class MedicalItem extends Item {
    public MedicalItem(Properties props) {
        super(props);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        // Описание и строки по навыку добавляет ItemTooltips (сразу под названием); здесь — состояние этого предмета.
        // Износ перчаток и маски (замечание 09.10, И38).
        if (Wear.dirty(stack))
            tooltip.add(Component.translatable(stack.is(ModItems.SURGICAL_MASK.get())
                    ? "rpmedicine.tooltip.mask_dirty" : "rpmedicine.tooltip.gloves_dirty").withStyle(ChatFormatting.RED));
        // Начатый пакет капельницы: остаток и добавленный препарат.
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(IvStandBlockEntity.ML))
            tooltip.add(Component.translatable("rpmedicine.tooltip.bag_left", Math.round(tag.getFloat(IvStandBlockEntity.ML)))
                    .withStyle(ChatFormatting.DARK_GRAY));
        if (tag != null && tag.contains(IvStandBlockEntity.ADD))
            tooltip.add(Component.translatable("rpmedicine.tooltip.bag_drug", FilledSyringeItem.drugName(
                    tag.getString(IvStandBlockEntity.ADD)),
                    String.format(Locale.ROOT, "%.1f", tag.getFloat(IvStandBlockEntity.ADD_DOSES)
                            * Dosing.mlPerDose(tag.getString(IvStandBlockEntity.ADD))).replace('.', ','))
                    .withStyle(ChatFormatting.GOLD));
        if (stack.isDamageableItem()) {
            int left = stack.getMaxDamage() - stack.getDamageValue();
            if (ModItems.isPen(stack) || ModItems.isVial(stack)) {
                // Остаток в мл (объём и мл на дозу — Dosing); полоса прочности — остаток (решения, п. 1.16).
                String ml = String.format(Locale.ROOT, "%.1f", ModItems.remainingMl(stack)).replace('.', ',');
                tooltip.add(Component.translatable(ModItems.isPen(stack) ? "rpmedicine.tooltip.pen_doses"
                        : "rpmedicine.tooltip.vial_doses", ml, stack.getMaxDamage() / 10).withStyle(ChatFormatting.DARK_GRAY));
                String label = getDescriptionId() + ".label";
                if (Language.getInstance().has(label))
                    tooltip.add(Component.translatable(label).withStyle(ChatFormatting.DARK_AQUA));
            } else {
                tooltip.add(Component.translatable("rpmedicine.tooltip.charges", left).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }

    /** Начатую до 26.11 ручку или флакон пересчитать в новые мл (те же дозы). */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && stack.getDamageValue() > 0 && ModItems.needsDoseMigration(stack)) ModItems.normalizeDoses(stack);
    }

    /** 3D-модель в руке (если для предмета она есть в rpgeo/items.json) — {@code GeoItemRenderer}. */
    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        // 3D-модели и хват двумя руками — клиентский класс.
        consumer.accept(ItemPoses.EXTENSIONS);
    }
}
