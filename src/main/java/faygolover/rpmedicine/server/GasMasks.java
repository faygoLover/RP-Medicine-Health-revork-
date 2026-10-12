package faygolover.rpmedicine.server;

import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.data.Matcher;
import faygolover.rpmedicine.integration.CuriosCompat;
import faygolover.rpmedicine.integration.Integrations;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Противогаз на пациенте (docs/11_anomalies.md): список предметов из конфига, слот головы и слоты Curios.
 * В противогазе вдыхаемый урон не проходит в лёгкие.
 */
public final class GasMasks {
    private GasMasks() {}

    private static List<? extends String> cachedList;
    private static Matcher<Item> matcher;

    private static Matcher<Item> matcher() {
        List<? extends String> list = ServerConfig.GAS_MASKS.get();
        if (list != cachedList) {
            matcher = Matcher.of(list.stream().map(String::valueOf).toList(), Registries.ITEM);
            cachedList = list;
        }
        return matcher;
    }

    public static boolean worn(LivingEntity e) {
        Matcher<Item> m = matcher();
        if (m.isEmpty()) return false;
        ItemStack head = e.getItemBySlot(EquipmentSlot.HEAD);
        if (!head.isEmpty() && m.matches(head.getItemHolder())) return true;
        return Integrations.curios()
                && CuriosCompat.wornIn(e, ServerConfig.GAS_MASK_CURIOS_SLOTS.get(), s -> m.matches(s.getItemHolder()));
    }
}
