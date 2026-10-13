package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.integration.Integrations;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Жгут на шею (замечание 35, решения брата 13.10.2026). Только медицина 10 и только перетаскиванием жгута на голову
 * в панели медицины (H) — с руки сам на шею не ложится. Себе — без условий. Другому — если он без сознания
 * (обморок, нокдаун, клиническая смерть), зафиксирован на столе или связан (Cuffed). Снять может любой (панель,
 * голова, «Снять жгут»). Что жгут делает — {@code Physiology}.
 */
public final class NeckTourniquet {
    private NeckTourniquet() {}

    /** null — можно наложить; иначе ключ отказа. */
    public static String refusal(ServerPlayer actor, LivingEntity target) {
        if (Medical.medicineLevel(actor) < MedicalSettings.get().neckTourniquetLevel) return "rpmedicine.refuse.neck_level";
        if (actor == target) return null;
        MedicalState m = Medical.state(target);
        if (m == null) return "rpmedicine.refuse.neck_target";
        if (m.down != MedicalState.Down.NONE || m.restrained || Integrations.cuffed(target)) return null;
        return "rpmedicine.refuse.neck_target";
    }
}
