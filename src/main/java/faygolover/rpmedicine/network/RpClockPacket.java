package faygolover.rpmedicine.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;
import faygolover.rpmedicine.client.ClientHandlers;

/** Сервер → клиент: часы времени RP для сроков годности ({@link faygolover.rpmedicine.server.RpClock}). */
public record RpClockPacket(long stopped, boolean running) {
    public static void encode(RpClockPacket p, FriendlyByteBuf buf) {
        buf.writeVarLong(p.stopped);
        buf.writeBoolean(p.running);
    }

    public static RpClockPacket decode(FriendlyByteBuf buf) {
        return new RpClockPacket(buf.readVarLong(), buf.readBoolean());
    }

    public static void handle(RpClockPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandlers.rpClock(p.stopped, p.running)));
        ctx.get().setPacketHandled(true);
    }
}
