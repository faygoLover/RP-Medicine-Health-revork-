package faygolover.rpmedicine.item;

import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.core.MedicalSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import faygolover.rpmedicine.server.RpClock;
import net.minecraft.world.item.Item;

/**
 * Отнятая конечность (ТЗ третьего этапа, п. 6.1, 7.2): часть тела, чья, когда отнята. Пришить обратно
 * можно, пока не испортилась: вне холодильника — час, в холодильнике — несколько часов.
 */
public class SeveredLimbItem extends MedicalItem implements Perishable.Item {
    public SeveredLimbItem(Properties props) {
        super(props);
    }

    public static ItemStack create(Item item, Limbs.Cut cut, UUID owner, String ownerName, long gameTime) {
        ItemStack st = new ItemStack(item);
        var t = st.getOrCreateTag();
        t.putString("Part", cut.from().id);
        t.putString("To", cut.to().id);
        t.putUUID("Owner", owner);
        t.putString("OwnerName", ownerName);
        Perishable.start(st, gameTime);
        return st;
    }

    @Nullable
    public static BodyPart part(ItemStack st) {
        return st.hasTag() ? BodyPart.byId(st.getTag().getString("Part")).orElse(null) : null;
    }

    /** Отнятый кусок. У конечностей до 15 частей конца нет в данных — они целые, до кисти или стопы. */
    @Nullable
    public static Limbs.Cut cut(ItemStack st) {
        BodyPart from = part(st);
        if (from == null) return null;
        return new Limbs.Cut(from, BodyPart.byId(st.getTag().getString("To")).orElse(from.limb().get(from.isLimb() ? 2 : 0)));
    }

    public static boolean spoiled(ItemStack st, long now) {
        MedicalSettings s = MedicalSettings.get();
        return Perishable.spoiled(st, now, s.organSpoilWarmHours, s.limbReattachHours);
    }

    @Override
    public Component getName(ItemStack st) {
        BodyPart p = part(st);
        return p == null ? super.getName(st) : Component.translatable("item.rpmedicine.severed_limb.of", Component.translatable(p.cutKey()));
    }

    @Override
    public void inventoryTick(ItemStack st, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide) {
            Perishable.inventoryTick(st, RpClock.now(level));
            Perishable.markSpoiled(st, spoiled(st, RpClock.now(level)));
        }
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(st, level, tooltip, flag);
        if (st.hasTag() && st.getTag().contains("OwnerName"))
            tooltip.add(Component.translatable("rpmedicine.tooltip.limb_owner", st.getTag().getString("OwnerName")).withStyle(ChatFormatting.GRAY));
        if (level != null && spoiled(st, RpClock.now(level))) {
            tooltip.add(Component.translatable("rpmedicine.tooltip.organ_spoiled").withStyle(ChatFormatting.DARK_RED));
        } else if (level != null && Perishable.started(st)) {
            var s = MedicalSettings.get();
            long now = RpClock.now(level);
            tooltip.add(Perishable.shelfLine(Perishable.cold(st), Perishable.warmTicks(st, now), Perishable.ageTicks(st, now),
                    s.organSpoilWarmHours, s.limbReattachHours));
        }
    }
}
