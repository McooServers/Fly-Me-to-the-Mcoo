package dev.flymetothemcoo.core.actuator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleInstance;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ActuatorFlagsTest {
    private static ActuatorConfig config() {
        DoorConfig left = new DoorConfig("left", "door_l", 12, 3.5f, null, null,
                false, true, "door_open", "door_close");
        DoorConfig right = new DoorConfig("right", "door_r", 0, 0f, null, null,
                true, true, "", "");
        LightsConfig lights = new LightsConfig(true, true, "lights/heli.json", 0f);
        LandingGearConfig gear = new LandingGearConfig(true, true, "landing_gear",
                "gear_hatch", 8);
        return new ActuatorConfig(List.of(left, right), lights, gear);
    }

    @Test
    void defaultsComeFromPackDeclarationAndKeepDoorsClosed() {
        int flags = ActuatorFlags.defaultFlags(config());
        assertEquals(ActuatorFlags.LIGHTS_BIT, flags & ActuatorFlags.LIGHTS_BIT);
        assertEquals(ActuatorFlags.GEAR_BIT, flags & ActuatorFlags.GEAR_BIT);
        assertTrue(ActuatorFlags.allDoorsClosed(flags));
        assertEquals(ActuatorFlags.DEFAULT_FLAGS, ActuatorFlags.defaultFlags(ActuatorConfig.NONE));
    }

    @Test
    void doorAndFeatureBitOperationsRoundTrip() {
        int flags = ActuatorFlags.DEFAULT_FLAGS;
        flags = ActuatorFlags.setDoorOpen(flags, 0, true);
        flags = ActuatorFlags.setDoorOpen(flags, 3, true);
        assertTrue(ActuatorFlags.isDoorOpen(flags, 0));
        assertFalse(ActuatorFlags.isDoorOpen(flags, 1));
        assertTrue(ActuatorFlags.isDoorOpen(flags, 3));
        assertFalse(ActuatorFlags.isDoorOpen(flags, 4));
        flags = ActuatorFlags.closeAllDoors(flags);
        assertTrue(ActuatorFlags.allDoorsClosed(flags));

        flags = ActuatorFlags.setLightsOn(flags, true);
        assertTrue(ActuatorFlags.lightsOn(flags));
        flags = ActuatorFlags.setLightsOn(flags, false);
        assertFalse(ActuatorFlags.lightsOn(flags));
        flags = ActuatorFlags.setGearDeployed(flags, true);
        assertTrue(ActuatorFlags.gearDeployed(flags));

        assertThrows(IllegalArgumentException.class, () -> ActuatorFlags.doorBit(-1));
        assertThrows(IllegalArgumentException.class, () -> ActuatorFlags.doorBit(4));
        assertThrows(IllegalArgumentException.class,
                () -> ActuatorFlags.setDoorOpen(0, 4, true));
    }

    @Test
    void sanitizeClearsUnknownAndDisabledBits() {
        ActuatorConfig oneDoor = new ActuatorConfig(List.of(config().doors().get(0)),
                new LightsConfig(false, true, "", 96f),
                new LandingGearConfig(false, true, "landing_gear", "gear_hatch", 10));
        int dirty = ActuatorFlags.DOOR_MASK | ActuatorFlags.LIGHTS_BIT | ActuatorFlags.GEAR_BIT
                | (1 << 20);
        int clean = ActuatorFlags.sanitize(dirty, oneDoor);
        assertEquals(ActuatorFlags.doorBit(0), clean & ActuatorFlags.DOOR_MASK);
        assertEquals(0, clean & ActuatorFlags.LIGHTS_BIT);
        assertEquals(0, clean & ActuatorFlags.GEAR_BIT);
        assertEquals(0, clean & ~ActuatorFlags.KNOWN_MASK);
    }

    @Test
    void vehicleInstancePersistsAndAppliesDefinitionDefaults() {
        ActuatorConfig config = config();
        VehicleInstance created = VehicleInstance.create("example:heli", UUID.randomUUID(),
                100f, 50f, "minecraft:overworld", 0.0, 64.0, 0.0, config);
        assertEquals(ActuatorFlags.defaultFlags(config), created.actuatorFlags());
        assertTrue(created.lightsOn());
        assertTrue(created.gearDeployed());
        assertFalse(created.isDoorOpen(0));

        created.setDoorOpen(0, true);
        created.setDoorOpen(3, true);
        assertTrue(created.isDoorOpen(0));
        assertTrue(created.isDoorOpen(3));
        created.closeAllDoors();
        assertFalse(created.isDoorOpen(0));
        created.setLightsOn(false);
        created.setGearDeployed(false);
        assertFalse(created.lightsOn());
        assertFalse(created.gearDeployed());

        created.setActuatorFlags(Integer.MAX_VALUE);
        assertEquals(ActuatorFlags.KNOWN_MASK, created.actuatorFlags());
    }

    @Test
    void legacyInstanceAppliesConfigurationExactlyOnce() {
        VehicleInstance legacy = VehicleInstance.create("example:heli", UUID.randomUUID(),
                100f, 50f, "minecraft:overworld", 0.0, 64.0, 0.0);
        assertEquals(ActuatorFlags.DEFAULT_FLAGS, legacy.actuatorFlags());
        assertTrue(legacy.applyActuatorConfiguration(config()));
        assertEquals(ActuatorFlags.defaultFlags(config()), legacy.actuatorFlags());
        assertFalse(legacy.applyActuatorConfiguration(config()));
        legacy.setLightsOn(false);
        assertFalse(legacy.applyActuatorConfiguration(config()));
    }
}