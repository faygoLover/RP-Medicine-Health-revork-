package faygolover.rpmedicine.client;

import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.network.ExamResultPacket;
import faygolover.rpmedicine.network.MonitorPacket;
import faygolover.rpmedicine.network.SelfView;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import faygolover.rpmedicine.hospital.BedPose;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Что клиент знает о медицине: только присланное сервером. */
public final class ClientState {
    private ClientState() {}

    public static SelfView self = new SelfView();
    /** Время прихода последнего пакета (для плавности эффектов). */
    public static long selfTime;

    @Nullable
    public static ExamResultPacket exam;

    public static int hoverTarget = -1;
    public static List<Examination.Line> hoverLines = List.of();

    // Прогресс-бар
    public static String progressLabel = "";
    public static int progressTotal;
    public static int progressDone;
    public static long progressStart;
    public static ItemStack progressIcon = ItemStack.EMPTY;
    public static Component progressSubtitle = Component.empty();
    // Лечение, которое применяют к самому игроку (видно и лежачему, и под наркозом).
    public static String incomingLabel = "";
    public static int incomingTotal;
    public static long incomingStart;
    public static ItemStack incomingIcon = ItemStack.EMPTY;
    public static Component incomingSubtitle = Component.empty();
    /** Последнее сообщение над панелью быстрого доступа: дублируется в окнах мода, которые его закрывают. */
    public static Component lastOverlay;
    public static long lastOverlayTime;

    /** Лежачие игроки рядом (id сущностей) — для позы на этом клиенте. */
    public static final Set<Integer> DOWNED = new HashSet<>();
    /** Серверный разворот лежачего тела: id сущности → градусы. */
    public static final Map<Integer, Float> DOWNED_YAW = new ConcurrentHashMap<>();
    /** Каких конечностей не видно у игроков (третий этап, п. 12): id сущности → биты частей. */
    public static final Map<Integer, Integer> MISSING_LIMBS = new HashMap<>();
    /** Чехлы под одежду на протезах игроков: id сущности → биты конечностей. */
    public static final Map<Integer, Integer> SLEEVES = new HashMap<>();
    /** Игроки рядом, которые ползут (сломаны или отняты ноги). */
    public static final Set<Integer> CRAWLING = ConcurrentHashMap.newKeySet();
    /** Кто кого тащит волоком: id медика → id тела (замечание 24). */
    public static final Map<Integer, Integer> CARRYING = new ConcurrentHashMap<>();

    /** Последний ответ монитора, на который смотрит игрок. */
    @Nullable
    public static MonitorPacket monitor;
    public static long monitorTime;

    public static void reset() {
        self = new SelfView();
        exam = null;
        hoverTarget = -1;
        hoverLines = List.of();
        progressTotal = 0;
        incomingTotal = 0;
        lastOverlay = null;
        DOWNED.clear();
        DOWNED_YAW.clear();
        CRAWLING.clear();
        CARRYING.clear();
        MISSING_LIMBS.clear();
        SLEEVES.clear();
        BedPose.CLIENT_ON_BED.clear();
        BedPose.CLIENT_BED_YAW.clear();
        faygolover.rpmedicine.client.render.HitboxDebugRenderer.clear();
        monitor = null;
    }

    /** Показывать ли монитор: ответ свежий (запрос повторяется, пока игрок смотрит). */
    /** Прицел сейчас на мониторе (окно пропадает сразу, как отвернулся — замечание 33). */
    public static boolean lookingAtMonitor;

    public static boolean monitorActive() {
        return monitor != null && lookingAtMonitor && System.currentTimeMillis() - monitorTime < 1500;
    }

    public static boolean progressActive() {
        return progressTotal != 0;
    }

    public static boolean incomingActive() {
        return incomingTotal > 0 && (System.currentTimeMillis() - incomingStart) / 50f < incomingTotal + 20;
    }

    /** Свежее сообщение над панелью (до 4 секунд). */
    @Nullable
    public static Component recentOverlay() {
        return lastOverlay != null && System.currentTimeMillis() - lastOverlayTime < 4000 ? lastOverlay : null;
    }
}
