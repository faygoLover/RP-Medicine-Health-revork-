package faygolover.rpmedicine.integration;

import faygolover.rpmedicine.RpMedicine;
import net.minecraft.world.entity.player.Player;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Cuffed (наручники, верёвки): связан ли игрок. Без зависимости при сборке — через его API:
 * {@code CuffedAPI.Capabilities.getRestrainableCapability(player).isRestrained()}. Методы ищем через MethodHandles,
 * а не getMethod: рефлексия грузит типы всех методов интерфейса, а у него есть renderOverlay(GuiGraphics) —
 * на выделенном сервере это падает.
 */
final class CuffedCompat {
    private CuffedCompat() {}

    private static MethodHandle getCap;
    private static MethodHandle isRestrained;
    private static boolean failed;

    static boolean restrained(Player p) {
        if (failed) return false;
        try {
            if (getCap == null) {
                Class<?> cap = Class.forName("com.lazrproductions.cuffed.cap.base.IRestrainableCapability");
                Class<?> api = Class.forName("com.lazrproductions.cuffed.api.CuffedAPI$Capabilities");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                isRestrained = lookup.findVirtual(cap, "isRestrained", MethodType.methodType(boolean.class));
                getCap = lookup.findStatic(api, "getRestrainableCapability", MethodType.methodType(cap, Player.class));
            }
            Object cap = getCap.invoke(p);
            return cap != null && (boolean) isRestrained.invoke(cap);
        } catch (Throwable t) {
            failed = true;
            RpMedicine.LOGGER.warn("RP Medicine: не удалось узнать у Cuffed, связан ли игрок: {}", t.toString());
            return false;
        }
    }
}
