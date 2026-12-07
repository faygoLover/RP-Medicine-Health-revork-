package faygolover.rpmedicine.client.render;

import faygolover.rpmedicine.client.ClientState;
import faygolover.rpmedicine.config.ClientConfig;
import faygolover.rpmedicine.core.BodyPart;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.event.RenderPlayerEvent;

/**
 * Отсутствующая конечность не рисуется на модели игрока (ТЗ третьего этапа, п. 12); если отнята только часть, остаток
 * рисует {@link StumpLayer}. Протез рисуется как обычная конечность. Отключается в клиентских настройках.
 */
public final class MissingLimbs {
    private MissingLimbs() {}

    /** Чего нет у игрока (биты {@link BodyPart}); 0 — всё на месте или показ выключен. */
    static int mask(Player p) {
        return ClientConfig.SHOW_MISSING_LIMBS.get() ? ClientState.MISSING_LIMBS.getOrDefault(p.getId(), 0) : 0;
    }

    /** Чехлы под одежду на протезах игрока. */
    static int sleeves(Player p) {
        return ClientState.SLEEVES.getOrDefault(p.getId(), 0);
    }

    /** Первая отнятая часть от туловища: 0 — вся конечность, 1 и 2 — по локоть и кисть (колено и стопа), −1 — цела. */
    static int firstGone(int mask, BodyPart.Side side, boolean arm) {
        for (BodyPart p : arm ? BodyPart.arm(side) : BodyPart.leg(side)) if ((mask & 1 << p.ordinal()) != 0) return p.pos;
        return -1;
    }

    public static void onRenderPre(RenderPlayerEvent.Pre e) {
        int mask = mask(e.getEntity());
        if (mask != 0) hide(e.getRenderer().getModel(), mask);
    }

    static void hide(PlayerModel<?> model, int mask) {
        if (firstGone(mask, BodyPart.Side.RIGHT, true) >= 0 || faygolover.rpmedicine.core.Limbs.prosthesisCode(mask, BodyPart.Side.RIGHT, true) != 0) {
            model.rightArm.visible = false;
            model.rightSleeve.visible = false;
        }
        if (firstGone(mask, BodyPart.Side.LEFT, true) >= 0 || faygolover.rpmedicine.core.Limbs.prosthesisCode(mask, BodyPart.Side.LEFT, true) != 0) {
            model.leftArm.visible = false;
            model.leftSleeve.visible = false;
        }
        if (firstGone(mask, BodyPart.Side.RIGHT, false) >= 0 || faygolover.rpmedicine.core.Limbs.prosthesisCode(mask, BodyPart.Side.RIGHT, false) != 0) {
            model.rightLeg.visible = false;
            model.rightPants.visible = false;
        }
        if (firstGone(mask, BodyPart.Side.LEFT, false) >= 0 || faygolover.rpmedicine.core.Limbs.prosthesisCode(mask, BodyPart.Side.LEFT, false) != 0) {
            model.leftLeg.visible = false;
            model.leftPants.visible = false;
        }
    }

    public static void onRenderPost(RenderPlayerEvent.Post e) {
        Integer mask = ClientState.MISSING_LIMBS.get(e.getEntity().getId());
        if (mask == null || mask == 0) return;
        PlayerModel<AbstractClientPlayer> model = e.getRenderer().getModel();
        model.rightArm.visible = true;
        model.leftArm.visible = true;
        model.rightLeg.visible = true;
        model.leftLeg.visible = true;
        // Слои одежды: видимость задаёт настройка скина при следующей отрисовке.
        model.rightSleeve.visible = true;
        model.leftSleeve.visible = true;
        model.rightPants.visible = true;
        model.leftPants.visible = true;
    }
}
