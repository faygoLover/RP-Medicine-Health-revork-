package faygolover.rpmedicine.network;

import faygolover.rpmedicine.core.BodyPart;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Что игрок знает о себе: ощущения, значки HUD, сила экранных эффектов. Без цифр физиологии —
 * всё квантовано, чтобы пакет уходил только при заметном изменении (п. 13 ТЗ).
 */
public final class SelfView {
    /** 0 — на ногах, 1 — обморок, 2 — нокдаун, 3 — клиническая смерть. */
    public byte down;
    /** Секунд до конца нокдауна (−1 — таймера нет). */
    public short knockdownSeconds = -1;
    /** Цвета частей тела 0–4, как видит их сам игрок. */
    public final byte[] partColors = new byte[BodyPart.VALUES.length];
    /** Сильнейшее кровотечение 0–4. */
    public byte bleed;
    /** Боль 0–3: нет, от 30, от 60, от 85. */
    public byte pain;
    public boolean fracture;
    /** Жгуты: часть и минуты. */
    public final List<int[]> tourniquets = new ArrayList<>();
    public boolean analgesia;
    public boolean dyspnea;
    // Значки HUD: то, что человек чувствует или видит на себе сам.
    public boolean fever;
    public boolean cold;
    public boolean nausea;
    public boolean concussion;
    public boolean stabilized;
    public boolean drip;
    public boolean splint;
    public boolean sedated;

    // Эффекты экрана и звука, 0–20.
    public byte vignette;
    public byte blur;
    public byte darken;
    public byte tunnel;
    public byte gray;
    public byte ringing;
    /** Общее состояние 0–100, как полоска «общее» в панели тела (замечание 61). */
    public byte overall = 100;
    /** Максимум общего состояния: меньше 100 — следы травм (серая штриховка, П11). */
    public byte overallMax = 100;
    /** Шрамы по частям: 0 — нет, 1 — есть, 2 — от первого порога, 3 — от второго (П11). */
    public final byte[] partScars = new byte[BodyPart.VALUES.length];
    /** Глухота после взрыва, секунд осталось. */
    public byte deaf;
    /** Стук сердца: 0 — не слышно, 1–3 — учащённый … очень частый. */
    public short heartbeat;
    public boolean heavyBreathing;
    public byte sway;
    /** Опиаты и диссоциация: сила «плывущих» цветов, 0–20. */
    public byte high;

    // Ограничения, которые клиент применяет сам (предсказание движения).
    public boolean noSprint;
    public boolean noJump;
    public boolean crawl;
    public boolean armsDisabled;
    /** Левая и правая рука не толкают обод кресла (Ж11). */
    public boolean leftArmOut, rightArmOut;
    public boolean carrying;
    public boolean carried;
    /** Скорость ломания блоков, % (100 — обычная). */
    public byte breakSpeedPct = 100;
    /** Время использования предметов, % (100 — обычное): еда, питьё, лук — дольше при плохой руке. */
    public short useTimePct = 100;
    /** Свой уровень медицины (подсказки предметов). */
    public byte medLevel;
    /** Кружение: пороги в десятых оборота (0 — выключено) и сколько отпускает, сотые оборота в секунду. */
    public short spinDizzy;
    public short spinVomit;
    public short spinDecay;

    /** Ощущения: ключи {@code rpmedicine.exam.complaint_<k>}. */
    public final List<String> sensations = new ArrayList<>();

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(down);
        buf.writeShort(knockdownSeconds);
        buf.writeBytes(partColors);
        buf.writeByte(bleed);
        buf.writeByte(pain);
        buf.writeVarInt(tourniquets.size());
        for (int[] t : tourniquets) {
            buf.writeByte(t[0]);
            buf.writeVarInt(t[1]);
        }
        buf.writeByte(vignette);
        buf.writeByte(blur);
        buf.writeByte(darken);
        buf.writeByte(tunnel);
        buf.writeByte(gray);
        buf.writeByte(ringing);
        buf.writeByte(overall);
        buf.writeByte(overallMax);
        buf.writeBytes(partScars);
        buf.writeByte(deaf);
        buf.writeShort(heartbeat);
        buf.writeByte(sway);
        buf.writeByte(high);
        int flags = 0;
        if (fracture) flags |= 1;
        if (analgesia) flags |= 2;
        if (dyspnea) flags |= 4;
        if (heavyBreathing) flags |= 8;
        if (noSprint) flags |= 16;
        if (noJump) flags |= 32;
        if (crawl) flags |= 64;
        if (armsDisabled) flags |= 128;
        if (carrying) flags |= 256;
        if (carried) flags |= 512;
        if (fever) flags |= 1 << 10;
        if (cold) flags |= 1 << 11;
        if (nausea) flags |= 1 << 12;
        if (concussion) flags |= 1 << 13;
        if (stabilized) flags |= 1 << 14;
        if (drip) flags |= 1 << 15;
        if (splint) flags |= 1 << 16;
        if (sedated) flags |= 1 << 17;
        if (leftArmOut) flags |= 1 << 18;
        if (rightArmOut) flags |= 1 << 19;
        buf.writeVarInt(flags);
        buf.writeByte(breakSpeedPct);
        buf.writeShort(useTimePct);
        buf.writeByte(medLevel);
        buf.writeShort(spinDizzy);
        buf.writeShort(spinVomit);
        buf.writeShort(spinDecay);
        buf.writeVarInt(sensations.size());
        for (String s : sensations) buf.writeUtf(s, 64);
    }

    public static SelfView decode(FriendlyByteBuf buf) {
        SelfView v = new SelfView();
        v.down = buf.readByte();
        v.knockdownSeconds = buf.readShort();
        buf.readBytes(v.partColors);
        v.bleed = buf.readByte();
        v.pain = buf.readByte();
        int n = Math.min(9, buf.readVarInt());
        for (int i = 0; i < n; i++) v.tourniquets.add(new int[]{buf.readByte(), buf.readVarInt()});
        v.vignette = buf.readByte();
        v.blur = buf.readByte();
        v.darken = buf.readByte();
        v.tunnel = buf.readByte();
        v.gray = buf.readByte();
        v.ringing = buf.readByte();
        v.overall = buf.readByte();
        v.overallMax = buf.readByte();
        buf.readBytes(v.partScars);
        v.deaf = buf.readByte();
        v.heartbeat = buf.readShort();
        v.sway = buf.readByte();
        v.high = buf.readByte();
        int flags = buf.readVarInt();
        v.fracture = (flags & 1) != 0;
        v.analgesia = (flags & 2) != 0;
        v.dyspnea = (flags & 4) != 0;
        v.heavyBreathing = (flags & 8) != 0;
        v.noSprint = (flags & 16) != 0;
        v.noJump = (flags & 32) != 0;
        v.crawl = (flags & 64) != 0;
        v.armsDisabled = (flags & 128) != 0;
        v.carrying = (flags & 256) != 0;
        v.carried = (flags & 512) != 0;
        v.fever = (flags & (1 << 10)) != 0;
        v.cold = (flags & (1 << 11)) != 0;
        v.nausea = (flags & (1 << 12)) != 0;
        v.concussion = (flags & (1 << 13)) != 0;
        v.stabilized = (flags & (1 << 14)) != 0;
        v.drip = (flags & (1 << 15)) != 0;
        v.splint = (flags & (1 << 16)) != 0;
        v.sedated = (flags & (1 << 17)) != 0;
        v.leftArmOut = (flags & (1 << 18)) != 0;
        v.rightArmOut = (flags & (1 << 19)) != 0;
        v.breakSpeedPct = buf.readByte();
        v.useTimePct = buf.readShort();
        v.medLevel = buf.readByte();
        v.spinDizzy = buf.readShort();
        v.spinVomit = buf.readShort();
        v.spinDecay = buf.readShort();
        int s = Math.min(32, buf.readVarInt());
        for (int i = 0; i < s; i++) v.sensations.add(buf.readUtf(64));
        return v;
    }

    public boolean isDown() {
        return down != 0;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof SelfView v)) return false;
        if (tourniquets.size() != v.tourniquets.size()) return false;
        for (int i = 0; i < tourniquets.size(); i++) if (!Arrays.equals(tourniquets.get(i), v.tourniquets.get(i))) return false;
        return down == v.down && knockdownSeconds == v.knockdownSeconds && Arrays.equals(partColors, v.partColors)
                && bleed == v.bleed && pain == v.pain && fracture == v.fracture && analgesia == v.analgesia
                && dyspnea == v.dyspnea && vignette == v.vignette && blur == v.blur && darken == v.darken
                && tunnel == v.tunnel && gray == v.gray && ringing == v.ringing && overall == v.overall && overallMax == v.overallMax && Arrays.equals(partScars, v.partScars) && deaf == v.deaf && heartbeat == v.heartbeat
                && heavyBreathing == v.heavyBreathing && sway == v.sway && high == v.high && noSprint == v.noSprint && noJump == v.noJump
                && crawl == v.crawl && armsDisabled == v.armsDisabled && leftArmOut == v.leftArmOut && rightArmOut == v.rightArmOut
                && carrying == v.carrying && carried == v.carried
                && breakSpeedPct == v.breakSpeedPct && useTimePct == v.useTimePct && medLevel == v.medLevel
                && spinDizzy == v.spinDizzy && spinVomit == v.spinVomit && spinDecay == v.spinDecay
                && fever == v.fever && cold == v.cold && nausea == v.nausea && concussion == v.concussion
                && stabilized == v.stabilized && drip == v.drip && splint == v.splint && sedated == v.sedated
                && sensations.equals(v.sensations);
    }

    @Override
    public int hashCode() {
        int h = Objects.hash(down, knockdownSeconds, bleed, pain, fracture, analgesia, dyspnea, vignette, blur, darken,
                tunnel, gray, ringing, deaf, heartbeat, heavyBreathing, sway, noSprint, noJump, crawl, armsDisabled, leftArmOut, rightArmOut, carrying,
                carried, breakSpeedPct, useTimePct, fever, cold, nausea, concussion, stabilized, drip, splint, sedated, sensations,
                spinDizzy, spinVomit, spinDecay);
        h = h * 31 + Arrays.hashCode(partColors);
        h = h * 31 + Arrays.hashCode(partScars) + overall * 7 + overallMax;
        for (int[] t : tourniquets) h = h * 31 + Arrays.hashCode(t);
        return h;
    }
}
