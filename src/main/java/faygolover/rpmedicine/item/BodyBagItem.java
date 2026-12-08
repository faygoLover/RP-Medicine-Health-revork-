package faygolover.rpmedicine.item;

import faygolover.rpcore.api.BaggableBody;
import faygolover.rpmedicine.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Мешок для трупов: ПКМ по пустому трупу ({@link BaggableBody} — {@code rpmedicine:corpse} или
 * {@code rpboss:corpse}) упаковывает его в мешок как предмет; ПКМ по блоку выкладывает тело обратно на землю
 * и возвращает пустой мешок.
 */
public class BodyBagItem extends Item {
    public static final String TAG_CORPSE = "Corpse";
    public static final String TAG_LABEL = "CorpseLabel";

    public BodyBagItem(Properties props) {
        super(props);
    }

    public static boolean hasCorpse(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(TAG_CORPSE, Tag.TAG_COMPOUND);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return hasCorpse(stack) ? 1 : 16;
    }

    @Override
    public Component getName(ItemStack stack) {
        return hasCorpse(stack) ? Component.translatable("item.rpmedicine.body_bag.filled") : super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        if (hasCorpse(stack)) {
            Component label = readLabel(stack);
            if (label != null) {
                tip.add(Component.translatable("rpmedicine.body_bag.inside", label).withStyle(ChatFormatting.GRAY));
            }
            tip.add(Component.translatable("rpmedicine.body_bag.hint_place").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tip.add(Component.translatable("rpmedicine.body_bag.hint_pack").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Nullable
    private static Component readLabel(ItemStack stack) {
        if (!stack.hasTag() || !stack.getTag().contains(TAG_LABEL, Tag.TAG_STRING)) return null;
        try {
            return Component.Serializer.fromJson(stack.getTag().getString(TAG_LABEL));
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Упаковать пустой труп в мешок. Сервер. */
    public static void tryPack(ServerPlayer sp, ItemStack stack, Entity entity, BaggableBody body) {
        if (hasCorpse(stack)) {
            sp.displayClientMessage(Component.translatable("rpmedicine.body_bag.already_full").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!body.canBag()) {
            sp.displayClientMessage(Component.translatable("rpmedicine.body_bag.not_empty").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        CompoundTag entityTag = new CompoundTag();
        if (!entity.save(entityTag)) return;
        entityTag.remove("Pos");
        entityTag.remove("Motion");
        entityTag.remove("Rotation");
        entityTag.remove("UUID");
        entityTag.remove("Passengers");
        entityTag.remove("Leash");
        entityTag.remove("NoGravity");
        entityTag.remove("Bed");
        entityTag.remove("HookX");
        entityTag.remove("HookY");
        entityTag.remove("HookZ");

        Component label = body.bagLabel();
        body.onBagged();

        ItemStack filled = new ItemStack(ModItems.BODY_BAG.get());
        CompoundTag tag = filled.getOrCreateTag();
        tag.put(TAG_CORPSE, entityTag);
        if (label != null) tag.putString(TAG_LABEL, Component.Serializer.toJson(label));

        if (stack.getCount() == 1) {
            sp.setItemInHand(InteractionHand.MAIN_HAND, filled);
        } else {
            stack.shrink(1);
            if (!sp.getInventory().add(filled)) sp.drop(filled, false);
        }
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.9f, 0.85f);
    }

    /** Выложить труп обратно на землю и вернуть пустой мешок. */
    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        ItemStack stack = ctx.getItemInHand();
        if (!hasCorpse(stack)) return InteractionResult.PASS;
        Level level = ctx.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel sl)) return InteractionResult.PASS;
        CompoundTag entityTag = stack.getTag().getCompound(TAG_CORPSE).copy();
        Optional<Entity> opt = EntityType.create(entityTag, sl);
        if (opt.isEmpty()) return InteractionResult.FAIL;

        Entity e = opt.get();
        Direction face = ctx.getClickedFace();
        Vec3 hit = ctx.getClickLocation();
        BlockPos place = ctx.getClickedPos().relative(face);
        double x = face == Direction.UP ? hit.x : place.getX() + 0.5;
        double y = face == Direction.UP ? hit.y : place.getY();
        double z = face == Direction.UP ? hit.z : place.getZ() + 0.5;
        float yaw = ctx.getPlayer() != null ? ctx.getPlayer().getYRot() : 0f;
        e.moveTo(x, y, z, yaw, 0f);
        if (e instanceof LivingEntity le) {
            le.setYBodyRot(yaw);
            le.setYHeadRot(yaw);
        }
        sl.addFreshEntity(e);

        stack.removeTagKey(TAG_CORPSE);
        stack.removeTagKey(TAG_LABEL);
        if (stack.hasTag() && stack.getTag().isEmpty()) stack.setTag(null);
        sl.playSound(null, place, SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.9f, 0.85f);
        return InteractionResult.CONSUME;
    }
}
