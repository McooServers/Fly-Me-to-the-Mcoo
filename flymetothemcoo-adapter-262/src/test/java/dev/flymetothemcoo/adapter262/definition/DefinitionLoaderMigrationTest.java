package dev.flymetothemcoo.adapter262.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleDefinitionRegistry;
import dev.flymetothemcoo.core.ia.VehicleStat;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

class DefinitionLoaderMigrationTest {
    @Test
    void loadsSchemaV1AndAppliesV2Defaults(@TempDir Path root) throws Exception {
        Path dir = root.resolve("flymetothemcoo/vehicles/legacy");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("vehicle.json"), """
                {
                  "schema_version": 1,
                  "id": "flymetothemcoo:legacy",
                  "type": "AIR",
                  "time_seconds": 30,
                  "queue_size": 2,
                  "fuel_system": { "enabled": true, "capacity": 80, "consumption": 1.0 },
                  "research": { "levels": 2 },
                  "craft": { "materials": [ { "item": "minecraft:bamboo", "count": 10 },
                                           { "item": "minecraft:string", "count": 4 } ] },
                  "repair": { "materials": [ { "item": "minecraft:bamboo", "count": 5 } ] },
                  "limits": { "max_health": 90, "destroy_confirm_seconds": 7 }
                }
                """);

        VehicleDefinitionRegistry registry = DefinitionLoader.loadAll(root,
                LoggerFactory.getLogger("test"));

        assertTrue(registry.contains("flymetothemcoo:legacy"));
        VehicleDefinition definition = registry.get("flymetothemcoo:legacy").orElseThrow();
        assertEquals(2, definition.researchLevels());
        assertEquals(90f, definition.maxHealth(), 0.001f);
        assertEquals(2, definition.craftMaterials().size());
        assertEquals(1, definition.repairMaterials().size());
        assertEquals(7, definition.destroyConfirmSeconds());
    }

    @Test
    void rejectsNewerSchema(@TempDir Path root) throws Exception {
        Path dir = root.resolve("flymetothemcoo/vehicles/future");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("vehicle.json"), """
                { "schema_version": 9, "id": "flymetothemcoo:future", "type": "AIR" }
                """);

        VehicleDefinitionRegistry registry = DefinitionLoader.loadAll(root,
                LoggerFactory.getLogger("test"));

        assertFalse(registry.contains("flymetothemcoo:future"));
    }

    @Test
    void loadsIaPropertiesHitboxSeatCameraAndMaxAltitude(@TempDir Path root) throws Exception {
        Path dir = root.resolve("flymetothemcoo/vehicles/custom_hopper");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("vehicle.json"), """
                {
                  "schema_version": 2,
                  "id": "flymetothemcoo:custom_hopper",
                  "type": "AIR",
                  "hitbox": { "width": 3.0, "height": 1.5 },
                  "bounding_boxes": [
                    { "width": 1.1, "height": 1.0, "x": 0.0, "y": 0.0, "z": 2.0 }
                  ],
                  "seats": [
                    { "x": 0.0, "y": 0.625, "z": 0.9375, "cameraOffsetX": 0.1, "cameraOffsetY": 0.3, "cameraOffsetZ": 0.45 }
                  ],
                  "camera": { "third_person_distance": 7.5 },
                  "physics": { "engineSpeed": 0.032, "rollFactor": 35.0, "glideFactor": 0.09 },
                  "fuel_system": { "enabled": true, "capacity": 150, "consumption": 1.8 },
                  "limits": { "max_health": 110, "min_durability": 2, "max_altitude_y": 210.0 }
                }
                """);

        VehicleDefinitionRegistry registry = DefinitionLoader.loadAll(root,
                LoggerFactory.getLogger("test"));

        VehicleDefinition def = registry.get("flymetothemcoo:custom_hopper").orElseThrow();
        assertEquals(3.0f, def.hitbox().width(), 0.001f);
        assertEquals(1.5f, def.hitbox().height(), 0.001f);
        assertEquals(1, def.boundingBoxes().size());
        assertEquals(0.625f, def.seatCamera().seatY(), 0.001f);
        assertEquals(0.3f, def.seatCamera().cameraOffsetY(), 0.001f);
        assertEquals(0.45f, def.seatCamera().cameraOffsetZ(), 0.001f);
        assertEquals(7.5f, def.seatCamera().thirdPersonDistance(), 0.001f);
        assertEquals(0.032f, def.iaProperties().get(VehicleStat.ENGINE_SPEED), 0.0001f);
        assertEquals(35.0f, def.iaProperties().get(VehicleStat.ROLL_FACTOR), 0.001f);
        assertEquals(210.0, def.maxAltitudeY(), 0.001);
        assertEquals(150f, def.fuelCapacity(), 0.001f);
    }
}