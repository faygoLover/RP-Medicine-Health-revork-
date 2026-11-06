package faygolover.rpmedicine.core;

import java.util.Locale;
import java.util.Optional;

/**
 * Вещества с толерантностью, зависимостью и ломкой (ТЗ третьего этапа, п. 9). Порядок — в сохранении и в списках
 * настроек по веществам ({@code withdrawal_onset_rp_hours} и др.). Числа: прирост толерантности за дозу, база шанса
 * зависимости. Начало и тяжесть ломки — в настройках (с 0.10.0, RP-часы).
 */
public enum Substance {
    OPIOID("opioid", 12, 0.04),
    BENZO("benzo", 8, 0.03),
    ALCOHOL("alcohol", 5, 0.01),
    NICOTINE("nicotine", 6, 0.05),
    CAFFEINE("caffeine", 5, 0.02),
    STIMULANT("stimulant", 15, 0.06);

    public static final Substance[] VALUES = values();

    public final String id;
    public final double toleranceGain;
    public final double dependenceBase;

    Substance(String id, double toleranceGain, double dependenceBase) {
        this.id = id;
        this.toleranceGain = toleranceGain;
        this.dependenceBase = dependenceBase;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public String translationKey() {
        return "rpmedicine.substance." + id;
    }

    public static Optional<Substance> byId(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        for (Substance v : VALUES) if (v.id.equals(s)) return Optional.of(v);
        return Optional.empty();
    }
}
