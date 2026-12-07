package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.MedicalState.Down;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Последствия травм в игре (п. 2.4, 4.4 ТЗ): скорость, бег, прыжок, руки, выносливость.
 * Чистый расчёт; слой Minecraft применяет результат через атрибуты и события.
 */
public final class GameplayEffects {
    private GameplayEffects() {}

    public static final class Mods {
        /** Итоговый множитель скорости ходьбы. */
        public double speed = 1.0;
        public boolean noSprint;
        public boolean noJump;
        /** Только ползком (обе ноги сломаны). */
        public boolean crawl;
        public boolean mainArmBad;
        public boolean offArmBad;
        /** Обе руки сломаны: нельзя стрелять и лечить. */
        public boolean armsDisabled;
        /** Множитель времени использования предметов и перезарядки (больше — дольше). */
        public double useTimeFactor = 1.0;
        /** Множитель урона в ближнем бою. */
        public double attackFactor = 1.0;
        /** Множитель скорости ломания блоков. */
        public double breakSpeed = 1.0;
        /** Раскачка прицела 0–1. */
        public double aimSway;
        /** Потолок выносливости 0–1 и множитель восстановления. */
        public double staminaCap = 1.0;
        public double staminaRegen = 1.0;
        /** Множитель расхода выносливости и веса брони (стимуляторы, запрос 26.11). */
        public double staminaCost = 1.0;
        public double armorBurden = 1.0;
        public boolean dazed;
        /** Ограничения переломов временно сняты обезболиванием или адреналином. */
        public boolean fractureMasked;

        /** Причины для панели осмотра: ключи {@code rpmedicine.hinder.<ключ>}; null — не собираются. */
        Set<String> slowCauses;
        Set<String> aimCauses;

        void slow(String cause) {
            if (slowCauses != null) slowCauses.add(cause);
        }

        void aim(String cause) {
            if (aimCauses != null) aimCauses.add(cause);
        }

        public boolean isDefault() {
            return speed == 1.0 && !noSprint && !noJump && !crawl && !mainArmBad && !offArmBad && !armsDisabled
                    && useTimeFactor == 1.0 && attackFactor == 1.0 && breakSpeed == 1.0 && aimSway == 0 && staminaCap == 1.0
                    && staminaRegen == 1.0 && staminaCost == 1.0 && armorBurden == 1.0 && !dazed;
        }
    }

    /** Что мешает: причины замедления и сбитого прицела, по порядку расчёта. У лежачего пусто. */
    public record Causes(Set<String> slow, Set<String> aim) {}

    public static Causes causes(MedicalState m, PatientTraits traits, MedicalSettings s) {
        Mods r = new Mods();
        r.slowCauses = new LinkedHashSet<>();
        r.aimCauses = new LinkedHashSet<>();
        compute(m, traits, s, r);
        if (r.speed >= 1 && !r.noSprint && !r.crawl) r.slowCauses.clear();
        if (r.aimSway <= 0 && !r.armsDisabled && !r.mainArmBad && !r.offArmBad) r.aimCauses.clear();
        return new Causes(r.slowCauses, r.aimCauses);
    }

    public static Mods compute(MedicalState m, PatientTraits traits, MedicalSettings s) {
        return compute(m, traits, s, new Mods());
    }

    private static Mods compute(MedicalState m, PatientTraits traits, MedicalSettings s, Mods r) {
        if (m.down != Down.NONE || m.restrained) {
            r.speed = 0;
            r.noSprint = true;
            r.noJump = true;
            r.armsDisabled = true;
            return r;
        }
        // Снимают ограничения переломов только сильное обезболивание и укол адреналина. Свой адреналин после
        // ранения лишь глушит боль: иначе травма первые полминуты вообще не ощущалась бы.
        boolean masked = Physiology.analgesia(m, s) >= s.fractureMaskAnalgesia || m.adrenalineInjectionSeconds > 0;
        r.fractureMasked = masked;
        double suppress = Physiology.analgesia(m, s) + (Physiology.adrenalineActive(m) ? s.adrenalinePainSuppression : 0);

        // Ноги: считаются целиком, от бедра до стопы. Плохая нога — минус скорость, бег и прыжок недоступны.
        int badLower = 0;
        int brokenLegs = 0;
        int dislocatedLower = 0;
        int sorePartsLower = 0;
        boolean soreNoJump = false;
        boolean brokenThigh = false;
        // Нет ноги или стопы (третий этап, п. 6): без протеза — только ползком; протез — медленнее.
        boolean missingLower = false;
        double prostheticPenalty = 0;
        for (BodyPart.Side side : BodyPart.SIDES) {
            var leg = BodyPart.leg(side);
            // Нет хоть чего-то — нет и стопы: протез стоит на культе и покрывает всё дальше.
            if (m.part(leg.get(2)).missing) {
                switch (Limbs.prosthesis(m, leg.get(2))) {
                    case FOOT -> {
                        prostheticPenalty += s.prostheticFootSpeedPenalty;
                        r.slow("prosthesis");
                    }
                    case PEG_LEG -> {
                        r.slow("prosthesis");
                        prostheticPenalty += s.pegLegSpeedPenalty;
                        r.noSprint = true;
                    }
                    case MANNEQUIN_LEG -> {
                        r.slow("prosthesis");
                        prostheticPenalty += s.mannequinLegSpeedPenalty;
                        r.noSprint = true;
                    }
                    case MECHANICAL_LEG -> {
                        prostheticPenalty += s.mechanicalLegSpeedPenalty;
                        if (s.mechanicalLegSpeedPenalty > 0) r.slow("prosthesis");
                    }
                    case MODERN_LEG -> {
                        // Современный протез ноги: равнозначная замена без штрафа.
                    }
                    default -> {
                        missingLower = true;
                        r.slow("leg_gone_" + side.id);
                    }
                }
            }
            boolean bad = false, dislocated = false, sore = false, broken = false, fractured = false;
            for (BodyPart p : leg) {
                BodyPartState ps = m.part(p);
                if (ps.missing) continue;
                if (ps.hasFracture() && !masked || Limbs.zoneIntegrity(m, p.zone) < s.limbIntegrityThreshold) bad = true;
                else if ((ps.dislocated || ps.muscle >= 2) && !masked) dislocated = true;
                else {
                    // Рана без перелома: нога болит — хромает (огнестрел, порез, ожог ноги).
                    double legPain = Physiology.partPain(m, ps, s) - suppress;
                    if (legPain >= s.legPainLimpThreshold) sore = true;
                    if (legPain >= s.legPainNoJumpThreshold) soreNoJump = true;
                }
                if (ps.hasFracture()) fractured = true;
                if (p.kind == BodyPart.Kind.LEG && ps.hasFracture()) broken = true;
                if (p.isThigh() && ps.hasFracture() && !ps.splint && !ps.fixated) brokenThigh = true;
            }
            if (bad) badLower++;
            else if (dislocated) dislocatedLower++;
            else if (sore) sorePartsLower++;
            if (broken) brokenLegs++;
            if (bad || dislocated || sore)
                r.slow((bad && fractured && !masked ? "leg_fracture_" : dislocated && !bad ? "leg_dislocation_" : "leg_wound_") + side.id);
        }
        // Вывих — как перелом, но слабее (второй этап, п. 7).
        double speed = 1.0 - badLower * s.speedPenaltyPerLeg - dislocatedLower * s.dislocationSpeedPenalty
                - sorePartsLower * s.legPainLimpPenalty;
        if (badLower > 0 || dislocatedLower > 0) {
            r.noSprint = true;
            r.noJump = true;
        }
        if (sorePartsLower > 0) r.noSprint = true;
        // Паника гемофоба — руки трясутся.
        if (m.panicSeconds > 0) {
            r.aimSway = Math.max(r.aimSway, 0.5);
            r.aim("panic");
        }
        // Приступ астмы — не побежать.
        if (m.asthmaAttackSeconds > 0) {
            r.noSprint = true;
            r.slow("breath");
        }
        if (soreNoJump) r.noJump = true;
        speed -= prostheticPenalty;
        if ((brokenLegs >= 2 || brokenThigh && s.thighFractureCrawl) && !masked || missingLower) {
            r.crawl = true;
            r.noSprint = true;
            r.noJump = true;
            speed = Math.min(speed, s.crawlSpeedFactor);
        }

        // Боль.
        if (m.pain >= 30) {
            r.aimSway = Math.max(r.aimSway, 0.3);
            r.slow("pain");
            r.aim("pain");
        }
        if (m.pain >= 60) {
            speed -= s.painLimpSpeedPenalty + s.highPainSpeedPenalty;
            r.aimSway = Math.max(r.aimSway, 0.6);
            r.staminaRegen *= 0.5;
        } else if (m.pain >= 30) {
            // От 30 — хромота (п. 4.4 ТЗ).
            speed -= s.painLimpSpeedPenalty;
            r.staminaRegen *= 0.8;
        }
        // Прострел: на миг не побежать, прицел дёргает (docs/19_pain.md).
        if (m.flinchSeconds > 0) {
            r.noSprint = true;
            r.aimSway = Math.max(r.aimSway, 1.0);
            speed -= s.painFlinchSpeedPenalty;
        }
        // Опьянение: шатает и качает прицел; ломка — тремор и всё медленнее (п. 9.2).
        if (m.intoxication > 20) {
            r.aimSway = Math.max(r.aimSway, Math.min(1.0, m.intoxication / 100.0));
            r.aim("drunk");
        }
        if (m.intoxication > 40) {
            speed -= 0.1;
            r.slow("drunk");
        }
        // Раскрутился — голова кружится, прицел гуляет.
        if (m.dizzySeconds > 0) {
            r.aimSway = Math.max(r.aimSway, 0.6);
            r.aim("dizzy");
        }
        if (Substances.tremor(m, s)) {
            r.aim("withdrawal");
            r.useTimeFactor *= s.withdrawalUseSlow;
            r.aimSway = Math.max(r.aimSway, 0.3);
        }
        // Кофеин — вялость и сонливость (вместо грубого штрафа перка RP Perks, который при Medicine отключён).
        if (Substances.withdrawal(m, Substance.CAFFEINE, s)) {
            speed -= s.caffeineWithdrawalSpeedPenalty;
            r.slow("withdrawal");
            r.attackFactor *= s.caffeineWithdrawalAttack;
            r.staminaRegen *= s.caffeineWithdrawalStaminaRegen;
        }
        // Гипогликемия: слабость.
        if (m.bloodSugar < s.sugarLow) {
            r.slow("weakness");
            speed -= s.dazedSpeedPenalty;
            r.staminaRegen *= 0.6;
        }
        // Оглушение.
        if (m.consciousness < s.dazedConsciousness) {
            r.dazed = true;
            r.slow("dazed");
            r.aim("dazed");
            speed -= s.dazedSpeedPenalty;
            r.aimSway = Math.max(r.aimSway, 0.5);
        }
        r.speed = Math.max(r.crawl ? 0.05 : s.minSpeedFactor, Math.min(1.0, speed));

        // Руки: рабочая влияет сильнее.
        BodyPart.Side main = traits.workingSide();
        BodyPart.Side off = main.opposite();
        // Под обезболиванием сломанная рука всё равно работает хуже — только мягче.
        double mainShare = armShare(m, main, masked, s);
        double offShare = armShare(m, off, masked, s);
        r.mainArmBad = mainShare > 0;
        r.offArmBad = offShare > 0;
        boolean mainUnusable = Limbs.armUseless(m, main) && !masked || Limbs.handGone(m, main);
        boolean offUnusable = Limbs.armUseless(m, off) && !masked || Limbs.handGone(m, off);
        r.armsDisabled = mainUnusable && offUnusable;
        if (r.aimCauses != null) {
            armCause(m, main, mainShare, r);
            armCause(m, off, offShare, r);
        }
        if (r.mainArmBad) {
            r.useTimeFactor *= 1 + (s.armUseSlowMain - 1) * mainShare;
            r.attackFactor -= s.armAttackPenaltyMain * mainShare;
            r.breakSpeed *= 1 - (1 - s.armBreakSpeedMain) * mainShare;
            r.aimSway = Math.max(r.aimSway, 0.5 * mainShare);
        }
        if (r.offArmBad) {
            r.useTimeFactor *= 1 + (s.armUseSlowOff - 1) * offShare;
            r.attackFactor -= s.armAttackPenaltyOff * offShare;
            r.breakSpeed *= 1 - (1 - s.armBreakSpeedOff) * offShare;
            r.aimSway = Math.max(r.aimSway, 0.3 * offShare);
        }
        if (r.armsDisabled) {
            r.breakSpeed = Math.min(r.breakSpeed, s.armsDisabledBreakSpeed);
            r.attackFactor = Math.min(r.attackFactor, 0.2);
        }
        if (m.postClinicalSeconds > 0) {
            r.aimSway = Math.max(r.aimSway, 0.4);
            r.aim("weakness");
        }
        r.attackFactor = Math.max(0.2, r.attackFactor);

        // Выносливость: SpO2 и кровопотеря режут потолок, рёбра и грудь — тоже.
        double cap = 1.0;
        if (m.spo2 < 90) cap = Math.min(cap, 1.0 - (90 - m.spo2) * 0.03);
        double loss = 1 - m.bloodFraction(s);
        if (loss >= 0.15) cap = Math.min(cap, 1.0 - (loss - 0.05) * 1.5);
        if (m.part(BodyPart.CHEST).hasFracture()) cap *= 0.8;
        if (m.pneumo != MedicalState.Pneumo.NONE) cap *= 0.7;
        if (m.postClinicalSeconds > 0) cap *= 0.6;
        if (Body.obese(m)) {
            cap *= s.obeseStaminaCap;
            r.staminaRegen *= s.obeseStaminaRegen;
        }
        r.staminaCap = Math.max(0.1, Math.min(1.0, cap));
        if (m.postClinicalSeconds > 0) r.staminaRegen *= 0.6;
        Nutrition.gameplay(m, r, s);
        Scars.gameplay(m, r, m.satiety, s);
        stims(m, r);
        // Правила тела (RP Boss): без дрожи; выносливость травмы не режут.
        if (BodyRules.forbids(m, BodyRules.TREMOR)) r.aimSway = 0;
        if (BodyRules.forbids(m, BodyRules.SLOWDOWN)) {
            r.speed = Math.max(1.0, r.speed);
            r.crawl = false;
            r.noSprint = false;
            r.noJump = false;
        }
        if (BodyRules.forbids(m, BodyRules.STAMINA)) {
            r.staminaCap = Math.max(1, r.staminaCap);
            r.staminaRegen = Math.max(1, r.staminaRegen);
            r.staminaCost = Math.min(1, r.staminaCost);
        }
        return r;
    }

    /** Чем плоха рука: нет кисти, перелом, вывих или рана. */
    private static void armCause(MedicalState m, BodyPart.Side side, double share, Mods r) {
        if (share <= 0) return;
        boolean fracture = false, dislocated = false;
        for (BodyPart p : BodyPart.arm(side)) {
            BodyPartState ps = m.part(p);
            if (ps.missing) continue;
            fracture |= ps.hasFracture();
            dislocated |= ps.dislocated;
        }
        r.aim((Limbs.handGone(m, side) ? "arm_gone_" : fracture ? "arm_fracture_" : dislocated ? "arm_dislocation_" : "arm_wound_") + side.id);
    }

    /**
     * Боевые стимуляторы и их откат (docs/14_combat_stims.md, запрос 26.11): выносливость (потолок может быть выше
     * обычного), сила, скорость действий, прицел, вес брони. Поверх травм: слабость от ран стимулятор не отменяет.
     */
    static void stims(MedicalState m, Mods r) {
        double max = m.effect(DrugEffect.STAMINA_MAX);
        if (max != 0) r.staminaCap = Math.max(0.1, Math.min(2.0, r.staminaCap * (1 + max)));
        double regen = m.effect(DrugEffect.STAMINA_REGEN);
        if (regen != 0) r.staminaRegen = Math.max(0.1, r.staminaRegen * (1 + regen));
        double cost = m.effect(DrugEffect.STAMINA_COST);
        if (cost != 0) r.staminaCost = Math.max(0, Math.min(3, 1 - cost));
        double str = m.effect(DrugEffect.STRENGTH);
        if (str != 0) {
            r.attackFactor = Math.max(0.2, r.attackFactor * (1 + str));
            r.breakSpeed = Math.max(0.1, r.breakSpeed * (1 + str));
        }
        double act = m.effect(DrugEffect.ACTION_SPEED);
        if (act != 0) r.useTimeFactor = Math.max(0.3, r.useTimeFactor * (1 - Physiology.clamp(act, -1, 0.7)));
        double tremor = m.effect(DrugEffect.TREMOR);
        if (tremor > 0) r.aimSway = Math.max(r.aimSway, Math.min(1, tremor));
        double steady = m.effect(DrugEffect.STEADY_AIM);
        if (steady > 0) r.aimSway *= 1 - Math.min(1, steady);
        double burden = m.effect(DrugEffect.BURDEN);
        if (burden != 0) r.armorBurden = Math.max(0, Math.min(2, 1 - burden));
    }

    /**
     * Рука не толкает обод кресла (Ж11): сломана (без обезболивания или адреналина) или её нет без крюка — как у
     * {@code armsDisabled}, только по одной руке.
     */
    public static boolean armOut(MedicalState m, BodyPart.Side side, MedicalSettings s) {
        boolean masked = Physiology.analgesia(m, s) >= s.fractureMaskAnalgesia || m.adrenalineInjectionSeconds > 0;
        return Limbs.armBroken(m, side) && !masked || Limbs.handGone(m, side);
    }

    /**
     * Насколько рука плохая: 0 — здорова, 1 — полностью. Решает худшая её часть; предплечье мешает слабее плеча и
     * кисти. Под обезболиванием перелом и вывих — частично.
     */
    private static double armShare(MedicalState m, BodyPart.Side side, boolean masked, MedicalSettings s) {
        var arm = BodyPart.arm(side);
        double share = 0;
        // Нечем держать: без протеза — 1.0; крюк — 0.5; манекен — 0.35; механика — 0.1; современный — 0.0.
        if (m.part(arm.get(2)).missing) {
            share = switch (Limbs.prosthesis(m, arm.get(2))) {
                case HOOK -> 0.5;
                case MANNEQUIN_ARM -> 0.35;
                case MECHANICAL_ARM -> 0.1;
                case MODERN_ARM -> 0.0;
                default -> 1.0;
            };
        }
        boolean numb = false;
        for (BodyPart p : arm) {
            BodyPartState ps = m.part(p);
            if (ps.missing) continue;
            double weight = p.pos == 1 ? s.forearmPenaltyShare : 1.0;
            if (ps.hasFracture() || ps.dislocated || ps.muscle >= 3) share = Math.max(share, weight * (masked ? s.maskedArmPenaltyShare : 1.0));
            else if (ps.muscle == 2) share = Math.max(share, 0.5);
            if (ps.ischemia > 30) numb = true;
        }
        boolean whole = !m.part(arm.get(0)).missing;
        if (numb || whole && Limbs.zoneIntegrity(m, arm.get(0).zone) < s.limbIntegrityThreshold) share = 1.0;
        return share;
    }
}
