package faygolover.rpmedicine.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;
import faygolover.rpmedicine.client.ClientState;

/**
 * Сервер → клиенты: каких конечностей у игрока не видно (ТЗ третьего этапа, п. 12). Биты — части тела
 * ({@code BodyPart.ordinal()}): отсутствует и без протеза, выше — коды протезов.
 * {@code sleeves} — чехлы под одежду ({@code Limbs.sleeveMask}).
 */
public record LimbsVisualPacket(int entityId, int mask, int sleeves) {
    public static void encode(LimbsVisualPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
        buf.writeInt(p.mask);
        buf.writeByte(p.sleeves);
    }

    public static LimbsVisualPacket decode(FriendlyByteBuf buf) {
        return new LimbsVisualPacket(buf.readVarInt(), buf.readInt(), buf.readByte());
    }

    public static void handle(LimbsVisualPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (p.mask == 0) ClientState.MISSING_LIMBS.remove(p.entityId);
            else ClientState.MISSING_LIMBS.put(p.entityId, p.mask);
            if (p.sleeves == 0) ClientState.SLEEVES.remove(p.entityId);
            else ClientState.SLEEVES.put(p.entityId, p.sleeves);
        }));
        ctx.get().setPacketHandled(true);
    }
}
