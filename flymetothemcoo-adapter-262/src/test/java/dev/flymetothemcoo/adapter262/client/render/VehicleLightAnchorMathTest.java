package dev.flymetothemcoo.adapter262.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

/** Pure coordinate conversion for bone-anchored vehicle lights (P6-2). */
class VehicleLightAnchorMathTest {
    private static final float EPSILON = 1.0E-6f;

    @Test
    void withoutACenterTheComponentPositionIsAlreadyBoneLocal() {
        assertArrayEquals(new float[] {-6f, 8f, 20f},
                VehicleLightRenderer.boneComponentLocal(
                        new float[] {-6f, 8f, 20f}, null), EPSILON);
    }

    @Test
    void withACenterTheComponentIsOffsetFromTheAuthoredPivot() {
        float[] left = VehicleLightRenderer.boneComponentLocal(
                new float[] {-6f, 8f, 20f}, new float[] {0f, 8f, 0f});
        float[] right = VehicleLightRenderer.boneComponentLocal(
                new float[] {6f, 8f, 20f}, new float[] {0f, 8f, 0f});
        assertArrayEquals(new float[] {-6f, 0f, 20f}, left, EPSILON);
        assertArrayEquals(new float[] {6f, 0f, 20f}, right, EPSILON);
        assertArrayEquals(new float[] {-12f, 0f, 0f},
                new float[] {left[0] - right[0], left[1] - right[1], left[2] - right[2]},
                EPSILON, "left and right lamps stay 12 model pixels apart");
    }

    @Test
    void malformedInputsDegradeToTheBoneOrigin() {
        assertArrayEquals(new float[] {0f, 0f, 0f},
                VehicleLightRenderer.boneComponentLocal(null, new float[] {1f, 2f, 3f}),
                EPSILON);
        assertArrayEquals(new float[] {0f, 0f, 0f},
                VehicleLightRenderer.boneComponentLocal(new float[] {1f}, null), EPSILON);
    }
}
