package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.client.ClientState;
import faygolover.rpmedicine.hospital.BedPose;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import faygolover.rpmedicine.entity.MedCartEntity;
import java.lang.reflect.Field;
import java.util.ArrayList;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.joml.Vector3f;

/**
 * Живой лежачий (обморок, нокдаун, клиническая смерть, наркоз) на всех клиентах лежит на спине, как тело
 * офлайн-игрока, а не «плывёт» лицом вниз. Падает назад с ускорением, встаёт обратно.
 * <p>
 * На клиенте у лежачего поза обычная (стоя), а модель поворачиваем сами; размер и высоту глаз задаём
 * через {@link EntityEvent.Size}, чтобы камера лежачего была у земли. На сервере поза остаётся
 * горизонтальной (поза плавания) — от неё зависит, куда попадают выстрелы.
 */
@Mod.EventBusSubscriber(modid = RpMedicine.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class DownedPose {
    private DownedPose() {}

    /** Падение назад, мс. */
    private static final long FALL_MS = 650;
    /** Подъём, мс. */
    private static final long RISE_MS = 500;
    /** Середина тела — в точке игрока, как у тела офлайн-игрока и у хитбокса сервера. */
    private static final double HALF_BODY = 0.9;
    /** На каталке игрок стоит у изголовья (камера у головы): тело сдвигаем к ногам на всю длину. */
    private static double bodyShift(Player p) {
        return vehicle(p) instanceof MedCartEntity c && c.lying()
                ? HALF_BODY + MedCartEntity.HEAD_OFFSET : HALF_BODY;
    }
    /** Подъём над землёй, чтобы спина не уходила в блок. */
    private static final double LIFT = 0.14;

    private static final class State {
        float yaw;
        boolean down;
        long startMs;
        float from;

        float progress(long now) {
            if (down) {
                float t = Math.min(1f, (now - startMs) / (float) FALL_MS);
                return from + (1f - from) * t * t;
            }
            float t = Math.min(1f, (now - startMs) / (float) RISE_MS);
            float e = 1f - (1f - t) * (1f - t);
            return from * (1f - e);
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final Map<Integer, float[]> SAVED = new HashMap<>();
    /** Сдвиг и поворот, которые применили к модели (для ника — снять их обратно). */
    private static final Map<Integer, Object[]> APPLIED = new HashMap<>();
    /** Каталка, спрятанная на время отрисовки (см. {@link #hideVehicle}). */
    private static final Map<Integer, Entity> HIDDEN_VEHICLE = new HashMap<>();
    /** Был ли игрок «на земле» до отрисовки на каталке (на время отрисовки — на земле, без шага). */
    private static final Map<Integer, float[]> HIDDEN_GROUND = new HashMap<>();

    /** Лежит ли игрок на этом клиенте: лежачий или на койке (на койке — вдоль неё). */
    public static boolean isDowned(Player p) {
        // В кресле сидит (и лежачий), на каталке лежит (и в сознании).
        if (vehicle(p) instanceof MedCartEntity c) return c.lying();
        return ClientState.DOWNED.contains(p.getId()) || BedPose.CLIENT_ON_BED.contains(p.getId());
    }

    /** Транспорт игрока, даже если на время отрисовки его спрятали ({@link #hideVehicle}). */
    private static Entity vehicle(Player p) {
        Entity v = p.getVehicle();
        return v != null ? v : HIDDEN_VEHICLE.get(p.getId());
    }

    /**
     * Вернуть спрятанные каталки до тика игроков: если отрисовку прервали после нашего Pre, игрок иначе тикал бы
     * без транспорта (падал, размер и глаза — как у стоящего).
     */
    public static void restoreHidden(Minecraft mc) {
        if (HIDDEN_VEHICLE.isEmpty() || mc.level == null) {
            HIDDEN_VEHICLE.clear();
            HIDDEN_GROUND.clear();
            return;
        }
        for (Integer id : new ArrayList<>(HIDDEN_VEHICLE.keySet()))
            if (mc.level.getEntity(id) instanceof Player hp) restoreVehicle(hp);
            else HIDDEN_VEHICLE.remove(id);
        HIDDEN_GROUND.clear();
    }

    /** Куда смотрит лежачее тело (для шланга капельницы и т. п.). */
    public static float lyingYaw(Player p) {
        State st = STATES.get(p.getId());
        return st != null ? st.yaw : yawFor(p, p.yBodyRot);
    }

    private static float yawFor(Player p, float fallback) {
        Float bed = BedPose.CLIENT_BED_YAW.get(p.getId());
        if (bed != null) return bed;
        Float srv = ClientState.DOWNED_YAW.get(p.getId());
        return srv != null ? srv : fallback;
    }

    /** Каждый тик клиента: начать падение или подъём, обновить размеры. */
    public static void tick(Minecraft mc) {
        if (mc.level == null) return;
        // Отрисовку отменили после нашего Pre (Post не пришёл) — каталку вернуть.
        if (!HIDDEN_VEHICLE.isEmpty())
            for (Integer id : new ArrayList<>(HIDDEN_VEHICLE.keySet()))
                if (mc.level.getEntity(id) instanceof Player hp) restoreVehicle(hp);
                else HIDDEN_VEHICLE.remove(id);
        long now = System.currentTimeMillis();
        for (Player p : mc.level.players()) {
            boolean d = isDowned(p);
            // Лежит, а размер остался «стоя» (глаза наверху): пересчитать.
            if (d && vehicle(p) instanceof MedCartEntity && p.getBbHeight() > 0.7f) p.refreshDimensions();
            State s = STATES.get(p.getId());
            if (d && (s == null || !s.down)) {
                State n = new State();
                n.from = s == null ? 0f : s.progress(now);
                n.yaw = yawFor(p, s == null ? p.yBodyRot : s.yaw);
                n.down = true;
                n.startMs = now;
                STATES.put(p.getId(), n);
                // Лёг на каталку — смотрит в потолок, вдоль неё.
                if (p == mc.player && p.getVehicle() instanceof MedCartEntity c && c.lying()) {
                    p.setYRot(c.getYRot());
                    p.yRotO = p.getYRot();
                    p.setXRot(-90f);
                    p.xRotO = -90f;
                }
                p.refreshDimensions();
            } else if (!d && s != null && s.down) {
                s.from = s.progress(now);
                s.down = false;
                s.startMs = now;
                p.refreshDimensions();
            } else if (d && BedPose.CLIENT_BED_YAW.containsKey(p.getId())) {
                // Уже лежачего положили на койку: вдоль неё, а не как упал или как тащили.
                s.yaw = BedPose.CLIENT_BED_YAW.get(p.getId());
            } else if (d && ClientState.DOWNED_YAW.containsKey(p.getId()) && !(vehicle(p) instanceof MedCartEntity)
                    && CarryPose.draggedYaw(p, 1f) == null) {
                s.yaw = ClientState.DOWNED_YAW.get(p.getId());
            }
        }
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            State s = en.getValue();
            boolean gone = mc.level.getEntity(en.getKey()) == null;
            if (gone || (!s.down && now - s.startMs > RISE_MS)) it.remove();
        }
    }

    public static void reset() {
        STATES.clear();
        SAVED.clear();
        APPLIED.clear();
        HIDDEN_VEHICLE.clear();
        HIDDEN_GROUND.clear();
    }

    /** Лежачий на клиенте низкий, глаза у земли. */
    @SubscribeEvent
    public static void onSize(EntityEvent.Size e) {
        if (!(e.getEntity() instanceof Player p) || !p.level().isClientSide) return;
        if (e.getPose() != Pose.STANDING || !isDowned(p)) return;
        e.setNewSize(EntityDimensions.scalable(0.6f, 0.6f));
        e.setNewEyeHeight(0.35f);
    }

    @SubscribeEvent
    public static void onRenderPre(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        State s = STATES.get(p.getId());
        if (s == null) return;
        float pr = s.progress(System.currentTimeMillis());
        if (pr <= 0.001f) return;
        // Поза с сервера (сна на койке, плавания на земле) могла дойти после тика: ваниль сама положила бы модель,
        // а мы — ещё раз, и тело вставало вертикально (замечания живого теста 7, 21; с TaCZ было незаметно).
        // Рисуем всегда из позы стоя, без ванильного наклона плавания.
        if (p.getPose() != Pose.STANDING) p.setPose(Pose.STANDING);
        clearSwim(p);
        // Тащат волоком — тело лежит головой к медику (замечание 24).
        Float dragged = CarryPose.draggedYaw(p, e.getPartialTick());
        if (dragged != null) s.yaw = dragged;
        // Сдвиг — до того, как каталку спрячем: без неё тело сдвигалось на полтела, и голова свешивалась с края.
        double shift = bodyShift(p);
        // На каталке — вдоль неё.
        if (p.getVehicle() instanceof MedCartEntity c) {
            s.yaw = c.getViewYRot(e.getPartialTick());
            if (c.lying()) hideVehicle(p);
        }

        // Тело не крутится вслед за взглядом лежачего; голова лежит ровно.
        SAVED.put(p.getId(), new float[]{p.yBodyRot, p.yBodyRotO, p.yHeadRot, p.yHeadRotO, p.getXRot(), p.xRotO});
        p.yBodyRot = s.yaw;
        p.yBodyRotO = s.yaw;
        p.yHeadRot = lerpDeg(p.yHeadRot, s.yaw, pr);
        p.yHeadRotO = lerpDeg(p.yHeadRotO, s.yaw, pr);
        p.setXRot(p.getXRot() * (1f - pr));
        p.xRotO = p.xRotO * (1f - pr);

        double y = Math.toRadians(s.yaw);
        double fx = -Math.sin(y), fz = Math.cos(y);
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        float tx = (float) (fx * shift * pr), ty = (float) (LIFT * pr), tz = (float) (fz * shift * pr);
        ps.translate(tx, ty, tz);
        // Поворот вокруг оси «влево-вправо» тела на −90°: верх тела уходит назад.
        Quaternionf q = new Quaternionf().rotationAxis((float) Math.toRadians(-90.0 * pr), (float) Math.cos(y), 0f, (float) Math.sin(y));
        ps.mulPose(q);
        APPLIED.put(p.getId(), new Object[]{new Vector3f(tx, ty, tz), q, pr, shift});
    }

    /**
     * Ник лежачего: ванильный рисуется внутри повёрнутой модели и ложится на живот боком (замечание 4).
     * Рисуем сами: снимаем наш поворот и ставим ник низко над телом, лицом к камере.
     */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Object[] ap = APPLIED.get(p.getId());
        if (ap == null) return;
        e.setResult(Event.Result.DENY);
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player || p.isInvisible() || mc.options.hideGui) return;
        if (mc.getEntityRenderDispatcher().distanceToSqr(p) > 32 * 32) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        Quaternionf q = (Quaternionf) ap[1];
        Vector3f t = (Vector3f) ap[0];
        ps.mulPose(new Quaternionf(q).conjugate());
        ps.translate(-t.x, -t.y, -t.z);
        // Над серединой лежащего тела, чуть выше груди.
        float pr = (Float) ap[2];
        double y = Math.toRadians(STATES.containsKey(p.getId()) ? STATES.get(p.getId()).yaw : p.yBodyRot);
        double shift = (Double) ap[3];
        ps.translate(-Math.sin(y) * shift * pr, 0.75 + (1 - pr) * 1.3, Math.cos(y) * shift * pr);
        ps.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        ps.scale(-0.025f, -0.025f, 0.025f);
        var font = mc.font;
        Component name = e.getContent();
        float x = -font.width(name) / 2f;
        int bg = (int) (mc.options.getBackgroundOpacity(0.25f) * 255f) << 24;
        var mat = ps.last().pose();
        font.drawInBatch(name, x, 0, 0x20FFFFFF, false, mat, e.getMultiBufferSource(),
                Font.DisplayMode.SEE_THROUGH, bg, e.getPackedLight());
        font.drawInBatch(name, x, 0, -1, false, mat, e.getMultiBufferSource(), Font.DisplayMode.NORMAL, 0, e.getPackedLight());
        ps.popPose();
    }

    @SubscribeEvent
    public static void onRenderPost(RenderPlayerEvent.Post e) {
        APPLIED.remove(e.getEntity().getId());
        restoreVehicle(e.getEntity());
        float[] r = SAVED.remove(e.getEntity().getId());
        if (r == null) return;
        Player p = e.getEntity();
        p.yBodyRot = r[0];
        p.yBodyRotO = r[1];
        p.yHeadRot = r[2];
        p.yHeadRotO = r[3];
        p.setXRot(r[4]);
        p.xRotO = r[5];
        e.getPoseStack().popPose();
    }

    private static Field vehicleField;
    private static boolean vehicleFailed;

    /**
     * Ресурспак FA+Player (EMF) сажает модель, пока {@code isPassenger()}, — на каталке ноги задирались вверх, руки
     * вперёд. На время отрисовки (Pre → Post) клиентская ссылка на транспорт снимается, потом возвращается.
     */
    private static void hideVehicle(Player p) {
        if (vehicleFailed) return;
        try {
            if (vehicleField == null)
                vehicleField = ObfuscationReflectionHelper.findField(Entity.class, "f_19824_");
            Entity v = (Entity) vehicleField.get(p);
            if (v == null) return;
            HIDDEN_VEHICLE.put(p.getId(), v);
            vehicleField.set(p, null);
            // Без транспорта и без земли под ногами модель (FA+Player) играет падение — «полёт». Лежит: на земле, без шага.
            HIDDEN_GROUND.put(p.getId(), new float[]{p.onGround() ? 1f : 0f, p.walkAnimation.speed()});
            p.setOnGround(true);
            p.walkAnimation.setSpeed(0f);
        } catch (Exception ex) {
            vehicleFailed = true;
            RpMedicine.LOGGER.warn("RP Medicine: не удалось снять каталку на время отрисовки: {}", ex.toString());
        }
    }

    private static void restoreVehicle(Player p) {
        Entity v = HIDDEN_VEHICLE.remove(p.getId());
        if (v == null) return;
        float[] g = HIDDEN_GROUND.remove(p.getId());
        if (g != null) {
            p.setOnGround(g[0] > 0);
            p.walkAnimation.setSpeed(g[1]);
        }
        try {
            if (vehicleField.get(p) == null) vehicleField.set(p, v);
        } catch (Exception ex) {
            RpMedicine.LOGGER.warn("RP Medicine: не удалось вернуть каталку после отрисовки: {}", ex.toString());
        }
    }

    private static Field swimAmount, swimAmountO;
    private static boolean swimFailed;

    /** Ванильный наклон плавания (LivingEntity.swimAmount) — в ноль: иначе модель наклоняется ещё и ванилью. */
    private static void clearSwim(Player p) {
        if (swimFailed) return;
        try {
            if (swimAmount == null) {
                swimAmount = ObfuscationReflectionHelper.findField(LivingEntity.class, "f_20931_");
                swimAmountO = ObfuscationReflectionHelper.findField(LivingEntity.class, "f_20932_");
            }
            swimAmount.setFloat(p, 0f);
            swimAmountO.setFloat(p, 0f);
        } catch (Exception ex) {
            swimFailed = true;
            RpMedicine.LOGGER.warn("RP Medicine: не удалось сбросить наклон плавания: {}", ex.toString());
        }
    }

    private static float lerpDeg(float from, float to, float t) {
        float d = ((to - from) % 360f + 540f) % 360f - 180f;
        return from + d * t;
    }
}
