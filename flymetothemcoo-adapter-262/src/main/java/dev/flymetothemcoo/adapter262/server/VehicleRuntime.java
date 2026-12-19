package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ActuatorSync;
import dev.flymetothemcoo.adapter262.VehicleNetworking.HudPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.PilotTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightLimitsPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightParamsPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyGroundTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyGroundConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyModelRenderPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxySoundRevPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.RenderSync;
import dev.flymetothemcoo.adapter262.definition.DefinitionManager;
import dev.flymetothemcoo.adapter262.definition.LoadedPack.PackAssetData;
import dev.flymetothemcoo.api.RotorStatus;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleState;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.actuator.ActuatorFlags;
import dev.flymetothemcoo.core.actuator.DoorConfig;
import dev.flymetothemcoo.core.control.NativeShipProcedureCore;
import dev.flymetothemcoo.core.control.VehicleControlBuffer;
import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.SoundAssetBinding;
import dev.flymetothemcoo.core.ia.VehicleStat;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import dev.flymetothemcoo.core.pack.PackSecurity;
import dev.flymetothemcoo.core.physics.AirPhysicsSolver;
import dev.flymetothemcoo.core.physics.GroundPhysicsConfig;
import dev.flymetothemcoo.core.physics.GroundPhysicsSolver;
import dev.flymetothemcoo.core.physics.GroundImpactRules;
import dev.flymetothemcoo.core.physics.GroundMoveResolver;
import dev.flymetothemcoo.core.physics.GroundScan;
import dev.flymetothemcoo.core.physics.GroundStateSnapshot;
import dev.flymetothemcoo.core.physics.GroundStepResolver;
import dev.flymetothemcoo.core.physics.GroundTerrainSample;
import dev.flymetothemcoo.core.physics.GroundWaterProbe;
import dev.flymetothemcoo.core.physics.SweptBlockCollision;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;
import dev.flymetothemcoo.core.physics.VehiclePhysicsSolver;
import dev.flymetothemcoo.core.physics.VehiclePhysicsSolverRegistry;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.BlockTags;
import dev.flymetothemcoo.core.physics.TireType;
import dev.flymetothemcoo.core.physics.AxleGrip;
import dev.flymetothemcoo.core.physics.TireType.Surface;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VehicleRuntime {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/physics");
    private static final int HUD_INTERVAL = 2;
    private static final int PERSIST_INTERVAL_TICKS = 20;
    private static final int COLLISION_DAMAGE_COOLDOWN_TICKS = 10;
    /** Eight ticks at 20 Hz = 400 ms between accepted horn requests (anti-spam). */
    private static final int HORN_COOLDOWN_TICKS = 8;
    private static final float ALERT_RATIO = 0.2f;
    private static boolean profiling;
    private static long profileTicks;
    private static long profilePhysicsNanos;
    private static long profileEntityNanos;
    private static long profileTelemetryNanos;
    private static long profileCollisionClearNanos;
    private static long profileCollisionOverlapNanos;
    private static long profileCollisionBlockedNanos;
    private static long profileCollisionNoMoveNanos;
    private static long profileCollisionClearCount;
    private static long profileCollisionOverlapCount;
    private static long profileCollisionBlockedCount;
    private static long profileCollisionNoMoveCount;
    private static long profileCollisionBlockedXCount;
    private static long profileCollisionBlockedYCount;
    private static long profileCollisionBlockedZCount;

    private final Entity proxy;
    private final VehicleInstance instance;
    private final VehicleDefinition definition;
    private final UUID owner;
    private final VehiclePhysicsSolver solver;
    private final VehicleControlBuffer controls;
    /** Adapter-owned public snapshot; the pure core buffer must never depend on the API module. */
    dev.flymetothemcoo.api.ShipProgram shipProgram = dev.flymetothemcoo.api.ShipProgram.IDLE;
    private int telemetryTicker;
    private boolean programSent;
    private boolean rotorSent;
    private int persistTicker;
    private VehicleInput debugInput;
    private int debugTicks;
    private int collisionDamageCooldownTicks;
    private int hornCooldownTicks;
    private boolean dirty;
    private final BlockPos.MutableBlockPos terrainScanPos = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos surfaceScanPos = new BlockPos.MutableBlockPos();
    private final GroundScan.SurfaceProbe terrainProbe = this::probeTerrainSurface;
    private final GroundScan.ColumnSurfaceProbe columnProbe = this::probeColumnTop;
    private final SweptBlockCollision.Result collisionResult = new SweptBlockCollision.Result();
    private final GroundStepResolver.Result stepResult = new GroundStepResolver.Result();
    private final GroundMoveResolver.Result groundMoveResult = new GroundMoveResolver.Result();
    private final GroundStepResolver.SupportSurfaceProbe stepSurfaceProbe = this::probeStepSurface;
    private final LevelCollisionQuery collisionQuery = new LevelCollisionQuery();
    private final float[] wheelSampleHeights = new float[4];
    private GroundTerrainSample lastGroundSample;
    private double groundSampleX;
    private double groundSampleY;
    private double groundSampleZ;
    private int groundSampleRecheck;
    private int terrainScanX;
    private int terrainScanZ;
    private ServerLevel terrainScanLevel;
    /** One-chunk cache shared by the four-wheel and step terrain probes (no per-block map lookups). */
    private LevelChunk terrainScanChunk;
    private ServerLevel terrainScanChunkLevel;
    private int terrainScanChunkX = Integer.MIN_VALUE;
    private int terrainScanChunkZ = Integer.MIN_VALUE;
    private ServerLevel collisionLevel;
    /** Y where the current airborne phase started; NaN while grounded or before the first tick. */
    private double groundFallStartY = Double.NaN;
    /** P6-13: reusable rotation/safe-pose context; never allocated on the tick path. */
    private final GroundMoveResolver.Context moveContext = new GroundMoveResolver.Context();
    /** P6-13: last resolved pose that was proven completely free. */
    private double lastSafeX;
    private double lastSafeZ;
    private float lastSafeYaw;
    private boolean hasLastSafePose;
    /** P6-13: reusable water-surface bridge for the ground water-damage probe. */
    private final GroundWaterProbe.WaterSurfaceProbe waterSurfaceProbe = this::sampleWaterSurface;
    private final BlockPos.MutableBlockPos waterSamplePos = new BlockPos.MutableBlockPos();
    private ServerLevel waterSurfaceLevel;

    VehicleRuntime(Entity proxy, VehicleInstance instance, VehicleDefinition definition) {
        this.proxy = proxy;
        this.instance = instance;
        this.definition = definition;
        this.owner = instance.owner();
        this.controls = new VehicleControlBuffer(instance, definition);
        instance.applyToggleCapabilities(definition);
        if (instance.applyActuatorConfiguration(definition.actuators())) {
            dirty = true;
        }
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

    VehicleControlBuffer controls() {
        return controls;
    }

    /** Clears the input buffer and the adapter-owned public program snapshot together. */
    void resetControls() {
        controls.reset();
        shipProgram = dev.flymetothemcoo.api.ShipProgram.IDLE;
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

    /** Ground-only animation/telemetry snapshot; {@code null} for airborne vehicles. */
    GroundStateSnapshot groundState() {
        return solver instanceof GroundPhysicsSolver groundSolver
                ? groundSolver.groundState() : null;
    }

    /**
     * Ground-only physics envelope for the public API 1.3 query bridge
     * ({@link dev.flymetothemcoo.api.GroundVehicleParams}). Sent through its own optional payload
     * so the legacy {@code proxy_config} frame stays byte-stable; {@code null} for AIR vehicles.
     */
    ProxyGroundConfigPayload buildGroundConfigPayload() {
        if (!definition.isGround() || definition.groundPhysics() == null) {
            return null;
        }
        GroundPhysicsConfig ground = definition.groundPhysics();
        return new ProxyGroundConfigPayload(
                proxy.getId(),
                ground.profile().name(),
                ground.maxForwardSpeed(),
                ground.maxReverseSpeed(),
                ground.stepHeight(),
                ground.wheelRadius(),
                ground.wheelbase(),
                ground.trackWidth(),
                definition.collisionSafeSpeed(),
                ground.launchControlEnabled(),
                ground.launchChargeSeconds(),
                ground.launchSpeedRatio(),
                !definition.sound().loopProfile().revKey().isEmpty());
    }

    /** Ground-only 10 Hz telemetry; {@code null} for airborne vehicles. */
    ProxyGroundTelemetryPayload buildGroundTelemetryPayload() {        GroundStateSnapshot state = groundState();
        if (state == null) {
            return null;
        }
        int flags = 0;
        if (state.braking()) {
            flags |= ProxyGroundTelemetryPayload.FLAG_BRAKING;
        }
        if (state.reversing()) {
            flags |= ProxyGroundTelemetryPayload.FLAG_REVERSING;
        }
        if (state.handbraking()) {
            flags |= ProxyGroundTelemetryPayload.FLAG_HANDBRAKING;
        }
        if (state.drifting()) {
            flags |= ProxyGroundTelemetryPayload.FLAG_DRIFTING;
        }
        if (state.onGround()) {
            flags |= ProxyGroundTelemetryPayload.FLAG_ON_GROUND;
        }
        if (state.turnLeft()) {
            flags |= ProxyGroundTelemetryPayload.FLAG_TURN_LEFT;
        }
        if (state.turnRight()) {
            flags |= ProxyGroundTelemetryPayload.FLAG_TURN_RIGHT;
        }
        if (state.hazard()) {
            flags |= ProxyGroundTelemetryPayload.FLAG_HAZARD;
        }
        flags |= ProxyGroundTelemetryPayload.encodeLaunchCharge(state.launchCharge());
        return new ProxyGroundTelemetryPayload(proxy.getId(), state.wheelSpinDeg(),
                state.wheelSteerDeg(), state.steeringWheelNorm(), state.forwardSpeedMps(),
                state.driftAngleDeg(), state.bodyPitchDynDeg(), state.bodyRollDynDeg(),
                state.suspensionFl(), state.suspensionFr(), state.suspensionRl(),
                state.suspensionRr(), flags);
    }

    /**
     * Plays the vanilla goat-horn cue for a validated ground pilot. Returns {@code false} when the
     * vehicle is airborne, the player is not the seated pilot, or the 8-tick cooldown is active.
     * The pack's optional {@code sound.horn} OGG binding is a future client-side extension: the
     * vanilla event is deliberately used here so unmodded nearby players hear it too.
     */
    boolean triggerHorn(ServerPlayer player) {
        if (!canTriggerHorn(definition.isGround(), hornCooldownTicks) || !isRidingPilot(player)) {
            return false;
        }
        if (!(proxy.level() instanceof ServerLevel level)) {
            return false;
        }
        hornCooldownTicks = HORN_COOLDOWN_TICKS;
        level.playSound(null, proxy.getX(), proxy.getY(), proxy.getZ(),
                SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value(), SoundSource.NEUTRAL, 1.0f, 1.0f);
        return true;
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
                instance.toggles().flightSimulator() && flightSimulatorSupported,
                definition.trails(),
                definition.sound().engineSound(),
                definition.sound().engineStartSound(),
                definition.sound().volume(),
                definition.sound().pitch(),
                ActuatorSync.from(definition.actuators(), lightsSha256()),
                RenderSync.from(definition.render()),
                definition.sound().loopProfile(),
                soundAssetSha256());
    }

    /**
     * Per-entity model orientation/animation overrides. Sent separately from
     * {@code ProxyConfigPayload} so the legacy config frame stays byte-stable for older clients.
     */
    ProxyModelRenderPayload buildModelRenderPayload() {
        return new ProxyModelRenderPayload(
                proxy.getId(),
                definition.model().yawOffset(),
                definition.model().originOffset().x(),
                definition.model().originOffset().y(),
                definition.model().originOffset().z(),
                definition.model().animationName(),
                definition.model().animationSpeed());
    }

    /**
     * Ground rev-throttle declaration. Sent through its own payload so the strict
     * {@code proxy_config} frame stays byte-identical for older clients; an empty key tells the
     * client that Space is a normal, silent throttle.
     */
    ProxySoundRevPayload buildSoundRevPayload() {
        var profile = definition.sound().loopProfile();
        return new ProxySoundRevPayload(proxy.getId(), profile.revKey(), profile.revVolume(),
                profile.revCooldownTicks());
    }

    /**
     * Read-only physics parameters for the public {@code FlyMeApi} query bridge. Kept out of
     * {@code ProxyConfigPayload} on purpose so existing v4 clients that decode that frame exactly
     * do not see trailing bytes.
     */
    ProxyFlightParamsPayload buildFlightParamsPayload() {
        VehicleProperties properties = definition.iaProperties();
        return new ProxyFlightParamsPayload(
                proxy.getId(),
                definition.flightProfile(),
                properties.get(VehicleStat.ENGINE_SPEED),
                properties.get(VehicleStat.YAW_SPEED),
                properties.get(VehicleStat.PITCH_SPEED),
                properties.get(VehicleStat.LIFT),
                properties.get(VehicleStat.GLIDE_FACTOR),
                properties.get(VehicleStat.ROLL_FACTOR),
                properties.get(VehicleStat.MASS));
    }

    ProxyFlightLimitsPayload buildFlightLimitsPayload() {
        return flightLimits(proxy.getId(), instance.instanceId(), definition);
    }

    static ProxyFlightLimitsPayload flightLimits(int entityId, UUID instanceId, VehicleDefinition def) {
        VehicleProperties properties = def.iaProperties();
        String profile = def.flightProfile();
        boolean air = def.type() == VehicleType.AIR;
        float taxiSpeed = properties.get(VehicleStat.GROUND_TAXI_SPEED);
        return new ProxyFlightLimitsPayload(entityId, instanceId,
                air && VehicleDefinition.FLIGHT_PROFILE_AIRPLANE.equals(profile)
                        ? properties.get(VehicleStat.STALL_SPEED) : Float.NaN,
                air ? (float) AirPhysicsSolver.MAX_AIR_SPEED_MPS : Float.NaN,
                air ? def.maxAltitudeY() : Double.NaN,
                air ? AirPhysicsSolver.simplePitchLimit(profile, properties) : Float.NaN,
                air ? AirPhysicsSolver.simpleRollLimit(profile, properties) : Float.NaN,
                def.collisionSafeSpeed(), air && taxiSpeed >= 0f ? taxiSpeed : Float.NaN);
    }

    private String lightsSha256() {
        for (PackAssetData asset : DefinitionManager.allAssets()) {
            if (asset.ref().definitionId().equals(definition.id())
                    && PackAssetRef.KIND_LIGHTS.equals(asset.ref().kind())) {
                return asset.ref().sha256();
            }
        }
        return "";
    }

    private Map<String, String> soundAssetSha256() {
        Map<String, String> byLeaf = new HashMap<>();
        for (PackAssetData asset : DefinitionManager.allAssets()) {
            if (asset.ref().definitionId().equals(definition.id())
                    && PackAssetRef.KIND_SOUND.equals(asset.ref().kind())) {
                byLeaf.put(asset.ref().fileName(), asset.ref().sha256());
            }
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (SoundAssetBinding binding : definition.sound().assets()) {
            String sha = byLeaf.get(PackSecurity.sanitizeFileName(binding.file()));
            if (sha != null) {
                result.put(binding.key(), sha);
            }
        }
        for (DoorConfig door : definition.actuators().doors()) {
            putDirectDoorSound(result, byLeaf, door.openSound());
            putDirectDoorSound(result, byLeaf, door.closeSound());
        }
        return result;
    }

    private static void putDirectDoorSound(Map<String, String> result,
                                           Map<String, String> byLeaf, String key) {
        if (key == null || key.isBlank() || !key.startsWith("sounds/") || !key.endsWith(".ogg")) {
            return;
        }
        String sha = byLeaf.get(PackSecurity.sanitizeFileName(key));
        if (sha != null) {
            result.put(key, sha);
        }
    }

    int actuatorFlags() {
        return instance.actuatorFlags();
    }

    boolean isRidingPilot(ServerPlayer player) {
        return player != null && player.getVehicle() == proxy && proxy.getFirstPassenger() == player
                && player.level() == proxy.level() && !proxy.isRemoved() && player.isAlive();
    }

    DoorConfig door(int index) {
        return definition.actuators().door(index);
    }

    boolean isDoorOpen(int index) {
        return instance.isDoorOpen(index);
    }

    boolean setDoorOpen(int index, boolean open) {
        if (index < 0 || index >= definition.actuators().doorCount()) {
            return false;
        }
        if (instance.isDoorOpen(index) == open) {
            return false;
        }
        instance.setDoorOpen(index, open);
        dirty = true;
        return true;
    }

    boolean toggleDoor(int index) {
        return setDoorOpen(index, !instance.isDoorOpen(index));
    }

    int closeAllDoors() {
        int before = instance.actuatorFlags();
        instance.closeAllDoors();
        if (instance.actuatorFlags() != before) {
            dirty = true;
            return before & ActuatorFlags.DOOR_MASK;
        }
        return 0;
    }

    boolean lightsOn() {
        return instance.lightsOn();
    }

    boolean setLightsOn(boolean on) {
        if (!definition.actuators().lights().enabled() || instance.lightsOn() == on) {
            return false;
        }
        instance.setLightsOn(on);
        dirty = true;
        return true;
    }

    boolean toggleLights() {
        return setLightsOn(!instance.lightsOn());
    }

    boolean gearDeployed() {
        return instance.gearDeployed();
    }

    boolean setGearDeployed(boolean deployed) {
        if (!definition.actuators().landingGear().enabled()
                || instance.gearDeployed() == deployed) {
            return false;
        }
        instance.setGearDeployed(deployed);
        dirty = true;
        return true;
    }

    boolean toggleGear() {
        return setGearDeployed(!instance.gearDeployed());
    }

    /** Closes every door whose pack config requested it when the owner mounts. */
    int autoCloseDoorsOnMount() {
        int changed = 0;
        for (int i = 0; i < definition.actuators().doorCount(); i++) {
            DoorConfig door = definition.actuators().door(i);
            if (door.autoCloseOnMount() && instance.isDoorOpen(i)) {
                instance.setDoorOpen(i, false);
                changed++;
            }
        }
        if (changed > 0) {
            dirty = true;
        }
        return changed;
    }

    /** Closes every door whose pack config requested it on the engine-off -> running edge. */
    int autoCloseDoorsOnEngineStart() {
        int changed = 0;
        for (int i = 0; i < definition.actuators().doorCount(); i++) {
            DoorConfig door = definition.actuators().door(i);
            if (door.autoCloseOnEngineStart() && instance.isDoorOpen(i)) {
                instance.setDoorOpen(i, false);
                changed++;
            }
        }
        if (changed > 0) {
            dirty = true;
        }
        return changed;
    }

    ProxyTelemetryPayload buildTelemetryPayload() {
        // Authoritative tick stamp: the client replays poses on this timeline so OS/TCP arrival
        // jitter cannot turn 10 Hz samples into a stop/sprint beat.
        int serverTick = proxy.level().getServer() != null
                ? proxy.level().getServer().getTickCount() : proxy.tickCount;
        return new ProxyTelemetryPayload(
                proxy.getId(),
                serverTick,
                solver.x(),
                solver.y(),
                solver.z(),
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
                flightSimulatorActive(),
                instance.actuatorFlags());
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
                && owner.equals(player.getUUID()) && isRidingPilot(player) ? player : null;

        boolean hasControl = pilot != null || (debugTicks > 0 && debugInput != null);
        VehicleInput input = controls.next(pilot == null ? 0 : PackSyncManager.sessionFeatures(owner));
        if (controls.consumeNeutralized()) {
            shipProgram = dev.flymetothemcoo.api.ShipProgram.IDLE;
        }
        if (debugTicks > 0 && debugInput != null) {
            input = debugInput;
            debugTicks--;
        }

        double groundY = sampleTerrainHeight(level);
        boolean suppressAfterburner = false;
        if (VehicleDefinition.FLIGHT_PROFILE_SPACESHIP.equals(definition.flightProfile())) {
            if (!input.bodyAxes()) {
                // Normal spaceship (legacy control or the native spaceship-axes channel): the
                // server-side state machine owns the program and the takeoff/landing gating.
                double supportY = sampleGroundSupportHeight(level);
                double agl = Double.isFinite(supportY) ? solver.y() - supportY : Double.NaN;
                NativeShipProcedure.Result procedure = NativeShipProcedure.apply(
                        controls.nativeShipMode(), controls.shipProcedureTicks(), input,
                        hasControl, solver.isPowered(),
                        instance.state() == InstanceState.ACTIVE_DISABLED,
                        solver.onGround(), agl);
                input = procedure.input();
                shipProgram = procedure.program();
                controls.setShipProcedureTicks(procedure.ticks());
                controls.setNativeShipMode(procedure.mode());
                suppressAfterburner = procedure.suppressAfterburner();
            } else {
                // Aerobatic body-axis flight: the provider's ShipProgram owns the channel. Clear the
                // native counters so switching back to normal control restarts cleanly with no
                // stale ticks leaking into a takeoff or landing confirmation.
                controls.setShipProcedureTicks(0);
                controls.setNativeShipMode(NativeShipProcedureCore.Mode.NONE);
            }
        }
        GroundTerrainSample groundSample = definition.isGround()
                ? sampleGroundTerrain(level, groundY, hasControl) : null;
        boolean afterburner = !suppressAfterburner && (instance.toggles().afterburner()
                || (pilot != null && controls.shipBoost() && !solver.onGround()));
        VehiclePhysicsInput physicsInput = new VehiclePhysicsInput(
                input,
                hasControl,
                proxy.isInWater(),
                proxy.isInLava(),
                groundY,
                afterburner,
                pilot != null ? pilot.getYHeadRot() : solver.yaw(),
                groundSample, pilot != null && VehicleRuntimeRegistry.wheelSteering(owner),
                pilot != null && controls.drift(), controls.pressure());
        double previousX = solver.x();
        double previousY = solver.y();
        double previousZ = solver.z();
        float previousYaw = solver.yaw();
        double previousVy = solver.vy();
        boolean wasOnGround = solver.onGround();
        boolean engineWasOff = solver.enginePower() < 0.05f;
        solver.step(physicsInput);
        if (engineWasOff && solver.enginePower() >= 0.05f) {
            autoCloseDoorsOnEngineStart();
        }
        double fallHeight = updateGroundFallHeight(previousY, wasOnGround);
        resolveBlockCollision(level, previousX, previousY, previousZ, previousYaw, previousVy,
                wasOnGround, fallHeight);
        if (solver instanceof AirPhysicsSolver air) {
            if (pilot != null) {
                int cut = air.consumeShipThrottleCut();
                if (cut != 0 && ServerPlayNetworking.canSend(pilot, VehicleNetworking.ShipThrottleCut.TYPE)) {
                    ServerPlayNetworking.send(pilot,
                            new VehicleNetworking.ShipThrottleCut(instance.instanceId(), cut > 0));
                }
            } else {
                // No controllable pilot means nobody can receive the cut. Drop any residual wall
                // impact latch so the next rider does not start with a stale throttle cut.
                air.clearShipDriveCut();
            }
        }
        // P6-13: probe only after the collision clamp has produced the real authoritative pose.
        // A high-speed hit against a bank/parapet can project the raw solver position into the
        // water column behind the wall; testing before the clamp would flood a vehicle that never
        // actually reached the water. Air vehicles keep their original buoyancy behaviour.
        if (definition.isGround() && solver.health() > 0f && groundVehicleSubmerged(level)) {
            applyWaterDamage(level, pilot);
        }
        if (collisionDamageCooldownTicks > 0) {
            collisionDamageCooldownTicks--;
        }
        if (hornCooldownTicks > 0) {
            hornCooldownTicks--;
        }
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

    /**
     * Samples the top of the <em>real solid support</em> below the ship for the landing gate,
     * returning {@link Double#NaN} when the column holds nothing solid beneath the vehicle.
     *
     * <p>{@link #sampleTerrainHeight(ServerLevel)} (still used for physics contact) clamps an empty
     * column to {@code level.getMinY()} so normal flight always has a floor. The landing procedure
     * must not treat that sentinel as ground: over the End void it would look like the ship is ten
     * blocks above "terrain" and trigger a bogus landing confirmation. This variant returns NaN so
     * the state machine can refuse to start a descent with no support, while a real surface within
     * ten blocks above ground still reports its true height.</p>
     */
    private double sampleGroundSupportHeight(ServerLevel level) {
        int blockX = Mth.floor(solver.x());
        int blockZ = Mth.floor(solver.z());
        LevelChunk chunk = level.getChunkSource().getChunkNow(blockX >> 4, blockZ >> 4);
        if (chunk == null) {
            return Double.NaN;
        }
        int columnTop = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                blockX & 15, blockZ & 15) + 1;
        terrainScanX = blockX;
        terrainScanZ = blockZ;
        terrainScanLevel = level;
        double top = GroundScan.findExactSupportTop(solver.y(), level.getMinY(), columnTop,
                terrainProbe, GroundScan.OVERHEAD_MARGIN);
        // findExactSupportTop falls back to level.getMinY() when nothing solid supports the ship.
        return top <= level.getMinY() ? Double.NaN : top;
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
        profileCollisionClearNanos = 0L;
        profileCollisionOverlapNanos = 0L;
        profileCollisionBlockedNanos = 0L;
        profileCollisionNoMoveNanos = 0L;
        profileCollisionClearCount = 0L;
        profileCollisionOverlapCount = 0L;
        profileCollisionBlockedCount = 0L;
        profileCollisionNoMoveCount = 0L;
        profileCollisionBlockedXCount = 0L;
        profileCollisionBlockedYCount = 0L;
        profileCollisionBlockedZCount = 0L;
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
                "profile vehicleTicks=%d physics=%.3f us entityWrite=%.3f us telemetry=%.3f us "
                        + "total=%.3f us | collision clear=%.3f us(n=%d) overlap=%.3f us(n=%d) "
                        + "blocked=%.3f us(n=%d) noMove=%.3f us(n=%d) blockedAxes x=%d y=%d z=%d",
                profileTicks, physics, entity, telemetry, physics + entity + telemetry,
                averageMicros(profileCollisionClearNanos, profileCollisionClearCount),
                profileCollisionClearCount,
                averageMicros(profileCollisionOverlapNanos, profileCollisionOverlapCount),
                profileCollisionOverlapCount,
                averageMicros(profileCollisionBlockedNanos, profileCollisionBlockedCount),
                profileCollisionBlockedCount,
                averageMicros(profileCollisionNoMoveNanos, profileCollisionNoMoveCount),
                profileCollisionNoMoveCount,
                profileCollisionBlockedXCount, profileCollisionBlockedYCount,
                profileCollisionBlockedZCount);
    }

    private static double averageMicros(long nanos, long count) {
        return count <= 0L ? 0.0 : nanos / (double) count / 1000.0;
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
        // One chunk-table lookup replaces the previous hasChunk + getHeight pair. getChunkNow
        // never forces generation, so an unloaded column still falls back to minY immediately.
        LevelChunk chunk = level.getChunkSource().getChunkNow(blockX >> 4, blockZ >> 4);
        if (chunk == null) {
            return level.getMinY();
        }
        // Level#getHeight adds +1 to LevelChunk#getHeight (first air Y above the highest blocking
        // block). GroundScan expects the Level#getHeight convention, so restore +1 here.
        int columnTop = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                blockX & 15, blockZ & 15) + 1;
        // Roofs, bridges and cave ceilings above the vehicle must never be treated as ground.
        // The heightmap fast path keeps the common open-sky case O(1); only a column with
        // overhead blocks pays for the exact downward scan.
        terrainScanX = blockX;
        terrainScanZ = blockZ;
        terrainScanLevel = level;
        return GroundScan.findExactSupportTop(solver.y(), level.getMinY(), columnTop, terrainProbe,
                GroundScan.OVERHEAD_MARGIN);
    }

    /**
     * Samples the ground contact state for a {@code GROUND} vehicle.
     *
     * <p>Dormant fast path: an unmanned, stationary vehicle that was already steady on the ground
     * reuses the previous sample and only rechecks once every 20 ticks. Four-wheel sampling is
     * skipped for vehicles more than 96 blocks from every player and replaced by a single center
     * sample, keeping the tick cost negligible for parked/remote vehicles.</p>
     */
    private GroundTerrainSample sampleGroundTerrain(ServerLevel level, double groundY,
                                                    boolean hasControl) {
        GroundPhysicsConfig config = definition.groundPhysics();
        boolean inWater = proxy.isInWater();
        if (config == null) {
            return GroundTerrainSample.singlePoint(
                    GroundTerrainSample.DEFAULT_SURFACE_FRICTION, groundY, inWater);
        }
        boolean stationary = Math.abs(solver.vx()) < 1.0E-4 && Math.abs(solver.vz()) < 1.0E-4
                && Math.abs(solver.vy()) < 1.0E-4;
        double movedSq = square(solver.x() - groundSampleX) + square(solver.y() - groundSampleY)
                + square(solver.z() - groundSampleZ);
        if (!hasControl && solver.onGround() && stationary && movedSq < 1.0E-6
                && lastGroundSample != null) {
            groundSampleRecheck++;
            if (groundSampleRecheck < 20) {
                return lastGroundSample;
            }
        } else {
            groundSampleRecheck = 0;
        }
        float friction = sampleSurfaceFriction(level);
        GroundTerrainSample sample;
        if (level.getNearestPlayer(proxy, 96.0) == null) {
            sample = GroundTerrainSample.singlePoint(friction, groundY, inWater);
        } else {
            sample = sampleFourWheelTerrain(level, config, friction, inWater, hasControl);
        }
        lastGroundSample = sample;
        groundSampleX = solver.x();
        groundSampleY = solver.y();
        groundSampleZ = solver.z();
        groundSampleRecheck = 0;
        return sample;
    }

    private GroundTerrainSample sampleFourWheelTerrain(ServerLevel level, GroundPhysicsConfig config,
                                                       float friction, boolean inWater,
                                                       boolean hasControl) {
        double yawRadians = Math.toRadians(solver.yaw());
        double cos = Math.cos(yawRadians);
        double sin = Math.sin(yawRadians);
        List<GroundPhysicsConfig.WheelPosition> wheels = config.wheelPositions();
        // P6-11 batch 16: a wheel may only sample a support it can actually climb. The old +0.6
        // let a 0.5-step car sample a full-block wall top as its front-wheel ground and pitch the
        // nose through it; +0.05 keeps 0.5 slabs (0.5 <= 0.55) and OFFROAD full blocks (1.0 <=
        // 1.05) climbable while 1.0 walls are invisible to a STREET wheel and every curb to a RACE.
        double maxRise = config.stepHeight() + 0.05;
        float front = 0, rear = 0;
        // Per-tick tire block lookups are only meaningful while drifting, while an explicit tire
        // preset is being driven, or while an unmanned vehicle is still coasting. A parked
        // unmanned vehicle (DEFAULT or explicit preset) skips them; the 4 wheel-support heights
        // are still sampled below for pose/step handling.
        double horizontalSpeed = Math.sqrt(solver.vx() * solver.vx() + solver.vz() * solver.vz());
        boolean sampleTires = controls.drift() || (config.tireType() != TireType.DEFAULT
                && (hasControl || horizontalSpeed > 0.05));
        float rain = controls.drift() && level.isRaining() ? level.getRainLevel(1f) : 0f;
        for (int index = 0; index < 4; index++) {
            GroundPhysicsConfig.WheelPosition wheel = wheels.get(index);
            double worldX = solver.x() + wheel.x() * cos - wheel.z() * sin;
            double worldZ = solver.z() + wheel.x() * sin + wheel.z() * cos;
            wheelSampleHeights[index] = sampleColumnTop(level, worldX, worldZ, maxRise);
            if (sampleTires) {
                float height = wheelSampleHeights[index];
                float grip = .1f;
                if (height > level.getMinY() && height >= solver.y() - config.suspensionTravel() - .1) {
                    var block = level.getBlockState(terrainScanPos.set(Mth.floor(worldX), Mth.floor(height - .001), Mth.floor(worldZ)));
                    grip = roadGrip(block, config.tireType());
                    if (rain > 0 && level.isRainingAt(terrainScanPos.set(Mth.floor(worldX),
                            Mth.floor(height - .001) + 1, Mth.floor(worldZ)))) {
                        grip = AxleGrip.wetGrip(grip, rain);
                    }
                }
                if (index < 2) front += grip * .5f;
                else rear += grip * .5f;
            }
        }
        if (sampleTires) return new GroundTerrainSample(friction, true, wheelSampleHeights[0],
                wheelSampleHeights[1], wheelSampleHeights[2], wheelSampleHeights[3], inWater, front, rear);
        return GroundTerrainSample.fourWheel(friction, wheelSampleHeights[0],
                wheelSampleHeights[1], wheelSampleHeights[2], wheelSampleHeights[3], inWater);
    }

    static float roadGrip(BlockState state, TireType tire) {
        if (state.is(Blocks.BLUE_ICE)) return tire.grip(Surface.BLUE_ICE);
        if (state.is(BlockTags.ICE)) return tire.grip(Surface.ICE);
        if (state.is(BlockTags.SNOW)) return tire.grip(Surface.SNOW);
        if (state.is(BlockTags.MUD)) return tire.grip(Surface.MUD);
        if (state.is(BlockTags.SAND)) return tire.grip(Surface.SAND);
        if (state.is(Blocks.GRAVEL) || state.is(BlockTags.CONCRETE_POWDERS)) return tire.grip(Surface.GRAVEL);
        if (state.is(Blocks.GRASS_BLOCK) || state.is(BlockTags.DIRT) || state.is(Blocks.DIRT_PATH)) return tire.grip(Surface.DIRT);
        return tire.grip(Surface.HARD) * GroundTerrainSample.defaultGrip(state.getBlock().getFriction());
    }

    private float sampleColumnTop(ServerLevel level, double worldX, double worldZ, double maxRise) {
        int blockX = Mth.floor(worldX);
        int blockZ = Mth.floor(worldZ);
        LevelChunk chunk = level.getChunkSource().getChunkNow(blockX >> 4, blockZ >> 4);
        if (chunk == null) {
            return (float) level.getMinY();
        }
        // Level#getHeight = LevelChunk#getHeight + 1 (first air Y); GroundScan expects that unit.
        int columnTop = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                blockX & 15, blockZ & 15) + 1;
        terrainScanX = blockX;
        terrainScanZ = blockZ;
        terrainScanLevel = level;
        terrainScanChunk = chunk;
        terrainScanChunkLevel = level;
        terrainScanChunkX = blockX >> 4;
        terrainScanChunkZ = blockZ >> 4;
        return (float) GroundScan.findExactSupportTop(solver.y(), level.getMinY(), columnTop,
                terrainProbe, maxRise);
    }

    private float sampleSurfaceFriction(ServerLevel level) {
        int blockX = Mth.floor(solver.x());
        int blockZ = Mth.floor(solver.z());
        int blockY = Mth.floor(solver.y() - 0.05);
        BlockState state = terrainStateAt(level, blockX, blockY, blockZ);
        float friction = state.getBlock().getFriction();
        return Float.isFinite(friction) ? friction : GroundTerrainSample.DEFAULT_SURFACE_FRICTION;
    }

    /** Reusable probe: no per-tick lambda allocation for the step support lookup. */
    private double probeStepSurface(double minX, double maxX, double minZ, double maxZ,
                                    double minY, double maxY) {
        if (collisionLevel == null) {
            return Double.NaN;
        }
        int minBlockX = SweptBlockCollision.blockMin(minX);
        int maxBlockX = SweptBlockCollision.blockMax(maxX);
        int minBlockZ = SweptBlockCollision.blockMin(minZ);
        int maxBlockZ = SweptBlockCollision.blockMax(maxZ);
        int startY = (int) Math.floor(maxY);
        int endY = Math.max((int) Math.floor(minY), startY - 8);
        // P6-14: delegates to the pure-core exposed-surface scan. Each column stops at its first
        // solid block, so a 2-block wall's buried lower top (1.0) can never be reported as a step,
        // while a truly exposed 1.0 step (or a real 1.0 -> 2.0 ladder) still is.
        return GroundScan.highestExposedSupportTop(minBlockX, maxBlockX, minBlockZ, maxBlockZ,
                startY, endY, minY, maxY, columnProbe);
    }

    private double probeColumnTop(int blockX, int blockY, int blockZ) {
        BlockState state = terrainStateAt(collisionLevel, blockX, blockY, blockZ);
        if (state.isAir()) {
            return Double.NaN;
        }
        terrainScanPos.set(blockX, blockY, blockZ);
        VoxelShape shape = state.getCollisionShape(collisionLevel, terrainScanPos);
        if (shape.isEmpty()) {
            return Double.NaN;
        }
        return blockY + shape.max(Direction.Axis.Y);
    }

    private static double square(double value) {
        return value * value;
    }

    /**
     * Tracks the true height of the current ground fall (issue 5a). The solver's per-tick
     * displacement is only the last 1.2 blocks of a long fall, so the landing rule needs the
     * height at which the support surface was left. Grounded ticks continuously re-anchor it; an
     * airborne vehicle keeps the anchor until the next support contact.
     */
    private double updateGroundFallHeight(double previousY, boolean wasOnGround) {
        if (!definition.isGround()) {
            groundFallStartY = Double.NaN;
            return Double.NaN;
        }
        if (solver.onGround()) {
            double fallHeight = !wasOnGround && Double.isFinite(groundFallStartY)
                    ? Math.max(0.0, groundFallStartY - solver.y()) : 0.0;
            groundFallStartY = solver.y();
            return fallHeight;
        }
        if (wasOnGround || !Double.isFinite(groundFallStartY)) {
            groundFallStartY = previousY;
        }
        return Double.NaN;
    }

    /** Reusable probe: no per-tick lambda allocation for the overhead-block scan. */
    private double probeTerrainSurface(int blockY) {
        BlockState state = terrainStateAt(terrainScanLevel, terrainScanX, blockY, terrainScanZ);
        if (state.isAir()) {
            return Double.NaN;
        }
        terrainScanPos.set(terrainScanX, blockY, terrainScanZ);
        var shape = state.getCollisionShape(terrainScanLevel, terrainScanPos);
        if (shape.isEmpty()) {
            return Double.NaN;
        }
        return blockY + shape.max(Direction.Axis.Y);
    }

    /**
     * Direct palette lookup for the terrain probes. {@code Level#getBlockState} resolves the
     * chunk map, section and local coordinates on every block read; the wheel sampler and the
     * step-support scan hammer the same few columns, so caching the last chunk removes that
     * repeated overhead. A missing chunk falls back to the vanilla lookup to preserve forced
     * loading semantics.
     */
    private BlockState terrainStateAt(ServerLevel level, int blockX, int blockY, int blockZ) {
        int chunkX = blockX >> 4;
        int chunkZ = blockZ >> 4;
        if (level != terrainScanChunkLevel || chunkX != terrainScanChunkX
                || chunkZ != terrainScanChunkZ) {
            terrainScanChunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
            terrainScanChunkLevel = level;
            terrainScanChunkX = chunkX;
            terrainScanChunkZ = chunkZ;
        }
        LevelChunk chunk = terrainScanChunk;
        if (chunk == null) {
            return level.getBlockState(terrainScanPos.set(blockX, blockY, blockZ));
        }
        if (blockY < level.getMinY() || blockY >= level.getMaxY()) {
            return Blocks.AIR.defaultBlockState();
        }
        LevelChunkSection[] sections = chunk.getSections();
        int sectionIndex = chunk.getSectionIndex(blockY);
        if (sectionIndex < 0 || sectionIndex >= sections.length) {
            return Blocks.AIR.defaultBlockState();
        }
        LevelChunkSection section = sections[sectionIndex];
        return section == null ? Blocks.AIR.defaultBlockState()
                : section.getBlockState(blockX & 15, blockY & 15, blockZ & 15);
    }

    /**
     * Per-axis block collision clamp for the authoritative kinematics.
     *
     * <p>The body box is lifted 0.15 above the feet and deflated by 0.05 so flat-ground taxiing
     * never produces false wall hits. Each axis is tested separately against the real level
     * collision shape, so a vehicle slides along walls and ceilings instead of clipping through a
     * mountain or getting permanently stuck.</p>
     *
     * <p>Stage 0 skips the vanilla block scan entirely when every covered chunk section is air or
     * every covered column is more than two blocks below the swept body. Stage 1 first lets an
     * already-overlapping body slide out (the normal grounded state), then probes the swept union
     * once; the exact per-axis probes only run when that union really intersects a block. A clear
     * sweep still falls through to the {@code verticalSlamMps} damage path.</p>
     */
    private void resolveBlockCollision(ServerLevel level, double previousX, double previousY,
                                       double previousZ, float previousYaw, double previousVy,
                                       boolean wasOnGround, double fallHeight) {
        double nextX = solver.x();
        double nextY = solver.y();
        double nextZ = solver.z();
        BoundingBoxDescriptor.UnifiedHitbox hitbox = definition.hitbox();
        float width = Math.max(0.1f, hitbox.width());
        float height = Math.max(0.1f, hitbox.height());
        collisionLevel = level;
        if (definition.isGround() && definition.groundPhysics() != null) {
            resolveGroundMove(level, previousX, previousY, previousZ, previousYaw, previousVy,
                    wasOnGround, fallHeight, nextX, nextY, nextZ, width, height);
            return;
        }
        long collisionStart = profiling ? System.nanoTime() : 0L;
        SweptBlockCollision.resolve(collisionQuery, collisionQuery,
                previousX, previousY, previousZ, nextX, nextY, nextZ,
                width, height, solver.onGround(), collisionResult);
        if (profiling) {
            long collisionNanos = System.nanoTime() - collisionStart;
            switch (collisionResult.outcome) {
                case SweptBlockCollision.OUTCOME_CLEAR -> {
                    profileCollisionClearNanos += collisionNanos;
                    profileCollisionClearCount++;
                }
                case SweptBlockCollision.OUTCOME_OVERLAPPING -> {
                    profileCollisionOverlapNanos += collisionNanos;
                    profileCollisionOverlapCount++;
                }
                case SweptBlockCollision.OUTCOME_BLOCKED -> {
                    profileCollisionBlockedNanos += collisionNanos;
                    profileCollisionBlockedCount++;
                    if (collisionResult.blockedX) {
                        profileCollisionBlockedXCount++;
                    }
                    if (collisionResult.blockedY) {
                        profileCollisionBlockedYCount++;
                    }
                    if (collisionResult.blockedZ) {
                        profileCollisionBlockedZCount++;
                    }
                }
                default -> {
                    profileCollisionNoMoveNanos += collisionNanos;
                    profileCollisionNoMoveCount++;
                }
            }
        }
        boolean horizontalMove = Math.abs(nextX - previousX) + Math.abs(nextZ - previousZ) > 1.0E-7;
        boolean steppedObstacle = collisionResult.outcome == SweptBlockCollision.OUTCOME_BLOCKED
                && (collisionResult.blockedX || collisionResult.blockedZ);
        // Issue 5b: a vehicle standing on a 0.5 step starts the tick already overlapping the
        // adjacent full block's side (body bottom = 0.65 < block top 1.0). The swept resolver
        // correctly reports OVERLAPPING and never reaches the step resolver, so the 0.5→1.0 rung
        // was impossible. Vanilla Entity#move offers the step-up on the same collision; do the
        // same here. A too-tall wall still fails GroundStepResolver's raised clearance check.
        boolean overlapStep = collisionResult.outcome == SweptBlockCollision.OUTCOME_OVERLAPPING
                && horizontalMove;
        if ((steppedObstacle || overlapStep)
                && definition.isGround()
                && definition.groundPhysics() != null
                && definition.groundPhysics().stepHeight() > 0f
                && (solver.onGround() || wasOnGround)) {
            GroundStepResolver.resolve(collisionQuery, stepSurfaceProbe,
                    previousX, nextY, previousZ, nextX, nextZ, width, height,
                    definition.groundPhysics().stepHeight(),
                    definition.groundPhysics().climbSpeed(), stepResult);
            if (stepResult.allowed) {
                if (solver instanceof GroundPhysicsSolver groundSolver) {
                    // Vanilla-style authoritative snap: leaving the obstacle's side box in the
                    // same tick avoids the next tick's overlap escape pushing the vehicle back
                    // before a 1.0-block climb can finish. Client Y interpolation stays smooth.
                    groundSolver.snapToStepTop(stepResult.stepTopY);
                }
                solver.resolveCollision(stepResult.nextX, stepResult.stepTopY, stepResult.nextZ,
                        1.0, 1.0, 1.0, true);
                return;
            }
        }
        if (collisionResult.outcome == SweptBlockCollision.OUTCOME_NO_MOVE
                || collisionResult.outcome == SweptBlockCollision.OUTCOME_OVERLAPPING) {
            return;
        }
        boolean blocked = collisionResult.outcome == SweptBlockCollision.OUTCOME_BLOCKED;
        double verticalSlamMps = SweptBlockCollision.verticalSlamMps(
                wasOnGround, solver.onGround(), previousVy);
        if (definition.isGround() && definition.groundPhysics() != null) {
            // A curb, half slab or short ledge landing must never hurt (issue 5a). Real cliffs
            // keep their terminal slam, and horizontal wall impacts still use the pack's
            // collision_safe_speed.
            verticalSlamMps = GroundImpactRules.verticalSlamForDamage(true,
                    definition.groundPhysics().stepHeight(), fallHeight, verticalSlamMps);
        }
        double impactSpeedMps = SweptBlockCollision.impactSpeedMps(
                blocked, collisionResult.blockedSpeedMps, verticalSlamMps);
        if (!blocked && impactSpeedMps <= definition.collisionSafeSpeed()) {
            return;
        }
        if (blocked) {
            solver.resolveCollision(collisionResult.resolvedX, collisionResult.resolvedY,
                    collisionResult.resolvedZ,
                    collisionResult.blockedX ? 0.0 : 1.0,
                    collisionResult.blockedY ? 0.0 : 1.0,
                    collisionResult.blockedZ ? 0.0 : 1.0,
                    collisionResult.grounded);
        }
        if (impactSpeedMps <= definition.collisionSafeSpeed()
                || collisionDamageCooldownTicks > 0) {
            return;
        }
        applyImpactDamage(level, impactSpeedMps, height);
    }

    /**
     * Issue 2 (P6-6 batch 12): ground vehicles resolve their tick through
     * {@link GroundMoveResolver} instead of one whole-tick swept box.
     *
     * <p>At 28 m/s a tick covers 1.4 blocks, so one-block half slabs and short ledges were
     * skipped by the single sweep: the target landed behind the slab, the step probe saw flat
     * ground, the vehicle was clamped back and the whole velocity was charged as a wall impact.
     * Sub-stepping (<= 0.35 blocks per step) lets every climbable rung snap the feet onto its
     * top while keeping the full horizontal velocity, and only a genuinely unclimbable wall
     * reaches the impact rules.</p>
     */
    private void resolveGroundMove(ServerLevel level, double previousX, double previousY,
                                   double previousZ, float previousYaw, double previousVy,
                                   boolean wasOnGround, double fallHeight, double nextX,
                                   double nextY, double nextZ, float width, float height) {
        GroundPhysicsConfig config = definition.groundPhysics();
        moveContext.set(previousYaw, lastSafeX, lastSafeZ, lastSafeYaw, hasLastSafePose);
        GroundMoveResolver.resolve(collisionQuery, collisionQuery, stepSurfaceProbe,
                previousX, previousY, previousZ, nextX, nextY, nextZ,
                width, height, config.stepHeight(), config.climbSpeed(),
                solver.yaw(), config.bodyLength(), moveContext,
                wasOnGround, solver.onGround(), groundMoveResult);
        // P6-13: the resolver clips a rotation that would sweep the long body into a wall. Write
        // the accepted yaw back so the solver's steering converges instead of ratcheting.
        if (solver instanceof GroundPhysicsSolver groundSolver
                && Float.isFinite(groundMoveResult.yaw)
                && Math.abs(groundMoveResult.yaw - groundSolver.yaw()) > 1.0E-4f) {
            groundSolver.setYaw(groundMoveResult.yaw);
        }
        if (groundMoveResult.safePose) {
            lastSafeX = groundMoveResult.x;
            lastSafeZ = groundMoveResult.z;
            lastSafeYaw = groundMoveResult.yaw;
            hasLastSafePose = true;
        }
        // Critical (P6-11 batch 16): a first-sub-step wall hit leaves cursorX/cursorZ at the
        // previous position, so moved=false even though the solver had already advanced x/z into
        // the block and kept all velocity. Any blocked/stepped tick - and any position that
        // differs from the solver target - must be written back, otherwise the car drills into a
        // wall for one tick and then keeps skipping the clamp on every OVERLAPPING follow-up.
        boolean positionDiffers = Math.abs(groundMoveResult.x - nextX) > 1.0E-9
                || Math.abs(groundMoveResult.y - nextY) > 1.0E-9
                || Math.abs(groundMoveResult.z - nextZ) > 1.0E-9;
        if (groundMoveResult.moved || groundMoveResult.blocked || groundMoveResult.stepped
                || groundMoveResult.frozen || positionDiffers) {
            solver.resolveCollision(groundMoveResult.x, groundMoveResult.y, groundMoveResult.z,
                    groundMoveResult.blockedX ? 0.0 : 1.0, 1.0,
                    groundMoveResult.blockedZ ? 0.0 : 1.0, groundMoveResult.grounded);
        }
        double verticalSlamMps = SweptBlockCollision.verticalSlamMps(
                wasOnGround, solver.onGround() || groundMoveResult.grounded, previousVy);
        verticalSlamMps = GroundImpactRules.verticalSlamForDamage(true, config.stepHeight(),
                fallHeight, verticalSlamMps);
        double impactSpeedMps = SweptBlockCollision.impactSpeedMps(
                groundMoveResult.blocked, groundMoveResult.blockedSpeedMps, verticalSlamMps);
        if (!groundMoveResult.blocked && impactSpeedMps <= definition.collisionSafeSpeed()) {
            return;
        }
        applyImpactDamage(level, impactSpeedMps, height);
    }

    /**
     * P6-13: authoritative water-intrusion test for a {@code GROUND} vehicle.
     *
     * <p>Vanilla {@code Entity#isInWater()} is not sufficient on a {@code noPhysics} proxy (fluid
     * updates can lag or be skipped for a gravity-less minecart), so the chassis is sampled
     * directly against real {@code FluidTags.WATER} fluid blocks in the server level. Rain has no
     * fluid block and can never trigger this path.</p>
     */
    private boolean groundVehicleSubmerged(ServerLevel level) {
        GroundPhysicsConfig config = definition.groundPhysics();
        if (config == null || !(config.bodyLength() > 0f)) {
            return false;
        }
        waterSurfaceLevel = level;
        try {
            return GroundWaterProbe.isSubmerged(solver.x(), solver.y(), solver.z(),
                    Math.max(0.1f, definition.hitbox().width()), config.bodyLength(), solver.yaw(),
                    waterSurfaceProbe);
        } finally {
            waterSurfaceLevel = null;
        }
    }

    /** Reusable water-surface bridge for {@link GroundWaterProbe}; never allocates a lambda. */
    private double sampleWaterSurface(double x, double y, double z) {
        ServerLevel level = waterSurfaceLevel;
        if (level == null) {
            return Double.NaN;
        }
        waterSamplePos.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        FluidState fluid = level.getFluidState(waterSamplePos);
        if (!fluid.is(FluidTags.WATER)) {
            return Double.NaN;
        }
        return waterSamplePos.getY() + fluid.getHeight(level, waterSamplePos);
    }

    /**
     * The persisted state a water-damaged GROUND vehicle takes (P6-13). Kept as a rule so the
     * damage path and the contract test can never drift apart.
     */
    static InstanceState waterDamageState() {
        return InstanceState.ACTIVE_DISABLED;
    }

    /**
     * P6-13: waterlogged GROUND vehicle destruction feedback (D6: never delete, never drop items).
     *
     * <p>The authoritative health is zeroed through the solver, the horizontal velocity is cut so
     * the wreck cannot keep taxiing underwater, the instance is persisted as
     * {@code ACTIVE_DISABLED}, and the seated owner gets one localised action-bar warning plus
     * vanilla splash/smoke particles and an extinguish sound. The {@code health > 0} gate in the
     * caller guarantees this only runs once per damage event.</p>
     */
    private void applyWaterDamage(ServerLevel level, ServerPlayer pilot) {
        float before = solver.health();
        if (!GroundWaterProbe.shouldDamage(true, before, true)) {
            return;
        }
        solver.setHealth(0f);
        solver.resolveCollision(solver.x(), solver.y(), solver.z(), 0.0, 1.0, 0.0,
                solver.onGround());
        instance.setHealth(0f);
        instance.setState(waterDamageState());
        dirty = true;
        if (pilot != null) {
            pilot.sendSystemMessage(Component.translatableWithFallback(
                    "flymetothemcoo.hint.water_damage",
                    "载具进水损坏，已失去动力").withStyle(ChatFormatting.RED), true);
        }
        double fx = solver.x();
        double fy = solver.y() + 0.4;
        double fz = solver.z();
        level.sendParticles(ParticleTypes.SPLASH, fx, fy, fz, 18, 0.6, 0.25, 0.6, 0.05);
        level.sendParticles(ParticleTypes.SMOKE, fx, fy + 0.3, fz, 10, 0.4, 0.25, 0.4, 0.02);
        level.playSound(null, fx, fy, fz, SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL,
                1.0f, 0.7f);
        LOGGER.info("event=physics.water_damage instance={} def={} pos={} {} {} healthBefore={}",
                instance.instanceId(), definition.id(), fx, solver.y(), fz, before);
    }

    /** Applies health loss, cooldown and crash feedback for a validated impact speed. */
    private void applyImpactDamage(ServerLevel level, double impactSpeedMps, float height) {
        if (impactSpeedMps <= definition.collisionSafeSpeed()
                || collisionDamageCooldownTicks > 0) {
            return;
        }
        float damage = VehicleDefinition.computeCollisionDamage(impactSpeedMps,
                definition.collisionSafeSpeed(), definition.collisionDamageScale());
        if (damage <= 0f) {
            return;
        }
        float applied = solver.applyDamage(damage);
        if (applied <= 0f) {
            return;
        }
        collisionDamageCooldownTicks = COLLISION_DAMAGE_COOLDOWN_TICKS;
        dirty = true;
        double fx = proxy.getX();
        double fy = proxy.getY() + height * 0.5;
        double fz = proxy.getZ();
        level.playSound(null, fx, fy, fz, SoundEvents.WOOD_BREAK, SoundSource.NEUTRAL, 0.8f, 0.9f);
        level.sendParticles(ParticleTypes.CRIT, fx, fy, fz, 6, 0.2, 0.2, 0.2, 0.02);
        LOGGER.info(
                "event=physics.collision_damage instance={} def={} speedMps={} safeSpeed={} "
                        + "damage={} health={}",
                instance.instanceId(), definition.id(), impactSpeedMps,
                definition.collisionSafeSpeed(), applied, solver.health());
    }

    /**
     * Stage 0: conservative proof that the swept box contains no collision blocks. Any missing
     * chunk or non-air section without a safe heightmap column falls back to Stage 1.
     */
    private boolean sweptBoxIsAir(ServerLevel level,
                                         double minX, double minY, double minZ,
                                         double maxX, double maxY, double maxZ) {
        if (!Double.isFinite(minX) || !Double.isFinite(minY) || !Double.isFinite(minZ)
                || !Double.isFinite(maxX) || !Double.isFinite(maxY) || !Double.isFinite(maxZ)) {
            return false;
        }
        if (maxY <= level.getMinY() || minY >= level.getMaxY()) {
            return true;
        }
        int minBlockX = SweptBlockCollision.blockMin(minX);
        int maxBlockX = SweptBlockCollision.blockMax(maxX);
        int minBlockZ = SweptBlockCollision.blockMin(minZ);
        int maxBlockZ = SweptBlockCollision.blockMax(maxZ);
        if (maxBlockX < minBlockX || maxBlockZ < minBlockZ) {
            return true;
        }
        for (int chunkX = minBlockX >> 4; chunkX <= maxBlockX >> 4; chunkX++) {
            for (int chunkZ = minBlockZ >> 4; chunkZ <= maxBlockZ >> 4; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    return false;
                }
                if (sectionRangeHasOnlyAir(chunk, minY, maxY)) {
                    continue;
                }
                if (columnsAboveSurface(chunk, minBlockX, maxBlockX, minBlockZ, maxBlockZ, minY)) {
                    continue;
                }
                if (columnsClearOfCollisions(level, chunk, minBlockX, maxBlockX, minBlockZ,
                        maxBlockZ, minY)) {
                    continue;
                }
                return false;
            }
        }
        return true;
    }

    private static boolean sectionRangeHasOnlyAir(LevelChunk chunk, double minY, double maxY) {
        LevelChunkSection[] sections = chunk.getSections();
        int minIndex = Math.max(0, chunk.getSectionIndex(Mth.floor(minY)));
        int maxIndex = Math.min(sections.length - 1,
                chunk.getSectionIndex(Mth.floor(maxY - SweptBlockCollision.EDGE_EPSILON)));
        for (int index = minIndex; index <= maxIndex; index++) {
            if (!sections[index].hasOnlyAir()) {
                return false;
            }
        }
        return true;
    }

    private static boolean columnsAboveSurface(LevelChunk chunk, int minBlockX, int maxBlockX,
                                               int minBlockZ, int maxBlockZ, double minY) {
        int minX = Math.max(minBlockX, chunk.getPos().getMinBlockX());
        int maxX = Math.min(maxBlockX, chunk.getPos().getMaxBlockX());
        int minZ = Math.max(minBlockZ, chunk.getPos().getMinBlockZ());
        int maxZ = Math.min(maxBlockZ, chunk.getPos().getMaxBlockZ());
        for (int blockX = minX; blockX <= maxX; blockX++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
                int topmostBlockY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE,
                        blockX & 15, blockZ & 15);
                if (!SweptBlockCollision.aboveSurface(minY, topmostBlockY)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Stage 0 refinement for grounded/low sweeps: the vanilla motion-blocking heightmap reports
     * the highest collision-bearing block per column, so a single precise collision-height check
     * per covered column can prove the whole swept box clear. This avoids the full 3D
     * {@code getBlockCollisions} walk for ordinary flat-ground taxiing. Any column whose highest
     * block reaches into the box (step, wall, fence, snow layer, fluid-covered column) falls back
     * to the exact scan, keeping the fast path strictly conservative.
     */
    private boolean columnsClearOfCollisions(ServerLevel level, LevelChunk chunk,
                                             int minBlockX, int maxBlockX,
                                             int minBlockZ, int maxBlockZ, double minY) {
        int minX = Math.max(minBlockX, chunk.getPos().getMinBlockX());
        int maxX = Math.min(maxBlockX, chunk.getPos().getMaxBlockX());
        int minZ = Math.max(minBlockZ, chunk.getPos().getMinBlockZ());
        int maxZ = Math.min(maxBlockZ, chunk.getPos().getMaxBlockZ());
        BlockPos.MutableBlockPos pos = surfaceScanPos;
        LevelChunkSection[] sections = chunk.getSections();
        for (int blockX = minX; blockX <= maxX; blockX++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
                int topmostBlockY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        blockX & 15, blockZ & 15);
                // A missing/uninitialised heightmap column must never prove the box clear.
                if (topmostBlockY <= level.getMinY()) {
                    return false;
                }
                // Direct section-palette read: this runs for every covered column on every
                // grounded/low sweep, and a Level#getBlockState call would repeat the chunk-map
                // lookup 40-80 times per vehicle tick.
                int sectionIndex = chunk.getSectionIndex(topmostBlockY);
                BlockState state;
                if (sectionIndex < 0 || sectionIndex >= sections.length
                        || sections[sectionIndex] == null) {
                    return false;
                }
                state = sections[sectionIndex].getBlockState(blockX & 15,
                        topmostBlockY & 15, blockZ & 15);
                if (state.isAir()) {
                    continue;
                }
                // Fluids can hide a solid block below the surface; keep the exact path for them.
                if (!state.getFluidState().isEmpty()) {
                    return false;
                }
                pos.set(blockX, topmostBlockY, blockZ);
                VoxelShape shape = state.getCollisionShape(level, pos);
                if (shape.isEmpty()) {
                    continue;
                }
                if (topmostBlockY + shape.max(Direction.Axis.Y) > minY) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Reusable probe bridge: no per-tick lambda, AABB or list allocation on the tick path. */
    private final class LevelCollisionQuery
            implements SweptBlockCollision.SweepProbe, SweptBlockCollision.BlockProbe {
        private static final int BOX_STRIDE = 6;
        private static final int INITIAL_BOX_CAPACITY = 128;

        private double[] collisionBoxes = new double[BOX_STRIDE * INITIAL_BOX_CAPACITY];
        private int collisionBoxCount;
        private int[] localBoxIndices = new int[INITIAL_BOX_CAPACITY];
        private int localBoxCount;
        private boolean localActive;
        private boolean collisionBoxesReady;
        private double boxOriginX;
        private double boxOriginY;
        private double boxOriginZ;
        private double unionMinX;
        private double unionMinY;
        private double unionMinZ;
        private double unionMaxX;
        private double unionMaxY;
        private double unionMaxZ;
        private final Shapes.DoubleLineConsumer boxConsumer = this::appendBox;

        @Override
        public boolean isSweptClear(double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ) {
            return sweptBoxIsAir(collisionLevel, minX, minY, minZ, maxX, maxY, maxZ);
        }

        /**
         * One chunk/section walk over the swept union, flattened into exact world-space boxes in a
         * flat {@code double[]}. Full cube shapes are written straight from {@link Shapes#block()}
         * coordinates; only non-cube shapes pay for {@link VoxelShape#forAllBoxes}. The previous
         * {@code getBlockCollisions} iterator allocates an accumulator and AABBs per call, and the
         * old list-based cache re-walked the whole grid up to five times per tick.
         */
        @Override
        public void prepare(double minX, double minY, double minZ,
                            double maxX, double maxY, double maxZ) {
            collisionBoxCount = 0;
            localBoxCount = 0;
            localActive = false;
            collisionBoxesReady = collectCollisionBoxes(minX, minY, minZ, maxX, maxY, maxZ);
        }

        /**
         * Allocation-free equivalent of {@code Level#getBlockCollisions(null, union)} for loaded
         * chunks: skip all-air sections, read the section palette directly and flatten each
         * non-empty shape at its world position.
         *
         * @return {@code false} when a covered chunk is not loaded, so {@link #isFree} can fall
         *         back to the vanilla query instead of silently dropping collision shapes
         */
        private boolean collectCollisionBoxes(double minX, double minY, double minZ,
                                              double maxX, double maxY, double maxZ) {
            unionMinX = minX;
            unionMinY = minY;
            unionMinZ = minZ;
            unionMaxX = maxX;
            unionMaxY = maxY;
            unionMaxZ = maxZ;
            int minBlockX = SweptBlockCollision.blockMin(minX);
            int maxBlockX = SweptBlockCollision.blockMax(maxX);
            int minBlockZ = SweptBlockCollision.blockMin(minZ);
            int maxBlockZ = SweptBlockCollision.blockMax(maxZ);
            // Vanilla BlockCollisions starts one block below floor(minY - 1e-7) so shapes that
            // extend past their own block (a 1.5-block fence/wall top) are still collected.
            int minBlockY = Math.max(Mth.floor(minY - SweptBlockCollision.EDGE_EPSILON) - 1,
                    collisionLevel.getMinY());
            int maxBlockY = Math.min(Mth.floor(maxY - SweptBlockCollision.EDGE_EPSILON),
                    collisionLevel.getMaxY() - 1);
            if (maxBlockX < minBlockX || maxBlockZ < minBlockZ || maxBlockY < minBlockY) {
                return true;
            }
            BlockPos.MutableBlockPos pos = surfaceScanPos;
            for (int chunkX = minBlockX >> 4; chunkX <= maxBlockX >> 4; chunkX++) {
                for (int chunkZ = minBlockZ >> 4; chunkZ <= maxBlockZ >> 4; chunkZ++) {
                    LevelChunk chunk = collisionLevel.getChunkSource().getChunkNow(chunkX, chunkZ);
                    if (chunk == null) {
                        return false;
                    }
                    LevelChunkSection[] sections = chunk.getSections();
                    int minSectionIndex = Math.max(0, chunk.getSectionIndex(minBlockY));
                    int maxSectionIndex = Math.min(sections.length - 1,
                            chunk.getSectionIndex(Mth.floor(
                                    maxY - SweptBlockCollision.EDGE_EPSILON)));
                    int minXInChunk = Math.max(minBlockX, chunk.getPos().getMinBlockX());
                    int maxXInChunk = Math.min(maxBlockX, chunk.getPos().getMaxBlockX());
                    int minZInChunk = Math.max(minBlockZ, chunk.getPos().getMinBlockZ());
                    int maxZInChunk = Math.min(maxBlockZ, chunk.getPos().getMaxBlockZ());
                    for (int sectionIndex = minSectionIndex;
                         sectionIndex <= maxSectionIndex; sectionIndex++) {
                        LevelChunkSection section = sections[sectionIndex];
                        if (section == null || section.hasOnlyAir()) {
                            continue;
                        }
                        int sectionBottomY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
                        int localMinY = Math.max(minBlockY, sectionBottomY) - sectionBottomY;
                        int localMaxY = Math.min(maxBlockY, sectionBottomY + 15) - sectionBottomY;
                        for (int blockX = minXInChunk; blockX <= maxXInChunk; blockX++) {
                            int localX = blockX & 15;
                            for (int blockZ = minZInChunk; blockZ <= maxZInChunk; blockZ++) {
                                int localZ = blockZ & 15;
                                for (int localY = localMinY; localY <= localMaxY; localY++) {
                                    BlockState state = section.getBlockState(localX, localY, localZ);
                                    if (state.isAir()) {
                                        continue;
                                    }
                                    int blockY = sectionBottomY + localY;
                                    pos.set(blockX, blockY, blockZ);
                                    VoxelShape shape = state.getCollisionShape(collisionLevel, pos);
                                    if (shape.isEmpty()) {
                                        continue;
                                    }
                                    boxOriginX = blockX;
                                    boxOriginY = blockY;
                                    boxOriginZ = blockZ;
                                    if (shape == Shapes.block()) {
                                        // The probe starts one row below the union floor so
                                        // overhanging shapes (1.5-block fence/wall tops) are
                                        // still collected. Full cubes in that row (the ground
                                        // under the feet) can never intersect an isFree query;
                                        // skip them before they bloat every later scan.
                                        if (blockY + 1.0 > unionMinY && blockY < unionMaxY
                                                && blockX + 1.0 > unionMinX && blockX < unionMaxX
                                                && blockZ + 1.0 > unionMinZ && blockZ < unionMaxZ) {
                                            writeBox(blockX, blockY, blockZ,
                                                    blockX + 1.0, blockY + 1.0, blockZ + 1.0);
                                        }
                                    } else {
                                        shape.forAllBoxes(boxConsumer);
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return true;
        }

        /** Callback for non-cube shapes: stores the local box translated by the block origin. */
        private void appendBox(double minX, double minY, double minZ,
                               double maxX, double maxY, double maxZ) {
            double worldMinX = minX + boxOriginX;
            double worldMinY = minY + boxOriginY;
            double worldMinZ = minZ + boxOriginZ;
            double worldMaxX = maxX + boxOriginX;
            double worldMaxY = maxY + boxOriginY;
            double worldMaxZ = maxZ + boxOriginZ;
            // A shape that only pokes into the extra probe row without reaching the union can
            // never be hit by an isFree query; keep it out of the per-tick box list.
            if (worldMinX < unionMaxX && worldMaxX > unionMinX
                    && worldMinY < unionMaxY && worldMaxY > unionMinY
                    && worldMinZ < unionMaxZ && worldMaxZ > unionMinZ) {
                writeBox(worldMinX, worldMinY, worldMinZ, worldMaxX, worldMaxY, worldMaxZ);
            }
        }

        private void writeBox(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            ensureBoxCapacity(collisionBoxCount + 1);
            int base = collisionBoxCount * BOX_STRIDE;
            collisionBoxes[base] = minX;
            collisionBoxes[base + 1] = minY;
            collisionBoxes[base + 2] = minZ;
            collisionBoxes[base + 3] = maxX;
            collisionBoxes[base + 4] = maxY;
            collisionBoxes[base + 5] = maxZ;
            collisionBoxCount++;
        }

        private void ensureBoxCapacity(int boxes) {
            int needed = boxes * BOX_STRIDE;
            if (needed <= collisionBoxes.length) {
                return;
            }
            int length = collisionBoxes.length;
            while (length < needed) {
                length <<= 1;
            }
            collisionBoxes = Arrays.copyOf(collisionBoxes, length);
        }

        @Override
        public void prepareLocal(double minX, double minY, double minZ,
                                 double maxX, double maxY, double maxZ) {
            localBoxCount = 0;
            for (int index = 0; index < collisionBoxCount; index++) {
                if (intersects(index, minX, minY, minZ, maxX, maxY, maxZ)) {
                    ensureLocalCapacity(localBoxCount + 1);
                    localBoxIndices[localBoxCount++] = index;
                }
            }
            localActive = true;
        }

        private void ensureLocalCapacity(int boxes) {
            if (boxes <= localBoxIndices.length) {
                return;
            }
            int length = localBoxIndices.length;
            while (length < boxes) {
                length <<= 1;
            }
            localBoxIndices = Arrays.copyOf(localBoxIndices, length);
        }

        @Override
        public void clearLocal() {
            localActive = false;
            localBoxCount = 0;
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            if (!collisionBoxesReady) {
                return collisionLevel.noBlockCollision(null,
                        new AABB(minX, minY, minZ, maxX, maxY, maxZ));
            }
            if (localActive) {
                for (int index = 0; index < localBoxCount; index++) {
                    if (intersects(localBoxIndices[index], minX, minY, minZ, maxX, maxY, maxZ)) {
                        return false;
                    }
                }
                return true;
            }
            for (int index = 0; index < collisionBoxCount; index++) {
                if (intersects(index, minX, minY, minZ, maxX, maxY, maxZ)) {
                    return false;
                }
            }
            return true;
        }

        /** Exact {@code AABB.intersects} semantics against the flat cached box {@code index}. */
        private boolean intersects(int index, double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            int base = index * BOX_STRIDE;
            return collisionBoxes[base] < maxX && collisionBoxes[base + 3] > minX
                    && collisionBoxes[base + 1] < maxY && collisionBoxes[base + 4] > minY
                    && collisionBoxes[base + 2] < maxZ && collisionBoxes[base + 5] > minZ;
        }
    }

    private void applyToEntity() {
        // Iron Law 7: all proxy pose writes go through ProxyEntityController.
        ProxyEntityController.applyPose(proxy, solver.x(), solver.y(), solver.z(),
                solver.yaw(), solver.pitch(), solver.roll(),
                solver.vx(), solver.vy(), solver.vz(), solver.onGround());
    }

    /**
     * Builds the current rotor snapshot for the periodic replay channel, or {@code null} when
     * the airframe has no governed rotor.
     *
     * @return a sendable telemetry payload, or {@code null} without a rotor
     */
    VehicleNetworking.RotorTelemetry buildRotorTelemetryPayload() {
        var r = solver instanceof AirPhysicsSolver air ? air.rotorDrive() : null;
        if (r == null) {
            return null;
        }
        return new VehicleNetworking.RotorTelemetry(proxy.getId(), instance.instanceId(),
                new RotorStatus(r.rpm(), r.collective(), r.load(), r.torque(), r.hover(),
                        r.translation(), r.ground(), r.vortex(), r.governor(), r.autorotation()));
    }

    /**
     * Builds the tracking-handshake snapshot and latches the clear-frame obligation, so a rotor
     * that stops before the next 10 Hz tick still sends its explicit {@code null} status.
     *
     * @return a sendable telemetry payload, or {@code null} without a rotor
     */
    VehicleNetworking.RotorTelemetry buildTrackingRotorTelemetryPayload() {
        var packet = buildRotorTelemetryPayload();
        if (packet != null) {
            rotorSent = true;
        }
        return packet;
    }

    /**
     * Builds the current {@link ShipProgram} snapshot for the tracking handshake, or {@code null}
     * when no procedure is active.
     *
     * <p>When a viewer starts tracking mid-procedure it would otherwise miss the animated state
     * until the next change. Sending this snapshot on entry and latching {@link #programSent} also
     * guarantees the later "return to IDLE" clear frame is emitted, so the client never keeps a
     * stale takeoff/landing animation.</p>
     *
     * @return a sendable program-state payload, or {@code null} while idle
     */
    VehicleNetworking.ProgramState buildTrackingProgramStatePayload() {
        var program = shipProgram;
        if (program == null || program.phase() == dev.flymetothemcoo.api.ShipProgram.Phase.IDLE) {
            return null;
        }
        programSent = true;
        return new VehicleNetworking.ProgramState(proxy.getId(), instance.instanceId(), program);
    }

    private void tickTelemetryAndHud(ServerPlayer pilot) {
        if (++telemetryTicker % HUD_INTERVAL != 0) {
            return;
        }
        Collection<ServerPlayer> tracking = PlayerLookup.tracking(proxy);
        if (tracking.isEmpty() && pilot == null) {
            return;
        }
        ProxyTelemetryPayload telemetry = buildTelemetryPayload();
        ProxyGroundTelemetryPayload groundTelemetry = buildGroundTelemetryPayload();
        var r = solver instanceof AirPhysicsSolver air ? air.rotorDrive() : null;
        boolean hasRotor = r != null;
        if (hasRotor || shouldSendRotorClear(hasRotor, rotorSent)) {
            var snapshots = buildRotorTelemetryPayload();
            var packet = snapshots != null ? snapshots
                    : new VehicleNetworking.RotorTelemetry(proxy.getId(), instance.instanceId(), null);
            for (ServerPlayer viewer : tracking) {
                if (viewer != pilot && ServerPlayNetworking.canSend(viewer,packet.type())) ServerPlayNetworking.send(viewer,packet);
            }
            if (pilot != null && ServerPlayNetworking.canSend(pilot,packet.type())) ServerPlayNetworking.send(pilot,packet);
            rotorSent = snapshots != null;
        }
        var program = pilot == null ? dev.flymetothemcoo.api.ShipProgram.IDLE : shipProgram;
        boolean activeProgram = program.phase() != dev.flymetothemcoo.api.ShipProgram.Phase.IDLE;
        if (activeProgram || shouldSendProgramClear(activeProgram, programSent)) {
            var packet = new VehicleNetworking.ProgramState(proxy.getId(),instance.instanceId(),program);
            for (ServerPlayer viewer : tracking) {
                if (viewer != pilot && ServerPlayNetworking.canSend(viewer,packet.type())) ServerPlayNetworking.send(viewer,packet);
            }
            if (pilot != null && ServerPlayNetworking.canSend(pilot,packet.type())) ServerPlayNetworking.send(pilot,packet);
            programSent = activeProgram;
        }
        boolean combined = pilot != null && ServerPlayNetworking.canSend(pilot, PilotTelemetryPayload.TYPE);
        if (combined || (pilot != null && ServerPlayNetworking.canSend(pilot, HudPayload.TYPE))) {
            VehicleState state = solver.snapshot();
            // The solver keeps a nonzero dummy capacity even without a fuel system.
            // A zero capacity marks unavailable fuel to API 1.2. Preserve the old HUD contract.
            boolean showFuel = !combined || definition.fuelEnabled();
            float throttle = hudThrottle(definition.flightProfile(), solver.onGround(),
                    state.powered(), telemetry.engineTarget(), telemetry.pressingZ());
            HudPayload hud = new HudPayload(
                    (float) state.speed(), showFuel ? state.fuel() : 0f, showFuel ? state.maxFuel() : 0f,
                    state.health(),
                    state.maxHealth(), state.powered(), telemetry.afterburner(), telemetry.lowFuelAlert(),
                    telemetry.lowHealthAlert(), telemetry.flightSimulator(), throttle,
                    (float) state.y());
            if (combined) {
                ServerPlayNetworking.send(pilot, new PilotTelemetryPayload(instance.instanceId(), telemetry, hud));
            } else {
                ServerPlayNetworking.send(pilot, hud);
            }
        }
        for (ServerPlayer viewer : tracking) {
            if (viewer != pilot && ServerPlayNetworking.canSend(viewer, ProxyTelemetryPayload.TYPE)) {
                ServerPlayNetworking.send(viewer, telemetry);
            }
            // Ground telemetry is a separate channel: vanilla clients never receive it because
            // canSend is false, and airborne vehicles never build it at all. The pilot is served
            // exactly once below, like the airborne telemetry frame.
            if (viewer != pilot && groundTelemetry != null
                    && ServerPlayNetworking.canSend(viewer, ProxyGroundTelemetryPayload.TYPE)) {
                ServerPlayNetworking.send(viewer, groundTelemetry);
            }
        }
        if (pilot != null && !combined && ServerPlayNetworking.canSend(pilot, ProxyTelemetryPayload.TYPE)) {
            ServerPlayNetworking.send(pilot, telemetry);
        }
        if (pilot != null && groundTelemetry != null
                && ServerPlayNetworking.canSend(pilot, ProxyGroundTelemetryPayload.TYPE)) {
            ServerPlayNetworking.send(pilot, groundTelemetry);
        }
    }

    private boolean lowFuelAlert() {
        return lowFuelAlert(instance.toggles().lowFuelAlert(), definition.fuelEnabled(),
                solver.fuel(), solver.maxFuel());
    }

    private boolean lowHealthAlert() {
        return lowHealthAlert(instance.toggles().lowHealthAlert(), solver.health(),
                solver.maxHealth());
    }

    /** Pure low-fuel boundary: toggle, fuel-capability, capacity and the 20% ratio. */
    static boolean lowFuelAlert(boolean toggleEnabled, boolean fuelEnabled, float fuel,
                                float maxFuel) {
        return toggleEnabled && fuelEnabled && maxFuel > 0f && fuel / maxFuel <= ALERT_RATIO;
    }

    /** Pure low-health boundary for the HUD alert channel. */
    static boolean lowHealthAlert(boolean toggleEnabled, float health, float maxHealth) {
        return toggleEnabled && maxHealth > 0f && health / maxHealth <= ALERT_RATIO;
    }

    /**
     * Spaceship HUD throttle contract: grounded, unpowered or zero-target ships show 0 instead of
     * the raw body-axis command; airborne powered ships show the absolute longitudinal input.
     */
    static float hudThrottle(String flightProfile, boolean onGround, boolean powered,
                             float engineTarget, float pressingZ) {
        if (!VehicleDefinition.FLIGHT_PROFILE_SPACESHIP.equals(flightProfile)) {
            return engineTarget;
        }
        return onGround || !powered || engineTarget <= 0f ? 0f : Math.abs(pressingZ);
    }

    /** Rotor clear frame: once a rotor snapshot was sent, its disappearance must send null once. */
    static boolean shouldSendRotorClear(boolean hasRotor, boolean rotorSent) {
        return !hasRotor && rotorSent;
    }

    /** Program clear frame: a finished takeoff/landing must reset the client animation to IDLE. */
    static boolean shouldSendProgramClear(boolean activeProgram, boolean programSent) {
        return !activeProgram && programSent;
    }

    /** Horn front gate shared by the runtime and the regression contract test. */
    static boolean canTriggerHorn(boolean groundDefinition, int cooldownTicks) {
        return groundDefinition && cooldownTicks <= 0;
    }

    private boolean flightSimulatorActive() {
        return (controls.advanced() || instance.toggles().flightSimulator())
                && !definition.isGround()
                && definition.flightSimulator().supported();
    }
}
