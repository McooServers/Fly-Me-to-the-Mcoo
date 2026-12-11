package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.adapter262.proxy.ProxyClientHooks;
import dev.flymetothemcoo.adapter262.proxy.ProxyRenderDistance;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps a FlyMe proxy model visible out to 12 chunks on the client. The vanilla test uses the
 * entity bounding-box size (small proxy hitboxes cull around 7 chunks); every non-proxy entity
 * still executes the untouched vanilla branch.
 */
@Mixin(Entity.class)
public abstract class EntityRenderDistanceMixin {
    @Inject(method = "shouldRenderAtSqrDistance", at = @At("HEAD"), cancellable = true)
    private void flyme$extendProxyRenderDistance(double distanceSq,
                                                  CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() != null && self.level().isClientSide()
                && ProxyClientHooks.isManagedProxy(self)
                && ProxyRenderDistance.shouldRenderProxy(distanceSq)) {
            cir.setReturnValue(true);
        }
    }
}