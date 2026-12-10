package dev.flymetothemcoo.core;

import java.util.Locale;

/**
 * Per-instance GUI toggles ({@code VEHICLE_PACK_SPEC.md} §6.6 / FR-02).
 */
public enum VehicleToggle {
    AFTERBURNER,
    FLIGHT_SIMULATOR,
    LOW_FUEL_ALERT,
    LOW_HEALTH_ALERT;

    public static VehicleToggle byName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}