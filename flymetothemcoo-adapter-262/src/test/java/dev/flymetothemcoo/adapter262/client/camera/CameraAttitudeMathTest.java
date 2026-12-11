package dev.flymetothemcoo.adapter262.client.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.math.Axis;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** Pure matrix/quaternion tests for the first-person camera attitude sync pipeline. */
class CameraAttitudeMathTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void syncedViewIsLegacyWorldRotationTimesBaseView() {
        for (float yaw : new float[] {0f, 37f, -120f}) {
            for (float cameraPitch : new float[] {0f, 11f, -8f}) {
                for (float pitch : new float[] {0f, 15f, -22f}) {
                    for (float roll : new float[] {0f, 25f, -45f}) {
                        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(cameraPitch, yaw);
                        Quaternionf expected = CameraAttitudeMath.vehicleLocalRotation(pitch, roll)
                                .mul(new Quaternionf(baseView));
                        Quaternionf actual = CameraAttitudeMath.syncedViewRotation(
                                baseView, pitch, roll);
                        assertQuaternionEquals(expected, actual, "yaw=" + yaw + " pitch=" + pitch
                                + " roll=" + roll);
                    }
                }
            }
        }
    }

    @Test
    void cameraRotationIsTheInverseOfTheSyncedView() {
        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(7f, 53f);
        Quaternionf baseCameraRotation = baseView.conjugate(new Quaternionf());
        for (float pitch : new float[] {0f, 12f, -31f}) {
            for (float roll : new float[] {0f, 25f, -25f, 45f, -45f}) {
                Quaternionf syncedView = CameraAttitudeMath.syncedViewRotation(
                        baseView, pitch, roll);
                Quaternionf syncedCamera = CameraAttitudeMath.syncedCameraRotation(
                        baseCameraRotation, pitch, roll);
                assertQuaternionEquals(syncedView,
                        syncedCamera.conjugate(new Quaternionf()),
                        "pitch=" + pitch + " roll=" + roll);
            }
        }
    }

    @Test
    void rollIsRecoveredExactlyFromTheRelativeViewMatrix() {
        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(11f, 37f);
        for (float pitch : new float[] {0f, 15f, -30f}) {
            for (float roll : new float[] {0f, 25f, -25f, 45f, -45f}) {
                Quaternionf syncedView = CameraAttitudeMath.syncedViewRotation(
                        baseView, pitch, roll);
                assertEquals(roll, CameraAttitudeMath.extractRoll(syncedView, baseView), EPSILON,
                        "pitch=" + pitch + " roll=" + roll);
            }
        }
    }

    @Test
    void ordinaryBankingProducesNonZeroReadableRollWithoutStuntGating() {
        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(0f, 0f);
        Quaternionf syncedView = CameraAttitudeMath.syncedViewRotation(baseView, 0f, 18f);
        assertEquals(18f, CameraAttitudeMath.extractRoll(syncedView, baseView), EPSILON,
                "an ordinary 18-degree bank must be visible to a read-only HUD");
        Matrix4f viewMatrix = new Matrix4f().rotation(syncedView.conjugate(new Quaternionf()));
        assertTrue(Math.abs(viewMatrix.m01()) > 1.0E-3f,
                "the view rotation matrix must contain a roll term");
    }

    @Test
    void newCockpitPipelineIsEquivalentToTheLegacyPipelineOnWorldPoints() {
        float cameraXRot = 11f;
        float cameraYRot = 37f;
        float vehicleYaw = 82f;
        float vehiclePitch = 15f;
        float vehicleRoll = 25f;
        Vector3f eyeOffset = new Vector3f(0.2f, 1.5f, -0.4f);

        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(cameraXRot, cameraYRot);
        Quaternionf vehicleRotation = CameraAttitudeMath.vehicleLocalRotation(
                vehiclePitch, vehicleRoll);
        Quaternionf syncedView = CameraAttitudeMath.syncedViewRotation(
                baseView, vehiclePitch, vehicleRoll);

        Matrix4f vOld = new Matrix4f().rotation(baseView);
        Matrix4f vNew = new Matrix4f().rotation(syncedView);
        Matrix4f local = new Matrix4f().rotation(vehicleRotation);
        Matrix4f offset = new Matrix4f().translation(eyeOffset);

        // Legacy: pose stack applies local roll/pitch, then the camera-space offset is conjugated
        // with V_old; the camera view follows.
        Matrix4f oldConjugatedOffset = new Matrix4f(vOld).mul(offset)
                .mul(new Matrix4f(vOld).invert());
        Matrix4f oldTotal = new Matrix4f(local).mul(oldConjugatedOffset).mul(vOld);

        // New: the camera already contains V_new = R_vehicle * V_old, and the pose only conjugates
        // the offset with V_new.
        Matrix4f newConjugatedOffset = new Matrix4f(vNew).mul(offset)
                .mul(new Matrix4f(vNew).invert());
        Matrix4f newTotal = new Matrix4f(newConjugatedOffset).mul(vNew);

        for (Vector4f point : worldPoints(vehicleYaw)) {
            Vector4f expected = oldTotal.transform(new Vector4f(point));
            Vector4f actual = newTotal.transform(new Vector4f(point));
            assertEquals(expected.x, actual.x, EPSILON, "x");
            assertEquals(expected.y, actual.y, EPSILON, "y");
            assertEquals(expected.z, actual.z, EPSILON, "z");
            assertEquals(expected.w, actual.w, EPSILON, "w");
        }
    }

    @Test
    void zeroAttitudeKeepsTheVanillaViewAndDirections() {
        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(13f, -71f);
        Quaternionf syncedView = CameraAttitudeMath.syncedViewRotation(baseView, 0f, 0f);
        assertQuaternionEquals(baseView, syncedView, "zero attitude must be an identity change");
        assertEquals(0f, CameraAttitudeMath.extractRoll(syncedView, baseView), EPSILON);
    }

    @Test
    void baseCameraRotationMatchesMinecraftYawConvention() {
        assertForward(0f, 0f, 0f, 0f, 1f, "yaw 0 faces south +Z");
        assertForward(90f, 0f, -1f, 0f, 0f, "yaw 90 faces west -X");
        assertForward(-90f, 0f, 1f, 0f, 0f, "yaw -90 faces east +X");
        assertForward(180f, 0f, 0f, 0f, -1f, "yaw 180 faces north -Z");

        Vector3f down = forwardOf(0f, 30f);
        assertTrue(down.y < 0f, "positive xRot looks downward: " + down);
        assertTrue(down.z > 0f, "positive xRot still faces south: " + down);
    }

    @Test
    void baseViewAndCameraRotationsMatchMojangAxisComposition() {
        for (float yaw : new float[] {0f, 37f, -120f, 180f}) {
            for (float pitch : new float[] {0f, 11f, -8f}) {
                Quaternionf expectedView = Axis.XP.rotationDegrees(pitch)
                        .mul(Axis.YP.rotationDegrees(yaw + 180.0f));
                Quaternionf actualView = CameraAttitudeMath.baseViewRotation(pitch, yaw);
                assertQuaternionEquals(expectedView, actualView,
                        "baseView yaw=" + yaw + " pitch=" + pitch);

                Quaternionf expectedCamera = expectedView.conjugate(new Quaternionf());
                Quaternionf actualCamera = CameraAttitudeMath.baseCameraRotation(pitch, yaw);
                assertQuaternionEquals(expectedCamera, actualCamera,
                        "baseCamera yaw=" + yaw + " pitch=" + pitch);
            }
        }
    }

    @Test
    void vehicleOrientationMatchesMojangAxisComposition() {
        for (float yaw : new float[] {0f, 37f, -120f}) {
            for (float pitch : new float[] {0f, 15f, -22f}) {
                for (float roll : new float[] {0f, 25f, -45f}) {
                    Quaternionf expected = Axis.YP.rotationDegrees(-yaw)
                            .mul(Axis.XP.rotationDegrees(pitch))
                            .mul(Axis.ZP.rotationDegrees(roll));
                    Quaternionf actual = CameraAttitudeMath.vehicleOrientation(
                            yaw, pitch, roll);
                    assertQuaternionEquals(expected, actual, "yaw=" + yaw + " pitch=" + pitch
                            + " roll=" + roll);
                }
            }
        }
    }

    @Test
    void directionVectorsAtNonZeroYawExposeTheTrueRoll() {
        float yaw = 90f;
        float roll = 25f;
        Quaternionf baseCamera = CameraAttitudeMath.baseCameraRotation(0f, yaw);
        Quaternionf syncedCamera = CameraAttitudeMath.syncedCameraRotation(
                baseCamera, 0f, roll);
        Vector3f forwards = new Vector3f();
        Vector3f up = new Vector3f();
        Vector3f left = new Vector3f();
        CameraAttitudeMath.updateDirections(syncedCamera, forwards, up, left);

        float rollRadians = (float) Math.toRadians(roll);
        assertEquals(-1f, forwards.x(), EPSILON, "yaw 90 faces west");
        assertEquals(0f, forwards.y(), EPSILON);
        assertEquals(0f, forwards.z(), EPSILON);
        assertEquals(Math.cos(rollRadians), up.y(), EPSILON);
        assertEquals(-Math.sin(rollRadians), up.z(), EPSILON);
        assertEquals(Math.sin(rollRadians), left.y(), EPSILON);
        assertEquals(Math.cos(rollRadians), left.z(), EPSILON);
    }

    @Test
    void directionVectorsExposeTheTrueRoll() {
        Quaternionf baseView = CameraAttitudeMath.baseViewRotation(0f, 0f);
        Quaternionf baseCamera = baseView.conjugate(new Quaternionf());
        Quaternionf syncedCamera = CameraAttitudeMath.syncedCameraRotation(
                baseCamera, 0f, 25f);
        Vector3f forwards = new Vector3f();
        Vector3f up = new Vector3f();
        Vector3f left = new Vector3f();
        CameraAttitudeMath.updateDirections(syncedCamera, forwards, up, left);

        float rollRadians = (float) Math.toRadians(25.0);
        assertEquals(-Math.sin(rollRadians), up.x(), EPSILON, "roll tilts the up vector");
        assertEquals(Math.cos(rollRadians), up.y(), EPSILON, "roll keeps the up vector unit-ish");
        assertEquals(1f, forwards.z(), EPSILON, "zero yaw looks toward +Z (south) in MC");
        assertEquals(Math.cos(rollRadians), left.x(), EPSILON);
        assertEquals(Math.sin(rollRadians), left.y(), EPSILON,
                "roll visibly rotates the camera left vector");
    }

    @Test
    void syncPredicateGatesEveryDisabledCase() {
        assertTrue(CameraAttitudeMath.shouldSync(false, true, true, true, false));
        assertFalse(CameraAttitudeMath.shouldSync(true, true, true, true, false),
                "third person must not tilt");
        assertFalse(CameraAttitudeMath.shouldSync(false, false, true, true, false),
                "only the local player camera may sync");
        assertFalse(CameraAttitudeMath.shouldSync(false, true, false, true, false),
                "vanilla/unmanaged vehicles must not sync");
        assertFalse(CameraAttitudeMath.shouldSync(false, true, true, false, false),
                "the client setting must be enabled");
        assertFalse(CameraAttitudeMath.shouldSync(false, true, true, true, true),
                "MouseFlight keeps a level aiming view");
    }

    private static void assertForward(float yaw, float xRot, float expectedX, float expectedY,
                                      float expectedZ, String label) {
        Vector3f forward = forwardOf(yaw, xRot);
        assertEquals(expectedX, forward.x(), EPSILON, label + " x");
        assertEquals(expectedY, forward.y(), EPSILON, label + " y");
        assertEquals(expectedZ, forward.z(), EPSILON, label + " z");
    }

    private static Vector3f forwardOf(float yaw, float xRot) {
        Quaternionf rotation = CameraAttitudeMath.baseCameraRotation(xRot, yaw);
        return new Vector3f(0f, 0f, -1f).rotate(rotation);
    }

    private static Vector4f[] worldPoints(float vehicleYaw) {
        float yawRadians = (float) Math.toRadians(vehicleYaw);
        Vector4f nose = new Vector4f(-(float) Math.sin(yawRadians) * 12f, 64f,
                (float) Math.cos(yawRadians) * 12f, 1f);
        return new Vector4f[] {
                nose,
                new Vector4f(3f, 70f, -2f, 1f),
                new Vector4f(-7f, 58f, 9f, 1f),
                new Vector4f(0.5f, 64.25f, 0.5f, 1f)
        };
    }

    private static void assertQuaternionEquals(Quaternionf expected, Quaternionf actual,
                                               String label) {
        Matrix4f expectedMatrix = new Matrix4f().rotation(expected);
        Matrix4f actualMatrix = new Matrix4f().rotation(actual);
        assertMatrixEquals(expectedMatrix, actualMatrix, label);
    }

    private static void assertMatrixEquals(Matrix4f expected, Matrix4f actual, String label) {
        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                assertEquals(expected.get(column, row), actual.get(column, row), EPSILON,
                        label + " cell(" + column + "," + row + ")");
            }
        }
    }
}