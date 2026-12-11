package dev.flymetothemcoo.adapter262.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * First-person camera attitude and configurable seat camera offset transform ported from
 * ImmersiveAircraft 26.2 {@code VehicleCameraTransform} (GPL-3.0).
 *
 * <p>Two camera pipelines are supported:</p>
 * <ul>
 *   <li><b>Synced</b> ({@code attitudeSynced == true}): {@link net.minecraft.client.Camera} already
 *       carries the vehicle view rotation, so this method must not rotate again. It only conjugates
 *       the cockpit offset with the synced view, keeping the final matrix identical to the legacy
 *       IA-derived pipeline.</li>
 *   <li><b>Level</b> ({@code attitudeSynced == false}): used when the client setting is off or
 *       MouseFlight is active. The cockpit offset is preserved but no roll/pitch is written to the
 *       camera or the pose stack, giving a level horizon.</li>
 * </ul>
 */
public final class VehicleCameraTransform {
    private VehicleCameraTransform() {
    }

    /** Level-view entry point: preserves the cockpit offset without any roll/pitch rotation. */
    public static void apply(
            PoseStack poseStack,
            float partialTicks,
            Entity entity,
            Entity proxy,
            float cameraXRot,
            float cameraYRot) {
        apply(poseStack, partialTicks, entity, proxy, cameraXRot, cameraYRot, false);
    }

    /**
     * Applies the cockpit offset, choosing the same view basis the {@link net.minecraft.client.Camera}
     * uses for the frame.
     *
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
            boolean attitudeSynced) {
        ClientProxyState state = ClientProxyStateRegistry.get(proxy);
        float yaw = state != null ? state.yaw(partialTicks) : proxy.getViewYRot(partialTicks);
        float pitch = state != null ? state.pitch(partialTicks) : proxy.getViewXRot(partialTicks);
        float roll = state != null ? state.roll(partialTicks) : 0.0f;

        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(cameraXRot, cameraYRot);
        Quaternionf view = attitudeSynced
                ? CameraAttitudeMath.syncedViewRotation(baseView, pitch, roll)
                : baseView;

        float eye = entity.getEyeHeight();
        Vector3f offset = new Vector3f(0.0f, eye, 0.0f);
        if (entity instanceof Player && state != null && state.config != null) {
            offset.add(
                    state.config.camOffsetX(),
                    state.config.camOffsetY(),
                    state.config.camOffsetZ());
        }

        Quaternionf quaternion = CameraAttitudeMath.vehicleOrientation(yaw, pitch, roll);
        offset.negate().rotate(quaternion);

        poseStack.mulPose(view);
        poseStack.translate(offset.x(), offset.y() + eye, offset.z());
        poseStack.mulPose(view.conjugate());
    }
}
