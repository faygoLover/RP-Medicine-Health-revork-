package faygolover.rpmedicine.server;

import java.util.List;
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
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;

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
        if (m.luckCooldown > 0) m.luckCooldown = Math.max(0, m.luckCooldown - dt);
        // Чувствительность к солнцу: днём под открытым небом без головного убора болит голова (Слабость даёт RP Perks).
        if (traits.sunSensitive && s.sunHeadachePain > 0 && inSun(sp)) {
            m.acutePain = Math.max(m.acutePain, s.sunHeadachePain);
            m.acutePainSeconds = Math.max(m.acutePainSeconds, dt + 1);
        }
        if (traits.hemophobic && !m.isDown() && seesBlood(sp, m, s)) {
            if (m.panicSeconds <= 0) d.markDirty();
            m.panicSeconds = s.hemophobiaPanicSeconds;
        }
    }

    private static boolean inSun(ServerPlayer sp) {
        var level = sp.level();
        return level.isDay() && !level.isRaining() && sp.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                && level.canSeeSky(BlockPos.containing(sp.getEyePosition()));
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

    /** Чего может не быть с рождения: целая рука или нога, кисть, стопа. */
    public static final List<BodyPart> AMPUTEE_CHOICES = List.of(BodyPart.LEFT_UPPER_ARM, BodyPart.RIGHT_UPPER_ARM, BodyPart.LEFT_HAND, BodyPart.RIGHT_HAND,
            BodyPart.LEFT_THIGH, BodyPart.RIGHT_THIGH, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT);

    /** Раз в полминуты: у «Ампутанта», который ещё не выбрал, — напомнить (не чаще раза в 5 минут). */
    public static void amputeeReminder(ServerPlayer sp, MedicalData d, MedicalState m, PatientTraits traits) {
        if (!traits.amputee || m.amputeeDone) return;
        long now = sp.server.getTickCount();
        if (d.amputeePromptTick != 0 && now - d.amputeePromptTick < 6000) return;
        d.amputeePromptTick = now;
        // Не выбрал за полчаса в сети (напоминание раз в 5 минут) — выбирается левая рука (аудит С6).
        if (++d.amputeeReminders > MedicalSettings.get().amputeeAutoMinutes / 5 && chooseAmputation(sp, BodyPart.LEFT_UPPER_ARM)) {
            sp.sendSystemMessage(Component.translatable("rpmedicine.amputee.auto").withStyle(ChatFormatting.GOLD));
            return;
        }
        MutableComponent msg = Component.translatable("rpmedicine.amputee.choose").withStyle(ChatFormatting.GOLD);
        for (BodyPart p : AMPUTEE_CHOICES) {
            msg.append(" ").append(Component.literal("[").append(Component.translatable(p.cutKey())).append("]")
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
        if (!AMPUTEE_CHOICES.contains(part)) return false;
        Limbs.removePart(m, part);
        m.amputeeDone = true;
        m.amputeePart = part.id;
        Medical.changed(sp);
        return true;
    }
}
