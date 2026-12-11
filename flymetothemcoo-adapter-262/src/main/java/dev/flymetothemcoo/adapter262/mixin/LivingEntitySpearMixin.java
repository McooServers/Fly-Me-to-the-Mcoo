package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.adapter262.proxy.SpearDismountGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Blocks only the spear's forced-dismount branch for FlyMe proxy riders.
 *
 * <p>26.2 {@code LivingEntity.stabAttack} reads {@code target.isPassenger()} exactly once for the
 * dismount decision and then calls {@code target.stopRiding()}. Returning {@code false} here
 * leaves damage and knockback untouched while keeping the pilot in the seat. The normal player
 * dismount paths (garage R key, vanilla Shift via {@code wantsToStopRiding}, server store, death,
 * logout) never execute this branch.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntitySpearMixin {
    @Redirect(method = "stabAttack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;isPassenger()Z"))
    private boolean flyme$guardProxySpearDismount(Entity target) {
        if (target instanceof ServerPlayer player) {
            Entity root = player.getRootVehicle();
            if (!SpearDismountGuard.allowSpearDismount(true,
                    SpearDismountGuard.isManagedProxyRoot(root, player))) {
                return false;
            }
        }
        return target.isPassenger();
    }
}