package dev.flymetothemcoo.adapter262.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Locks the 26.2 submit-space contract: {@code EntityRenderDispatcher} already translates by
 * {@code entityPos - cameraPos}, so the camera in object-local space is the inverse origin. The
 * old "inverse * (cameraPos - entityPos)" formula applies the dispatcher translation twice.
 */
class LightCameraAnchorTest {
    @Test
    void inverseOriginReturnsCameraInObjectSpaceWithoutDoubleTranslation() {
        float entityX = -10.0f;
        float entityY = 20.0f;
        float entityZ = 5.0f;
        float cameraX = 3.0f;
        float cameraY = -4.0f;
        float cameraZ = 8.0f;
        Matrix4f pose = new Matrix4f()
                .translate(entityX - cameraX, entityY - cameraY, entityZ - cameraZ)
                .rotateY(0.37f)
                .rotateX(-0.21f)
                .scale(1.5f);

        Matrix4f inverseScratch = new Matrix4f();
        Vector3f actual = LightCameraAnchor.inverseOrigin(pose, inverseScratch, new Vector3f());

        Matrix4f inverse = new Matrix4f(pose).invert();
        Vector3f expected = inverse.transformPosition(new Vector3f());
        assertEquals(expected.x, actual.x, 1.0E-5f);
        assertEquals(expected.y, actual.y, 1.0E-5f);
        assertEquals(expected.z, actual.z, 1.0E-5f);

        // This is the previous formula. Its translation is applied twice by the inverse, so it
        // lands at roughly 2x the true local camera position and flips the flare facing test.
        Vector3f legacy = inverse.transformPosition(
                new Vector3f(cameraX - entityX, cameraY - entityY, cameraZ - entityZ));
        assertEquals(actual.x * 2.0f, legacy.x, 1.0E-4f);
        assertEquals(actual.y * 2.0f, legacy.y, 1.0E-4f);
        assertEquals(actual.z * 2.0f, legacy.z, 1.0E-4f);
        assertTrue(legacy.distance(actual) > 1.0f,
                "the old double-offset must be measurably different from the correct anchor");
        assertTrue(inverseScratch.equals(new Matrix4f(pose).invert(), 1.0E-5f),
                "helper must fill the supplied inverse scratch");
    }

    @Test
    void inverseOriginKeepsPoseUnchangedAndHandlesTranslationOnly() {
        Matrix4f pose = new Matrix4f().translate(-7.0f, 11.0f, -3.0f);
        Matrix4f original = new Matrix4f(pose);
        LightCameraAnchor.inverseOrigin(pose, new Matrix4f(), new Vector3f());
        assertTrue(pose.equals(original, 1.0E-6f), "pose must not be mutated");

        Vector3f local = LightCameraAnchor.inverseOrigin(new Matrix4f(pose),
                new Matrix4f(), new Vector3f());
        // inverse of T(-7,11,-3) maps the origin to (7,-11,3)
        assertEquals(7.0f, local.x, 1.0E-6f);
        assertEquals(-11.0f, local.y, 1.0E-6f);
        assertEquals(3.0f, local.z, 1.0E-6f);
    }
}