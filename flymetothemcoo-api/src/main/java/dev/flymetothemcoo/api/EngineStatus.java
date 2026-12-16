package dev.flymetothemcoo.api;

import java.util.List;

/** Public visual telemetry for a tracked aircraft. Contains no pilot HUD data. */
public record EngineStatus(String instanceId, String definitionId, float enginePower,
                           float engineTarget, boolean boostActive, List<Nozzle> nozzles) {
    public EngineStatus { nozzles = List.copyOf(nozzles); }
    public enum Type { JET, AFTERBURNING_JET }
    public record Vector(double x, double y, double z) {}

    /** Positions and radii in blocks. Direction points outwards. Basis vectors are world-space. */
    public record Nozzle(String id, Type type, Vector position, Vector worldPosition,
                         Vector direction, Vector right, Vector up, float radiusX, float radiusY,
                         boolean afterburnerActive, float afterburnerIntensity) {
        public boolean supportsAfterburner() { return type == Type.AFTERBURNING_JET; }
    }

    public boolean engineRunning() { return enginePower > 0; }
    public boolean afterburnerActive() {
        for (Nozzle n : nozzles) if (n.afterburnerActive()) return true;
        return false;
    }
    public float afterburnerIntensity() {
        float value = 0;
        for (Nozzle n : nozzles) value = Math.max(value, n.afterburnerIntensity());
        return value;
    }
}
