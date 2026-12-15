package dev.flymetothemcoo.core.ia;

/**
 * Ground-engine ignition latch shared by the client audio controller and unit tests.
 *
 * <p>The legacy pulse fallback keyed the start cue off {@code engineTarget > 0.01}: that value
 * decays to zero within a second of releasing the throttle, so every tap of W/S/Space replayed
 * the engine-start sound. A road vehicle instead keeps its engine running while it moves, and
 * only shuts off after standing still with no throttle demand for a grace window (or as soon as
 * the driver leaves). This class is pure Java and has no Minecraft dependency.</p>
 */
public final class GroundEngineSoundState {
    /** Below this speed the vehicle counts as stationary, in metres per second. */
    public static final float MOVING_SPEED_MPS = 0.25f;

    /** Stationary, unthrottled ticks before the engine is considered shut off (20 Hz -> 3 s). */
    public static final int IDLE_SHUTDOWN_TICKS = 60;

    private boolean running;
    private int stationaryTicks;

    /**
     * Advances one client tick and returns {@code true} exactly once, on a genuine cold start:
     * the engine was off, the vehicle is stationary and the driver starts applying throttle.
     * Tapping the throttle while driving or within the idle grace window never retriggers.
     */
    public boolean tick(boolean driverPresent, boolean powered, boolean throttleDemand,
                        float speedMps) {
        float speed = Float.isFinite(speedMps) ? Math.max(0.0f, speedMps) : 0.0f;
        boolean moving = speed >= MOVING_SPEED_MPS;
        if (!driverPresent || !powered) {
            running = false;
            stationaryTicks = 0;
            return false;
        }
        if (moving || throttleDemand) {
            stationaryTicks = 0;
        } else {
            if (stationaryTicks < IDLE_SHUTDOWN_TICKS) {
                stationaryTicks++;
            }
            if (running && stationaryTicks >= IDLE_SHUTDOWN_TICKS) {
                running = false;
            }
        }
        if (!running && !moving && throttleDemand) {
            running = true;
            stationaryTicks = 0;
            return true;
        }
        return false;
    }

    public boolean running() {
        return running;
    }

    public int stationaryTicks() {
        return stationaryTicks;
    }

    public void reset() {
        running = false;
        stationaryTicks = 0;
    }
}