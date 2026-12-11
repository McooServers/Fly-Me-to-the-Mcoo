package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.flymetothemcoo.core.actuator.DoorRaycast;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Proves that the pure-Java door ray math uses the exact inverse of the matrix sequence in
 * {@code ProxyModelRenderer}: {@code Ry(-yaw) · Rx(pitch) · Rz(roll) · scale}.
 */
class DoorRaycastAlignmentTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void localPointsRoundTripThroughTheRendererMatrix() {
        float[][] angles = {
                {0f, 0f, 0f}, {90f, 0f, 0f}, {-37f, 18f, 9f},
                {123f, -42f, -31f}, {180f, 90f, 45f}};
        float[] local = {1.25f, -0.75f, 2.5f};
        for (float[] angle : angles) {
            float yaw = angle[0];
            float pitch = angle[1];
            float roll = angle[2];
            float scale = 1.7f;
            Matrix4f matrix = rendererMatrix(yaw, pitch, roll, scale);
            Vector3f world = matrix.transformPosition(new Vector3f(local[0], local[1], local[2]));
            float[] recovered = DoorRaycast.worldPointToLocal(
                    new float[] {world.x, world.y, world.z}, 0, 0, 0, yaw, pitch, roll, scale);
            assertVector(local, recovered);
        }
    }

    @Test
    void localDirectionsRoundTripThroughTheRendererMatrix() {
        float yaw = 61f;
        float pitch = -23f;
        float roll = 14f;
        float scale = 0.8f;
        Matrix4f matrix = rendererMatrix(yaw, pitch, roll, scale);
        Vector3f localOrigin = new Vector3f(0.4f, 0.2f, -0.3f);
        Vector3f localDirection = new Vector3f(0.35f, -0.2f, 0.914f).normalize();
        Vector3f worldOrigin = matrix.transformPosition(new Vector3f(localOrigin));
        Vector3f worldTip = matrix.transformPosition(
                new Vector3f(localOrigin).add(localDirection));
        Vector3f worldDirection = new Vector3f(worldTip).sub(worldOrigin).normalize();

        float[] recovered = DoorRaycast.worldDirectionToLocal(
                new float[] {worldDirection.x, worldDirection.y, worldDirection.z},
                yaw, pitch, roll);
        assertVector(new float[] {localDirection.x, localDirection.y, localDirection.z}, recovered);
    }

    @Test
    void doorHitUsesTheSameTransformAsTheRenderedModel() {
        // A door two blocks in front of a yaw-90 vehicle lives at world -X. The picking ray must
        // therefore travel along -X even though the authored hitbox uses local +Z.
        float yaw = 90f;
        dev.flymetothemcoo.core.actuator.DoorConfig door =
                new dev.flymetothemcoo.core.actuator.DoorConfig("side", "door_r", 10, 3f,
                        new dev.flymetothemcoo.core.actuator.DoorHitbox(0f, 0f, 2f,
                                1f, 1f, 0.5f),
                        new dev.flymetothemcoo.core.actuator.DoorHitbox(2f, 0f, 2f,
                                1f, 1f, 0.5f),
                        false, true, "", "");
        DoorRaycast.Hit hit = DoorRaycast.pickDoor(java.util.List.of(door), new float[] {0f},
                new float[] {0f, 0f, 0f}, new float[] {-1f, 0f, 0f},
                0, 0, 0, yaw, 0f, 0f, 1f);
        assertEquals(0, hit.doorIndex());
        assertEquals(1.5f, hit.distance(), EPSILON);
    }

    private static Matrix4f rendererMatrix(float yaw, float pitch, float roll, float scale) {
        return new Matrix4f()
                .rotateY((float) Math.toRadians(-yaw))
                .rotateX((float) Math.toRadians(pitch))
                .rotateZ((float) Math.toRadians(roll))
                .scale(scale);
    }

    private static void assertVector(float[] expected, float[] actual) {
        assertEquals(expected[0], actual[0], EPSILON);
        assertEquals(expected[1], actual[1], EPSILON);
        assertEquals(expected[2], actual[2], EPSILON);
    }
}