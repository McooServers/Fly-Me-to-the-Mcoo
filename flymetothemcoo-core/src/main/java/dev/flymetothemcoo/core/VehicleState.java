package dev.flymetothemcoo.core;

/**
 * Server snapshot of one vehicle runtime. HUD consumes speed/fuel/health; the full record is kept
 * for diagnostics and future persistence.
 */
public record VehicleState(
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        float roll,
        double speed,
        float fuel,
        float health,
        float maxFuel,
        float maxHealth,
        boolean powered) {

    public float fuelRatio() {
        return maxFuel <= 0f ? 0f : Math.max(0f, Math.min(1f, fuel / maxFuel));
    }

    public float healthRatio() {
        return maxHealth <= 0f ? 0f : Math.max(0f, Math.min(1f, health / maxHealth));
    }
}