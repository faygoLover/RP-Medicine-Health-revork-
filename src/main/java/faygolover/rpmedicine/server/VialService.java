package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.Drug;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.data.ItemRules;
import faygolover.rpmedicine.item.FilledSyringeItem;
import faygolover.rpmedicine.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import faygolover.rpmedicine.network.DrawPacket;
import faygolover.rpmedicine.network.Network;

/**
 * Набор шприцем из флакона (решения, п. 1.16): шприц в руке, флакон во второй — мини-игра (проткнуть пробку,
 * набрать мл). Во флаконе убывают мл, шприц становится набранным. Неопытный объём выбирать не умеет —
 * набирает 0,75–1,25 мл случайно.
 */
public final class VialService {
    private VialService() {}

    private static final Map<UUID, Long> PENDING = new HashMap<>();

    /** Выход игрока: набор из флакона не закончен — забыть. */
    public static void forget(ServerPlayer sp) {
        PENDING.remove(sp.getUUID());
    }

    /** Шприц и флакон в руках — да. */
    public static boolean canDraw(ServerPlayer sp) {
        return sp.getMainHandItem().is(ModItems.SYRINGE.get()) && ModItems.isVial(sp.getOffhandItem());
    }

    public static void start(ServerPlayer sp) {
        ItemStack vial = sp.getOffhandItem();
        Drug d = ItemRules.drugFor(vial);
        if (d == null) return;
        MedicalSettings s = MedicalSettings.get();
        int level = Medical.medicineLevel(sp);
        boolean skilled = level >= s.dosingMinLevel;
        double left = ModItems.remainingMl(vial);
        double per = ModItems.mlPerDose(vial);
        PENDING.put(sp.getUUID(), sp.level().getGameTime());
        float hint = skilled ? (float) Math.min(left, Math.round(hint(d, s) * per * 10) / 10.0) : 0;
        Network.send(sp, new DrawPacket.Request(vial.getHoverName(), label(d, per), (float) left, hint, skilled, level));
    }

    /** Сколько набрать, в стандартных дозах: одна; для капельницы — чтобы держать уровень на время пакета. */
    static double hint(Drug d, MedicalSettings s) {
        if (d.form() == Drug.Form.DRIP) {
            double doses = Math.log(2) / d.halfLife() * s.ivAdditiveDripSeconds;
            return Math.max(0.5, doses);
        }
        return 1.0;
    }

    /** Надпись на флаконе: концентрация (видна всем — это надпись): мг на дозу / мл на дозу. */
    public static Component label(Drug d, double mlPerDose) {
        double mg = d.kinetics().mgPerDose() / Math.max(0.1, mlPerDose);
        if (mg <= 0) return Component.empty();
        String num = mg == Math.rint(mg) ? String.valueOf((long) mg) : String.format(Locale.ROOT, "%.1f", mg).replace('.', ',');
        return Component.translatable("rpmedicine.vial.label", num, Component.translatable("rpmedicine.unit." + d.kinetics().unit()));
    }

    public static void onChoice(ServerPlayer sp, float ml, int misses) {
        Long t = PENDING.remove(sp.getUUID());
        if (t == null || ml <= 0 || sp.level().getGameTime() - t > 20 * 120) return;
        if (!canDraw(sp)) return;
        ItemStack vial = sp.getOffhandItem();
        Drug d = ItemRules.drugFor(vial);
        if (d == null) return;
        double left = ModItems.remainingMl(vial);
        double per = ModItems.mlPerDose(vial);
        // Неопытный набирает на глаз: 0,75–1,25 стандартной дозы.
        double amount = Medical.medicineLevel(sp) >= MedicalSettings.get().dosingMinLevel
                ? ml : (0.75 + sp.getRandom().nextDouble() * 0.5) * per;
        amount = Math.max(0.1, Math.min(left, Math.round(amount * 10) / 10.0));
        if (!sp.getAbilities().instabuild) {
            // Полные флаконы лежат стопкой, а износ общий на стопку — тратим один, остальные в инвентарь
            // (после набора: начатый уже не сложится с ними обратно).
            ItemStack rest = ItemStack.EMPTY;
            if (vial.getCount() > 1) {
                rest = vial.copyWithCount(vial.getCount() - 1);
                vial = vial.copyWithCount(1);
                sp.setItemInHand(InteractionHand.OFF_HAND, vial);
            }
            ModItems.normalizeDoses(vial);
            vial.hurtAndBreak((int) Math.round(amount * 10), sp, p -> {});
            if (!rest.isEmpty() && !sp.getInventory().add(rest)) sp.drop(rest, false);
        }
        ItemStack syringe = sp.getMainHandItem();
        syringe.shrink(1);
        ItemStack filled = FilledSyringeItem.of(d.id(), amount, per);
        if (syringe.isEmpty()) sp.setItemInHand(InteractionHand.MAIN_HAND, filled);
        else if (!sp.getInventory().add(filled)) sp.drop(filled, false);
        sp.displayClientMessage(Component.translatable("rpmedicine.vial.drawn",
                String.format(Locale.ROOT, "%.1f", amount).replace('.', ','), vial.isEmpty() ? Component.empty() : vial.getHoverName())
                .withStyle(ChatFormatting.WHITE), true);
    }
}
