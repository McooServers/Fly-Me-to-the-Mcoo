package dev.flymetothemcoo.adapter262.server;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.definition.DefinitionManager;
import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.adapter262.store.VehicleStoreManager;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.ProxyTags;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.perf.LatencyStats;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dev-hook-gated live server benchmark for Iron Rule 11. Spawns real proxy vehicles with active
 * control inputs, samples consecutive server ticks and cleans everything up. Commands are only
 * registered while {@link DevHooks#enabled()} is true.
 */
public final class VehicleBenchmark {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/bench");
    private static final int MIN_WARMUP_TICKS = 60;
    private static final int MIN_SAMPLE_TICKS = 300;
    private static final int MAX_SAMPLE_TICKS = 6000;
    private static final int MAX_INSTANCES = 500;
    private static final int GRID_SPACING = 6;

    private enum Phase {
        IDLE, WARMUP, SAMPLE
    }

    private static Phase phase = Phase.IDLE;
    private static boolean baselineRun;
    private static boolean skipFirstEndTick;
    private static int warmupRemaining;
    private static int warmupTicksTotal;
    private static int sampleIndex;
    private static long[] serverSamples = new long[0];
    private static long[] registrySamples = new long[0];
    private static long tickStartNanos;
    private static int benchmarkTick;
    private static int requestedInstances;
    private static List<VehicleRuntime> benchmarkRuntimes = List.of();
    private static List<UUID> benchmarkInstanceIds = List.of();
    private static List<ChunkPos> forcedChunks = List.of();
    private static ServerLevel benchmarkLevel;
    private static VehicleStore benchmarkStore;
    private static CommandSourceStack reportSink;

    private VehicleBenchmark() {
    }

    public static void register() {
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            if (phase == Phase.IDLE) {
                return;
            }
            tickStartNanos = System.nanoTime();
            if (!baselineRun) {
                driveActiveInputs();
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(VehicleBenchmark::onEndServerTick);
        LOGGER.info("Dev benchmark hooks registered (bench commands gated by devHooks).");
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("bench")
                .then(Commands.literal("baseline")
                        .then(Commands.argument("warmupTicks",
                                        IntegerArgumentType.integer(MIN_WARMUP_TICKS, 1200))
                                .then(Commands.argument("sampleTicks",
                                                IntegerArgumentType.integer(MIN_SAMPLE_TICKS, MAX_SAMPLE_TICKS))
                                        .executes(context -> startBaseline(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "warmupTicks"),
                                                IntegerArgumentType.getInteger(context, "sampleTicks"))))))
                .then(Commands.literal("tick")
                        .then(Commands.argument("count",
                                        IntegerArgumentType.integer(1, MAX_INSTANCES))
                                .then(Commands.argument("warmupTicks",
                                                IntegerArgumentType.integer(MIN_WARMUP_TICKS, 1200))
                                        .then(Commands.argument("sampleTicks",
                                                        IntegerArgumentType.integer(MIN_SAMPLE_TICKS,
                                                                MAX_SAMPLE_TICKS))
                                                .executes(context -> startTick(context.getSource(),
                                                        IntegerArgumentType.getInteger(context, "count"),
                                                        IntegerArgumentType.getInteger(context, "warmupTicks"),
                                                        IntegerArgumentType.getInteger(context, "sampleTicks")))))))
                .then(Commands.literal("clear").executes(context -> clear(context.getSource())))
                .then(Commands.literal("status").executes(context -> status(context.getSource())));
    }

    private static int startBaseline(CommandSourceStack source, int warmupTicks, int sampleTicks) {
        if (phase != Phase.IDLE) {
            return fail(source, "Benchmark already running; run /flymetothemcoo bench clear first.");
        }
        MinecraftServer server = source.getServer();
        if (VehicleRuntimeRegistry.runtimeCount() > 0) {
            return fail(source, "Benchmark baseline requires 0 managed vehicles, found "
                    + VehicleRuntimeRegistry.runtimeCount() + ".");
        }
        ServerLevel level = server.overworld();
        benchmarkLevel = level;
        benchmarkStore = VehicleStoreManager.get(server);
        forcedChunks = forceBenchmarkChunks(level, spawnCenter(level), 4);
        baselineRun = true;
        requestedInstances = 0;
        begin(warmupTicks, sampleTicks, source);
        String message = "Benchmark baseline started (warmup=" + warmupTicks + " sample=" + sampleTicks
                + ", forcedChunks=" + forcedChunks.size() + ").";
        LOGGER.info("[bench] {}", message);
        source.sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private static int startTick(CommandSourceStack source, int count, int warmupTicks, int sampleTicks) {
        if (phase != Phase.IDLE) {
            return fail(source, "Benchmark already running; run /flymetothemcoo bench clear first.");
        }
        if (VehicleRuntimeRegistry.runtimeCount() > 0) {
            return fail(source, "Benchmark requires 0 managed vehicles before spawning, found "
                    + VehicleRuntimeRegistry.runtimeCount() + ".");
        }
        MinecraftServer server = source.getServer();
        ServerLevel level = server.overworld();
        VehicleStore store = VehicleStoreManager.get(server);
        if (store == null) {
            return fail(source, "Vehicle store unavailable.");
        }
        benchmarkLevel = level;
        benchmarkStore = store;
        BlockPos center = spawnCenter(level);
        int columns = (int) Math.ceil(Math.sqrt(count));
        int halfWidth = (columns - 1) * GRID_SPACING / 2;
        int chunkRadius = Math.max(4, (halfWidth + 24) / 16 + 1);
        forcedChunks = forceBenchmarkChunks(level, center, chunkRadius);

        VehicleDefinition airDefinition = firstDefinition(VehicleType.AIR);
        VehicleDefinition groundDefinition = firstDefinition(VehicleType.GROUND);
        if (airDefinition == null) {
            airDefinition = fallbackAirDefinition();
        }
        if (groundDefinition == null) {
            groundDefinition = fallbackGroundDefinition();
        }

        List<VehicleRuntime> runtimes = new ArrayList<>(count);
        List<UUID> instanceIds = new ArrayList<>(count);
        try {
            for (int i = 0; i < count; i++) {
                boolean air = i < count / 2 + count % 2;
                VehicleDefinition definition = air ? airDefinition : groundDefinition;
                int column = i % columns;
                int row = i / columns;
                double x = center.getX() + (column - (columns - 1) / 2.0) * GRID_SPACING + 0.5;
                double z = center.getZ() + (row - (columns - 1) / 2.0) * GRID_SPACING + 0.5;
                int blockX = Mth.floor(x);
                int blockZ = Mth.floor(z);
                double groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ);
                double y = air ? groundY + 10.0 : groundY + 0.5;
                UUID owner = benchmarkOwner(i);
                VehicleInstance instance = VehicleInstance.create(definition.id(), owner,
                        definition.maxHealth(), definition.fuelCapacity(),
                        level.dimension().identifier().toString(), x, y, z);
                instance.setState(InstanceState.ACTIVE);
                store.put(instance);

                Entity proxy = ProxyEntityAdapter.forType(definition.type()).create(level, definition, LOGGER);
                if (proxy == null) {
                    throw new IllegalStateException("proxy creation failed for " + definition.id());
                }
                proxy.setPos(x, y, z);
                proxy.addTag(ProxyTags.instanceTag(instance.instanceId()));
                proxy.addTag(ProxyTags.ownerTag(owner));
                proxy.addTag(ProxyTags.PROXY);
                proxy.addTag(definition.type() == VehicleType.AIR ? ProxyTags.TYPE_AIR : ProxyTags.TYPE_GROUND);
                proxy.setCustomName(Component.literal(ProxyTags.PROXY));
                proxy.setCustomNameVisible(false);
                proxy.setGlowingTag(true);
                level.addFreshEntity(proxy);
                ProxyEntityController.trackProxy(proxy);
                runtimes.add(VehicleRuntimeRegistry.attach(proxy, instance, definition));
                instanceIds.add(instance.instanceId());
            }
        } catch (RuntimeException exception) {
            benchmarkRuntimes = runtimes;
            benchmarkInstanceIds = instanceIds;
            cleanup();
            return fail(source, "Benchmark spawn failed: " + exception);
        }
        benchmarkRuntimes = runtimes;
        benchmarkInstanceIds = instanceIds;
        if (VehicleRuntimeRegistry.runtimeCount() != count) {
            cleanup();
            return fail(source, "Expected " + count + " live runtimes after spawn, found "
                    + VehicleRuntimeRegistry.runtimeCount() + ".");
        }

        baselineRun = false;
        requestedInstances = count;
        begin(warmupTicks, sampleTicks, source);
        VehicleRuntime.setProfiling(true);
        String message = String.format(Locale.ROOT,
                "Benchmark tick started: count=%d (air=%s, ground=%s) warmup=%d sample=%d forcedChunks=%d.",
                count, airDefinition.id(), groundDefinition.id(), warmupTicks, sampleTicks,
                forcedChunks.size());
        LOGGER.info("[bench] {}", message);
        source.sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private static void begin(int warmupTicks, int sampleTicks, CommandSourceStack source) {
        phase = Phase.WARMUP;
        warmupRemaining = warmupTicks;
        warmupTicksTotal = warmupTicks;
        sampleIndex = 0;
        benchmarkTick = 0;
        skipFirstEndTick = true;
        serverSamples = new long[sampleTicks];
        registrySamples = new long[sampleTicks];
        tickStartNanos = 0L;
        reportSink = source;
    }

    private static void driveActiveInputs() {
        int tick = benchmarkTick++;
        for (int i = 0; i < benchmarkRuntimes.size(); i++) {
            float throttle = 0.85f + 0.10f * (float) Math.sin(tick * 0.11 + i * 0.7);
            float steer = 0.35f + 0.15f * (float) Math.sin(tick * 0.05 + i * 1.3);
            float pitch = -0.12f + 0.20f * (float) Math.sin(tick * 0.033 + i * 0.9);
            benchmarkRuntimes.get(i).debugInput(new VehicleInput(tick, throttle, steer, pitch, false), 1);
        }
    }

    private static void onEndServerTick(MinecraftServer server) {
        if (phase == Phase.IDLE) {
            return;
        }
        long now = System.nanoTime();
        long serverNanos = tickStartNanos == 0L ? 0L : now - tickStartNanos;
        long registryNanos = VehicleRuntimeRegistry.lastTickNanos();
        tickStartNanos = 0L;
        if (skipFirstEndTick) {
            skipFirstEndTick = false;
            return;
        }
        if (phase == Phase.WARMUP) {
            warmupRemaining--;
            if (warmupRemaining <= 0) {
                phase = Phase.SAMPLE;
                VehicleRuntime.resetProfile();
                LOGGER.info("[bench] warmup complete, sampling {} consecutive ticks (instances={})",
                        serverSamples.length, baselineRun ? 0 : benchmarkRuntimes.size());
            }
            return;
        }
        serverSamples[sampleIndex] = serverNanos;
        registrySamples[sampleIndex] = registryNanos;
        sampleIndex++;
        if (sampleIndex >= serverSamples.length) {
            finish();
        }
    }

    private static void finish() {
        LatencyStats.Snapshot registryStats = LatencyStats.ofNanos(registrySamples);
        LatencyStats.Snapshot serverStats = LatencyStats.ofNanos(serverSamples);
        String mode = baselineRun ? "baseline" : "tick";
        String registryLine = registryStats.format("FlyMe VehicleRuntimeRegistry.tick");
        String serverLine = serverStats.format("Full MC server tick");
        LOGGER.info("[bench] RESULT mode={} instances={} warmup={} sample={}",
                mode, requestedInstances, warmupTicksTotal, serverSamples.length);
        LOGGER.info("[bench] {}", registryLine);
        LOGGER.info("[bench] {}", serverLine);
        if (!baselineRun) {
            LOGGER.info("[bench] {}", VehicleRuntime.profileSummary());
        }
        CommandSourceStack sink = reportSink;
        if (sink != null) {
            sink.sendSuccess(() -> Component.literal("[bench] RESULT mode=" + mode
                    + " instances=" + requestedInstances + " sample=" + serverSamples.length
                    + "\n[bench] " + registryLine + "\n[bench] " + serverLine), false);
        }
        cleanup();
    }

    private static int clear(CommandSourceStack source) {
        if (phase == Phase.IDLE && benchmarkRuntimes.isEmpty() && forcedChunks.isEmpty()) {
            source.sendSuccess(() -> Component.literal("No benchmark state to clear."), false);
            return 1;
        }
        cleanup();
        source.sendSuccess(() -> Component.literal("Benchmark state cleared."), true);
        return 1;
    }

    private static int status(CommandSourceStack source) {
        String message = "phase=" + phase + " baseline=" + baselineRun + " instances="
                + (baselineRun ? 0 : benchmarkRuntimes.size()) + " samples=" + sampleIndex
                + "/" + serverSamples.length + " liveRuntimes=" + VehicleRuntimeRegistry.runtimeCount();
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static void cleanup() {
        VehicleRuntime.setProfiling(false);
        for (VehicleRuntime runtime : benchmarkRuntimes) {
            Entity proxy = runtime.proxy();
            ProxyEntityController.untrackProxy(proxy);
            VehicleRuntimeRegistry.despawn(proxy);
        }
        if (benchmarkStore != null) {
            for (UUID instanceId : benchmarkInstanceIds) {
                benchmarkStore.remove(instanceId);
            }
            benchmarkStore.setDirty();
        }
        if (benchmarkLevel != null) {
            for (ChunkPos pos : forcedChunks) {
                benchmarkLevel.setChunkForced(pos.x(), pos.z(), false);
            }
        }
        LOGGER.info("[bench] cleanup complete: proxies={} instances={} unforcedChunks={} liveRuntimes={}",
                benchmarkRuntimes.size(), benchmarkInstanceIds.size(), forcedChunks.size(),
                VehicleRuntimeRegistry.runtimeCount());
        phase = Phase.IDLE;
        baselineRun = false;
        skipFirstEndTick = false;
        warmupRemaining = 0;
        warmupTicksTotal = 0;
        sampleIndex = 0;
        benchmarkTick = 0;
        requestedInstances = 0;
        benchmarkRuntimes = List.of();
        benchmarkInstanceIds = List.of();
        forcedChunks = List.of();
        benchmarkLevel = null;
        benchmarkStore = null;
        reportSink = null;
        serverSamples = new long[0];
        registrySamples = new long[0];
    }

    private static List<ChunkPos> forceBenchmarkChunks(ServerLevel level, BlockPos center, int radius) {
        List<ChunkPos> forced = new ArrayList<>();
        int centerX = center.getX() >> 4;
        int centerZ = center.getZ() >> 4;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (level.setChunkForced(centerX + dx, centerZ + dz, true)) {
                    forced.add(new ChunkPos(centerX + dx, centerZ + dz));
                }
            }
        }
        return forced;
    }

    private static BlockPos spawnCenter(ServerLevel level) {
        var respawnData = level.getRespawnData();
        return respawnData == null ? BlockPos.ZERO : respawnData.pos();
    }

    private static VehicleDefinition firstDefinition(VehicleType type) {
        for (VehicleDefinition definition : DefinitionManager.current().all().values()) {
            if (definition.type() == type) {
                return definition;
            }
        }
        return null;
    }

    private static VehicleDefinition fallbackAirDefinition() {
        return new VehicleDefinition("flymetothemcoo:bench_air", VehicleType.AIR, "Bench Air",
                "bamboo_hopper.bbmodel", "bamboo_hopper.png", VehicleProperties.bambooHopperDefaults(),
                true, 100f, 1.5f, 0, List.of(), List.of(), 100f, 1f, 256.0, 1, 10,
                "minecraft:happy_ghast", true, "red",
                BoundingBoxDescriptor.UnifiedHitbox.of(3.0f, 1.5f), List.of(),
                SeatCameraConfig.bambooHopperDefault());
    }

    private static VehicleDefinition fallbackGroundDefinition() {
        return new VehicleDefinition("flymetothemcoo:bench_ground", VehicleType.GROUND, "Bench Ground",
                "biplane.bbmodel", "biplane.png", VehicleProperties.biplaneDefaults(),
                true, 120f, 2f, 0, List.of(), List.of(), 120f, 1f, 256.0, 1, 10,
                "minecraft:minecart", false, "yellow",
                BoundingBoxDescriptor.UnifiedHitbox.of(1.8f, 1.0f), List.of(),
                SeatCameraConfig.groundDefault());
    }

    private static UUID benchmarkOwner(int index) {
        return UUID.nameUUIDFromBytes(("flymetothemcoo-bench-" + index).getBytes(StandardCharsets.UTF_8));
    }

    private static int fail(CommandSourceStack source, String message) {
        LOGGER.warn("[bench] {}", message);
        source.sendFailure(Component.literal(message));
        return 0;
    }
}
