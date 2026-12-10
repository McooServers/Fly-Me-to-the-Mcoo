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
import dev.flymetothemcoo.core.ia.VehicleStat;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;
import dev.flymetothemcoo.core.physics.VehiclePhysicsSolver;
import dev.flymetothemcoo.core.physics.VehiclePhysicsSolverRegistry;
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
    private static final int PERSIST_INTERVAL_TICKS = 20;
    private static final float ALERT_RATIO = 0.2f;
    private static boolean profiling;
    private static long profileTicks;
    private static long profilePhysicsNanos;
    private static long profileEntityNanos;
    private static long profileTelemetryNanos;

    private final Entity proxy;
    private final VehicleInstance instance;
    private final VehicleDefinition definition;
    private final UUID owner;
    private final VehiclePhysicsSolver solver;
    private VehicleInput lastInput = VehicleInput.idle(0);
    private int lastSeq;
    private int ticksSinceInput = INPUT_TIMEOUT_TICKS + 1;
    private int telemetryTicker;
    private int persistTicker;
    private VehicleInput debugInput;
    private int debugTicks;
    private boolean dirty;

    VehicleRuntime(Entity proxy, VehicleInstance instance, VehicleDefinition definition) {
        this.proxy = proxy;
        this.instance = instance;
        this.definition = definition;
        this.owner = instance.owner();
        instance.applyToggleCapabilities(definition);
        this.solver = VehiclePhysicsSolverRegistry.defaults().create(definition, instance);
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

    public void markDirty() {
        dirty = true;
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
        solver.addFuel(amount);
        syncInstance();
        dirty = true;
    }

    void setFuel(float amount) {
        solver.setFuel(amount);
        syncInstance();
        dirty = true;
    }

    void setHealth(float amount) {
        solver.setHealth(amount);
        syncInstance();
        dirty = true;
    }

    void setMaxAltitudeY(double maxAltitudeY) {
        solver.setMaxAltitudeY(maxAltitudeY);
    }

    float enginePower() {
        return solver.enginePower();
    }

    boolean onGround() {
        return solver.onGround();
    }

    double maxAltitudeY() {
        return solver.maxAltitudeY();
    }

    VehicleState snapshot() {
        return solver.snapshot();
    }

    ProxyConfigPayload buildConfigPayload() {
        BoundingBoxDescriptor.UnifiedHitbox hitbox = definition.hitbox();
        SeatCameraConfig cam = definition.seatCamera();
        boolean flightSimulatorSupported = !definition.isGround()
                && definition.flightSimulator().supported();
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
                definition.model().scale(),
                definition.model().lodDistance(),
                cam.eyeHeight(),
                cam.thirdPersonYOffset(),
                cam.thirdPersonPitchOffset(),
                cam.mouseFlightEnabled(),
                cam.mouseFlightSensitivity(),
                cam.mouseFlightDeadzone(),
                definition.type() == VehicleType.AIR,
                instance.instanceId().toString(),
                flightSimulatorSupported,
                instance.toggles().flightSimulator() && flightSimulatorSupported);
    }

    ProxyTelemetryPayload buildTelemetryPayload() {
        return new ProxyTelemetryPayload(
                proxy.getId(),
                solver.yaw(),
                solver.pitch(),
                solver.roll(),
                solver.enginePower(),
                solver.engineTarget(),
                solver.pressingX(),
                solver.pressingY(),
                solver.pressingZ(),
                (float) solver.vx(),
                (float) solver.vy(),
                (float) solver.vz(),
                solver.onGround(),
                solver.afterburnerActive(),
                lowFuelAlert(),
                lowHealthAlert(),
                flightSimulatorActive());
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
        VehiclePhysicsInput physicsInput = new VehiclePhysicsInput(
                input,
                hasControl,
                proxy.isInWater(),
                proxy.isInLava(),
                groundY,
                instance.toggles().afterburner(),
                pilot != null ? pilot.getYHeadRot() : solver.yaw());
        solver.step(physicsInput);
        long entityStart = profiled ? System.nanoTime() : 0L;
        applyToEntity();
        syncInstance();
        accumulateStats(pilot);
        if (++persistTicker >= PERSIST_INTERVAL_TICKS) {
            persistTicker = 0;
            dirty = true;
        }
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

    private void accumulateStats(ServerPlayer pilot) {
        float fuelConsumed = solver.lastTickFuelConsumed();
        if (fuelConsumed > 0f) {
            instance.stats().addFuelConsumed(fuelConsumed);
        }
        if (pilot != null) {
            instance.setLastUsedAt(System.currentTimeMillis());
            double distance = solver.lastTickDistanceMoved();
            if (distance > 0.0) {
                instance.stats().addDistance(distance);
            }
        }
    }

    private void syncInstance() {
        instance.setPosition(solver.x(), solver.y(), solver.z());
        instance.setRotation(solver.yaw(), solver.pitch());
        instance.setFuel(solver.fuel());
        instance.setHealth(solver.health());
    }

    private double sampleTerrainHeight(ServerLevel level) {
        int blockX = Mth.floor(solver.x());
        int blockZ = Mth.floor(solver.z());
        if (!level.hasChunk(blockX >> 4, blockZ >> 4)) {
            return level.getMinY();
        }
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ);
    }

    private void applyToEntity() {
        proxy.setPos(solver.x(), solver.y(), solver.z());
        EntityProxyAccess access = (EntityProxyAccess) proxy;
        access.flyme$setRot(solver.yaw(), solver.pitch());
        access.flyme$setFlightAttitude(solver.yaw(), solver.pitch(), solver.roll());
        proxy.setYHeadRot(solver.yaw());
        proxy.setDeltaMovement(solver.vx(), solver.vy(), solver.vz());
        proxy.setOnGround(solver.onGround());
    }

    private void tickTelemetryAndHud(ServerPlayer pilot) {
        if (++telemetryTicker % HUD_INTERVAL != 0) {
            return;
        }
        if (pilot != null && ServerPlayNetworking.canSend(pilot, HudPayload.TYPE)) {
            VehicleState state = solver.snapshot();
            ServerPlayNetworking.send(pilot, new HudPayload(
                    (float) state.speed(), state.fuel(), state.maxFuel(), state.health(),
                    state.maxHealth(), state.powered(), solver.afterburnerActive(),
                    lowFuelAlert(), lowHealthAlert(), flightSimulatorActive(),
                    solver.engineTarget(), (float) state.y()));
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

    private boolean lowFuelAlert() {
        if (!instance.toggles().lowFuelAlert() || !definition.fuelEnabled()) {
            return false;
        }
        float maxFuel = solver.maxFuel();
        return maxFuel > 0f && solver.fuel() / maxFuel <= ALERT_RATIO;
    }

    private boolean lowHealthAlert() {
        if (!instance.toggles().lowHealthAlert()) {
            return false;
        }
        float maxHealth = solver.maxHealth();
        return maxHealth > 0f && solver.health() / maxHealth <= ALERT_RATIO;
    }

    private boolean flightSimulatorActive() {
        return instance.toggles().flightSimulator()
                && !definition.isGround()
                && definition.flightSimulator().supported();
    }
}