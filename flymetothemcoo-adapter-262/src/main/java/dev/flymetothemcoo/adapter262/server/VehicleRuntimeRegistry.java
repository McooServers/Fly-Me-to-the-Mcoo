package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.adapter262.definition.DefinitionManager;
import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.adapter262.store.VehicleStoreManager;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.ProxyTags;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VehicleRuntimeRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/physics");
    private static final int SCAN_INTERVAL = 20;
    private static final int SAVE_INTERVAL = 100;
    private static final Map<UUID, VehicleRuntime> RUNTIMES = new HashMap<>();
    private static int tickCounter;

    private VehicleRuntimeRegistry() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(VehicleNetworking.ControlPayload.TYPE,
                (payload, context) -> context.server().execute(() ->
                        handleInput(context.player(), payload)));

        EntityTrackingEvents.START_TRACKING.register((trackedEntity, player) -> {
            VehicleRuntime runtime = find(trackedEntity);
            if (runtime != null) {
                sendConfigAndTelemetry(player, runtime);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(VehicleRuntimeRegistry::tickServer);
        LOGGER.info("Authoritative IA runtime registered (20 Hz input, 10 Hz HUD/telemetry, SavedData persistence).");
    }

    public static VehicleRuntime attach(Entity proxy, VehicleInstance instance, VehicleDefinition definition) {
        VehicleRuntime existing = RUNTIMES.get(proxy.getUUID());
        if (existing != null) {
            return existing;
        }
        ProxyEntityAdapter.forType(definition.type()).applyDefinition(proxy, definition, LOGGER);
        VehicleRuntime runtime = new VehicleRuntime(proxy, instance, definition);
        RUNTIMES.put(proxy.getUUID(), runtime);
        for (ServerPlayer viewer : PlayerLookup.tracking(proxy)) {
            sendConfigAndTelemetry(viewer, runtime);
        }
        return runtime;
    }

    private static void sendConfigAndTelemetry(ServerPlayer player, VehicleRuntime runtime) {
        if (ServerPlayNetworking.canSend(player, ProxyConfigPayload.TYPE)) {
            ServerPlayNetworking.send(player, runtime.buildConfigPayload());
        }
        if (ServerPlayNetworking.canSend(player, ProxyTelemetryPayload.TYPE)) {
            ServerPlayNetworking.send(player, runtime.buildTelemetryPayload());
        }
    }

    public static VehicleRuntime find(Entity proxy) {
        return proxy == null ? null : RUNTIMES.get(proxy.getUUID());
    }

    public static VehicleRuntime current(ServerPlayer player) {
        Entity vehicle = player.getVehicle();
        return vehicle == null ? null : find(vehicle);
    }

    public static void despawn(Entity proxy) {
        if (proxy == null) {
            return;
        }
        RUNTIMES.remove(proxy.getUUID());
        proxy.discard();
    }

    public static Entity findProxyByInstance(ServerLevel level, UUID instanceId) {
        for (Entity entity : level.getAllEntities()) {
            if (ProxyTags.isProxy(entity.entityTags())
                    && instanceId.equals(ProxyTags.instanceOf(entity.entityTags()))) {
                return entity;
            }
        }
        return null;
    }

    public static void storeVehicle(ServerLevel level, VehicleInstance instance) {
        Entity proxy = findProxyByInstance(level, instance.instanceId());
        if (proxy != null) {
            RUNTIMES.remove(proxy.getUUID());
            proxy.discard();
        }
        instance.setState(InstanceState.STORED);
        MinecraftServer server = level.getServer();
        if (server != null) {
            VehicleStore store = VehicleStoreManager.get(server);
            if (store != null) {
                store.put(instance);
            }
        }
    }

    private static void handleInput(ServerPlayer player, VehicleNetworking.ControlPayload payload) {
        Entity vehicle = player.getVehicle();
        if (vehicle == null || !ProxyTags.isProxy(vehicle.entityTags())) {
            return;
        }
        VehicleRuntime runtime = find(vehicle);
        if (runtime == null || !runtime.owner().equals(player.getUUID())) {
            return;
        }
        runtime.applyInput(new VehicleInput(payload.seq(), payload.throttle(),
                payload.steer(), payload.pitch(), payload.brake()));
    }

    private static void tickServer(MinecraftServer server) {
        tickCounter++;
        VehicleStore store = VehicleStoreManager.get(server);
        if (store != null && tickCounter % SAVE_INTERVAL == 0) {
            store.setDirty();
        }
        if (tickCounter % SCAN_INTERVAL == 0) {
            scan(server, store);
        }
        for (VehicleRuntime runtime : new ArrayList<>(RUNTIMES.values())) {
            if (!runtime.tick()) {
                RUNTIMES.remove(runtime.proxy().getUUID());
            }
            if (runtime.isDirty() && store != null) {
                store.put(runtime.instance());
                runtime.clearDirty();
            }
        }
    }

    private static void scan(MinecraftServer server, VehicleStore store) {
        Set<UUID> liveInstanceIds = new HashSet<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!ProxyTags.isProxy(entity.entityTags())) {
                    continue;
                }
                UUID instanceId = ProxyTags.instanceOf(entity.entityTags());
                if (instanceId != null) {
                    liveInstanceIds.add(instanceId);
                }
                if (RUNTIMES.containsKey(entity.getUUID())) {
                    continue;
                }
                if (store == null || instanceId == null) {
                    LOGGER.warn("Discarding proxy {} with no instance record", entity.getUUID());
                    entity.discard();
                    continue;
                }
                Optional<VehicleInstance> instance = store.instance(instanceId);
                if (instance.isEmpty()) {
                    LOGGER.warn("Discarding orphan proxy {} (instance {} missing)", entity.getUUID(), instanceId);
                    entity.discard();
                    continue;
                }
                Optional<VehicleDefinition> definition =
                        DefinitionManager.current().get(instance.get().definitionId());
                if (definition.isEmpty()) {
                    LOGGER.warn("Discarding proxy {} (definition {} missing)", entity.getUUID(),
                            instance.get().definitionId());
                    entity.discard();
                    continue;
                }
                attach(entity, instance.get(), definition.get());
                LOGGER.info("Restored vehicle runtime for instance {} (owner {})",
                        instanceId, instance.get().owner());
            }
        }
        if (store == null) {
            return;
        }
        for (VehicleInstance instance : store.instances()) {
            if (instance.state() == InstanceState.ACTIVE && !liveInstanceIds.contains(instance.instanceId())) {
                instance.setState(InstanceState.STORED);
                store.put(instance);
                LOGGER.info("Reconciled instance {} to STORED (proxy missing)", instance.instanceId());
            }
        }
    }
}
