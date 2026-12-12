package dev.flymetothemcoo.api;

/**
 * One provider's temporary camera request. The request takes effect only if its sample wins.
 * It expires when the provider loses control or the local pilot session ends.
 *
 * @since 1.1
 */
public interface CameraOverrideHandle extends AutoCloseable {
    /** Release on the client thread. Repeated calls and expired handles have no effect. */
    @Override
    void close();
}
