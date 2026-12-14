package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleType;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Type-to-factory registry. The default instance contains the AIR solver (all four
 * {@code flight_profile} modes) and the configuration-driven GROUND solver. Never selects by
 * definition id.
 */
public final class VehiclePhysicsSolverRegistry {
    private static final VehiclePhysicsSolverRegistry DEFAULTS = new VehiclePhysicsSolverRegistry(
            Map.of(VehicleType.AIR, AirPhysicsSolverFactory.INSTANCE,
                    VehicleType.GROUND, GroundPhysicsSolverFactory.INSTANCE));

    private final Map<VehicleType, VehiclePhysicsSolverFactory> factories;

    public VehiclePhysicsSolverRegistry(Map<VehicleType, VehiclePhysicsSolverFactory> factories) {
        EnumMap<VehicleType, VehiclePhysicsSolverFactory> copy = new EnumMap<>(VehicleType.class);
        if (factories != null) {
            factories.forEach((type, factory) -> {
                if (type != null && factory != null) {
                    copy.put(type, factory);
                }
            });
        }
        this.factories = Collections.unmodifiableMap(copy);
    }

    public static VehiclePhysicsSolverRegistry defaults() {
        return DEFAULTS;
    }

    public VehiclePhysicsSolver create(VehicleDefinition definition, VehicleInstance instance) {
        Objects.requireNonNull(definition, "definition");
        Objects.requireNonNull(instance, "instance");
        VehiclePhysicsSolverFactory factory = factories.get(definition.type());
        if (factory == null) {
            throw new IllegalArgumentException("No physics solver for " + definition.type());
        }
        return factory.create(definition, instance);
    }

    public boolean supports(VehicleType type) {
        return factories.containsKey(type);
    }

    private static final class AirPhysicsSolverFactory implements VehiclePhysicsSolverFactory {
        private static final AirPhysicsSolverFactory INSTANCE = new AirPhysicsSolverFactory();

        @Override
        public VehicleType supportedType() {
            return VehicleType.AIR;
        }

        @Override
        public VehiclePhysicsSolver create(VehicleDefinition definition, VehicleInstance instance) {
            return new AirPhysicsSolver(definition, instance);
        }
    }

    private static final class GroundPhysicsSolverFactory implements VehiclePhysicsSolverFactory {
        private static final GroundPhysicsSolverFactory INSTANCE = new GroundPhysicsSolverFactory();

        @Override
        public VehicleType supportedType() {
            return VehicleType.GROUND;
        }

        @Override
        public VehiclePhysicsSolver create(VehicleDefinition definition, VehicleInstance instance) {
            return new GroundPhysicsSolver(definition, instance);
        }
    }
}