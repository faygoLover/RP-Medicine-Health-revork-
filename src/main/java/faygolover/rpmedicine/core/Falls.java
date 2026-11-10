package faygolover.rpmedicine.core;

/** Числа бытовых падений: урон по ванильной формуле, ловля (docs/16_falls.md). Без Minecraft. */
public final class Falls {
    private Falls() {}

    /** Урон от падения, как его посчитает ваниль: {@code ceil((высота − 3 − прыгучесть) × множитель)}. */
    public static double vanillaDamage(double distance, double jumpBoost, double multiplier) {
        return Math.max(0, Math.ceil((distance - 3.0 - jumpBoost) * multiplier));
    }

    /** Сила ловли по высоте: полная до {@code fallCatchMaxDamage}, к двойному урону — ноль. */
    public static double heightFactor(double damage, MedicalSettings s) {
        double max = Math.max(0.01, s.fallCatchMaxDamage);
        if (damage <= max) return 1.0;
        return Math.max(0.0, Math.min(1.0, 2.0 - damage / max));
    }

    /** Насколько короче падение от ловца номер {@code index} (0 — первый), без поправок; третий и дальше — 0. */
    public static double baseReduction(int index, MedicalSettings s) {
        return switch (index) {
            case 0 -> s.fallCatchReductionFirst;
            case 1 -> s.fallCatchReductionSecond;
            default -> 0.0;
        };
    }

    /** Доля ловца в нагрузке: по его вкладу в ловлю. */
    public static double weight(int index, int catchers, MedicalSettings s) {
        double sum = 0;
        for (int i = 0; i < catchers; i++) sum += baseReduction(i, s);
        return sum <= 0 ? 0 : baseReduction(index, s) / sum;
    }

    /** Сколько выносливости нужно ловцу с долей {@code weight}. */
    public static double staminaNeed(double damage, double weight, MedicalSettings s) {
        return Math.max(0, damage * s.fallCatchStaminaPerDamage * weight);
    }

    /** Урон ловцу с долей {@code weight}: только сверх {@code fallCatchHurtFrom}. */
    public static double catcherDamage(double damage, double weight, MedicalSettings s) {
        return Math.max(0, damage - s.fallCatchHurtFrom) * s.fallCatchHurtPerDamage * weight;
    }
}
