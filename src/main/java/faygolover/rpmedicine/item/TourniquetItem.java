package faygolover.rpmedicine.item;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Турникет и жгут Эсмарха. Кроме обычного применения, медик 10-го уровня может затянуть жгут на шее себе —
 * только перетащив его в слот головы (замечание 35); дальше {@link faygolover.rpmedicine.server.NeckTourniquet}.
 */
public class TourniquetItem extends MedicalItem {
    public TourniquetItem(Properties props) {
        super(props);
    }

    @Override
    public boolean canEquip(ItemStack stack, EquipmentSlot slot, Entity entity) {
        if (slot == EquipmentSlot.HEAD && entity instanceof Player p) return faygolover.rpmedicine.server.NeckTourniquet.canWear(p);
        return super.canEquip(stack, slot, entity);
    }
}
