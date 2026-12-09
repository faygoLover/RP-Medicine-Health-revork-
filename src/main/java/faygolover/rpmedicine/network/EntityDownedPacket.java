package faygolover.rpmedicine.network;

import faygolover.rpmedicine.client.ClientHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Сервер → клиенты рядом: игрок лежит или встал, лежит ли на койке и серверный угол разворота лежащего тела. */
public record EntityDownedPacket(int entityId, boolean down, boolean onBed, byte bedQuarter, boolean crawl, float lyingYaw) {
    public EntityDownedPacket(int entityId, boolean down, boolean onBed) {
        this(entityId, down, onBed, (byte) 0, false, Float.NaN);
    }

    public EntityDownedPacket(int entityId, boolean down, boolean onBed, byte bedQuarter) {
        this(entityId, down, onBed, bedQuarter, false, Float.NaN);
    }

    public EntityDownedPacket(int entityId, boolean down, boolean onBed, byte bedQuarter, boolean crawl) {
        this(entityId, down, onBed, bedQuarter, crawl, Float.NaN);
    }

    public static void encode(EntityDownedPacket p, FriendlyByteBuf buf) {
        boolean hasYaw = !Float.isNaN(p.lyingYaw);
        buf.writeVarInt(p.entityId);
        buf.writeByte((p.down ? 1 : 0) | (p.onBed ? 2 : 0) | ((p.bedQuarter & 3) << 2) | (p.crawl ? 16 : 0) | (hasYaw ? 32 : 0));
        if (hasYaw) buf.writeFloat(p.lyingYaw);
    }

    public static EntityDownedPacket decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        int flags = buf.readByte();
        float yaw = (flags & 32) != 0 ? buf.readFloat() : Float.NaN;
        return new EntityDownedPacket(id, (flags & 1) != 0, (flags & 2) != 0,
                (byte) ((flags >> 2) & 3), (flags & 16) != 0, yaw);
    }

    public static void handle(EntityDownedPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandlers.onEntityDowned(p)));
        ctx.get().setPacketHandled(true);
    }
}
