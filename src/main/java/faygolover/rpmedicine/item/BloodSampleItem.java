package faygolover.rpmedicine.item;

import faygolover.rpmedicine.server.LabService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import faygolover.rpmedicine.client.ItemPoses;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.server.RpClock;
import java.util.function.Consumer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Пробирка крови пациента для лабораторного стола. */
public class BloodSampleItem extends Item implements Perishable.Item {
    public BloodSampleItem(Properties props) {
        super(props);
    }

    /** Испорчена: в тепле дольше срока (в термостате и холодильнике время стоит). */
    public static boolean spoiled(ItemStack st, long now) {
        return Perishable.spoiled(st, now, MedicalSettings.get().sampleSpoilWarmHours, Perishable.NO_LIMIT);
    }

    @Override
    public void inventoryTick(ItemStack st, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide) Perishable.inventoryTick(st, RpClock.now(level));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        String name = LabService.patientName(stack);
        tooltip.add(Component.translatable("rpmedicine.tooltip.sample_of", name != null ? name : "?").withStyle(ChatFormatting.GRAY));
        if (level != null && spoiled(stack, RpClock.now(level))) {
            tooltip.add(Component.translatable("rpmedicine.tooltip.sample_spoiled").withStyle(ChatFormatting.DARK_RED));
        } else if (level != null && Perishable.started(stack)) {
            long now = RpClock.now(level);
            tooltip.add(Perishable.shelfLine(Perishable.cold(stack), Perishable.warmTicks(stack, now), Perishable.ageTicks(stack, now),
                    MedicalSettings.get().sampleSpoilWarmHours, Perishable.NO_LIMIT));
        }
        tooltip.add(Component.translatable("item.rpmedicine.blood_sample.desc").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** 3D-модель пробирки (client/geo) — в руке и в инвентаре. */
    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(ItemPoses.EXTENSIONS);
    }
}
