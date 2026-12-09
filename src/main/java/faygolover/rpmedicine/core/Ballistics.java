package faygolover.rpmedicine.core;

import java.util.random.RandomGenerator;

/**
 * Единая чистая математика баллистики и брони (docs/20_hit_design.md §4–5, docs/20_hit_design_gemini.md §3):
 * перевод урона ствола в силу удара D, плавный износ брони, угол встречи к поверхности коробки,
 * вероятность пробития и исходы (пробитие, остановка плитой или шлемом, рикошет, пневматика).
 * <p>
 * Гарантирует правило «в броне никогда не хуже, чем без неё». Не зависит от классов Minecraft.
 */
public final class Ballistics {
    private Ballistics() {}

    public enum Outcome {
        UNARMORED,
        PENETRATION,
        PLATE,
        HELMET,
        RICOCHET
    }

    /**
     * Входные данные одного попадания.
     * @param force              сила удара D (для дроби — одной дробины)
     * @param bulletClass        класс пробития P (родная шкала 0..18; 0 — пневматика)
     * @param armorClass         базовый класс брони A на задетой зоне (0 — брони нет)
     * @param durabilityRatio    остаток прочности зоны r в пределах [0..1]
     * @param penetrateMult      множитель силы при пробитии брони
     * @param bluntMult          множитель запреградного ушиба при непробитии
     * @param canRicochet        твёрдая поверхность (плита или каска), дающая рикошет на остром угле
     * @param cosIncidence       косинус угла между лучом и нормалью поверхности [0..1] (1 — в лоб, < 0,5 — острее 60°)
     * @param isHead             попадание в голову
     * @param concussionPerForce контузия за единицу силы D при остановке или рикошете шлемом
     */
    public record Input(
            double force,
            int bulletClass,
            int armorClass,
            double durabilityRatio,
            double penetrateMult,
            double bluntMult,
            boolean canRicochet,
            double cosIncidence,
            boolean isHead,
            double concussionPerForce
    ) {}

    /** Итог прохождения брони: исход, сила для раны, контузия и нужно ли списать износ брони. */
    public record Result(
            Outcome outcome,
            double woundDamage,
            double concussion,
            double penetrationChance,
            boolean wearArmor
    ) {}

    /**
     * Перевод полного урона выстрела TaCZ {@code rawTotalDamage} на дистанции в силу одной пули или дробины:
     * {@code D_total = T / (1 + T / D_max)}, для дроби делится на число дробин {@code pellets},
     * затем масштабируется вариантом патрона {@code fleshFactor} (0,5..2,0).
     */
    public static double shotForce(double rawTotalDamage, int pellets, double fleshFactor, double maxForce) {
        if (!(rawTotalDamage > 0.0)) return 0.0;
        int n = Math.max(1, pellets);
        double cap = maxForce > 0.1 ? maxForce : 20.0;
        double dTotal = rawTotalDamage / (1.0 + rawTotalDamage / cap);
        double k = clamp(fleshFactor, 0.5, 2.0);
        return (dTotal / n) * k;
    }

    /** Запасной класс пробития для незнакомых патронов: {@code round(D)} от силы одной пули или дробины. */
    public static int fallbackPenetrationClass(double force) {
        if (!(force > 0.0)) return 0;
        return Math.max(1, (int) Math.round(force));
    }

    /** Класс брони из ванильных очков защиты (в пересчёте на нагрудник) и твёрдости: {@code round(0,75·armor + toughness)}. */
    public static int vanillaArmorClass(double chestEquivalentArmor, double toughness) {
        if (chestEquivalentArmor <= 0.0) return 0;
        return Math.max(1, (int) Math.round(0.75 * chestEquivalentArmor + Math.max(0.0, toughness)));
    }

    /** Плавный износ брони: при {@code r <= 0} защиты нет, при {@code r > 0} {@code Aи = A · (0,3 + 0,7·r)}. */
    public static double effectiveArmorClass(double baseClass, double durabilityRatio) {
        if (baseClass <= 0.0 || durabilityRatio <= 0.0) return 0.0;
        double r = clamp(durabilityRatio, 0.0, 1.0);
        return baseClass * (0.3 + 0.7 * r);
    }

    /** Класс с учётом угла встречи к поверхности: {@code A' = Aи + 2·(1/cosθ − 1)}, на 60° даёт +2 класса. */
    public static double angledArmorClass(double wornClass, double cosIncidence) {
        if (wornClass <= 0.0) return 0.0;
        double c = clamp(cosIncidence, 0.35, 1.0);
        return wornClass + 2.0 * (1.0 / c - 1.0);
    }

    /** Вероятность пробить броню: {@code 1 / (1 + e^(−1,5·(P − A' + 1)))}; пневматика ({@code P <= 0}) броню не пробивает. */
    public static double penetrationChance(double bulletClass, double angledArmorClass) {
        if (angledArmorClass <= 0.0) return 1.0;
        if (bulletClass <= 0.0) return 0.0;
        double x = 1.5 * (bulletClass - angledArmorClass + 1.0);
        if (x >= 30.0) return 1.0;
        if (x <= -30.0) return 0.0;
        return 1.0 / (1.0 + Math.exp(-x));
    }

    public static Result resolve(Input in, RandomGenerator rnd) {
        double d = in.force;
        if (!(d > 0.0)) return new Result(Outcome.UNARMORED, 0.0, 0.0, 1.0, false);

        double wornA = effectiveArmorClass(in.armorClass, in.durabilityRatio);
        if (wornA <= 0.0) {
            return new Result(Outcome.UNARMORED, d, 0.0, 1.0, false);
        }

        double angledA = angledArmorClass(wornA, in.cosIncidence);
        double chance = penetrationChance(in.bulletClass, angledA);
        boolean penetrated = chance >= 1.0 || (chance > 0.0 && rnd.nextDouble() < chance);

        if (penetrated) {
            double mult = clamp(in.penetrateMult, 0.10, 1.00);
            return new Result(Outcome.PENETRATION, d * mult, 0.0, chance, true);
        }

        // Пневматика (P <= 0) остановлена любой бронёй: отскок без травмы и без износа плиты/каски.
        if (in.bulletClass <= 0) {
            return new Result(in.canRicochet ? Outcome.RICOCHET : (in.isHead ? Outcome.HELMET : Outcome.PLATE),
                    0.0, 0.0, 0.0, false);
        }

        double concK = Math.max(0.0, in.concussionPerForce);

        // Острый угол (> 60°, cos < 0,5) по твёрдой броне — рикошет.
        if (in.canRicochet && in.cosIncidence < 0.5) {
            if (in.isHead) {
                return new Result(Outcome.RICOCHET, 0.0, concK * d, chance, true);
            }
            double blunt = clamp(in.bluntMult, 0.20, 0.60);
            return new Result(Outcome.RICOCHET, d * Math.min(0.25, blunt * 0.5), 0.0, chance, true);
        }

        // Остановка шлемом: единая контузия 5·D и лёгкий ушиб без двойного начисления.
        if (in.isHead) {
            double blunt = clamp(in.bluntMult, 0.15, 0.50);
            return new Result(Outcome.HELMET, d * blunt, concK * d, chance, true);
        }

        // Остановка плитой / жилетом: запреградный ушиб в пределах 0,3..0,6 силы D (всегда слабее голого тела).
        double blunt = clamp(in.bluntMult, 0.30, 0.60);
        return new Result(Outcome.PLATE, d * blunt, 0.0, chance, true);
    }

    private static double clamp(double v, double lo, double hi) {
        // NaN из испорченных данных — нижняя граница, а не NaN в ране.
        return v >= lo ? Math.min(v, hi) : lo;
    }
}
