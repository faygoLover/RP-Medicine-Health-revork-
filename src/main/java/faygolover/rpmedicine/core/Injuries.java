package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.MedicalState.Down;
import faygolover.rpmedicine.core.MedicalState.Pneumo;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Превращение урона в раны и осложнения (п. 3 ТЗ). */
public final class Injuries {
    private Injuries() {}

    /** Что получилось от одного попадания по части тела. */
    public enum Outcome {
        WOUND, FRACTURE, OPEN_FRACTURE, RIB_FRACTURE, ARTERIAL, INTERNAL, FOREIGN_BODY, CONCUSSION,
        KNOCKOUT, PNEUMOTHORAX, DRESSING_REOPENED, INSTANT_DEATH, DISLOCATION, ORGAN, AMPUTATION, FIBRILLATION,
        PROSTHESIS_HIT, PROSTHESIS_BROKEN
    }

    public static final class Report {
        public final EnumSet<Outcome> outcomes = EnumSet.noneOf(Outcome.class);
        /** Раны, в которые попал урон (для условий ранения: грязная вода и т.п.). */
        public final List<Wound> wounds = new ArrayList<>();
        public final List<BodyPart> parts = new ArrayList<>();
        /** Задетые органы (третий этап). */
        public final List<Organ> organs = new ArrayList<>();
        /** Отнятые травмой части (третий этап, п. 6.1). */
        public final List<Limbs.Cut> amputated = new ArrayList<>();
        /** Протезы, слетевшие с оторванной конечностью: копия культи с протезом и остатком прочности (0 — разбит). */
        public final List<BodyPartState> detached = new ArrayList<>();
        public double totalSeverity;

        public boolean has(Outcome o) {
            return outcomes.contains(o);
        }

        void merge(Report o) {
            outcomes.addAll(o.outcomes);
            for (BodyPart p : o.parts) if (!parts.contains(p)) parts.add(p);
            totalSeverity += o.totalSeverity;
            for (Wound w : o.wounds) if (!wounds.contains(w)) wounds.add(w);
            for (Organ g : o.organs) if (!organs.contains(g)) organs.add(g);
            for (Limbs.Cut p : o.amputated) if (!amputated.contains(p)) amputated.add(p);
            detached.addAll(o.detached);
        }
    }

    /** Доля урона по частям тела. */
    public record Share(BodyPart part, double fraction) {}

    /**
     * Что слой Minecraft знает об ударе.
     * @param part      часть по точке удара (null — не определить)
     * @param side      с какой стороны источник, от −1 (слева) до 1 (справа) — для взрыва
     * @param reach     докуда доходит урон снизу (0–1 роста; меньше 0 — по правилу) — для BOTTOM_UP и EXTREMITIES
     * @param exposed   части, не закрытые бронёй (null — все) — для EXPOSED
     * @param breathingProtected надет противогаз: вдыхаемое не проходит
     */
    public record Hit(BodyPart part, double side, double reach, Set<BodyPart> exposed, boolean breathingProtected) {
        public static Hit of(BodyPart part, double side) {
            return new Hit(part, side, -1, null, false);
        }
    }

    /**
     * Добавляет рану: одинаковые раны без повязки на одной части сливаются (тяжесть складывается),
     * записей не больше {@code maxWoundsPerPart}. Возвращает рану, в которую попал урон.
     */
    public static Wound mergeWound(BodyPartState ps, WoundType type, double severity, MedicalSettings s) {
        if (severity <= 0) return null;
        for (Wound w : ps.wounds) {
            if (w.type == type && !w.isDressed()) {
                w.severity = Wound.clampSeverity(w.severity + severity);
                w.peakSeverity = w.severity;
                w.clot = 0;
                w.cooled = false;
                recontaminate(w);
                return w;
            }
        }
        if (ps.wounds.size() < s.maxWoundsPerPart) {
            Wound w = new Wound(type, severity);
            ps.wounds.add(w);
            return w;
        }
        // Места нет: сливаем с такой же раной (повязка слетает) или с самой тяжёлой.
        Wound target = null;
        for (Wound w : ps.wounds) if (w.type == type) { target = w; break; }
        if (target == null) {
            for (Wound w : ps.wounds) if (target == null || w.severity > target.severity) target = w;
        }
        target.severity = Wound.clampSeverity(target.severity + severity);
        target.peakSeverity = target.severity;
        target.clot = 0;
        target.cooled = false;
        if (target.dressing != Dressing.HEMOSTATIC) target.removeDressing();
        recontaminate(target);
        return target;
    }

    /** Новый урон по чистой ране — её снова проверят на заражение. */
    private static void recontaminate(Wound w) {
        if (w.infectionStage == Wound.Infection.CLEAN) w.infectionStage = Wound.Infection.NEW;
    }

    /** Износ протеза от удара; сломался — чехол порван. */
    private static void wearProsthesis(BodyPartState st, double damage, MedicalSettings s) {
        st.prosthesisDurability = Math.max(0, st.prosthesisDurability - damage * s.prosthesisDamageFactor * st.prosthesis.wearFactor());
        if (st.prosthesisBroken()) st.prosthesisCovered = st.prosthesisSleeve = false;
    }

    /**
     * Попадание по одной части тела. {@code damage} — урон после брони, единицы здоровья.
     * Обрабатывает осложнения, адреналин, урон по лежачему.
     */
    public static Report hitPart(MedicalState m, BodyPart part, double damage, InjuryProfile prof, PatientTraits traits,
                                 RandomGenerator rnd, MedicalSettings s) {
        Report rep = new Report();
        if (damage <= 0 || prof.wound == null) return rep;
        // Попадание по протезу: протез не получает травм, а теряет прочность и может сломаться.
        if (m.part(part).missing) {
            BodyPart stumpPart = Limbs.stump(m, part);
            BodyPartState st = m.part(stumpPart);
            if (st.prosthesis != BodyPartState.Prosthesis.NONE && !st.prosthesisBroken()) {
                wearProsthesis(st, damage, s);
                rep.parts.add(stumpPart);
                rep.outcomes.add(st.prosthesisBroken() ? Outcome.PROSTHESIS_BROKEN : Outcome.PROSTHESIS_HIT);
                return rep;
            }
        }
        part = Limbs.present(m, part);
        // Правила тела (RP Boss): ожог запрещён — урон остаётся обычной раной (ушибом).
        if (BodyRules.forbids(m, BodyRules.BURN) && (prof.wound == WoundType.BURN || prof.secondaryWound == WoundType.BURN))
            prof = prof.withoutBurn();
        double sev = damage * s.severityPerDamage * prof.severityMultiplier * traits.damageFactor(s)
                * (prof.wound == WoundType.BRUISE ? NutritionConditions.bruiseFactor(m, s) : 1.0);
        if (sev <= 0) return rep;
        // Удачливый: раз в luckyCooldownMinutes тяжёлая рана оказывается средней (молча, решение 06.11).
        if (traits.lucky && m.luckCooldown <= 0 && sev >= s.luckyHeavySeverity) {
            sev = Math.min(sev, s.luckySoftSeverity);
            m.luckCooldown = s.luckyCooldownMinutes * 60;
        }
        BodyPartState ps = m.part(part);
        rep.parts.add(part);
        rep.totalSeverity += sev;

        // Новый урон может открыть свежие повязки на этой части.
        for (Wound w : ps.wounds) {
            if (w.isFreshDressing(s) && rnd.nextDouble() < s.reopenChanceOnDamage) {
                w.removeDressing();
                rep.outcomes.add(Outcome.DRESSING_REOPENED);
            }
        }
        // Разрушенная часть больше не принимает урон: излишек уходит дальше (решения, п. 1.13). Запас — на всю зону:
        // рука из трёх частей выдерживает столько же, сколько цельная.
        double avail = Math.min(ps.integrity(), Limbs.zoneIntegrity(m, part.zone));
        double partSev = s.overflowEnabled && prof.overflow ? Math.min(sev, Math.max(0, avail)) : sev;
        double overflow = sev - partSev;
        boolean wasIntact = avail > 0;
        // Вторая рана в той же части (Комета: ожог и ушиб) забирает свою долю тяжести.
        double mainSev = prof.secondaryWound != null ? partSev * (1 - prof.secondaryShare) : partSev;
        Wound hit = mainSev > 0 ? mergeWound(ps, prof.wound, mainSev, s) : null;
        if (hit != null) rep.wounds.add(hit);
        if (prof.secondaryWound != null && partSev - mainSev > 0) {
            Wound second = mergeWound(ps, prof.secondaryWound, partSev - mainSev, s);
            if (second != null && !rep.wounds.contains(second)) rep.wounds.add(second);
        }
        rep.outcomes.add(Outcome.WOUND);
        if (overflow > 0) overflow(m, part, overflow, wasIntact, rep, rnd, s);

        // Травматическая ампутация: огромный урон по сломанной конечности (третий этап, п. 6.1).
        double ampThreshold = prof.location == InjuryProfile.Location.EXPLOSION ? s.traumaticAmputationBlastDamage : s.traumaticAmputationDamage;
        if (s.traumaticAmputation && !BodyRules.forbids(m, BodyRules.AMPUTATION) && part.isLimb() && ps.hasFracture() && damage > ampThreshold
                && rnd.nextDouble() < s.traumaticAmputationChance) {
            rep.amputated.add(Limbs.cut(m, part));
            // Протез ниже отрыва принимает тот же удар: выдержал — упадёт рядом, нет — разбит.
            for (BodyPart d : part.limb()) {
                BodyPartState st = m.part(d);
                if (!st.missing || st.prosthesis == BodyPartState.Prosthesis.NONE || st.prosthesisBroken()) continue;
                BodyPartState off = new BodyPartState(d);
                off.copyFrom(st);
                wearProsthesis(off, damage, s);
                rep.detached.add(off);
                if (off.prosthesisBroken()) rep.outcomes.add(Outcome.PROSTHESIS_BROKEN);
            }
            Limbs.traumatic(m, part, s);
            rep.outcomes.add(Outcome.AMPUTATION);
            return rep;
        }
        // Перелом: рёбра в груди, кости рук, ног, стоп.
        boolean fractures = s.fracturesEnabled && !BodyRules.forbids(m, BodyRules.FRACTURE);
        if (fractures && (part.isLimb() || part == BodyPart.CHEST) && !ps.hasFracture()) {
            double ch = prof.fracture.at(sev) * traits.fractureFactor(s);
            if (rnd.nextDouble() < ch) {
                if (part == BodyPart.CHEST) {
                    ps.fracture = Fracture.CLOSED;
                    rep.outcomes.add(Outcome.RIB_FRACTURE);
                } else if (rnd.nextDouble() < prof.openFractureFraction) {
                    ps.fracture = Fracture.OPEN;
                    rep.outcomes.add(Outcome.OPEN_FRACTURE);
                } else {
                    ps.fracture = Fracture.CLOSED;
                    rep.outcomes.add(Outcome.FRACTURE);
                }
                ps.fractureHeal = 0;
            }
        } else if (fractures && part.isLimb() && ps.fracture == Fracture.CLOSED
                && rnd.nextDouble() < prof.fracture.at(sev) * prof.openFractureFraction) {
            // Новый удар по сломанной кости может сделать перелом открытым.
            ps.fracture = Fracture.OPEN;
            rep.outcomes.add(Outcome.OPEN_FRACTURE);
        }

        // Вывих: тупой удар по конечности без перелома (второй этап, п. 7).
        if (s.dislocationsEnabled && !BodyRules.forbids(m, BodyRules.DISLOCATION) && prof.wound == WoundType.BRUISE && part.isLimb() && !ps.hasFracture() && !ps.dislocated
                && !rep.outcomes.contains(Outcome.FRACTURE) && rnd.nextDouble() < Math.min(0.5, sev * s.dislocationChancePerSeverity) * Scars.dislocationChanceFactor(ps, s)) {
            ps.dislocated = true;
            rep.outcomes.add(Outcome.DISLOCATION);
        }

        // Артериальное кровотечение: плечо, предплечье, бедро, голень, голова (шея).
        if (!ps.arterial && !BodyRules.forbids(m, BodyRules.ARTERY) && (part.acceptsTourniquet() || part == BodyPart.HEAD)
                && rnd.nextDouble() < prof.arterial.at(sev)) {
            ps.arterial = true;
            rep.outcomes.add(Outcome.ARTERIAL);
        }

        // Внутреннее кровотечение: грудь и живот.
        if (part.isTorso() && !BodyRules.forbids(m, BodyRules.INTERNAL) && rnd.nextDouble() < prof.internal.at(sev)) {
            ps.internalBleed = Math.min(s.internalBleedMax, ps.internalBleed + sev * s.internalBleedPerSeverity * Scars.internalBleedFactor(ps, s));
            rep.outcomes.add(Outcome.INTERNAL);
        }

        // Органы (третий этап, п. 2.2): проникающая рана задевает один орган части, сильный тупой удар — ушиб.
        if (s.organsEnabled && part.isTorso()) {
            Organ hitOrgan = null;
            double amount = 0;
            double chance = switch (prof.wound) {
                case GUNSHOT -> s.gunshotOrganChance;
                case STAB -> s.stabOrganChance;
                case SHRAPNEL -> s.shrapnelOrganChance;
                default -> 0;
            };
            if (chance > 0 && rnd.nextDouble() < chance) {
                hitOrgan = randomOrgan(part, rnd);
                amount = sev * Physiology.lerp(s.organDamagePerSeverityMin, s.organDamagePerSeverityMax, rnd.nextDouble());
            } else if (prof.wound == WoundType.BRUISE && damage >= s.bluntOrganMinDamage) {
                hitOrgan = randomOrgan(part, rnd);
                amount = damage * s.bluntOrganFactor;
            }
            if (hitOrgan != null && m.hasOrgan(hitOrgan)) {
                m.damageOrgan(hitOrgan, amount);
                rep.outcomes.add(Outcome.ORGAN);
                rep.organs.add(hitOrgan);
                // Огнестрел в печень, почки, кишечник — заражённая брюшная полость.
                if (s.abdominalGunshotInfects && prof.wound == WoundType.GUNSHOT && part == BodyPart.ABDOMEN && hit != null
                        && hit.infectionStage != Wound.Infection.INFECTED) {
                    hit.wasInfected = true; hit.infectionStage = Wound.Infection.INFECTED;
                    hit.infection = Math.max(hit.infection, 10);
                }
            }
        }

        // Инородные тела: слепое огнестрельное, осколки.
        boolean stuck = false;
        if (!BodyRules.forbids(m, BodyRules.FOREIGN_BODY) && rnd.nextDouble() < prof.foreignBody.at(sev)) {
            int n = prof.foreignBodyMin + (prof.foreignBodyMax > prof.foreignBodyMin
                    ? rnd.nextInt(prof.foreignBodyMax - prof.foreignBodyMin + 1) : 0);
            if (n > 0) {
                if (prof.wound == WoundType.GUNSHOT) ps.bullets += n;
                else ps.fragments += n;
                rep.outcomes.add(Outcome.FOREIGN_BODY);
                stuck = true;
            }
        }
        // Рана помнит, навылет или слепое (запрос 26.11): застряло — выходного отверстия нет.
        if (hit != null && (prof.wound == WoundType.GUNSHOT || prof.wound == WoundType.SHRAPNEL) && hit.type == prof.wound) {
            hit.entries++;
            if (!stuck) hit.exits++;
        }

        // Проникающее ранение головы (пуля, осколок, нож) — по мозгу и сознанию (замечание 23).
        if (part == BodyPart.HEAD && prof.wound.isPenetrating() && partSev > 0) {
            m.brain = Math.max(m.down == Down.CLINICAL ? 1 : 0.5, m.brain - partSev * s.headPenetratingBrainPerSeverity);
            if (addConcussion(m, partSev * s.headPenetratingConcussionPerSeverity, rnd, s)) rep.outcomes.add(Outcome.KNOCKOUT);
            rep.outcomes.add(Outcome.CONCUSSION);
        }
        // Контузия — от удара по голове или взрывной волны; ушиб руки или ноги её не даёт (замечание 26).
        boolean headOrBlast = part == BodyPart.HEAD || prof.location == InjuryProfile.Location.EXPLOSION;
        if (s.concussionEnabled && headOrBlast && rnd.nextDouble() < prof.concussion.at(sev)) {
            if (addConcussion(m, sev * prof.concussionPerSeverity, rnd, s)) rep.outcomes.add(Outcome.KNOCKOUT);
            rep.outcomes.add(Outcome.CONCUSSION);
        }

        // Проникающая рана груди (или ударная волна, если так в правиле) — открытый пневмоторакс.
        if (s.pneumothoraxEnabled && !BodyRules.forbids(m, BodyRules.PNEUMOTHORAX) && part == BodyPart.CHEST && (prof.wound.isPenetrating() || prof.pneumothoraxBlunt)
                && m.pneumo == Pneumo.NONE && rnd.nextDouble() < prof.pneumothorax.at(sev)) {
            m.pneumo = Pneumo.OPEN;
            m.pneumoTimer = Physiology.lerp(s.pneumoSealMinSeconds, s.pneumoSealMaxSeconds, rnd.nextDouble());
            m.tensionProgress = 0;
            rep.outcomes.add(Outcome.PNEUMOTHORAX);
        }
        return rep;
    }

    /**
     * Излишек урона по разрушенной части: голова — по мозгу, грудь — по сердцу и лёгким, остальное —
     * ушибами на уцелевшие части с множителем (рука ×0,49, нога ×0,7, живот ×1,05).
     */
    static void overflow(MedicalState m, BodyPart part, double sev, boolean justDestroyed, Report rep, RandomGenerator rnd, MedicalSettings s) {
        switch (part) {
            case HEAD -> m.brain = Math.max(m.down == Down.CLINICAL ? 1 : 0.5, m.brain - sev * s.destroyedHeadBrainPerSeverity);
            case CHEST -> {
                if (s.organsEnabled) {
                    Organ o = rnd.nextBoolean() ? Organ.LUNGS : Organ.HEART;
                    if (m.hasOrgan(o)) {
                        m.damageOrgan(o, sev * s.destroyedChestOrganPerSeverity);
                        rep.outcomes.add(Outcome.ORGAN);
                        if (!rep.organs.contains(o)) rep.organs.add(o);
                    }
                }
            }
            default -> {
                double mult = part.isArm() ? s.overflowArm : part == BodyPart.ABDOMEN ? s.overflowAbdomen : s.overflowLeg;
                List<BodyPart.Zone> alive = new ArrayList<>();
                for (BodyPart.Zone z : BodyPart.Zone.VALUES) {
                    if (z == part.zone || Limbs.zoneIntegrity(m, z) <= 0) continue;
                    boolean hasPresent = false;
                    for (BodyPart zp : z.parts()) if (!m.part(zp).missing) { hasPresent = true; break; }
                    if (hasPresent) alive.add(z);
                }
                if (alive.isEmpty()) {
                    m.brain = Math.max(0.5, m.brain - sev * mult * s.destroyedHeadBrainPerSeverity);
                    return;
                }
                double each = sev * mult / alive.size();
                for (BodyPart.Zone z : alive) {
                    BodyPart picked = Limbs.pickPresent(m, z, rnd);
                    if (picked == null) continue;
                    BodyPartState o = m.part(picked);
                    Wound w = mergeWound(o, WoundType.BRUISE, Math.min(each, Limbs.zoneIntegrity(m, z)), s);
                    if (w != null && !rep.wounds.contains(w)) rep.wounds.add(w);
                    if (!rep.parts.contains(o.part)) rep.parts.add(o.part);
                }
            }
        }
    }

    /** Случайный орган части тела (грудь: сердце или лёгкие, живот: печень, почки, кишечник). */
    static Organ randomOrgan(BodyPart part, RandomGenerator rnd) {
        List<Organ> in = new ArrayList<>();
        // Мозг — своя шкала, не случайный орган.
        for (Organ o : Organ.VALUES) if (o.part == part && o != Organ.BRAIN) in.add(o);
        return in.get(rnd.nextInt(in.size()));
    }

    /** Контузия: копится, при сильной — короткая потеря сознания. Возвращает true при потере сознания. */
    public static boolean addConcussion(MedicalState m, double amount, RandomGenerator rnd, MedicalSettings s) {
        if (!s.concussionEnabled || amount <= 0) return false;
        // Повторное сотрясение, пока прошлое «свежее», — тяжелее (П11).
        amount *= Scars.concussionFactor(m, s);
        m.concussion = Math.min(100, m.concussion + amount);
        if (m.concussion >= s.concussionKnockoutLevel && m.concussionKoSeconds <= 0) {
            m.concussionKoSeconds = Physiology.lerp(s.concussionKnockoutMinSeconds, s.concussionKnockoutMaxSeconds, rnd.nextDouble());
            return true;
        }
        return false;
    }

    /**
     * Общий вход: урон {@code damage} по профилю. Для {@link InjuryProfile.Location#HIT_POINT} часть
     * задаёт вызывающий ({@code hitPart}); для остальных способов часть выбирается здесь.
     */
    public static Report apply(MedicalState m, InjuryProfile prof, double damage, BodyPart hitPart, double explosionSideRight,
                               PatientTraits traits, RandomGenerator rnd, MedicalSettings s) {
        return apply(m, prof, damage, Hit.of(hitPart, explosionSideRight), traits, rnd, s);
    }

    public static Report apply(MedicalState m, InjuryProfile prof, double damage, Hit hit, PatientTraits traits,
                               RandomGenerator rnd, MedicalSettings s) {
        Report total = new Report();
        if (damage <= 0) return total;
        applyPhysiology(m, prof, damage, hit.breathingProtected(), s);
        if (prof.wound != null && prof.location != InjuryProfile.Location.NONE) {
            for (Share sh : distribute(prof, damage, hit, rnd)) {
                total.merge(hitPart(m, sh.part, damage * sh.fraction, prof, traits, rnd, s));
            }
            // Электра и Тесла: остаток урона — боль по всему телу без ран (решение 11.10).
            if (prof.location == InjuryProfile.Location.FOCUS && prof.focusShare < 1 && prof.restPainPerDamage > 0) {
                m.painSpike(Math.min(100, damage * (1 - prof.focusShare) * prof.restPainPerDamage), prof.restPainSeconds);
            }
        }
        // Фибрилляция от тока — по тяжести всего удара, один бросок.
        if (m.heart == MedicalState.Heart.NORMAL && !prof.fibrillation.isNever()
                && rnd.nextDouble() < prof.fibrillation.at(damage * s.severityPerDamage * prof.severityMultiplier)) {
            m.heart = MedicalState.Heart.FIBRILLATION;
            m.fibrillationSeconds = 0;
            total.outcomes.add(Outcome.FIBRILLATION);
        }
        // Риск заражения ран из правила (Ржавчина).
        if (prof.infectionRisk != 1.0) for (Wound w : total.wounds) w.infectionRisk = Math.max(w.infectionRisk, prof.infectionRisk);
        afterInjury(m, total, damage, s, rnd);
        return total;
    }

    /** Утопление, голод, магия: без ран, прямо на физиологию. */
    public static void applyPhysiologyOnly(MedicalState m, InjuryProfile prof, double damage, MedicalSettings s) {
        applyPhysiology(m, prof, damage, false, s);
    }

    /**
     * Физиология правила: кислород, мозг, кровь, лёгкие, температура тела. Действует и вместе с ранами.
     * В противогазе ({@code breathingProtected}) вдыхаемое ({@link InjuryProfile#inhaled}) не проходит.
     */
    public static void applyPhysiology(MedicalState m, InjuryProfile prof, double damage, boolean breathingProtected, MedicalSettings s) {
        boolean breathes = !(prof.inhaled && breathingProtected);
        if (breathes && prof.spo2PerDamage != 0) m.spo2 = Physiology.clamp(m.spo2 - prof.spo2PerDamage * damage, 0, 100);
        if (prof.brainPerDamage != 0) m.brain = Math.max(m.down == Down.CLINICAL ? 1 : 0.5, m.brain - prof.brainPerDamage * damage);
        if (prof.bloodPerDamage != 0) m.bloodVolume = Math.max(0, m.bloodVolume - prof.bloodPerDamage * damage);
        if (breathes && prof.lungsPerDamage > 0 && s.organsEnabled) m.damageOrgan(Organ.LUNGS, prof.lungsPerDamage * damage);
        if (prof.bodyTempPerDamage != 0)
            m.bodyTemp = Physiology.clamp(m.bodyTemp + prof.bodyTempPerDamage * damage, MIN_BODY_TEMP, MAX_BODY_TEMP);
    }

    /** Пределы температуры тела от урона жаром и холодом, °C. */
    static final double MIN_BODY_TEMP = 28.0;
    static final double MAX_BODY_TEMP = 43.0;

    /**
     * Секунд под непрерывным уроном этого правила (Жарка, Иней): перерыв дольше {@code spreadResetSeconds}
     * или другое правило — счёт заново. {@code now} — секунды (игровое время).
     */
    public static double exposure(MedicalState m, InjuryProfile prof, double now) {
        if (!prof.id.equals(m.exposureRule) || now < m.exposureLast || now - m.exposureLast > prof.spreadResetSeconds) {
            m.exposureRule = prof.id;
            m.exposureStart = now;
        }
        m.exposureLast = now;
        return now - m.exposureStart;
    }

    /** Докуда доходит урон снизу (0–1) после стольких секунд под ним. */
    public static double spreadReach(InjuryProfile prof, double exposureSeconds) {
        return Physiology.clamp(prof.spreadStart + prof.spreadPerSecond * exposureSeconds, 0, 1);
    }

    /** Адреналин при ранении и сокращение таймера у лежачего. */
    static void afterInjury(MedicalState m, Report rep, double damage, MedicalSettings s, RandomGenerator rnd) {
        if (rep.totalSeverity <= 0) return;
        if (m.down == Down.NONE) {
            double t = Physiology.lerp(s.adrenalineMinSeconds, s.adrenalineMaxSeconds, Physiology.clamp(rep.totalSeverity / 40.0, 0, 1));
            m.adrenalineSeconds = Math.max(m.adrenalineSeconds, t);
        } else if (m.down == Down.KNOCKDOWN || m.down == Down.FAINT) {
            m.brain = Math.max(0, m.brain - damage * s.downedDamageBrainPerDamage);
        }
    }

    /** Как делится урон между частями тела для способов, отличных от точки попадания. */
    public static List<Share> distribute(InjuryProfile prof, double damage, BodyPart hitPart, double sideRight, RandomGenerator rnd) {
        return distribute(prof, damage, Hit.of(hitPart, sideRight), rnd);
    }

    public static List<Share> distribute(InjuryProfile prof, double damage, Hit hit, RandomGenerator rnd) {
        List<Share> out = new ArrayList<>();
        BodyPart hitPart = hit.part();
        double sideRight = hit.side();
        switch (prof.location) {
            case HIT_POINT -> out.add(new Share(hitPart != null ? hitPart : randomPart(rnd), 1.0));
            case HEAD -> out.add(new Share(BodyPart.HEAD, 1.0));
            case CHEST -> out.add(new Share(BodyPart.CHEST, 1.0));
            case LEGS -> {
                List<BodyPart> leg = BodyPart.leg(rnd.nextBoolean() ? BodyPart.Side.RIGHT : BodyPart.Side.LEFT);
                out.add(new Share(Limbs.pick(leg.get(0).zone, rnd), 0.6));
                out.add(new Share(leg.get(2), 0.4));
            }
            case FALL -> {
                if (damage >= prof.highFallDamage) {
                    out.add(new Share(BodyPart.RIGHT_FOOT, 0.22));
                    out.add(new Share(BodyPart.LEFT_FOOT, 0.22));
                    out.add(new Share(Limbs.pick(BodyPart.Zone.RIGHT_LEG, rnd), 0.16));
                    out.add(new Share(Limbs.pick(BodyPart.Zone.LEFT_LEG, rnd), 0.16));
                    out.add(new Share(BodyPart.ABDOMEN, 0.14));
                    out.add(new Share(BodyPart.HEAD, 0.10));
                } else {
                    out.add(new Share(BodyPart.RIGHT_FOOT, 0.3));
                    out.add(new Share(BodyPart.LEFT_FOOT, 0.3));
                    out.add(new Share(Limbs.pick(BodyPart.Zone.RIGHT_LEG, rnd), 0.2));
                    out.add(new Share(Limbs.pick(BodyPart.Zone.LEFT_LEG, rnd), 0.2));
                }
            }
            case EXPLOSION -> {
                int n = 2 + (int) Math.min(3, damage / 6.0);
                List<BodyPart> chosen = new ArrayList<>();
                for (int i = 0; i < n * 4 && chosen.size() < n; i++) {
                    BodyPart p = weightedExplosionPart(sideRight, rnd);
                    if (!chosen.contains(p)) chosen.add(p);
                }
                for (BodyPart p : chosen) out.add(new Share(p, 1.0 / chosen.size()));
            }
            case FIRE -> {
                BodyPart p = randomPart(rnd);
                out.add(new Share(p, 1.0));
            }
            case LAVA -> {
                List<BodyPart> chosen = new ArrayList<>();
                int n = 3 + rnd.nextInt(2);
                for (int i = 0; i < 20 && chosen.size() < n; i++) {
                    BodyPart p = rnd.nextDouble() < 0.6 ? lowerPart(rnd) : randomPart(rnd);
                    if (!chosen.contains(p)) chosen.add(p);
                }
                for (BodyPart p : chosen) out.add(new Share(p, 1.0 / chosen.size()));
            }
            case RANDOM -> out.add(new Share(randomPart(rnd), 1.0));
            case LOWER_LEGS -> {
                out.add(new Share(BodyPart.RIGHT_FOOT, 0.3));
                out.add(new Share(BodyPart.LEFT_FOOT, 0.3));
                out.add(new Share(BodyPart.RIGHT_SHIN, 0.2));
                out.add(new Share(BodyPart.LEFT_SHIN, 0.2));
            }
            case BOTTOM_UP -> layered(out, BOTTOM_UP_LEVELS, reach(prof, hit), rnd);
            case EXTREMITIES -> layered(out, EXTREMITY_LEVELS, reach(prof, hit), rnd);
            case FOCUS -> {
                int n = Math.max(1, prof.focusPartsMin);
                if (prof.focusPartsMax > n) n += rnd.nextInt(prof.focusPartsMax - n + 1);
                List<BodyPart> chosen = new ArrayList<>();
                chosen.add(hitPart != null ? hitPart : randomPart(rnd));
                for (int i = 0; i < 20 && chosen.size() < n; i++) {
                    BodyPart p = randomPart(rnd);
                    if (!chosen.contains(p)) chosen.add(p);
                }
                double share = Physiology.clamp(prof.focusShare, 0, 1);
                for (BodyPart p : chosen) out.add(new Share(p, share / chosen.size()));
            }
            case EXPOSED -> {
                // Броня закрывает зону целиком: доля — на зону, рана — в одну её часть.
                List<BodyPart.Zone> open = new ArrayList<>();
                for (BodyPart.Zone z : BodyPart.Zone.VALUES) if (hit.exposed() == null || hit.exposed().contains(z.parts().get(0))) open.add(z);
                for (BodyPart.Zone z : open) out.add(new Share(Limbs.pick(z, rnd), 1.0 / open.size()));
            }
            case NONE -> { }
        }
        return out;
    }

    /** Слой тела: с какой высоты (доля роста) он начинается и какие зоны в нём. */
    private record Level(double from, BodyPart.Zone... zones) {}

    /** Снизу вверх: стопы, ноги, живот с опущенными руками, грудь, голова. */
    private static final Level[] BOTTOM_UP_LEVELS = {
            new Level(0, BodyPart.Zone.RIGHT_FOOT, BodyPart.Zone.LEFT_FOOT),
            new Level(0.10, BodyPart.Zone.RIGHT_LEG, BodyPart.Zone.LEFT_LEG),
            new Level(0.45, BodyPart.Zone.ABDOMEN, BodyPart.Zone.RIGHT_ARM, BodyPart.Zone.LEFT_ARM),
            new Level(0.60, BodyPart.Zone.CHEST),
            new Level(0.80, BodyPart.Zone.HEAD)};
    /** Холод: кисти и стопы, потом ноги, туловище, голова (та же шкала 0–1). */
    private static final Level[] EXTREMITY_LEVELS = {
            new Level(0, BodyPart.Zone.RIGHT_FOOT, BodyPart.Zone.LEFT_FOOT, BodyPart.Zone.RIGHT_ARM, BodyPart.Zone.LEFT_ARM),
            new Level(0.45, BodyPart.Zone.RIGHT_LEG, BodyPart.Zone.LEFT_LEG),
            new Level(0.60, BodyPart.Zone.ABDOMEN, BodyPart.Zone.CHEST),
            new Level(0.80, BodyPart.Zone.HEAD)};

    private static double reach(InjuryProfile prof, Hit hit) {
        return hit.reach() >= 0 ? hit.reach() : Physiology.clamp(prof.spreadStart, 0, 1);
    }

    /** Слои ниже {@code reach}; нижний получает больше всех (вес слоя — сколько слоёв задето от него и выше). */
    private static void layered(List<Share> out, Level[] levels, double reach, RandomGenerator rnd) {
        int k = 1;
        while (k < levels.length && levels[k].from < reach) k++;
        double total = 0;
        for (int i = 0; i < k; i++) total += k - i;
        for (int i = 0; i < k; i++) {
            double w = (k - i) / total / levels[i].zones.length;
            for (BodyPart.Zone z : levels[i].zones) out.add(new Share(reached(z, levels[i].from, reach, rnd), w));
        }
    }

    /**
     * Докуда по конечности дошёл слой: сначала дальняя часть (кисть, голень), через 0,15 роста — следующая.
     * Из тех, до которых дошло, — случайная.
     */
    private static BodyPart reached(BodyPart.Zone zone, double from, double reach, RandomGenerator rnd) {
        List<BodyPart> parts = zone.parts();
        int n = Math.min(parts.size(), 1 + (int) Math.max(0, (reach - from) / 0.15));
        BodyPart p = Limbs.pick(zone, rnd);
        return parts.indexOf(p) >= parts.size() - n ? p : parts.get(parts.size() - 1);
    }

    /** Случайная часть с весом по площади: туловище и ноги чаще. */
    public static BodyPart randomPart(RandomGenerator rnd) {
        double[] w = {0.08, 0.2, 0.14, 0.1, 0.1, 0.13, 0.13, 0.06, 0.06};
        double x = rnd.nextDouble();
        for (int i = 0; i < w.length; i++) {
            x -= w[i];
            if (x <= 0) return Limbs.pick(BodyPart.Zone.VALUES[i], rnd);
        }
        return BodyPart.CHEST;
    }

    private static BodyPart lowerPart(RandomGenerator rnd) {
        BodyPart.Zone[] lower = {BodyPart.Zone.RIGHT_FOOT, BodyPart.Zone.LEFT_FOOT, BodyPart.Zone.RIGHT_LEG, BodyPart.Zone.LEFT_LEG};
        return Limbs.pick(lower[rnd.nextInt(lower.length)], rnd);
    }

    /** Часть, обращённая к взрыву: {@code sideRight} от −1 (слева) до 1 (справа). */
    private static BodyPart weightedExplosionPart(double sideRight, RandomGenerator rnd) {
        double[] w = new double[BodyPart.VALUES.length];
        for (BodyPart p : BodyPart.VALUES) {
            double base = switch (p.kind) {
                case HEAD -> 0.8;
                case TORSO -> 1.5;
                default -> 1.0;
            };
            if (p.side == BodyPart.Side.RIGHT) base *= 1 + sideRight * 0.75;
            else if (p.side == BodyPart.Side.LEFT) base *= 1 - sideRight * 0.75;
            w[p.ordinal()] = Math.max(0.05, base) * p.share;
        }
        double sum = 0;
        for (double v : w) sum += v;
        double x = rnd.nextDouble() * sum;
        for (int i = 0; i < w.length; i++) {
            x -= w[i];
            if (x <= 0) return BodyPart.VALUES[i];
        }
        return BodyPart.CHEST;
    }

    /** Мгновенно смертельное попадание (п. 1.2 решений): выстрел в голову выше порога или огромный урон. */
    public static boolean isInstantlyLethal(BodyPart part, double damage, MedicalSettings s) {
        if (s.instantDeathDamage > 0 && damage >= s.instantDeathDamage) return true;
        return part == BodyPart.HEAD && s.instantDeathHeadDamage > 0 && damage >= s.instantDeathHeadDamage;
    }
}
