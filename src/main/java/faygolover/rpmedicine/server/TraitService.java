package faygolover.rpmedicine.server;

import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.PatientTraits;
import faygolover.rpmedicine.core.Physiology;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

/**
 * Особенности RP Perks 2.0, которым нужен мир (0.7.0):
 * <ul>
 *   <li>«Гемофоб» — видит кровь (своё кровотечение или кровоточащего рядом) — паника: руки трясутся, сердце колотится,
 *       лечит медленнее, мини-игры труднее;</li>
 *   <li>«Ампутант» — старт без конечности: пока не выбрал какой, раз в несколько минут в чате выбор кликом.</li>
 * </ul>
 */
public final class TraitService {
    private TraitService() {}

    /** Шаг пациента ({@code dt} секунд). */
    public static void step(ServerPlayer sp, MedicalData d, MedicalState m, PatientTraits traits, double dt, MedicalSettings s) {
        if (m.panicSeconds > 0) m.panicSeconds = Math.max(0, m.panicSeconds - dt);
        if (traits.hemophobic && !m.isDown() && seesBlood(sp, m, s)) {
            if (m.panicSeconds <= 0) d.markDirty();
            m.panicSeconds = s.hemophobiaPanicSeconds;
        }
    }

    /** Паникует ли сейчас (для скорости лечения и мини-игр). */
    public static boolean panicking(ServerPlayer sp) {
        MedicalState m = Medical.state(sp);
        return m != null && m.panicSeconds > 0;
    }

    private static boolean seesBlood(ServerPlayer sp, MedicalState m, MedicalSettings s) {
        if (bleeding(m, s)) return true;
        double r = s.hemophobiaRadius;
        for (ServerPlayer o : sp.serverLevel().players()) {
            if (o == sp || o.isSpectator() || o.distanceToSqr(sp) > r * r || !sp.hasLineOfSight(o)) continue;
            MedicalState om = Medical.state(o);
            if (om != null && bleeding(om, s)) return true;
        }
        return false;
    }

    private static boolean bleeding(MedicalState m, MedicalSettings s) {
        double ml = 0;
        for (BodyPartState ps : m.parts) ml += Physiology.partExternalBleed(m, ps, s);
        return ml >= s.hemophobiaBleedSeen;
    }

    // ------------------------------------------------------------------ Ампутант

    /** Раз в полминуты: у «Ампутанта», который ещё не выбрал, — напомнить (не чаще раза в 5 минут). */
    public static void amputeeReminder(ServerPlayer sp, MedicalData d, MedicalState m, PatientTraits traits) {
        if (!traits.amputee || m.amputeeDone) return;
        long now = sp.server.getTickCount();
        if (d.amputeePromptTick != 0 && now - d.amputeePromptTick < 6000) return;
        d.amputeePromptTick = now;
        MutableComponent msg = Component.translatable("rpmedicine.amputee.choose").withStyle(ChatFormatting.GOLD);
        for (BodyPart p : new BodyPart[]{BodyPart.LEFT_ARM, BodyPart.RIGHT_ARM, BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG}) {
            msg.append(" ").append(Component.literal("[").append(Component.translatable("rpmedicine.part." + p.id)).append("]")
                    .withStyle(Style.EMPTY.withColor(ChatFormatting.AQUA)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/rpmedicine amputee " + p.id))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("rpmedicine.amputee.hover")))));
        }
        sp.sendSystemMessage(msg);
    }

    /** Выбор «Ампутанта»: этой конечности нет с рождения (культя зажившая). false — нельзя (нет черты или уже выбрал). */
    public static boolean chooseAmputation(ServerPlayer sp, BodyPart part) {
        MedicalState m = Medical.state(sp);
        if (m == null || m.amputeeDone || !Medical.traits(sp).amputee) return false;
        if (part.kind != BodyPart.Kind.ARM && part.kind != BodyPart.Kind.LEG) return false;
        Limbs.removePart(m, part);
        m.amputeeDone = true;
        Medical.changed(sp);
        return true;
    }
}
