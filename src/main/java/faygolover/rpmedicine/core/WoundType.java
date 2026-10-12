package faygolover.rpmedicine.core;

import java.util.Locale;
import java.util.Optional;

/** Типы ран (п. 3.1 ТЗ). Порядок (ordinal) используется в сохранении и сети — не менять. */
public enum WoundType {
    BRUISE("bruise"),
    CUT("cut"),
    STAB("stab"),
    GUNSHOT("gunshot"),
    SHRAPNEL("shrapnel"),
    BURN("burn"),
    BITE("bite"),
    /** Обморожение (аномалии холода): заживает и лечится как ожог, но со своими числами. */
    FROSTBITE("frostbite");

    public static final WoundType[] VALUES = values();

    public final String id;

    WoundType(String id) {
        this.id = id;
    }

    /** Проникающая рана: в груди даёт пневмоторакс, в груди и животе — внутреннее кровотечение. */
    public boolean isPenetrating() {
        return this == STAB || this == GUNSHOT || this == SHRAPNEL;
    }

    /** Ожог или обморожение: степени 1–3, мазь, без кровотечения. */
    public boolean isThermal() {
        return this == BURN || this == FROSTBITE;
    }

    public static Optional<WoundType> byId(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        for (WoundType t : VALUES) if (t.id.equals(s)) return Optional.of(t);
        return Optional.empty();
    }

    public static WoundType byOrdinal(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : BRUISE;
    }

    public String translationKey() {
        return "rpmedicine.wound." + id;
    }
}
