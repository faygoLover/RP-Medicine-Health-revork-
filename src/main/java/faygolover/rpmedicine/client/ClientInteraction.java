package faygolover.rpmedicine.client;

import faygolover.rpmedicine.network.SelfView;
import net.minecraft.client.Minecraft;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import faygolover.rpmedicine.entity.BodyStubEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Клиентская половина ограничений рук: те же множители, что на сервере, чтобы не было рассинхрона. */
public final class ClientInteraction {
    private ClientInteraction() {}

    private static boolean isSelf(Entity e) {
        return e == Minecraft.getInstance().player;
    }

    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (!isSelf(event.getEntity())) return;
        SelfView v = ClientState.self;
        if (v.isDown()) {
            event.setNewSpeed(0);
            return;
        }
        if (v.breakSpeedPct < 100) event.setNewSpeed(event.getNewSpeed() * Math.max(0, v.breakSpeedPct) / 100f);
    }

    public static void onUseStart(LivingEntityUseItemEvent.Start event) {
        if (!isSelf(event.getEntity())) return;
        SelfView v = ClientState.self;
        if (v.isDown()) {
            event.setCanceled(true);
            return;
        }
    }

    /** Замедление использования своей рукой (для откатов тиков в {@code InteractionHandler.onUseTick}). */
    public static double useTimeFactor(Player p) {
        return isSelf(p) ? Math.max(1.0, ClientState.self.useTimePct / 100.0) : 1.0;
    }


    /**
     * Запрет прыжка: если прыжок всё-таки случился (автопрыжок, лестница, рывок спринта), гасим и подъём,
     * и толчок вперёд — иначе со сломанной ногой оставался «микрорывок».
     */
    public static void onJump(Player p) {
        if (!isSelf(p) || !ClientState.self.noJump) return;
        var v = p.getDeltaMovement();
        double x = v.x;
        double z = v.z;
        if (p.isSprinting()) {
            float yaw = p.getYRot() * ((float) Math.PI / 180F);
            x += Mth.sin(yaw) * 0.2F;
            z -= Mth.cos(yaw) * 0.2F;
        }
        p.setDeltaMovement(x, Math.min(0, v.y), z);
        p.setSprinting(false);
    }

    /** Лежачий ли (для СЛР пустой рукой на клиенте). */
    public static boolean isDowned(Entity e) {
        return e instanceof BodyStubEntity || ClientState.DOWNED.contains(e.getId());
    }

    /** Тащит ли своего игрока волоком (клиент узнаёт из SelfView; пассажиров при волоке нет). */
    public static boolean carryingSelf() {
        return ClientState.self.carrying;
    }

    public static boolean armsDisabled() {
        return ClientState.self.armsDisabled;
    }
}
