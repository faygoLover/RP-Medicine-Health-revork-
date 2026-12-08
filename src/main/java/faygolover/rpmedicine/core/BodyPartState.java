package faygolover.rpmedicine.core;

import java.util.ArrayList;
import java.util.List;

/** Состояние одной части тела (п. 2.1 ТЗ). */
public final class BodyPartState {
    public enum Fracture {
        NONE, CLOSED, OPEN;

        public static Fracture byOrdinal(int i) {
            return i >= 0 && i < values().length ? values()[i] : NONE;
        }
    }

    /** Ход операции на части (третий этап, п. 4.1). Порядок — в сохранении. */
    public enum SurgeryStage {
        NONE, OPEN, CLAMPED, RETRACTED;

        public static SurgeryStage byOrdinal(int i) {
            return i >= 0 && i < values().length ? values()[i] : NONE;
        }
    }

    /** Протез на месте отсутствующей части (третий этап, п. 6.2). Порядок — в сохранении. */
    public enum Prosthesis {
        NONE, FOOT, PEG_LEG, HOOK, MECHANICAL_LEG,
        MANNEQUIN_LEG, MANNEQUIN_ARM, MECHANICAL_ARM, MODERN_LEG, MODERN_ARM;

        public static Prosthesis byOrdinal(int i) {
            return i >= 0 && i < values().length ? values()[i] : NONE;
        }

        /** Тир протеза: 0 — нет, 1 — пиратский, 2 — манекен, 3 — механический, 4 — современный. */
        public int tier() {
            return switch (this) {
                case NONE -> 0;
                case FOOT, PEG_LEG, HOOK -> 1;
                case MANNEQUIN_LEG, MANNEQUIN_ARM -> 2;
                case MECHANICAL_LEG, MECHANICAL_ARM -> 3;
                case MODERN_LEG, MODERN_ARM -> 4;
            };
        }

        public boolean isArm() {
            return this == HOOK || this == MANNEQUIN_ARM || this == MECHANICAL_ARM || this == MODERN_ARM;
        }

        public boolean isLeg() {
            return this == FOOT || this == PEG_LEG || this == MANNEQUIN_LEG || this == MECHANICAL_LEG || this == MODERN_LEG;
        }

        /** Можно ли надеть косметический чехол (скрывает протез под обычный скин). */
        public boolean canCover() {
            return tier() >= 2;
        }

        /** Современный протез вживлён — сам игрок снять его не может. */
        public boolean requiresSurgeonRemove() {
            return tier() >= 4;
        }

        /** Множитель износа от урона: манекен хрупче пиратского на 30%, механика прочнее, современный — между ними. */
        public double wearFactor() {
            return switch (tier()) {
                case 2 -> 1.43;
                case 3 -> 0.60;
                case 4 -> 0.85;
                default -> 1.0;
            };
        }
    }

    public enum Tourniquet {
        NONE, CAT, ESMARCH;

        public static Tourniquet byOrdinal(int i) {
            return i >= 0 && i < values().length ? values()[i] : NONE;
        }
    }

    public final BodyPart part;
    public final List<Wound> wounds = new ArrayList<>();

    public Fracture fracture = Fracture.NONE;
    public boolean splint;
    /** Качество шины 0–1. */
    public double splintQuality = 1.0;
    /** Заживление перелома 0–1. */
    public double fractureHeal;

    /** Инородные тела внутри: пули и осколки. */
    public int bullets;
    public int fragments;
    /** Сколько секунд в сети инородные тела внутри (второй этап: долго внутри — выше шанс заражения). */
    public double foreignBodySeconds;

    /** Артериальное кровотечение. Останавливается жгутом или тампонадой гемостатиком. */
    public boolean arterial;
    /** Внутреннее кровотечение, мл/мин (грудь и живот). */
    public double internalBleed;

    public Tourniquet tourniquet = Tourniquet.NONE;
    /** Сколько секунд в сети стоит жгут. */
    public double tourniquetSeconds;
    /** Ишемия от жгута 0–100: снижает целостность и болит. */
    public double ischemia;

    /** Окклюзионная наклейка (грудь). */
    public boolean occlusive;

    /** Вывих (второй этап, п. 7): плечо, локоть, колено, голеностоп. */
    public boolean dislocated;
    /** Мышцы части (тренировки, 0.7.0): 0 — норма, 1 — боль в мышцах, 2 — растяжение, 3 — надрыв. */
    public int muscle;
    /** Сколько секунд в сети ещё заживать нынешней ступени (дойдёт до 0 — ступень ниже). */
    public double muscleSeconds;
    /** Забитые мышцы растёрли разогревающей мазью: болят меньше, проходят быстрее (только ступень 1). */
    public boolean muscleWarmed;
    /** Местная анестезия этой части (третий этап, п. 3), секунд. */
    public double localAnesthesiaSeconds;

    /** Операция на части: вскрыто, зажато, раскрыто (третий этап, п. 4). */
    public SurgeryStage surgery = SurgeryStage.NONE;
    /** Сколько секунд часть открыта; счётчик минутной проверки заражения. */
    public double surgeryOpenSeconds;
    public double surgeryCheckSeconds;
    /** Загрязнение операции: множитель шанса заражения открытой части (место, инструменты, экипировка). */
    public double surgeryContamination = 1.0;
    /** Голова: кость черепа уже вернули на место — осталось зашить, повторная трепанация не предлагается. */
    public boolean skullClosed;
    /** Перелом зафиксирован остеосинтезом: заживает быстрее, шина не нужна. */
    public boolean fixated;
    /** Некроз 0–100 (третий этап, п. 5). */
    public double necrosis;
    /** Части нет (ампутация); протез на её месте и его прочность 0–100 (0 — сломан, остался обломок). */
    public boolean missing;
    public Prosthesis prosthesis = Prosthesis.NONE;
    public double prosthesisDurability = 100.0;
    /** Косметический чехол поверх протеза (тиры 2–4): снаружи виден обычный скин, рвётся при поломке протеза. */
    public boolean prosthesisCovered;
    /** Чехол под одежду (тиры 2–4): выступающие детали спрятаны, поверх — скин с его прозрачностью. Вместо косметического. */
    public boolean prosthesisSleeve;

    // ---------------- Следы травм (П11, docs/15_scars_and_wear.md) ----------------
    // История части: не снимается ни лечением ГМа ({@link #clear}), ни смертью. Стирают вайп персонажа,
    // ампутация, {@code restore} и команда {@code scars}.
    /** Следы травм 0–100: шрамы, сросшиеся переломы, вывихи. Снижают максимум части и с порогов мешают. */
    public double trauma;
    /** Сколько шрамов (для осмотра). */
    public int scars;
    /** Сколько раз здесь срастался перелом и вправлялся вывих. */
    public int fracturesHealed;
    public int dislocations;

    /** Сколько максимума части отнимает единица следов (конфиг {@code trauma_max_loss}; ставит {@code MedicalSettings}). */
    public static volatile double traumaMaxLoss = 0.5;

    public BodyPartState(BodyPart part) {
        this.part = part;
    }

    public double totalSeverity() {
        double sum = 0;
        for (Wound w : wounds) sum += w.severity;
        return sum;
    }

    /**
     * Целостность 0–100: максимум части минус сумма тяжести ран, ишемия и некроз. Пороги (ослабление, разрушение)
     * абсолютные — у части со следами травм запас до них меньше.
     */
    public double integrity() {
        return Math.max(0.0, maxIntegrity() - totalSeverity() - ischemia - necrosis);
    }

    /** Максимум части: 100 минус то, что отняли следы травм. */
    public double maxIntegrity() {
        return Math.max(1.0, 100.0 - Math.max(0, trauma) * traumaMaxLoss);
    }

    /** Целостность от максимума, 0–100: зажившая часть со шрамами — 100 («вылечено», зелёная). */
    public double relativeIntegrity() {
        return integrity() / maxIntegrity() * 100.0;
    }

    /** Есть ли следы травм (часть надо сохранять, даже если она «здорова»). */
    public boolean hasHistory() {
        return trauma > 0 || scars > 0 || fracturesHealed > 0 || dislocations > 0;
    }

    /** Стереть следы травм: вайп, ампутация, новая часть. */
    public void clearHistory() {
        trauma = 0;
        scars = 0;
        fracturesHealed = 0;
        dislocations = 0;
    }

    /** Часть разрушена: целостность почти ноль (заживление на доли процента её не «чинит»). */
    public boolean isDestroyed(MedicalSettings s) {
        return integrity() < s.destroyedIntegrity;
    }

    public boolean hasFracture() {
        return fracture != Fracture.NONE;
    }

    public boolean hasForeignBodies() {
        return bullets > 0 || fragments > 0;
    }

    public boolean hasTourniquet() {
        return tourniquet != Tourniquet.NONE;
    }

    public boolean prosthesisBroken() {
        return prosthesis != Prosthesis.NONE && prosthesisDurability <= 0;
    }

    /** Есть ли что-то, что требует пересчёта (иначе часть «здорова»). */
    public boolean isHealthy() {
        return wounds.isEmpty() && fracture == Fracture.NONE && bullets == 0 && fragments == 0 && !arterial
                && internalBleed <= 0 && tourniquet == Tourniquet.NONE && ischemia <= 0 && !occlusive && !splint && !dislocated && muscle == 0
                && localAnesthesiaSeconds <= 0 && surgery == SurgeryStage.NONE && !fixated && necrosis <= 0 && !missing;
    }

    public boolean anyDressing() {
        for (Wound w : wounds) if (w.isDressed()) return true;
        return false;
    }

    public void clear() {
        wounds.clear();
        fracture = Fracture.NONE;
        splint = false;
        splintQuality = 1.0;
        fractureHeal = 0;
        bullets = 0;
        fragments = 0;
        foreignBodySeconds = 0;
        arterial = false;
        internalBleed = 0;
        tourniquet = Tourniquet.NONE;
        tourniquetSeconds = 0;
        ischemia = 0;
        occlusive = false;
        dislocated = false;
        muscle = 0;
        muscleSeconds = 0;
        muscleWarmed = false;
        localAnesthesiaSeconds = 0;
        surgery = SurgeryStage.NONE;
        surgeryOpenSeconds = 0;
        surgeryCheckSeconds = 0;
        surgeryContamination = 1.0;
        skullClosed = false;
        fixated = false;
        necrosis = 0;
        missing = false;
        prosthesis = Prosthesis.NONE;
        prosthesisDurability = 100.0;
        prosthesisCovered = false;
        prosthesisSleeve = false;
    }

    public void copyFrom(BodyPartState o) {
        wounds.clear();
        for (Wound w : o.wounds) wounds.add(w.copy());
        fracture = o.fracture;
        splint = o.splint;
        splintQuality = o.splintQuality;
        fractureHeal = o.fractureHeal;
        bullets = o.bullets;
        fragments = o.fragments;
        foreignBodySeconds = o.foreignBodySeconds;
        arterial = o.arterial;
        internalBleed = o.internalBleed;
        tourniquet = o.tourniquet;
        tourniquetSeconds = o.tourniquetSeconds;
        ischemia = o.ischemia;
        occlusive = o.occlusive;
        dislocated = o.dislocated;
        muscle = o.muscle;
        muscleSeconds = o.muscleSeconds;
        muscleWarmed = o.muscleWarmed;
        localAnesthesiaSeconds = o.localAnesthesiaSeconds;
        surgery = o.surgery;
        surgeryOpenSeconds = o.surgeryOpenSeconds;
        surgeryCheckSeconds = o.surgeryCheckSeconds;
        surgeryContamination = o.surgeryContamination;
        skullClosed = o.skullClosed;
        fixated = o.fixated;
        necrosis = o.necrosis;
        missing = o.missing;
        prosthesis = o.prosthesis;
        prosthesisDurability = o.prosthesisDurability;
        prosthesisCovered = o.prosthesisCovered;
        prosthesisSleeve = o.prosthesisSleeve;
        trauma = o.trauma;
        scars = o.scars;
        fracturesHealed = o.fracturesHealed;
        dislocations = o.dislocations;
    }
}
