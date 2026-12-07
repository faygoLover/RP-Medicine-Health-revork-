package faygolover.rpmedicine.entity;

import faygolover.rpmedicine.core.Autopsy;
import faygolover.rpmedicine.hospital.HospitalService;
import faygolover.rpmedicine.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Труп игрока: то же тело, что заглушка вышедшего (состояние, вещи, скин, волок, койка, каталка), но без физиологии и
 * без связи с владельцем, который уже возродился. Урона не получает и сам не пропадает: убирает ведущий
 * ({@link #removeByGm}), вещи при этом выпадают. Появляется в {@code server/CorpseService}.
 */
public class CorpseEntity extends BodyStubEntity {
    private Autopsy.Death death = new Autopsy.Death("unknown", 0);

    public CorpseEntity(EntityType<? extends CorpseEntity> type, Level level) {
        super(type, level);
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
    protected void serverTick() {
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
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        death = new Autopsy.Death(tag.contains("Cause") ? tag.getString("Cause") : "unknown", tag.getDouble("DiedAt"));
    }
}
