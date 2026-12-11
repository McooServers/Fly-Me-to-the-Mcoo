package dev.flymetothemcoo.core.render;

/**
 * Near-ground hysteresis for landing/taxi light gating.
 *
 * <p>Entering the near band is immediate; leaving requires the distance to exceed the exit
 * threshold for a continuous hold period. The terrain probe itself is supplied by the client.</p>
 */
public final class NearGroundHysteresis {
    public static final float DEFAULT_ENTER_DISTANCE = 20f;
    public static final float DEFAULT_EXIT_DISTANCE = 25f;
    public static final int DEFAULT_HOLD_TICKS = 10;

    private final float enterDistance;
    private final float exitDistance;
    private final int holdTicks;
    private boolean nearGround;
    private int aboveExitTicks;

    public NearGroundHysteresis() {
        this(DEFAULT_ENTER_DISTANCE, DEFAULT_EXIT_DISTANCE, DEFAULT_HOLD_TICKS);
    }

    public NearGroundHysteresis(float enterDistance, float exitDistance, int holdTicks) {
        this.enterDistance = Math.max(0f, enterDistance);
        this.exitDistance = Math.max(this.enterDistance, exitDistance);
        this.holdTicks = Math.max(1, holdTicks);
    }

    public boolean update(float terrainDistance) {
        if (!Float.isFinite(terrainDistance)) {
            return nearGround;
        }
        if (terrainDistance < enterDistance) {
            nearGround = true;
            aboveExitTicks = 0;
        } else if (terrainDistance > exitDistance) {
            if (nearGround) {
                aboveExitTicks++;
                if (aboveExitTicks >= holdTicks) {
                    nearGround = false;
                    aboveExitTicks = 0;
                }
            }
        } else {
            // Inside the hysteresis band: keep the current state and cancel the exit countdown.
            aboveExitTicks = 0;
        }
        return nearGround;
    }

    public boolean nearGround() {
        return nearGround;
    }

    public void reset() {
        nearGround = false;
        aboveExitTicks = 0;
    }
}