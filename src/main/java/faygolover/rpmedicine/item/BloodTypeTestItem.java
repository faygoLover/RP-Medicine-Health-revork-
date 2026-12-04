package faygolover.rpmedicine.item;

import faygolover.rpmedicine.capability.MedicalNbt;
import faygolover.rpmedicine.core.BloodType;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.server.ActionManager;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import faygolover.rpmedicine.server.RpClock;

/**
 * Экспресс-тест группы крови (Ж15, решение Алекса 03.11): тест в одной руке, пробирка крови или пакет крови (запрос
 * 03.12: пакет после теста подписан группой) в другой, ПКМ — около
 * 20 секунд, и тест «(использован)» с группой крови в описании. Без даты, пациента и врача; в медкарту сам не
 * пишется — медик вносит руками. Пробирка остаётся (на тест нужна капля). Навык не нужен.
 */
public class BloodTypeTestItem extends Item {
    private static final String RESULT = "BloodType";
    /** Сколько идёт тест, тиков. */
    private static final int TICKS = 20 * 20;

    public BloodTypeTestItem(Properties props) {
        super(props);
    }

    /** Использован: в теге — группа (или «не определилась», если у пациента её нет). */
    public static boolean used(ItemStack st) {
        return st.hasTag() && st.getTag().contains(RESULT);
    }

    @Override
    public Component getName(ItemStack st) {
        Component name = super.getName(st);
        return used(st) ? Component.translatable("item.rpmedicine.blood_type_test.used", name) : name;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack test = player.getItemInHand(hand);
        if (used(test)) return InteractionResultHolder.pass(test);
        if (level.isClientSide) return InteractionResultHolder.consume(test);
        ServerPlayer sp = (ServerPlayer) player;
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack sample = sp.getItemInHand(other);
        if (sample.is(ModItems.BLOOD_BAG.get()) && BloodBagItem.type(sample) != null) {
            if (Medical.isDown(sp) || ActionManager.isBusy(sp)) return InteractionResultHolder.consume(test);
            ActionManager.start(new TestAction(sp, hand, sample.copy()));
            return InteractionResultHolder.consume(test);
        }
        if (!sample.is(ModItems.BLOOD_SAMPLE.get()) || !sample.hasTag() || !sample.getTag().contains("Medical")) {
            sp.displayClientMessage(Component.translatable("rpmedicine.blood_test.need_sample").withStyle(ChatFormatting.YELLOW), true);
            return InteractionResultHolder.consume(test);
        }
        if (BloodSampleItem.spoiled(sample, RpClock.now(level))) {
            sp.displayClientMessage(Component.translatable("rpmedicine.lab.spoiled").withStyle(ChatFormatting.YELLOW), true);
            return InteractionResultHolder.consume(test);
        }
        if (Medical.isDown(sp) || ActionManager.isBusy(sp)) return InteractionResultHolder.consume(test);
        ActionManager.start(new TestAction(sp, hand, sample.copy()));
        return InteractionResultHolder.consume(test);
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (used(st)) {
            String type = st.getTag().getString(RESULT);
            tooltip.add(Component.translatable("rpmedicine.blood_test.result",
                    type.isEmpty() ? Component.translatable("rpmedicine.blood_test.unknown") : Component.literal(type))
                    .withStyle(ChatFormatting.WHITE));
        }
    }

    /** Тест идёт: тест и пробирка в руках до конца. */
    static final class TestAction extends ActionManager.TimedAction {
        private final InteractionHand hand;
        private final ItemStack sample;

        TestAction(ServerPlayer actor, InteractionHand hand, ItemStack sample) {
            super(actor, TICKS);
            this.hand = hand;
            this.sample = sample;
        }

        @Override
        public String label() {
            return "rpmedicine.action.blood_test";
        }

        @Override
        public ItemStack icon() {
            return new ItemStack(ModItems.BLOOD_TYPE_TEST.get());
        }

        @Override
        public boolean slowsActor() {
            return false;
        }

        @Override
        public String checkContinue() {
            ItemStack test = actor.getItemInHand(hand);
            ItemStack other = actor.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            if (!test.is(ModItems.BLOOD_TYPE_TEST.get()) || used(test) || !ItemStack.isSameItemSameTags(other, sample))
                return "rpmedicine.action.item_changed";
            return null;
        }

        @Override
        public void complete() {
            ItemStack test = actor.getItemInHand(hand);
            BloodType type;
            if (sample.is(ModItems.BLOOD_BAG.get())) {
                type = BloodBagItem.type(sample);
                BloodBagItem.reveal(actor.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND));
            } else {
                MedicalState m = new MedicalState(MedicalSettings.get());
                MedicalNbt.read(m, sample.getTag().getCompound("Medical"), MedicalSettings.get());
                type = m.bloodType;
            }
            // Один тест из стопки — использованный, отдельно.
            ItemStack done = new ItemStack(ModItems.BLOOD_TYPE_TEST.get());
            done.getOrCreateTag().putString(RESULT, type != null ? type.label : "");
            if (test.getCount() == 1) {
                actor.setItemInHand(hand, done);
            } else {
                test.shrink(1);
                if (!actor.getInventory().add(done)) actor.drop(done, false);
            }
            actor.displayClientMessage(Component.translatable("rpmedicine.blood_test.done",
                    type != null ? Component.literal(type.label) : Component.translatable("rpmedicine.blood_test.unknown")), true);
        }
    }
}
