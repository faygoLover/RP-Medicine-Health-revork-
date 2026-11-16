package faygolover.rpmedicine.item;

import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import faygolover.rpmedicine.stats.StatsService;
import net.minecraft.world.item.Item;

/**
 * Капсула с цианидом (замечание 9): зажать ПКМ — раскусить. Через полминуты судороги, через минуту настоящая
 * смерть; реанимация не спасает, противоядия нет (решение брата 13.10.2026). Счёт — {@code Physiology}.
 */
public class CyanideCapsuleItem extends Item {
    public CyanideCapsuleItem(Properties props) {
        super(props);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.EAT;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 24;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        MedicalState m = Medical.state(player);
        if (!level.isClientSide && m != null && m.cyanideSeconds >= 0) return InteractionResultHolder.fail(player.getItemInHand(hand));
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (level.isClientSide || !(entity instanceof ServerPlayer sp)) return stack;
        MedicalState m = Medical.state(sp);
        if (m == null || m.cyanideSeconds >= 0) return stack;
        m.cyanideSeconds = 0;
        Medical.changed(sp);
        StatsService.event(sp, "cyanide", "");
        sp.displayClientMessage(Component.translatable("rpmedicine.msg.cyanide_bitten").withStyle(ChatFormatting.DARK_RED), true);
        if (!sp.getAbilities().instabuild) stack.shrink(1);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".what").withStyle(ChatFormatting.GRAY));
    }
}
