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
              "hitbox": { "width": 3.0, "height": 1.5 },
              "bounding_boxes": [
                { "width": 1.1, "height": 1.0, "x": 0.0, "y": 0.0, "z": 2.0 },
                { "width": 1.1, "height": 0.375, "x": 3.0, "y": 1.65, "z": 1.0 },
                { "width": 1.1, "height": 0.375, "x": -3.0, "y": 1.65, "z": 1.0 }
              ],
              "seats": [
                { "x": 0.0, "y": 0.625, "z": 0.9375, "cameraOffsetX": 0.0, "cameraOffsetY": 0.25, "cameraOffsetZ": 0.35 }
              ],
              "camera": { "third_person_distance": 6.0 },
              "physics": {
                "fuel": 1.5,
                "yawSpeed": 3.5,
                "pitchSpeed": 3.5,
                "engineSpeed": 0.025,
                "acceleration": 0.8,
                "friction": 0.001,
                "horizontalDecay": 0.99,
                "verticalDecay": 0.985,
                "brakeFactor": 0.96,
                "pushSpeed": 0.02,
                "glideFactor": 0.075,
                "lift": 0.18,
                "rollFactor": 30.0,
                "groundPitch": 1.0,
                "wind": 0.04,
                "mass": 2.0,
                "groundFriction": 0.85,
                "waterFriction": 0.95
              },
              "fuel_system": { "enabled": true, "capacity": 100, "consumption": 1.5, "accepted": "vanilla_furnace_fuel" },
              "research": { "levels": 3 },
              "craft": { "materials": [ { "item": "minecraft:bamboo", "count": 64 }, { "item": "minecraft:string", "count": 16 } ], "instant": true },
              "repair": { "materials": [ { "item": "minecraft:bamboo", "count": 16 } ], "instant": true, "health_per_batch": 100 },
              "limits": { "max_owned": 1, "destroy_confirm_seconds": 10, "max_health": 100, "min_durability": 1, "max_altitude_y": 256.0 }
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
              "hitbox": { "width": 1.75, "height": 0.85 },
              "bounding_boxes": [
                { "width": 1.0, "height": 0.7, "x": 0.0, "y": 0.65, "z": 1.125 },
                { "width": 1.0, "height": 0.7, "x": 2.25, "y": 0.65, "z": 1.125 },
                { "width": 1.0, "height": 0.7, "x": -2.25, "y": 0.65, "z": 1.125 }
              ],
              "seats": [
                { "x": 0.0, "y": 0.375, "z": -0.6, "cameraOffsetX": 0.0, "cameraOffsetY": 0.2, "cameraOffsetZ": 0.1 }
              ],
              "camera": { "third_person_distance": 3.0 },
              "physics": {
                "fuel": 1.25,
                "yawSpeed": 5.0,
                "pitchSpeed": 4.0,
                "engineSpeed": 0.0275,
                "friction": 0.001,
                "horizontalDecay": 0.995,
                "verticalDecay": 0.995,
                "groundFriction": 0.85,
                "brakeFactor": 0.98,
                "pushSpeed": 0.03,
                "glideFactor": 0.05,
                "lift": 0.15,
                "rollFactor": 45.0,
                "groundPitch": 4.0,
                "wind": 0.025,
                "mass": 1.0
              },
              "fuel_system": { "enabled": true, "capacity": 120, "consumption": 2.0, "accepted": "vanilla_furnace_fuel" },
              "research": { "levels": 5 },
              "craft": { "materials": [ { "item": "minecraft:bamboo", "count": 128 }, { "item": "minecraft:string", "count": 32 }, { "item": "minecraft:iron_ingot", "count": 8 } ], "instant": true },
              "repair": { "materials": [ { "item": "minecraft:iron_ingot", "count": 4 } ], "instant": true, "health_per_batch": 100 },
              "limits": { "max_owned": 1, "destroy_confirm_seconds": 10, "max_health": 120, "min_durability": 1, "max_altitude_y": 256.0 }
            }
            """;
}
