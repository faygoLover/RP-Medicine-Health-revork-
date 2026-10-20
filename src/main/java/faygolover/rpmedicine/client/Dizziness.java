package faygolover.rpmedicine.client;

import com.mojang.math.Axis;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.network.SelfView;
import faygolover.rpmedicine.network.SpinPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Кружение, как в MGS3: быстро крутишь персонажа — мышью в мире или модельку в инвентаре (тащить мышью, можно
 * раскрутить броском) — кружится голова, потом тошнит. Обороты считает клиент; на сервер уходит пакет, только когда
 * дошёл до порога (пороги и спад приходят с сервера в {@link SelfView}). Что дальше — {@code VanillaEffects.onSpin}.
 */
@Mod.EventBusSubscriber(modid = RpMedicine.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class Dizziness {
    private Dizziness() {}

    /** Больше этого за тик не считаем: телепорт и резкий разворот — не кружение. */
    private static final float MAX_DEG_PER_TICK = 90f;
    /** Моделька: градусов на пиксель перетаскивания, трение раскрутки (в секунду), предел скорости. */
    private static final float DOLL_DEG_PER_PX = 3f;
    private static final float DOLL_FRICTION = 1.5f;
    private static final float DOLL_MAX_SPEED = 2000f;

    private static double turns;
    private static float lastYaw = Float.NaN;
    private static LocalPlayer lastPlayer;
    private static boolean dizzySent;
    private static int resendTicks;

    private static float dollYaw;
    private static float dollYawCounted;
    private static float dollSpeed;
    private static boolean dragging;
    private static double lastDragX;
    private static long lastDragNanos;
    private static long lastFrameNanos;
    private static boolean inScreenRender;
    private static boolean pushed;

    /** Шаг клиента: накопить обороты (до раскачки прицела) и отправить пакет на пороге. */
    static void tick(Minecraft mc, LocalPlayer p, SelfView v) {
        if (p != lastPlayer) {
            lastPlayer = p;
            lastYaw = Float.NaN;
        }
        double deg = 0;
        if (!Float.isNaN(lastYaw) && mc.screen == null) deg += Math.min(MAX_DEG_PER_TICK, Math.abs(Mth.wrapDegrees(p.getYRot() - lastYaw)));
        deg += Math.abs(dollYaw - dollYawCounted);
        dollYawCounted = dollYaw;
        if (!(mc.screen instanceof InventoryScreen)) resetDoll();

        if (v.spinDizzy <= 0 || v.isDown() || p.isCreative() || p.isSpectator() || p.isSleeping()) {
            turns = 0;
            dizzySent = false;
            return;
        }
        turns = Math.max(0, turns + deg / 360.0 - v.spinDecay / 100.0 / 20.0);
        double dizzyAt = v.spinDizzy / 10.0;
        double vomitAt = Math.max(dizzyAt, v.spinVomit / 10.0);
        if (resendTicks > 0) resendTicks--;
        if (turns >= vomitAt) {
            Network.sendToServer(new SpinPacket(SpinPacket.VOMIT));
            turns = 0;
            dizzySent = false;
        } else if (turns >= dizzyAt) {
            // Крутится и дальше — напомнить серверу раз в 3 секунды, чтобы голова не перестала кружиться.
            if (!dizzySent || resendTicks == 0) {
                Network.sendToServer(new SpinPacket(SpinPacket.DIZZY));
                dizzySent = true;
                resendTicks = 60;
            }
        } else if (turns < dizzyAt * 0.5) {
            dizzySent = false;
        }
    }

    /** Точка отсчёта — после раскачки прицела: свою раскачку не считаем. */
    static void afterSway(LocalPlayer p) {
        lastYaw = p.getYRot();
    }

    private static void resetDoll() {
        dollYaw = dollYawCounted = 0;
        dollSpeed = 0;
        dragging = false;
    }

    // ---------------------------------------------------------------- моделька в инвентаре

    private static boolean overDoll(InventoryScreen s, double x, double y) {
        int left = s.getGuiLeft(), top = s.getGuiTop();
        return x >= left + 26 && x < left + 77 && y >= top + 8 && y < top + 78;
    }

    @SubscribeEvent
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre e) {
        if (e.getButton() != 0 || !(e.getScreen() instanceof InventoryScreen s)) return;
        if (!s.getMenu().getCarried().isEmpty() || !overDoll(s, e.getMouseX(), e.getMouseY())) return;
        // Над моделькой стоят кнопки других модов (Curios, Cosmetic Armor) — клик по кнопке им, не раскрутке.
        if (s.getChildAt(e.getMouseX(), e.getMouseY()).isPresent()) return;
        dragging = true;
        dollSpeed = 0;
        lastDragX = e.getMouseX();
        lastDragNanos = System.nanoTime();
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMouseDragged(ScreenEvent.MouseDragged.Pre e) {
        if (!dragging || !(e.getScreen() instanceof InventoryScreen)) return;
        long now = System.nanoTime();
        float d = (float) (e.getMouseX() - lastDragX) * DOLL_DEG_PER_PX;
        float dt = Math.max(1e-3f, (now - lastDragNanos) / 1e9f);
        dollYaw += d;
        // Скорость броска — сглаженная: отпустил на ходу — моделька докручивается сама.
        dollSpeed = Mth.clamp(dollSpeed * 0.5f + d / dt * 0.5f, -DOLL_MAX_SPEED, DOLL_MAX_SPEED);
        lastDragX = e.getMouseX();
        lastDragNanos = now;
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre e) {
        if (!dragging || e.getButton() != 0) return;
        dragging = false;
        // Остановил мышь и только потом отпустил — без докрутки.
        if (System.nanoTime() - lastDragNanos > 80_000_000L) dollSpeed = 0;
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre e) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0 ? 0 : Math.min(0.1f, (now - lastFrameNanos) / 1e9f);
        lastFrameNanos = now;
        if (!(e.getScreen() instanceof InventoryScreen)) return;
        inScreenRender = true;
        if (!dragging && dollSpeed != 0) {
            dollYaw += dollSpeed * dt;
            dollSpeed *= (float) Math.exp(-DOLL_FRICTION * dt);
            if (Math.abs(dollSpeed) < 5) dollSpeed = 0;
        }
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post e) {
        inScreenRender = false;
    }

    /** Моделька в инвентаре рисуется внутри отрисовки экрана: там и поворачиваем её вокруг вертикали. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> e) {
        if (!inScreenRender || dollYaw == 0 || e.getEntity() != Minecraft.getInstance().player) return;
        e.getPoseStack().pushPose();
        e.getPoseStack().mulPose(Axis.YP.rotationDegrees(dollYaw % 360f));
        pushed = true;
    }

    @SubscribeEvent
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> e) {
        if (!pushed || e.getEntity() != Minecraft.getInstance().player) return;
        e.getPoseStack().popPose();
        pushed = false;
    }
}
