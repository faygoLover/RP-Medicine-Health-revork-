package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Prosthesis;

import java.util.random.RandomGenerator;

/**
 * Некроз, ампутация и протезы (ТЗ третьего этапа, п. 5–6). Некроз — шкала части 0–100: растёт от ишемии
 * 100 (забытый жгут), иссушения и тяжёлого сепсиса; до порога обратим (антибиотик и снятая причина), выше —
 * только ампутация. Отсутствующая часть не принимает урон: попадание уходит в соседнюю.
 */
public final class Limbs {
    private Limbs() {}

    // ------------------------------------------------------------------ без рук, без ног (замечание живого теста 26)

    /**
     * Визуальные коды 3D-протезов в старших 16 битах маски видимости (4 бита на конечность):
     * 16..19 правая рука, 20..23 левая рука, 24..27 правая нога, 28..31 левая нога.
     * 0 — нет протеза или надет косметический чехол (виден обычный скин).
     * Рука: 1..3 крюк (плечо/предплечье/кисть), 4..6 манекен, 7..9 механика, 10..12 современный.
     * Нога: 1 стопа (стопа), 2 стопа (голень), 3 пиратская (голень), 4 пиратская (бедро),
     *       5..7 манекен (бедро/голень/стопа), 8..10 механика, 11..13 современный.
     */
    public static int prosthesisShift(BodyPart.Side side, boolean arm) {
        return arm ? (side == BodyPart.Side.RIGHT ? 16 : 20) : (side == BodyPart.Side.RIGHT ? 24 : 28);
    }

    /** 4-битный код видимого 3D-протеза для указанной конечности из маски {@link #missingMask}. */
    public static int prosthesisCode(int mask, BodyPart.Side side, boolean arm) {
        return (mask >>> prosthesisShift(side, arm)) & 0xF;
    }

    /** Уровень ампутации по 4-битному коду протеза: 0 — вся (бедро/плечо), 1 — голень/предплечье, 2 — стопа/кисть, −1 — нет. */
    public static int prosthesisLevel(int code, boolean arm) {
        if (code <= 0) return -1;
        if (arm) return (code - 1) % 3;
        return switch (code) {
            case 1 -> 2;
            case 2, 3 -> 1;
            case 4 -> 0;
            default -> code <= 13 ? (code - 5) % 3 : -1;
        };
    }

    private static int encodeLimbProsthesis(MedicalState m, BodyPart.Side side, boolean arm) {
        var parts = arm ? BodyPart.arm(side) : BodyPart.leg(side);
        BodyPart dist = parts.get(2);
        if (!m.part(dist).missing) return 0;
        BodyPart st = stump(m, dist);
        BodyPartState ps = m.part(st);
        if (ps.prosthesis == Prosthesis.NONE || ps.prosthesisBroken() || ps.prosthesisCovered) return 0;
        int lv = st.pos; // 0=prox, 1=mid, 2=dist
        if (arm) {
            return switch (ps.prosthesis) {
                case HOOK -> 1 + lv;
                case MANNEQUIN_ARM -> 4 + lv;
                case MECHANICAL_ARM -> 7 + lv;
                case MODERN_ARM -> 10 + lv;
                default -> 0;
            };
        }
        return switch (ps.prosthesis) {
            case FOOT -> lv == 1 ? 2 : 1;
            case PEG_LEG -> lv == 0 ? 4 : 3;
            case MANNEQUIN_LEG -> 5 + lv;
            case MECHANICAL_LEG -> 8 + lv;
            case MODERN_LEG -> 11 + lv;
            default -> 0;
        };
    }

    /** Маска отсутствующих частей без протеза (биты 0..14) и 4-битных кодов 3D-протезов (биты 16..31). */
    public static int missingMask(MedicalState m) {
        int mask = 0;
        for (BodyPartState ps : m.parts)
            if (ps.missing && prosthesis(m, ps.part) == Prosthesis.NONE) mask |= 1 << ps.part.ordinal();
        for (BodyPart.Side side : BodyPart.SIDES) {
            mask |= encodeLimbProsthesis(m, side, true) << prosthesisShift(side, true);
            mask |= encodeLimbProsthesis(m, side, false) << prosthesisShift(side, false);
        }
        return mask;
    }

    /** Бит конечности в {@link #sleeveMask}: 0 и 1 — правая и левая рука, 2 и 3 — правая и левая нога. */
    public static int sleeveBit(BodyPart.Side side, boolean arm) {
        return 1 << (arm ? 0 : 2) + (side == BodyPart.Side.RIGHT ? 0 : 1);
    }

    /** На каких видимых протезах чехол под одежду. */
    public static int sleeveMask(MedicalState m) {
        int mask = 0;
        for (BodyPart.Side side : BodyPart.SIDES) {
            for (boolean arm : new boolean[]{true, false}) {
                BodyPart end = (arm ? BodyPart.arm(side) : BodyPart.leg(side)).get(2);
                if (encodeLimbProsthesis(m, side, arm) != 0 && m.part(stump(m, end)).prosthesisSleeve) mask |= sleeveBit(side, arm);
            }
        }
        return mask;
    }

    /** Держать нечем: нет обеих кистей. */
    public static boolean armless(int mask) {
        return (mask & (1 << BodyPart.RIGHT_HAND.ordinal())) != 0 && (mask & (1 << BodyPart.LEFT_HAND.ordinal())) != 0;
    }

    /** Нет обеих ног хотя бы от голени. */
    public static boolean legless(int mask) {
        return (mask & (1 << BodyPart.RIGHT_SHIN.ordinal())) != 0 && (mask & (1 << BodyPart.LEFT_SHIN.ordinal())) != 0;
    }

    /** Лезть по лестнице: нужны руки и хоть одна нога. */
    public static boolean canClimb(int mask) {
        return !armless(mask) && !legless(mask);
    }

    // ------------------------------------------------------------------ зона и конечность целиком

    /**
     * Целостность зоны 0–100: раны всех её частей складываются в один запас, как у прежней цельной руки или ноги.
     * Ишемия и некроз — по худшей части. У головы, туловища и стопы совпадает с целостностью части.
     */
    public static double zoneIntegrity(MedicalState m, BodyPart.Zone zone) {
        double max = 100, severity = 0, ischemia = 0, necrosis = 0;
        for (BodyPart p : zone.parts()) {
            BodyPartState ps = m.part(p);
            max = Math.min(max, ps.maxIntegrity());
            severity += ps.totalSeverity();
            ischemia = Math.max(ischemia, ps.ischemia);
            necrosis = Math.max(necrosis, ps.necrosis);
        }
        return Math.max(0, max - severity - ischemia - necrosis);
    }

    /** Максимум зоны: по самой побитой части. */
    public static double zoneMaxIntegrity(MedicalState m, BodyPart.Zone zone) {
        double max = 100;
        for (BodyPart p : zone.parts()) if (!m.part(p).missing) max = Math.min(max, m.part(p).maxIntegrity());
        return max;
    }

    /** Случайная часть зоны: крупные чаще. */
    public static BodyPart pick(BodyPart.Zone zone, RandomGenerator rnd) {
        var parts = zone.parts();
        if (parts.size() == 1) return parts.get(0);
        double x = rnd.nextDouble();
        for (BodyPart p : parts) if ((x -= p.share) <= 0) return p;
        return parts.get(0);
    }

    /** Случайная присутствующая (не ампутированная) часть зоны, или null, если зоны нет. */
    public static BodyPart pickPresent(MedicalState m, BodyPart.Zone zone, RandomGenerator rnd) {
        double sum = 0;
        for (BodyPart p : zone.parts()) if (!m.part(p).missing) sum += p.share;
        if (sum <= 0) return null;
        double x = rnd.nextDouble() * sum;
        BodyPart last = null;
        for (BodyPart p : zone.parts()) {
            if (m.part(p).missing) continue;
            last = p;
            if ((x -= p.share) <= 0) return p;
        }
        return last;
    }

    /** Культя: самая близкая к туловищу из отсутствующих частей этой конечности. Часть на месте — она сама. */
    public static BodyPart stump(MedicalState m, BodyPart p) {
        while (m.part(p).missing && p.proximal() != null && m.part(p.proximal()).missing) p = p.proximal();
        return p;
    }

    /** Установленный протез (даже сломанный): он стоит на культе и покрывает всё дальше. */
    public static Prosthesis installedProsthesis(MedicalState m, BodyPart p) {
        return m.part(p).missing ? m.part(stump(m, p)).prosthesis : Prosthesis.NONE;
    }

    /** Исправный протез, который заменяет эту отсутствующую часть (сломанный не работает). */
    public static Prosthesis prosthesis(MedicalState m, BodyPart p) {
        if (!m.part(p).missing) return Prosthesis.NONE;
        BodyPartState st = m.part(stump(m, p));
        return st.prosthesisBroken() ? Prosthesis.NONE : st.prosthesis;
    }

    /** На этой отсутствующей части стоит сломанный протез (обломок). */
    public static boolean prosthesisBroken(MedicalState m, BodyPart p) {
        return m.part(p).missing && m.part(stump(m, p)).prosthesisBroken();
    }

    /** Этой рукой нечего держать: кисти нет и исправного протеза руки нет. */
    public static boolean handGone(MedicalState m, BodyPart.Side side) {
        BodyPart hand = BodyPart.arm(side).get(2);
        return m.part(hand).missing && !prosthesis(m, hand).isArm();
    }

    /** Ноги нет хотя бы от голени, и протеза нет. */
    public static boolean legGone(MedicalState m, BodyPart.Side side) {
        BodyPart shin = BodyPart.leg(side).get(1);
        return m.part(shin).missing && prosthesis(m, shin) == Prosthesis.NONE;
    }

    /** Сломана ли рука где угодно. */
    public static boolean armBroken(MedicalState m, BodyPart.Side side) {
        for (BodyPart p : BodyPart.arm(side)) if (m.part(p).hasFracture()) return true;
        return false;
    }

    /** Рукой не удержать оружие: сломано плечо или кисть (предплечье только мешает). */
    public static boolean armUseless(MedicalState m, BodyPart.Side side) {
        for (BodyPart p : BodyPart.arm(side)) if (p.pos != 1 && m.part(p).hasFracture()) return true;
        return false;
    }

    /** Боль зоны: сильнейшая часть плюс доля остальных — как внутри одной прежней части. */
    static double zonePain(MedicalState m, BodyPart.Zone zone, MedicalSettings s) {
        double max = 0, sum = 0;
        for (BodyPart p : zone.parts()) {
            double v = Physiology.partPain(m, m.part(p), s);
            sum += v;
            max = Math.max(max, v);
        }
        return Math.min(100, max + (sum - max) * s.otherPainFactor);
    }

    /** Рука цела и слушается: на ней можно повиснуть, ею можно поймать. */
    public static boolean armWorks(MedicalState m, BodyPart.Side side, MedicalSettings s) {
        for (BodyPart p : BodyPart.arm(side)) {
            BodyPartState ps = m.part(p);
            if (ps.missing || ps.hasFracture() || ps.dislocated) return false;
        }
        return zoneIntegrity(m, BodyPart.arm(side).get(0).zone) >= s.limbIntegrityThreshold;
    }

    /**
     * Сохранение до 15 частей (версия 2): прежние рука и нога прочитаны в плечо и бедро. Отнятая конечность отнята
     * целиком; раны раскладываются по частям, перелом с шиной — в предплечье или голень. Часть на операции не трогаем.
     */
    public static void splitOldLimbs(MedicalState m) {
        for (BodyPart.Zone zone : BodyPart.Zone.VALUES) {
            var parts = zone.parts();
            if (parts.size() < 2) continue;
            BodyPartState root = m.part(parts.get(0));
            if (root.missing) {
                for (BodyPart p : parts) m.part(p).missing = true;
                continue;
            }
            if (root.surgery != BodyPartState.SurgeryStage.NONE) continue;
            var old = new java.util.ArrayList<>(root.wounds);
            root.wounds.clear();
            for (int i = 0; i < old.size(); i++) m.part(parts.get(i % parts.size())).wounds.add(old.get(i));
            BodyPartState mid = m.part(parts.get(1));
            mid.fracture = root.fracture;
            mid.splint = root.splint;
            mid.splintQuality = root.splintQuality;
            mid.fractureHeal = root.fractureHeal;
            mid.fixated = root.fixated;
            mid.fracturesHealed = root.fracturesHealed;
            root.fracture = BodyPartState.Fracture.NONE;
            root.splint = false;
            root.splintQuality = 1.0;
            root.fractureHeal = 0;
            root.fixated = false;
            root.fracturesHealed = 0;
        }
    }

    // ------------------------------------------------------------------ некроз

    public static boolean irreversible(BodyPartState ps, MedicalSettings s) {
        return ps.necrosis >= s.necrosisIrreversible;
    }

    public static void tickNecrosis(MedicalState m, StepInput in, MedicalSettings s) {
        if (!in.slow()) return;
        double dt = in.bodyDt();
        RandomGenerator rnd = in.random;
        boolean antibiotic = m.effect(DrugEffect.ANTIBIOTIC) > 0;
        // Иссушение: начинается на случайной конечности, если некроза ещё нет.
        if (in.withering) {
            boolean any = false;
            for (BodyPartState ps : m.parts) if (ps.necrosis > 0 && !ps.missing) any = true;
            if (!any) {
                // Прежние шесть зон поровну: руки, ноги, стопы.
                BodyPart p = pick(BodyPart.Zone.VALUES[3 + rnd.nextInt(6)], rnd);
                if (!m.part(p).missing) m.part(p).necrosis = 1;
            }
        }
        for (BodyPartState ps : m.parts) {
            if (!ps.part.isLimb() || ps.missing) continue;
            // Тяжёлый сепсис: стопы и кисти могут начать отмирать.
            if (ps.necrosis <= 0 && m.sepsis >= s.necrosisSepsisThreshold && ps.part.pos == 2
                    && rnd.nextDouble() < s.necrosisSepsisChancePerHour * dt / 3600.0) ps.necrosis = 1;
            if (ps.ischemia >= 100 && ps.necrosis <= 0) ps.necrosis = 1;
            if (ps.necrosis <= 0) continue;
            boolean cause = ps.ischemia >= 100 || in.withering || m.sepsis >= s.necrosisSepsisThreshold;
            double rate;
            if (cause) rate = s.necrosisGrowthPerHour;
            else if (irreversible(ps, s)) rate = s.necrosisSelfGrowthPerHour;
            else rate = antibiotic ? -s.necrosisRecoveryPerHour : 0;
            ps.necrosis = Physiology.clamp(ps.necrosis + rate * dt / 3600.0, 0, 100);
        }
    }

    /** Необратимый некроз — источник сепсиса, +% в час за каждую такую часть. */
    public static int necroticParts(MedicalState m, MedicalSettings s) {
        int n = 0;
        for (BodyPartState ps : m.parts) if (!ps.missing && irreversible(ps, s)) n++;
        return n;
    }

    /** Боль некроза: сначала сильная, с отмиранием — онемение. */
    public static double necrosisPain(BodyPartState ps) {
        if (ps.necrosis <= 0 || ps.missing) return 0;
        return ps.necrosis < 50 ? Math.min(60, 10 + ps.necrosis * 1.2) : Math.max(0, (100 - ps.necrosis) * 0.8);
    }

    // ------------------------------------------------------------------ отсутствующие части

    /** Ближе к телу: кисть → предплечье → плечо → грудь, стопа → голень → бедро → живот. */
    public static BodyPart proximal(BodyPart p) {
        if (!p.isLimb()) return p;
        return p.proximal() != null ? p.proximal() : p.isArm() ? BodyPart.CHEST : BodyPart.ABDOMEN;
    }

    /** Часть, которая примет попадание: отсутствующая передаёт его ближе к телу. */
    public static BodyPart present(MedicalState m, BodyPart p) {
        for (int i = 0; i < 4 && m.part(p).missing; i++) p = proximal(p);
        return p;
    }

    /**
     * Смерть: конечности Ампутанта нет с рождения, она не отрастает, выбор и протез остаются.
     * В сохранениях до 0.9.5.1 конечность не записана — берём первую отсутствующую.
     * Черту сняли — тело обычное, конечность возвращается. ГМ вылечил или пришили — смерть её не отнимает.
     */
    public static void keepAmputee(MedicalState from, MedicalState to, boolean amputee) {
        if (!amputee || !from.amputeeDone) return;
        to.amputeeDone = true;
        BodyPart part = BodyPart.byId(from.amputeePart).orElseGet(() -> firstMissingLimb(from));
        if (part == null) return;
        to.amputeePart = part.id;
        if (!from.part(part).missing) return;
        removePart(to, part);
        to.part(part).prosthesis = from.part(part).prosthesis;
        to.part(part).prosthesisDurability = from.part(part).prosthesisDurability;
        to.part(part).prosthesisCovered = from.part(part).prosthesisCovered;
        to.part(part).prosthesisSleeve = from.part(part).prosthesisSleeve;
    }

    private static BodyPart firstMissingLimb(MedicalState m) {
        for (BodyPart p : BodyPart.VALUES) {
            if (p.isLimb() && p.pos == 0 && m.part(p).missing) return p;
        }
        return null;
    }

    /** Отнятый кусок конечности: от какой части и до какой (кисть могла быть потеряна раньше). */
    public record Cut(BodyPart from, BodyPart to) {}

    /** Что отойдёт, если отнять здесь: всё дальше по конечности, что ещё на месте. */
    public static Cut cut(MedicalState m, BodyPart from) {
        BodyPart to = from;
        for (BodyPart p : from.limb()) if (p.pos > to.pos && !m.part(p).missing) to = p;
        return new Cut(from, to);
    }

    /** Отнять часть вместе со всем, что дальше по конечности. Культя — рана на самой части. */
    public static void removePart(MedicalState m, BodyPart p) {
        for (BodyPart d : p.limb()) {
            if (!d.isDistalTo(p)) continue;
            BodyPartState ps = m.part(d);
            ps.clear();
            // Нет конечности — нет и её следов травм (П11).
            ps.clearHistory();
            ps.missing = true;
            // Вместе с рукой ушёл и катетер.
            if (m.catheterPart == d.ordinal()) m.catheterPart = -1;
        }
    }

    /** Вернуть на место {@code part} и всё дальше до {@code to}; то, чего в отнятом куске не было, остаётся культёй. */
    static void attach(MedicalState m, Cut cut) {
        for (BodyPart d : cut.from().limb()) {
            if (d.pos < cut.from().pos || d.pos > cut.to().pos) continue;
            m.part(d).clear();
        }
    }

    /** Команда ГМа: конечность снова цела от туловища до этой части и дальше; чего не было ближе — тоже возвращается. */
    public static void restore(MedicalState m, BodyPart part) {
        for (BodyPart d : part.limb()) {
            if (!d.isDistalTo(part) && !m.part(d).missing) continue;
            m.part(d).clear();
            m.part(d).clearHistory();
        }
    }

    /**
     * Хирургическая ампутация: культя без артериального кровотечения, но открытая — её зашивают отдельным шагом
     * (замечание живого теста 27: операция заканчивалась самим опиливанием). Качество опила — меньше кровит.
     */
    public static Treatments.Result amputate(MedicalState m, BodyPart p, MedicalSettings s, double quality) {
        removePart(m, p);
        Wound stump = new Wound(WoundType.CUT, s.stumpSeverity * (1.2 - 0.4 * Math.max(0, Math.min(1, quality))));
        stump.surgical = true;
        stump.sutured = false;
        stump.infectionStage = Wound.Infection.CLEAN;
        m.part(p).wounds.add(stump);
        return Treatments.Result.ok("amputated");
    }

    /** Травматическая ампутация: рваная культя, артерия, острая боль. */
    public static void traumatic(MedicalState m, BodyPart p, MedicalSettings s) {
        removePart(m, p);
        BodyPartState ps = m.part(p);
        ps.wounds.add(new Wound(WoundType.CUT, s.traumaticStumpSeverity));
        ps.arterial = true;
        m.painSpike(s.traumaticAmputationPain, 60);
    }

    /** Культя зажила: ран на части почти не осталось. */
    public static boolean stumpHealed(BodyPartState ps) {
        if (!ps.missing) return false;
        for (Wound w : ps.wounds) if (w.severity > 2) return false;
        return !ps.arterial;
    }

    /** Какой протез на какую часть: стопа — стопа/голень; пиратская нога — голень/бедро; тиры 2–4 сегментные (любая часть своей конечности); крюк — любая часть руки. */
    public static boolean fits(Prosthesis pr, BodyPart p) {
        return switch (pr) {
            case FOOT -> p.kind == BodyPart.Kind.FOOT || p.kind == BodyPart.Kind.LEG && p.pos == 1;
            case PEG_LEG -> p.kind == BodyPart.Kind.LEG;
            case MANNEQUIN_LEG, MECHANICAL_LEG, MODERN_LEG -> p.isLowerLimb();
            case HOOK, MANNEQUIN_ARM, MECHANICAL_ARM, MODERN_ARM -> p.isArm();
            default -> false;
        };
    }
}
