package dev.flymetothemcoo.core.actuator;

import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Aggregated pack-declared actuator surface: doors, lights and landing gear.
 *
 * <p>Absent sections normalize to {@link #NONE}, which keeps every v3 pack fully backwards
 * compatible without touching Java code.</p>
 */
public record ActuatorConfig(
        List<DoorConfig> doors,
        LightsConfig lights,
        LandingGearConfig landingGear) {

    public static final ActuatorConfig NONE = new ActuatorConfig(
            List.of(), LightsConfig.disabled(), LandingGearConfig.disabled());

    public ActuatorConfig {
        List<DoorConfig> normalized = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        if (doors != null) {
            int limit = Math.min(doors.size(), PackSecurity.MAX_DOORS);
            for (int i = 0; i < limit; i++) {
                DoorConfig door = doors.get(i);
                if (door != null && ids.add(door.id())) {
                    normalized.add(door);
                }
            }
        }
        doors = List.copyOf(normalized);
        lights = lights == null ? LightsConfig.disabled() : lights;
        landingGear = landingGear == null ? LandingGearConfig.disabled() : landingGear;
    }

    public int doorCount() {
        return doors.size();
    }

    public DoorConfig door(int index) {
        return index >= 0 && index < doors.size() ? doors.get(index) : null;
    }
}