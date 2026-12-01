package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VehicleDefinitionRegistryTest {
    @Test
    void lookupAndVersion() {
        VehicleProfile profile = VehicleProfile.defaultAir();
        VehicleDefinition definition = new VehicleDefinition("flymetothemcoo:bamboo_hopper",
                VehicleType.AIR, "Bamboo Hopper", "bamboo_hopper.bbmodel", "bamboo_hopper.png",
                profile, true, 3, List.of(new MaterialRequirement("minecraft:bamboo", 64)),
                List.of(new MaterialRequirement("minecraft:bamboo", 16)), 100f, 1f, 1, 10,
                "minecraft:happy_ghast", true, "red");

        VehicleDefinitionRegistry registry = new VehicleDefinitionRegistry(
                Map.of(definition.id(), definition), 42L);

        assertTrue(registry.contains("flymetothemcoo:bamboo_hopper"));
        assertFalse(registry.contains("flymetothemcoo:biplane"));
        assertEquals(42L, registry.version());
        assertEquals(1, registry.size());
        assertEquals(3, registry.get("flymetothemcoo:bamboo_hopper").orElseThrow().researchLevels());
    }
}