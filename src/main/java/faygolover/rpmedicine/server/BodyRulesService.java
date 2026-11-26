package faygolover.rpmedicine.server;

import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.event.RpDeathEvent;
import faygolover.rpmedicine.core.BodyRules;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Physiology;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import org.jetbrains.annotations.Nullable;

/**
 * Розетки RP Core 0.17 со стороны тела (запрос 4, RP Boss): правила тела других модов — маска
 * {@link MedicalState#forbidden} для ядра, их живучесть — в воронке урона; событие {@link RpDeathEvent} перед
 * клинической смертью и смертью — отменили, значит смерти не будет и угроза снята.
 */
public final class BodyRulesService {
    private BodyRulesService() {}

    /** Обновить маску запретов (перед шагом и перед раной). Не игроку правил нет. */
    public static void refresh(LivingEntity e, MedicalState m) {
        int mask = 0;
        if (e instanceof Player p) {
            for (int i = 0; i < BodyRules.IDS.size(); i++)
                if (RpCoreAPI.bodyForbids(p, BodyRules.IDS.get(i))) mask |= 1 << i;
        }
        m.forbidden = mask;
    }

    /** Живучесть от правил тела (произведение поставщиков); не игроку — 1. */
    public static double toughness(LivingEntity e) {
        return e instanceof Player p ? RpCoreAPI.bodyToughness(p) : 1.0;
    }

    /**
     * Спросить, можно ли уронить в клиническую смерть или убить. true — слушатель отменил: смерти нет, то, что
     * убивает, снято (сердце, дыхание, кровь до безопасной, мозг, цианид, Обдолбос), исход ведёт слушатель.
     */
    public static boolean averted(ServerPlayer sp, RpDeathEvent.Stage stage, @Nullable DamageSource src, boolean instant) {
        RpDeathEvent ev = new RpDeathEvent(sp, stage, src, instant);
        if (!MinecraftForge.EVENT_BUS.post(ev)) return false;
        MedicalState m = Medical.state(sp);
        if (m == null) return true;
        boolean wasDown = Physiology.avert(m, MedicalSettings.get());
        Medical.changed(sp);
        if (wasDown) DownedService.onWokeUp(sp);
        return true;
    }
}
