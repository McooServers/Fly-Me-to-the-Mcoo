package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.core.ProxyTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Air proxies are baby HappyGhasts, which are {@link LivingEntity} and never pass through
 * {@code VehicleEntity#hurtServer}. Cancelling damage on the managed proxy keeps the same
 * owner-only lifecycle as ground proxies: the platform removes it, players never do.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void flyme$ignoreManagedProxyDamage(ServerLevel level, DamageSource source,
                                                float amount,
                                                CallbackInfoReturnable<Boolean> callback) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (ProxyTags.shouldIgnoreDamage(entity.entityTags(),
                source.is(DamageTypes.GENERIC_KILL))) {
            callback.setReturnValue(false);
        }
    }
}