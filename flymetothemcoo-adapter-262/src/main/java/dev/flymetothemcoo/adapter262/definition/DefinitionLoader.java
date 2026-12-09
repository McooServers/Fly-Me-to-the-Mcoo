package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.MaterialRequirement;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleDefinitionRegistry;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.pack.JsoncStripper;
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

    static VehicleDefinition parse(Path json, Logger logger) throws IOException {
        String content = Files.readString(json, StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(JsoncStripper.strip(content)).getAsJsonObject();
        return parseJsonObject(root, json.toString(), false, logger);
    }

    static VehicleDefinition parseJsonObject(JsonObject root, String sourceLabel, boolean strictPackMode,
                                             Logger logger) {
        int schema = root.has("schema_version") ? root.get("schema_version").getAsInt() : 1;
        if (schema > FlyMeToTheMcoo.DEFINITION_SCHEMA_VERSION) {
            logger.warn("Vehicle definition {} uses schema {} newer than supported {}; skipped",
                    sourceLabel, schema, FlyMeToTheMcoo.DEFINITION_SCHEMA_VERSION);
            return null;
        }
        if (schema < 2) {
            logger.info("Migrating vehicle definition {} from schema {} to {} (legacy wait/queue fields ignored)",
                    sourceLabel, schema, FlyMeToTheMcoo.DEFINITION_SCHEMA_VERSION);
        }

        String id = requireString(root, "id");
        String author = optString(root, "author", "");
        String license = optString(root, "license", "");
        if (strictPackMode) {
            if (author.isBlank()) {
                throw new IllegalArgumentException("missing required pack field: author");
            }
            if (license.isBlank()) {
                throw new IllegalArgumentException("missing required pack field: license");
            }
            if (!root.has("type") || root.get("type").isJsonNull()) {
                throw new IllegalArgumentException("missing required pack field: type");
            }
        }
        String rawType = optString(root, "type", "AIR");
        if (strictPackMode && !"AIR".equalsIgnoreCase(rawType) && !"GROUND".equalsIgnoreCase(rawType)) {
            throw new IllegalArgumentException("unsupported vehicle type: " + rawType);
        }
        VehicleType type = VehicleType.fromString(rawType);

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
        if (strictPackMode && modelFile.isBlank()) {
            throw new IllegalArgumentException("missing required pack field: model.file");
        }

        VehicleProperties baseProps = id.contains("biplane")
                ? VehicleProperties.biplaneDefaults()
                : VehicleProperties.bambooHopperDefaults();
        VehicleProperties iaProperties = readProperties(root, baseProps);

        float fuelCapacity = 100f;
        float fuelConsumption = 1.5f;
        boolean fuelEnabled = true;
        List<String> acceptedFuels = new ArrayList<>();
        if (root.has("fuel_system") && root.get("fuel_system").isJsonObject()) {
            JsonObject fuel = root.getAsJsonObject("fuel_system");
            fuelEnabled = !fuel.has("enabled") || fuel.get("enabled").getAsBoolean();
            if (fuel.has("capacity")) {
                fuelCapacity = Math.max(1f, fuel.get("capacity").getAsFloat());
            }
            if (fuel.has("consumption")) {
                fuelConsumption = Math.max(0f, fuel.get("consumption").getAsFloat());
            }
            if (fuel.has("accepted") && !fuel.get("accepted").isJsonNull()) {
                JsonElement acceptedEl = fuel.get("accepted");
                if (acceptedEl.isJsonPrimitive()) {
                    String val = acceptedEl.getAsString().trim();
                    if (!val.isEmpty()) {
                        acceptedFuels.add(val);
                    }
                } else if (acceptedEl.isJsonArray()) {
                    for (JsonElement elem : acceptedEl.getAsJsonArray()) {
                        if (elem.isJsonPrimitive() && !elem.getAsString().isBlank()) {
                            acceptedFuels.add(elem.getAsString().trim());
                        }
                    }
                }
            }
        } else if (strictPackMode) {
            throw new IllegalArgumentException("missing required pack section: fuel_system");
        }
        if (strictPackMode && fuelEnabled && acceptedFuels.isEmpty()) {
            throw new IllegalArgumentException("pack fuel_system requires non-empty accepted fuel(s) when enabled");
        }
        if (acceptedFuels.isEmpty()) {
            acceptedFuels.add("vanilla_furnace_fuel");
        }

        float maxHealth = 100f;
        float minDurability = 1f;
        double maxAltitudeY = 256.0;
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
            if (limits.has("max_altitude_y")) {
                maxAltitudeY = limits.get("max_altitude_y").getAsDouble();
            }
            if (limits.has("max_owned")) {
                maxOwned = Math.max(1, limits.get("max_owned").getAsInt());
            }
            if (limits.has("destroy_confirm_seconds")) {
                destroyConfirmSeconds = Math.max(1, limits.get("destroy_confirm_seconds").getAsInt());
            }
        }

        int researchLevels = 0;
        if (root.has("research") && root.get("research").isJsonObject()) {
            JsonObject research = root.getAsJsonObject("research");
            if (strictPackMode && (!research.has("levels") || research.get("levels").isJsonNull())) {
                throw new IllegalArgumentException("missing required pack field: research.levels");
            }
            researchLevels = Math.max(0, optInt(research, "levels", 0));
        } else if (strictPackMode) {
            throw new IllegalArgumentException("missing required pack section: research");
        }

        List<MaterialRequirement> craftMaterials = readMaterials(root, "craft");
        List<MaterialRequirement> repairMaterials = readMaterials(root, "repair");
        if (strictPackMode && craftMaterials.isEmpty()) {
            throw new IllegalArgumentException("pack requires non-empty craft.materials");
        }
        if (strictPackMode && repairMaterials.isEmpty()) {
            throw new IllegalArgumentException("pack requires non-empty repair.materials");
        }

        String proxyEntity = type == VehicleType.AIR ? "minecraft:happy_ghast" : "minecraft:minecart";
        boolean proxyBaby = type == VehicleType.AIR;
        String glowColor = type == VehicleType.AIR ? "red" : "yellow";
        if (root.has("proxy") && root.get("proxy").isJsonObject()) {
            JsonObject proxy = root.getAsJsonObject("proxy");
            proxyEntity = optString(proxy, "entity", proxyEntity);
            proxyBaby = !proxy.has("baby") || proxy.get("baby").getAsBoolean();
            glowColor = optString(proxy, "glow_color", glowColor);
        }

        List<BoundingBoxDescriptor> boundingBoxes = readBoundingBoxes(root);
        float explicitHitboxW = 0f;
        float explicitHitboxH = 0f;
        if (root.has("hitbox") && root.get("hitbox").isJsonObject()) {
            JsonObject hitboxObj = root.getAsJsonObject("hitbox");
            explicitHitboxW = optFloat(hitboxObj, "width", 0f);
            explicitHitboxH = optFloat(hitboxObj, "height", 0f);
        }
        float fallbackW = type == VehicleType.AIR ? (id.contains("bamboo_hopper") ? 3.0f : 1.75f) : 1.2f;
        float fallbackH = type == VehicleType.AIR ? (id.contains("bamboo_hopper") ? 1.5f : 0.85f) : 0.9f;
        BoundingBoxDescriptor.UnifiedHitbox hitbox = BoundingBoxDescriptor.computeUnified(
                boundingBoxes, explicitHitboxW, explicitHitboxH, fallbackW, fallbackH);

        SeatCameraConfig defaultCam = type == VehicleType.GROUND
                ? SeatCameraConfig.groundDefault()
                : (id.contains("biplane") ? SeatCameraConfig.biplaneDefault() : SeatCameraConfig.bambooHopperDefault());
        SeatCameraConfig seatCamera = readSeatCamera(root, defaultCam);

        return new VehicleDefinition(id, type, displayName, modelFile, textureFile, iaProperties,
                fuelEnabled, fuelCapacity, fuelConsumption, researchLevels, craftMaterials, repairMaterials,
                maxHealth, minDurability, maxAltitudeY, maxOwned, destroyConfirmSeconds, proxyEntity,
                proxyBaby, glowColor, hitbox, boundingBoxes, seatCamera, author, license, acceptedFuels);
    }

    private static VehicleProperties readProperties(JsonObject root, VehicleProperties base) {
        JsonObject propsObj = null;
        if (root.has("properties") && root.get("properties").isJsonObject()) {
            propsObj = root.getAsJsonObject("properties");
        } else if (root.has("physics") && root.get("physics").isJsonObject()) {
            propsObj = root.getAsJsonObject("physics");
        }
        if (propsObj == null) {
            return base;
        }
        Map<String, Float> overrides = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : propsObj.entrySet()) {
            if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()) {
                overrides.put(entry.getKey(), entry.getValue().getAsFloat());
            }
        }
        return base.withOverrides(overrides);
    }

    private static List<BoundingBoxDescriptor> readBoundingBoxes(JsonObject root) {
        List<BoundingBoxDescriptor> result = new ArrayList<>();
        String key = root.has("bounding_boxes") ? "bounding_boxes" : "boundingBoxes";
        if (!root.has(key) || !root.get(key).isJsonArray()) {
            return result;
        }
        for (JsonElement element : root.getAsJsonArray(key)) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject obj = element.getAsJsonObject();
            result.add(new BoundingBoxDescriptor(
                    optFloat(obj, "width", 1.0f),
                    optFloat(obj, "height", 1.0f),
                    optFloat(obj, "x", 0.0f),
                    optFloat(obj, "y", 0.0f),
                    optFloat(obj, "z", 0.0f)));
        }
        return result;
    }

    private static SeatCameraConfig readSeatCamera(JsonObject root, SeatCameraConfig fallback) {
        float seatX = fallback.seatX();
        float seatY = fallback.seatY();
        float seatZ = fallback.seatZ();
        float camX = fallback.cameraOffsetX();
        float camY = fallback.cameraOffsetY();
        float camZ = fallback.cameraOffsetZ();
        float thirdDist = fallback.thirdPersonDistance();

        if (root.has("seats") && root.get("seats").isJsonArray()) {
            JsonArray seats = root.getAsJsonArray("seats");
            if (!seats.isEmpty() && seats.get(0).isJsonObject()) {
                JsonObject first = seats.get(0).getAsJsonObject();
                seatX = optFloat(first, "x", seatX);
                seatY = optFloat(first, "y", seatY);
                seatZ = optFloat(first, "z", seatZ);
                camX = optFloat(first, "cameraOffsetX", camX);
                camY = optFloat(first, "cameraOffsetY", camY);
                camZ = optFloat(first, "cameraOffsetZ", camZ);
            }
        }
        if (root.has("camera") && root.get("camera").isJsonObject()) {
            JsonObject cam = root.getAsJsonObject("camera");
            thirdDist = optFloat(cam, "third_person_distance",
                    optFloat(cam, "thirdPersonDistance", thirdDist));
            camX = optFloat(cam, "first_person_offset_x", camX);
            camY = optFloat(cam, "first_person_offset_y", camY);
            camZ = optFloat(cam, "first_person_offset_z", camZ);
        }
        return new SeatCameraConfig(seatX, seatY, seatZ, camX, camY, camZ, thirdDist);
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

    private static float optFloat(JsonObject obj, String key, float fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsFloat() : fallback;
    }
}
