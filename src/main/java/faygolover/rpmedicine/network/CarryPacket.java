package faygolover.rpmedicine.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Сервер → клиенты рядом: кто кого тащит волоком (замечание 24) — медик развёрнут к телу и тянет к нему руки,
 * тело лежит головой к медику. {@code carriedId} −1 — отпустил.
 */
public record CarryPacket(int carrierId, int carriedId) {
    public static void encode(CarryPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.carrierId);
        buf.writeVarInt(p.carriedId + 1);
    }

    public static CarryPacket decode(FriendlyByteBuf buf) {
        return new CarryPacket(buf.readVarInt(), buf.readVarInt() - 1);
    }

    public static void handle(CarryPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (p.carriedId() >= 0) faygolover.rpmedicine.client.ClientState.CARRYING.put(p.carrierId(), p.carriedId());
            else faygolover.rpmedicine.client.ClientState.CARRYING.remove(p.carrierId());
        }));
        ctx.get().setPacketHandled(true);
    }
}
