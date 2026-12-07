package faygolover.rpmedicine.server;

import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.network.RpClockPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Часы времени RP ({@code /rptime} RP Core) для сроков годности: органы, конечности, пакеты крови, пробирки. Это
 * время мира в тиках минус всё время, пока время RP стояло, — пока стоит, порча не идёт. Без механики {@code /rptime}
 * (выключена в конфиге Core) часы совпадают со временем мира, так что старые предметы считаются как раньше.
 * Сколько простояло — хранится в мире; клиенту (подсказки, иконки «испорчено») приходит {@link RpClockPacket}.
 */
public final class RpClock extends SavedData {
    private static final String NAME = "rpmedicine_rptime";

    /** Сколько тиков время RP стояло за всю жизнь мира. */
    private long stopped;
    /** Сколько RP-секунд прошло в мире: ход суток, /time speed, прокрутка. По ним считается время смерти. */
    private double rpSeconds;

    /** Сервер: идёт ли время в прошлом тике (чтобы разослать смену). */
    private static boolean lastRunning = true;

    /** Клиент: что прислал сервер и когда (по времени мира клиента). */
    private static long clientStopped;
    private static boolean clientRunning = true;
    private static long clientAt;

    private static RpClock get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RpClock::load, RpClock::new, NAME);
    }

    private static RpClock load(CompoundTag tag) {
        RpClock c = new RpClock();
        c.stopped = tag.getLong("Stopped");
        c.rpSeconds = tag.getDouble("RpSeconds");
        return c;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLong("Stopped", stopped);
        tag.putDouble("RpSeconds", rpSeconds);
        return tag;
    }

    /** Время RP в тиках — вместо {@code level.getGameTime()} для всего, что портится. */
    public static long now(Level level) {
        long gt = level.getGameTime();
        if (level.isClientSide) return clientRunning ? gt - clientStopped : clientAt - clientStopped;
        MinecraftServer server = level.getServer();
        return server == null ? gt : gt - get(server).stopped;
    }

    /** RP-секунды мира. Сервер. */
    public static double rpSeconds(MinecraftServer server) {
        return get(server).rpSeconds;
    }

    /** Время RP прокрутили для всех. */
    static void skip(MinecraftServer server, double seconds) {
        RpClock c = get(server);
        c.rpSeconds += seconds;
        c.setDirty();
    }

    /** Конец тика сервера: пока время стоит — копить; сменилось — сказать клиентам. */
    public static void tick(MinecraftServer server) {
        boolean running = RpCoreAPI.timeRunning();
        RpClock c = get(server);
        if (!running) c.stopped++;
        else c.rpSeconds += RpCoreAPI.rpPerReal() / 20;
        c.setDirty();
        if (running != lastRunning) {
            lastRunning = running;
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) Network.send(sp, new RpClockPacket(c.stopped, running));
        }
    }

    public static void onLogin(ServerPlayer sp) {
        Network.send(sp, new RpClockPacket(get(sp.server).stopped, RpCoreAPI.timeRunning()));
    }

    public static void onServerStopped() {
        lastRunning = true;
    }

    /** Клиент: пришло состояние часов; {@code clientGameTime} — время мира клиента в этот момент. */
    public static void onClientSync(long stopped, boolean running, long clientGameTime) {
        clientStopped = stopped;
        clientRunning = running;
        clientAt = clientGameTime;
    }
}
