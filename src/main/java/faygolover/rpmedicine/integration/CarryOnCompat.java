package faygolover.rpmedicine.integration;

import faygolover.rpmedicine.RpMedicine;
import net.minecraft.world.entity.player.Player;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Carry On: несёт ли игрок блок или существо. Руки у него при этом формально пустые, ноша лежит в синхронных данных
 * сущности. Без зависимости при сборке: {@code CarryOnDataManager.getCarryData(player).isCarrying()}.
 */
public final class CarryOnCompat {
    private CarryOnCompat() {}

    private static MethodHandle getData;
    private static MethodHandle isCarrying;
    private static boolean failed;

    public static boolean carrying(Player p) {
        if (failed || !Integrations.carryOn()) return false;
        try {
            if (getData == null) {
                Class<?> mgr = Class.forName("tschipp.carryon.common.carry.CarryOnDataManager");
                Class<?> data = Class.forName("tschipp.carryon.common.carry.CarryOnData");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                isCarrying = lookup.findVirtual(data, "isCarrying", MethodType.methodType(boolean.class));
                getData = lookup.findStatic(mgr, "getCarryData", MethodType.methodType(data, Player.class));
            }
            Object d = getData.invoke(p);
            return d != null && (boolean) isCarrying.invoke(d);
        } catch (Throwable t) {
            failed = true;
            RpMedicine.LOGGER.warn("RP Medicine: не удалось узнать у Carry On, несёт ли игрок что-то: {}", t.toString());
            return false;
        }
    }
}
