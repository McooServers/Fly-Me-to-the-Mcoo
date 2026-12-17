package dev.flymetothemcoo.api;

/**
 * Immutable, pilot-only HUD sample on the same replay clock as {@link VehicleAttitude}.
 * Resource values are discrete server samples. Missing numbers and undefined ratios are NaN.
 * A missing vehicle, unconfirmed session or an older server yields an empty query.
 *
 * @since 1.2
 */
public final class VehicleStatus {
    private final String instanceId;
    private final String definitionId;
    private final int serverTick;
    private final float partialTick;
    private final float throttle;
    private final float enginePower;
    private final float fuel;
    private final float maxFuel;
    private final float health;
    private final float maxHealth;
    private final boolean powerAvailable;
    private final boolean afterburner;
    private final boolean lowFuelAlert;
    private final boolean lowHealthAlert;
    private final boolean gearDeployed;
    private final boolean lightsOn;
    private final boolean autodrive;

    /**
     * Creates a snapshot from a single server sample.
     * @param instanceId instance UUID
     * @param definitionId pack definition ID
     * @param serverTick tick of the selected server sample
     * @param partialTick client render fraction
     * @param throttle HUD throttle in {@code [0, 1]}; spaceships report the absolute value of the
     *                 signed longitudinal thrust command
     * @param enginePower smoothed engine power
     * @param fuel remaining fuel
     * @param maxFuel tank capacity
     * @param health remaining durability
     * @param maxHealth maximum durability
     * @param powerAvailable server HUD power availability
     * @param afterburner active afterburner
     * @param lowFuelAlert filtered fuel warning
     * @param lowHealthAlert filtered durability warning
     * @param gearDeployed landing gear deployed
     * @param lightsOn lights enabled
     * @param autodrive platform development driver active
     */
    public VehicleStatus(String instanceId, String definitionId, int serverTick, float partialTick,
                         float throttle, float enginePower, float fuel, float maxFuel,
                         float health, float maxHealth, boolean powerAvailable, boolean afterburner,
                         boolean lowFuelAlert, boolean lowHealthAlert, boolean gearDeployed,
                         boolean lightsOn, boolean autodrive) {
        this.instanceId = instanceId == null ? "" : instanceId;
        this.definitionId = definitionId == null ? "" : definitionId;
        this.serverTick = serverTick;
        this.partialTick = normalized(partialTick);
        this.throttle = normalized(throttle);
        this.enginePower = normalized(enginePower);
        this.maxFuel = capacity(maxFuel);
        this.fuel = amount(fuel, this.maxFuel);
        this.maxHealth = capacity(maxHealth);
        this.health = amount(health, this.maxHealth);
        this.powerAvailable = powerAvailable;
        this.afterburner = afterburner;
        this.lowFuelAlert = lowFuelAlert;
        this.lowHealthAlert = lowHealthAlert;
        this.gearDeployed = gearDeployed;
        this.lightsOn = lightsOn;
        this.autodrive = autodrive;
    }

    private static float normalized(float value) {
        return Float.isFinite(value) ? Math.clamp(value, 0f, 1f) : Float.NaN;
    }

    private static float capacity(float value) {
        return Float.isFinite(value) && value > 0f ? value : Float.NaN;
    }

    private static float amount(float value, float maximum) {
        return Float.isFinite(value) && Float.isFinite(maximum) ? value : Float.NaN;
    }

    /** {@return the current local pilot's vehicle UUID string} */
    public String instanceId() { return instanceId; }
    /** {@return the pack definition ID} */
    public String definitionId() { return definitionId; }
    /** {@return authoritative tick of this 10 Hz sample} */
    public int serverTick() { return serverTick; }
    /** {@return the render fraction used to select this sample} */
    public float partialTick() { return partialTick; }
    /**
     * {@return HUD throttle in {@code [0, 1]}; spaceships report the absolute value of the signed
     * longitudinal thrust command}
     */
    public float throttle() { return throttle; }
    /**
     * {@return the same value as {@link #throttle()}; spaceships return the absolute longitudinal
     * thrust command}
     */
    public float engineTarget() { return throttle; }
    /** {@return smoothed engine power in [0, 1], which can lag the target} */
    public float enginePower() { return enginePower; }
    /** {@return remaining fuel, or NaN for a vehicle without a tank} */
    public float fuel() { return fuel; }
    /** {@return maximum fuel, or NaN for a vehicle without a tank} */
    public float maxFuel() { return maxFuel; }
    /** {@return remaining durability} */
    public float health() { return health; }
    /** {@return maximum durability} */
    public float maxHealth() { return maxHealth; }
    /** {@return remaining fuel fraction in [0, 1], or NaN when unavailable} */
    public float fuelRatio() { return Math.clamp(fuel / maxFuel, 0f, 1f); }
    /** {@return remaining durability fraction in [0, 1], or NaN when unavailable} */
    public float healthRatio() { return Math.clamp(health / maxHealth, 0f, 1f); }
    /** {@return whether the server allows power and the engine currently delivers positive power} */
    public boolean powered() { return powerAvailable && enginePower > 0f; }
    /** {@return whether fuel and durability allow power, even with the engine stopped} */
    public boolean powerAvailable() { return powerAvailable; }
    /** {@return whether afterburner is currently active} */
    public boolean afterburner() { return afterburner; }
    /** {@return the server's low-fuel warning after the instance preference is applied} */
    public boolean lowFuelAlert() { return lowFuelAlert; }
    /** {@return the server's low-durability warning after the instance preference is applied} */
    public boolean lowHealthAlert() { return lowHealthAlert; }
    /** {@return the landing gear deployment command, false when unavailable} */
    public boolean gearDeployed() { return gearDeployed; }
    /** {@return the vehicle light switch, false when unavailable} */
    public boolean lightsOn() { return lightsOn; }
    /** {@return whether the platform development driver is taking priority over providers} */
    public boolean autodrive() { return autodrive; }
}
