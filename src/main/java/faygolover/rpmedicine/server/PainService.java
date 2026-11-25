package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.StepResult;
import faygolover.rpmedicine.medcard.MedcardService;
import faygolover.rpmedicine.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

/**
 * Боль как поведение на сервере (docs/19_pain.md): прострел сбивает действие (лук, еда, питьё, щит, лечение),
 * обрывает бег, дёргает камеру и даёт вскрик; стон от сильной боли слышен рядом. Решает ядро ({@code core/PainEffects}),
 * здесь — только последствия в мире.
 */
public final class PainService {
    private PainService() {}

    public static void onStep(ServerPlayer sp, MedicalState m, StepResult r) {
        MedicalSettings s = MedicalSettings.get();
        if (r.has(StepResult.Event.PAIN_FLINCH)) flinch(sp, m, s);
        else if (r.has(StepResult.Event.PAIN_MOAN) && Feedback.voiceReady(sp, 60))
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    MedcardService.voice(sp, ModSounds.PAIN_MOAN, ModSounds.PAIN_MOAN_F), SoundSource.VOICE,
                    (float) s.painMoanVolume, 0.95f + sp.getRandom().nextFloat() * 0.1f);
    }

    private static void flinch(ServerPlayer sp, MedicalState m, MedicalSettings s) {
        // Камера вздрагивает, как от удара, — только у самого игрока (без урона и красной вспышки у других).
        sp.connection.send(new ClientboundHurtAnimationPacket(sp.getId(), sp.getRandom().nextFloat() * 360f));
        if (sp.isSprinting()) sp.setSprinting(false);
        boolean interrupted = false;
        // Натянутый лук, еда, питьё, поднятый щит — сбивается.
        if (sp.isUsingItem()) {
            sp.stopUsingItem();
            interrupted = true;
        }
        // Лечение, которое медик сам делает, сбивается тоже.
        if (ActionManager.isBusy(sp)) {
            ActionManager.cancel(sp, null);
            interrupted = true;
        }
        if (interrupted) sp.displayClientMessage(Component.translatable("rpmedicine.msg.pain_flinch").withStyle(ChatFormatting.RED), true);
        if (Feedback.voiceReady(sp, 40))
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    MedcardService.voice(sp, ModSounds.PAIN_FLINCH, ModSounds.PAIN_FLINCH_F), SoundSource.VOICE,
                    0.9f, 0.95f + sp.getRandom().nextFloat() * 0.1f);
    }
}
