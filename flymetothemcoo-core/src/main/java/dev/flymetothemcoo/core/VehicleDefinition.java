package dev.flymetothemcoo.core;

import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import java.util.List;

/**
 * Pure-Java vehicle definition synced from configuration/packs.
 */
public record VehicleDefinition(
        String id,
        VehicleType type,
        String displayName,
        String modelFile,
        String textureFile,
        VehicleProperties iaProperties,
        boolean fuelEnabled,
        float fuelCapacity,
        float fuelConsumption,
        int researchLevels,
        List<MaterialRequirement> craftMaterials,
        List<MaterialRequirement> repairMaterials,
        float maxHealth,
        float minDurability,
        double maxAltitudeY,
        int maxOwned,
        int destroyConfirmSeconds,
        String proxyEntity,
        boolean proxyBaby,
        String glowColor,
        BoundingBoxDescriptor.UnifiedHitbox hitbox,
        List<BoundingBoxDescriptor> boundingBoxes,
        SeatCameraConfig seatCamera,
        String author,
        String license,
        List<String> acceptedFuels) {

    public VehicleDefinition(
            String id,
            VehicleType type,
            String displayName,
            String modelFile,
            String textureFile,
            VehicleProperties iaProperties,
            boolean fuelEnabled,
            float fuelCapacity,
            float fuelConsumption,
            int researchLevels,
            List<MaterialRequirement> craftMaterials,
            List<MaterialRequirement> repairMaterials,
            float maxHealth,
            float minDurability,
            double maxAltitudeY,
            int maxOwned,
            int destroyConfirmSeconds,
            String proxyEntity,
            boolean proxyBaby,
            String glowColor,
            BoundingBoxDescriptor.UnifiedHitbox hitbox,
            List<BoundingBoxDescriptor> boundingBoxes,
            SeatCameraConfig seatCamera) {
        this(id, type, displayName, modelFile, textureFile, iaProperties, fuelEnabled, fuelCapacity,
                fuelConsumption, researchLevels, craftMaterials, repairMaterials, maxHealth, minDurability,
                maxAltitudeY, maxOwned, destroyConfirmSeconds, proxyEntity, proxyBaby, glowColor,
                hitbox, boundingBoxes, seatCamera, "", "", List.of("vanilla_furnace_fuel"));
    }

    public VehicleDefinition {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("vehicle definition id must not be blank");
        }
        iaProperties = iaProperties == null ? VehicleProperties.bambooHopperDefaults() : iaProperties;
        craftMaterials = craftMaterials == null ? List.of() : List.copyOf(craftMaterials);
        repairMaterials = repairMaterials == null ? List.of() : List.copyOf(repairMaterials);
        boundingBoxes = boundingBoxes == null ? List.of() : List.copyOf(boundingBoxes);
        displayName = displayName == null || displayName.isBlank() ? id : displayName;
        type = type == null ? VehicleType.AIR : type;
        fuelCapacity = fuelCapacity <= 0f ? 100f : fuelCapacity;
        fuelConsumption = Math.max(0f, fuelConsumption);
        maxHealth = maxHealth <= 0f ? 100f : maxHealth;
        minDurability = Math.max(0f, minDurability);
        maxAltitudeY = Double.isFinite(maxAltitudeY) ? maxAltitudeY : 256.0;
        destroyConfirmSeconds = destroyConfirmSeconds <= 0 ? 10 : destroyConfirmSeconds;
        maxOwned = maxOwned <= 0 ? 1 : maxOwned;
        hitbox = hitbox == null
                ? BoundingBoxDescriptor.computeUnified(boundingBoxes, 0f, 0f,
                        type == VehicleType.AIR ? 1.75f : 1.2f, type == VehicleType.AIR ? 0.85f : 0.9f)
                : hitbox;
        seatCamera = seatCamera == null
                ? (type == VehicleType.AIR ? SeatCameraConfig.bambooHopperDefault() : SeatCameraConfig.groundDefault())
                : seatCamera;
        author = author == null ? "" : author;
        license = license == null ? "" : license;
        acceptedFuels = (acceptedFuels == null || acceptedFuels.isEmpty())
                ? List.of("vanilla_furnace_fuel")
                : List.copyOf(acceptedFuels);
    }

    public float researchCost() {
        return researchLevels;
    }
}
