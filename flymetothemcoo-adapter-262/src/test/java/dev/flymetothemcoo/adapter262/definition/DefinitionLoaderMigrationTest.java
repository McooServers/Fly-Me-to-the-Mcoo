package dev.flymetothemcoo.adapter262.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.ia.VehicleStat;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class DefinitionLoaderMigrationTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("test");

    @Test
    void loadsSchemaV1AndAppliesV2Defaults(@TempDir Path root) throws Exception {
        Path json = root.resolve("legacy.json");
        Files.writeString(json, """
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

        VehicleDefinition definition = DefinitionLoader.parse(json, LOGGER);

        assertEquals("flymetothemcoo:legacy", definition.id());
        assertEquals(2, definition.researchLevels());
        assertEquals(90f, definition.maxHealth(), 0.001f);
        assertEquals(2, definition.craftMaterials().size());
        assertEquals(1, definition.repairMaterials().size());
        // D9 removed the destroy countdown: the legacy field is accepted but no longer stored.
        assertTrue(java.util.Arrays.stream(VehicleDefinition.class.getRecordComponents())
                .noneMatch(component -> "destroyConfirmSeconds".equals(component.getName())));
    }

    @Test
    void nameKeyIsCarriedWithoutLeakingIntoDisplayName(@TempDir Path root) throws Exception {
        Path withName = root.resolve("with_name.json");
        Files.writeString(withName, """
                {
                  "schema_version": 1,
                  "id": "flymetothemcoo:with_name",
                  "type": "AIR",
                  "display": { "name": "Human Name", "name_key": "vehicle.example.with_name.name" }
                }
                """);
        VehicleDefinition named = DefinitionLoader.parse(withName, LOGGER);
        assertEquals("Human Name", named.displayName());
        assertEquals("vehicle.example.with_name.name",
                named.performanceSummary().get(VehicleDefinition.NAME_KEY_SUMMARY));

        Path keyOnly = root.resolve("key_only.json");
        Files.writeString(keyOnly, """
                {
                  "schema_version": 1,
                  "id": "flymetothemcoo:key_only",
                  "type": "AIR",
                  "display": { "name_key": "vehicle.example.key_only.name" }
                }
                """);
        VehicleDefinition fallback = DefinitionLoader.parse(keyOnly, LOGGER);
        assertEquals("flymetothemcoo:key_only", fallback.displayName());
        assertEquals("vehicle.example.key_only.name",
                fallback.performanceSummary().get(VehicleDefinition.NAME_KEY_SUMMARY));
    }

    @Test
    void rejectsNewerSchema(@TempDir Path root) throws Exception {
        Path json = root.resolve("future.json");
        Files.writeString(json, """
                { "schema_version": 9, "id": "flymetothemcoo:future", "type": "AIR" }
                """);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> DefinitionLoader.parse(json, LOGGER));
        assertEquals("SCHEMA_UNSUPPORTED: 9 supported=4", error.getMessage());
    }

    @Test
    void loadsIaPropertiesHitboxSeatCameraAndMaxAltitude(@TempDir Path root) throws Exception {
        Path json = root.resolve("custom_hopper.json");
        Files.writeString(json, """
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

        VehicleDefinition def = DefinitionLoader.parse(json, LOGGER);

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