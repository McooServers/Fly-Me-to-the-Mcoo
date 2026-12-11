package dev.flymetothemcoo.adapter262.client.mixin;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Preserves the smoothed previous pose across vanilla {@code setOldPosAndRot()} calls.
 *
 * <p>Vanilla resets {@code xo/yo/zo} to the current position right before the entity tick. For a
 * managed proxy that would destroy the partial-tick lerp and turn the 20 Hz authoritative
 * position into visible stepping. {@code xOld/yOld/zOld} keep their vanilla semantics; only the
 * render interpolation fields are restored to the registry's previous-tick pose.</p>
 */
@Mixin(Entity.class)
public abstract class EntityOldPosMixin {
    @Inject(method = "setOldPosAndRot()V", at = @At("TAIL"))
    private void flyme$restoreSmoothedOldPose(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self.level() == null || !self.level().isClientSide()) {
            return;
        }
        ClientProxyState state = ClientProxyStateRegistry.get(self);
        if (state == null || !state.posInitialized) {
            return;
        }
        self.xo = state.prevPosX;
        self.yo = state.prevPosY;
        self.zo = state.prevPosZ;
        self.yRotO = state.prevYaw;
        self.xRotO = state.prevPitch;
    }
}