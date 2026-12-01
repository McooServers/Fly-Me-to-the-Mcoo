package dev.flymetothemcoo.core;

public enum VehicleType {
    AIR,
    GROUND;

    public static VehicleType fromString(String value) {
        return value != null && "GROUND".equalsIgnoreCase(value.trim()) ? GROUND : AIR;
    }
}