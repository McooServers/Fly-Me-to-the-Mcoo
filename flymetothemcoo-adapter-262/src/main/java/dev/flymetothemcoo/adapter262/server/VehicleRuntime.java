package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.VehicleNetworking.HudPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.adapter262.proxy.EntityProxyAccess;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleState;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.VehicleSimulation;
import dev.flymetothemcoo.core.ia.VehicleStat;
import java.util.Collection;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;

public final class VehicleRuntime {
    private static final int HUD_INTERVAL = 2;
    private static final int INPUT_TIMEOUT_TICKS = 4;
    private static boolean profiling;
    private static long profileTicks;
    private static long profilePhysicsNanos;
    private static long profileEntityNanos;
    private static long profileTelemetryNanos;

    private final Entity proxy;
    private final VehicleInstance instance;
    private final VehicleDefinition definition;
    private final UUID owner;
    private final VehicleSimulation simulation;
    private VehicleInput lastInput = VehicleInput.idle(0);
    private int lastSeq;
    private int ticksSinceInput = INPUT_TIMEOUT_TICKS + 1;
    private int telemetryTicker;
    private VehicleInput debugInput;
    private int debugTicks;
    private boolean dirty;

    VehicleRuntime(Entity proxy, VehicleInstance instance, VehicleDefinition definition) {
        this.proxy = proxy;
        this.instance = instance;
        this.definition = definition;
        this.owner = instance.owner();
        this.simulation = new VehicleSimulation(
                definition.iaProperties(),
                definition.fuelCapacity(),
                definition.fuelConsumption(),
                definition.fuelEnabled(),
                definition.maxHealth(),
                definition.minDurability(),
                definition.maxAltitudeY(),
                instance.x(),
                instance.y(),
                instance.z(),
                instance.yaw(),
                instance.pitch(),
                instance.fuel(),
                instance.health());
    }

    public UUID owner() {
        return owner;
    }

    public Entity proxy() {
        return proxy;
    }

    public VehicleInstance instance() {
        return instance;
    }

    public VehicleDefinition definition() {
        return definition;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void clearDirty() {
        dirty = false;
    }

    void applyInput(VehicleInput input) {
        VehicleInput clamped = input.clamped();
        if (clamped.seq() <= lastSeq) {
            return;
        }
        lastSeq = clamped.seq();
        lastInput = clamped;
        ticksSinceInput = 0;
    }

    void debugInput(VehicleInput input, int ticks) {
        debugInput = input.clamped();
        debugTicks = Math.max(1, ticks);
    }

    void addFuel(float amount) {
        simulation.addFuel(amount);
        syncInstance();
        dirty = true;
    }

    void setFuel(float amount) {
        simulation.setFuel(amount);
        syncInstance();
        dirty = true;
    }

    void setHealth(float amount) {
        simulation.setHealth(amount);
        syncInstance();
        dirty = true;
    }

    void setMaxAltitudeY(double maxAltitudeY) {
        simulation.setMaxAltitudeY(maxAltitudeY);
    }

    float enginePower() {
        return simulation.enginePower();
    }

    boolean onGround() {
        return simulation.onGround();
    }

    double maxAltitudeY() {
        return simulation.maxAltitudeY();
    }

    VehicleState snapshot() {
        return simulation.snapshot();
    }

    ProxyConfigPayload buildConfigPayload() {
        BoundingBoxDescriptor.UnifiedHitbox hitbox = definition.hitbox();
        SeatCameraConfig cam = definition.seatCamera();
        return new ProxyConfigPayload(
                proxy.getId(),
                definition.id(),
                definition.modelFile(),
                hitbox.width(),
                hitbox.height(),
                cam.seatX(),
                cam.seatY(),
                cam.seatZ(),
                cam.cameraOffsetX(),
                cam.cameraOffsetY(),
                cam.cameraOffsetZ(),
                cam.thirdPersonDistance(),
                definition.iaProperties().get(VehicleStat.YAW_SPEED),
                definition.iaProperties().get(VehicleStat.PITCH_SPEED),
                definition.type() == VehicleType.AIR);
    }

    ProxyTelemetryPayload buildTelemetryPayload() {
        return new ProxyTelemetryPayload(
                proxy.getId(),
                simulation.yaw(),
                simulation.pitch(),
                simulation.roll(),
                simulation.enginePower(),
                simulation.engineTarget(),
                simulation.pressingX(),
                simulation.pressingY(),
                simulation.pressingZ(),
                (float) simulation.vx(),
                (float) simulation.vy(),
                (float) simulation.vz(),
                simulation.onGround());
    }

    boolean isRemoved() {
        return proxy.isRemoved();
    }

    boolean tick() {
        if (proxy.isRemoved()) {
            return false;
        }
        if (!(proxy.level() instanceof ServerLevel level)) {
            return true;
        }
        boolean profiled = profiling;
        long phaseStart = profiled ? System.nanoTime() : 0L;

        ServerPlayer pilot = proxy.getFirstPassenger() instanceof ServerPlayer player
                && owner.equals(player.getUUID()) ? player : null;

        boolean hasControl = pilot != null || (debugTicks > 0 && debugInput != null);
        VehicleInput input;
        if (debugTicks > 0 && debugInput != null) {
            input = debugInput;
            debugTicks--;
        } else if (pilot != null && ticksSinceInput <= INPUT_TIMEOUT_TICKS) {
            input = lastInput;
        } else {
            input = VehicleInput.idle(lastSeq);
        }

        ticksSinceInput++;
        double groundY = sampleTerrainHeight(level);
        simulation.step(input, hasControl, proxy.isInWater(), groundY);
        long entityStart = profiled ? System.nanoTime() : 0L;
        applyToEntity();
        syncInstance();
        dirty = true;
        long telemetryStart = profiled ? System.nanoTime() : 0L;
        tickTelemetryAndHud(pilot);
        if (profiled) {
            long end = System.nanoTime();
            profileTicks++;
            profilePhysicsNanos += entityStart - phaseStart;
            profileEntityNanos += telemetryStart - entityStart;
            profileTelemetryNanos += end - telemetryStart;
        }
        return true;
    }

    /** Enables the dev-only per-phase profiler used by {@link VehicleBenchmark}. */
    public static void setProfiling(boolean enabled) {
        profiling = enabled;
        resetProfile();
    }

    /** Resets accumulated dev-only phase timings. */
    public static void resetProfile() {
        profileTicks = 0L;
        profilePhysicsNanos = 0L;
        profileEntityNanos = 0L;
        profileTelemetryNanos = 0L;
    }

    /** Average microseconds per vehicle-tick for each measured phase. */
    public static String profileSummary() {
        if (profileTicks <= 0L) {
            return "profile=empty";
        }
        double physics = profilePhysicsNanos / (double) profileTicks / 1000.0;
        double entity = profileEntityNanos / (double) profileTicks / 1000.0;
        double telemetry = profileTelemetryNanos / (double) profileTicks / 1000.0;
        return String.format(java.util.Locale.ROOT,
                "profile vehicleTicks=%d physics=%.3f us entityWrite=%.3f us telemetry=%.3f us total=%.3f us",
                profileTicks, physics, entity, telemetry, physics + entity + telemetry);
    }

    private void syncInstance() {
        instance.setPosition(simulation.x(), simulation.y(), simulation.z());
        instance.setRotation(simulation.yaw(), simulation.pitch());
        instance.setFuel(simulation.fuel());
        instance.setHealth(simulation.health());
    }

    private double sampleTerrainHeight(ServerLevel level) {
        int blockX = Mth.floor(simulation.x());
        int blockZ = Mth.floor(simulation.z());
        if (!level.hasChunk(blockX >> 4, blockZ >> 4)) {
            return level.getMinY();
        }
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ);
    }

    private void applyToEntity() {
        proxy.setPos(simulation.x(), simulation.y(), simulation.z());
        EntityProxyAccess access = (EntityProxyAccess) proxy;
        access.flyme$setRot(simulation.yaw(), simulation.pitch());
        access.flyme$setFlightAttitude(simulation.yaw(), simulation.pitch(), simulation.roll());
        proxy.setYHeadRot(simulation.yaw());
        proxy.setDeltaMovement(simulation.vx(), simulation.vy(), simulation.vz());
        proxy.setOnGround(simulation.onGround());
    }

    private void tickTelemetryAndHud(ServerPlayer pilot) {
        if (++telemetryTicker % HUD_INTERVAL != 0) {
            return;
        }
        if (pilot != null && ServerPlayNetworking.canSend(pilot, HudPayload.TYPE)) {
            VehicleState state = simulation.snapshot();
            ServerPlayNetworking.send(pilot, new HudPayload(
                    (float) state.speed(), state.fuel(), state.maxFuel(), state.health(),
                    state.maxHealth(), state.powered()));
        }

        Collection<ServerPlayer> tracking = PlayerLookup.tracking(proxy);
        if (tracking.isEmpty() && pilot == null) {
            return;
        }
        ProxyTelemetryPayload telemetry = buildTelemetryPayload();
        for (ServerPlayer viewer : tracking) {
            if (ServerPlayNetworking.canSend(viewer, ProxyTelemetryPayload.TYPE)) {
                ServerPlayNetworking.send(viewer, telemetry);
            }
        }
        if (pilot != null && !tracking.contains(pilot)
                && ServerPlayNetworking.canSend(pilot, ProxyTelemetryPayload.TYPE)) {
            ServerPlayNetworking.send(pilot, telemetry);
        }
    }
}
