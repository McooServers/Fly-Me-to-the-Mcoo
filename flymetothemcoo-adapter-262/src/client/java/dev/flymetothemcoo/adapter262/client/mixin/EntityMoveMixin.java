package dev.flymetothemcoo.adapter262.client.mixin;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents client-side gravity/AI travel from nudging a managed proxy away from the smoothed
 * position. The server owns the pose; the client only renders it.
 */
@Mixin(Entity.class)
public abstract class EntityMoveMixin {
    @Inject(method = "move(Lnet/minecraft/world/entity/MoverType;"
            + "Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
    private void flyme$freezeManagedProxyMovement(MoverType type, Vec3 movement,
                                                  CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self.level() != null && self.level().isClientSide()
                && ClientProxyStateRegistry.isPositionManaged(self)) {
            self.setDeltaMovement(0.0, 0.0, 0.0);
            ci.cancel();
        }
    }
}