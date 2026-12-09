package dev.flymetothemcoo.adapter262.client.camera;

/**
 * Non-mixin bridge implemented by {@code CameraMixin} so client code outside the mixin
 * package can read {@code Camera#calculateFov(float)} without triggering Mixin's
 * {@code IllegalClassLoadError}.
 */
public interface CameraFovAccess {
    float flyme$getFov(float tickDelta);
}
