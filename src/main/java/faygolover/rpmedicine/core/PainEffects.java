package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.MedicalState.Down;

/**
 * Боль как поведение (docs/19_pain.md): прострелы, стоны вслух, заглушённая обезболиванием травма, боль мешает работать.
 * Цифры — раздел «Боль: поведение» в {@link MedicalSettings}. Звук, сбитое действие и толчок камеры делает сервер
 * ({@code server/PainService}) по событиям {@link StepResult.Event#PAIN_FLINCH} и {@link StepResult.Event#PAIN_MOAN}.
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

    /** Прострелов в секунду при этой боли. */
    public static double flinchPerSecond(MedicalState m, MedicalSettings s) {
        if (!feels(m) || m.pain < s.painFlinchFrom) return 0;
        return Physiology.lerp(s.painFlinchMinPerMinute, s.painFlinchMaxPerMinute, over(m.pain, s.painFlinchFrom)) / 60.0;
    }

    /** Стонов в секунду при этой боли. */
    public static double moanPerSecond(MedicalState m, MedicalSettings s) {
        if (!feels(m) || m.pain < s.painMoanFrom) return 0;
        return Physiology.lerp(s.painMoanMinPerMinute, s.painMoanMaxPerMinute, over(m.pain, s.painMoanFrom)) / 60.0;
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

    /** Шаг: таймер прострела, броски прострела и стона (только у того, кто в сети). */
    static void tick(MedicalState m, StepInput in, MedicalSettings s, StepResult r) {
        double dt = in.dt;
        if (m.flinchSeconds > 0) m.flinchSeconds = Math.max(0, m.flinchSeconds - dt);
        if (!in.online || in.random == null) return;
        // Бросаем, только когда боль дотягивает: иначе ряд случайных чисел остальной физиологии не сдвигается.
        double flinch = flinchPerSecond(m, s);
        if (flinch > 0 && in.random.nextDouble() < flinch * dt) {
            m.flinchSeconds = Math.max(m.flinchSeconds, s.painFlinchSeconds);
            r.add(StepResult.Event.PAIN_FLINCH);
            return;
        }
        double moan = moanPerSecond(m, s);
        if (moan > 0 && in.random.nextDouble() < moan * dt) r.add(StepResult.Event.PAIN_MOAN);
    }
}
