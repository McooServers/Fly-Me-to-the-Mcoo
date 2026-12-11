package dev.flymetothemcoo.core.actuator;

/**
 * Pure-Java axis-aligned door interaction volume expressed in the model's local space.
 *
 * <p>Doors are toggled server-authoritatively; this volume only feeds the server-side reach and
 * open/closed hitbox accounting so no client can invent an interaction target.</p>
 */
public record DoorHitbox(
        float centerX,
        float centerY,
        float centerZ,
        float halfX,
        float halfY,
        float halfZ) {

    public static final float MAX_COORDINATE = 4096.0f;
    public static final float MAX_HALF = 64.0f;
    public static final DoorHitbox DEFAULT = new DoorHitbox(0f, 0f, 0f, 0.5f, 0.5f, 0.5f);

    public DoorHitbox {
        centerX = finite(centerX);
        centerY = finite(centerY);
        centerZ = finite(centerZ);
        halfX = half(halfX);
        halfY = half(halfY);
        halfZ = half(halfZ);
        if (Math.abs(centerX) > MAX_COORDINATE || Math.abs(centerY) > MAX_COORDINATE
                || Math.abs(centerZ) > MAX_COORDINATE) {
            throw new IllegalArgumentException("DOOR_HITBOX_INVALID: center out of bounds");
        }
    }

    public static DoorHitbox of(float[] center, float[] half) {
        if (center == null || center.length != 3 || half == null || half.length != 3) {
            throw new IllegalArgumentException("DOOR_HITBOX_INVALID: center/half must have 3 values");
        }
        return new DoorHitbox(center[0], center[1], center[2], half[0], half[1], half[2]);
    }

    private static float finite(float value) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("DOOR_HITBOX_INVALID: non-finite value");
        }
        return value;
    }

    private static float half(float value) {
        float normalized = finite(value);
        if (normalized <= 0f || normalized > MAX_HALF) {
            throw new IllegalArgumentException("DOOR_HITBOX_INVALID: half size must be within (0, "
                    + MAX_HALF + "]");
        }
        return normalized;
    }
}