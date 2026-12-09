package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VehicleDefinitionRegistryTest {
    @Test
    void lookupAndVersion() {
        VehicleDefinition definition = new VehicleDefinition(
                "flymetothemcoo:bamboo_hopper",
                VehicleType.AIR,
                "Bamboo Hopper",
                "bamboo_hopper.bbmodel",
                "bamboo_hopper.png",
                VehicleProperties.bambooHopperDefaults(),
                true,
                100f,
                1.5f,
                3,
                List.of(new MaterialRequirement("minecraft:bamboo", 64)),
                List.of(new MaterialRequirement("minecraft:bamboo", 16)),
                100f,
                1f,
                256.0,
                1,
                10,
                "minecraft:happy_ghast",
                true,
                "red",
                BoundingBoxDescriptor.UnifiedHitbox.of(3.0f, 1.5f),
                List.of(new BoundingBoxDescriptor(1.1f, 1.0f, 0f, 0f, 2.0f)),
                SeatCameraConfig.bambooHopperDefault());

        VehicleDefinitionRegistry registry = new VehicleDefinitionRegistry(
                Map.of(definition.id(), definition), 42L);

        assertTrue(registry.contains("flymetothemcoo:bamboo_hopper"));
        assertFalse(registry.contains("flymetothemcoo:biplane"));
        assertEquals(42L, registry.version());
        assertEquals(1, registry.size());
        assertEquals(3, registry.get("flymetothemcoo:bamboo_hopper").orElseThrow().researchLevels());
        assertEquals(3.0f, registry.get("flymetothemcoo:bamboo_hopper").orElseThrow().hitbox().width(), 0.001f);
    }
}
