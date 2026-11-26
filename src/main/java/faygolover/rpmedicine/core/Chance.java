package faygolover.rpmedicine.core;

/**
 * Шанс осложнения, растущий с тяжестью раны: {@code (тяжесть − min) × perSeverity}, не больше max.
 * Значения — из датапака {@code damage_sources}.
 */
public final class Chance {
    public static final Chance NEVER = new Chance(0, 0, 0);

    public final double minSeverity;
    public final double perSeverity;
    public final double max;

    public Chance(double minSeverity, double perSeverity, double max) {
        this.minSeverity = minSeverity;
        this.perSeverity = perSeverity;
        this.max = max;
    }

    /**
     * Шанс при тяжести. {@code per_severity} 0 при {@code max} больше 0 — ровный шанс {@code max} с {@code min_severity}
     * (так описано в docs/datapack.md; до 0.15.2 такой шанс был нулём — пули из ружей не застревали).
     */
    public double at(double severity) {
        if (max <= 0 || perSeverity < 0) return 0;
        if (perSeverity == 0) return severity >= minSeverity ? max : 0;
        return Math.max(0, Math.min(max, (severity - minSeverity) * perSeverity));
    }

    public boolean isNever() {
        return max <= 0 || perSeverity < 0;
    }
}
