package faygolover.rpmedicine.integration;

import faygolover.rpmedicine.RpMedicine;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Method;

/**
 * Cuffed (наручники, верёвки): связан ли игрок. Без зависимости при сборке — через его API рефлексией:
 * {@code CuffedAPI.Capabilities.getRestrainableCapability(player).isRestrained()}.
 */
final class CuffedCompat {
    private CuffedCompat() {}

    private static Method getCap;
    private static Method isRestrained;
    private static boolean failed;

    static boolean restrained(Player p) {
        if (failed) return false;
        try {
            if (getCap == null) {
                Class<?> api = Class.forName("com.lazrproductions.cuffed.api.CuffedAPI$Capabilities");
                getCap = api.getMethod("getRestrainableCapability", Player.class);
                isRestrained = Class.forName("com.lazrproductions.cuffed.cap.base.IRestrainableCapability").getMethod("isRestrained");
            }
            Object cap = getCap.invoke(null, p);
            return cap != null && (Boolean) isRestrained.invoke(cap);
        } catch (Throwable t) {
            failed = true;
            RpMedicine.LOGGER.warn("RP Medicine: не удалось узнать у Cuffed, связан ли игрок: {}", t.toString());
            return false;
        }
    }
}
