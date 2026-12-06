package faygolover.rpmedicine.core;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Пятнадцать частей тела: рука — плечо, предплечье, кисть; нога — бедро, голень, стопа. Порядок (ordinal) —
 * в сохранении и сети, не менять. На местах прежних «руки» и «ноги» стоят плечо и бедро: старые сохранения
 * читаются в них, дальше раны раскладывает {@link Limbs#splitOldLimbs}.
 */
public enum BodyPart {
    HEAD("head", Kind.HEAD, Side.NONE, 0, Zone.HEAD, 1),
    CHEST("chest", Kind.TORSO, Side.NONE, 0, Zone.CHEST, 1),
    ABDOMEN("abdomen", Kind.TORSO, Side.NONE, 0, Zone.ABDOMEN, 1),
    RIGHT_UPPER_ARM("right_upper_arm", Kind.ARM, Side.RIGHT, 0, Zone.RIGHT_ARM, 0.4),
    LEFT_UPPER_ARM("left_upper_arm", Kind.ARM, Side.LEFT, 0, Zone.LEFT_ARM, 0.4),
    RIGHT_THIGH("right_thigh", Kind.LEG, Side.RIGHT, 0, Zone.RIGHT_LEG, 0.5),
    LEFT_THIGH("left_thigh", Kind.LEG, Side.LEFT, 0, Zone.LEFT_LEG, 0.5),
    RIGHT_FOOT("right_foot", Kind.FOOT, Side.RIGHT, 2, Zone.RIGHT_FOOT, 1),
    LEFT_FOOT("left_foot", Kind.FOOT, Side.LEFT, 2, Zone.LEFT_FOOT, 1),
    RIGHT_FOREARM("right_forearm", Kind.ARM, Side.RIGHT, 1, Zone.RIGHT_ARM, 0.4),
    LEFT_FOREARM("left_forearm", Kind.ARM, Side.LEFT, 1, Zone.LEFT_ARM, 0.4),
    RIGHT_HAND("right_hand", Kind.ARM, Side.RIGHT, 2, Zone.RIGHT_ARM, 0.2),
    LEFT_HAND("left_hand", Kind.ARM, Side.LEFT, 2, Zone.LEFT_ARM, 0.2),
    RIGHT_SHIN("right_shin", Kind.LEG, Side.RIGHT, 1, Zone.RIGHT_LEG, 0.5),
    LEFT_SHIN("left_shin", Kind.LEG, Side.LEFT, 1, Zone.LEFT_LEG, 0.5);

    /** Вид части: по нему выбирается броня (рукав — нагрудник, бедро и голень — поножи, стопа — ботинки). */
    public enum Kind { HEAD, TORSO, ARM, LEG, FOOT }

    public enum Side {
        NONE, RIGHT, LEFT;

        public final String id = name().toLowerCase(java.util.Locale.ROOT);

        public Side opposite() {
            return this == RIGHT ? LEFT : this == LEFT ? RIGHT : NONE;
        }
    }

    /**
     * Девять зон, по которым держится баланс: запас прочности, общее состояние, доли урона. Рука — одна зона,
     * бедро с голенью — одна, стопа — своя.
     */
    public enum Zone {
        HEAD, CHEST, ABDOMEN, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG, RIGHT_FOOT, LEFT_FOOT;

        public static final Zone[] VALUES = values();

        private List<BodyPart> parts;

        /** Части зоны от туловища к краю. */
        public List<BodyPart> parts() {
            if (parts == null) parts = java.util.Arrays.stream(BodyPart.VALUES).filter(p -> p.zone == this).sorted(java.util.Comparator.comparingInt(p -> p.pos)).toList();
            return parts;
        }
    }

    public static final BodyPart[] VALUES = values();
    private static final List<BodyPart> RIGHT_ARM_PARTS = List.of(RIGHT_UPPER_ARM, RIGHT_FOREARM, RIGHT_HAND);
    private static final List<BodyPart> LEFT_ARM_PARTS = List.of(LEFT_UPPER_ARM, LEFT_FOREARM, LEFT_HAND);
    private static final List<BodyPart> RIGHT_LEG_PARTS = List.of(RIGHT_THIGH, RIGHT_SHIN, RIGHT_FOOT);
    private static final List<BodyPart> LEFT_LEG_PARTS = List.of(LEFT_THIGH, LEFT_SHIN, LEFT_FOOT);
    /** Обе стороны — для обхода рук и ног. */
    public static final List<Side> SIDES = List.of(Side.RIGHT, Side.LEFT);

    public final String id;
    public final Kind kind;
    public final Side side;
    /** Место на конечности от туловища: 0 — плечо или бедро, 1 — предплечье или голень, 2 — кисть или стопа. */
    public final int pos;
    public final Zone zone;
    /** Доля части в своей зоне (по площади). */
    public final double share;

    BodyPart(String id, Kind kind, Side side, int pos, Zone zone, double share) {
        this.id = id;
        this.kind = kind;
        this.side = side;
        this.pos = pos;
        this.zone = zone;
        this.share = share;
    }

    /** Вся рука от плеча к кисти. */
    public static List<BodyPart> arm(Side side) { return side == Side.LEFT ? LEFT_ARM_PARTS : RIGHT_ARM_PARTS; }

    /** Вся нога от бедра к стопе. */
    public static List<BodyPart> leg(Side side) { return side == Side.LEFT ? LEFT_LEG_PARTS : RIGHT_LEG_PARTS; }

    /** Вся конечность этой части от туловища к краю; у головы и туловища — сама часть. */
    public List<BodyPart> limb() {
        return isArm() ? arm(side) : isLowerLimb() ? leg(side) : List.of(this);
    }

    /** Любая часть руки. */
    public boolean isArm() { return kind == Kind.ARM; }

    public boolean isHand() { return kind == Kind.ARM && pos == 2; }

    /** Бедро, голень или стопа: от них зависит ходьба. */
    public boolean isLowerLimb() { return kind == Kind.LEG || kind == Kind.FOOT; }

    public boolean isThigh() { return kind == Kind.LEG && pos == 0; }

    /** Сюда ложится жгут: плечо, предплечье, бедро, голень. На них же проходит крупная артерия. */
    public boolean acceptsTourniquet() { return isLimb() && pos < 2; }

    /** Часть конечности: можно сломать, зашинировать, отнять. */
    public boolean isLimb() { return kind == Kind.ARM || kind == Kind.LEG || kind == Kind.FOOT; }

    public boolean isTorso() { return kind == Kind.TORSO; }

    /** Жгут на {@code tourniquetPart} перекрывает её саму и всё дальше по той же конечности. */
    public boolean isDistalTo(BodyPart tourniquetPart) {
        if (this == tourniquetPart) return true;
        return isLimb() && tourniquetPart.isLimb() && limb() == tourniquetPart.limb() && pos > tourniquetPart.pos;
    }

    /** Ближе к туловищу по той же конечности; у плеча, бедра, головы и туловища — null. */
    public BodyPart proximal() {
        return isLimb() && pos > 0 ? limb().get(pos - 1) : null;
    }

    public BodyPart mirror() {
        if (!isLimb()) return this;
        return (isArm() ? arm(side.opposite()) : leg(side.opposite())).get(pos);
    }

    /** Часть по id. Прежние «right_arm» и «right_leg» (сохранения, RP Core, команды) — плечо и бедро, то есть вся конечность. */
    public static Optional<BodyPart> byId(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        for (BodyPart p : VALUES) if (p.id.equals(s)) return Optional.of(p);
        return switch (s) {
            case "right_arm" -> Optional.of(RIGHT_UPPER_ARM);
            case "left_arm" -> Optional.of(LEFT_UPPER_ARM);
            case "right_leg" -> Optional.of(RIGHT_THIGH);
            case "left_leg" -> Optional.of(LEFT_THIGH);
            default -> Optional.empty();
        };
    }

    public static BodyPart byOrdinal(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : CHEST;
    }

    public String translationKey() {
        return "rpmedicine.part." + id;
    }

    /** Название того, что отнято вместе с этой частью: плечо — вся рука, бедро — вся нога. */
    public String cutKey() {
        if (!isLimb() || pos > 0) return translationKey();
        return "rpmedicine.part." + (side == Side.LEFT ? "left_" : "right_") + (isArm() ? "arm" : "leg");
    }
}
