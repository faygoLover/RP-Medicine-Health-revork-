package faygolover.rpmedicine.mixin.tacz;

import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.util.EntityUtil;
import faygolover.rpmedicine.integration.tacz.TaczHitBridge;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Врезка анатомического 11-боксового скелета в проверку попадания пули TaCZ (docs/20_hit_design.md §12).
 * Врезка стоит перед расчётом хитбокса TaCZ, то есть после его списка неуязвимых и запрета огня по своей команде.
 * Для техники SuperbWarfare и прочих сущностей возвращает управление штатному коду.
 * При изменении сигнатуры в будущих версиях TaCZ ({@code require = 0}) мягко отключается с откатом на Шаг А.
 */
@Mixin(value = EntityUtil.class, remap = false)
public abstract class EntityUtilMixin {
    @Inject(method = "getHitResult(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lcom/tacz/guns/entity/EntityKineticBullet$EntityResult;",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/util/HitboxHelper;getFixedBoundingBox(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/AABB;"),
            cancellable = true, remap = false, require = 0)
    private static void rpmedicine$traceSkeleton(Projectile bullet, Entity entity, Vec3 startVec, Vec3 endVec,
                                                 CallbackInfoReturnable<EntityKineticBullet.EntityResult> cir) {
        EntityKineticBullet.EntityResult res = TaczHitBridge.interceptHitResult(bullet, entity, startVec, endVec);
        if (res == null) return;
        cir.setReturnValue(res == TaczHitBridge.MISS_SENTINEL ? null : res);
    }
}
