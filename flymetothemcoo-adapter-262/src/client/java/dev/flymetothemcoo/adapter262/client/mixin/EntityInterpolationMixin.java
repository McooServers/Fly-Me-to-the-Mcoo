package dev.flymetothemcoo.adapter262.client.mixin;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops vanilla 6.67 Hz tracker interpolation from overwriting the authoritative smoothed pose.
 *
 * <p>Only managed proxies that already received their first telemetry are affected; vanilla
 * Happy Ghasts and the pre-first-packet warm-up keep the exact vanilla behavior.</p>
 */
@Mixin(Entity.class)
public abstract class EntityInterpolationMixin {
    @Inject(method = "moveOrInterpolateTo(Ljava/util/Optional;Ljava/util/Optional;"
            + "Ljava/util/Optional;)V", at = @At("HEAD"), cancellable = true)
    private void flyme$skipManagedProxyInterpolation(Optional<Vec3> position,
                                                     Optional<Float> yaw,
                                                     Optional<Float> pitch,
                                                     CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self.level() != null && self.level().isClientSide()
                && ClientProxyStateRegistry.isPositionManaged(self)) {
            ci.cancel();
        }
    }
}