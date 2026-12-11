package dev.flymetothemcoo.adapter262.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.flymetothemcoo.adapter262.client.camera.CameraAttitudeMath;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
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
    private Quaternionf rotation;

    @Shadow
    private Vector3f forwards;

    @Shadow
    private Vector3f up;

    @Shadow
    private Vector3f left;

    @Shadow
    private int matrixPropertiesDirty;

    @Unique
    private boolean flyme$attitudeApplied;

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
        flyme$syncVehicleAttitude(tickDelta);
    }

    /**
     * Writes the real vehicle roll/pitch into the vanilla camera rotation. The view rotation is
     * left-multiplied by the same {@code Rz(roll) * Rx(pitch)} the legacy pose stack used, so the
     * world projection (and therefore Frustum) is unchanged while external HUD mods can read the
     * attitude from {@code Camera.getViewRotationMatrix(...)}. Never runs in third person, during
     * MouseFlight, or when the client setting is disabled.
     */
    @Unique
    private void flyme$syncVehicleAttitude(float partialTick) {
        if (entity == null) {
            return;
        }
        Entity rootVehicle = entity.getRootVehicle();
        boolean synced = CameraAttitudeMath.shouldSync(
                isDetached(),
                entity instanceof Player player && player.isLocalPlayer(),
                ClientProxyStateRegistry.isManagedProxy(rootVehicle),
                ClientSettings.get().cameraAttitudeSync(),
                MouseFlight.isEnabledFor(rootVehicle));
        if (!synced) {
            if (flyme$attitudeApplied) {
                flyme$attitudeApplied = false;
                // Rebuild the vanilla rotation from the untouched Euler fields (no residual roll).
                setRotation(yRot(), xRot());
            }
            return;
        }
        ClientProxyState state = ClientProxyStateRegistry.get(rootVehicle);
        if (state == null || !state.hasTelemetry) {
            if (flyme$attitudeApplied) {
                flyme$attitudeApplied = false;
                setRotation(yRot(), xRot());
            }
            return;
        }
        Quaternionf baseRotation = CameraAttitudeMath.baseCameraRotation(xRot(), yRot());
        Quaternionf syncedRotation = CameraAttitudeMath.syncedCameraRotation(
                baseRotation, state.pitch(partialTick), state.roll(partialTick));
        rotation.set(syncedRotation);
        CameraAttitudeMath.updateDirections(rotation, forwards, up, left);
        matrixPropertiesDirty |= 3;
        flyme$attitudeApplied = true;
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
        ClientProxyState state = ClientProxyStateRegistry.get(rootVehicle);
        boolean attitudeSynced = state != null && state.hasTelemetry
                && CameraAttitudeMath.shouldSync(
                        false,
                        entity instanceof Player player && player.isLocalPlayer(),
                        ClientProxyStateRegistry.isManagedProxy(rootVehicle),
                        ClientSettings.get().cameraAttitudeSync(),
                        MouseFlight.isEnabledFor(rootVehicle));
        PoseStack poseStack = new PoseStack();
        VehicleCameraTransform.apply(poseStack, partialTicks, entity, rootVehicle, xRot(), yRot(),
                attitudeSynced);

        Matrix4f projection = createProjectionMatrixForCulling().mul(poseStack.last().pose());
        cullFrustum = new Frustum(getViewRotationMatrix(new Matrix4f()), projection);
        cullFrustum.prepare(position.x, position.y, position.z);
    }
}
