package dev.flymetothemcoo.core.ia;

/**
 * Soft compatibility switch for the external Mcoo-Flight-Simulator mod ({@code §4.5.3} / FR-02).
 */
public record FlightSimulatorConfig(boolean supported) {
    public static final FlightSimulatorConfig AIR_DEFAULT = new FlightSimulatorConfig(true);
    public static final FlightSimulatorConfig DISABLED = new FlightSimulatorConfig(false);
}