package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Physiology;
import faygolover.rpmedicine.data.ItemRules;
import faygolover.rpmedicine.network.ExamResultPacket;
import faygolover.rpmedicine.network.HoverInfoPacket;
import faygolover.rpmedicine.network.Network;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.RpIds;
import faygolover.rpcore.api.StatusLines;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.Autopsy;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.core.Scars;
import faygolover.rpmedicine.hospital.HospitalService;
import net.minecraft.world.entity.player.Player;

/**
 * Осмотр (п. 7 ТЗ): панель себя или другого и краткая сводка при наведении. Сервер решает, что
 * видно при уровне медицины осматривающего, и присылает только изменения.
 */
public final class ExamService {
    private ExamService() {}

    public static final double PANEL_DISTANCE = 5.0;
    public static final double HOVER_DISTANCE = 8.0;

    private static final class Sub {
        int targetId;
        Object last;
    }

    private static final Map<UUID, Sub> PANELS = new HashMap<>();
    /** Снимки сканера: помнятся, пока смотрящий не откроет панель заново (решение Алекса, 07.12). */
    private record Scans(UUID target, int parts) {}

    private static final Map<UUID, Scans> SCANS = new HashMap<>();
    /** Пальпация: какие части осматривающий уже прощупал на этой цели с открытия панели. */
    private static final Map<UUID, Scans> PALPATED = new HashMap<>();

    /** Сканер показал часть: её кости и органы видны на рисунке панели. */
    public static void scanned(ServerPlayer viewer, LivingEntity target, BodyPart part) {
        SCANS.put(viewer.getUUID(), new Scans(target.getUUID(), scans(viewer, target) | 1 << part.ordinal()));
    }

    private static int scans(ServerPlayer viewer, LivingEntity target) {
        Scans sc = SCANS.get(viewer.getUUID());
        return sc != null && sc.target.equals(target.getUUID()) ? sc.parts : 0;
    }

    /** Осматривающий прощупал часть тела пациента. */
    public static void palpated(ServerPlayer viewer, LivingEntity target, BodyPart part) {
        PALPATED.put(viewer.getUUID(), new Scans(target.getUUID(), palpations(viewer, target) | 1 << part.ordinal()));
    }

    private static int palpations(ServerPlayer viewer, LivingEntity target) {
        Scans sc = PALPATED.get(viewer.getUUID());
        return sc != null && sc.target.equals(target.getUUID()) ? sc.parts : 0;
    }

    private static final Map<UUID, Sub> HOVERS = new HashMap<>();

    @Nullable
    private static LivingEntity resolve(ServerPlayer viewer, int targetId, double maxDist) {
        if (targetId < 0) return viewer;
        Entity e = viewer.level().getEntity(targetId);
        if (!(e instanceof LivingEntity le) || !Medical.isPatient(le) || le.isRemoved()) return null;
        if (le != viewer && viewer.distanceTo(le) > maxDist) return null;
        return le;
    }

    /** Общее состояние 0–100: целостность частей (голова и грудь вдвое весомее) с поправкой на кровь. */
    public static double overall(MedicalState m, MedicalSettings s) {
        double sum = 0, weight = 0;
        for (BodyPart.Zone z : BodyPart.Zone.VALUES) {
            double w = z == BodyPart.Zone.HEAD || z == BodyPart.Zone.CHEST ? 2 : 1;
            sum += Limbs.zoneIntegrity(m, z) * w;
            weight += w;
        }
        return sum / weight * Math.min(1.0, m.bloodFraction(s) / 0.9);
    }

    /** Максимум общего состояния: среднее максимумов частей (меньше 100 — следы травм, П11). */
    public static double overallMax(MedicalState m, MedicalSettings s) {
        double sum = 0, weight = 0;
        for (BodyPart.Zone z : BodyPart.Zone.VALUES) {
            double w = z == BodyPart.Zone.HEAD || z == BodyPart.Zone.CHEST ? 2 : 1;
            sum += Limbs.zoneMaxIntegrity(m, z) * w;
            weight += w;
        }
        return sum / weight;
    }

    public static void request(ServerPlayer viewer, int targetId, boolean open, boolean resume) {
        if (open && !resume) {
            SCANS.remove(viewer.getUUID());
            PALPATED.remove(viewer.getUUID());
        }
        if (!open) {
            PANELS.remove(viewer.getUUID());
            return;
        }
        LivingEntity target = resolve(viewer, targetId, ServerConfig.CLOSE_DISTANCE.get() + 0.3);
        if (target == null) return;
        Sub sub = new Sub();
        sub.targetId = target == viewer ? -1 : target.getId();
        PANELS.put(viewer.getUUID(), sub);
        sendExam(viewer, target, sub);
        // Осмотр врачом с медкартой — выявленное попадает в медкарту.
        if (target != viewer && !CorpseService.isCorpse(target)) {
            MedcardHooks.examined(viewer, target);
            // Другим модам: Диетологу RP Culinary — карта пациента (без прямой связи модов, через RP Core).
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new faygolover.rpcore.api.event.PatientExaminedEvent(viewer, target));
        }
    }

    private static void sendExam(ServerPlayer viewer, LivingEntity target, Sub sub) {
        ExamResultPacket p = build(viewer, target);
        if (p == null) return;
        if (sub.last instanceof ExamResultPacket old && old.sameAs(p)) return;
        sub.last = p;
        Network.send(viewer, p);
    }

    @Nullable
    public static ExamResultPacket build(ServerPlayer viewer, LivingEntity target) {
        MedicalState m = Medical.state(target);
        if (m == null) return null;
        MedicalSettings s = MedicalSettings.get();
        boolean self = viewer == target;
        int level = Medical.medicineLevel(viewer);
        boolean gm = viewer.hasPermissions(2) && viewer.isCreative();
        Autopsy.Death death = CorpseService.deathOf(target);
        int scanned = scans(viewer, target);
        int palpated = palpations(viewer, target);
        Examination.View view = death != null
                ? Autopsy.examine(m, level, s, scanned, palpated, gm, death, CorpseService.hoursSince(target, death))
                : Examination.examine(m, level, self, s, scanned, palpated, Medical.traits(target), gm);
        // Строки других модов семейства (RP Needs: сон) — что чувствует сам или что видно со стороны.
        if (target instanceof Player tp) {
            // Уровень смотрящего: врач видит больше признаков (сон и др.); сам себя — не лучше, чем свои раны.
            var extra = StatusLines.collect(tp, self ? StatusLines.Viewer.SELF
                    : StatusLines.Viewer.OTHER, self ? Math.min(level, s.selfViewMaxLevel) : level);
            if (!extra.isEmpty()) {
                List<Examination.Line> general = new ArrayList<>(view.general());
                for (var l : extra) general.add(new Examination.Line("@" + l.key(), l.args()));
                view = view.withGeneral(general);
            }
            // Диетолог (RP Perks) по тем же жалобам понимает, чего у пациента мало или много.
            if (!self && RpCoreAPI.hasTrait(viewer, RpIds.DIETITIAN)) {
                List<Examination.Line> diet = Examination.dietitian(m, s);
                if (!diet.isEmpty()) {
                    List<Examination.Line> general = new ArrayList<>(view.general());
                    general.addAll(diet);
                    view = view.withGeneral(general);
                }
            }
        }
        byte[] removable = new byte[BodyPart.VALUES.length];
        for (BodyPartState ps : m.parts) {
            int b = 0;
            if (ps.anyDressing()) b |= 1;
            if (ps.hasTourniquet()) b |= 2;
            if (ps.splint) b |= 4;
            if (ps.occlusive) b |= 8;
            // Вправить вывих (второй этап): кнопка — тем, кто умеет (уровень 2+).
            if (ps.dislocated && level >= 2 && death == null) b |= 16;
            if (ps.prosthesis != BodyPartState.Prosthesis.NONE) b |= 32;
            removable[ps.part.ordinal()] = (byte) b;
        }
        // Заглушка — всегда лежачее тело (её можно обыскать, даже если обморок прошёл).
        byte down = death != null ? ExamResultPacket.DEAD : (byte) (Medical.isDown(target) ? Math.max(1, m.down.ordinal()) : 0);
        // Полоски частей: целостность ступенями по 5; общая — среднее, голова и грудь вдвое весомее.
        byte[] bars = new byte[BodyPart.VALUES.length];
        byte[] maxBars = new byte[BodyPart.VALUES.length];
        byte[] scarMarks = new byte[BodyPart.VALUES.length];
        for (BodyPartState ps : m.parts) {
            if (ps.missing && Limbs.installedProsthesis(m, ps.part) != BodyPartState.Prosthesis.NONE) {
                double dur = m.part(Limbs.stump(m, ps.part)).prosthesisDurability;
                bars[ps.part.ordinal()] = (byte) (Math.round(dur / 5.0) * 5);
                maxBars[ps.part.ordinal()] = 100;
            } else {
                double integ = ps.integrity();
                bars[ps.part.ordinal()] = (byte) (Math.round(integ / 5.0) * 5);
                maxBars[ps.part.ordinal()] = (byte) Math.min(100, Math.max(bars[ps.part.ordinal()], Math.round(ps.maxIntegrity())));
            }
            scarMarks[ps.part.ordinal()] = (byte) Scars.mark(ps, s);
        }
        byte[] organBars = new byte[Organ.COUNT];
        for (Organ o : Organ.VALUES) {
            int st = view.organs().get(o.ordinal());
            if (st < 0) organBars[o.ordinal()] = -1;
            else if (st == 5) organBars[o.ordinal()] = 0;
            else {
                double hp = o == Organ.BRAIN ? m.brain : Math.max(0, 100 - m.organ(o));
                organBars[o.ordinal()] = (byte) (Math.round(hp / 5.0) * 5);
            }
        }
        double overall = overall(m, s);
        boolean numbers = gm || level >= s.numbersMinLevel;
        short kd = -1;
        if ((self || level >= 2 || gm) && m.down == MedicalState.Down.KNOCKDOWN && !m.knockdownNoTimer && Physiology.lifeThreat(m, s)) {
            double rate = Physiology.knockdownBrainRate(m, s, Medical.traits(target));
            kd = (short) Math.min(Short.MAX_VALUE, Math.ceil(m.brain / Math.max(1e-6, rate)));
        }
        byte gen = 0;
        if (m.intubated) gen |= 1;
        if (m.airway) gen |= 2;
        // Стол с фиксацией: 4 — можно зафиксировать, 8 — зафиксирован.
        if (!self && HospitalService.onRestraintTable(target)) gen |= 4;
        if (m.restrained) gen |= 8;
        if (CorpseService.canRemove(viewer, target)) gen |= 16;
        return new ExamResultPacket(self ? -1 : target.getId(), self, CorpseService.name(target, gm), view, removable, down,
                bars, (byte) Math.round(overall), numbers, kd, gen,
                maxBars, scarMarks, (byte) Math.round(overallMax(m, s)), organBars);
    }

    // ------------------------------------------------------------------ наведение

    public static void hover(ServerPlayer viewer, int targetId) {
        if (targetId < 0) {
            Sub old = HOVERS.remove(viewer.getUUID());
            if (old != null) Network.send(viewer, new HoverInfoPacket(-1, List.of()));
            return;
        }
        Sub sub = new Sub();
        sub.targetId = targetId;
        HOVERS.put(viewer.getUUID(), sub);
        sendHover(viewer, sub);
    }

    private static void sendHover(ServerPlayer viewer, Sub sub) {
        List<Examination.Line> lines = hoverLines(viewer, sub.targetId);
        if (lines.equals(sub.last)) return;
        sub.last = lines;
        Network.send(viewer, new HoverInfoPacket(sub.targetId, lines));
    }

    /** Сводка при наведении: с медпредметом в руке, с уровня 1; время нокдауна — с уровня 2 (п. 7.3). */
    static List<Examination.Line> hoverLines(ServerPlayer viewer, int targetId) {
        List<Examination.Line> out = new ArrayList<>();
        int level = Medical.medicineLevel(viewer);
        if (level < 1) return out;
        if (ItemRules.specFor(viewer.getMainHandItem()) == null && ItemRules.specFor(viewer.getOffhandItem()) == null) return out;
        LivingEntity target = resolve(viewer, targetId, HOVER_DISTANCE);
        if (target == null || target == viewer) return out;
        MedicalState m = Medical.state(target);
        if (m == null) return out;
        if (CorpseService.isCorpse(target)) {
            out.add(new Examination.Line("hover_dead"));
            return out;
        }
        MedicalSettings s = MedicalSettings.get();
        double bleed = m.totalExternalBleed(s);
        int bc = Examination.bleedClass(bleed, s);
        if (bc > 0) out.add(new Examination.Line(bc >= 3 ? "hover_bleeding_heavy" : "hover_bleeding"));
        switch (m.down) {
            case FAINT, KNOCKDOWN -> out.add(new Examination.Line("hover_unconscious"));
            case CLINICAL -> out.add(new Examination.Line("hover_no_signs"));
            default -> { }
        }
        for (BodyPartState ps : m.parts) {
            if (ps.hasTourniquet()) {
                out.add(new Examination.Line("hover_tourniquet", new int[]{(int) (ps.tourniquetSeconds / 60)}));
                break;
            }
        }
        if (level >= 2 && m.down == MedicalState.Down.KNOCKDOWN && !m.knockdownNoTimer && Physiology.lifeThreat(m, s)) {
            double rate = Physiology.knockdownBrainRate(m, s, Medical.traits(target));
            out.add(new Examination.Line("hover_knockdown", new int[]{(int) Math.ceil(m.brain / Math.max(1e-6, rate))}));
        }
        if (out.isEmpty()) out.add(new Examination.Line("hover_ok"));
        return out;
    }

    /** Каждые 10 тиков: обновить открытые панели и сводки. */
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        update(server, PANELS, true);
        update(server, HOVERS, false);
    }

    private static void update(MinecraftServer server, Map<UUID, Sub> subs, boolean panel) {
        Iterator<Map.Entry<UUID, Sub>> it = subs.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Sub> e = it.next();
            ServerPlayer viewer = server.getPlayerList().getPlayer(e.getKey());
            if (viewer == null) {
                it.remove();
                continue;
            }
            Sub sub = e.getValue();
            if (panel) {
                LivingEntity target = resolve(viewer, sub.targetId, ServerConfig.CLOSE_DISTANCE.get() + 0.5);
                if (target == null) {
                    it.remove();
                    continue;
                }
                sendExam(viewer, target, sub);
            } else {
                sendHover(viewer, sub);
            }
        }
    }

    /** Состояние цели изменилось — обновить её панель у всех, кто смотрит, сразу. */
    public static void refreshFor(ServerPlayer viewer) {
        Sub sub = PANELS.get(viewer.getUUID());
        if (sub == null) return;
        LivingEntity target = resolve(viewer, sub.targetId, ServerConfig.CLOSE_DISTANCE.get() + 0.5);
        if (target != null) sendExam(viewer, target, sub);
    }

    public static void onLogout(ServerPlayer sp) {
        PANELS.remove(sp.getUUID());
        SCANS.remove(sp.getUUID());
        PALPATED.remove(sp.getUUID());
        HOVERS.remove(sp.getUUID());
    }

    public static void clear() {
        PANELS.clear();
        SCANS.clear();
        PALPATED.clear();
        HOVERS.clear();
    }
}
