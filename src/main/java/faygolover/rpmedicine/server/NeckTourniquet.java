package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;

/**
 * Жгут на шею (замечание 35, решение брата 13.10.2026). Только медицина 10. Другому — если он без сознания
 * (обморок, нокдаун, клиническая смерть), зафиксирован на столе или связан (Cuffed). Себе — только перетащив жгут
 * в слот головы. Снять может любой (панель осмотра, голова, «Снять жгут»). Что жгут делает — {@code Physiology}.
 */
public final class NeckTourniquet {
    private NeckTourniquet() {}

    /** null — можно наложить; иначе ключ отказа. */
    public static String refusal(ServerPlayer actor, LivingEntity target) {
        MedicalSettings s = MedicalSettings.get();
        if (Medical.medicineLevel(actor) < s.neckTourniquetLevel) return "rpmedicine.refuse.neck_level";
        if (actor == target) return "rpmedicine.refuse.neck_self";
        MedicalState m = Medical.state(target);
        if (m == null) return "rpmedicine.refuse.neck_target";
        if (m.down != MedicalState.Down.NONE || m.restrained || Integrations.cuffed(target)) return null;
        return "rpmedicine.refuse.neck_target";
    }

    /** Можно ли положить жгут в слот головы (и на клиенте — по уровню, который прислал сервер). */
    public static boolean canWear(Player p) {
        int level;
        if (p.level().isClientSide) {
            Integer l = net.minecraftforge.fml.DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                    () -> () -> (int) faygolover.rpmedicine.client.ClientState.self.medLevel);
            level = l == null ? 0 : l;
        } else {
            level = Medical.medicineLevel(p);
        }
        return level >= MedicalSettings.get().neckTourniquetLevel;
    }

    /** Каждый тик игрока: жгут в слоте головы — затянут на шее, предмет уходит из слота. */
    public static void tickHeadSlot(ServerPlayer sp) {
        ItemStack head = sp.getItemBySlot(EquipmentSlot.HEAD);
        boolean cat = head.is(ModItems.TOURNIQUET.get());
        if (!cat && !head.is(ModItems.ESMARCH.get())) return;
        MedicalState m = Medical.state(sp);
        if (m == null) return;
        if (m.neckTourniquet != BodyPartState.Tourniquet.NONE || !canWear(sp)) {
            // Уже затянут или уровня нет — вернуть жгут в инвентарь.
            ItemStack back = head.copy();
            sp.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            if (!sp.getInventory().add(back)) sp.drop(back, false);
            return;
        }
        head.shrink(1);
        sp.setItemSlot(EquipmentSlot.HEAD, head.isEmpty() ? ItemStack.EMPTY : head);
        m.neckTourniquet = cat ? BodyPartState.Tourniquet.CAT : BodyPartState.Tourniquet.ESMARCH;
        m.neckTourniquetSeconds = 0;
        Medical.changed(sp);
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), ModSounds.TOURNIQUET.get(), SoundSource.PLAYERS, 0.8f, 1.0f);
        faygolover.rpmedicine.stats.StatsService.event(sp, "neck_tourniquet", "self");
        sp.displayClientMessage(Component.translatable("rpmedicine.msg.neck_self").withStyle(ChatFormatting.DARK_RED), true);
    }
}
