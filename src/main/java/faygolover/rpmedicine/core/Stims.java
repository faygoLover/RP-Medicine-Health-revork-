package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.MedicalState.Heart;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Боевые стимуляторы (docs/14_combat_stims.md, запрос 26.11). Одноразовая ручка: действие идёт по времени с укола,
 * а не по уровню в крови. Механизм доз — обычный: предел за окно ({@link Drug#doseLimit()}, {@link Drug#doseWindowSeconds()}),
 * сверх предела — передозировка ({@link Drug#overdose()}, шанс фибрилляции {@link Drug#overdoseArrestChance()}).
 * <ul>
 * <li>Повторная доза, пока действует, продлевает действие на {@code stimRepeatExtend} обычной длительности, без предела.</li>
 * <li>Свой откат ({@link Drug.Stim#after()}) сдвигается продлением; общий «отходняк» — после конца действия.</li>
 * <li>Нагрузка на сердце: стимуляторы и адреналин складываются, больше одного — шанс аритмии.</li>
 * <li>Привыкание — вещество препарата ({@link Drug#substance()}, у Обдолбоса {@code stimulant}): действует короче.</li>
 * <li>Обдолбос ({@link Drug.Stim#lottery()}): бросок исхода, эффекты из своих списков; исход «смерть» не лечится.</li>
 * </ul>
 * Эффекты складываются в {@link MedicalState#pkEffects} каждый шаг (после {@link DrugLevels#tick}).
 */
public final class Stims {
    private Stims() {}

    /** Id записи отхода после адреналина (у неё нет препарата, только общий откат). */
    public static final String ADRENALINE = "rpmedicine:adrenaline";

    /** Действующий стимулятор. Время — секунды в сети. */
    public static final class Active {
        public final String id;
        /** Описание (находится по id после загрузки); null — только откат (адреналин). */
        public transient Drug drug;
        /** Прошло с первого укола. */
        public double t;
        /** Длительность действия с поправкой на привыкание. */
        public double base;
        /** Продление повторными дозами. */
        public double extra;
        /** Множитель задержек и длительностей (привыкание на момент укола). */
        public double scale = 1;
        /** Доля общего отката. */
        public double comedown;
        public double heartLoad;
        /** Передозировка: сколько доз сверх предела (0 — нет) и когда началась. */
        public int over;
        public double overT = -1;
        /** Обдолбос: какие хорошие и плохие эффекты выпали (биты по номеру в списке). */
        public int good;
        public int bad;

        public Active(String id) {
            this.id = id;
        }

        public double actionEnd() {
            return base + extra;
        }

        public Active copy() {
            Active a = new Active(id);
            a.drug = drug;
            a.t = t;
            a.base = base;
            a.extra = extra;
            a.scale = scale;
            a.comedown = comedown;
            a.heartLoad = heartLoad;
            a.over = over;
            a.overT = overT;
            a.good = good;
            a.bad = bad;
            return a;
        }
    }

    /** Укол стимулятора. Препарат и вещество — здесь (обычный путь {@link Drugs#apply} сюда передаёт). */
    public static Treatments.Result inject(MedicalState m, Drug d, boolean error, RandomGenerator rnd, MedicalSettings s) {
        Drug.Stim st = d.stim();
        // Привыкание: длительность — по толерантности до этой дозы.
        double scale = Math.max(0.1, Substances.durationFactor(m, d.substance()));
        double k = error ? 0.5 : 1.0;
        boolean over = Drugs.recordDose(m, d);
        Active a = m.stims.get(d.id());
        boolean fresh = a == null || a.t >= a.actionEnd();
        if (fresh) {
            a = new Active(d.id());
            a.drug = d;
            a.base = st.seconds() * scale * k;
            a.scale = scale;
            a.comedown = st.comedown();
            a.heartLoad = st.heartLoad();
            m.stims.put(d.id(), a);
            if (st.lottery() != null) roll(m, a, st.lottery(), rnd, s);
        } else {
            a.extra += st.seconds() * scale * s.stimRepeatExtend * k;
        }
        if (d.substance() != null) Substances.dose(m, d.substance(), d.substanceAmount(), PatientTraits.NONE, rnd, s);
        if (over) {
            List<Double> list = m.doses.get(d.id());
            int level = Math.max(1, (list == null ? 0 : list.size()) - d.doseLimit());
            a.over = Math.max(a.over, level);
            if (a.overT < 0) a.overT = a.t;
            if (m.heart == Heart.NORMAL && rnd.nextDouble() < d.overdoseArrestChance()) {
                m.heart = Heart.FIBRILLATION;
                m.fibrillationSeconds = 0;
            }
            return Treatments.Result.ok("stim_overdose");
        }
        if (error) return Treatments.Result.failed("stim_partial");
        return Treatments.Result.ok(fresh ? "stim_injected" : "stim_extended");
    }

    /** Укол адреналина: лёгкий общий откат после конца действия (запрос 26.11). */
    public static void adrenaline(MedicalState m, double seconds, MedicalSettings s) {
        if (s.adrenalineComedown <= 0 || seconds <= 0) return;
        Active a = m.stims.get(ADRENALINE);
        if (a == null) {
            a = new Active(ADRENALINE);
            m.stims.put(ADRENALINE, a);
        }
        a.base = Math.max(a.base, a.t + seconds);
        a.comedown = s.adrenalineComedown;
        a.heartLoad = 0;
    }

    /** Бросок исхода Обдолбоса. */
    static void roll(MedicalState m, Active a, Drug.Lottery lot, RandomGenerator rnd, MedicalSettings s) {
        double sum = 0;
        for (Drug.Outcome o : lot.outcomes()) sum += Math.max(0, o.weight());
        if (sum <= 0) return;
        double x = rnd.nextDouble() * sum;
        Drug.Outcome pick = lot.outcomes().get(lot.outcomes().size() - 1);
        for (Drug.Outcome o : lot.outcomes()) {
            x -= Math.max(0, o.weight());
            if (x < 0) {
                pick = o;
                break;
            }
        }
        if (pick.death()) {
            if (m.doomSeconds < 0) {
                m.doomSeconds = 0;
                m.doomOnset = Physiology.lerp(s.doomNauseaMinSeconds, s.doomNauseaMaxSeconds, rnd.nextDouble());
            }
            return;
        }
        a.good = pickMask(lot.good().size(), pick.good(), rnd);
        a.bad = pickMask(lot.bad().size(), pick.bad(), rnd);
    }

    private static int pickMask(int size, int count, RandomGenerator rnd) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < Math.min(31, size); i++) idx.add(i);
        // Перемешать своим генератором (Collections.shuffle хочет Random).
        for (int i = idx.size() - 1; i > 0; i--) Collections.swap(idx, i, rnd.nextInt(i + 1));
        int mask = 0;
        for (int i = 0; i < Math.min(count, idx.size()); i++) mask |= 1 << idx.get(i);
        return mask;
    }

    /** Шаг: время, эффекты в {@code pkEffects}, нагрузка на сердце. */
    public static void tick(MedicalState m, double dt, MedicalSettings s) {
        double load = Physiology.adrenalineActive(m) ? s.stimAdrenalineHeartLoad : 0;
        Iterator<Active> it = m.stims.values().iterator();
        while (it.hasNext()) {
            Active a = it.next();
            if (a.drug == null && !ADRENALINE.equals(a.id)) a.drug = DrugLevels.resolver.apply(a.id);
            if (a.drug == null && !ADRENALINE.equals(a.id) || a.drug != null && a.drug.stim() == null) {
                it.remove();
                continue;
            }
            a.t += dt;
            if (a.t < a.actionEnd()) load += a.heartLoad;
            double end = contribute(m, a, s);
            if (a.t >= end) it.remove();
        }
        if (load > 1) m.pkEffects.merge(DrugEffect.ARRHYTHMIA, (load - 1) * s.stimHeartLoadArrhythmia, Double::sum);
    }

    /** Сложить эффекты одного стимулятора; вернуть, когда кончится последний. */
    static double contribute(MedicalState m, Active a, MedicalSettings s) {
        double end = a.actionEnd();
        Drug d = a.drug;
        if (d != null) {
            Drug.Stim st = d.stim();
            for (Drug.Dose dose : d.effects()) end = Math.max(end, main(m, a, dose, 1));
            for (Drug.Dose dose : st.after()) {
                double from = dose.delay() * a.scale + a.extra;
                end = Math.max(end, window(m, a, dose.effect(), dose.strength(), from, from + dose.seconds()));
            }
            if (st.lottery() != null) {
                List<List<Drug.Dose>> good = st.lottery().good();
                List<List<Drug.Dose>> bad = st.lottery().bad();
                for (int i = 0; i < good.size() && i < 31; i++)
                    if ((a.good & 1 << i) != 0) for (Drug.Dose dose : good.get(i)) end = Math.max(end, main(m, a, dose, 1));
                for (int i = 0; i < bad.size() && i < 31; i++)
                    if ((a.bad & 1 << i) != 0) for (Drug.Dose dose : bad.get(i)) end = Math.max(end, main(m, a, dose, 1));
            }
            if (a.over > 0 && a.overT >= 0) {
                double k = Math.min(3, a.over);
                for (Drug.Dose dose : d.overdose()) {
                    double from = a.overT + dose.delay();
                    end = Math.max(end, window(m, a, dose.effect(), dose.strength() * k, from, from + dose.seconds()));
                }
            }
        }
        // Общий откат: потолок и восстановление выносливости ниже, лёгкая дрожь.
        if (a.comedown > 0) {
            double from = a.actionEnd();
            double to = from + a.base * s.stimComedownLength;
            double k = a.comedown;
            window(m, a, DrugEffect.STAMINA_MAX, -s.stimComedownStaminaCap * k, from, to);
            window(m, a, DrugEffect.STAMINA_REGEN, -s.stimComedownRegen * k, from, to);
            window(m, a, DrugEffect.TREMOR, s.stimComedownTremor * k, from, to);
            end = Math.max(end, to);
        }
        return end;
    }

    /** Основное действие: задержка от укола, длительность растёт с продлением. */
    private static double main(MedicalState m, Active a, Drug.Dose dose, double k) {
        double from = dose.delay() * a.scale;
        return window(m, a, dose.effect(), dose.strength() * k, from, from + dose.seconds() * a.scale + a.extra);
    }

    private static double window(MedicalState m, Active a, DrugEffect e, double strength, double from, double to) {
        if (a.t >= from && a.t < to) m.pkEffects.merge(e, strength, Double::sum);
        return to;
    }

    // ------------------------------------------------------------------ исход «смерть» Обдолбоса

    /** Секунды с начала тошноты (отрицательно — ещё не началась; NaN — исхода нет). */
    static double doomPhase(MedicalState m) {
        return m.doomSeconds < 0 ? Double.NaN : m.doomSeconds - m.doomOnset;
    }

    /** Рвота сейчас кровавая. */
    public static boolean bloodyVomit(MedicalState m, MedicalSettings s) {
        double t = doomPhase(m);
        return !Double.isNaN(t) && t >= s.doomBloodVomitAfterSeconds;
    }

    /** Поражение мозга идёт. */
    static boolean doomBrain(MedicalState m, MedicalSettings s) {
        double t = doomPhase(m);
        return !Double.isNaN(t) && t >= s.doomBrainAfterSeconds;
    }

    /** Сколько секунд идёт поражение мозга от 100 до 0: дольше та, у кого тошнота началась позже. */
    static double doomBrainSeconds(MedicalState m, MedicalSettings s) {
        double span = Math.max(1, s.doomNauseaMaxSeconds - s.doomNauseaMinSeconds);
        double f = Physiology.clamp((m.doomOnset - s.doomNauseaMinSeconds) / span, 0, 1);
        return Math.max(10, Physiology.lerp(s.doomBrainMinSeconds, s.doomBrainMaxSeconds, f));
    }

    /**
     * Шаг исхода «смерть»: тошнота, кровавая рвота, поражение мозга, остановка сердца. Не лечится: мозг гибнет и при
     * запущенном сердце. true — мозга больше нет, настоящая смерть.
     */
    static boolean tickDoom(MedicalState m, double dt, MedicalSettings s, StepResult r) {
        if (m.doomSeconds < 0) return false;
        m.doomSeconds += dt;
        double t = doomPhase(m);
        if (t >= 0) m.nauseaSeconds = Math.max(m.nauseaSeconds, 2 * dt + 1);
        if (t < s.doomBrainAfterSeconds) return false;
        m.brain -= 100.0 / doomBrainSeconds(m, s) * dt;
        if (m.brain < s.doomArrestBrain && m.heart == Heart.NORMAL || m.brain < s.doomArrestBrain && m.heart == Heart.VT) {
            m.heart = Heart.FIBRILLATION;
            m.fibrillationSeconds = 0;
            r.add(StepResult.Event.HEART_FIBRILLATION);
        }
        return m.brain <= 0;
    }

    /** Потолок сознания при поражении мозга: человек гаснет вместе с мозгом. */
    static double consciousnessCap(MedicalState m, MedicalSettings s) {
        return doomBrain(m, s) ? Math.max(0, m.brain) : 100;
    }

    /** Аритмия от стимуляторов: шанс за шаг сорваться (больное сердце — в фибрилляцию). */
    static Heart arrhythmia(MedicalState m, double dt, RandomGenerator rnd) {
        double a = m.effect(DrugEffect.ARRHYTHMIA);
        if (a <= 0 || rnd.nextDouble() >= Math.min(1, a * dt / 60.0)) return null;
        return m.organ(Organ.HEART) >= 50 ? Heart.FIBRILLATION : Heart.VT;
    }
}
