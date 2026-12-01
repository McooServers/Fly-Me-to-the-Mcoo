package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.MaterialRequirement;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleDefinitionRegistry;
import dev.flymetothemcoo.core.VehicleProfile;
import dev.flymetothemcoo.core.VehicleType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;

public final class DefinitionLoader {
    private DefinitionLoader() {
    }

    public static VehicleDefinitionRegistry loadAll(Path configRoot, Logger logger) {
        Path vehiclesDir = configRoot.resolve(FlyMeToTheMcoo.MOD_ID).resolve("vehicles");
        Map<String, VehicleDefinition> definitions = new LinkedHashMap<>();
        long version = System.currentTimeMillis();
        if (!Files.isDirectory(vehiclesDir)) {
            logger.warn("Vehicle config directory missing: {}", vehiclesDir);
            return new VehicleDefinitionRegistry(definitions, version);
        }
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(vehiclesDir)) {
            for (Path dir : dirs) {
                if (!Files.isDirectory(dir)) {
                    continue;
                }
                Path json = dir.resolve("vehicle.json");
                if (!Files.isRegularFile(json)) {
                    continue;
                }
                try {
                    VehicleDefinition definition = parse(json, logger);
                    if (definition == null) {
                        continue;
                    }
                    if (definitions.containsKey(definition.id())) {
                        logger.warn("Duplicate vehicle definition id {} in {} (skipped)", definition.id(), json);
                        continue;
                    }
                    definitions.put(definition.id(), definition);
                    logger.info("Loaded vehicle definition {} ({})", definition.id(), definition.type());
                } catch (RuntimeException | IOException exception) {
                    logger.error("Failed to load vehicle definition {}: {}", json, exception.toString());
                }
            }
        } catch (IOException exception) {
            logger.error("Failed to scan vehicle config directory {}", vehiclesDir, exception);
        }
        return new VehicleDefinitionRegistry(definitions, version);
    }

    private static VehicleDefinition parse(Path json, Logger logger) throws IOException {
        String content = Files.readString(json, StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(content).getAsJsonObject();
        int schema = root.has("schema_version") ? root.get("schema_version").getAsInt() : 1;
        if (schema > FlyMeToTheMcoo.DEFINITION_SCHEMA_VERSION) {
            logger.warn("Vehicle definition {} uses schema {} newer than supported {}; skipped",
                    json, schema, FlyMeToTheMcoo.DEFINITION_SCHEMA_VERSION);
            return null;
        }
        if (schema < 2) {
            logger.info("Migrating vehicle definition {} from schema {} to {} (legacy wait/queue fields ignored)",
                    json, schema, FlyMeToTheMcoo.DEFINITION_SCHEMA_VERSION);
        }

        String id = requireString(root, "id");
        VehicleType type = VehicleType.fromString(optString(root, "type", "AIR"));

        String displayName = id;
        if (root.has("display") && root.get("display").isJsonObject()) {
            JsonObject display = root.getAsJsonObject("display");
            displayName = optString(display, "name", optString(display, "name_key", id));
        }

        String modelFile = "";
        String textureFile = "";
        if (root.has("model") && root.get("model").isJsonObject()) {
            JsonObject model = root.getAsJsonObject("model");
            modelFile = optString(model, "file", "");
            textureFile = optString(model, "texture", "");
        }

        VehicleProfile base = VehicleProfile.defaultAir();
        float fuelCapacity = base.fuelCapacity();
        float fuelPerSecond = base.fuelPerSecond();
        boolean fuelEnabled = true;
        if (root.has("fuel_system") && root.get("fuel_system").isJsonObject()) {
            JsonObject fuel = root.getAsJsonObject("fuel_system");
            fuelEnabled = !fuel.has("enabled") || fuel.get("enabled").getAsBoolean();
            if (fuel.has("capacity")) {
                fuelCapacity = Math.max(1f, fuel.get("capacity").getAsFloat());
            }
            if (fuel.has("consumption")) {
                fuelPerSecond = Math.max(0f, fuel.get("consumption").getAsFloat());
            }
        }

        float maxHealth = base.maxHealth();
        float minDurability = 1f;
        int maxOwned = 1;
        int destroyConfirmSeconds = 10;
        if (root.has("limits") && root.get("limits").isJsonObject()) {
            JsonObject limits = root.getAsJsonObject("limits");
            if (limits.has("max_health")) {
                maxHealth = Math.max(1f, limits.get("max_health").getAsFloat());
            }
            if (limits.has("min_durability")) {
                minDurability = Math.max(0f, limits.get("min_durability").getAsFloat());
            }
            if (limits.has("max_owned")) {
                maxOwned = Math.max(1, limits.get("max_owned").getAsInt());
            }
            if (limits.has("destroy_confirm_seconds")) {
                destroyConfirmSeconds = Math.max(1, limits.get("destroy_confirm_seconds").getAsInt());
            }
        }

        VehicleProfile physics = new VehicleProfile(base.maxSpeed(), base.engineAcceleration(), base.lift(),
                base.gravity(), base.drag(), base.brakeDrag(), base.glideDrag(), base.yawRateDegrees(),
                base.pitchRateDegrees(), base.rollFactor(), fuelCapacity, fuelPerSecond, maxHealth);

        int researchLevels = 0;
        if (root.has("research") && root.get("research").isJsonObject()) {
            researchLevels = Math.max(0, optInt(root.getAsJsonObject("research"), "levels", 0));
        }

        List<MaterialRequirement> craftMaterials = readMaterials(root, "craft");
        List<MaterialRequirement> repairMaterials = readMaterials(root, "repair");

        String proxyEntity = "minecraft:happy_ghast";
        boolean proxyBaby = true;
        String glowColor = "red";
        if (root.has("proxy") && root.get("proxy").isJsonObject()) {
            JsonObject proxy = root.getAsJsonObject("proxy");
            proxyEntity = optString(proxy, "entity", proxyEntity);
            proxyBaby = !proxy.has("baby") || proxy.get("baby").getAsBoolean();
            glowColor = optString(proxy, "glow_color", glowColor);
        }

        return new VehicleDefinition(id, type, displayName, modelFile, textureFile, physics, fuelEnabled,
                researchLevels, craftMaterials, repairMaterials, maxHealth, minDurability, maxOwned,
                destroyConfirmSeconds, proxyEntity, proxyBaby, glowColor);
    }

    private static List<MaterialRequirement> readMaterials(JsonObject root, String section) {
        List<MaterialRequirement> result = new ArrayList<>();
        if (!root.has(section) || !root.get(section).isJsonObject()) {
            return result;
        }
        JsonObject obj = root.getAsJsonObject(section);
        if (!obj.has("materials") || !obj.get("materials").isJsonArray()) {
            return result;
        }
        JsonArray materials = obj.getAsJsonArray("materials");
        for (JsonElement element : materials) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject material = element.getAsJsonObject();
            String item = optString(material, "item", "");
            if (item.isBlank()) {
                continue;
            }
            int count = Math.max(1, optInt(material, "count", 1));
            result.add(new MaterialRequirement(item, count));
        }
        return result;
    }

    private static String requireString(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            throw new IllegalArgumentException("missing required field: " + key);
        }
        return obj.get(key).getAsString();
    }

    private static String optString(JsonObject obj, String key, String fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : fallback;
    }

    private static int optInt(JsonObject obj, String key, int fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsInt() : fallback;
    }
}