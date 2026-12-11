package dev.flymetothemcoo.adapter262.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Camera-space helper for the light renderer.
 *
 * <p>Minecraft 26.2's {@code EntityRenderDispatcher} translates the entity pose by
 * {@code entityPos - cameraPos} before {@code EntityRenderer#submit}, so the render-time pose maps
 * model-local coordinates into a space whose camera sits exactly at {@code (0, 0, 0)}. The camera
 * in object-local space is therefore the inverse pose applied to the origin, not the inverse pose
 * applied to {@code cameraPos - entityPos} (which would add the dispatcher translation twice).</p>
 */
public final class LightCameraAnchor {
    private LightCameraAnchor() {
    }

    /**
     * Writes the camera position in the object-local frame into {@code destination}.
     *
     * @param pose          object-local to camera-relative pose
     * @param inverseScratch scratch matrix, overwritten with {@code pose^-1}
     * @param destination   receives the inverse origin
     */
    public static Vector3f inverseOrigin(Matrix4f pose, Matrix4f inverseScratch,
                                         Vector3f destination) {
        inverseScratch.set(pose).invert();
        return inverseScratch.getTranslation(destination);
    }
}