package dev.flymetothemcoo.adapter262.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * First-person camera attitude and configurable seat camera offset transform ported from
 * ImmersiveAircraft 26.2 {@code VehicleCameraTransform} (GPL-3.0).
 */
public final class VehicleCameraTransform {
    private VehicleCameraTransform() {
    }

    public static void apply(
            PoseStack poseStack,
            float partialTicks,
            Entity entity,
            Entity proxy,
            float cameraXRot,
            float cameraYRot) {
        ClientProxyState state = ClientProxyStateRegistry.get(proxy);
        float yaw = state != null ? state.yaw(partialTicks) : proxy.getViewYRot(partialTicks);
        float pitch = state != null ? state.pitch(partialTicks) : proxy.getViewXRot(partialTicks);
        float roll = state != null ? state.roll(partialTicks) : 0.0f;

        if (!MouseFlight.isEnabledFor(proxy)) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        }

        float eye = entity.getEyeHeight();
        Vector3f offset = new Vector3f(0.0f, eye, 0.0f);
        if (entity instanceof Player && state != null && state.config != null) {
            offset.add(
                    state.config.camOffsetX(),
                    state.config.camOffsetY(),
                    state.config.camOffsetZ());
        }

        Quaternionf quaternion = Axis.XP.rotationDegrees(0.0f);
        quaternion.mul(Axis.YP.rotationDegrees(-yaw));
        quaternion.mul(Axis.XP.rotationDegrees(pitch));
        quaternion.mul(Axis.ZP.rotationDegrees(roll));
        offset.negate().rotate(quaternion);

        poseStack.mulPose(Axis.XP.rotationDegrees(cameraXRot));
        poseStack.mulPose(Axis.YP.rotationDegrees(cameraYRot + 180.0f));
        poseStack.translate(offset.x(), offset.y() + eye, offset.z());
        poseStack.mulPose(Axis.YP.rotationDegrees(-cameraYRot - 180.0f));
        poseStack.mulPose(Axis.XP.rotationDegrees(-cameraXRot));
    }
}
