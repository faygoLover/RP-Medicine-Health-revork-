package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.PainEffects;
import faygolover.rpmedicine.core.StepResult;
import faygolover.rpmedicine.medcard.MedcardService;
import faygolover.rpmedicine.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.level.BlockEvent;

/**
 * Боль как поведение на сервере (docs/19_pain.md): прострел сбивает действие (лук, еда, питьё, щит, лечение),
 * обрывает бег, дёргает камеру и даёт вскрик; стон — когда игрок нагружает больную часть тела: ноги (шаг физиологии,
 * событие {@code PAIN_MOAN}) и руку (удар, сломанный блок, предмет в руке — здесь). Решает ядро ({@code core/PainEffects}).
 */
public final class PainService {
    private PainService() {}

    public static void onStep(ServerPlayer sp, MedicalState m, StepResult r) {
        if (r.has(StepResult.Event.PAIN_FLINCH)) flinch(sp);
        else if (r.has(StepResult.Event.PAIN_MOAN)) moan(sp);
    }

    // ------------------------------------------------------------------ рука

    public static void onAttack(AttackEntityEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer sp) handUsed(sp, InteractionHand.MAIN_HAND);
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.isCanceled() && event.getPlayer() instanceof ServerPlayer sp) handUsed(sp, InteractionHand.MAIN_HAND);
    }

    public static void onUseStart(LivingEntityUseItemEvent.Start event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer sp) handUsed(sp, sp.getUsedItemHand());
    }

    /** Действие рукой: если она болит, игрок может застонать. */
    private static void handUsed(ServerPlayer sp, InteractionHand hand) {
        MedicalState m = Medical.state(sp);
        if (m == null) return;
        boolean right = (sp.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        double chance = PainEffects.moanChance(m, right ? BodyPart.RIGHT_ARM : BodyPart.LEFT_ARM, MedicalSettings.get());
        if (chance > 0 && sp.getRandom().nextDouble() < chance) moan(sp);
    }

    // ------------------------------------------------------------------ звук и прострел

    private static void moan(ServerPlayer sp) {
        if (!Feedback.voiceReady(sp, 60)) return;
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                MedcardService.voice(sp, ModSounds.PAIN_MOAN, ModSounds.PAIN_MOAN_F), SoundSource.VOICE,
                (float) MedicalSettings.get().painMoanVolume, 0.95f + sp.getRandom().nextFloat() * 0.1f);
    }

    private static void flinch(ServerPlayer sp) {
        // Камера вздрагивает, как от удара, — только у самого игрока (без урона и красной вспышки у других).
        sp.connection.send(new ClientboundHurtAnimationPacket(sp.getId(), sp.getRandom().nextFloat() * 360f));
        if (sp.isSprinting()) sp.setSprinting(false);
        boolean interrupted = false;
        // Натянутый лук, еда, питьё, поднятый щит — сбивается.
        if (sp.isUsingItem()) {
            sp.stopUsingItem();
            interrupted = true;
        }
        // Лечение, которое игрок сам делает, сбивается тоже.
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
