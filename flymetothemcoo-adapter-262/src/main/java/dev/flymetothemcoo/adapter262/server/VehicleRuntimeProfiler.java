package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.core.physics.SweptBlockCollision;
import java.util.Locale;

/**
 * Dev-only per-phase profiler shared by {@link VehicleRuntime}, the collision resolver and
 * {@link VehicleBenchmark}. All state is static and only touched when profiling is enabled, so the
 * normal tick path pays a single boolean read and no allocation.
 */
final class VehicleRuntimeProfiler {
    private static boolean profiling;
    private static long profileTicks;
    private static long profilePhysicsNanos;
    private static long profileEntityNanos;
    private static long profileTelemetryNanos;
    private static long profileCollisionClearNanos;
    private static long profileCollisionOverlapNanos;
    private static long profileCollisionBlockedNanos;
    private static long profileCollisionNoMoveNanos;
    private static long profileCollisionClearCount;
    private static long profileCollisionOverlapCount;
    private static long profileCollisionBlockedCount;
    private static long profileCollisionNoMoveCount;
    private static long profileCollisionBlockedXCount;
    private static long profileCollisionBlockedYCount;
    private static long profileCollisionBlockedZCount;

    private VehicleRuntimeProfiler() {
    }

    static boolean enabled() {
        return profiling;
    }

    static void setEnabled(boolean enabled) {
        profiling = enabled;
        reset();
    }

    static void reset() {
        profileTicks = 0L;
        profilePhysicsNanos = 0L;
        profileEntityNanos = 0L;
        profileTelemetryNanos = 0L;
        profileCollisionClearNanos = 0L;
        profileCollisionOverlapNanos = 0L;
        profileCollisionBlockedNanos = 0L;
        profileCollisionNoMoveNanos = 0L;
        profileCollisionClearCount = 0L;
        profileCollisionOverlapCount = 0L;
        profileCollisionBlockedCount = 0L;
        profileCollisionNoMoveCount = 0L;
        profileCollisionBlockedXCount = 0L;
        profileCollisionBlockedYCount = 0L;
        profileCollisionBlockedZCount = 0L;
    }

    static void recordTick(long physicsNanos, long entityNanos, long telemetryNanos) {
        profileTicks++;
        profilePhysicsNanos += physicsNanos;
        profileEntityNanos += entityNanos;
        profileTelemetryNanos += telemetryNanos;
    }

    static void recordCollision(int outcome, long nanos,
                                boolean blockedX, boolean blockedY, boolean blockedZ) {
        switch (outcome) {
            case SweptBlockCollision.OUTCOME_CLEAR -> {
                profileCollisionClearNanos += nanos;
                profileCollisionClearCount++;
            }
            case SweptBlockCollision.OUTCOME_OVERLAPPING -> {
                profileCollisionOverlapNanos += nanos;
                profileCollisionOverlapCount++;
            }
            case SweptBlockCollision.OUTCOME_BLOCKED -> {
                profileCollisionBlockedNanos += nanos;
                profileCollisionBlockedCount++;
                if (blockedX) {
                    profileCollisionBlockedXCount++;
                }
                if (blockedY) {
                    profileCollisionBlockedYCount++;
                }
                if (blockedZ) {
                    profileCollisionBlockedZCount++;
                }
            }
            default -> {
                profileCollisionNoMoveNanos += nanos;
                profileCollisionNoMoveCount++;
            }
        }
    }

    /** Average microseconds per vehicle-tick for each measured phase. */
    static String summary() {
        if (profileTicks <= 0L) {
            return "profile=empty";
        }
        double physics = profilePhysicsNanos / (double) profileTicks / 1000.0;
        double entity = profileEntityNanos / (double) profileTicks / 1000.0;
        double telemetry = profileTelemetryNanos / (double) profileTicks / 1000.0;
        return String.format(Locale.ROOT,
                "profile vehicleTicks=%d physics=%.3f us entityWrite=%.3f us telemetry=%.3f us "
                        + "total=%.3f us | collision clear=%.3f us(n=%d) overlap=%.3f us(n=%d) "
                        + "blocked=%.3f us(n=%d) noMove=%.3f us(n=%d) blockedAxes x=%d y=%d z=%d",
                profileTicks, physics, entity, telemetry, physics + entity + telemetry,
                averageMicros(profileCollisionClearNanos, profileCollisionClearCount),
                profileCollisionClearCount,
                averageMicros(profileCollisionOverlapNanos, profileCollisionOverlapCount),
                profileCollisionOverlapCount,
                averageMicros(profileCollisionBlockedNanos, profileCollisionBlockedCount),
                profileCollisionBlockedCount,
                averageMicros(profileCollisionNoMoveNanos, profileCollisionNoMoveCount),
                profileCollisionNoMoveCount,
                profileCollisionBlockedXCount, profileCollisionBlockedYCount,
                profileCollisionBlockedZCount);
    }

    private static double averageMicros(long nanos, long count) {
        return count <= 0L ? 0.0 : nanos / (double) count / 1000.0;
    }
}
