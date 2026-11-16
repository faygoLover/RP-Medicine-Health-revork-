package faygolover.rpmedicine.server;

import faygolover.rpcore.api.event.RpCharacterWipeEvent;
import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.medcard.MedcardService;
import faygolover.rpmedicine.medcard.MedcardStore;
import net.minecraft.server.level.ServerPlayer;
import faygolover.rpmedicine.stats.StatsService;

/** Вайп персонажа по слову ГМа: тело как у нового игрока, новая группа крови, старая медкарта уходит в архив. */
public final class CharacterWipeService {
    private CharacterWipeService() {}

    public static void onWipe(RpCharacterWipeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        MedicalData d = Medical.data(sp);
        if (d == null) return;
        boolean wasDown = d.state.isDown();
        d.state.copyFrom(new MedicalState(MedicalSettings.get()));
        d.state.bloodType = null;
        d.lastHitBy = null;
        MedcardStore.archive(sp.server, sp.getUUID());
        BloodService.onLogin(sp);
        MedcardService.onLogin(sp);
        if (wasDown) DownedService.onWokeUp(sp);
        StatsService.event(sp, "wipe", "");
        Medical.changed(sp);
    }
}
