package dev.flymetothemcoo.adapter262.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.flymetothemcoo.adapter262.client.camera.CameraAttitudeMath;
import dev.flymetothemcoo.adapter262.client.camera.CameraAttitudeMath.CameraAxesPolicy;
import dev.flymetothemcoo.adapter262.client.camera.CameraFovAccess;
import dev.flymetothemcoo.adapter262.client.camera.CameraPolicyResolver;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.camera.VehicleCameraTransform;
import dev.flymetothemcoo.adapter262.client.compat.McooFlightSimCompat;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from ImmersiveAircraft 26.2 {@code CameraMixin} (GPL-3.0) and extended for the
 * split-axis free camera. Applies per-vehicle third-person distance/pitch offset, MouseFlight
 * pitch offset, first-person cull-frustum rotation, split-axis attitude sync and the third-person
 * body-local anchor with its vanilla {@code getMaxZoom} collision probe.
 *
 * <p>MC 26.2 {@code Camera#alignWithEntity} order verified with {@code javap -c}: set rotation from
 * {@code entity.getViewYRot/getViewXRot}, set the eye-anchor position, then for detached cameras
 * call {@code move(-getMaxZoom(cameraDistance*scale), 0, 0)}. The redirect below replaces exactly
 * that call, so the body-local rebuild always starts at the eye anchor and never stacks a second
 * displacement on top of the vanilla one.</p>
 */
@Mixin(Camera.class)
public abstract class CameraMixin implements CameraFovAccess {
    private static final float VANILLA_THIRD_PERSON_DISTANCE = 4.0f;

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

    @Shadow
    private Entity entity;

    @Shadow
    private Level level;

    @Shadow
    private Vec3 position;

    @Shadow
    private Frustum cullFrustum;

    @Unique
    private boolean flyme$attitudeApplied;

    /** Partial tick captured for the redirect, which cannot receive the enclosing method's arg. */
    @Unique
    private float flyme$partialTick = 1.0f;

    @Shadow
    protected abstract float calculateFov(float tickDelta);

    @Override
    public float flyme$getFov(float tickDelta) {
        return calculateFov(tickDelta);
    }

    @Shadow
    protected abstract float getMaxZoom(float maxZoom);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Unique private static final float GROUND_DOWN = 10f;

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

    @Inject(method = "alignWithEntity", at = @At("HEAD"))
    private void flyme$capturePartialTick(float tickDelta, CallbackInfo ci) {
        flyme$partialTick = tickDelta;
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
        if (!state.config.airplane() && state.hasLiveTelemetry() && entity instanceof Player driver && driver.isLocalPlayer()) {
            var center = vehicle.getBoundingBox().getCenter().subtract(vehicle.position());
            var rotated = new Vector3f((float)center.x, (float)center.y, (float)center.z)
                    .rotateZ((float)Math.toRadians(state.roll(tickDelta)))
                    .rotateX((float)Math.toRadians(state.pitch(tickDelta)))
                    .rotateY((float)Math.toRadians(-state.yaw(tickDelta)));
            setPosition(state.posX(tickDelta) + rotated.x, state.posY(tickDelta) + rotated.y, state.posZ(tickDelta) + rotated.z);
            setRotation(yRot(), xRot() + GROUND_DOWN);
        }
        if (flyme$lockViewPitch(vehicle, state)) {
            boolean front = Minecraft.getInstance().options.getCameraType().isMirrored();
            setRotation(yRot(), (front ? -1f : 1f) * state.pitch(tickDelta));
        } else if (Math.abs(state.config.thirdPersonPitchOffset()) > 1.0E-4f) {
            setRotation(yRot(), xRot() + state.config.thirdPersonPitchOffset());
        }
        if (entity instanceof Player player && player.isLocalPlayer()
                && ClientProxyStateRegistry.isManagedProxy(vehicle)
                && MouseFlight.isEnabledFor(vehicle)) {
            setRotation(yRot(), xRot()
                    + MouseFlight.getCameraPitchOffset((Camera) (Object) this, tickDelta));
        }
    }

    /**
     * Replaces vanilla's single {@code move(-getMaxZoom(4), 0, 0)}. At this point the camera is
     * still at the eye anchor, so the body-local rebuild is a single displacement from the true
     * anchor with the collision probe running along the already-updated attitude direction.
     */
    @Redirect(method = "alignWithEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;move(FFF)V",
                    ordinal = 0))
    private void flyme$thirdPersonMove(Camera camera, float x, float y, float z) {
        if (entity == null || !isDetached()) {
            move(x, y, z);
            return;
        }
        Entity vehicle = entity.getVehicle();
        ClientProxyState state = ClientProxyStateRegistry.get(vehicle);
        CameraAxesPolicy policy = flyme$resolvePolicy(vehicle, state);
        if (policy.syncCameraRotation() && state != null && state.config != null) {
            flyme$applyThirdPersonRotation(policy, state, flyme$partialTick);
        }
        if (!policy.thirdPersonBodyOffset() || state == null || state.config == null) {
            move(x, y, z);
            if (state != null && state.config != null
                    && state.config.thirdPersonDistance() > 0.0f) {
                float extra = state.config.thirdPersonDistance()
                        * ClientSettings.get().thirdPersonDistanceScale();
                move(-getMaxZoom(extra), state.config.thirdPersonYOffset(), 0.0f);
            }
            return;
        }
        float distance = VANILLA_THIRD_PERSON_DISTANCE
                + Math.max(0.0f, state.config.thirdPersonDistance())
                * ClientSettings.get().thirdPersonDistanceScale();
        var offset = McooFlightSimCompat.thirdPersonOffset();
        if (!offset.isZero() || !state.config.airplane()) {
            float back = Math.max(0.25f, distance + McooFlightSimCompat.cameraDistance(flyme$partialTick));
            float height = state.config.thirdPersonYOffset() + offset.up();
            float right = offset.right();
            Vec3 delta = new Vec3(forwards).scale(-back)
                    .add(new Vec3(up).scale(height))
                    .subtract(new Vec3(left).scale(right));
            float clearance = flyme$offsetClearance(delta);
            move(-back * clearance, height * clearance, right * clearance);
            return;
        }
        move(-getMaxZoom(distance), 0.0f, 0.0f);
        move(0.0f, state.config.thirdPersonYOffset(), 0.0f);
    }

    /** The same eight visual probes as vanilla zoom, along the entire requested displacement. */
    @Unique
    private float flyme$offsetClearance(Vec3 delta) {
        double distanceSquared = delta.lengthSqr();
        double fraction = 1;
        for (int corner = 0; corner < 8; corner++) {
            Vec3 start = position.add((corner & 1) == 0 ? -0.1 : 0.1,
                    (corner & 2) == 0 ? -0.1 : 0.1, (corner & 4) == 0 ? -0.1 : 0.1);
            var hit = level.clip(new ClipContext(start, start.add(delta.scale(fraction)),
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
            if (hit.getType() != HitResult.Type.MISS) {
                double progress = hit.getLocation().subtract(start).dot(delta) / distanceSquared;
                fraction = Math.clamp(progress, 0, fraction);
            }
        }
        return (float) fraction;
    }

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void flyme$alignWithProxy(float tickDelta, CallbackInfo ci) {
        // P6-14 follow-up: keep the camera vertically in lockstep with the rendered heave of a
        // ground proxy. This runs for both first and third person; AIR vehicles, walking players
        // and unmanaged entities resolve to zero inside the state query.
        flyme$applyGroundVisualHeave(tickDelta);
        if (entity == null || isDetached()) {
            return;
        }
        if (entity instanceof Player player && player.isLocalPlayer()) {
            Entity rootVehicle = entity.getRootVehicle();
            if (ClientProxyStateRegistry.isManagedProxy(rootVehicle)
                    && MouseFlight.isEnabledFor(rootVehicle)) {
                setRotation(yRot(), xRot()
                        + MouseFlight.getCameraPitchOffset((Camera) (Object) this, tickDelta));
            }
        }
        flyme$syncVehicleAttitude(tickDelta);
    }

    /**
     * Applies the same purely visual heave offset the ground model uses, so the view never jumps
     * one block while the chassis is still absorbing the step. The offset comes from the synced
     * ground profile and is exactly zero on flat ground, for AIR vehicles and for walking players.
     */
    @Unique
    private void flyme$applyGroundVisualHeave(float partialTick) {
        if (entity == null) {
            return;
        }
        ClientProxyState state = ClientProxyStateRegistry.get(entity.getRootVehicle());
        if (state == null) {
            return;
        }
        float heave = state.visualSuspensionOffset(partialTick);
        if (Math.abs(heave) > 1.0E-5f) {
            position = position.add(0.0, heave, 0.0);
        }
    }

    /**
     * Writes the enabled attitude axes into the first-person camera rotation. The view rotation is
     * left-multiplied by the same {@code Rz(appliedRoll) * Rx(appliedPitch)} the renderer conjugates
     * the cockpit offset with, so the world projection (and therefore the Frustum) stays
     * consistent while external HUD mods can read the attitude from
     * {@code Camera.getViewRotationMatrix(...)}. Never runs in third person, during MouseFlight, on
     * unmanaged vehicles or when neither axis is enabled.
     */
    @Unique
    private void flyme$syncVehicleAttitude(float partialTick) {
        if (entity == null || isDetached()) {
            return;
        }
        Entity rootVehicle = entity.getRootVehicle();
        ClientProxyState state = ClientProxyStateRegistry.get(rootVehicle);
        CameraAxesPolicy policy = flyme$resolvePolicy(rootVehicle, state);
        if (state != null && policy.followYaw() && McooFlightSimCompat.groundLook()) {
            setRotation(state.yaw(partialTick) + McooFlightSimCompat.groundYawOffset(partialTick),
                    McooFlightSimCompat.groundLookPitch(partialTick));
        }
        if (!policy.syncCameraRotation() || state == null) {
            if (flyme$attitudeApplied) {
                flyme$attitudeApplied = false;
                // Rebuild the vanilla rotation from the untouched Euler fields (no residual roll).
                setRotation(yRot(), xRot());
            }
            return;
        }
        float appliedPitch = policy.followPitch()
                ? state.pitch(partialTick) + McooFlightSimCompat.viewPitchOffset() : 0.0f;
        float appliedRoll = policy.followRoll() ? state.roll(partialTick) : 0.0f;
        if (flyme$lockViewPitch(rootVehicle, state)) setRotation(yRot(), 0f);
        Quaternionf baseRotation = CameraAttitudeMath.baseCameraRotation(xRot(), yRot());
        Quaternionf syncedRotation = CameraAttitudeMath.syncedCameraRotation(
                baseRotation, appliedPitch, appliedRoll);
        flyme$shipLook(syncedRotation, partialTick);
        rotation.set(syncedRotation);
        CameraAttitudeMath.updateDirections(rotation, forwards, up, left);
        matrixPropertiesDirty |= 3;
        flyme$attitudeApplied = true;
    }

    @Unique
    private void flyme$shipLook(Quaternionf view, float tick) {
        float yaw = McooFlightSimCompat.shipYaw(tick), pitch = McooFlightSimCompat.shipPitch(tick);
        if (yaw != 0 || pitch != 0) view.rotateY((float)Math.toRadians(-yaw)).rotateX((float)Math.toRadians(pitch));
    }

    /** Rebuilds the third-person camera rotation from the enabled vehicle axes. */
    @Unique
    private void flyme$applyThirdPersonRotation(CameraAxesPolicy policy, ClientProxyState state,
                                                float partialTick) {
        // Vanilla already mirrors xRot/yRot. Apply that convention only to replacement axes.
        boolean front = Minecraft.getInstance().options.getCameraType().isMirrored();
        float direction = front ? -1f : 1f;
        float baseYaw = policy.followYaw() ? state.yaw(partialTick) + (front ? 180f : 0f)
                + McooFlightSimCompat.groundYawOffset(partialTick) : yRot();
        // The before-hook already added thirdPersonPitchOffset to xRot; using the raw state pitch
        // here avoids adding that offset twice while still keeping it for the non-following axis.
        float basePitch = flyme$lockViewPitch(entity.getVehicle(), state) ? direction * state.pitch(partialTick)
                : policy.followPitch()
                ? direction * state.pitch(partialTick) + state.config.thirdPersonPitchOffset()
                        + McooFlightSimCompat.viewPitchOffset()
                : xRot();
        if (policy.followYaw() && McooFlightSimCompat.groundLook()) {
            basePitch = direction * McooFlightSimCompat.groundLookPitch(partialTick) + state.config.thirdPersonPitchOffset() + GROUND_DOWN;
        } else if (!state.config.airplane() && policy.followPitch()) {
            basePitch += GROUND_DOWN;
        }
        float appliedRoll = policy.followRoll() ? direction * state.roll(partialTick) : 0.0f;
        Quaternionf thirdPersonRotation = CameraAttitudeMath.thirdPersonCameraRotation(
                basePitch, baseYaw, appliedRoll);
        flyme$shipLook(thirdPersonRotation, partialTick);
        rotation.set(thirdPersonRotation);
        CameraAttitudeMath.updateDirections(rotation, forwards, up, left);
        matrixPropertiesDirty |= 3;
    }

    @Unique
    private boolean flyme$lockViewPitch(Entity vehicle, ClientProxyState state) {
        return state.hasTelemetry && entity instanceof Player player && player.isLocalPlayer()
                && ClientProxyStateRegistry.isManagedProxy(vehicle) && McooFlightSimCompat.viewPitchLocked();
    }

    @Unique
    private CameraAxesPolicy flyme$resolvePolicy(Entity rootVehicle, ClientProxyState state) {
        boolean localPlayer = entity instanceof Player player && player.isLocalPlayer();
        boolean managed = ClientProxyStateRegistry.isManagedProxy(rootVehicle);
        boolean hasTelemetry = state != null && state.hasTelemetry;
        boolean mouseFlight = MouseFlight.isEnabledFor(rootVehicle);
        CameraAxesPolicy policy = CameraPolicyResolver.resolve(isDetached(), localPlayer, managed,
                hasTelemetry, mouseFlight);
        if (localPlayer && managed && hasTelemetry && McooFlightSimCompat.viewPitchLocked()
                && state.flightParams != null
                && ("SPACESHIP".equals(state.flightParams.flightProfile()) || "HELICOPTER".equals(state.flightParams.flightProfile()))
                && MouseFlight.FREE_LOOK_KEY.isDown()) {
            // Ship look is composed after the full body rotation, including during Alt orbit.
            // Keep the third-person anchor decision configuration-driven instead of forcing it
            // on: forcing it bypasses the player's three-axis/follow settings for non-spaceship
            // camera layouts while adding nothing to the rotation itself.
            return new CameraAxesPolicy(true, true, true, true,
                    isDetached() && policy.thirdPersonBodyOffset());
        }
        return policy;
    }

    /**
     * Rebuilds the first-person cull frustum with the same applied axes the camera itself carries.
     * Third person needs no override: vanilla {@code Camera#update} prepares its cull frustum from
     * {@code getViewRotationMatrix(...)} right after {@code alignWithEntity}, so the redirected
     * rotation is already included.
     */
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
        CameraAxesPolicy policy = flyme$resolvePolicy(rootVehicle, state);
        float appliedPitch = policy.followPitch() && state != null
                ? state.pitch(partialTicks) + McooFlightSimCompat.viewPitchOffset() : 0.0f;
        float appliedRoll = policy.followRoll() && state != null
                ? state.roll(partialTicks) : 0.0f;
        PoseStack poseStack = new PoseStack();
        VehicleCameraTransform.apply(poseStack, partialTicks, entity, rootVehicle, xRot(), yRot(),
                appliedPitch, appliedRoll, policy.syncCameraRotation(),
                McooFlightSimCompat.shipYaw(partialTicks),
                McooFlightSimCompat.shipPitch(partialTicks));

        Matrix4f projection = createProjectionMatrixForCulling().mul(poseStack.last().pose());
        cullFrustum = new Frustum(getViewRotationMatrix(new Matrix4f()), projection);
        cullFrustum.prepare(position.x, position.y, position.z);
    }
}
