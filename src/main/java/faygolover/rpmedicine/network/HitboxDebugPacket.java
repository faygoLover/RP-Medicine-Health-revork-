package faygolover.rpmedicine.network;

import faygolover.rpcore.api.hitbox.Obb;
import faygolover.rpmedicine.client.render.HitboxDebugRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Сервер → ведущий (при включённом {@code /rpmedicine hitboxes}): точные серверные коробки 11-боксового скелета
 * ближайших пациентов для визуальной сверки поз на экране. Пустой список при {@code enabled == false} выключает показ.
 */
public record HitboxDebugPacket(boolean enabled, List<WireBox> boxes) {
    public record WireBox(byte partOrdinal, Obb obb) {}

    public static void encode(HitboxDebugPacket p, FriendlyByteBuf buf) {
        buf.writeBoolean(p.enabled);
        buf.writeVarInt(p.boxes.size());
        for (WireBox wb : p.boxes) {
            buf.writeByte(wb.partOrdinal);
            Obb o = wb.obb;
            buf.writeFloat((float) o.cx); buf.writeFloat((float) o.cy); buf.writeFloat((float) o.cz);
            buf.writeFloat((float) o.rx); buf.writeFloat((float) o.ry); buf.writeFloat((float) o.rz);
            buf.writeFloat((float) o.ux); buf.writeFloat((float) o.uy); buf.writeFloat((float) o.uz);
            buf.writeFloat((float) o.fx); buf.writeFloat((float) o.fy); buf.writeFloat((float) o.fz);
            buf.writeFloat((float) o.hx); buf.writeFloat((float) o.hy); buf.writeFloat((float) o.hz);
        }
    }

    public static HitboxDebugPacket decode(FriendlyByteBuf buf) {
        boolean en = buf.readBoolean();
        int n = Math.min(2048, Math.max(0, buf.readVarInt()));
        List<WireBox> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            byte ord = buf.readByte();
            Obb o = new Obb(
                    buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat()
            );
            list.add(new WireBox(ord, o));
        }
        return new HitboxDebugPacket(en, list);
    }

    public static void handle(HitboxDebugPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> HitboxDebugRenderer.receive(p)));
        ctx.get().setPacketHandled(true);
    }
}
