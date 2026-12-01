package dev.flymetothemcoo.core;

import java.util.List;

public record VehicleDefinition(
        String id,
        VehicleType type,
        String displayName,
        String modelFile,
        String textureFile,
        VehicleProfile physics,
        boolean fuelEnabled,
        int researchLevels,
        List<MaterialRequirement> craftMaterials,
        List<MaterialRequirement> repairMaterials,
        float maxHealth,
        float minDurability,
        int maxOwned,
        int destroyConfirmSeconds,
        String proxyEntity,
        boolean proxyBaby,
        String glowColor) {

    public VehicleDefinition {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("vehicle definition id must not be blank");
        }
        if (physics == null) {
            throw new IllegalArgumentException("vehicle definition physics must not be null");
        }
        craftMaterials = craftMaterials == null ? List.of() : List.copyOf(craftMaterials);
        repairMaterials = repairMaterials == null ? List.of() : List.copyOf(repairMaterials);
        displayName = displayName == null || displayName.isBlank() ? id : displayName;
        type = type == null ? VehicleType.AIR : type;
        maxHealth = maxHealth <= 0f ? physics.maxHealth() : maxHealth;
        destroyConfirmSeconds = destroyConfirmSeconds <= 0 ? 10 : destroyConfirmSeconds;
        maxOwned = maxOwned <= 0 ? 1 : maxOwned;
    }

    public float researchCost() {
        return researchLevels;
    }
}