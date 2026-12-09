package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.adapter262.proxy.EntityProxyAccess;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Overrides {@code final LivingEntity#getDimensions(Pose)} so HappyGhast proxy entities adopt
 * the unscaled unified vehicle hitbox on server and modded clients regardless of {@code SCALE}.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDimensionsMixin {
    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void flyme$overrideLivingDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        EntityProxyAccess access = (EntityProxyAccess) (Object) this;
        if (access.flyme$hasCustomDimensions()) {
            cir.setReturnValue(access.flyme$getCustomDimensions());
        }
    }
}
