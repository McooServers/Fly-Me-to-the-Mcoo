package dev.flymetothemcoo.adapter262.client.mixin;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.ia.SeatTransform;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Preserves the smoothed previous pose across vanilla {@code setOldPosAndRot()} calls.
 *
 * <p>MC 26.2 uses two separate previous-position pairs for rendering: {@code Camera} lerps
 * {@code xo/yo/zo}, while {@code EntityRenderer.extractRenderState} lerps {@code xOld/yOld/zOld}.
 * Vanilla {@code setOldPos} writes both pairs to the current position right before the entity
 * tick, so a managed proxy needs both restored to the previous replay sample; restoring only
 * {@code xo} froze the model at the new position every tick while the camera glided, producing
 * 20 Hz front/back tearing. Riders need the same treatment: {@code ClientLevel} calls
 * {@code passenger.setOldPosAndRot()} after the proxy already moved, so without restoring the
 * previous seat position the camera freezes at the new seat every tick and visually oscillates
 * against the smoothly interpolated aircraft.</p>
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
        if (state != null && state.posInitialized) {
            self.xo = state.prevPosX;
            self.yo = state.prevPosY;
            self.zo = state.prevPosZ;
            self.xOld = state.prevPosX;
            self.yOld = state.prevPosY;
            self.zOld = state.prevPosZ;
            self.yRotO = state.prevYaw;
            self.xRotO = state.prevPitch;
            return;
        }

        Entity vehicle = self.getVehicle();
        if (vehicle == null || vehicle == self) {
            return;
        }
        ClientProxyState vehicleState = ClientProxyStateRegistry.get(vehicle);
        if (vehicleState == null || !vehicleState.posInitialized || vehicleState.config == null) {
            return;
        }
        ProxyConfigPayload config = vehicleState.config;
        Vec3 attachment = self.getVehicleAttachmentPoint(vehicle);
        SeatTransform.SeatPosition previousSeat = SeatTransform.compute(
                vehicleState.prevPosX, vehicleState.prevPosY, vehicleState.prevPosZ,
                vehicleState.prevYaw, vehicleState.prevPitch, vehicleState.prevRoll,
                config.seatX(), config.seatY(), config.seatZ(),
                attachment.x, attachment.y, attachment.z);
        self.xo = previousSeat.x();
        self.yo = previousSeat.y();
        self.zo = previousSeat.z();
        self.xOld = previousSeat.x();
        self.yOld = previousSeat.y();
        self.zOld = previousSeat.z();
    }
}