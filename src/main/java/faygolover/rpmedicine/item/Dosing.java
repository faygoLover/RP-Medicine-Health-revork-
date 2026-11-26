package faygolover.rpmedicine.item;

import java.util.Map;

/**
 * Объём шприц-ручек и флаконов и сколько мл в стандартной дозе на 70 кг (решение 26.11). Ручки, где объём укола
 * выбирают колёсиком, — 10 мл слабой концентрации (доза 2 мл, шаг 0,1 мл = 5% дозы): колют больше или меньше по
 * весу, «Стойкому организму», нужной силе и длительности. Налоксон и циклоспорин — фиксированная доза 1 мл.
 * Флаконы препаратов — 20 мл по 2 мл на дозу, флаконы питания — 10 мл по 1 мл. Концентрация на этикетке
 * ({@code item.<id>.label} в scripts/texts.py) = мг на дозу из данных препарата / мл на дозу.
 * Без Minecraft: таблица общая для сервера, клиента и тестов.
 */
public final class Dosing {
    private Dosing() {}

    /**
     * @param volumeMl  объём ручки или флакона
     * @param mlPerDose мл в стандартной дозе на 70 кг
     * @param choose    объём укола выбирают колёсиком
     * @param oldVolumeMl объём до 26.11 (1 мл = 1 доза): начатые старые ручки и флаконы пересчитываются по нему
     */
    public record Spec(int volumeMl, double mlPerDose, boolean choose, int oldVolumeMl) {
        /** Начатые до 26.11 нужно пересчитать (мл на дозу изменились). */
        public boolean migrates() {
            return mlPerDose != 1.0;
        }
    }

    private static Spec pen() {
        return new Spec(10, 2, true, 4);
    }

    private static Spec fixedPen() {
        return new Spec(4, 1, false, 4);
    }

    private static Spec drugVial() {
        return new Spec(20, 2, true, 10);
    }

    private static Spec foodVial() {
        return new Spec(10, 1, true, 10);
    }

    public static final Map<String, Spec> SPECS = Map.ofEntries(
            Map.entry("morphine", pen()), Map.entry("adrenaline", pen()), Map.entry("txa", pen()),
            Map.entry("ketorolac", pen()), Map.entry("diazepam", pen()), Map.entry("atropine", pen()),
            Map.entry("insulin", pen()),
            Map.entry("naloxone", fixedPen()), Map.entry("cyclosporine", fixedPen()),
            Map.entry("ceftriaxone", drugVial()), Map.entry("propofol", drugVial()), Map.entry("norepinephrine", drugVial()),
            Map.entry("lidocaine", drugVial()), Map.entry("ketamine", drugVial()),
            Map.entry("iv_glucose", foodVial()), Map.entry("iv_amino_acids", foodVial()), Map.entry("iv_lipids", foodVial()),
            Map.entry("iv_vitamins", foodVial()));

    /** По id предмета или препарата (с пространством имён или без); null — не ручка и не флакон. */
    public static Spec spec(String id) {
        if (id == null) return null;
        int c = id.indexOf(':');
        return SPECS.get(c < 0 ? id : id.substring(c + 1));
    }

    /** Мл в стандартной дозе; не ручка и не флакон — 1. */
    public static double mlPerDose(String id) {
        Spec sp = spec(id);
        return sp == null ? 1.0 : sp.mlPerDose();
    }
}
