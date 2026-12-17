package dev.flymetothemcoo.api;

import java.util.List;

/**
 * Public visual telemetry for a tracked aircraft: engine power plus the fixed exhaust outlets
 * declared by the pack. Contains no pilot HUD data.
 *
 * <p>The snapshot follows the same 10 Hz replay clock as attitude and is read-only. Add-ons
 * install an exhaust renderer with {@link FlyMeApi#registerExhaustRenderer(java.util.function.Predicate)}
 * and receive one {@code EngineStatus} per accepted plume pass.</p>
 *
 * @param instanceId      server-issued vehicle instance UUID string
 * @param definitionId    vehicle pack definition id
 * @param enginePower     smoothed engine power in {@code [0, 1]}
 * @param engineTarget    server target power in {@code [0, 1]}
 * @param boostActive     whether the platform boost/afterburner input is active
 * @param nozzles         fixed exhaust outlets in model-declared order
 * @since 1.4
 */
public record EngineStatus(String instanceId, String definitionId, float enginePower,
                           float engineTarget, boolean boostActive, List<Nozzle> nozzles) {
    /** Copies the nozzle list so every snapshot stays immutable even for a mutable source list. */
    public EngineStatus { nozzles = List.copyOf(nozzles); }
    /**
     * Nozzle kind. Only {@link Type#AFTERBURNING_JET} reports jet reheat.
     *
     * @since 1.4
     */
    public enum Type {
        /** Plain jet outlet: never renders an afterburner plume. */
        JET,
        /** Afterburning jet outlet: renders when power exceeds its threshold. */
        AFTERBURNING_JET,
        /**
         * Ship thruster with a pack-colored plume, independent of jet reheat.
         *
         * @since 1.6
         */
        SPACESHIP
    }
    /**
     * World-space coordinate triple in blocks.
     *
     * @param x east-west position
     * @param y vertical position
     * @param z north-south position
     */
    public record Vector(double x, double y, double z) {}

    /**
     * Positions and radii in blocks. Direction points outwards. Basis vectors are world-space.
     * {@code afterburnerActive} is true exactly when {@code afterburnerIntensity > 0}, so a
     * nozzle never reports an active plume with zero visual intensity.
     *
     * <p>Since API 1.6 the snapshot carries {@code colorRgb} for spaceship plumes. The
     * eleven-argument constructor below keeps pre-1.6 integrations source and binary compatible
     * and reports white for the tint.</p>
     *
     * @param id                   pack-declared unique outlet id
     * @param type                 outlet kind
     * @param position             model-local position in blocks
     * @param worldPosition        interpolated world-space position in blocks
     * @param direction            outward plume direction, world-space
     * @param right                right basis vector, world-space
     * @param up                   up basis vector, world-space
     * @param radiusX              plume radius along {@code right}, in blocks
     * @param radiusY              plume radius along {@code up}, in blocks
     * @param afterburnerActive    true exactly when {@code afterburnerIntensity > 0}
     * @param afterburnerIntensity normalized plume intensity in {@code [0, 1]}
     * @param colorRgb             spaceship plume tint in 0xRRGGBB, white for jet outlets
     * @since 1.4
     */
    public record Nozzle(String id, Type type, Vector position, Vector worldPosition,
                         Vector direction, Vector right, Vector up, float radiusX, float radiusY,
                         boolean afterburnerActive, float afterburnerIntensity, int colorRgb) {
        /**
         * Creates a nozzle snapshot.
         *
         * <p>Since API 1.6 the canonical constructor accepts a spaceship plume tint. The
         * eleven-argument constructor below keeps pre-1.6 integrations source and binary
         * compatible.</p>
         *
         * @param id pack-declared unique outlet id
         * @param type outlet kind
         * @param position model-local position in blocks
         * @param worldPosition interpolated world-space position in blocks
         * @param direction outward plume direction, world-space
         * @param right right basis vector, world-space
         * @param up up basis vector, world-space
         * @param radiusX plume radius along {@code right}, in blocks
         * @param radiusY plume radius along {@code up}, in blocks
         * @param afterburnerActive true exactly when {@code afterburnerIntensity > 0}
         * @param afterburnerIntensity normalized plume intensity in {@code [0, 1]}
         * @param colorRgb spaceship plume tint in 0xRRGGBB, white for jet outlets
         * @since 1.6
         */
        public Nozzle {
        }

        /**
         * {@return the spaceship plume tint in 0xRRGGBB, white for jet outlets}
         *
         * @since 1.6
         */
        public int colorRgb() {
            return colorRgb;
        }

        /**
         * Compatibility constructor for pre-color integrations. The resulting nozzle reports a
         * white plume tint.
         *
         * @param id pack-declared unique outlet id
         * @param type outlet kind
         * @param position model-local position in blocks
         * @param worldPosition interpolated world-space position in blocks
         * @param direction outward plume direction, world-space
         * @param right right basis vector, world-space
         * @param up up basis vector, world-space
         * @param radiusX plume radius along {@code right}, in blocks
         * @param radiusY plume radius along {@code up}, in blocks
         * @param active true exactly when {@code intensity > 0}
         * @param intensity normalized plume intensity in {@code [0, 1]}
         */
        public Nozzle(String id, Type type, Vector position, Vector worldPosition, Vector direction,
                      Vector right, Vector up, float radiusX, float radiusY, boolean active, float intensity) {
            this(id,type,position,worldPosition,direction,right,up,radiusX,radiusY,active,intensity,0xffffff);
        }
        /** {@return true when this outlet type can ever render an afterburner plume} */
        public boolean supportsAfterburner() { return type == Type.AFTERBURNING_JET; }
    }

    /** {@return true while the smoothed engine power is positive} */
    public boolean engineRunning() { return enginePower > 0; }
    /** {@return true when any nozzle has a positive afterburner plume intensity} */
    public boolean afterburnerActive() {
        for (Nozzle n : nozzles) if (n.afterburnerActive()) return true;
        return false;
    }
    /** {@return the strongest afterburner plume intensity across all nozzles, in [0, 1]} */
    public float afterburnerIntensity() {
        float value = 0;
        for (Nozzle n : nozzles) value = Math.max(value, n.afterburnerIntensity());
        return value;
    }
}
