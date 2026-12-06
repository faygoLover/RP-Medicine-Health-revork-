package faygolover.rpmedicine.server;

import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.core.GameplayEffects;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Physiology;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.network.SelfStatePacket;
import faygolover.rpmedicine.network.SelfView;
import net.minecraft.server.level.ServerPlayer;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.DrugEffect;
import faygolover.rpmedicine.core.Scars;
import faygolover.rpmedicine.core.Speech;
import faygolover.rpmedicine.integration.CoreBody;
import faygolover.rpmedicine.integration.voice.VoiceState;

/**
 * Собирает, что игрок знает о себе ({@link SelfView}), и отправляет только при изменении.
 * Цифры физиологии не уходят: только ступени ощущений и сила эффектов.
 */
public final class SelfSync {
    private SelfSync() {}

    public static SelfView build(MedicalState m, GameplayEffects.Mods mods, MedicalData d, MedicalSettings s, ServerPlayer sp) {
        SelfView v = new SelfView();
        v.down = (byte) m.down.ordinal();
        if (m.down == MedicalState.Down.KNOCKDOWN && !m.knockdownNoTimer && Physiology.lifeThreat(m, s)) {
            double rate = Physiology.knockdownBrainRate(m, s, Medical.traits(sp));
            v.knockdownSeconds = (short) Math.min(Short.MAX_VALUE, Math.ceil(m.brain / Math.max(1e-6, rate) / 5.0) * 5);
        }
        int bleed = 0;
        boolean fracture = false;
        for (BodyPartState ps : m.parts) {
            v.partColors[ps.part.ordinal()] = (byte) Examination.partColor(m, ps, s);
            v.partScars[ps.part.ordinal()] = (byte) Scars.mark(ps, s);
            bleed = Math.max(bleed, Examination.bleedClass(Physiology.partExternalBleed(m, ps, s), s));
            if (ps.hasFracture()) fracture = true;
            if (ps.hasTourniquet()) v.tourniquets.add(new int[]{ps.part.ordinal(), (int) (ps.tourniquetSeconds / 60)});
        }
        v.bleed = (byte) bleed;
        v.fracture = fracture;
        v.pain = (byte) (m.pain >= 85 ? 3 : m.pain >= 60 ? 2 : m.pain >= 30 ? 1 : 0);
        v.analgesia = Physiology.analgesia(m, s) > 0;
        v.dyspnea = m.spo2 < 90 || m.respRate > 24 || m.pneumo != MedicalState.Pneumo.NONE;
        v.fever = m.bodyTemp >= 37.8;
        v.cold = m.bodyTemp <= 35.5;
        v.nausea = m.nauseaSeconds > 0;
        v.concussion = m.concussion > 20;
        v.stabilized = m.stabilizedSeconds > 0;
        v.drip = m.bloodDripRemaining > 0 || m.salineDripRemaining > 0;
        for (BodyPartState ps : m.parts) if (ps.splint) v.splint = true;
        v.sedated = m.effect(DrugEffect.SEDATION) > 0;

        double loss = 1 - m.bloodFraction(s);
        // Прострел — виньетка на миг сгущается (docs/19_pain.md); надписи нет.
        v.vignette = pct((m.pain - 50) / 50.0 + (m.flinchSeconds > 0 ? 0.35 : 0));
        v.blur = pct(Math.max((m.pain - 75) / 25.0, (m.concussion - 25) / 75.0));
        v.darken = pct((90 - m.pressure) / 50.0);
        // Туннельное зрение — и от стимуляторов (запрос 26.11).
        v.tunnel = faygolover.rpmedicine.core.BodyRules.forbids(m, faygolover.rpmedicine.core.BodyRules.TUNNEL_VISION) ? 0
                : pct(Math.max((loss - 0.15) / 0.3, m.effect(DrugEffect.TUNNEL_VISION)));
        // Пороги заметнее (замечание 28, решения 1.16): серость с сознания < 80, звон с контузии 25.
        v.gray = pct((s.grayConsciousness - m.consciousness) / 40.0);
        v.ringing = pct((m.concussion - s.ringingConcussion) / 50.0);
        // Стук сердца — только ступень (1 — учащённый, 2 — частый, 3 — очень частый), без цифры пульса.
        boolean audible = m.beating() && (m.heartRate > 110 || m.pressure < 80);
        v.heartbeat = (short) (!audible ? 0 : m.heartRate > 150 ? 3 : m.heartRate > 125 ? 2 : 1);
        v.heavyBreathing = m.respRate > s.heavyBreathingRespRate || m.spo2 < s.heavyBreathingSpo2;
        v.sway = pct(mods.aimSway);
        // Морфин и опиаты из датапака, седация — мир «плывёт».
        double high = 0;
        if (m.morphineSeconds > 0 && m.morphineDelay <= 0) high = Math.max(high, m.morphineOverdoseSeconds > 0 ? 1.0 : 0.6);
        high = Math.max(high, Math.min(1.0, m.effect(DrugEffect.SEDATION) / 60.0));
        if (m.effect(DrugEffect.ANALGESIA) >= 30) high = Math.max(high, 0.35);
        // Кружение «плывущих» цветов не даёт: небо меняло цвет и экран мигал на входе и выходе (Алекс, 20.10.2026).
        v.high = pct(high);
        // Пороги кружения: клиент считает обороты сам и шлёт пакет, только когда дошёл до порога.
        v.spinDizzy = (short) Math.round(Math.min(3000, s.spinDizzyTurns * 10));
        v.spinVomit = (short) Math.round(Math.min(3000, s.spinVomitTurns * 10));
        v.spinDecay = (short) Math.round(Math.min(3000, s.spinDecayPerSecond * 100));

        v.noSprint = mods.noSprint || d.carrying;
        v.noJump = mods.noJump || d.carrying;
        v.crawl = mods.crawl;
        v.armsDisabled = mods.armsDisabled;
        v.leftArmOut = GameplayEffects.armOut(m, BodyPart.Side.LEFT, s);
        v.rightArmOut = GameplayEffects.armOut(m, BodyPart.Side.RIGHT, s);
        v.breakSpeedPct = (byte) Math.round(Math.max(0, Math.min(1, mods.breakSpeed)) * 100);
        v.useTimePct = (short) Math.round(Math.min(1000, mods.useTimeFactor * 100));
        v.medLevel = (byte) Medical.medicineLevel(sp);
        v.overall = (byte) Math.round(ExamService.overall(m, s));
        v.overallMax = (byte) Math.round(ExamService.overallMax(m, s));
        v.carrying = d.carrying;
        v.carried = CarryService.isCarried(sp);
        if (!m.isDown()) {
            v.sensations.addAll(Examination.complaints(m, s));
            for (String k : CoreBody.sensations(sp)) v.sensations.add("!" + k);
        }
        // Глухота после взрыва (второй этап, п. 13): секунды, не больше 127.
        v.deaf = (byte) Math.min(127, Math.ceil(m.deafSeconds));
        return v;
    }

    private static byte pct(double f) {
        return (byte) Math.round(Math.max(0, Math.min(1, f)) * 20) ;
    }

    public static void sync(ServerPlayer sp, MedicalData d, MedicalState m, GameplayEffects.Mods mods) {
        SelfView v = build(m, mods, d, MedicalSettings.get(), sp);
        MedicalSettings s = MedicalSettings.get();
        VoiceState.set(sp.getUUID(), Speech.of(m, s),
                Speech.breathlessness(m, s));
        if (v.equals(d.lastSelf)) return;
        d.lastSelf = v;
        Network.send(sp, new SelfStatePacket(v));
    }

    /** Принудительно отправить при входе. */
    public static void forceSync(ServerPlayer sp) {
        MedicalData d = Medical.data(sp);
        if (d == null) return;
        d.lastSelf = null;
        d.lastModsHash = 0;
        d.dirty = true;
    }
}
