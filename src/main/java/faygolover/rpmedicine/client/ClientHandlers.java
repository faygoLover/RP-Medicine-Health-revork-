package faygolover.rpmedicine.client;

import faygolover.rpmedicine.client.screen.ClinicalDeathScreen;
import faygolover.rpmedicine.client.screen.MedicalPanelScreen;
import faygolover.rpmedicine.hospital.BedPose;
import faygolover.rpmedicine.network.EntityDownedPacket;
import faygolover.rpmedicine.network.MonitorPacket;
import faygolover.rpmedicine.network.ExamResultPacket;
import faygolover.rpmedicine.network.HoverInfoPacket;
import faygolover.rpmedicine.network.ProgressPacket;
import faygolover.rpmedicine.network.SelfView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import faygolover.rpmedicine.client.screen.DoseScreen;
import faygolover.rpmedicine.client.screen.DrawScreen;
import faygolover.rpmedicine.client.screen.GmPanelScreen;
import faygolover.rpmedicine.client.screen.LabResultScreen;
import faygolover.rpmedicine.client.screen.MedcardScreen;
import faygolover.rpmedicine.client.screen.MinigameScreen;
import faygolover.rpmedicine.client.screen.OrganChoiceScreen;
import faygolover.rpmedicine.client.screen.SurgeryMinigameScreen;
import faygolover.rpmedicine.network.DosePacket;
import faygolover.rpmedicine.network.DrawPacket;
import faygolover.rpmedicine.network.GmPanelPacket;
import faygolover.rpmedicine.network.GmReportPacket;
import faygolover.rpmedicine.network.LabResultPacket;
import faygolover.rpmedicine.network.MedcardDataPacket;
import faygolover.rpmedicine.network.MinigameStartPacket;
import faygolover.rpmedicine.network.OrganChoicePacket;
import faygolover.rpmedicine.server.RpClock;

/** Обработка пакетов на клиенте. Вызывается только на физическом клиенте. */
public final class ClientHandlers {
    private ClientHandlers() {}

    public static void onSelfState(SelfView v) {
        boolean wasClinical = ClientState.self.down == 3;
        ClientState.self = v;
        ClientState.selfTime = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            if (v.isDown()) ClientState.DOWNED.add(mc.player.getId());
            else ClientState.DOWNED.remove(mc.player.getId());
        }
        if (v.down == 3 && !(mc.screen instanceof ClinicalDeathScreen)) mc.setScreen(new ClinicalDeathScreen());
        if (wasClinical && v.down != 3 && mc.screen instanceof ClinicalDeathScreen) mc.setScreen(null);
    }

    public static void onExam(ExamResultPacket p) {
        ClientState.exam = p;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MedicalPanelScreen panel) panel.onExam(p);
    }

    public static void onHover(HoverInfoPacket p) {
        ClientState.hoverTarget = p.targetId();
        ClientState.hoverLines = p.lines();
    }

    public static void onGmPanel(GmPanelPacket p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof GmPanelScreen s) s.update(p);
        else mc.setScreen(new GmPanelScreen(p));
    }

    public static void onGmReport(GmReportPacket p) {
        if (Minecraft.getInstance().screen instanceof GmPanelScreen s) s.report(p);
    }

    public static void onOrganChoice(OrganChoicePacket.Request p) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new OrganChoiceScreen(p, mc.screen));
    }

    public static void onDoseRequest(DosePacket.Request p) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new DoseScreen(p, mc.screen));
    }

    public static void onMedcard(MedcardDataPacket p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MedcardScreen ms && ms.uuid().equals(p.uuid())) ms.update(p);
        else mc.setScreen(new MedcardScreen(p));
    }

    public static void onMinigame(MinigameStartPacket p) {
        Minecraft mc = Minecraft.getInstance();
        Screen back = mc.screen instanceof MinigameScreen
                || mc.screen instanceof SurgeryMinigameScreen ? null : mc.screen;
        if (p.type().isSurgical()) mc.setScreen(new SurgeryMinigameScreen(p, back));
        else mc.setScreen(new MinigameScreen(p, back));
    }

    public static void onProgress(ProgressPacket p) {
        // Сервер остановил действие, пока шла мини-игра (урон, ушли от пациента) — закрыть её.
        if (p.totalTicks() == 0 && Minecraft.getInstance().screen instanceof MinigameScreen ms)
            ms.cancelledByServer();
        if (p.totalTicks() == 0 && Minecraft.getInstance().screen instanceof SurgeryMinigameScreen ss)
            ss.cancelledByServer();
        if (p.incoming()) {
            ClientState.incomingLabel = p.labelKey();
            ClientState.incomingTotal = p.totalTicks();
            ClientState.incomingStart = System.currentTimeMillis();
            ClientState.incomingIcon = p.icon();
            ClientState.incomingSubtitle = p.subtitle();
            return;
        }
        if (p.totalTicks() < 0) Rhythm.set(p.labelKey(), p.doneTicks());
        else Rhythm.stop();
        ClientState.progressLabel = p.labelKey();
        ClientState.progressTotal = p.totalTicks();
        ClientState.progressDone = p.doneTicks();
        ClientState.progressStart = System.currentTimeMillis();
        ClientState.progressIcon = p.icon();
        ClientState.progressSubtitle = p.subtitle();
    }

    /** Часы времени RP (сроки годности): запомнить с текущим временем мира клиента. */
    public static void rpClock(long stopped, boolean running) {
        var level = Minecraft.getInstance().level;
        RpClock.onClientSync(stopped, running, level == null ? 0 : level.getGameTime());
    }

    public static void onEntityDowned(EntityDownedPacket p) {
        if (p.down()) {
            ClientState.DOWNED.add(p.entityId());
            if (!Float.isNaN(p.lyingYaw())) ClientState.DOWNED_YAW.put(p.entityId(), p.lyingYaw());
        } else {
            ClientState.DOWNED.remove(p.entityId());
            ClientState.DOWNED_YAW.remove(p.entityId());
        }
        if (p.crawl()) ClientState.CRAWLING.add(p.entityId());
        else ClientState.CRAWLING.remove(p.entityId());
        if (p.onBed()) {
            BedPose.CLIENT_ON_BED.add(p.entityId());
            BedPose.CLIENT_BED_YAW.put(p.entityId(), p.bedQuarter() * 90f);
        } else {
            BedPose.CLIENT_ON_BED.remove(p.entityId());
            BedPose.CLIENT_BED_YAW.remove(p.entityId());
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity e = mc.level.getEntity(p.entityId());
        if (e instanceof Player pl) {
            pl.setForcedPose(poseFor(p.entityId(), pl == mc.player && ClientState.self.crawl));
            pl.refreshDimensions();
        }
    }

    /**
     * Поза игрока на этом клиенте: на койке — сна; лежачий — стоя (модель кладёт на спину
     * {@link faygolover.rpmedicine.client.render.DownedPose}); ползущий в сознании — горизонтально лицом вниз.
     */
    public static Pose poseFor(int entityId, boolean crawl) {
        // На койке — как лежачий: поза стоя, на спину кладёт DownedPose (ванильная поза сна на клиенте
        // без настоящей кровати не держится — замечание 31).
        if (BedPose.CLIENT_ON_BED.contains(entityId)) return Pose.STANDING;
        if (ClientState.DOWNED.contains(entityId)) return Pose.STANDING;
        return crawl ? Pose.SWIMMING : null;
    }

    public static void onMonitor(MonitorPacket p) {
        ClientState.monitor = p;
        ClientState.monitorTime = System.currentTimeMillis();
    }

    /** Набор шприцем из флакона. */
    public static void onDrawRequest(DrawPacket.Request p) {
        Minecraft.getInstance().setScreen(new DrawScreen(p));
    }

    /** Бланк анализа крови. */
    public static void openLab(LabResultPacket p) {
        openLab(p, 0);
    }

    /** Бланк из предмета: дата — когда сделан анализ. */
    public static void openLab(LabResultPacket p, long dateMillis) {
        Minecraft.getInstance().setScreen(new LabResultScreen(p, dateMillis));
    }
}
