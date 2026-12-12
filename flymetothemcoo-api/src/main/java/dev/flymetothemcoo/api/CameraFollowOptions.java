package dev.flymetothemcoo.api;

/**
 * Temporary view preferences for the active pilot. These never change the player's saved settings.
 *
 * @param threeAxisFreeCamera enable the split-axis camera
 * @param firstPersonAttitudeFollow follow the airframe in first person
 * @param thirdPersonAttitudeFollow follow the airframe in third person
 * @param followYaw follow heading
 * @param followPitch follow pitch
 * @param followRoll follow bank
 * @param cameraAttitudeSync reflect first-person attitude in the camera view matrix
 * @param thirdPersonRollSync reflect third-person bank in the camera view matrix
 * @since 1.1
 */
public record CameraFollowOptions(
        boolean threeAxisFreeCamera, boolean firstPersonAttitudeFollow,
        boolean thirdPersonAttitudeFollow, boolean followYaw, boolean followPitch,
        boolean followRoll, boolean cameraAttitudeSync, boolean thirdPersonRollSync) {
    /** Follow all axes and synchronize the camera matrix in both perspectives. */
    public static final CameraFollowOptions FULL = new CameraFollowOptions(
            true, true, true, true, true, true, true, true);
}
