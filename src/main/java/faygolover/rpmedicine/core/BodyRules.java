package faygolover.rpmedicine.core;

import java.util.List;

/**
 * Правила тела от других модов (розетка RP Core {@code BodyRulesProvider}, RP Boss): чего с этим игроком не бывает.
 * Ядро не знает Core: слой Minecraft кладёт маску в {@link MedicalState#forbidden} перед шагом и перед раной, ядро
 * её только читает. Порядок — как {@code RpIds.BODY_RULES}; id менять нельзя (они в пресетах RP Boss).
 * {@code eyes} у Medicine нечего запрещать: глаза не отдельная часть тела, слепоты от ран нет.
 * {@code stress} ведёт мод психики.
 */
public final class BodyRules {
    private BodyRules() {}

    public static final List<String> IDS = List.of(
            "fracture", "dislocation", "amputation", "artery", "internal_bleeding",
            "burn", "foreign_body", "eyes", "pneumothorax", "headshot_death",
            "blood_knockout", "pain_shock", "unconscious", "tunnel_vision", "tremor", "stamina", "stress", "slowdown");

    public static final int FRACTURE = bit("fracture");
    public static final int DISLOCATION = bit("dislocation");
    public static final int AMPUTATION = bit("amputation");
    public static final int ARTERY = bit("artery");
    public static final int INTERNAL = bit("internal_bleeding");
    public static final int BURN = bit("burn");
    public static final int FOREIGN_BODY = bit("foreign_body");
    public static final int PNEUMOTHORAX = bit("pneumothorax");
    public static final int HEADSHOT_DEATH = bit("headshot_death");
    public static final int BLOOD_KNOCKOUT = bit("blood_knockout");
    public static final int PAIN_SHOCK = bit("pain_shock");
    public static final int UNCONSCIOUS = bit("unconscious");
    public static final int TUNNEL_VISION = bit("tunnel_vision");
    public static final int TREMOR = bit("tremor");
    public static final int STAMINA = bit("stamina");
    /** Травмы не замедляют и не запрещают бег и прыжок (27.11). */
    public static final int SLOWDOWN = bit("slowdown");

    private static int bit(String id) {
        int i = IDS.indexOf(id);
        if (i < 0) throw new IllegalStateException(id);
        return 1 << i;
    }

    public static boolean forbids(MedicalState m, int rule) {
        return (m.forbidden & rule) != 0;
    }
}
