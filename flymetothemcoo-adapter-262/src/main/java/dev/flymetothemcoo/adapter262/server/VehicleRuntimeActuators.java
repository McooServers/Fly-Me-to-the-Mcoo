package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.core.actuator.ActuatorFlags;
import dev.flymetothemcoo.core.actuator.DoorConfig;

/**
 * Door / lights / landing-gear mutable state for one {@link VehicleRuntime}.
 *
 * <p>The collaborator is created once per runtime and holds only the owner reference, so tick-path
 * calls neither allocate nor wrap collections. Every mutation marks the runtime dirty through
 * {@link VehicleRuntime#markDirty()} exactly like the previous inline implementation.</p>
 */
final class VehicleRuntimeActuators {
    private final VehicleRuntime runtime;

    VehicleRuntimeActuators(VehicleRuntime runtime) {
        this.runtime = runtime;
    }

    int actuatorFlags() {
        return runtime.instance().actuatorFlags();
    }

    DoorConfig door(int index) {
        return runtime.definition().actuators().door(index);
    }

    boolean isDoorOpen(int index) {
        return runtime.instance().isDoorOpen(index);
    }

    boolean setDoorOpen(int index, boolean open) {
        var definition = runtime.definition();
        var instance = runtime.instance();
        if (index < 0 || index >= definition.actuators().doorCount()) {
            return false;
        }
        if (instance.isDoorOpen(index) == open) {
            return false;
        }
        instance.setDoorOpen(index, open);
        runtime.markDirty();
        return true;
    }

    boolean toggleDoor(int index) {
        return setDoorOpen(index, !runtime.instance().isDoorOpen(index));
    }

    int closeAllDoors() {
        var instance = runtime.instance();
        int before = instance.actuatorFlags();
        instance.closeAllDoors();
        if (instance.actuatorFlags() != before) {
            runtime.markDirty();
            return before & ActuatorFlags.DOOR_MASK;
        }
        return 0;
    }

    boolean lightsOn() {
        return runtime.instance().lightsOn();
    }

    boolean setLightsOn(boolean on) {
        var definition = runtime.definition();
        var instance = runtime.instance();
        if (!definition.actuators().lights().enabled() || instance.lightsOn() == on) {
            return false;
        }
        instance.setLightsOn(on);
        runtime.markDirty();
        return true;
    }

    boolean toggleLights() {
        return setLightsOn(!runtime.instance().lightsOn());
    }

    boolean gearDeployed() {
        return runtime.instance().gearDeployed();
    }

    boolean setGearDeployed(boolean deployed) {
        var definition = runtime.definition();
        var instance = runtime.instance();
        if (!definition.actuators().landingGear().enabled()
                || instance.gearDeployed() == deployed) {
            return false;
        }
        instance.setGearDeployed(deployed);
        runtime.markDirty();
        return true;
    }

    boolean toggleGear() {
        return setGearDeployed(!runtime.instance().gearDeployed());
    }

    /** Closes every door whose pack config requested it when the owner mounts. */
    int autoCloseDoorsOnMount() {
        int changed = 0;
        for (int i = 0; i < runtime.definition().actuators().doorCount(); i++) {
            DoorConfig door = runtime.definition().actuators().door(i);
            if (door.autoCloseOnMount() && runtime.instance().isDoorOpen(i)) {
                runtime.instance().setDoorOpen(i, false);
                changed++;
            }
        }
        if (changed > 0) {
            runtime.markDirty();
        }
        return changed;
    }

    /** Closes every door whose pack config requested it on the engine-off -> running edge. */
    int autoCloseDoorsOnEngineStart() {
        int changed = 0;
        for (int i = 0; i < runtime.definition().actuators().doorCount(); i++) {
            DoorConfig door = runtime.definition().actuators().door(i);
            if (door.autoCloseOnEngineStart() && runtime.instance().isDoorOpen(i)) {
                runtime.instance().setDoorOpen(i, false);
                changed++;
            }
        }
        if (changed > 0) {
            runtime.markDirty();
        }
        return changed;
    }
}
