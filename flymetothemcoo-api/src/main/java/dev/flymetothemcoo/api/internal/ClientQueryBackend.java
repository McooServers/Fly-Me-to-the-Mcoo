package dev.flymetothemcoo.api.internal;

import dev.flymetothemcoo.api.VehicleAttitude;
import dev.flymetothemcoo.api.VehicleFlightParams;
import java.util.Optional;

/**
 * Read-only query bridge implemented by the platform adapter.
 *
 * <p><strong>Internal platform hook, not part of the public modder API.</strong> The API facade
 * must remain usable (returning empty optionals) when no bridge is bound, for example in a
 * dedicated server JVM, before client initialization, or in plain unit tests.</p>
 */
public interface ClientQueryBackend {
    /** @return the local client player's current vehicle attitude, if available. */
    Optional<VehicleAttitude> currentVehicleAttitude();

    /** @return the tracked attitude for an instance id, if available. */
    Optional<VehicleAttitude> vehicleAttitude(String instanceId);

    /** @return the local client player's current flight parameters, if available. */
    Optional<VehicleFlightParams> currentVehicleFlightParams();

    /** @return the tracked flight parameters for an instance id, if available. */
    Optional<VehicleFlightParams> vehicleFlightParams(String instanceId);
}
