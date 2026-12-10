package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.FlightSimulatorConfig;
import dev.flymetothemcoo.core.ia.ModelConfig;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VehicleInstanceTest {
    @Test
    void createDefaultsAndMutate() {
        UUID owner = UUID.randomUUID();
        VehicleInstance instance = VehicleInstance.create("flymetothemcoo:bamboo_hopper", owner,
                100f, 50f, "minecraft:overworld", 1.0, 2.0, 3.0);

        assertEquals(InstanceState.STORED, instance.state());
        assertEquals(100f, instance.health());
        assertEquals(50f, instance.fuel());
        assertEquals(owner, instance.owner());

        instance.setPosition(4.0, 5.0, 6.0);
        assertEquals(4.0, instance.x());
        assertEquals(6.0, instance.z());

        instance.setFuel(10f);
        assertEquals(10f, instance.fuel());

        instance.setState(InstanceState.ACTIVE);
        assertEquals(InstanceState.ACTIVE, instance.state());
    }

    @Test
    void togglesStatsAndDefinitionCapabilities() {
        VehicleInstance instance = VehicleInstance.create("example:flyer", UUID.randomUUID(),
                100f, 50f, "minecraft:overworld", 0.0, 64.0, 0.0);
        assertFalse(instance.toggles().afterburner());
        assertFalse(instance.toggles().flightSimulator());
        assertTrue(instance.toggles().lowFuelAlert());
        assertTrue(instance.toggles().lowHealthAlert());
        assertEquals(0.0, instance.stats().distanceTraveled(), 1.0E-9);
        assertEquals(0L, instance.lastUsedAt());

        instance.stats().addDistance(12.5);
        instance.stats().addFuelConsumed(3.0);
        instance.stats().addRepairMaterialsUsed(4L);
        instance.stats().incrementRefuelCount();
        instance.stats().incrementSummonCount();
        instance.stats().incrementRepairCount();
        assertEquals(12.5, instance.stats().distanceTraveled(), 1.0E-9);
        assertEquals(3.0, instance.stats().fuelConsumed(), 1.0E-9);
        assertEquals(4L, instance.stats().repairMaterialsUsed());
        assertEquals(1, instance.stats().refuelCount());
        assertEquals(1, instance.stats().summonCount());
        assertEquals(1, instance.stats().repairCount());
        instance.touch(1234L);
        instance.touch(1000L);
        assertEquals(1234L, instance.lastUsedAt());

        VehicleDefinition noAfterburnerAir = definition("example:air", VehicleType.AIR,
                VehicleDefinition.FLIGHT_PROFILE_AIRPLANE,
                AfterburnerConfig.DISABLED, FlightSimulatorConfig.AIR_DEFAULT);
        instance.toggles().setAfterburner(true);
        instance.toggles().setFlightSimulator(true);
        assertTrue(instance.applyToggleCapabilities(noAfterburnerAir));
        assertFalse(instance.toggles().afterburner());
        assertTrue(instance.toggles().flightSimulator());

        VehicleDefinition ground = definition("example:ground", VehicleType.GROUND,
                VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC,
                new AfterburnerConfig(true, 1.5f, 2.0f, 0f), FlightSimulatorConfig.AIR_DEFAULT);
        instance.toggles().setAfterburner(true);
        instance.toggles().setFlightSimulator(true);
        assertTrue(instance.applyToggleCapabilities(ground));
        assertTrue(instance.toggles().afterburner());
        assertFalse(instance.toggles().flightSimulator());

        VehicleDefinition fullAir = definition("example:full", VehicleType.AIR,
                VehicleDefinition.FLIGHT_PROFILE_AIRPLANE,
                new AfterburnerConfig(true, 1.5f, 2.0f, 0f), FlightSimulatorConfig.AIR_DEFAULT);
        assertFalse(instance.applyToggleCapabilities(fullAir));
    }

    private static VehicleDefinition definition(String id, VehicleType type, String profile,
                                                AfterburnerConfig afterburner,
                                                FlightSimulatorConfig flightSimulator) {
        return new VehicleDefinition(id, type, id, "model.bbmodel", "texture.png",
                VehicleProperties.bambooHopperDefaults(), true, 100f, 1.5f, 0,
                List.of(), List.of(), 100f, 1f, 256.0, 1, 10,
                type == VehicleType.AIR ? "minecraft:happy_ghast" : "minecraft:minecart", true,
                "red", BoundingBoxDescriptor.UnifiedHitbox.of(1.5f, 1.0f), List.of(),
                SeatCameraConfig.airDefault(), "author", "GPL-3.0-only",
                List.of("vanilla_furnace_fuel"), "testpack", "test", Map.of(), profile,
                afterburner, flightSimulator, ModelConfig.legacy("model.bbmodel", "texture.png"),
                List.of(), Map.of(), 100f);
    }
}