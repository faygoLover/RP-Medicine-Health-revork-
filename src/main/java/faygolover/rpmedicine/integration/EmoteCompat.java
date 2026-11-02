package faygolover.rpmedicine.integration;

import faygolover.rpmedicine.RpMedicine;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;

/**
 * Emotecraft (Ж6, 02.11): кого тащат волоком, кто в кресле, на каталке, на койке или столе — без эмоций. Сервер
 * Emotecraft сам снимает эмоцию только в позах лёжа и плавания; в кресле и на каталке поза обычная, а клиент лежачего
 * у нас рисует его из позы стоя и разрешает эмоцию. Здесь сервер останавливает её (стоп уходит всем и самому игроку).
 * Эмоции, включённые ГМом принудительно, не трогаем. Через рефлексию: без Emotecraft молчит.
 */
public final class EmoteCompat {
    private EmoteCompat() {}

    private static MethodHandle played, forced, set;
    private static boolean ready, broken;

    private static boolean init() {
        if (ready || broken) return ready;
        broken = true;
        if (!ModList.get().isLoaded("emotecraft")) return false;
        try {
            Class<?> api = Class.forName("io.github.kosmx.emotes.api.events.server.ServerEmoteAPI");
            Class<?> anim = Class.forName("dev.kosmx.playerAnim.core.data.KeyframeAnimation");
            Class<?> pair = Class.forName("dev.kosmx.playerAnim.core.util.Pair");
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            played = l.findStatic(api, "getPlayedEmote", MethodType.methodType(pair, UUID.class));
            forced = l.findStatic(api, "isForcedEmote", MethodType.methodType(boolean.class, UUID.class));
            set = l.findStatic(api, "setPlayerPlayingEmote", MethodType.methodType(void.class, UUID.class, anim));
            ready = true;
            broken = false;
        } catch (Throwable t) {
            RpMedicine.LOGGER.warn("RP Medicine: Emotecraft не подключился, эмоции у лежачих не снимаются: {}", t.toString());
        }
        return ready;
    }

    /** Остановить эмоцию игрока, если она играет и не принудительная. */
    public static void stop(ServerPlayer sp) {
        if (!init()) return;
        UUID id = sp.getUUID();
        try {
            if (played.invoke(id) == null || (boolean) forced.invoke(id)) return;
            set.invoke(id, null);
        } catch (Throwable t) {
            ready = false;
            broken = true;
            RpMedicine.LOGGER.warn("RP Medicine: снять эмоцию Emotecraft не вышло, больше не пробуем: {}", t.toString());
        }
    }
}
