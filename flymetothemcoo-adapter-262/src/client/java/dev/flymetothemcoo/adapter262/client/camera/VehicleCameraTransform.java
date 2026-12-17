package dev.flymetothemcoo.adapter262.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * First-person cockpit offset transform ported from ImmersiveAircraft 26.2
 * {@code VehicleCameraTransform} (GPL-3.0).
 *
 * <p>Two camera pipelines are supported:</p>
 * <ul>
 *   <li><b>Synced</b> ({@code attitudeSynced == true}): {@link net.minecraft.client.Camera} already
 *       carries the {@code R_vehicle = Rz(appliedRoll) * Rx(appliedPitch)} view rotation, so this
 *       method must not rotate again. It only conjugates the cockpit offset with that exact synced
 *       view, keeping the final matrix identical to the legacy IA-derived pipeline.</li>
 *   <li><b>Level</b> ({@code attitudeSynced == false}): used when the client setting is off or
 *       MouseFlight is active. The cockpit offset is preserved but no roll/pitch is written to the
 *       camera or the pose stack, giving a level horizon.</li>
 * </ul>
 *
 * <p>The applied pitch/roll are deliberately passed in instead of being read from the state:
 * the split-axis camera may sync only one of them, and re-reading the full attitude here would
 * double-rotate the world.</p>
 */
public final class VehicleCameraTransform {
    private VehicleCameraTransform() {
    }

    /**
     * Applies the cockpit offset, choosing the same view basis the {@link net.minecraft.client.Camera}
     * uses for the frame.
     *
     * @param appliedPitch   vehicle pitch actually written into {@code Camera.rotation}, or 0
     * @param appliedRoll    vehicle roll actually written into {@code Camera.rotation}, or 0
     * @param attitudeSynced true when {@code Camera.rotation} already contains the vehicle attitude
     *                       and applying roll/pitch here would double-rotate the world
     */
    public static void apply(
            PoseStack poseStack,
            float partialTicks,
            Entity entity,
            Entity proxy,
            float cameraXRot,
            float cameraYRot,
            float appliedPitch,
            float appliedRoll,
            boolean attitudeSynced) {
        apply(poseStack, partialTicks, entity, proxy, cameraXRot, cameraYRot, appliedPitch,
                appliedRoll, attitudeSynced, 0f, 0f);
    }

    /**
     * Applies the cockpit offset while matching the camera rotation exactly. When ship free look
     * is active, the camera rotation carries the same {@code Ry(-shipYaw) * Rx(shipPitch)}
     * composition, so the offset basis must include it as well.
     *
     * @param shipYaw   ship free-look yaw applied to the camera rotation, or 0
     * @param shipPitch ship free-look pitch applied to the camera rotation, or 0
     */
    public static void apply(
            PoseStack poseStack,
            float partialTicks,
            Entity entity,
            Entity proxy,
            float cameraXRot,
            float cameraYRot,
            float appliedPitch,
            float appliedRoll,
            boolean attitudeSynced,
            float shipYaw,
            float shipPitch) {
        ClientProxyState state = ClientProxyStateRegistry.get(proxy);
        float yaw = state != null ? state.yaw(partialTicks) : proxy.getViewYRot(partialTicks);
        float pitch = state != null ? state.pitch(partialTicks) : proxy.getViewXRot(partialTicks);
        float roll = state != null ? state.roll(partialTicks) : 0.0f;

        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(cameraXRot, cameraYRot);
        Quaternionf view = attitudeSynced
                ? CameraAttitudeMath.syncedViewRotation(baseView, appliedPitch, appliedRoll)
                : baseView;
        if (attitudeSynced) {
            view = CameraAttitudeMath.withShipLook(view, shipYaw, shipPitch);
        }

        float eye = entity.getEyeHeight();
        Vector3f offset = new Vector3f(0.0f, eye, 0.0f);
        if (entity instanceof Player && state != null && state.config != null) {
            offset.add(
                    state.config.camOffsetX(),
                    state.config.camOffsetY(),
                    state.config.camOffsetZ());
        }

        // The seat offset lives in the physical vehicle frame, not in the (possibly partial)
        // camera attitude frame, so it always uses the full attitude.
        Quaternionf quaternion = CameraAttitudeMath.vehicleOrientation(yaw, pitch, roll);
        offset.negate().rotate(quaternion);

        poseStack.mulPose(view);
        poseStack.translate(offset.x(), offset.y() + eye, offset.z());
        poseStack.mulPose(view.conjugate());
    }
}