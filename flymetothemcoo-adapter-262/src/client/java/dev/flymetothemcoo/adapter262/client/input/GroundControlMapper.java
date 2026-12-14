package dev.flymetothemcoo.adapter262.client.input;

/**
 * Pure ground-vehicle key reinterpretation shared by the input sender and unit tests (P6-2).
 *
 * <p>Ground packs reuse the existing aircraft bindings: {@code W}/{@code Space} are alternate
 * forward throttles (never additive), {@code S} is the foot brake that automatically transitions
 * to reverse once stopped, {@code A}/{@code D} steer, and {@code Left Shift} is the handbrake.
 * Pressing forward and reverse together is the "both pedals" emergency brake instead of two
 * competing throttle values.</p>
 *
 * <p>The server's {@code GroundPhysicsSolver} implements {@code S} as
 * {@code throttle < -0.05 && !brakePedal}: sending a negative throttle with {@code brake=true}
 * would stop in the braking branch and never enter reverse, so {@code S} must always produce
 * {@code brake=false}.</p>
 */
public final class GroundControlMapper {
    /** One ground control sample; {@code steer} keeps the platform's left-positive convention. */
    public record Controls(float throttle, float steer, boolean brake, boolean handbrake) {
    }

    private GroundControlMapper() {
    }

    /**
     * Maps the raw key state. {@code forwardPrimary} is {@code W}, {@code forwardSecondary} is
     * {@code Space}, {@code reverse} is {@code S}, {@code left}/{@code right} are {@code A}/{@code D},
     * {@code handbrake} is {@code Left Shift}.
     */
    public static Controls map(boolean forwardPrimary, boolean forwardSecondary, boolean reverse,
                               boolean left, boolean right, boolean handbrake) {
        boolean forward = forwardPrimary || forwardSecondary;
        float throttle;
        boolean brake;
        if (forward && reverse) {
            throttle = 0f;
            brake = true;
        } else if (forward) {
            throttle = 1f;
            brake = false;
        } else if (reverse) {
            throttle = -1f;
            brake = false;
        } else {
            throttle = 0f;
            brake = false;
        }
        float steer = 0f;
        if (left) {
            steer += 1f;
        }
        if (right) {
            steer -= 1f;
        }
        return new Controls(throttle, steer, brake, handbrake);
    }

    /** Ground vehicles use {@code G} for the horn instead of the landing-gear toggle. */
    public static boolean hornInsteadOfGear(boolean groundVehicle) {
        return groundVehicle;
    }
}
