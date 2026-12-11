package dev.flymetothemcoo.adapter262.client.camera;

import dev.flymetothemcoo.adapter262.client.camera.CameraAttitudeMath.CameraAxesPolicy;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;

/**
 * Reads the live client preferences and free-look key once per camera frame, then delegates to the
 * pure {@link CameraAxesPolicy#resolvePolicy} decision table. The mixins must all use this entry
 * point so first-person rendering, the cull frustum and the third-person anchor never disagree.
 */
public final class CameraPolicyResolver {
    private CameraPolicyResolver() {
    }

    public static CameraAxesPolicy resolve(boolean detached, boolean localPlayer, boolean managed,
                                           boolean hasTelemetry, boolean mouseFlight) {
        ClientSettings settings = ClientSettings.get();
        return CameraAxesPolicy.resolvePolicy(
                detached,
                localPlayer,
                managed,
                hasTelemetry,
                mouseFlight,
                MouseFlight.FREE_LOOK_KEY.isDown(),
                settings.threeAxisFreeCamera(),
                settings.firstPersonAttitudeFollow(),
                settings.thirdPersonAttitudeFollow(),
                settings.followYaw(),
                settings.followPitch(),
                settings.followRoll(),
                settings.cameraAttitudeSync(),
                settings.thirdPersonRollSync());
    }
}