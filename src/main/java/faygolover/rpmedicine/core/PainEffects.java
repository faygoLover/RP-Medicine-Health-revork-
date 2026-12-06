package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.MedicalState.Down;

/**
 * Боль как поведение (docs/19_pain.md): редкие прострелы, стон при нагрузке на больную часть тела, заглушённая
 * обезболиванием травма, боль мешает работать. Цифры — раздел «Боль: поведение» в {@link MedicalSettings}.
 * Звук, сбитое действие и толчок камеры делает сервер ({@code server/PainService}) по событиям
 * {@link StepResult.Event#PAIN_FLINCH} и {@link StepResult.Event#PAIN_MOAN}; стон от руки — там же, по ударам и предметам.
 */
public final class PainEffects {
    private PainEffects() {}

    /** Доля шкалы между порогом и болью 100 (0–1); 0 ниже порога. */
    static double over(double pain, double from) {
        if (pain < from) return 0;
        return Physiology.clamp((pain - from) / Math.max(1, 100 - from), 0, 1);
    }

    /** Чувствует ли боль сейчас: в сознании и не под наркозом. */
    static boolean feels(MedicalState m) {
        return m.down == Down.NONE && m.effect(DrugEffect.ANESTHESIA) <= 0;
    }

    /** Ощущаемая боль части тела: сама часть минус обезболивание и адреналин. */
    public static double feltPartPain(MedicalState m, BodyPart part, MedicalSettings s) {
        if (!feels(m)) return 0;
        double suppress = Physiology.analgesia(m, s) + (Physiology.adrenalineActive(m) ? s.adrenalinePainSuppression : 0);
        return Math.max(0, Physiology.partPain(m, m.part(part), s) - suppress);
    }

    /** Ощущаемая вспышка боли {@code pain} без раны: минус обезболивание и адреналин; 0 — без сознания или под наркозом. */
    public static double feltSpike(MedicalState m, double pain, MedicalSettings s) {
        if (!feels(m)) return 0;
        double suppress = Physiology.analgesia(m, s) + (Physiology.adrenalineActive(m) ? s.adrenalinePainSuppression : 0);
        return Math.max(0, pain - suppress);
    }

    /** Прострелов в секунду при этой боли (не чаще painFlinchMaxPerMinute). */
    public static double flinchPerSecond(MedicalState m, MedicalSettings s) {
        if (!feels(m) || m.pain < s.painFlinchFrom) return 0;
        return Physiology.lerp(s.painFlinchMinPerMinute, s.painFlinchMaxPerMinute, over(m.pain, s.painFlinchFrom)) / 60.0;
    }

    /** Шанс застонать за одно действие этой частью тела (удар, блок, бег, прыжок); 0, если часть почти не болит. */
    public static double moanChance(MedicalState m, BodyPart part, MedicalSettings s) {
        return feltPartPain(m, part, s) >= s.painMoanFrom ? Physiology.clamp(s.painMoanChance, 0, 1) : 0;
    }

    /** Травма заглушена: обезболивание снимает заметную часть боли, а сама травма осталась. */
    public static boolean masked(MedicalState m, MedicalSettings s) {
        return m.rawPain - m.pain >= s.painMaskedFrom && m.rawPain >= s.painMaskedFrom;
    }

    /** Множитель вреда от нагрузки (бег, прыжки, ходьба на переломе): заглушённую травму калечат сильнее. */
    public static double exertionFactor(MedicalState m, MedicalSettings s) {
        return masked(m, s) ? Math.max(1, s.painMaskedExertionFactor) : 1.0;
    }

    /** Прибавка к шансу ошибки медика от его собственной боли. */
    public static double workError(double pain, MedicalSettings s) {
        return Math.max(0, pain - s.painWorkFrom) * s.painWorkErrorPerPoint;
    }

    /** Множитель времени действия медика от его собственной боли. */
    public static double workTime(double pain, MedicalSettings s) {
        return 1.0 + Math.max(0, pain - s.painWorkFrom) * s.painWorkSlowPerPoint;
    }

    /** Самый сильный шанс стона среди ног и стоп (бег, прыжки, ходьба) и груди (бег, прыжки). */
    static double legMoanChance(MedicalState m, StepInput in, MedicalSettings s) {
        double legs = 0;
        for (BodyPart p : BodyPart.values()) if (p.isLowerLimb()) legs = Math.max(legs, moanChance(m, p, s));
        double chest = moanChance(m, BodyPart.CHEST, s);
        // Действия ногами за шаг: прыжок и секунда бега — по одному, ходьба — за каждые painMoanWalkBlocks блоков.
        double run = in.jumps + in.sprintSeconds;
        double walk = in.distance / Math.max(0.1, s.painMoanWalkBlocks);
        double keepLegs = Math.pow(1 - legs, run + walk);
        double keepChest = Math.pow(1 - chest, run);
        return 1 - keepLegs * keepChest;
    }

    /** Шаг: таймер прострела, бросок прострела, стон от нагрузки на ноги (только у того, кто в сети). */
    static void tick(MedicalState m, StepInput in, MedicalSettings s, StepResult r) {
        double dt = in.dt;
        if (m.flinchSeconds > 0) m.flinchSeconds = Math.max(0, m.flinchSeconds - dt);
        if (!in.online || in.random == null) return;
        // Бросаем, только когда есть шанс: иначе ряд случайных чисел остальной физиологии не сдвигается.
        double flinch = flinchPerSecond(m, s);
        if (flinch > 0 && in.random.nextDouble() < flinch * dt) {
            m.flinchSeconds = Math.max(m.flinchSeconds, s.painFlinchSeconds);
            r.add(StepResult.Event.PAIN_FLINCH);
            return;
        }
        if (in.jumps == 0 && in.sprintSeconds <= 0 && in.distance <= 0) return;
        double moan = legMoanChance(m, in, s);
        if (moan > 0 && in.random.nextDouble() < moan) r.add(StepResult.Event.PAIN_MOAN);
    }
}
