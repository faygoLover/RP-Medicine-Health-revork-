package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Tourniquet;
import faygolover.rpmedicine.core.MedicalState.Down;
import faygolover.rpmedicine.core.MedicalState.Heart;
import faygolover.rpmedicine.core.MedicalState.Pneumo;

import java.util.random.RandomGenerator;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Лечение: проверка «лечение нужно» (предмет не тратится, игрок видит причину), выбор части тела
 * при быстром применении и сам эффект с учётом ошибки медика (п. 6 ТЗ).
 */
public final class Treatments {
    private Treatments() {}

    /** Итог применения. Ключи сообщений — {@code rpmedicine.treat.<key>}. */
    public static final class Result {
        public final boolean applied;
        public final boolean consumed;
        public final String key;
        public final double[] args;
        /** Слова после чисел: ключи {@code rpmedicine.word.<w>} (приборы второго этапа). */
        public final String[] words;

        private Result(boolean applied, boolean consumed, String key, double... args) {
            this(applied, consumed, key, new String[0], args);
        }

        private Result(boolean applied, boolean consumed, String key, String[] words, double... args) {
            this.applied = applied;
            this.consumed = consumed;
            this.key = key;
            this.args = args;
            this.words = words;
        }

        /** Показание прибора словами; предмет не расходуется. */
        public static Result reading(String key, String... words) {
            return new Result(true, false, key, words);
        }

        public static Result ok(String key, double... args) {
            return new Result(true, true, key, args);
        }

        /** Применено, но предмет не расходуется (приборы, удержание). */
        public static Result okKeep(String key, double... args) {
            return new Result(true, false, key, args);
        }

        /** Ошибка медика: предмет потрачен, эффекта нет или он слабее. */
        public static Result failed(String key, double... args) {
            return new Result(false, true, key, args);
        }
    }

    /** Что несёт предмет сверх действия: пакет крови, препарат. */
    public interface Extra {}

    /** Инструмент: стерилен ли (пинцет; нестерильный — выше шанс заражения раны). */
    public record Instrument(boolean sterile) implements Extra {}

    /** Какой орган изъять (выбор медика). */
    public record OrganPick(Organ organ) implements Extra {}

    /** Орган в контейнере для пересадки: повреждение, группа донора, испорчен ли. */
    public record DonorOrgan(Organ organ, double damage, BloodType donor, boolean spoiled) implements Extra {}

    /** Отнятая конечность для пришивания: от какой части до какой и свежая ли. */
    public record Limb(Limbs.Cut cut, boolean fresh) implements Extra {}

    /** Протез в руках медика и его прочность 0–100 (снятый помнит износ). */
    public record Prosthetic(BodyPartState.Prosthesis type, double durability) implements Extra {
        public Prosthetic(BodyPartState.Prosthesis type) {
            this(type, 100.0);
        }
    }

    /** Косметический чехол на протез (тиры 2–4). */
    /** {@code sleeve} — чехол под одежду, иначе косметический. */
    public record ProstheticCover(boolean sleeve) implements Extra {}

    /** На культе можно только это: перевязать, зашить, жгут, мазь, протез, сканер. */
    private static boolean allowedOnStump(TreatmentAction a) {
        return switch (a) {
            case BANDAGE, PRESSURE_DRESSING, HEMOSTATIC, SUTURE, SCISSORS, DRUG_TOPICAL, TOURNIQUET, ESMARCH, INSTALL_PROSTHESIS, SCANNER -> true;
            default -> false;
        };
    }

    /** Препарат с выбранной дозой (шприц и ампула, медицина 4+): 1 — стандартная доза инъектора. */
    /** Препарат с дозой и путём введения (ручка — в мышцу, шприц — в вену; решения, п. 1.16). */
    public record Dosed(Drug drug, double dose, DrugLevels.Route route) implements Extra {
        public Dosed(Drug drug, double dose) {
            this(drug, dose, DrugLevels.routeOf(drug));
        }
    }

    /** Доза шприцем для встроенных уколов (морфин, адреналин, ТХК): доля стандартной, 0,5–2 (замечание 66). */
    public record ActionDose(double dose) implements Extra {}

    /** Действия, для которых медик со шприцем выбирает дозу. */
    public static final Set<TreatmentAction> DOSE_ACTIONS = EnumSet.of(TreatmentAction.MORPHINE,
            TreatmentAction.ADRENALINE, TreatmentAction.TXA);

    /** Действующая доза с поправкой на вес (как у препаратов, Drugs.weightFactor): стандартная рассчитана на 70 кг. */
    static double effectiveDose(MedicalState m, Extra extra, MedicalSettings s) {
        double dose = extra instanceof ActionDose ad ? ad.dose() : 1.0;
        return dose * Drugs.weightFactor(m, s);
    }

    /** Препарат из «содержимого» предмета (с дозой или без). */
    public static Drug drugOf(Extra extra) {
        if (extra instanceof Drug d) return d;
        if (extra instanceof Dosed ds) return ds.drug();
        return null;
    }

    /** Содержимое пакета крови для переливания: группа (null — не подписан), объём, испорчен ли. */
    public record Bag(BloodType type, double volume, boolean spoiled) implements Extra {}

    // ------------------------------------------------------------------ проверка «лечение нужно»

    /** null — лечение нужно; иначе ключ причины ({@code rpmedicine.refuse.<key>}). */
    public static String check(MedicalState m, BodyPart part, TreatmentAction a, MedicalSettings s) {
        return check(m, part, a, s, null);
    }

    /** То же с содержимым предмета (препарат). */
    public static String check(MedicalState m, BodyPart part, TreatmentAction a, MedicalSettings s, Extra extra) {
        if (a == TreatmentAction.DRUG || a == TreatmentAction.DRUG_TOPICAL)
            return drugOf(extra) != null ? Drugs.check(m, part, drugOf(extra), s) : "no_effect";
        BodyPartState ps = m.part(part);
        if (Surgery.isSurgical(a)) return Surgery.check(m, part, a, s, extra);
        if (a.target == TreatmentAction.Target.PART && ps.missing
                && (!allowedOnStump(a) || a != TreatmentAction.INSTALL_PROSTHESIS && Limbs.stump(m, part) != part)) return "part_missing";
        if (a == TreatmentAction.INSTALL_PROSTHESIS) {
            if (!ps.missing) return "not_missing";
            // Косметический чехол: надевается на уже установленный исправный протез тира 2+.
            if (extra instanceof ProstheticCover) {
                BodyPartState st = m.part(Limbs.stump(m, part));
                if (st.prosthesis == BodyPartState.Prosthesis.NONE || st.prosthesisBroken()) return "prosthesis_no_cover_target";
                if (!st.prosthesis.canCover()) return "prosthesis_cant_cover";
                if (st.prosthesisCovered || st.prosthesisSleeve) return "prosthesis_already_covered";
                return null;
            }
            // Протез стопы — только на живую голень: без неё ставят деревянную ногу (замечание 81).
            if (Limbs.stump(m, part) != part) 
                return extra instanceof Prosthetic pr && pr.type() == BodyPartState.Prosthesis.FOOT && part.kind == BodyPart.Kind.FOOT
                        ? "prosthesis_need_leg" : "prosthesis_not_stump";
            if (ps.prosthesis != BodyPartState.Prosthesis.NONE)
                return ps.prosthesisBroken() ? "prosthesis_broken_first" : "prosthesis_already";
            if (extra instanceof Prosthetic pr && !Limbs.fits(pr.type(), part)) return "prosthesis_wrong_part";
            return Limbs.stumpHealed(ps) ? null : "stump_not_healed";
        }
        switch (a) {
            case BANDAGE, PRESSURE_DRESSING -> {
                for (Wound w : ps.wounds) if (!w.isDressed() && w.type != WoundType.BRUISE) return null;
                if (ps.fracture == BodyPartState.Fracture.OPEN && !ps.anyDressing()) return null;
                return "nothing_to_dress";
            }
            case HEMOSTATIC -> {
                if (ps.arterial) return null;
                for (Wound w : ps.wounds) if (w.dressing != Dressing.HEMOSTATIC && w.rawBleed(s) > s.moderateBleedMax) return null;
                return "no_heavy_bleeding";
            }
            case TOURNIQUET, ESMARCH -> {
                // Жгут на шею (замечание 35): кому и кто может — решает сервер (уровень, пациент без сознания или связан).
                if (part == BodyPart.HEAD) return m.neckTourniquet != Tourniquet.NONE ? "tourniquet_already" : null;
                if (!part.acceptsTourniquet()) return "tourniquet_limb_only";
                if (ps.hasTourniquet()) return "tourniquet_already";
                if (limbNeedsTourniquet(m, part, s)) return null;
                return "tourniquet_not_needed";
            }
            case SPLINT -> {
                if (!part.isLimb()) return part == BodyPart.CHEST ? "splint_ribs" : "splint_limb_only";
                if (!ps.hasFracture()) return "no_fracture";
                if (ps.splint) return "splint_already";
                return null;
            }
            case OCCLUSIVE -> {
                if (part != BodyPart.CHEST) return "chest_only";
                if (ps.occlusive) return "occlusive_already";
                if (m.pneumo != Pneumo.NONE) return null;
                for (Wound w : ps.wounds) if (w.type.isPenetrating()) return null;
                return "no_chest_wound";
            }
            case NEEDLE -> {
                if (part != BodyPart.CHEST) return "chest_only";
                if (m.pneumo != Pneumo.TENSION) return "no_tension";
                return null;
            }
            case INHALER -> {
                return null;
            }
            case PAINKILLER -> {
                if (m.painkillerSeconds > 0) return "already_active";
                return m.rawPain >= 5 ? null : "no_pain";
            }
            case MORPHINE -> {
                return m.rawPain >= 5 || m.morphineSeconds > 0 ? null : "no_pain";
            }
            case ADRENALINE -> {
                return null;
            }
            case TXA -> {
                // Без проверки «нужно ли» (замечание 10.10, Ф40): транексамовую колют профилактически.
                return null;
            }
            case STABILIZE -> {
                if (m.down != Down.KNOCKDOWN) return "not_knocked_down";
                return m.stabilizationUsed ? "stabilization_used" : null;
            }
            case SURGICAL_KIT -> {
                if (!part.isTorso()) return "torso_only";
                return ps.internalBleed > 0 ? null : "no_internal";
            }
            case CATHETER -> {
                if (!part.isArm()) return "catheter_arm_only";
                return m.catheterPart >= 0 ? "catheter_already" : null;
            }
            case SALINE -> {
                if (m.salineDripRemaining > 0 || m.bloodDripRemaining > 0) return "already_dripping";
                double normal = m.normalBlood(s);
                if (m.bloodVolume >= normal * 0.97) return "volume_ok";
                if (m.saline >= normal * s.salineMaxFraction - 1) return "saline_limit";
                return null;
            }
            case AMMONIA -> {
                if (m.effect(DrugEffect.ANESTHESIA) > 0) return "under_anesthesia";
                if (m.down == Down.FAINT) return null;
                if (m.down == Down.KNOCKDOWN) return Physiology.lifeThreat(m, s) ? "ammonia_threat" : null;
                if (m.down == Down.CLINICAL) return "ammonia_threat";
                return "not_unconscious";
            }
            case AIRWAY -> {
                // Без сознания любого вида: обморок, нокдаун, клиническая смерть, наркоз — или зафиксирован.
                if (m.down == Down.NONE && !m.restrained) return "not_unconscious";
                if (m.intubated) return "intubated_already";
                return m.airway ? "airway_already" : null;
            }
            case INTUBATE -> {
                if (m.down == Down.NONE && !m.restrained) return "not_unconscious";
                return m.intubated ? "intubated_already" : null;
            }
            case AMBU -> {
                if (m.respiratoryArrest || m.pulseless() || m.down != Down.NONE && m.spo2 < 92) return null;
                return "breathing_ok";
            }
            case DEFIBRILLATOR -> {
                // Дефибриллятор сам анализирует ритм (как АВД): разряд показан при фибрилляции и нестабильной ЖТ,
                // на остальных ритмах отказ называет ритм (docs/17_resuscitation.md).
                return switch (m.heart) {
                    case FIBRILLATION -> null;
                    case VT -> Physiology.vtUnstable(m, s) ? null : "no_shockable_vt";
                    case ARREST -> "no_shockable_asystole";
                    case PEA -> "no_shockable_pea";
                    case NORMAL -> "no_shockable";
                };
            }
            case CPR -> {
                return m.pulseless() ? null : "pulse_present";
            }
            case PULSE_OXIMETER, TONOMETER, GLUCOMETER -> {
                return null;
            }
            case BLOOD_BAG -> {
                if (m.bloodDripRemaining > 0 || m.salineDripRemaining > 0) return "already_dripping";
                if (m.bloodVolume - m.saline >= m.normalBlood(s) * 0.97) return "volume_ok";
                return null;
            }
            case BLOOD_COLLECT -> {
                if (m.bloodDripRemaining > 0) return "already_dripping";
                if (m.bloodFraction(s) < 1 - s.donationMaxLossFraction || m.isDown()) return "donor_low";
                return null;
            }
            case REDUCE -> {
                return ps.dislocated ? null : "no_dislocation";
            }
            case TWEEZERS -> {
                return ps.hasForeignBodies() ? null : "no_foreign_body";
            }
            case SUTURE -> {
                // На вскрытой части — остановить кровотечение, восстановить орган или закрыть операцию.
                // Вскрытый череп не зашивают, пока кость не на месте (замечание 18).
                if (Surgery.skullBoneFirst(m, ps)) return "skull_bone_first";
                if (Surgery.sutureOnOpen(ps)) return null;
                boolean any = false;
                for (Wound w : ps.wounds) if (w.canBeSutured() && !w.sutured) any = true;
                if (!any) return "nothing_to_suture";
                return ps.hasForeignBodies() ? "foreign_body_first" : null;
            }
            case SCISSORS -> {
                for (Wound w : ps.wounds) if (w.sutured) return null;
                return "no_sutures";
            }
            default -> {
                return null;
            }
        }
    }

    /** Нужен ли жгут: артерия или сильное кровотечение на этой конечности или дальше по ней. */
    public static boolean limbNeedsTourniquet(MedicalState m, BodyPart limb, MedicalSettings s) {
        for (BodyPartState ps : m.parts) {
            if (!ps.part.isDistalTo(limb)) continue;
            if (ps.arterial) return true;
            // Жгут накладывается и поверх повязки: смотрим на кровотечение раны без неё.
            for (Wound w : ps.wounds) if (w.rawBleed(s) > s.moderateBleedMax && w.bleed(s) > 1) return true;
            for (Wound w : ps.wounds) if (w.bleed(s) > s.slightBleedMax) return true;
            if (ps.fracture == BodyPartState.Fracture.OPEN) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ быстрый способ: выбор части

    /** Часть, где предмет нужнее всего; null — нигде не нужен. */
    public static BodyPart bestPart(MedicalState m, TreatmentAction a, MedicalSettings s) {
        return bestPart(m, a, s, null);
    }

    public static BodyPart bestPart(MedicalState m, TreatmentAction a, MedicalSettings s, Extra extra) {
        // Местная анестезия — в самую больную часть (третий этап).
        if (a == TreatmentAction.DRUG && drugOf(extra) != null && Drugs.isLocal(drugOf(extra))) return Drugs.localPart(m, s);
        if (a == TreatmentAction.DRUG && drugOf(extra) != null && drugOf(extra).special() == Drug.Special.REGENERINE) return Drugs.scarredPart(m);
        if (a.target != TreatmentAction.Target.PART) return BodyPart.CHEST;
        if (a == TreatmentAction.DRUG_TOPICAL) return drugOf(extra) != null ? Drugs.bestPart(m, drugOf(extra), s) : null;
        BodyPart best = null;
        double bestScore = 0;
        for (BodyPart p : BodyPart.VALUES) {
            // Жгут сам на шею не ложится — только если медик выбрал голову в панели.
            if (p == BodyPart.HEAD && (a == TreatmentAction.TOURNIQUET || a == TreatmentAction.ESMARCH)) continue;
            if (check(m, p, a, s, extra) != null) continue;
            double score = partScore(m, m.part(p), a, s);
            if (best == null || score > bestScore) {
                best = p;
                bestScore = score;
            }
        }
        return best;
    }

    private static double partScore(MedicalState m, BodyPartState ps, TreatmentAction a, MedicalSettings s) {
        double bleed = 0;
        for (Wound w : ps.wounds) if (!w.isDressed()) bleed += w.bleed(s);
        return switch (a) {
            case HEMOSTATIC -> (ps.arterial ? 1000 : 0) + bleed;
            case TOURNIQUET, ESMARCH -> {
                double sum = 0;
                for (BodyPartState o : m.parts) {
                    if (!o.part.isDistalTo(ps.part)) continue;
                    if (o.arterial) sum += 1000;
                    for (Wound w : o.wounds) sum += w.bleed(s);
                }
                yield sum;
            }
            case SPLINT -> ps.part.isLowerLimb() ? 2 : 1;
            case SURGICAL_KIT -> ps.internalBleed;
            case TWEEZERS -> ps.bullets * 2 + ps.fragments;
            default -> bleed + 0.01 * ps.totalSeverity();
        };
    }

    // ------------------------------------------------------------------ применение вопреки отказу

    /**
     * Отказы, которые медик может продавить повторным применением (решения, п. 1.13): предмет
     * тратится, эффекта нет или он вредит. Остальные отказы жёсткие: не та часть тела, пациент в
     * сознании не даётся, нет нужного инструмента.
     */
    public static final Set<String> FORCEABLE = Set.of(
            "nothing_to_dress", "no_heavy_bleeding", "tourniquet_not_needed", "no_fracture", "no_chest_wound", "no_tension",
            "already_active", "no_pain", "no_bleeding", "no_internal", "volume_ok", "saline_limit", "no_shockable",
            "no_dislocation", "no_foreign_body", "nothing_to_suture", "ammonia_threat", "occlusive_already", "splint_already",
            "no_opioids", "no_fever", "sugar_normal", "no_bradycardia", "no_agitation", "no_transplant",
            "no_open_wound", "no_infection_here", "not_needed", "no_shockable_vt", "no_shockable_asystole", "no_shockable_pea");

    /** Процедура в сознании на столе с фиксацией: без обезболивания — сильная острая боль. */
    static void awakeProcedurePain(MedicalState m, MedicalSettings s) {
        if (m.down != Down.NONE || !m.restrained) return;
        m.acutePain = Math.max(m.acutePain, s.restrainedProcedurePain);
        m.acutePainSeconds = Math.max(m.acutePainSeconds, 20);
    }

    /** Применить, хотя проверка отказала: последствия ошибки. */
    public static Result applyForced(MedicalState m, BodyPart part, TreatmentAction a, RandomGenerator rnd, MedicalSettings s, Extra extra) {
        BodyPartState ps = m.part(part);
        switch (a) {
            case NEEDLE -> {
                // Игла в здоровую грудь — сама даёт пневмоторакс.
                Injuries.mergeWound(ps, WoundType.STAB, 6, s);
                if (m.pneumo == Pneumo.NONE) {
                    m.pneumo = Pneumo.OPEN;
                    m.pneumoTimer = Physiology.lerp(s.pneumoSealMinSeconds, s.pneumoSealMaxSeconds, rnd.nextDouble());
                }
                return Result.failed("forced_needle");
            }
            case DEFIBRILLATOR -> {
                // Разряд по бьющемуся сердцу: может сорвать ритм; ожог кожи. По асистолии и ПЭА — только ожог.
                Injuries.mergeWound(m.part(BodyPart.CHEST), WoundType.BURN, 4, s);
                if (m.beating() && rnd.nextDouble() < 0.5) {
                    m.heart = Heart.FIBRILLATION;
                    m.fibrillationSeconds = 0;
                    return Result.failed("forced_defib_fibrillation");
                }
                return Result.failed("forced_defib");
            }
            case TOURNIQUET, ESMARCH, SPLINT, OCCLUSIVE, PAINKILLER, MORPHINE, TXA, SALINE, AMMONIA, CATHETER, ADRENALINE, DRUG, DRUG_TOPICAL, INHALER -> {
                // Эффект как обычно: жгут без нужды пережимает здоровую ногу, лишняя доза — передозировка.
                if (a == TreatmentAction.PAINKILLER && m.painkillerSeconds > 0) m.nauseaSeconds = Math.max(m.nauseaSeconds, 120);
                if ((a == TreatmentAction.TOURNIQUET || a == TreatmentAction.ESMARCH) && ps.hasTourniquet())
                    return Result.failed("forced_wasted");
                return apply(m, part, a, false, rnd, s, extra);
            }
            case SURGICAL_KIT -> {
                // Полезли внутрь без нужды — сами наделали кровотечение.
                ps.internalBleed = Math.max(ps.internalBleed, 10);
                Injuries.mergeWound(ps, WoundType.CUT, 12, s);
                return Result.failed("forced_surgery");
            }
            default -> {
                return Result.failed("forced_wasted");
            }
        }
    }

    // ------------------------------------------------------------------ применение

    /**
     * Применяет действие. {@code error} — медик ошибся (решает вызывающий по шансу ошибки):
     * предмет потрачен, эффект слабее.
     */
    public static Result apply(MedicalState m, BodyPart part, TreatmentAction a, boolean error, RandomGenerator rnd, MedicalSettings s) {
        return apply(m, part, a, error, rnd, s, null);
    }

    public static Result apply(MedicalState m, BodyPart part, TreatmentAction a, boolean error, RandomGenerator rnd, MedicalSettings s, Extra extra) {
        return apply(m, part, a, error, rnd, s, extra, 1.0);
    }

    /**
     * {@code extra} — содержимое предмета (пакет крови, препарат, инструмент); {@code quality} — качество
     * мини-игры 0–1 (прогресс-бар — 1): повязка держит лучше, швы крепче, меньше боль.
     */
    public static Result apply(MedicalState m, BodyPart part, TreatmentAction a, boolean error, RandomGenerator rnd, MedicalSettings s,
                               Extra extra, double quality) {
        double q = Physiology.clamp(quality, 0, 1);
        if (a == TreatmentAction.DRUG || a == TreatmentAction.DRUG_TOPICAL) {
            if (extra instanceof Dosed ds) return Drugs.apply(m, part, ds.drug(), error, rnd, s, ds.dose(), ds.route());
            return extra instanceof Drug d ? Drugs.apply(m, part, d, error, rnd, s) : Result.failed("no_effect");
        }
        Bag bag = extra instanceof Bag b ? b : null;
        BodyPartState ps = m.part(part);
        if (a == TreatmentAction.ORGAN_REMOVE || a == TreatmentAction.TRANSPLANT || a == TreatmentAction.REATTACH)
            return Surgery.applyTransfer(m, part, a, error, rnd, s, extra, q);
        if (Surgery.isSurgical(a))
            return Surgery.apply(m, part, a, error, rnd, s, extra instanceof Surgery.Context c ? c : Surgery.Context.DEFAULT);
        if (a == TreatmentAction.SUTURE && Surgery.sutureOnOpen(ps)) return Surgery.suture(m, ps, error, q, rnd, s);
        if (a == TreatmentAction.INSTALL_PROSTHESIS) {
            if (extra instanceof ProstheticCover c) {
                BodyPartState st = m.part(Limbs.stump(m, part));
                if (c.sleeve()) {
                    st.prosthesisSleeve = true;
                    return Result.ok("prosthesis_sleeve");
                }
                st.prosthesisCovered = true;
                return Result.ok("prosthesis_covered");
            }
            if (!(extra instanceof Prosthetic pr)) return Result.failed("no_effect");
            if (error) return Result.failed("prosthesis_poor");
            ps.prosthesis = pr.type();
            ps.prosthesisDurability = pr.durability();
            ps.prosthesisCovered = false;
            ps.prosthesisSleeve = false;
            return Result.ok("prosthesis_installed");
        }
        if (a == TreatmentAction.TWEEZERS && ps.surgery == BodyPartState.SurgeryStage.RETRACTED && ps.hasForeignBodies())
            return Surgery.extractAll(m, ps, s);
        switch (a) {
            case BANDAGE -> {
                dress(ps, Dressing.BANDAGE, error, q, s);
                return error ? Result.failed("dressing_poor") : Result.ok("bandaged");
            }
            case PRESSURE_DRESSING -> {
                dress(ps, Dressing.PRESSURE, error, q, s);
                return error ? Result.failed("dressing_poor") : Result.ok("pressure_applied");
            }
            case HEMOSTATIC -> {
                dress(ps, Dressing.HEMOSTATIC, error, q, s);
                if (!error && ps.arterial) ps.arterial = false;
                return error ? Result.failed("dressing_poor") : Result.ok("hemostatic_applied");
            }
            case TOURNIQUET, ESMARCH -> {
                if (a == TreatmentAction.ESMARCH && rnd.nextDouble() < s.esmarchBreakChance) return Result.failed("esmarch_broke");
                if (error) return Result.failed("tourniquet_loose");
                if (part == BodyPart.HEAD) {
                    m.neckTourniquet = a == TreatmentAction.ESMARCH ? Tourniquet.ESMARCH : Tourniquet.CAT;
                    m.neckTourniquetSeconds = 0;
                    return Result.ok("neck_tourniquet_applied");
                }
                ps.tourniquet = a == TreatmentAction.ESMARCH ? Tourniquet.ESMARCH : Tourniquet.CAT;
                ps.tourniquetSeconds = 0;
                return Result.ok("tourniquet_applied");
            }
            case SPLINT -> {
                ps.splint = true;
                ps.splintQuality = error ? 0.5 : 1.0;
                return error ? Result.failed("splint_poor") : Result.ok("splinted");
            }
            case OCCLUSIVE -> {
                if (error) return Result.failed("occlusive_leaks");
                ps.occlusive = true;
                return Result.ok("occlusive_applied");
            }
            case NEEDLE -> {
                if (error) {
                    Injuries.mergeWound(ps, WoundType.STAB, 8, s);
                    return Result.failed("needle_missed");
                }
                m.pneumo = Pneumo.OPEN;
                m.tensionProgress = 0;
                m.pneumoTimer = Physiology.lerp(s.pneumoSealMinSeconds, s.pneumoSealMaxSeconds, rnd.nextDouble());
                return Result.ok("decompressed");
            }
            case INHALER -> {
                boolean attack = m.asthmaAttackSeconds > 0;
                m.asthmaAttackSeconds = 0;
                m.asthmaLoad = Math.min(m.asthmaLoad, 30);
                m.inhalerSeconds = s.inhalerSeconds;
                return Result.ok(attack ? "inhaler_attack_stopped" : "inhaler_used");
            }
            case PAINKILLER -> {
                m.painkillerDelay = s.painkillerDelaySeconds;
                m.painkillerSeconds = s.painkillerMinutes * 60.0 * (error ? 0.5 : 1.0);
                return error ? Result.failed("dose_partial") : Result.ok("painkiller_taken");
            }
            case MORPHINE -> {
                double dz = effectiveDose(m, extra, s);
                // «Стойкий организм»: та же доза действует слабее, но и передозировка — от большей (решение 26.11).
                double felt = dz * Substances.resistance(m, s);
                // Повторная доза или больше полуторной на вес пациента — передозировка.
                boolean overdose = m.morphineSeconds > 0 || felt >= 1.5;
                m.morphineDelay = m.morphineSeconds > 0 ? 0 : s.morphineDelaySeconds;
                m.morphineSeconds = s.morphineMinutes * 60.0 * (error ? 0.5 : 1.0) * Math.min(2.0, felt) * Substances.durationFactor(m, Substance.OPIOID);
                Substances.dose(m, Substance.OPIOID, dz, PatientTraits.NONE, rnd, s);
                if (overdose) {
                    m.morphineOverdoseSeconds = s.morphineMinutes * 30.0;
                    if (rnd.nextDouble() < s.morphineOverdoseArrestChance) m.respiratoryArrest = true;
                    return Result.ok("morphine_overdose");
                }
                return error ? Result.failed("dose_partial") : Result.ok("morphine_injected");
            }
            case ADRENALINE -> {
                boolean healthy = m.heart == Heart.NORMAL && m.down == Down.NONE && m.pressure >= 90;
                double dz = effectiveDose(m, extra, s);
                // Дозы копятся в крови (уровень), потолок — adrenalineMaxLevel. Повтор не запрещён: вред только от
                // высокого уровня (Physiology.tickCirculation), а не от числа уколов.
                double cap = s.adrenalineInjectionSeconds * s.adrenalineMaxLevel;
                m.adrenalineInjectionSeconds = Math.min(cap, m.adrenalineInjectionSeconds
                        + s.adrenalineInjectionSeconds * (error ? 0.5 : 1.0) * Math.min(2.0, dz));
                m.pendingStamina += s.adrenalineStamina * Math.min(2.0, dz);
                // Лёгкий откат после конца действия, как у стимуляторов (запрос 26.11).
                Stims.adrenaline(m, m.adrenalineInjectionSeconds, s);
                // Здоровому — шанс сорвать ритм.
                double fib = healthy ? s.adrenalineHealthyFibrillationChance : 0;
                if (rnd.nextDouble() < fib) {
                    m.heart = Heart.FIBRILLATION;
                    m.fibrillationSeconds = 0;
                    return Result.ok("adrenaline_harm");
                }
                return error ? Result.failed("dose_partial") : Result.ok("adrenaline_injected");
            }
            case TXA -> {
                m.txaSeconds = s.txaMinutes * 60.0 * (error ? 0.5 : 1.0) * Math.min(2.0, effectiveDose(m, extra, s));
                return error ? Result.failed("dose_partial") : Result.ok("txa_injected");
            }
            case SURGICAL_KIT -> {
                if (error) {
                    ps.internalBleed *= 0.5;
                    return Result.failed("surgery_partial");
                }
                ps.internalBleed = 0;
                return Result.ok("internal_stopped");
            }
            case STABILIZE -> {
                m.stabilizationUsed = true;
                m.stabilizedSeconds = s.stabilizationSeconds * (error ? 0.5 : 1.0);
                return error ? Result.failed("stabilization_partial") : Result.ok("stabilized");
            }
            case CATHETER -> {
                // Промах: вена «лопнула» — катетера нет, катетер потрачен.
                if (error) return Result.failed("catheter_failed");
                m.catheterPart = part.ordinal();
                return Result.ok("catheter_placed");
            }
            case SALINE -> {
                double vol = s.salineVolume * (error ? 0.5 : 1.0);
                m.salineDripRemaining = vol;
                m.salineDripRate = vol / Math.max(1, s.salineDripSeconds);
                return error ? Result.failed("saline_infiltrated") : Result.ok("saline_started");
            }
            case AMMONIA -> {
                if (error) return Result.failed("no_effect");
                m.painShock = false;
                m.shockAccum = 0;
                m.shockLimit = 0;
                m.concussionKoSeconds = 0;
                m.wakeSeconds = 0;
                return Result.ok("ammonia_used");
            }
            case AIRWAY -> {
                awakeProcedurePain(m, s);
                if (error) return Result.failed("airway_failed");
                m.airway = true;
                return Result.ok("airway_placed");
            }
            case INTUBATE -> {
                awakeProcedurePain(m, s);
                // Ошибка — трубка в пищевод: не дышит, пока не заметят (короткая гипоксия), трубка потрачена.
                if (error) {
                    m.spo2 = Math.max(0, m.spo2 - 10);
                    return Result.failed("intubation_failed");
                }
                m.intubated = true;
                m.airway = false;
                return Result.ok("intubated");
            }
            case AMBU -> {
                m.ambuSeconds = Math.max(m.ambuSeconds, error ? 0.8 : 1.5);
                return Result.okKeep("ventilating");
            }
            case CPR -> {
                m.cprSeconds = Math.max(m.cprSeconds, error ? 0.8 : 1.5);
                return Result.okKeep("cpr");
            }
            case DEFIBRILLATOR -> {
                if (error) return Result.failed("shock_failed");
                // Нестабильная ЖТ с пульсом: кардиоверсия, ритм не срывается.
                if (m.heart == Heart.VT) {
                    if (rnd.nextDouble() < Physiology.cardioversionChance(m, s)) {
                        Physiology.convertToSinus(m);
                        return Result.ok("rhythm_restored");
                    }
                    return Result.ok("shock_no_effect");
                }
                // Фибрилляция: шанс по волне, вклады адреналина, лидокаина и СЛР, множитель причин.
                if (rnd.nextDouble() < Physiology.shockChance(m, s)) {
                    Physiology.restartHeart(m, s);
                    return Result.ok("rhythm_restored");
                }
                // Не завелось: если есть заметная причина — назвать её (замечание 11).
                String blocker = Physiology.restartBlocker(m, s);
                return Result.ok(blocker != null ? "shock_blocked_" + blocker : "shock_no_effect");
            }
            case PULSE_OXIMETER -> {
                boolean pulse = m.beating();
                return Result.okKeep("oximeter", pulse ? Math.round(m.heartRate) : 0, pulse ? Math.round(m.spo2) : 0);
            }
            case GLUCOMETER -> {
                return Result.okKeep("glucometer", Math.round(m.bloodSugar * 10) / 10.0);
            }
            case TONOMETER -> {
                // Провал мини-игры — не расслышали тоны, результата нет (замечание 10.10, Ф41).
                if (error) return Result.reading("unclear");
                if (m.pulseless() || m.pressure < 20) return Result.okKeep("tonometer_none");
                double sys = Math.round(m.pressure);
                double dia = Math.round(m.pressure * 0.65);
                return Result.okKeep("tonometer", sys, dia);
            }
            case BLOOD_BAG -> {
                if (bag == null) return Result.failed("no_effect");
                // Промах мимо вены: половина пакета уходит под кожу.
                double vol = bag.volume() * (error ? 0.5 : 1.0);
                m.bloodDripRemaining = vol;
                m.bloodDripRate = vol / Math.max(1, s.transfusionSeconds);
                m.bloodDripType = bag.type();
                m.bloodDripSpoiled = bag.spoiled();
                return error ? Result.failed("transfusion_infiltrated") : Result.ok("transfusion_started");
            }
            case STETHOSCOPE -> {
                if (error) return Result.reading("unclear");
                return Result.reading("stethoscope", Diagnostics.breathSound(m), Diagnostics.heartSound(m));
            }
            case THERMOMETER -> {
                if (error) return Result.reading("unclear");
                return Result.okKeep("thermometer", Diagnostics.temperature(m));
            }
            case SCANNER -> {
                if (error) return Result.reading("unclear");
                return Result.reading("scanner", Diagnostics.scanPart(m, part).toArray(new String[0]));
            }
            case HEMOANALYZER -> {
                if (error) return Result.reading("unclear");
                String type = m.bloodType != null ? "blood_" + m.bloodType.id : "blood_unknown";
                // Перепил воды — низкий натрий; нехватка белка видна по белку крови (0.7.0).
                List<String> w = new ArrayList<>(List.of(type, Diagnostics.hemoglobinWord(m, s), Diagnostics.infectionWord(m)));
                if (m.cond[NutritionConditions.OVERHYDRATION] > 0) w.add(m.cond[NutritionConditions.OVERHYDRATION] >= 0.5 ? "sodium_very_low" : "sodium_low");
                if (m.cond[NutritionConditions.PROTEIN] > 0) w.add("protein_low");
                return Result.reading("hemoanalyzer", w.toArray(new String[0]));
            }
            case BLOOD_SAMPLE -> {
                if (error) return Result.failed("collect_failed");
                return Result.ok("sample_taken");
            }
            case REDUCE -> {
                procedurePain(m, s.reductionPain * (1.3 - 0.3 * q), s.reductionPainSeconds, s);
                if (error) {
                    if (rnd.nextDouble() < s.reductionFractureChance) {
                        ps.dislocated = false;
                        ps.fracture = BodyPartState.Fracture.CLOSED;
                        ps.fractureHeal = 0;
                        return Result.failed("reduction_fracture");
                    }
                    return Result.failed("reduction_failed");
                }
                ps.dislocated = false;
                Scars.onDislocationReduced(ps, s);
                return Result.ok("reduced");
            }
            case TWEEZERS -> {
                procedurePain(m, s.extractionPain * (1.3 - 0.3 * q), s.extractionPainSeconds, s);
                boolean sterile = !(extra instanceof Instrument i) || i.sterile();
                if (!sterile) {
                    for (Wound w : ps.wounds) {
                        if (w.type != WoundType.GUNSHOT && w.type != WoundType.SHRAPNEL && w.type != WoundType.CUT) continue;
                        w.infectionRisk *= s.nonSterileInfectionFactor;
                        if (w.infectionStage == Wound.Infection.CLEAN) w.infectionStage = Wound.Infection.NEW;
                    }
                }
                if (error) {
                    // Задел стенку канала: кровит сильнее, больно; пуля на месте.
                    Injuries.mergeWound(ps, WoundType.CUT, s.extractionErrorSeverity, s);
                    return Result.failed("extraction_failed");
                }
                if (ps.bullets > 0) {
                    ps.bullets--;
                    return Result.ok("bullet_removed");
                }
                ps.fragments = Math.max(0, ps.fragments - 1);
                return Result.ok("fragment_removed");
            }
            case SUTURE -> {
                for (Wound w : ps.wounds) {
                    if (!w.canBeSutured() || w.sutured) continue;
                    w.sutured = true;
                    w.sutureQuality = error ? 0.4 : 0.6 + 0.4 * q;
                    w.clot = 0;
                }
                return error ? Result.failed("suture_weak") : Result.ok("sutured");
            }
            case SCISSORS -> {
                for (Wound w : ps.wounds) {
                    w.sutured = false;
                    w.sutureQuality = 1.0;
                }
                return Result.okKeep("sutures_removed");
            }
            case BLOOD_COLLECT -> {
                if (error) return Result.failed("collect_failed");
                double take = Math.min(s.bloodBagVolume, m.bloodVolume);
                double frac = m.bloodVolume > 0 ? m.saline / m.bloodVolume : 0;
                m.bloodVolume -= take;
                m.saline = Math.max(0, m.saline - take * frac);
                return Result.ok("blood_collected");
            }
            default -> { }
        }
        return Result.failed("no_effect");
    }

    /** Боль от манипуляции, если обезболивания мало. */
    static void procedurePain(MedicalState m, double pain, double seconds, MedicalSettings s) {
        if (Physiology.analgesia(m, s) + (Physiology.adrenalineActive(m) ? s.adrenalinePainSuppression : 0) < s.procedureAnalgesia)
            m.painSpike(pain, seconds);
    }

    private static void dress(BodyPartState ps, Dressing d, boolean error, double quality, MedicalSettings s) {
        for (Wound w : ps.wounds) {
            if (w.type == WoundType.BRUISE) continue;
            // Более сильная повязка заменяет слабую; гемостатик не снимается обычной повязкой.
            if (w.dressing.ordinal() > d.ordinal()) continue;
            w.dressing = d;
            w.dressingQuality = error ? 0.5 : 0.6 + 0.4 * quality;
            w.dressingAge = 0;
            w.bandageBoost = d == Dressing.BANDAGE && !error;
        }
    }

    // ------------------------------------------------------------------ снятие пустой рукой

    public enum Removal { DRESSING, TOURNIQUET, SPLINT, OCCLUSIVE }

    /** Снимает наложенное с части. Возвращает false, если снимать нечего. */
    public static boolean remove(MedicalState m, BodyPart part, Removal what) {
        BodyPartState ps = m.part(part);
        switch (what) {
            case DRESSING -> {
                boolean any = false;
                for (Wound w : ps.wounds) {
                    if (w.isDressed()) {
                        w.removeDressing();
                        any = true;
                    }
                }
                return any;
            }
            case TOURNIQUET -> {
                if (part == BodyPart.HEAD) {
                    if (m.neckTourniquet == Tourniquet.NONE) return false;
                    m.neckTourniquet = Tourniquet.NONE;
                    m.neckTourniquetSeconds = 0;
                    return true;
                }
                if (!ps.hasTourniquet()) return false;
                ps.tourniquet = Tourniquet.NONE;
                ps.tourniquetSeconds = 0;
                return true;
            }
            case SPLINT -> {
                if (!ps.splint) return false;
                ps.splint = false;
                ps.splintQuality = 1.0;
                return true;
            }
            case OCCLUSIVE -> {
                if (!ps.occlusive) return false;
                ps.occlusive = false;
                return true;
            }
        }
        return false;
    }
}
