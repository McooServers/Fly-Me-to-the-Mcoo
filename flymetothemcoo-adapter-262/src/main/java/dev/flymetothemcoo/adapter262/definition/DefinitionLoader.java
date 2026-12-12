package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.MaterialRequirement;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.actuator.ActuatorConfig;
import dev.flymetothemcoo.core.actuator.DoorConfig;
import dev.flymetothemcoo.core.actuator.DoorHitbox;
import dev.flymetothemcoo.core.actuator.LandingGearConfig;
import dev.flymetothemcoo.core.actuator.LightsConfig;
import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.FlightSimulatorConfig;
import dev.flymetothemcoo.core.ia.FuelEntry;
import dev.flymetothemcoo.core.ia.LoopSoundProfile;
import dev.flymetothemcoo.core.ia.ModelConfig;
import dev.flymetothemcoo.core.ia.RpmBand;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.SoundAssetBinding;
import dev.flymetothemcoo.core.ia.SoundConfig;
import dev.flymetothemcoo.core.ia.TrailEmitterConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;
import dev.flymetothemcoo.core.physics.AirPhysicsSolver;
import dev.flymetothemcoo.core.pack.JsoncStripper;
import dev.flymetothemcoo.core.pack.PackSecurity;
import dev.flymetothemcoo.core.render.PropellerBlurConfig;
import dev.flymetothemcoo.core.render.RenderConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;

/**
 * Parses {@code vehicle.json(c)} for schema v1/v2/v3, including in-memory v1/v2 to v3 migration.
 * Pure JSONC/validation rules come from {@code VEHICLE_PACK_SPEC.md} §4 and §4.9.
 */
public final class DefinitionLoader {
    private static final Set<String> KNOWN_ROOT_KEYS = Set.of(
            "schema_version", "id", "type", "flight_profile", "display", "model", "animation",
            "proxy", "hitbox", "bounding_boxes", "boundingBoxes", "passengerPositions", "seats",
            "camera", "properties", "physics", "altitude", "afterburner", "flight_simulator",
            "trails", "sound", "actuators", "render", "inventorySlots", "weaponMounts", "upgrades",
            "research", "craft", "repair", "fuel_system", "limits", "allowed_dimensions",
            "collision", "author", "license", "destroy_confirm_seconds", "time_seconds",
            "queue_size");
    private static final Set<String> KNOWN_ANIMATION_VARIABLES = Set.of(
            "time", "engine_rotation", "pressing_interpolated_x", "pressing_interpolated_y",
            "pressing_interpolated_z", "yaw", "pitch", "roll", "velocity_x", "velocity_y",
            "velocity_z", "turret_yaw", "turret_pitch", "turret_cooldown", "balloon_pitch",
            "balloon_roll", "chest", "door_l", "door_r", "sidedoor_l", "sidedoor_r",
            "landing_gear", "gear_hatch", "gear_state", "lever_stick", "lever_stick_z",
            "stick", "stick_animation", "throttle");
    private static final Set<String> KNOWN_DISPLAY_KEYS = Set.of(
            "name", "name_key", "description", "description_key", "performance_summary");
    /**
     * Fields that are legal inside the modern {@code physics} block. A {@code physics} object that
     * only carries these keys is the v4 shape, not the legacy v1/v2 physics-properties block, so
     * it must not emit a migration warning.
     */
    private static final String TAKEOFF_ROLL_DISTANCE = "takeoff_roll_distance";
    private static final String LANDING_BRAKE_DISTANCE = "landing_brake_distance";
    private static final Set<String> MODERN_PHYSICS_KEYS = Set.of("engine_reaction_speed",
            "ground_taxi_speed", TAKEOFF_ROLL_DISTANCE, LANDING_BRAKE_DISTANCE);

    private DefinitionLoader() {
    }

    static VehicleDefinition parse(Path json, Logger logger) throws IOException {
        String content = Files.readString(json, StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(JsoncStripper.strip(content)).getAsJsonObject();
        return parseJsonObject(root, json.toString(), false, logger);
    }

    static VehicleDefinition parseJsonObject(JsonObject root, String sourceLabel, boolean strictPackMode,
                                             Logger logger) {
        ParseOptions options = new ParseOptions(strictPackMode, strictPackMode, null, null,
                true, Map.of(), "", "");
        return parseDefinition(root, sourceLabel, options, logger);
    }

    /**
     * Parses a definition that came from a {@code .zip} pack. For {@code pack_format=1} the manifest
     * supplies the expected namespace/type and the authoritative author/license; legacy
     * {@code pack_format=0} archives keep the PoC rules and may use the internal namespace.
     */
    static VehicleDefinition parsePackDefinition(JsonObject root, String sourceLabel,
                                                 PackManifestInfo manifestInfo,
                                                 Map<String, Map<String, String>> lang,
                                                 Logger logger) {
        ParseOptions options = new ParseOptions(true, manifestInfo.legacy(),
                manifestInfo.packId(), manifestInfo.vehicleType(), manifestInfo.legacy(),
                lang, manifestInfo.author(), manifestInfo.license());
        return parseDefinition(root, sourceLabel, options, logger);
    }

    record PackManifestInfo(boolean legacy, String packId, VehicleType vehicleType,
                            String author, String license) {
    }

    private record ParseOptions(boolean strictPack, boolean requireAuthorLicense,
                                String expectedPackId, VehicleType expectedType,
                                boolean allowPlatformNamespace,
                                Map<String, Map<String, String>> lang,
                                String fallbackAuthor, String fallbackLicense) {
    }

    private static VehicleDefinition parseDefinition(JsonObject root, String sourceLabel,
                                                     ParseOptions options, Logger logger) {
        UnknownKeys unknownKeys = new UnknownKeys();
        int schema = optInt(root, "schema_version", 1);
        boolean v3 = schema >= FlyMeToTheMcoo.MODERN_SCHEMA_VERSION;
        if (schema > FlyMeToTheMcoo.SCHEMA_VERSION) {
            throw new IllegalArgumentException("SCHEMA_UNSUPPORTED: " + schema
                    + " supported=" + FlyMeToTheMcoo.SCHEMA_VERSION);
        }
        if (schema < FlyMeToTheMcoo.MODERN_SCHEMA_VERSION) {
            logger.warn("event=pack.migrate source={} from={} to={}", sourceLabel, schema,
                    FlyMeToTheMcoo.MODERN_SCHEMA_VERSION);
        }
        if (root.has("time_seconds") || root.has("queue_size")) {
            if (v3) {
                throw new IllegalArgumentException("DEPRECATED_SCHEDULING_FIELD");
            }
            for (String field : new String[] {"time_seconds", "queue_size"}) {
                if (root.has(field)) {
                    logger.warn("event=vehicle.deprecated_field source={} field={}", sourceLabel, field);
                }
            }
        }

        String id = requireString(root, "id");
        if (options.strictPack()) {
            PackSecurity.validateDefinitionId(id, options.expectedPackId(), options.allowPlatformNamespace());
        }
        String author = optString(root, "author", options.fallbackAuthor());
        String license = optString(root, "license", options.fallbackLicense());
        if (options.requireAuthorLicense()) {
            if (author.isBlank()) {
                throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack field: author");
            }
            if (license.isBlank()) {
                throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack field: license");
            }
        }

        String rawType = optString(root, "type", options.expectedType() == null
                ? "AIR" : options.expectedType().name());
        if (options.strictPack() && !"AIR".equalsIgnoreCase(rawType)
                && !"GROUND".equalsIgnoreCase(rawType)) {
            throw new IllegalArgumentException("VEHICLE_TYPE_INVALID: " + rawType);
        }
        VehicleType type = VehicleType.fromString(rawType);
        if (options.expectedType() != null && type != options.expectedType()) {
            throw new IllegalArgumentException("VEHICLE_TYPE_MISMATCH: manifest="
                    + options.expectedType() + " definition=" + type);
        }
        if (options.strictPack() && !root.has("type")) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack field: type");
        }

        Map<String, String> performanceSummary = new LinkedHashMap<>();
        String displayName = id;
        String description = "";
        if (root.has("display")) {
            JsonObject display = requireObject(root, "display", "display");
            for (String key : display.keySet()) {
                if (!KNOWN_DISPLAY_KEYS.contains(key)) {
                    unknownKeys.add("display." + key);
                }
            }
            String name = optString(display, "name", "");
            String nameKey = optString(display, "name_key", "");
            if (!nameKey.isEmpty() && !nameKey.matches("^[a-z0-9_.-]+$")) {
                throw new IllegalArgumentException("DISPLAY_INVALID: name_key must match ^[a-z0-9_.-]+$");
            }
            // displayName must always stay a human-readable fallback: never leak a raw i18n key.
            if (!name.isEmpty()) {
                displayName = name;
            }
            if (!nameKey.isEmpty()) {
                performanceSummary.put(VehicleDefinition.NAME_KEY_SUMMARY, nameKey);
            }
            description = optString(display, "description", "");
            String descriptionKey = optString(display, "description_key", "");
            if (!descriptionKey.isEmpty() && !descriptionKey.matches("^[a-z0-9_.-]+$")) {
                throw new IllegalArgumentException("DISPLAY_INVALID: description_key must match ^[a-z0-9_.-]+$");
            }
            if (description.length() > 512) {
                throw new IllegalArgumentException("DISPLAY_INVALID: description exceeds 512 characters");
            }
            // The client resolves lang keys through ClientPackLangOverlay. Keep the raw
            // description untouched for the pack schema/test contract and carry the key in the
            // performance summary map so VehicleService can prefer it in DefView.
            if (!descriptionKey.isEmpty()) {
                performanceSummary.put(VehicleDefinition.DESCRIPTION_KEY_SUMMARY, descriptionKey);
            }
            if (display.has("performance_summary") && display.get("performance_summary").isJsonObject()) {
                JsonObject summary = display.getAsJsonObject("performance_summary");
                for (Map.Entry<String, JsonElement> entry : summary.entrySet()) {
                    if (entry.getValue().isJsonPrimitive()
                            && entry.getValue().getAsJsonPrimitive().isString()) {
                        performanceSummary.put(entry.getKey(), entry.getValue().getAsString());
                    } else {
                        logger.warn("event=vehicle.compat_field_invalid source={} field=performance_summary.{}",
                                sourceLabel, entry.getKey());
                    }
                }
            }
        }

        String flightProfile = readFlightProfile(root, type, v3, options.strictPack(), sourceLabel, logger);

        ModelReadResult modelResult = readModel(root, v3, options.strictPack(), sourceLabel, logger);
        VehicleProperties properties = readProperties(root, schema, sourceLabel, unknownKeys, logger);
        properties = readRunwayProperties(root, type, flightProfile, properties);
        double maxAltitudeY = readAltitude(root, sourceLabel, logger);
        AfterburnerConfig afterburner = readAfterburner(root);
        FlightSimulatorConfig flightSimulator = readFlightSimulator(root, type);

        JsonObject proxy = root.has("proxy") ? requireObject(root, "proxy", "proxy") : new JsonObject();
        ProxyReadResult proxyResult = readProxy(proxy, type, v3, options.strictPack(), sourceLabel, logger);

        BoundingBoxReadResult bounding = readBoundingBoxes(root, type, sourceLabel);
        SeatCameraConfig seatCamera = readSeatCamera(root, type, bounding.hitbox(), v3, sourceLabel, logger);

        int researchLevels = readResearch(root, options.strictPack());
        List<MaterialRequirement> craftMaterials = readMaterials(root, "craft", v3,
                options.strictPack(), sourceLabel, logger);
        RepairReadResult repair = readRepair(root, schema, options.strictPack(), sourceLabel, logger);

        FuelReadResult fuel = readFuel(root, v3, options.strictPack(), sourceLabel, logger);
        List<TrailEmitterConfig> trails = readTrails(root, type);
        SoundConfig sound = readSound(root, flightProfile, type, unknownKeys);
        ActuatorConfig actuators = readActuators(root, unknownKeys);
        RenderConfig render = readRender(root, unknownKeys);
        float engineReactionSpeed = readEngineReactionSpeed(root);

        int maxOwned = 1;
        float maxHealth = 100f;
        float minDurability = 1f;
        int destroyConfirmSeconds = 10;
        List<String> allowedDimensions = null;
        float collisionSafeSpeed = VehicleDefinition.DEFAULT_COLLISION_SAFE_SPEED;
        float collisionDamageScale = VehicleDefinition.DEFAULT_COLLISION_DAMAGE_SCALE;
        JsonObject limits = null;
        if (root.has("limits")) {
            limits = requireObject(root, "limits", "limits");
            if (limits.has("stall_speed")) {
                float stall = number(limits.get("stall_speed"), "limits.stall_speed").floatValue();
                if (type != VehicleType.AIR || !VehicleDefinition.FLIGHT_PROFILE_AIRPLANE.equals(flightProfile)
                        || !Float.isFinite(stall) || stall <= 0f || stall > AirPhysicsSolver.MAX_AIR_SPEED_MPS) {
                    throw new IllegalArgumentException("LIMITS_INVALID: limits.stall_speed requires "
                            + "AIRPLANE and a positive speed up to " + AirPhysicsSolver.MAX_AIR_SPEED_MPS + " m/s");
                }
                properties = properties.withOverrides(Map.of("stallSpeed", stall));
            }
            maxHealth = clampFloat(optFloat(limits, "max_health", maxHealth), 1f, 100000f, maxHealth);
            minDurability = clampFloat(optFloat(limits, "min_durability", minDurability), 0f,
                    maxHealth, minDurability);
            maxOwned = Math.max(1, Math.min(100, optInt(limits, "max_owned", maxOwned)));
            if (limits.has("destroy_confirm_seconds")) {
                destroyConfirmSeconds = Math.max(1, optInt(limits, "destroy_confirm_seconds", 10));
                logDeprecated(sourceLabel, "destroy_confirm_seconds", logger);
            }
            if (limits.has("allowed_dimensions") && !limits.get("allowed_dimensions").isJsonNull()) {
                allowedDimensions = readAllowedDimensions(limits.get("allowed_dimensions"));
            }
        }
        JsonObject collision = null;
        if (root.has("collision")) {
            JsonElement collisionElement = root.get("collision");
            if (collisionElement == null || !collisionElement.isJsonObject()) {
                throw new IllegalArgumentException("LIMITS_INVALID: collision must be an object");
            }
            collision = collisionElement.getAsJsonObject();
        }
        if (limits != null && limits.has("collision_safe_speed")) {
            collisionSafeSpeed = readNonNegativeFloat(limits.get("collision_safe_speed"),
                    "limits.collision_safe_speed");
        } else if (collision != null && collision.has("safe_speed")) {
            collisionSafeSpeed = readNonNegativeFloat(collision.get("safe_speed"),
                    "collision.safe_speed");
        }
        if (limits != null && limits.has("collision_damage_scale")) {
            collisionDamageScale = readNonNegativeFloat(limits.get("collision_damage_scale"),
                    "limits.collision_damage_scale");
        } else if (collision != null && collision.has("damage_scale")) {
            collisionDamageScale = readNonNegativeFloat(collision.get("damage_scale"),
                    "collision.damage_scale");
        }
        if (allowedDimensions == null && root.has("allowed_dimensions")
                && !root.get("allowed_dimensions").isJsonNull()) {
            allowedDimensions = readAllowedDimensions(root.get("allowed_dimensions"));
        }
        if (allowedDimensions == null) {
            allowedDimensions = VehicleDefinition.DEFAULT_ALLOWED_DIMENSIONS;
        }
        if (root.has("destroy_confirm_seconds")) {
            destroyConfirmSeconds = Math.max(1, optInt(root, "destroy_confirm_seconds", 10));
            logDeprecated(sourceLabel, "destroy_confirm_seconds", logger);
        }
        if (v3 && repair.healthPerBatch() <= 0f) {
            throw new IllegalArgumentException("REPAIR_INVALID: health_per_batch must be > 0");
        }

        validateAnimationVariables(root, v3);

        validateCompatibilityArrays(root, sourceLabel, logger);

        for (String key : root.keySet()) {
            if (!KNOWN_ROOT_KEYS.contains(key)) {
                unknownKeys.add(key);
            }
        }
        unknownKeys.flush(sourceLabel, logger);

        String packId = options.expectedPackId();
        if (packId == null || packId.isBlank()) {
            int colon = id.indexOf(':');
            packId = colon > 0 ? id.substring(0, colon) : "";
        }
        return new VehicleDefinition(id, type, displayName, modelResult.modelFile(), modelResult.textureFile(),
                properties, fuel.enabled(), fuel.capacity(), fuel.consumption(), researchLevels,
                craftMaterials, repair.materials(), maxHealth, minDurability, maxAltitudeY, maxOwned,
                destroyConfirmSeconds, proxyResult.entity(), proxyResult.baby(), proxyResult.glowColor(),
                bounding.hitbox(), bounding.boxes(), seatCamera, author, license, fuel.acceptedFuels(),
                packId, description, performanceSummary, flightProfile, afterburner, flightSimulator,
                modelResult.modelConfig(), fuel.entries(), options.lang(), repair.healthPerBatch(),
                fuel.blocksPerFuel(), allowedDimensions, collisionSafeSpeed, collisionDamageScale,
                trails, sound, actuators, render, engineReactionSpeed);
    }

    /**
     * Reads {@code limits.allowed_dimensions}: a single namespaced dimension string or a non-empty
     * array of strings. Malformed declarations reject the whole pack before any snapshot swap.
     */
    private static List<String> readAllowedDimensions(JsonElement element) {
        if (element != null && element.isJsonPrimitive()
                && element.getAsJsonPrimitive().isString()) {
            return List.of(normalizeDimension(element.getAsString()));
        }
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException(
                    "LIMITS_INVALID: allowed_dimensions must be a string or array of strings");
        }
        JsonArray array = element.getAsJsonArray();
        if (array.isEmpty()) {
            throw new IllegalArgumentException(
                    "LIMITS_INVALID: allowed_dimensions must not be an empty array");
        }
        List<String> dimensions = new ArrayList<>(array.size());
        for (JsonElement entry : array) {
            if (entry == null || !entry.isJsonPrimitive()
                    || !entry.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(
                        "LIMITS_INVALID: allowed_dimensions entries must be strings");
            }
            dimensions.add(normalizeDimension(entry.getAsString()));
        }
        return List.copyOf(dimensions);
    }

    private static String normalizeDimension(String raw) {
        try {
            return VehicleDefinition.normalizeDimensionId(raw);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("LIMITS_INVALID: " + exception.getMessage(), exception);
        }
    }

    private static String readFlightProfile(JsonObject root, VehicleType type, boolean v3,
                                            boolean strictPack, String sourceLabel, Logger logger) {
        String raw = optString(root, "flight_profile", "");
        if (raw.isEmpty()) {
            return type == VehicleType.AIR
                    ? VehicleDefinition.FLIGHT_PROFILE_AIRPLANE
                    : VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC;
        }
        String normalized = raw.toUpperCase(java.util.Locale.ROOT);
        if ("GYRODYNE".equals(normalized)) {
            normalized = VehicleDefinition.FLIGHT_PROFILE_ROTORCRAFT;
        } else if ("QUADROCOPTER".equals(normalized)) {
            normalized = VehicleDefinition.FLIGHT_PROFILE_QUADCOPTER;
        }
        boolean valid;
        if (type == VehicleType.AIR) {
            valid = VehicleDefinition.AIR_FLIGHT_PROFILES.contains(normalized);
        } else {
            valid = VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC.equals(normalized);
        }
        if (!valid) {
            if (v3 || strictPack) {
                throw new IllegalArgumentException("FLIGHT_PROFILE_INVALID: " + raw);
            }
            logger.warn("event=vehicle.compat_field_invalid source={} field=flight_profile value={}",
                    sourceLabel, raw);
            return type == VehicleType.AIR
                    ? VehicleDefinition.FLIGHT_PROFILE_AIRPLANE
                    : VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC;
        }
        return normalized;
    }

    private static ModelReadResult readModel(JsonObject root, boolean v3, boolean strictPack,
                                             String sourceLabel, Logger logger) {
        String modelFile = "";
        String textureFile = "";
        List<ModelConfig.ModelTexture> textures = new ArrayList<>();
        float scale = 1.0f;
        float lodDistance = 48.0f;
        float previewScale = 1.0f;
        ModelConfig.PreviewOffset previewOffset = ModelConfig.PreviewOffset.ZERO;

        if (root.has("model")) {
            JsonObject model = requireObject(root, "model", "model");
            modelFile = optString(model, "file", "");
            String legacyTexture = optString(model, "texture", "");
            if (!legacyTexture.isEmpty()) {
                logDeprecated(sourceLabel, "model.texture", logger);
                textures.add(new ModelConfig.ModelTexture(legacyTexture, legacyTexture));
            }
            if (model.has("textures") && model.get("textures").isJsonArray()) {
                JsonArray array = model.getAsJsonArray("textures");
                for (JsonElement element : array) {
                    JsonObject texture = requireObject(element, "model.textures[]");
                    String name = optString(texture, "name", "");
                    String file = optString(texture, "file", "");
                    if (file.isBlank()) {
                        throw new IllegalArgumentException("MODEL_INVALID: model.textures[] requires file");
                    }
                    textures.add(new ModelConfig.ModelTexture(name, file));
                }
            } else if (model.has("textures") && model.get("textures").isJsonObject()) {
                JsonObject object = model.getAsJsonObject("textures");
                for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                    if (!entry.getValue().isJsonPrimitive()
                            || !entry.getValue().getAsJsonPrimitive().isString()) {
                        throw new IllegalArgumentException("MODEL_INVALID: model.textures values must be strings");
                    }
                    textures.add(new ModelConfig.ModelTexture(entry.getKey(), entry.getValue().getAsString()));
                }
            }
            scale = optFloat(model, "scale", scale);
            lodDistance = optFloat(model, "lod_distance", lodDistance);
            previewScale = optFloat(model, "preview_scale", previewScale);
            if (model.has("lod")) {
                logDeprecated(sourceLabel, "model.lod", logger);
            }
            if (model.has("preview_offset") && model.get("preview_offset").isJsonArray()) {
                JsonArray offset = model.getAsJsonArray("preview_offset");
                if (offset.size() == 3) {
                    previewOffset = new ModelConfig.PreviewOffset(
                            numberAt(offset, 0, 0f), numberAt(offset, 1, 0f), numberAt(offset, 2, 0f));
                }
            }
        }
        if (strictPack && modelFile.isBlank()) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack field: model.file");
        }
        if (!modelFile.isBlank()) {
            String safe = PackSecurity.sanitizeFlatFileName(modelFile);
            if (!safe.endsWith(".bbmodel")) {
                throw new IllegalArgumentException("MODEL_INVALID: model.file must end with .bbmodel");
            }
            modelFile = safe;
        }
        Set<String> seenTextures = new LinkedHashSet<>();
        List<ModelConfig.ModelTexture> normalizedTextures = new ArrayList<>();
        for (ModelConfig.ModelTexture texture : textures) {
            String safe = PackSecurity.sanitizeFlatFileName(texture.file());
            if (!safe.endsWith(".png")) {
                throw new IllegalArgumentException("MODEL_INVALID: texture file must end with .png");
            }
            if (seenTextures.add(safe)) {
                normalizedTextures.add(new ModelConfig.ModelTexture(texture.name(), safe));
            }
        }
        textures = normalizedTextures;
        if (!textures.isEmpty()) {
            textureFile = textures.get(0).file();
        }
        ModelConfig config = new ModelConfig(modelFile, textures, scale, lodDistance, previewScale, previewOffset);
        return new ModelReadResult(modelFile, textureFile, config);
    }

    private record ModelReadResult(String modelFile, String textureFile, ModelConfig modelConfig) {
    }

    private static VehicleProperties readProperties(JsonObject root, int schema, String sourceLabel,
                                                    UnknownKeys unknownKeys, Logger logger) {
        JsonObject props = null;
        boolean physicsHasLegacyFields = hasLegacyPhysicsFields(root);
        if (root.has("properties") && root.get("properties").isJsonObject()) {
            props = root.getAsJsonObject("properties");
            if (physicsHasLegacyFields) {
                logDeprecated(sourceLabel, "physics", logger);
            }
        } else if (root.has("physics") && root.get("physics").isJsonObject()) {
            props = root.getAsJsonObject("physics");
            if (physicsHasLegacyFields) {
                logDeprecated(sourceLabel, "physics", logger);
            }
        }
        if (props == null) {
            return new VehicleProperties(Map.of());
        }
        Map<String, Float> overrides = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : props.entrySet()) {
            JsonElement value = entry.getValue();
            if ("engine_reaction_speed".equals(entry.getKey()) || (props != root.get("properties")
                    && (TAKEOFF_ROLL_DISTANCE.equals(entry.getKey())
                    || LANDING_BRAKE_DISTANCE.equals(entry.getKey())))) {
                continue;
            }
            if ("ground_taxi_speed".equals(entry.getKey())) {
                Number taxiNumber = number(value, "physics.ground_taxi_speed");
                float taxiSpeed = taxiNumber.floatValue();
                if (!Float.isFinite(taxiSpeed) || taxiSpeed < 0f || taxiSpeed > 20f) {
                    throw new IllegalArgumentException(
                            "PHYSICS_INVALID: ground_taxi_speed must be within [0, 20] m/s");
                }
                overrides.put("groundTaxiSpeed", taxiSpeed);
                continue;
            }
            if (!value.isJsonPrimitive() || !((JsonPrimitive) value).isNumber()) {
                unknownKeys.add("properties." + entry.getKey());
                continue;
            }
            VehicleStat stat = VehicleStat.byName(entry.getKey());
            if (stat == null) {
                unknownKeys.add("properties." + entry.getKey());
                continue;
            }
            float number = value.getAsFloat();
            if (Float.isFinite(number)) {
                overrides.put(entry.getKey(), number);
            } else {
                unknownKeys.add("properties." + entry.getKey());
            }
        }
        // A modern pack may keep a legacy IA `properties` block and still declare the platform's
        // ground_taxi_speed in a separate `physics` block. Read it regardless of which object
        // supplied the IA stats.
        if (props != null && root.has("physics") && root.get("physics").isJsonObject()) {
            JsonObject physics = root.getAsJsonObject("physics");
            if (physics != props && physics.has("ground_taxi_speed")) {
                Number taxiNumber = number(physics.get("ground_taxi_speed"),
                        "physics.ground_taxi_speed");
                float taxiSpeed = taxiNumber.floatValue();
                if (!Float.isFinite(taxiSpeed) || taxiSpeed < 0f || taxiSpeed > 20f) {
                    throw new IllegalArgumentException(
                            "PHYSICS_INVALID: ground_taxi_speed must be within [0, 20] m/s");
                }
                overrides.put("groundTaxiSpeed", taxiSpeed);
            }
        }
        if (schema < 3 && root.has("properties") && physicsHasLegacyFields) {
            logger.warn("event=vehicle.deprecated_field source={} field=physics (properties wins)", sourceLabel);
        }
        return new VehicleProperties(Map.of()).withOverrides(overrides);
    }

    private static VehicleProperties readRunwayProperties(JsonObject root, VehicleType type,
                                                          String flightProfile, VehicleProperties properties) {
        if (!(root.get("physics") instanceof JsonObject physics)
                || (!physics.has(TAKEOFF_ROLL_DISTANCE) && !physics.has(LANDING_BRAKE_DISTANCE))) {
            return properties;
        }
        if (type != VehicleType.AIR || !VehicleDefinition.FLIGHT_PROFILE_AIRPLANE.equals(flightProfile)) {
            throw new IllegalArgumentException("PHYSICS_INVALID: runway distances require AIRPLANE");
        }
        Map<String, Float> distances = new LinkedHashMap<>();
        readRunwayDistance(physics, TAKEOFF_ROLL_DISTANCE, VehicleStat.TAKEOFF_ROLL_DISTANCE, distances);
        readRunwayDistance(physics, LANDING_BRAKE_DISTANCE, VehicleStat.LANDING_BRAKE_DISTANCE, distances);
        return properties.withOverrides(distances);
    }

    private static void readRunwayDistance(JsonObject physics, String key, VehicleStat stat,
                                           Map<String, Float> distances) {
        if (!physics.has(key)) {
            return;
        }
        String field = "physics." + key;
        double value = number(physics.get(key), field).doubleValue();
        if (!Double.isFinite(value) || value < 1 || value > 1024) {
            throw new IllegalArgumentException("PHYSICS_INVALID: " + field + " must be within [1, 1024] blocks");
        }
        distances.put(stat.name(), (float) value);
    }

    /**
     * True only when {@code physics} still carries legacy physics-property keys (for example
     * {@code engineSpeed}/{@code rollFactor}) that were migrated to {@code properties}. A modern
     * {@code physics} block with only modern platform fields is not deprecated.
     */
    private static boolean hasLegacyPhysicsFields(JsonObject root) {
        if (!root.has("physics") || !root.get("physics").isJsonObject()) {
            return false;
        }
        for (String key : root.getAsJsonObject("physics").keySet()) {
            if (!MODERN_PHYSICS_KEYS.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private static double readAltitude(JsonObject root, String sourceLabel, Logger logger) {
        double altitude = 256.0;
        boolean hasAltitude = false;
        if (root.has("altitude")) {
            JsonObject object = requireObject(root, "altitude", "altitude");
            if (object.has("max_y")) {
                altitude = number(object.get("max_y"), "altitude.max_y").doubleValue();
                hasAltitude = true;
            }
        }
        if (root.has("limits") && root.get("limits").isJsonObject()) {
            JsonObject limits = root.getAsJsonObject("limits");
            if (limits.has("max_altitude_y")) {
                double legacy = number(limits.get("max_altitude_y"), "limits.max_altitude_y").doubleValue();
                logger.warn("event=vehicle.deprecated_field source={} field=limits.max_altitude_y", sourceLabel);
                if (!hasAltitude) {
                    altitude = legacy;
                }
            }
        }
        if (!Double.isFinite(altitude) || altitude < -64.0 || altitude > 2048.0) {
            throw new IllegalArgumentException("ALTITUDE_OUT_OF_RANGE: " + altitude);
        }
        return altitude;
    }

    private static AfterburnerConfig readAfterburner(JsonObject root) {
        if (!root.has("afterburner") || !root.get("afterburner").isJsonObject()) {
            return AfterburnerConfig.DISABLED;
        }
        JsonObject object = root.getAsJsonObject("afterburner");
        return new AfterburnerConfig(
                optBool(object, "enabled", false),
                optFloat(object, "speed_multiplier", 1.5f),
                optFloat(object, "fuel_multiplier", 2.0f),
                optFloat(object, "max_heat", 0.0f));
    }

    private static FlightSimulatorConfig readFlightSimulator(JsonObject root, VehicleType type) {
        if (type == VehicleType.GROUND) {
            return FlightSimulatorConfig.DISABLED;
        }
        if (!root.has("flight_simulator") || !root.get("flight_simulator").isJsonObject()) {
            return FlightSimulatorConfig.AIR_DEFAULT;
        }
        JsonObject object = root.getAsJsonObject("flight_simulator");
        return new FlightSimulatorConfig(optBool(object, "supported", true));
    }

    private static ProxyReadResult readProxy(JsonObject proxy, VehicleType type, boolean v3,
                                             boolean strictPack, String sourceLabel, Logger logger) {
        String expectedEntity = type == VehicleType.AIR
                ? "minecraft:happy_ghast" : "minecraft:minecart";
        String entity = optString(proxy, "entity", expectedEntity);
        if (!entity.equals(expectedEntity)) {
            if (v3 || strictPack) {
                throw new IllegalArgumentException("PROXY_ENTITY_INVALID: " + entity);
            }
            logger.warn("event=vehicle.compat_field_invalid source={} field=proxy.entity value={}",
                    sourceLabel, entity);
            entity = expectedEntity;
        }
        boolean baby = optBool(proxy, "baby", type == VehicleType.AIR);
        if (type == VehicleType.AIR && v3 && !baby) {
            throw new IllegalArgumentException("PROXY_BABY_REQUIRED");
        }
        String glowColor = optString(proxy, "glow_color", type == VehicleType.AIR ? "red" : "yellow");
        if (!"red".equals(glowColor) && !"yellow".equals(glowColor)) {
            throw new IllegalArgumentException("PROXY_GLOW_INVALID: " + glowColor);
        }
        int maxPassengers = optInt(proxy, "max_passengers", 1);
        if (maxPassengers > 1) {
            logger.warn("event=vehicle.proxy_clamped source={} field=proxy.max_passengers value={}",
                    sourceLabel, maxPassengers);
        }
        boolean ownerOnly = optBool(proxy, "owner_only", true);
        if (v3 && !ownerOnly) {
            throw new IllegalArgumentException("PROXY_OWNER_ONLY_REQUIRED");
        }
        return new ProxyReadResult(entity, baby, glowColor);
    }

    private record ProxyReadResult(String entity, boolean baby, String glowColor) {
    }

    private static BoundingBoxReadResult readBoundingBoxes(JsonObject root, VehicleType type,
                                                           String sourceLabel) {
        String key = root.has("boundingBoxes") ? "boundingBoxes"
                : (root.has("bounding_boxes") ? "bounding_boxes" : null);
        List<BoundingBoxDescriptor> boxes = new ArrayList<>();
        if (key != null && root.get(key).isJsonArray()) {
            JsonArray array = root.getAsJsonArray(key);
            if (array.size() > 64) {
                throw new IllegalArgumentException("BOUNDING_BOXES_TOO_MANY: " + array.size());
            }
            for (JsonElement element : array) {
                JsonObject box = requireObject(element, "boundingBoxes[]");
                float width = optFloat(box, "width", 1.0f);
                float height = optFloat(box, "height", 1.0f);
                float x = optFloat(box, "x", 0.0f);
                float y = optFloat(box, "y", 0.0f);
                float z = optFloat(box, "z", 0.0f);
                if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0f || height <= 0f
                        || Math.abs(x) > PackSecurity.MAX_BBMODEL_COORDINATE
                        || Math.abs(y) > PackSecurity.MAX_BBMODEL_COORDINATE
                        || Math.abs(z) > PackSecurity.MAX_BBMODEL_COORDINATE) {
                    throw new IllegalArgumentException("BOUNDING_BOX_INVALID: " + sourceLabel);
                }
                boxes.add(new BoundingBoxDescriptor(width, height, x, y, z));
            }
        }
        float explicitWidth = 0f;
        float explicitHeight = 0f;
        if (root.has("hitbox") && root.get("hitbox").isJsonObject()) {
            JsonObject hitbox = root.getAsJsonObject("hitbox");
            explicitWidth = optFloat(hitbox, "width", 0f);
            explicitHeight = optFloat(hitbox, "height", 0f);
            if (explicitWidth < 0f || explicitHeight < 0f
                    || !Float.isFinite(explicitWidth) || !Float.isFinite(explicitHeight)) {
                throw new IllegalArgumentException("HITBOX_INVALID: " + sourceLabel);
            }
        }
        float fallbackWidth = type == VehicleType.AIR ? 1.75f : 1.2f;
        float fallbackHeight = type == VehicleType.AIR ? 0.85f : 0.9f;
        BoundingBoxDescriptor.UnifiedHitbox hitbox = BoundingBoxDescriptor.computeUnified(
                boxes, explicitWidth, explicitHeight, fallbackWidth, fallbackHeight);
        return new BoundingBoxReadResult(boxes, hitbox);
    }

    private record BoundingBoxReadResult(List<BoundingBoxDescriptor> boxes,
                                         BoundingBoxDescriptor.UnifiedHitbox hitbox) {
    }

    private static SeatCameraConfig readSeatCamera(JsonObject root, VehicleType type,
                                                   BoundingBoxDescriptor.UnifiedHitbox hitbox,
                                                   boolean v3, String sourceLabel, Logger logger) {
        SeatCameraConfig fallback = type == VehicleType.GROUND
                ? SeatCameraConfig.groundDefault() : SeatCameraConfig.airDefault();
        float seatX = fallback.seatX();
        float seatY = fallback.seatY();
        float seatZ = fallback.seatZ();
        float camX = fallback.cameraOffsetX();
        float camY = fallback.cameraOffsetY();
        float camZ = fallback.cameraOffsetZ();
        float distance = fallback.thirdPersonDistance();
        float eyeHeight = hitbox.height() * 0.85f;
        float yOffset = 0f;
        float pitchOffset = 0f;
        boolean mouseEnabled = fallback.mouseFlightEnabled();
        float sensitivity = 1.0f;
        // A 0.5 % dead band = 0.9 deg of yaw / 0.45 deg of pitch. IA's historical 5 % (9 deg)
        // dead band was the visible "minimum steering step" that made runway alignment hard.
        float deadzone = 0.005f;

        if (root.has("passengerPositions") && root.get("passengerPositions").isJsonArray()) {
            JsonArray layouts = root.getAsJsonArray("passengerPositions");
            if (root.has("seats")) {
                logger.warn("event=vehicle.deprecated_field source={} field=seats", sourceLabel);
            }
            if (layouts.size() > 1) {
                logger.warn("event=vehicle.single_driver_clamped source={} field=passengerPositions", sourceLabel);
            }
            if (!layouts.isEmpty() && layouts.get(0).isJsonArray()) {
                JsonArray seats = layouts.get(0).getAsJsonArray();
                if (seats.size() > 1) {
                    logger.warn("event=vehicle.single_driver_clamped source={} field=passengerPositions",
                            sourceLabel);
                }
                if (!seats.isEmpty()) {
                    JsonObject seat = requireObject(seats.get(0), "passengerPositions[0][0]");
                    seatX = optFloat(seat, "x", seatX);
                    seatY = optFloat(seat, "y", seatY);
                    seatZ = optFloat(seat, "z", seatZ);
                    camX = optFloat(seat, "cameraOffsetX", camX);
                    camY = optFloat(seat, "cameraOffsetY", camY);
                    camZ = optFloat(seat, "cameraOffsetZ", camZ);
                }
            }
        } else if (root.has("seats") && root.get("seats").isJsonArray()) {
            JsonArray seats = root.getAsJsonArray("seats");
            logger.warn("event=vehicle.deprecated_field source={} field=seats", sourceLabel);
            if (!seats.isEmpty() && seats.get(0).isJsonObject()) {
                JsonObject seat = seats.get(0).getAsJsonObject();
                seatX = optFloat(seat, "x", seatX);
                seatY = optFloat(seat, "y", seatY);
                seatZ = optFloat(seat, "z", seatZ);
                camX = optFloat(seat, "cameraOffsetX", camX);
                camY = optFloat(seat, "cameraOffsetY", camY);
                camZ = optFloat(seat, "cameraOffsetZ", camZ);
            }
        }

        if (root.has("camera")) {
            JsonObject camera = requireObject(root, "camera", "camera");
            distance = optFloat(camera, "third_person_distance",
                    optFloat(camera, "thirdPersonDistance", distance));
            camX = optFloat(camera, "first_person_offset_x", camX);
            camY = optFloat(camera, "first_person_offset_y", camY);
            camZ = optFloat(camera, "first_person_offset_z", camZ);
            if (camera.has("first_person") && camera.get("first_person").isJsonObject()) {
                JsonObject first = camera.getAsJsonObject("first_person");
                camX = optFloat(first, "x", camX);
                camY = optFloat(first, "y", camY);
                camZ = optFloat(first, "z", camZ);
                eyeHeight = optFloat(first, "eye_height", eyeHeight);
            }
            if (camera.has("third_person") && camera.get("third_person").isJsonObject()) {
                JsonObject third = camera.getAsJsonObject("third_person");
                distance = optFloat(third, "distance", distance);
                yOffset = optFloat(third, "y_offset", yOffset);
                pitchOffset = optFloat(third, "pitch_offset", pitchOffset);
            }
            if (camera.has("mouse_flight") && camera.get("mouse_flight").isJsonObject()) {
                JsonObject mouse = camera.getAsJsonObject("mouse_flight");
                mouseEnabled = optBool(mouse, "enabled_by_default", mouseEnabled);
                sensitivity = optFloat(mouse, "sensitivity", sensitivity);
                deadzone = optFloat(mouse, "deadzone", deadzone);
            }
        }
        if (eyeHeight > hitbox.height()) {
            eyeHeight = hitbox.height();
        }
        return new SeatCameraConfig(seatX, seatY, seatZ, camX, camY, camZ, distance,
                eyeHeight, yOffset, pitchOffset, mouseEnabled, sensitivity, deadzone);
    }

    private static int readResearch(JsonObject root, boolean strictPack) {
        if (!root.has("research") || !root.get("research").isJsonObject()) {
            if (strictPack) {
                throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack section: research");
            }
            return 0;
        }
        JsonObject research = root.getAsJsonObject("research");
        if (strictPack && (!research.has("levels") || research.get("levels").isJsonNull())) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack field: research.levels");
        }
        return Math.max(0, optInt(research, "levels", 0));
    }

    private static List<MaterialRequirement> readMaterials(JsonObject root, String section, boolean v3,
                                                           boolean strictPack, String sourceLabel,
                                                           Logger logger) {
        if (!root.has(section) || !root.get(section).isJsonObject()) {
            if (strictPack) {
                throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack section: " + section);
            }
            return List.of();
        }
        JsonObject obj = root.getAsJsonObject(section);
        if (v3) {
            rejectSchedulingFields(obj, section, sourceLabel);
        } else {
            warnSchedulingFields(obj, section, sourceLabel, logger);
        }
        if (obj.has("instant") && v3) {
            logger.warn("event=vehicle.deprecated_field source={} field={}.instant", sourceLabel, section);
        }
        if (!obj.has("materials") || !obj.get("materials").isJsonArray()) {
            if (strictPack) {
                throw new IllegalArgumentException("MANIFEST_INVALID: " + section + ".materials must be an array");
            }
            return List.of();
        }
        JsonArray materials = obj.getAsJsonArray("materials");
        int maxMaterials = "craft".equals(section)
                ? PackSecurity.MAX_CRAFT_MATERIALS : PackSecurity.MAX_REPAIR_MATERIALS;
        if (materials.size() > maxMaterials) {
            throw new IllegalArgumentException("MATERIALS_TOO_MANY: " + section + ".materials has "
                    + materials.size() + " entries, maximum is " + maxMaterials);
        }
        List<MaterialRequirement> result = new ArrayList<>();
        for (JsonElement element : materials) {
            JsonObject material = requireObject(element, section + ".materials[]");
            String item = optString(material, "item", "");
            String tag = optString(material, "tag", "");
            if (!item.isEmpty() && !tag.isEmpty()) {
                throw new IllegalArgumentException("MATERIAL_INVALID: exactly one of item/tag is allowed");
            }
            if (item.isEmpty() && tag.isEmpty()) {
                throw new IllegalArgumentException("MATERIAL_INVALID: one of item/tag is required");
            }
            int count = optInt(material, "count", 1);
            if (count < 1) {
                throw new IllegalArgumentException("MATERIAL_INVALID: count must be >= 1");
            }
            if (!item.isEmpty()) {
                PackSecurity.validateItemOrTagId(item, false);
                result.add(new MaterialRequirement(item, count));
            } else {
                String normalizedTag = tag.startsWith("#") ? tag : "#" + tag;
                PackSecurity.validateItemOrTagId(normalizedTag, true);
                result.add(new MaterialRequirement(normalizedTag, count));
            }
        }
        if (strictPack && result.isEmpty()) {
            throw new IllegalArgumentException("MANIFEST_INVALID: " + section + ".materials must not be empty");
        }
        return result;
    }

    private static RepairReadResult readRepair(JsonObject root, int schema, boolean strictPack,
                                               String sourceLabel, Logger logger) {
        List<MaterialRequirement> materials = readMaterials(root, "repair", schema >= 3,
                strictPack, sourceLabel, logger);
        float healthPerBatch = 0f;
        if (root.has("repair") && root.get("repair").isJsonObject()) {
            JsonObject repair = root.getAsJsonObject("repair");
            healthPerBatch = optFloat(repair, "health_per_batch", 0f);
            if (schema >= 3 && strictPack && healthPerBatch <= 0f) {
                throw new IllegalArgumentException("REPAIR_INVALID: health_per_batch is required");
            }
            if (healthPerBatch <= 0f) {
                logger.warn("event=vehicle.deprecated_field source={} field=repair.health_per_batch", sourceLabel);
            }
        } else if (strictPack) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack section: repair");
        }
        return new RepairReadResult(materials, healthPerBatch);
    }

    private record RepairReadResult(List<MaterialRequirement> materials, float healthPerBatch) {
    }

    private static FuelReadResult readFuel(JsonObject root, boolean v3, boolean strictPack,
                                           String sourceLabel, Logger logger) {
        boolean enabled = true;
        float capacity = 100f;
        boolean hasConsumption = false;
        float consumption = 1.5f;
        boolean hasBlocksPerFuel = false;
        float blocksPerFuel = 0f;
        List<FuelEntry> entries = new ArrayList<>();
        List<String> accepted = new ArrayList<>();
        boolean hasSection = root.has("fuel_system") && root.get("fuel_system").isJsonObject();
        if (hasSection) {
            JsonObject fuel = root.getAsJsonObject("fuel_system");
            enabled = optBool(fuel, "enabled", true);
            capacity = optFloat(fuel, "capacity", 100f);
            hasConsumption = fuel.has("consumption") && !fuel.get("consumption").isJsonNull();
            consumption = optFloat(fuel, "consumption", 1.5f);
            hasBlocksPerFuel = fuel.has("blocks_per_fuel")
                    && !fuel.get("blocks_per_fuel").isJsonNull();
            if (hasBlocksPerFuel) {
                blocksPerFuel = optFloat(fuel, "blocks_per_fuel", 0f);
                if (!Float.isFinite(blocksPerFuel) || blocksPerFuel <= 0f) {
                    throw new IllegalArgumentException("FUEL_INVALID: blocks_per_fuel must be > 0");
                }
            }
            if (enabled && v3) {
                if (!fuel.has("capacity") || !fuel.has("accepted")
                        || (!hasBlocksPerFuel && !hasConsumption)) {
                    throw new IllegalArgumentException("FUEL_SYSTEM_INCOMPLETE");
                }
            }
            if (fuel.has("accepted") && !fuel.get("accepted").isJsonNull()) {
                JsonElement acceptedElement = fuel.get("accepted");
                if (acceptedElement.isJsonPrimitive()) {
                    String value = acceptedElement.getAsString().trim();
                    if (!value.isEmpty()) {
                        if (FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(value)) {
                            accepted.add(FuelEntry.VANILLA_FURNACE_FUEL_PRESET);
                        } else {
                            PackSecurity.validateItemOrTagId(value, value.startsWith("#"));
                            entries.add(new FuelEntry(value, 1, 1.0f));
                            accepted.add(value);
                        }
                    }
                } else if (acceptedElement.isJsonArray()) {
                    for (JsonElement element : acceptedElement.getAsJsonArray()) {
                        readFuelEntry(element, v3, entries, accepted);
                    }
                }
            }
            if (enabled && strictPack && accepted.isEmpty()) {
                throw new IllegalArgumentException("FUEL_SYSTEM_INCOMPLETE: accepted must not be empty");
            }
        } else if (strictPack) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack section: fuel_system");
        }
        if (!Float.isFinite(capacity) || capacity <= 0f) {
            capacity = 100f;
        }
        if (!Float.isFinite(consumption) || consumption < 0f) {
            consumption = 1.5f;
        }
        if (!hasBlocksPerFuel && !hasConsumption) {
            // Modern packs that omit both legacy consumption and blocks_per_fuel get the default
            // 40 blocks per fuel unit; legacy packs declaring consumption keep time-based burn.
            blocksPerFuel = 40.0f;
        }
        if (accepted.isEmpty()) {
            if (v3) {
                accepted.add(FuelEntry.VANILLA_FURNACE_FUEL_PRESET);
            } else {
                logger.warn("event=vehicle.deprecated_field source={} field=fuel_system.accepted "
                        + "(legacy default coal/charcoal)", sourceLabel);
                entries.add(new FuelEntry("minecraft:coal", 1, 80.0f));
                entries.add(new FuelEntry("minecraft:charcoal", 1, 80.0f));
                accepted.add("minecraft:coal");
                accepted.add("minecraft:charcoal");
            }
        }
        return new FuelReadResult(enabled, capacity, consumption, blocksPerFuel, entries, accepted);
    }

    private static void readFuelEntry(JsonElement element, boolean v3, List<FuelEntry> entries,
                                      List<String> accepted) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString().trim();
            if (value.isEmpty()) {
                return;
            }
            if (FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(value)) {
                accepted.add(FuelEntry.VANILLA_FURNACE_FUEL_PRESET);
                return;
            }
            PackSecurity.validateItemOrTagId(value, value.startsWith("#"));
            entries.add(new FuelEntry(value, 1, 1.0f));
            accepted.add(value);
            return;
        }
        JsonObject object = requireObject(element, "fuel_system.accepted[]");
        String item = optString(object, "item", "");
        String tag = optString(object, "tag", "");
        if (!item.isEmpty() && !tag.isEmpty()) {
            throw new IllegalArgumentException("FUEL_INVALID: exactly one of item/tag is allowed");
        }
        if (item.isEmpty() && tag.isEmpty()) {
            throw new IllegalArgumentException("FUEL_INVALID: one of item/tag is required");
        }
        int count = optInt(object, "count", 1);
        if (count < 1) {
            throw new IllegalArgumentException("FUEL_INVALID: count must be >= 1");
        }
        float fuelValue = optFloat(object, "fuel_value", 1.0f);
        if (!Float.isFinite(fuelValue) || fuelValue <= 0f) {
            throw new IllegalArgumentException("FUEL_INVALID: fuel_value must be > 0");
        }
        String value = !item.isEmpty() ? item : (tag.startsWith("#") ? tag : "#" + tag);
        PackSecurity.validateItemOrTagId(value, value.startsWith("#"));
        entries.add(new FuelEntry(value, count, fuelValue));
        accepted.add(value);
    }

    private record FuelReadResult(boolean enabled, float capacity, float consumption,
                                  float blocksPerFuel, List<FuelEntry> entries,
                                  List<String> acceptedFuels) {
    }

    /**
     * Reads the optional {@code trails} array. Each entry is a local firework emitter. The IA
     * visual keys {@code size}/{@code rotate}/{@code gray} are ignored and IA's {@code length} is
     * accepted as a lifetime fallback ({@code length / 2}, clamped 2..100 ticks).
     */
    private static List<TrailEmitterConfig> readTrails(JsonObject root, VehicleType type) {
        if (!root.has("trails") || root.get("trails").isJsonNull()) {
            return List.of();
        }
        JsonElement element = root.get("trails");
        if (!element.isJsonArray()) {
            throw new IllegalArgumentException("TRAILS_INVALID: trails must be an array");
        }
        JsonArray array = element.getAsJsonArray();
        if (array.size() > TrailEmitterConfig.MAX_TRAILS) {
            throw new IllegalArgumentException("TRAILS_INVALID: at most "
                    + TrailEmitterConfig.MAX_TRAILS + " trail emitters are allowed");
        }
        List<TrailEmitterConfig> trails = new ArrayList<>(array.size());
        for (JsonElement entry : array) {
            if (entry == null || !entry.isJsonObject()) {
                throw new IllegalArgumentException(
                        "TRAILS_INVALID: each trail emitter must be an object");
            }
            JsonObject object = entry.getAsJsonObject();
            float x = readTrailNumber(object, "x", Float.NaN);
            float y = readTrailNumber(object, "y", Float.NaN);
            float z = readTrailNumber(object, "z", Float.NaN);
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                throw new IllegalArgumentException(
                        "TRAILS_INVALID: x, y and z must be finite numbers");
            }
            float minSpeed = readTrailNumber(object, "min_speed",
                    TrailEmitterConfig.defaultMinSpeed(type == VehicleType.AIR));
            if (minSpeed < 0f) {
                throw new IllegalArgumentException(
                        "TRAILS_INVALID: min_speed must be >= 0");
            }
            int interval = readTrailInt(object, "interval", TrailEmitterConfig.DEFAULT_INTERVAL);
            int lifetime;
            if (object.has("lifetime")) {
                lifetime = readTrailInt(object, "lifetime", TrailEmitterConfig.DEFAULT_LIFETIME);
                if (lifetime < 0) {
                    throw new IllegalArgumentException("TRAILS_INVALID: lifetime must be >= 0");
                }
            } else if (object.has("length")) {
                int length = readTrailInt(object, "length", TrailEmitterConfig.DEFAULT_LIFETIME * 2);
                if (length < 0) {
                    throw new IllegalArgumentException("TRAILS_INVALID: length must be >= 0");
                }
                lifetime = Math.max(TrailEmitterConfig.MIN_LIFETIME,
                        Math.min(TrailEmitterConfig.MAX_LIFETIME, length / 2));
            } else {
                lifetime = TrailEmitterConfig.DEFAULT_LIFETIME;
            }
            float spread = readTrailNumber(object, "spread", TrailEmitterConfig.DEFAULT_SPREAD);
            if (spread < 0f) {
                throw new IllegalArgumentException("TRAILS_INVALID: spread must be >= 0");
            }
            trails.add(new TrailEmitterConfig(x, y, z, minSpeed, interval, lifetime, spread));
        }
        return List.copyOf(trails);
    }

    /**
     * Reads the optional {@code sound} block. Omitted fields inherit the {@code flight_profile}
     * default; an empty preset string disables that cue. Invalid presets/ranges reject the whole
     * pack before any snapshot swap.
     */
    private static SoundConfig readSound(JsonObject root, String flightProfile, VehicleType type,
                                         UnknownKeys unknownKeys) {
        SoundConfig defaults = SoundConfig.defaultsFor(flightProfile, type);
        JsonElement element = root.get("sound");
        if (element == null || element.isJsonNull()) {
            return defaults;
        }
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("SOUND_INVALID: sound must be an object");
        }
        JsonObject object = element.getAsJsonObject();
        for (String key : object.keySet()) {
            if (!Set.of("engine", "engine_start", "volume", "pitch",
                    "loop_profile", "assets").contains(key)) {
                unknownKeys.add("sound." + key);
            }
        }
        String engine = readSoundPreset(object, "engine", defaults.engineSound());
        String engineStart = readSoundPreset(object, "engine_start", defaults.engineStartSound());
        float volume = readSoundNumber(object, "volume", defaults.volume(), 0f, 2f);
        float pitch = readSoundNumber(object, "pitch", defaults.pitch(), 0.25f, 2f);
        LoopSoundProfile loopProfile = readLoopProfile(object);
        List<SoundAssetBinding> assets = readSoundAssets(object);
        return new SoundConfig(engine, engineStart, volume, pitch, loopProfile, assets);
    }

    private static LoopSoundProfile readLoopProfile(JsonObject sound) {
        JsonElement element = sound.get("loop_profile");
        if (element == null || element.isJsonNull()) {
            return LoopSoundProfile.NONE;
        }
        JsonObject object = requireObject(element, "sound.loop_profile");
        try {
            JsonElement bandsElement = object.get("bands");
            List<RpmBand> bands = new ArrayList<>();
            if (bandsElement != null && !bandsElement.isJsonNull()) {
                JsonArray array = requireArray(bandsElement, "sound.loop_profile.bands");
                if (array.size() > LoopSoundProfile.MAX_BANDS) {
                    throw new IllegalArgumentException("too many bands: " + array.size());
                }
                for (int i = 0; i < array.size(); i++) {
                    bands.add(readRpmBand(requireObject(array.get(i),
                            "sound.loop_profile.bands[" + i + "]")));
                }
            }
            return new LoopSoundProfile(
                    optString(object, "start_key", ""),
                    optString(object, "stop_key", ""),
                    optString(object, "sputter_key", ""),
                    optString(object, "crank_key", ""),
                    optString(object, "crank_inside_key", ""),
                    bands,
                    optFloat(object, "distant_start", LoopSoundProfile.DEFAULT_DISTANT_START),
                    optFloat(object, "far_distant_start",
                            LoopSoundProfile.DEFAULT_FAR_DISTANT_START),
                    optFloat(object, "max_distance", LoopSoundProfile.DEFAULT_MAX_DISTANCE),
                    optFloat(object, "interior_mix", 1f),
                    optFloat(object, "exterior_mix", 1f));
        } catch (IllegalArgumentException exception) {
            throw soundInvalid(exception);
        }
    }

    private static RpmBand readRpmBand(JsonObject object) {
        return new RpmBand(
                firstString(object, "exterior", "exterior_key"),
                firstString(object, "interior", "interior_key"),
                firstString(object, "distant", "distant_key"),
                firstString(object, "far_distant", "far_distant_key"),
                optFloat(object, "center", RpmBand.DEFAULT_CENTER),
                optFloat(object, "width", RpmBand.DEFAULT_WIDTH),
                optFloat(object, "pitch_min", RpmBand.DEFAULT_PITCH_MIN),
                optFloat(object, "pitch_max", RpmBand.DEFAULT_PITCH_MAX),
                optFloat(object, "volume", RpmBand.DEFAULT_VOLUME));
    }

    private static List<SoundAssetBinding> readSoundAssets(JsonObject sound) {
        JsonElement element = sound.get("assets");
        if (element == null || element.isJsonNull()) {
            return List.of();
        }
        JsonArray array = requireArray(element, "sound.assets");
        if (array.size() > PackSecurity.MAX_SOUND_ASSETS) {
            throw new IllegalArgumentException("SOUND_INVALID: too many sound assets: "
                    + array.size() + " > " + PackSecurity.MAX_SOUND_ASSETS);
        }
        List<SoundAssetBinding> assets = new ArrayList<>(array.size());
        Set<String> keys = new LinkedHashSet<>();
        for (int i = 0; i < array.size(); i++) {
            JsonObject object = requireObject(array.get(i), "sound.assets[" + i + "]");
            try {
                SoundAssetBinding binding = new SoundAssetBinding(
                        requireString(object, "key"), requireString(object, "file"));
                if (!keys.add(binding.key())) {
                    throw new IllegalArgumentException("SOUND_INVALID: duplicate asset key: "
                            + binding.key());
                }
                assets.add(binding);
            } catch (IllegalArgumentException exception) {
                throw soundInvalid(exception);
            }
        }
        return List.copyOf(assets);
    }

    private static ActuatorConfig readActuators(JsonObject root, UnknownKeys unknownKeys) {
        JsonElement element = root.get("actuators");
        if (element == null || element.isJsonNull()) {
            return ActuatorConfig.NONE;
        }
        JsonObject object = requireObject(element, "actuators");
        for (String key : object.keySet()) {
            if (!Set.of("doors", "lights", "landing_gear", "landingGear").contains(key)) {
                unknownKeys.add("actuators." + key);
            }
        }
        try {
            List<DoorConfig> doors = readDoors(object.get("doors"));
            LightsConfig lights = readLights(object.get("lights"));
            LandingGearConfig gear = readLandingGear(firstPresent(object,
                    "landing_gear", "landingGear"));
            for (DoorConfig door : doors) {
                if (!KNOWN_ANIMATION_VARIABLES.contains(door.variable())) {
                    throw new IllegalArgumentException("UNKNOWN_ANIMATION_VARIABLE: "
                            + door.variable());
                }
            }
            if (!KNOWN_ANIMATION_VARIABLES.contains(gear.gearVariable())
                    || !KNOWN_ANIMATION_VARIABLES.contains(gear.hatchVariable())) {
                throw new IllegalArgumentException("UNKNOWN_ANIMATION_VARIABLE: landing gear");
            }
            return new ActuatorConfig(doors, lights, gear);
        } catch (IllegalArgumentException exception) {
            throw actuatorInvalid(exception);
        }
    }

    private static List<DoorConfig> readDoors(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return List.of();
        }
        JsonArray array = requireArray(element, "actuators.doors");
        if (array.size() > PackSecurity.MAX_DOORS) {
            throw new IllegalArgumentException("too many doors: " + array.size() + " > "
                    + PackSecurity.MAX_DOORS);
        }
        List<DoorConfig> doors = new ArrayList<>(array.size());
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < array.size(); i++) {
            JsonObject object = requireObject(array.get(i), "actuators.doors[" + i + "]");
            DoorConfig door = new DoorConfig(
                    requireString(object, "id"),
                    optString(object, "variable", ""),
                    optInt(object, "move_ticks", 0),
                    optFloat(object, "reach", DoorConfig.DEFAULT_REACH),
                    readDoorHitbox(firstPresent(object, "closed_hitbox", "closedHitbox")),
                    readDoorHitbox(firstPresent(object, "open_hitbox", "openHitbox")),
                    optBool(object, "auto_close_on_mount", false),
                    optBool(object, "auto_close_on_engine_start", true),
                    optString(object, "open_sound", ""),
                    optString(object, "close_sound", ""));
            if (!ids.add(door.id())) {
                throw new IllegalArgumentException("duplicate door id: " + door.id());
            }
            doors.add(door);
        }
        return List.copyOf(doors);
    }

    private static DoorHitbox readDoorHitbox(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return DoorHitbox.DEFAULT;
        }
        JsonObject object = requireObject(element, "door hitbox");
        float[] center = readTriplet(object.get("center"), 0f, 0f, 0f);
        float[] half = readTriplet(object.get("half"), 0.5f, 0.5f, 0.5f);
        center[0] = optFloat(object, "center_x", center[0]);
        center[1] = optFloat(object, "center_y", center[1]);
        center[2] = optFloat(object, "center_z", center[2]);
        half[0] = optFloat(object, "half_x", half[0]);
        half[1] = optFloat(object, "half_y", half[1]);
        half[2] = optFloat(object, "half_z", half[2]);
        return DoorHitbox.of(center, half);
    }

    private static LightsConfig readLights(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return LightsConfig.disabled();
        }
        JsonObject object = requireObject(element, "actuators.lights");
        return new LightsConfig(
                optBool(object, "enabled", false),
                optBool(object, "default_on", false),
                optString(object, "definition_file", ""),
                optFloat(object, "lod_distance", LightsConfig.DEFAULT_LOD_DISTANCE));
    }

    private static LandingGearConfig readLandingGear(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return LandingGearConfig.disabled();
        }
        JsonObject object = requireObject(element, "actuators.landing_gear");
        return new LandingGearConfig(
                optBool(object, "enabled", false),
                optBool(object, "deployed_by_default", true),
                optString(object, "gear_variable", ""),
                optString(object, "hatch_variable", ""),
                optInt(object, "move_ticks", 0));
    }

    private static RenderConfig readRender(JsonObject root, UnknownKeys unknownKeys) {
        JsonElement element = root.get("render");
        if (element == null || element.isJsonNull()) {
            return RenderConfig.DEFAULT;
        }
        JsonObject object = requireObject(element, "render");
        for (String key : object.keySet()) {
            if (!Set.of("translucent_parts", "translucentParts", "propeller_blurs",
                    "propellerBlurs").contains(key)) {
                unknownKeys.add("render." + key);
            }
        }
        try {
            List<String> translucent = readStringArray(firstPresent(object,
                    "translucent_parts", "translucentParts"), PackSecurity.MAX_TRANSLUCENT_PARTS,
                    "render.translucent_parts");
            List<PropellerBlurConfig> blurs = new ArrayList<>();
            JsonElement blursElement = firstPresent(object, "propeller_blurs", "propellerBlurs");
            if (blursElement != null && !blursElement.isJsonNull()) {
                JsonArray array = requireArray(blursElement, "render.propeller_blurs");
                if (array.size() > PackSecurity.MAX_PROPELLER_BLURS) {
                    throw new IllegalArgumentException("too many propeller blurs: " + array.size());
                }
                for (int i = 0; i < array.size(); i++) {
                    JsonObject blur = requireObject(array.get(i), "render.propeller_blurs[" + i + "]");
                    blurs.add(new PropellerBlurConfig(
                            requireString(blur, "blade_bone"),
                            requireString(blur, "blur_bone"),
                            optFloat(blur, "blur_start", PropellerBlurConfig.DEFAULT_BLUR_START),
                            optFloat(blur, "blur_full", PropellerBlurConfig.DEFAULT_BLUR_FULL)));
                }
            }
            return new RenderConfig(translucent, blurs);
        } catch (IllegalArgumentException exception) {
            throw renderInvalid(exception);
        }
    }

    private static List<String> readStringArray(JsonElement element, int limit, String field) {
        if (element == null || element.isJsonNull()) {
            return List.of();
        }
        JsonArray array = requireArray(element, field);
        if (array.size() > limit) {
            throw new IllegalArgumentException(field + " exceeds " + limit);
        }
        List<String> result = new ArrayList<>(array.size());
        for (int i = 0; i < array.size(); i++) {
            JsonElement entry = array.get(i);
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(field + " entries must be strings");
            }
            result.add(entry.getAsString());
        }
        return result;
    }

    private static float[] readTriplet(JsonElement element, float fallbackX, float fallbackY,
                                       float fallbackZ) {
        if (element == null || element.isJsonNull()) {
            return new float[] {fallbackX, fallbackY, fallbackZ};
        }
        JsonArray array = requireArray(element, "triplet");
        if (array.size() != 3) {
            throw new IllegalArgumentException("triplet must have 3 values");
        }
        float[] result = new float[3];
        for (int i = 0; i < 3; i++) {
            JsonElement entry = array.get(i);
            if (!entry.isJsonPrimitive() || !((JsonPrimitive) entry).isNumber()) {
                throw new IllegalArgumentException("triplet must contain numbers");
            }
            result[i] = entry.getAsFloat();
        }
        return result;
    }

    private static String firstString(JsonObject object, String key, String alias) {
        String value = optString(object, key, "");
        return value.isEmpty() ? optString(object, alias, "") : value;
    }

    private static JsonElement firstPresent(JsonObject object, String... keys) {
        for (String key : keys) {
            JsonElement element = object.get(key);
            if (element != null && !element.isJsonNull()) {
                return element;
            }
        }
        return null;
    }

    private static IllegalArgumentException soundInvalid(IllegalArgumentException cause) {
        if (cause.getMessage() != null && cause.getMessage().startsWith("SOUND_INVALID:")) {
            return cause;
        }
        return new IllegalArgumentException("SOUND_INVALID: " + cause.getMessage(), cause);
    }

    private static IllegalArgumentException actuatorInvalid(IllegalArgumentException cause) {
        String message = cause.getMessage() == null ? "" : cause.getMessage();
        if (message.startsWith("ACTUATORS_INVALID:")) {
            return cause;
        }
        return new IllegalArgumentException("ACTUATORS_INVALID: " + message, cause);
    }

    private static IllegalArgumentException renderInvalid(IllegalArgumentException cause) {
        String message = cause.getMessage() == null ? "" : cause.getMessage();
        if (message.startsWith("RENDER_INVALID:")) {
            return cause;
        }
        return new IllegalArgumentException("RENDER_INVALID: " + message, cause);
    }

    /**
     * Reads the optional pack-controlled engine spool response. {@code <= 0} keeps the historical
     * {@code acceleration}-derived formula in {@code AirPhysicsSolver}.
     */
    private static float readEngineReactionSpeed(JsonObject root) {
        JsonElement element = null;
        if (root.has("physics") && root.get("physics").isJsonObject()) {
            element = root.getAsJsonObject("physics").get("engine_reaction_speed");
        }
        if ((element == null || element.isJsonNull())
                && root.has("properties") && root.get("properties").isJsonObject()) {
            element = root.getAsJsonObject("properties").get("engine_reaction_speed");
        }
        if (element == null || element.isJsonNull()) {
            return 0f;
        }
        Number number = number(element, "engine_reaction_speed");
        float value = number.floatValue();
        if (!Float.isFinite(value) || value < 0f || value > 1000f) {
            throw new IllegalArgumentException(
                    "PHYSICS_INVALID: engine_reaction_speed must be within [0, 1000]");
        }
        return value;
    }

    private static String readSoundPreset(JsonObject object, String key, String fallback) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("SOUND_INVALID: " + key + " must be a preset string");
        }
        String value = element.getAsString().trim();
        if (value.isEmpty()) {
            return "";
        }
        if (!SoundConfig.isAllowedPreset(value)) {
            throw new IllegalArgumentException("SOUND_INVALID: " + key
                    + " must be one of " + SoundConfig.PRESETS + " or empty, got: " + value);
        }
        return value;
    }

    private static float readSoundNumber(JsonObject object, String key, float fallback,
                                         float minimum, float maximum) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("SOUND_INVALID: " + key + " must be a finite number");
        }
        float value = element.getAsFloat();
        if (!Float.isFinite(value) || value < minimum || value > maximum) {
            throw new IllegalArgumentException("SOUND_INVALID: " + key + " must be within ["
                    + minimum + ", " + maximum + "]");
        }
        return value;
    }

    private static float readTrailNumber(JsonObject object, String key, float fallback) {
        JsonElement element = object.get(key);
        if (element == null) {
            return fallback;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(
                    "TRAILS_INVALID: " + key + " must be a finite number");
        }
        float value = element.getAsFloat();
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(
                    "TRAILS_INVALID: " + key + " must be a finite number");
        }
        return value;
    }

    private static int readTrailInt(JsonObject object, String key, int fallback) {
        JsonElement element = object.get(key);
        if (element == null) {
            return fallback;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(
                    "TRAILS_INVALID: " + key + " must be a finite number");
        }
        float value = element.getAsFloat();
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(
                    "TRAILS_INVALID: " + key + " must be a finite number");
        }
        return Math.round(value);
    }

    private static void validateCompatibilityArrays(JsonObject root, String sourceLabel, Logger logger) {
        validateCompatibilityArray(root, "inventorySlots", 64, sourceLabel, logger);
        validateCompatibilityArray(root, "weaponMounts", 64, sourceLabel, logger);
        validateCompatibilityArray(root, "upgrades", 32, sourceLabel, logger);
    }

    private static void validateCompatibilityArray(JsonObject root, String field, int maxEntries,
                                                   String sourceLabel, Logger logger) {
        if (!root.has(field)) {
            return;
        }
        JsonElement value = root.get(field);
        if (!value.isJsonArray()) {
            logger.warn("event=vehicle.compat_field_invalid source={} field={}", sourceLabel, field);
            return;
        }
        int size = value.getAsJsonArray().size();
        if (size > maxEntries) {
            logger.warn("event=vehicle.compat_field_limit source={} field={} size={} max={}",
                    sourceLabel, field, size, maxEntries);
        }
    }

    private static void validateAnimationVariables(JsonObject root, boolean v3) {
        if (!root.has("animation") || !root.get("animation").isJsonObject()) {
            return;
        }
        JsonObject animation = root.getAsJsonObject("animation");
        if (!animation.has("variables") || !animation.get("variables").isJsonObject()) {
            return;
        }
        JsonObject variables = animation.getAsJsonObject("variables");
        for (Map.Entry<String, JsonElement> entry : variables.entrySet()) {
            if (!KNOWN_ANIMATION_VARIABLES.contains(entry.getKey())) {
                if (v3) {
                    throw new IllegalArgumentException("UNKNOWN_ANIMATION_VARIABLE: " + entry.getKey());
                }
                continue;
            }
            if (!entry.getValue().isJsonPrimitive()
                    || !((JsonPrimitive) entry.getValue()).isNumber()
                    || !Float.isFinite(entry.getValue().getAsFloat())) {
                throw new IllegalArgumentException("ANIMATION_VARIABLE_INVALID: " + entry.getKey());
            }
        }
    }

    private static void rejectSchedulingFields(JsonObject section, String name, String sourceLabel) {
        if (section.has("time_seconds") || section.has("queue_size")) {
            throw new IllegalArgumentException("DEPRECATED_SCHEDULING_FIELD: " + name);
        }
    }

    private static void warnSchedulingFields(JsonObject section, String name, String sourceLabel,
                                             Logger logger) {
        for (String field : new String[] {"time_seconds", "queue_size", "instant"}) {
            if (section.has(field)) {
                logger.warn("event=vehicle.deprecated_field source={} field={}.{}", sourceLabel, name, field);
            }
        }
    }

    private static void logDeprecated(String sourceLabel, String field, Logger logger) {
        logger.warn("event=vehicle.deprecated_field source={} field={}", sourceLabel, field);
    }

    private static float clampFloat(float value, float minimum, float maximum, float fallback) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        return Math.max(minimum, Math.min(maximum, value));
    }

    /** Strict {@code >= 0} numeric pack value; rejects NaN, infinities and negatives. */
    private static float readNonNegativeFloat(JsonElement element, String what) {
        if (element == null || !element.isJsonPrimitive()
                || !((JsonPrimitive) element).isNumber()) {
            throw new IllegalArgumentException("LIMITS_INVALID: " + what + " must be a number");
        }
        float value = element.getAsFloat();
        if (!Float.isFinite(value) || value < 0f) {
            throw new IllegalArgumentException("LIMITS_INVALID: " + what + " must be finite and >= 0");
        }
        return value;
    }

    private static String requireString(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            throw new IllegalArgumentException("missing required field: " + key);
        }
        return obj.get(key).getAsString();
    }

    private static JsonObject requireObject(JsonElement element, String what) {
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException("JSON_TYPE_INVALID: " + what + " must be an object");
        }
        return element.getAsJsonObject();
    }

    private static JsonArray requireArray(JsonElement element, String what) {
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException("JSON_TYPE_INVALID: " + what + " must be an array");
        }
        return element.getAsJsonArray();
    }

    private static JsonObject requireObject(JsonObject obj, String key, String what) {
        JsonElement element = obj.get(key);
        return requireObject(element, what);
    }

    private static Number number(JsonElement element, String what) {
        if (element == null || !element.isJsonPrimitive()
                || !((JsonPrimitive) element).isNumber()) {
            throw new IllegalArgumentException("JSON_TYPE_INVALID: " + what + " must be a number");
        }
        return element.getAsNumber();
    }

    private static float numberAt(JsonArray array, int index, float fallback) {
        if (index >= array.size()) {
            return fallback;
        }
        JsonElement element = array.get(index);
        return element.isJsonPrimitive() && ((JsonPrimitive) element).isNumber()
                ? element.getAsFloat() : fallback;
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

    private static boolean optBool(JsonObject obj, String key, boolean fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsBoolean() : fallback;
    }

    private static final class UnknownKeys {
        private final Set<String> keys = new LinkedHashSet<>();

        private void add(String key) {
            keys.add(key);
        }

        private void flush(String sourceLabel, Logger logger) {
            int reported = 0;
            for (String key : keys) {
                if (reported >= 16) {
                    logger.warn("event=vehicle.unknown_field source={} suppressed={}",
                            sourceLabel, keys.size() - 16);
                    return;
                }
                logger.warn("event=vehicle.unknown_field source={} field={}", sourceLabel, key);
                reported++;
            }
        }
    }
}
