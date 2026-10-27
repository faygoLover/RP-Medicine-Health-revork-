package faygolover.rpmedicine.item;

import faygolover.rpmedicine.entity.MedCartEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.RegistryObject;

/** Кресло или каталка в руке: ПКМ по полу — поставить (лицом туда, куда смотришь). Забрать — Shift+ПКМ пустой рукой. */
public class MedCartItem extends Item {
    private final RegistryObject<EntityType<MedCartEntity>> type;

    public MedCartItem(Properties props, RegistryObject<EntityType<MedCartEntity>> type) {
        super(props);
        this.type = type;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        if (ctx.getClickedFace() != Direction.UP || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty())
            return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        MedCartEntity cart = type.get().create(level);
        if (cart == null) return InteractionResult.FAIL;
        Vec3 at = ctx.getClickLocation();
        float yaw = ctx.getPlayer() != null ? ctx.getPlayer().getYRot() : 0f;
        cart.moveTo(at.x, at.y, at.z, yaw, 0);
        if (!level.noCollision(cart, cart.getBoundingBox())) return InteractionResult.FAIL;
        level.addFreshEntity(cart);
        if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
