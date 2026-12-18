package dev.flymetothemcoo.api;

/**
 * One provider's temporary camera request. The request takes effect only if its sample wins.
 * It expires when the provider loses control or the local pilot session ends.
 *
 * <p>Since API 1.5 the handle can also adjust a winning ground follow camera through
 * {@link #setGroundLook(float, float)} and {@link #setThirdPersonYawOffset(float)}. All staging
 * methods stay scoped to the winning provider sample and are ignored after release.</p>
 *
 * @since 1.1
 */
public interface CameraOverrideHandle extends AutoCloseable {
    /**
     * Stages a view-only look offset for a spaceship camera. Positive yaw looks right and positive
     * pitch looks down. The client clamps the offsets, ignores non-finite values and applies the
     * rotation after the full body attitude, so it also works during an Alt third-person orbit.
     *
     * @param yaw look yaw in degrees, positive right
     * @param pitch look pitch in degrees, positive down
     * @return true if accepted for the current provider sample
     * @since 1.6
     */
    default boolean setShipLook(float yaw, float pitch) { return false; }

    /**
     * Stages a view-only look offset for a helicopter or rotorcraft camera. Positive yaw looks
     * right and positive pitch looks down. The offset is applied after the full body attitude,
     * so it also works during an Alt third-person orbit. Non-finite values are ignored by the
     * client, and the request only takes effect when this provider sample wins.
     *
     * @param yaw   look yaw in degrees, positive right
     * @param pitch look pitch in degrees, positive down
     * @return true if accepted for the current provider sample
     * @since 1.7
     */
    default boolean setRotorLook(float yaw, float pitch) { return false; }
    /**
     * Absolute look relative to vehicle heading for a ground camera. Positive right and down.
     * Interpolated across the winning sample.
     *
     * @param yaw look yaw in degrees, positive right
     * @param pitch look pitch in degrees, positive down
     * @return true if accepted for the current provider sample
     * @since 1.5
     */
    default boolean setGroundLook(float yaw, float pitch) { return false; }
    /**
     * Ground follow camera offset in degrees, positive towards increasing Minecraft yaw.
     *
     * @param degrees yaw offset in degrees
     * @return true if accepted for the current provider sample
     * @since 1.5
     */
    default boolean setThirdPersonYawOffset(float degrees) { return false; }
    /**
     * Stages an additive third-person offset in blocks for the current provider sample.
     * Positive values move right, up and farther from the seat in the active camera basis.
     * Each axis must be finite. The client bounds lateral and vertical offsets to eight
     * blocks and distance to sixteen, with five extra blocks behind spaceships for dynamic pullback.
     * Zero on all axes restores the normal camera position.
     *
     * @param right offset to the right in blocks
     * @param up upward offset in blocks
     * @param distance additional distance behind the viewing position in blocks
     * @return true if accepted for the current provider sample
     */
    default boolean setThirdPersonOffset(float right, float up, float distance) {
        return false;
    }

    /**
     * Stages a view-only look pitch.
     * @param down pitch offset in degrees, positive looking down
     * @return true if accepted for the current provider sample
     */
    default boolean setViewPitchOffset(float down) {
        return false;
    }

    /**
     * Keeps view pitch aligned with the airframe, including during horizontal free look.
     * @param locked whether to align the view pitch
     * @return true if accepted for the current provider sample
     */
    default boolean setViewPitchLocked(boolean locked) {
        return false;
    }

    /** Release on the client thread. Repeated calls and expired handles have no effect. */
    @Override
    void close();
}
