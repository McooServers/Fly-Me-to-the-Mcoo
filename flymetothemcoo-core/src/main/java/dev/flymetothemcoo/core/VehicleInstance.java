package dev.flymetothemcoo.core;

import java.util.UUID;

public final class VehicleInstance {
    private final UUID instanceId;
    private final String definitionId;
    private final UUID owner;
    private float health;
    private float fuel;
    private String dimension;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private InstanceState state;

    public VehicleInstance(UUID instanceId, String definitionId, UUID owner, float health, float fuel,
                           String dimension, double x, double y, double z, float yaw, float pitch,
                           InstanceState state) {
        this.instanceId = instanceId;
        this.definitionId = definitionId;
        this.owner = owner;
        this.health = health;
        this.fuel = fuel;
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.state = state == null ? InstanceState.STORED : state;
    }

    public static VehicleInstance create(String definitionId, UUID owner, float maxHealth, float fuel,
                                         String dimension, double x, double y, double z) {
        return new VehicleInstance(UUID.randomUUID(), definitionId, owner, maxHealth, fuel, dimension,
                x, y, z, 0f, 0f, InstanceState.STORED);
    }

    public UUID instanceId() {
        return instanceId;
    }

    public String definitionId() {
        return definitionId;
    }

    public UUID owner() {
        return owner;
    }

    public float health() {
        return health;
    }

    public void setHealth(float health) {
        this.health = health;
    }

    public float fuel() {
        return fuel;
    }

    public void setFuel(float fuel) {
        this.fuel = fuel;
    }

    public String dimension() {
        return dimension;
    }

    public void setDimension(String dimension) {
        this.dimension = dimension;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    public void setPosition(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    public void setRotation(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public InstanceState state() {
        return state;
    }

    public void setState(InstanceState state) {
        this.state = state;
    }
}