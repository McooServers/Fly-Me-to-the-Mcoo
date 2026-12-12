package dev.flymetothemcoo.core.ia;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Vehicle performance statistic keys ported from ImmersiveAircraft 26.2 (GPL-3.0).
 */
public record VehicleStat(String name, boolean positive, float defaultValue) {
    private static final Map<String, VehicleStat> MUTABLE_STATS = new LinkedHashMap<>();
    public static final Map<String, VehicleStat> STATS = Collections.unmodifiableMap(MUTABLE_STATS);

    public static final VehicleStat ENGINE_SPEED = register("engineSpeed", true);
    public static final VehicleStat VERTICAL_SPEED = register("verticalSpeed", true);
    public static final VehicleStat YAW_SPEED = register("yawSpeed", true);
    public static final VehicleStat PITCH_SPEED = register("pitchSpeed", true);
    public static final VehicleStat PUSH_SPEED = register("pushSpeed", true);
    public static final VehicleStat BRAKE_FACTOR = register("brakeFactor", true, 0.95f);

    public static final VehicleStat ACCELERATION = register("acceleration", true, 1.0f);
    public static final VehicleStat DURABILITY = register("durability", true, 1.0f);
    public static final VehicleStat FIRE_RESISTANCE = register("fireResistance", true, 0.0f);
    public static final VehicleStat FUEL = register("fuel", false, 1.0f);

    public static final VehicleStat FRICTION = register("friction", false, 0.015f);
    public static final VehicleStat GLIDE_FACTOR = register("glideFactor", true);
    public static final VehicleStat LIFT = register("lift", true);

    public static final VehicleStat ROLL_FACTOR = register("rollFactor", true);
    public static final VehicleStat GROUND_PITCH = register("groundPitch", true);
    public static final VehicleStat STABILIZER = register("stabilizer", true, 0.0f);

    public static final VehicleStat WIND = register("wind", false);
    public static final VehicleStat MASS = register("mass", false, 1.0f);

    /** IA cockpit HUD toggle, parsed for compatibility only (platform does not enable it). */
    public static final VehicleStat HUD = register("hud", false, -1.0f);
    /** IA dials toggle, parsed for compatibility only (platform does not enable it). */
    public static final VehicleStat DIALS = register("dials", false, -1.0f);

    public static final VehicleStat GROUND_FRICTION = register("groundFriction", false, 0.95f);
    public static final VehicleStat WATER_FRICTION = register("waterFriction", false, 0.9f);
    public static final VehicleStat LAVA_FRICTION = register("lavaFriction", false, 0.7f);
    public static final VehicleStat ROTATION_DECAY = register("rotationDecay", false, 0.97f);
    public static final VehicleStat HORIZONTAL_DECAY = register("horizontalDecay", false, 0.97f);
    public static final VehicleStat VERTICAL_DECAY = register("verticalDecay", false, 0.97f);

    // Platform extensions for rotorcraft feel. They deliberately stay outside STATS so the
    // public IA-key inventory remains exactly the 26 authored keys; byName() still resolves them
    // for the properties parser.
    public static final VehicleStat HELICOPTER_AUTO_THROTTLE =
            new VehicleStat("helicopterAutoThrottle", true, 0.0f);
    public static final VehicleStat HELICOPTER_SPIN_UP_SECONDS =
            new VehicleStat("helicopterSpinUpSeconds", true, 2.5f);
    public static final VehicleStat HELICOPTER_TILT_RESPONSE =
            new VehicleStat("helicopterTiltResponse", true, 1.0f);
    public static final VehicleStat HELICOPTER_STRAFE_SPEED =
            new VehicleStat("helicopterStrafeSpeed", true, 0.0f);
    public static final VehicleStat HELICOPTER_FORWARD_BOOST =
            new VehicleStat("helicopterForwardBoost", true, 1.0f);

    public static final VehicleStat HELICOPTER_BRAKE_ACCELERATION =
            new VehicleStat("helicopterBrakeAcceleration", true, 10f);
    public static final VehicleStat HELICOPTER_ATTITUDE_DAMPING =
            new VehicleStat("helicopterAttitudeDamping", false, 0.90f);
    public static final VehicleStat HELICOPTER_CLIMB_SPEED =
            new VehicleStat("helicopterClimbSpeed", true, 5.5f);
    public static final VehicleStat HELICOPTER_DESCENT_SPEED =
            new VehicleStat("helicopterDescentSpeed", true, 4.5f);

    public static final VehicleStat SPACESHIP_FORWARD_SPEED = new VehicleStat("spaceshipForwardSpeed", true, 45f);
    public static final VehicleStat SPACESHIP_REVERSE_SPEED = new VehicleStat("spaceshipReverseSpeed", true, 10f);
    public static final VehicleStat SPACESHIP_STRAFE_SPEED = new VehicleStat("spaceshipStrafeSpeed", true, 10f);
    public static final VehicleStat SPACESHIP_VERTICAL_SPEED = new VehicleStat("spaceshipVerticalSpeed", true, 8f);
    public static final VehicleStat SPACESHIP_ACCELERATION = new VehicleStat("spaceshipAcceleration", true, 42f);
    public static final VehicleStat SPACESHIP_BRAKING = new VehicleStat("spaceshipBraking", true, 36f);

    private static final Map<String, VehicleStat> PLATFORM_STATS = java.util.stream.Stream.of(
            HELICOPTER_AUTO_THROTTLE, HELICOPTER_SPIN_UP_SECONDS, HELICOPTER_TILT_RESPONSE, HELICOPTER_STRAFE_SPEED,
            HELICOPTER_FORWARD_BOOST, HELICOPTER_BRAKE_ACCELERATION, HELICOPTER_ATTITUDE_DAMPING,
            HELICOPTER_CLIMB_SPEED, HELICOPTER_DESCENT_SPEED,
            SPACESHIP_FORWARD_SPEED, SPACESHIP_REVERSE_SPEED, SPACESHIP_STRAFE_SPEED, SPACESHIP_VERTICAL_SPEED,
            SPACESHIP_ACCELERATION, SPACESHIP_BRAKING)
            .collect(java.util.stream.Collectors.toUnmodifiableMap(VehicleStat::name, stat -> stat));

    /**
     * Optional server-authoritative ground taxi speed in blocks/second ({@code physics
     * .ground_taxi_speed}). Negative means "not configured": the solver keeps IA's legacy
     * {@code pushSpeed} formula. When configured, the ground 0-throttle steady speed converges
     * exactly to this value and {@code groundFriction} can no longer shift it.
     *
     * <p>Deliberately not registered in {@link #STATS}: the map documents the 26 IA 26.2 keys,
     * while this is a platform extension parsed from the modern {@code physics} block.</p>
     */
    public static final VehicleStat GROUND_TAXI_SPEED = new VehicleStat("groundTaxiSpeed", true, -1.0f);

    public static final VehicleStat TAKEOFF_ROLL_DISTANCE = new VehicleStat("takeoffRollDistance", true, 0f);
    public static final VehicleStat LANDING_BRAKE_DISTANCE = new VehicleStat("landingBrakeDistance", true, 0f);

    /** Optional pack advisory for flight instruments, separate from IA physics properties. */
    public static final VehicleStat STALL_SPEED = new VehicleStat("stallSpeed", true, Float.NaN);

    public static VehicleStat register(String name, boolean positive) {
        return register(name, positive, 0.0f);
    }

    public static VehicleStat register(String name, boolean positive, float defaultValue) {
        VehicleStat stat = new VehicleStat(name, positive, defaultValue);
        MUTABLE_STATS.put(name, stat);
        return stat;
    }

    public static VehicleStat byName(String name) {
        if (name == null) {
            return null;
        }
        VehicleStat stat = MUTABLE_STATS.get(name);
        return stat != null ? stat : PLATFORM_STATS.get(name);
    }
}
