package dev.flymetothemcoo.adapter262.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.flymetothemcoo.adapter262.client.camera.CameraFovAccess;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.camera.VehicleCameraTransform;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from ImmersiveAircraft 26.2 {@code CameraMixin} (GPL-3.0). Applies per-vehicle
 * third-person distance, MouseFlight pitch offset, and first-person cull-frustum rotation.
 */
@Mixin(Camera.class)
public abstract class CameraMixin implements CameraFovAccess {
    @Shadow
    protected abstract float calculateFov(float tickDelta);

    @Override
    public float flyme$getFov(float tickDelta) {
        return calculateFov(tickDelta);
    }
    @Shadow
    private Entity entity;

    @Shadow
    private Vec3 position;

    @Shadow
    private Frustum cullFrustum;

    @Shadow
    protected abstract float getMaxZoom(float maxZoom);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void move(float x, float y, float z);

    @Shadow
    public abstract boolean isDetached();

    @Shadow
    public abstract float xRot();

    @Shadow
    public abstract float yRot();

    @Shadow
    public abstract float getCameraEntityPartialTicks(DeltaTracker deltaTracker);

    @Shadow
    public abstract Matrix4f getViewRotationMatrix(Matrix4f matrix);

    @Shadow
    private Matrix4f createProjectionMatrixForCulling() {
        throw new AssertionError();
    }

    @Inject(method = "alignWithEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
    private void flyme$beforeThirdPersonDistance(float tickDelta, CallbackInfo ci) {
        if (!isDetached() || entity == null) {
            return;
        }
        Entity vehicle = entity.getVehicle();
        ClientProxyState state = ClientProxyStateRegistry.get(vehicle);
        if (state == null || state.config == null) {
            return;
        }
        if (Math.abs(state.config.thirdPersonPitchOffset()) > 1.0E-4f) {
            setRotation(yRot(), xRot() + state.config.thirdPersonPitchOffset());
        }
        if (entity instanceof Player player && player.isLocalPlayer()
                && ClientProxyStateRegistry.isManagedProxy(vehicle)
                && MouseFlight.isEnabledFor(vehicle)) {
            setRotation(yRot(), xRot()
                    + MouseFlight.getCameraPitchOffset((Camera) (Object) this, tickDelta));
        }
    }

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void flyme$alignWithProxy(float tickDelta, CallbackInfo ci) {
        if (entity == null) {
            return;
        }
        Entity vehicle = entity.getVehicle();
        if (isDetached() && vehicle != null) {
            ClientProxyState state = ClientProxyStateRegistry.get(vehicle);
            if (state != null && state.config != null && state.config.thirdPersonDistance() > 0.0f) {
                move(-getMaxZoom(state.config.thirdPersonDistance()
                                * ClientSettings.get().thirdPersonDistanceScale()),
                        state.config.thirdPersonYOffset(), 0.0f);
            }
        } else if (!isDetached() && entity instanceof Player player && player.isLocalPlayer()) {
            Entity rootVehicle = entity.getRootVehicle();
            if (ClientProxyStateRegistry.isManagedProxy(rootVehicle) && MouseFlight.isEnabledFor(rootVehicle)) {
                setRotation(yRot(), xRot() + MouseFlight.getCameraPitchOffset((Camera) (Object) this, tickDelta));
            }
        }
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void flyme$updateCullFrustum(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (entity == null || isDetached()) {
            return;
        }
        Entity rootVehicle = entity.getRootVehicle();
        if (!ClientProxyStateRegistry.isManagedProxy(rootVehicle)) {
            return;
        }

        float partialTicks = getCameraEntityPartialTicks(deltaTracker);
        PoseStack poseStack = new PoseStack();
        VehicleCameraTransform.apply(poseStack, partialTicks, entity, rootVehicle, xRot(), yRot());

        Matrix4f projection = createProjectionMatrixForCulling().mul(poseStack.last().pose());
        cullFrustum = new Frustum(getViewRotationMatrix(new Matrix4f()), projection);
        cullFrustum.prepare(position.x, position.y, position.z);
    }
}
