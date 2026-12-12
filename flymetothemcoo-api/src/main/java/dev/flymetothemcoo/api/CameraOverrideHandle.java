package dev.flymetothemcoo.api;

/**
 * One provider's temporary camera request. The request takes effect only if its sample wins.
 * It expires when the provider loses control or the local pilot session ends.
 *
 * @since 1.1
 */
public interface CameraOverrideHandle extends AutoCloseable {
    /**
     * Stages an additive third-person offset in blocks for the current provider sample.
     * Positive values move right, up and farther from the seat in the active camera basis.
     * Each axis must be finite. The client bounds lateral and vertical offsets to eight
     * blocks and distance to sixteen. Zero on all axes restores the normal camera position.
     *
     * @return true if accepted by the client; the offset takes effect only if the sample wins
     */
    default boolean setThirdPersonOffset(float right, float up, float distance) {
        return false;
    }

    /** Stages a view-only look pitch in degrees. Positive values look down. */
    default boolean setViewPitchOffset(float down) {
        return false;
    }

    /** Keep view pitch aligned with the airframe, including during horizontal free look. */
    default boolean setViewPitchLocked(boolean locked) {
        return false;
    }

    /** Release on the client thread. Repeated calls and expired handles have no effect. */
    @Override
    void close();
}
