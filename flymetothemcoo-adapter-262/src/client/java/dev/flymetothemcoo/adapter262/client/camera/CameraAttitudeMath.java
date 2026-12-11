package dev.flymetothemcoo.adapter262.client.camera;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Pure JOML math shared by the first-person camera mixins and their unit tests.
 *
 * <p>The legacy renderer applied the vehicle roll/pitch directly to the projection-side
 * {@code PoseStack} (before the camera view matrix). Sync mode moves exactly that rotation into
 * {@code Camera.rotation}, and therefore must satisfy:</p>
 *
 * <pre>V_new = R_vehicle * V_old</pre>
 *
 * <p>where {@code V_old}/{@code V_new} are the camera view rotations and
 * {@code R_vehicle = Rz(roll) * Rx(pitch)} in the same order the legacy pose stack used. The
 * cockpit offset keeps using a {@code C * T * C^-1} conjugation, with {@code C} switched from the
 * legacy view to the synced view, so the final world transform stays bit-for-bit equivalent
 * (within float precision) to the pre-change pipeline.</p>
 *
 * <p>All angles are degrees. This class has no Minecraft dependency and is exercised directly by
 * JUnit.</p>
 */
public final class CameraAttitudeMath {
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
    private static final float RAD_TO_DEG = (float) (180.0 / Math.PI);
    private static final Vector3fc BASE_FORWARDS = new Vector3f(0.0f, 0.0f, -1.0f);
    private static final Vector3fc BASE_UP = new Vector3f(0.0f, 1.0f, 0.0f);
    private static final Vector3fc BASE_LEFT = new Vector3f(-1.0f, 0.0f, 0.0f);

    private CameraAttitudeMath() {
    }

    /**
     * Returns {@code R_vehicle = Rz(roll) * Rx(pitch)}, matching the legacy
     * {@code mulPose(ZP(roll)); mulPose(XP(pitch))} order.
     */
    public static Quaternionf vehicleLocalRotation(float pitchDegrees, float rollDegrees) {
        return new Quaternionf().rotationZ(rollDegrees * DEG_TO_RAD)
                .mul(new Quaternionf().rotationX(pitchDegrees * DEG_TO_RAD));
    }

    /**
     * Rebuilds the exact Minecraft 26.2 {@code Camera.rotation} quaternion:
     * {@code rotationYXZ(PI - yRot, -xRot, 0)} (angles in radians).
     *
     * <p>This matches {@code Camera#setRotation(float, float)} byte-for-byte, so the horizontal
     * convention is authoritative: {@code yRot = 0°} faces +Z (south), {@code +90°} faces -X
     * (west).</p>
     */
    public static Quaternionf baseCameraRotation(float cameraXRotDegrees,
                                                 float cameraYRotDegrees) {
        return new Quaternionf().rotationYXZ(
                (float) Math.PI - cameraYRotDegrees * DEG_TO_RAD,
                -cameraXRotDegrees * DEG_TO_RAD,
                0.0f);
    }

    /**
     * Rebuilds the Minecraft camera view rotation from Euler angles:
     * {@code Rx(xRot) * Ry(yRot + 180°)}, the conjugate of
     * {@link #baseCameraRotation(float, float)}. This equals the legacy pose stack's
     * {@code Axis.XP.rotationDegrees(xRot).mul(Axis.YP.rotationDegrees(yRot + 180°))}.
     */
    public static Quaternionf baseViewRotation(float cameraXRotDegrees,
                                               float cameraYRotDegrees) {
        return baseCameraRotation(cameraXRotDegrees, cameraYRotDegrees).conjugate();
    }

    /**
     * Returns the synced view rotation {@code V_new = R_vehicle * V_old}.
     *
     * <p>Left multiplication matches where the legacy pose stack applied the rotation relative to
     * the camera view (projection side), which is what keeps the world projection unchanged.</p>
     */
    public static Quaternionf syncedViewRotation(Quaternionfc baseView, float pitchDegrees,
                                                 float rollDegrees) {
        return vehicleLocalRotation(pitchDegrees, rollDegrees)
                .mul(new Quaternionf(baseView));
    }

    /**
     * Returns the {@code Camera.rotation} quaternion whose inverse is the synced view:
     * {@code rotation_new = rotation_old * R_vehicle^-1}.
     */
    public static Quaternionf syncedCameraRotation(Quaternionfc baseCameraRotation,
                                                   float pitchDegrees, float rollDegrees) {
        return new Quaternionf(baseCameraRotation)
                .mul(vehicleLocalRotation(pitchDegrees, rollDegrees).conjugate());
    }

    /** Writes the Minecraft camera direction vectors from the synced rotation. */
    public static void updateDirections(Quaternionfc cameraRotation, Vector3f forwards,
                                        Vector3f up, Vector3f left) {
        cameraRotation.transform(BASE_FORWARDS, forwards);
        cameraRotation.transform(BASE_UP, up);
        cameraRotation.transform(BASE_LEFT, left);
    }

    /**
     * Extracts the vehicle roll from the synced view relative to the unmodified base view.
     *
     * <p>{@code V_new * V_old^-1 = R_vehicle = Rz(roll) * Rx(pitch)}, whose roll component is
     * exactly {@code atan2(m01, m00)} regardless of the base yaw/pitch (JOML's {@code m01} is the
     * second row of the first column). Returns degrees in {@code [-180, 180)}.</p>
     */
    public static float extractRoll(Quaternionfc syncedView, Quaternionfc baseView) {
        Matrix4f relative = new Matrix4f().rotation(syncedView)
                .mul(new Matrix4f().rotation(baseView).invert());
        return (float) Math.atan2(relative.m01(), relative.m00()) * RAD_TO_DEG;
    }

    /**
     * Legacy vehicle orientation used to rotate the cockpit offset into world axes:
     * {@code Ry(-yaw) * Rx(pitch) * Rz(roll)}, matching the historical
     * {@code Axis.YP.rotationDegrees(-yaw)} calls ({@code Axis.YP.rotation} applies a positive
     * rotationY in MC 26.2).
     */
    public static Quaternionf vehicleOrientation(float yawDegrees, float pitchDegrees,
                                                 float rollDegrees) {
        return new Quaternionf().rotationY(-yawDegrees * DEG_TO_RAD)
                .mul(new Quaternionf().rotationX(pitchDegrees * DEG_TO_RAD))
                .mul(new Quaternionf().rotationZ(rollDegrees * DEG_TO_RAD));
    }

    /**
     * Single predicate controlling every camera-attitude write. Detached (third person), non-local
     * camera entities, unmanaged vehicles, the disabled client setting and MouseFlight all keep
     * the vanilla level camera.
     */
    public static boolean shouldSync(boolean detached, boolean localPlayer, boolean managed,
                                     boolean settingEnabled, boolean mouseFlight) {
        return !detached && localPlayer && managed && settingEnabled && !mouseFlight;
    }
}
