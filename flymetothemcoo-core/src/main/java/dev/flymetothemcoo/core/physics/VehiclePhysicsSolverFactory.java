package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleType;

/**
 * Creates a solver for one {@link VehicleType}. Implementations must be stateless and safe for
 * concurrent creation calls; instances themselves stay confined to the server thread.
 */
public interface VehiclePhysicsSolverFactory {
    VehicleType supportedType();

    VehiclePhysicsSolver create(VehicleDefinition definition, VehicleInstance instance);
}