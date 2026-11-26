package faygolover.rpmedicine.item;

import faygolover.rpmedicine.core.Drug;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import faygolover.rpmedicine.data.DrugRules;
import faygolover.rpmedicine.registry.ModItems;
import net.minecraft.ChatFormatting;

/** Шприц, набранный из флакона (решения, п. 1.16): препарат, объём в мл и сколько мл в стандартной дозе (Dosing). */
public class FilledSyringeItem extends MedicalItem {
    private static final String DRUG = "Drug";
    private static final String ML = "Ml";
    private static final String ML_PER_DOSE = "MlPerDose";

    public FilledSyringeItem(Properties props) {
        super(props);
    }

    public static ItemStack of(String drug, double ml, double mlPerDose) {
        ItemStack st = new ItemStack(ModItems.FILLED_SYRINGE.get());
        CompoundTag t = st.getOrCreateTag();
        t.putString(DRUG, drug);
        t.putFloat(ML, (float) ml);
        t.putFloat(ML_PER_DOSE, (float) mlPerDose);
        return st;
    }

    /** Сколько стандартных доз в шприце; набранный до 26.11 — 1 мл = 1 доза. */
    public static double doses(ItemStack st) {
        CompoundTag t = st.getTag();
        double per = t != null && t.contains(ML_PER_DOSE) ? t.getFloat(ML_PER_DOSE) : 1.0;
        return ml(st) / Math.max(0.1, per);
    }

    @Nullable
    public static String drug(ItemStack st) {
        CompoundTag t = st.getTag();
        return t != null && t.contains(DRUG) ? t.getString(DRUG) : null;
    }

    public static double ml(ItemStack st) {
        CompoundTag t = st.getTag();
        return t != null ? t.getFloat(ML) : 0;
    }

    @Nullable
    public static Drug drugOf(ItemStack st) {
        String id = drug(st);
        return id == null ? null : DrugRules.byId(id);
    }

    /** Предмет флакона этого препарата — для названия. */
    public static Component drugName(String id) {
        int c = id.indexOf(':');
        return Component.translatable("item." + (c < 0 ? "rpmedicine" : id.substring(0, c)) + "." + (c < 0 ? id : id.substring(c + 1)));
    }

    @Override
    public Component getName(ItemStack st) {
        String id = drug(st);
        if (id == null) return super.getName(st);
        return Component.translatable("item.rpmedicine.filled_syringe.named", drugName(id),
                String.format(Locale.ROOT, "%.1f", ml(st)).replace('.', ','));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
    }
}
