package faygolover.rpmedicine.network;

import faygolover.rpmedicine.server.VanillaEffects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Клиент → сервер: игрок раскрутил персонажа до порога (как в MGS3). Обороты считает клиент и шлёт пакет,
 * только когда дошёл до порога: 1 — закружилась голова, 2 — тошнит.
 */
public record SpinPacket(byte stage) {
    public static final byte DIZZY = 1, VOMIT = 2;

    public static void encode(SpinPacket p, FriendlyByteBuf buf) {
        buf.writeByte(p.stage);
    }

    public static SpinPacket decode(FriendlyByteBuf buf) {
        return new SpinPacket(buf.readByte());
    }

    public static void handle(SpinPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sp = ctx.get().getSender();
        if (sp != null) ctx.get().enqueueWork(() -> VanillaEffects.onSpin(sp, p.stage == VOMIT));
        ctx.get().setPacketHandled(true);
    }
}
