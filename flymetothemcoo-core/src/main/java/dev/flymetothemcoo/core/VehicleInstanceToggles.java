package dev.flymetothemcoo.core;

/**
 * Mutable per-instance toggle set persisted in {@code vehicles.dat} schema v3.
 *
 * <p>Defaults for newly crafted instances enable both low-fuel and low-health alerts while keeping
 * afterburner and flight-simulator opt-in. Legacy v2 saves without a {@code toggles} compound use
 * {@link #legacyDefaults()} (all false) to match the schema's documented migration default.</p>
 */
public final class VehicleInstanceToggles {
    private boolean afterburner;
    private boolean flightSimulator;
    private boolean lowFuelAlert;
    private boolean lowHealthAlert;

    public VehicleInstanceToggles() {
        this(false, false, true, true);
    }

    public VehicleInstanceToggles(boolean afterburner, boolean flightSimulator, boolean lowFuelAlert,
                                  boolean lowHealthAlert) {
        this.afterburner = afterburner;
        this.flightSimulator = flightSimulator;
        this.lowFuelAlert = lowFuelAlert;
        this.lowHealthAlert = lowHealthAlert;
    }

    public static VehicleInstanceToggles legacyDefaults() {
        return new VehicleInstanceToggles(false, false, false, false);
    }

    public boolean afterburner() {
        return afterburner;
    }

    public void setAfterburner(boolean value) {
        afterburner = value;
    }

    public boolean flightSimulator() {
        return flightSimulator;
    }

    public void setFlightSimulator(boolean value) {
        flightSimulator = value;
    }

    public boolean lowFuelAlert() {
        return lowFuelAlert;
    }

    public void setLowFuelAlert(boolean value) {
        lowFuelAlert = value;
    }

    public boolean lowHealthAlert() {
        return lowHealthAlert;
    }

    public void setLowHealthAlert(boolean value) {
        lowHealthAlert = value;
    }

    public boolean isEnabled(VehicleToggle toggle) {
        return switch (toggle) {
            case AFTERBURNER -> afterburner;
            case FLIGHT_SIMULATOR -> flightSimulator;
            case LOW_FUEL_ALERT -> lowFuelAlert;
            case LOW_HEALTH_ALERT -> lowHealthAlert;
        };
    }

    /** @return true when the value changed. */
    public boolean set(VehicleToggle toggle, boolean value) {
        if (toggle == null) {
            return false;
        }
        boolean previous = isEnabled(toggle);
        switch (toggle) {
            case AFTERBURNER -> afterburner = value;
            case FLIGHT_SIMULATOR -> flightSimulator = value;
            case LOW_FUEL_ALERT -> lowFuelAlert = value;
            case LOW_HEALTH_ALERT -> lowHealthAlert = value;
        }
        return previous != value;
    }

    /**
     * Enforces definition capabilities: a toggle that the definition cannot support is forced off.
     *
     * @return true when at least one toggle changed and persistence should be marked dirty.
     */
    public boolean applyCapabilities(boolean afterburnerSupported, boolean flightSimulatorSupported) {
        boolean changed = false;
        if (!afterburnerSupported && afterburner) {
            afterburner = false;
            changed = true;
        }
        if (!flightSimulatorSupported && flightSimulator) {
            flightSimulator = false;
            changed = true;
        }
        return changed;
    }

    public VehicleInstanceToggles copy() {
        return new VehicleInstanceToggles(afterburner, flightSimulator, lowFuelAlert, lowHealthAlert);
    }
}