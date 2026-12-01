package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;

public final class DefaultVehicleDefinitions {
    private DefaultVehicleDefinitions() {
    }

    public static void writeIfMissing(Path configRoot, Logger logger) {
        writeOne(configRoot, "bamboo_hopper", BAMBOO, logger);
        writeOne(configRoot, "biplane", BIPLANE, logger);
    }

    private static void writeOne(Path configRoot, String folder, String json, Logger logger) {
        Path dir = configRoot.resolve(FlyMeToTheMcoo.MOD_ID).resolve("vehicles").resolve(folder);
        Path file = dir.resolve("vehicle.json");
        if (Files.exists(file)) {
            return;
        }
        try {
            Files.createDirectories(dir);
            Files.writeString(file, normalize(json), StandardCharsets.UTF_8);
            logger.info("Wrote default vehicle definition template {}", file);
        } catch (IOException exception) {
            logger.error("Failed to write default vehicle definition {}", file, exception);
        }
    }

    private static String normalize(String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return new GsonBuilder().setPrettyPrinting().create().toJson(object);
    }

    private static final String BAMBOO = """
            {
              "schema_version": 2,
              "id": "flymetothemcoo:bamboo_hopper",
              "type": "AIR",
              "display": { "name": "Bamboo Hopper" },
              "model": { "file": "bamboo_hopper.bbmodel", "texture": "bamboo_hopper.png", "scale": 1.0, "lod": true },
              "proxy": { "entity": "minecraft:happy_ghast", "baby": true, "glow_color": "red", "max_passengers": 1, "owner_only": true },
              "physics": { "fuel": 1.5, "yawSpeed": 3.5, "pitchSpeed": 3.5, "engineSpeed": 0.025, "acceleration": 0.8, "lift": 0.18, "rollFactor": 30.0 },
              "fuel_system": { "enabled": true, "capacity": 100, "consumption": 1.5, "accepted": "vanilla_furnace_fuel" },
              "research": { "levels": 3 },
              "craft": { "materials": [ { "item": "minecraft:bamboo", "count": 64 }, { "item": "minecraft:string", "count": 16 } ], "instant": true },
              "repair": { "materials": [ { "item": "minecraft:bamboo", "count": 16 } ], "instant": true, "health_per_batch": 100 },
              "limits": { "max_owned": 1, "destroy_confirm_seconds": 10, "max_health": 100, "min_durability": 1 }
            }
            """;

    private static final String BIPLANE = """
            {
              "schema_version": 2,
              "id": "flymetothemcoo:biplane",
              "type": "AIR",
              "display": { "name": "Biplane" },
              "model": { "file": "biplane.bbmodel", "texture": "biplane.png", "scale": 1.0, "lod": true },
              "proxy": { "entity": "minecraft:happy_ghast", "baby": true, "glow_color": "red", "max_passengers": 1, "owner_only": true },
              "physics": { "fuel": 1.5, "yawSpeed": 3.5, "pitchSpeed": 3.5, "engineSpeed": 0.025, "acceleration": 0.8, "lift": 0.18, "rollFactor": 30.0 },
              "fuel_system": { "enabled": true, "capacity": 120, "consumption": 2.0, "accepted": "vanilla_furnace_fuel" },
              "research": { "levels": 5 },
              "craft": { "materials": [ { "item": "minecraft:bamboo", "count": 128 }, { "item": "minecraft:string", "count": 32 }, { "item": "minecraft:iron_ingot", "count": 8 } ], "instant": true },
              "repair": { "materials": [ { "item": "minecraft:iron_ingot", "count": 4 } ], "instant": true, "health_per_batch": 100 },
              "limits": { "max_owned": 1, "destroy_confirm_seconds": 10, "max_health": 120, "min_durability": 1 }
            }
            """;
}