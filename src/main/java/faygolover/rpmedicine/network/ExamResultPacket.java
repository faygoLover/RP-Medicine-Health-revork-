package faygolover.rpmedicine.network;

import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.core.Organ;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import faygolover.rpmedicine.client.ClientHandlers;
import java.util.Arrays;

/**
 * Сервер → клиент: результат осмотра для панели. Строки уже отфильтрованы по уровню медицины
 * осматривающего — цифр и скрытого состояния здесь нет.
 *
 * @param removable по частям: биты 1 — повязка, 2 — жгут, 4 — шина, 8 — окклюзионная наклейка, 16 — вправить вывих
 * @param downState 0 — на ногах, 1 — обморок, 2 — нокдаун, 3 — клиническая смерть, {@link #DEAD} — труп
 * @param bars      состояние частей 0–100 (целостность), как видит осматривающий
 * @param overall   общий запас 0–100
 * @param numbers   показывать цифры (медицина 4+ или ГМ)
 * @param knockdownSeconds секунд до конца нокдауна, −1 — не показывать
 * @param general   общие кнопки: 1 — извлечь трубку, 2 — убрать воздуховод, 4 и 8 — фиксация, 16 — ведущий может убрать тело
 * @param maxBars   максимум частей 0–100: меньше 100 — следы травм (серая штриховка, П11)
 * @param scarMarks шрамы по частям: 0 — нет, 1 — есть, 2 — от первого порога, 3 — от второго
 * @param overallMax максимум общего запаса
 */
public record ExamResultPacket(int targetId, boolean self, Component name, Examination.View view, byte[] removable, byte downState,
                               byte[] bars, byte overall, boolean numbers, short knockdownSeconds, byte general,
                               byte[] maxBars, byte[] scarMarks, byte overallMax, byte[] organBars) {
    public static final byte DEAD = 4;

    public boolean dead() {
        return downState == DEAD;
    }

    public boolean sameAs(ExamResultPacket o) {
        return o != null && view.equals(o.view) && Arrays.equals(removable, o.removable) && downState == o.downState
                && Arrays.equals(bars, o.bars) && overall == o.overall && numbers == o.numbers
                && knockdownSeconds == o.knockdownSeconds && general == o.general
                && Arrays.equals(maxBars, o.maxBars) && Arrays.equals(scarMarks, o.scarMarks) && overallMax == o.overallMax
                && Arrays.equals(organBars, o.organBars);
    }

    public static void encode(ExamResultPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.targetId);
        buf.writeBoolean(p.self);
        buf.writeComponent(p.name);
        buf.writeVarInt(p.view.level());
        buf.writeVarInt(p.view.parts().size());
        for (Examination.PartView pv : p.view.parts()) {
            buf.writeByte(pv.part().ordinal());
            buf.writeByte(pv.color());
            writeLines(buf, pv.lines());
            buf.writeVarInt(pv.marks().size());
            for (Examination.Mark w : pv.marks()) {
                buf.writeByte(w.type());
                buf.writeByte(w.color());
                buf.writeByte(w.bleed());
                buf.writeByte(w.flags());
            }
            buf.writeVarInt(pv.flags());
        }
        for (int o : p.view.organs()) buf.writeByte(o);
        buf.writeCollection(p.view.slow(), FriendlyByteBuf::writeUtf);
        buf.writeCollection(p.view.aim(), FriendlyByteBuf::writeUtf);
        writeLines(buf, p.view.general());
        buf.writeByteArray(p.removable);
        buf.writeByte(p.downState);
        buf.writeByteArray(p.bars);
        buf.writeByte(p.overall);
        buf.writeBoolean(p.numbers);
        buf.writeShort(p.knockdownSeconds);
        buf.writeByte(p.general);
        buf.writeByteArray(p.maxBars);
        buf.writeByteArray(p.scarMarks);
        buf.writeByte(p.overallMax);
        buf.writeByteArray(p.organBars);
    }

    public static ExamResultPacket decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        boolean self = buf.readBoolean();
        Component name = buf.readComponent();
        int level = buf.readVarInt();
        int n = buf.readVarInt();
        List<Examination.PartView> parts = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            BodyPart part = BodyPart.byOrdinal(buf.readByte());
            int color = buf.readByte();
            List<Examination.Line> lines = readLines(buf);
            List<Examination.Mark> marks = new ArrayList<>();
            for (int k = buf.readVarInt(); k > 0; k--)
                marks.add(new Examination.Mark(buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte()));
            parts.add(new Examination.PartView(part, color, lines, marks, buf.readVarInt()));
        }
        List<Integer> organs = new ArrayList<>();
        for (int i = 0; i < Organ.COUNT; i++) organs.add((int) buf.readByte());
        List<String> slow = buf.readList(FriendlyByteBuf::readUtf);
        List<String> aim = buf.readList(FriendlyByteBuf::readUtf);
        List<Examination.Line> general = readLines(buf);
        byte[] removable = buf.readByteArray(BodyPart.VALUES.length);
        byte down = buf.readByte();
        byte[] bars = buf.readByteArray(BodyPart.VALUES.length);
        byte overall = buf.readByte();
        boolean numbers = buf.readBoolean();
        short kd = buf.readShort();
        byte gen = buf.readByte();
        byte[] maxBars = buf.readByteArray(BodyPart.VALUES.length);
        byte[] scarMarks = buf.readByteArray(BodyPart.VALUES.length);
        byte overallMax = buf.readByte();
        byte[] organBars = buf.readByteArray(Organ.COUNT);
        return new ExamResultPacket(id, self, name, new Examination.View(parts, general, level, organs, slow, aim), removable, down, bars, overall, numbers, kd, gen,
                maxBars, scarMarks, overallMax, organBars);
    }

    static void writeLines(FriendlyByteBuf buf, List<Examination.Line> lines) {
        buf.writeVarInt(lines.size());
        for (Examination.Line l : lines) {
            buf.writeUtf(l.key(), 64);
            buf.writeVarIntArray(l.args());
        }
    }

    static List<Examination.Line> readLines(FriendlyByteBuf buf) {
        int n = Math.min(64, buf.readVarInt());
        List<Examination.Line> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new Examination.Line(buf.readUtf(64), buf.readVarIntArray(8)));
        return out;
    }

    public static void handle(ExamResultPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandlers.onExam(p)));
        ctx.get().setPacketHandled(true);
    }
}
