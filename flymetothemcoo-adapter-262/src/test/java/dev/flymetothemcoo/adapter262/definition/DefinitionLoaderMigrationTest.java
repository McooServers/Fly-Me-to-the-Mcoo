package dev.flymetothemcoo.adapter262.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleDefinitionRegistry;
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
}