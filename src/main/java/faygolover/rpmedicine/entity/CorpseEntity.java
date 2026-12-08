package faygolover.rpmedicine.entity;

import faygolover.rpcore.api.BaggableBody;
import faygolover.rpmedicine.core.Autopsy;
import faygolover.rpmedicine.hospital.HospitalService;
import faygolover.rpmedicine.registry.ModEntities;
import faygolover.rpmedicine.server.ButcherService;
import faygolover.rpmedicine.server.CarryService;
import faygolover.rpmedicine.server.OldCorpses;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Труп игрока: то же тело, что заглушка вышедшего (состояние, вещи, скин, волок, койка, каталка), но без физиологии и
 * без связи с владельцем, который уже возродился. Урона не получает и сам не пропадает: убирает ведущий
 * ({@link #removeByGm}), вещи при этом выпадают. Появляется в {@code server/CorpseService}.
 */
public class CorpseEntity extends BodyStubEntity implements BaggableBody {
    private static final EntityDataAccessor<Boolean> HANGING = SynchedEntityData.defineId(CorpseEntity.class, EntityDataSerializers.BOOLEAN);
    private Autopsy.Death death = new Autopsy.Death("unknown", 0);
    @Nullable
    private BlockPos hookPos;
    private int butcherStage;

    public CorpseEntity(EntityType<? extends CorpseEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(HANGING, false);
    }

    public boolean isHanging() {
        return entityData.get(HANGING);
    }

    @Nullable
    public BlockPos hookPos() {
        return hookPos;
    }

    public void setHookPos(@Nullable BlockPos pos) {
        hookPos = pos;
        entityData.set(HANGING, pos != null);
        setNoGravity(pos != null);
        if (pos != null) {
            setBedPos(null);
            setDeltaMovement(0, 0, 0);
            setPos(pos.getX() + 0.5, pos.getY() - 1.4, pos.getZ() + 0.5);
        }
    }

    public int butcherStage() {
        return butcherStage;
    }

    public void setButcherStage(int stage) {
        butcherStage = stage;
    }

    public static CorpseEntity create(ServerLevel level) {
        return new CorpseEntity(ModEntities.CORPSE.get(), level);
    }

    public Autopsy.Death death() {
        return death;
    }

    public void setDeath(Autopsy.Death d) {
        death = d;
        // Лица не узнать — имени над телом и в чужих подсказках тоже нет.
        if (Autopsy.faceless(state())) setCustomName(null);
    }

    /** Убрать тело: вещи остаются на земле. */
    public void removeByGm() {
        Containers.dropContents(level(), this, inventory());
        for (CurioEntry c : curios) Containers.dropItemStack(level(), getX(), getY(), getZ(), c.stack());
        curios.clear();
        discard();
    }

    @Override
    public boolean canBag() {
        if (hookPos != null) return false;
        if (!inventory().isEmpty()) return false;
        for (CurioEntry c : curios) if (!c.stack().isEmpty()) return false;
        return true;
    }

    @Override
    public Component bagLabel() {
        if (Autopsy.faceless(state())) return Component.translatable("rpmedicine.panel.unknown");
        return ownerName().isEmpty() ? getDisplayName() : Component.literal(ownerName());
    }

    @Override
    public void onBagged() {
        CarryService.dropIfCarried(this);
        discard();
    }

    @Override
    protected void serverTick() {
        if (hookPos != null) {
            if (!ButcherService.isHook(level().getBlockState(hookPos))) {
                setHookPos(null);
            } else {
                setDeltaMovement(0, 0, 0);
                setPos(hookPos.getX() + 0.5, hookPos.getY() - 1.4, hookPos.getZ() + 0.5);
            }
            return;
        }
        HospitalService.tickStub(this);
        // Умер в пустоте: тело остаётся у нижней границы мира, а не проваливается дальше.
        if (getY() < level().getMinBuildHeight()) {
            setNoGravity(true);
            setDeltaMovement(0, 0, 0);
            setPos(getX(), level().getMinBuildHeight(), getZ());
        }
    }

    // ------------------------------------------------------------------ неуязвимость

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean ignoreExplosion() {
        return true;
    }

    /** {@code /kill @e} не убирает тела: только ведущий кнопкой или командой. */
    @Override
    public void kill() {
    }

    @Override
    public void animateHurt(float yaw) {
    }

    @Override
    public void handleDamageEvent(DamageSource source) {
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {
    }

    // ------------------------------------------------------------------ сохранение

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Cause", death.cause());
        tag.putDouble("DiedAt", death.at());
        if (hookPos != null) {
            tag.putInt("HookX", hookPos.getX());
            tag.putInt("HookY", hookPos.getY());
            tag.putInt("HookZ", hookPos.getZ());
        }
        if (butcherStage > 0) tag.putByte("Butcher", (byte) butcherStage);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // Тело мода Corpse, который стоял раньше: те же вещи и владелец, дальше это обычный труп.
        boolean old = OldCorpses.is(tag);
        if (old) tag = OldCorpses.convert(tag, level().getServer());
        super.readAdditionalSaveData(tag);
        if (old) {
            setCustomName(Component.literal(ownerName()));
            setCustomNameVisible(false);
        }
        death = new Autopsy.Death(tag.contains("Cause") ? tag.getString("Cause") : "unknown", tag.getDouble("DiedAt"));
        if (tag.contains("HookX")) setHookPos(new BlockPos(tag.getInt("HookX"), tag.getInt("HookY"), tag.getInt("HookZ")));
        butcherStage = tag.getByte("Butcher");
    }
}
