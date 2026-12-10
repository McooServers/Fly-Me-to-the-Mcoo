package dev.flymetothemcoo.core.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class VehicleStatTest {
    @Test
    void exposesAllTwentySixIa262KeysWithFrozenDefaults() {
        assertEquals(26, VehicleStat.STATS.size());
        assertEquals(26, VehicleStat.STATS.values().stream().map(VehicleStat::name).distinct().count());

        assertEquals(0.0f, VehicleStat.VERTICAL_SPEED.defaultValue());
        assertEquals(-1.0f, VehicleStat.HUD.defaultValue());
        assertEquals(-1.0f, VehicleStat.DIALS.defaultValue());
        assertEquals(0.7f, VehicleStat.LAVA_FRICTION.defaultValue());
        assertEquals(0.9f, VehicleStat.WATER_FRICTION.defaultValue());
        assertEquals(0.95f, VehicleStat.GROUND_FRICTION.defaultValue());
        assertEquals(0.97f, VehicleStat.ROTATION_DECAY.defaultValue());
        assertEquals(0.97f, VehicleStat.HORIZONTAL_DECAY.defaultValue());
        assertEquals(0.97f, VehicleStat.VERTICAL_DECAY.defaultValue());
        assertEquals(1.0f, VehicleStat.MASS.defaultValue());
    }

    @Test
    void propertiesReturnIaDefaultsWhenKeysAreAbsent() {
        VehicleProperties properties = new VehicleProperties(java.util.Map.of());
        assertEquals(-1.0f, properties.get(VehicleStat.HUD));
        assertEquals(-1.0f, properties.get(VehicleStat.DIALS));
        assertEquals(0.7f, properties.get(VehicleStat.LAVA_FRICTION));
        assertEquals(0.95f, properties.get(VehicleStat.BRAKE_FACTOR));
        assertEquals(0.015f, properties.get(VehicleStat.FRICTION));
    }
}