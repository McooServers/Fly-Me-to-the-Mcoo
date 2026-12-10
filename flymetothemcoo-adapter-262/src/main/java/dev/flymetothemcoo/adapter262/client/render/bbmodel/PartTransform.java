package dev.flymetothemcoo.adapter262.client.render.bbmodel;

/**
 * Minimal transform surface for {@link ModelPartRenderHandler}. The world renderer adapts a
 * Minecraft {@code PoseStack} to this interface; unit tests use a recording fake. Keeping this
 * interface free of Minecraft types is what lets movable-part logic be tested without a client.
 */
public interface PartTransform {
    void translate(float x, float y, float z);

    void rotateDegrees(float x, float y, float z);

    void scale(float x, float y, float z);
}