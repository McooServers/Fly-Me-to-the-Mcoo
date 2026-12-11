package dev.flymetothemcoo.core.actuator;

import java.util.List;

/**
 * Pure-Java door aiming math shared by the client interaction hook and unit tests.
 *
 * <p>Door hitboxes are authored in the BlockBench model's local space. The world transform applied
 * by {@code ProxyModelRenderer} is, in order, {@code Ry(-yaw) · Rx(pitch) · Rz(roll) · scale}.
 * Aiming therefore maps the world ray through the exact inverse
 * {@code Rz(-roll) · Rx(-pitch) · Ry(yaw) · (1/scale)} before intersecting the AABBs. Keeping this
 * in core (instead of the renderer) makes the convention directly testable.</p>
 */
public final class DoorRaycast {
    public static final float EPSILON = 1.0E-6f;
    private static final float DEGREES_TO_RADIANS = (float) (Math.PI / 180.0);

    private DoorRaycast() {
    }

    /** Nearest-door result: door index plus the hit distance in world blocks. */
    public record Hit(int doorIndex, float distance) {
    }

    /**
     * Converts a normalized world-space direction into model-local space.
     * Mirrors JOML's {@code Axis.YP/XP/ZP} rotation matrices used by the renderer.
     */
    public static float[] worldDirectionToLocal(float[] worldDirection, float yaw, float pitch,
                                                float roll) {
        float[] direction = normalize(worldDirection);
        rotateY(direction, yaw);
        rotateX(direction, -pitch);
        rotateZ(direction, -roll);
        return normalize(direction);
    }

    /** Converts a world point to model-local space, including the uniform model scale. */
    public static float[] worldPointToLocal(float[] worldPoint, double entityX, double entityY,
                                            double entityZ, float yaw, float pitch, float roll,
                                            float scale) {
        float safeScale = Float.isFinite(scale) && scale > EPSILON ? scale : 1.0f;
        float[] point = {
                (float) (worldPoint[0] - entityX),
                (float) (worldPoint[1] - entityY),
                (float) (worldPoint[2] - entityZ)};
        rotateY(point, yaw);
        rotateX(point, -pitch);
        rotateZ(point, -roll);
        point[0] /= safeScale;
        point[1] /= safeScale;
        point[2] /= safeScale;
        return point;
    }

    /** Interpolates the closed/open hitbox by the smoothed door progress in {@code [0, 1]}. */
    public static float[] interpolatedAabb(DoorHitbox closed, DoorHitbox open, float progress) {
        DoorHitbox from = closed == null ? DoorHitbox.DEFAULT : closed;
        DoorHitbox to = open == null ? from : open;
        float t = clamp01(progress);
        float centerX = lerp(from.centerX(), to.centerX(), t);
        float centerY = lerp(from.centerY(), to.centerY(), t);
        float centerZ = lerp(from.centerZ(), to.centerZ(), t);
        float halfX = lerp(from.halfX(), to.halfX(), t);
        float halfY = lerp(from.halfY(), to.halfY(), t);
        float halfZ = lerp(from.halfZ(), to.halfZ(), t);
        return new float[] {
                centerX - halfX, centerY - halfY, centerZ - halfZ,
                centerX + halfX, centerY + halfY, centerZ + halfZ};
    }

    /**
     * Slab ray/AABB intersection. Returns the entry distance in local units, or {@link Float#NaN}
     * when the ray misses or the hit lies outside {@code [0, maxLocalDistance]}.
     */
    public static float intersectAabb(float[] origin, float[] direction, float[] aabb,
                                      float maxLocalDistance) {
        if (origin == null || direction == null || aabb == null
                || origin.length != 3 || direction.length != 3 || aabb.length != 6) {
            return Float.NaN;
        }
        float tMin = 0f;
        float tMax = Math.max(0f, maxLocalDistance);
        for (int axis = 0; axis < 3; axis++) {
            float originAxis = origin[axis];
            float directionAxis = direction[axis];
            float min = aabb[axis];
            float max = aabb[axis + 3];
            if (Math.abs(directionAxis) < EPSILON) {
                if (originAxis < min || originAxis > max) {
                    return Float.NaN;
                }
                continue;
            }
            float inverse = 1.0f / directionAxis;
            float near = (min - originAxis) * inverse;
            float far = (max - originAxis) * inverse;
            if (near > far) {
                float swap = near;
                near = far;
                far = swap;
            }
            tMin = Math.max(tMin, near);
            tMax = Math.min(tMax, far);
            if (tMin > tMax) {
                return Float.NaN;
            }
        }
        return tMin;
    }

    /**
     * Picks the nearest door under a world-space eye ray. Each door is limited by its own
     * {@code reach}; the returned distance is in world blocks.
     */
    public static Hit pickDoor(List<DoorConfig> doors, float[] doorProgress, float[] eyePosition,
                               float[] lookDirection, double entityX, double entityY,
                               double entityZ, float yaw, float pitch, float roll, float scale) {
        if (doors == null || doors.isEmpty() || eyePosition == null || lookDirection == null) {
            return null;
        }
        float safeScale = Float.isFinite(scale) && scale > EPSILON ? scale : 1.0f;
        float[] localOrigin = worldPointToLocal(eyePosition, entityX, entityY, entityZ,
                yaw, pitch, roll, safeScale);
        float[] localDirection = worldDirectionToLocal(lookDirection, yaw, pitch, roll);

        int bestIndex = -1;
        float bestDistance = Float.POSITIVE_INFINITY;
        for (int index = 0; index < doors.size(); index++) {
            DoorConfig door = doors.get(index);
            if (door == null || !Float.isFinite(door.reach())) {
                continue;
            }
            float progress = doorProgress != null && index < doorProgress.length
                    ? doorProgress[index] : 0f;
            float[] aabb = interpolatedAabb(door.closedHitbox(), door.openHitbox(), progress);
            float localHit = intersectAabb(localOrigin, localDirection, aabb,
                    door.reach() / safeScale);
            if (!Float.isFinite(localHit)) {
                continue;
            }
            float worldDistance = localHit * safeScale;
            if (worldDistance > door.reach() || worldDistance >= bestDistance) {
                continue;
            }
            bestDistance = worldDistance;
            bestIndex = index;
        }
        return bestIndex < 0 ? null : new Hit(bestIndex, bestDistance);
    }

    static void rotateY(float[] vector, float degrees) {
        float radians = degrees * DEGREES_TO_RADIANS;
        float cosine = (float) Math.cos(radians);
        float sine = (float) Math.sin(radians);
        float x = vector[0];
        float z = vector[2];
        // Right-handed JOML rotation: local +Z under Ry(-yaw=90) points to world -X.
        vector[0] = cosine * x + sine * z;
        vector[2] = -sine * x + cosine * z;
    }

    static void rotateX(float[] vector, float degrees) {
        float radians = degrees * DEGREES_TO_RADIANS;
        float cosine = (float) Math.cos(radians);
        float sine = (float) Math.sin(radians);
        float y = vector[1];
        float z = vector[2];
        vector[1] = cosine * y - sine * z;
        vector[2] = sine * y + cosine * z;
    }

    static void rotateZ(float[] vector, float degrees) {
        float radians = degrees * DEGREES_TO_RADIANS;
        float cosine = (float) Math.cos(radians);
        float sine = (float) Math.sin(radians);
        float x = vector[0];
        float y = vector[1];
        vector[0] = cosine * x - sine * y;
        vector[1] = sine * x + cosine * y;
    }

    private static float[] normalize(float[] vector) {
        float length = (float) Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1]
                + vector[2] * vector[2]);
        if (!Float.isFinite(length) || length < EPSILON) {
            return new float[] {0f, 0f, 1f};
        }
        return new float[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }
}