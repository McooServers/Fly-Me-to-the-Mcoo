package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyRemovePayload;
import dev.flymetothemcoo.adapter262.definition.DefinitionManager;
import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.adapter262.store.VehicleStoreManager;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.ProxyTags;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInstance;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stateless world-scan, proxy lookup and runtime-isolation recovery helpers for
 * {@link VehicleRuntimeRegistry}.
 *
 * <p>The scan keeps the original per-entity/per-instance {@code try/catch Throwable} isolation and
 * the exact repair rules (orphan/zombie/duplicate/multi-active). Single-runtime tick failure
 * cleanup also lives here so {@link VehicleRuntimeRegistry} stays a routing/orchestration façade.</p>
 */
final class VehicleRuntimeReconciler {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/physics");

    private VehicleRuntimeReconciler() {
    }

    static Entity findProxyByInstance(ServerLevel level, UUID instanceId) {
        for (Entity entity : level.getAllEntities()) {
            if (ProxyTags.isProxy(entity.entityTags())
                    && instanceId.equals(ProxyTags.instanceOf(entity.entityTags()))) {
                return entity;
            }
        }
        return null;
    }

    /** Every proxy entity (possibly duplicates across dimensions) carrying {@code instanceId}. */
    static List<Entity> findAllProxiesByInstance(MinecraftServer server, UUID instanceId) {
        List<Entity> result = new ArrayList<>();
        if (server == null || instanceId == null) {
            return result;
        }
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (ProxyTags.isProxy(entity.entityTags())
                        && instanceId.equals(ProxyTags.instanceOf(entity.entityTags()))) {
                    result.add(entity);
                }
            }
        }
        return result;
    }

    /** Every proxy entity owned by {@code owner} across all loaded levels. */
    static List<Entity> findAllProxiesByOwner(MinecraftServer server, UUID owner) {
        List<Entity> result = new ArrayList<>();
        if (server == null || owner == null) {
            return result;
        }
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (ProxyTags.isProxy(entity.entityTags())
                        && owner.equals(ProxyTags.ownerOf(entity.entityTags()))) {
                    result.add(entity);
                }
            }
        }
        return result;
    }

    static void scan(MinecraftServer server, VehicleStore store) {
        Set<UUID> liveInstanceIds = new HashSet<>();
        Set<UUID> seenInstanceIds = new HashSet<>();
        Set<UUID> seenActiveOwners = new HashSet<>();
        // Snapshot first: repairing a duplicate may discard other entries through storeVehicle.
        List<Entity> proxies = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (ProxyTags.isProxy(entity.entityTags())) {
                    proxies.add(entity);
                }
            }
        }
        for (Entity entity : proxies) {
            try {
                scanProxy(store, entity, liveInstanceIds, seenInstanceIds, seenActiveOwners);
            } catch (VirtualMachineError error) {
                throw error;
            } catch (Throwable failure) {
                logScanFailure(entity, null, failure);
            }
        }
        if (store == null) {
            return;
        }
        for (VehicleInstance instance : store.instances()) {
            try {
                reconcileInstance(server, store, liveInstanceIds, instance);
            } catch (VirtualMachineError error) {
                throw error;
            } catch (Throwable failure) {
                logScanFailure(null, instance, failure);
            }
        }
    }

    private static void scanProxy(VehicleStore store, Entity entity, Set<UUID> liveInstanceIds,
                                  Set<UUID> seenInstanceIds, Set<UUID> seenActiveOwners) {
        if (entity.isRemoved()) {
            return;
        }
        UUID instanceId = ProxyTags.instanceOf(entity.entityTags());
        if (store == null || instanceId == null) {
            LOGGER.warn("Discarding proxy {} with no instance record", entity.getUUID());
            VehicleRuntimeRegistry.despawn(entity, ProxyRemovePayload.REASON_DESPAWN);
            return;
        }
        Optional<VehicleInstance> optional = store.instance(instanceId);
        if (optional.isEmpty()) {
            LOGGER.warn("Discarding orphan proxy {} (instance {} missing)", entity.getUUID(),
                    instanceId);
            VehicleRuntimeRegistry.despawn(entity, ProxyRemovePayload.REASON_DESPAWN);
            return;
        }
        VehicleInstance instance = optional.get();
        Optional<VehicleDefinition> definition =
                DefinitionManager.current().get(instance.definitionId());
        if (definition.isEmpty()) {
            LOGGER.warn("Discarding proxy {} (definition {} missing)", entity.getUUID(),
                    instance.definitionId());
            VehicleRuntimeRegistry.despawn(entity, ProxyRemovePayload.REASON_DESPAWN);
            return;
        }
        // A live proxy must never represent a stored/destroyed instance. This was the root
        // cause of the "stored but still rideable" zombie vehicle: an unloaded-chunk scan
        // marked it STORED, then the loaded entity was re-attached without a state check.
        if (instance.state() == InstanceState.STORED
                || instance.state() == InstanceState.DESTROYED) {
            LOGGER.warn("event=scan.zombie_proxy entity={} instance={} state={}",
                    entity.getUUID(), instanceId, instance.state());
            VehicleRuntimeRegistry.despawn(entity, ProxyRemovePayload.REASON_STORE);
            return;
        }
        if (!seenInstanceIds.add(instanceId)) {
            LOGGER.warn("event=scan.duplicate_proxy entity={} instance={} owner={}",
                    entity.getUUID(), instanceId, instance.owner());
            VehicleRuntimeRegistry.despawn(entity, ProxyRemovePayload.REASON_STORE);
            return;
        }
        if (!seenActiveOwners.add(instance.owner())) {
            LOGGER.warn("event=scan.multi_active_owner owner={} instance={} (iron rule 9)",
                    instance.owner(), instanceId);
            if (entity.level() instanceof ServerLevel level) {
                VehicleRuntimeRegistry.storeVehicle(level, instance);
            }
            return;
        }
        liveInstanceIds.add(instanceId);
        if (VehicleRuntimeRegistry.find(entity) == null) {
            VehicleRuntimeRegistry.attach(entity, instance, definition.get());
            LOGGER.info("Restored vehicle runtime for instance {} (owner {})",
                    instanceId, instance.owner());
        }
    }

    private static void reconcileInstance(MinecraftServer server, VehicleStore store,
                                          Set<UUID> liveInstanceIds,
                                          VehicleInstance instance) {
        if (instance.state() != InstanceState.ACTIVE
                && instance.state() != InstanceState.ACTIVE_DISABLED) {
            return;
        }
        if (liveInstanceIds.contains(instance.instanceId())) {
            return;
        }
        ServerLevel instanceLevel = resolveLevel(server, instance.dimension());
        if (instanceLevel == null) {
            // The dimension itself is unavailable: keep ACTIVE rather than destroying data.
            return;
        }
        int chunkX = Mth.floor(instance.x()) >> 4;
        int chunkZ = Mth.floor(instance.z()) >> 4;
        if (!instanceLevel.hasChunk(chunkX, chunkZ)) {
            // Chunk not loaded: an absent proxy is inconclusive. Reconcile only once the chunk
            // is loaded and the entity is genuinely gone (e.g. /kill or chunk data loss).
            return;
        }
        instance.setState(InstanceState.STORED);
        store.put(instance);
        LOGGER.info("Reconciled instance {} to STORED (proxy missing)", instance.instanceId());
    }

    private static void logScanFailure(Entity entity, VehicleInstance instance, Throwable failure) {
        UUID entityId = entity == null ? null : entity.getUUID();
        UUID instanceId = instance == null ? null : instance.instanceId();
        String key = "scan:" + (entityId != null ? entityId : instanceId);
        if (VehicleRuntimeRegistry.failureLogGate().markReported(key)) {
            LOGGER.error("event=runtime.scan_failed entity={} instance={} action=continue",
                    entityId, instanceId, failure);
        } else {
            LOGGER.debug("event=runtime.scan_failed entity={} instance={} repeat=true",
                    entityId, instanceId);
        }
    }

    private static ServerLevel resolveLevel(MinecraftServer server, String dimensionId) {
        if (server == null || dimensionId == null || dimensionId.isBlank()) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (dimensionId.equals(level.dimension().identifier().toString())) {
                return level;
            }
        }
        return null;
    }

    /**
     * Reconciles a failed runtime with the authoritative store. The instance is stored as
     * {@code STORED} (not deleted), every proxy for it is removed, and materials are never
     * refunded. This follows the same path as a normal GUI store operation.
     */
    static void cleanupIsolatedRuntime(VehicleRuntime runtime) {
        VehicleInstance instance = runtime.instance();
        ServerLevel level = null;
        try {
            Entity proxy = runtime.proxy();
            if (proxy != null && proxy.level() instanceof ServerLevel serverLevel) {
                level = serverLevel;
            }
        } catch (VirtualMachineError error) {
            throw error;
        } catch (Throwable failure) {
            LOGGER.error("event=runtime.isolate_failed instance={} def={} owner={} action=fallback",
                    instance.instanceId(), runtime.definition().id(), runtime.owner(), failure);
        }
        try {
            if (level != null) {
                VehicleRuntimeRegistry.storeVehicle(level, instance);
                MinecraftServer server = level.getServer();
                VehicleStore store = server == null ? null : VehicleStoreManager.get(server);
                if (store != null) {
                    store.setDirty();
                }
            } else {
                instance.setState(InstanceState.STORED);
                LOGGER.warn("event=runtime.isolate_unpersisted instance={} reason=no_server_level",
                        instance.instanceId());
            }
        } catch (VirtualMachineError error) {
            throw error;
        } catch (Throwable failure) {
            LOGGER.error("event=runtime.isolate_failed instance={} def={} owner={} action=fallback",
                    instance.instanceId(), runtime.definition().id(), runtime.owner(), failure);
            fallbackStoreRuntime(runtime);
        }
    }

    private static void fallbackStoreRuntime(VehicleRuntime runtime) {
        VehicleInstance instance = runtime.instance();
        try {
            Entity proxy = runtime.proxy();
            MinecraftServer server = proxy == null || proxy.level() == null
                    ? null : proxy.level().getServer();
            if (server != null) {
                Set<UUID> removed = new HashSet<>();
                for (Entity duplicate : findAllProxiesByInstance(server, instance.instanceId())) {
                    try {
                        VehicleRuntimeRegistry.removeStoredProxy(duplicate, removed);
                    } catch (VirtualMachineError error) {
                        throw error;
                    } catch (Throwable failure) {
                        LOGGER.error("event=runtime.isolate_proxy_failed instance={} entity={}",
                                instance.instanceId(), duplicate.getUUID(), failure);
                    }
                }
                VehicleStore store = VehicleStoreManager.get(server);
                if (store != null) {
                    instance.setState(InstanceState.STORED);
                    store.put(instance);
                    store.setDirty();
                    return;
                }
            }
            instance.setState(InstanceState.STORED);
            LOGGER.warn("event=runtime.isolate_unpersisted instance={} reason=no_vehicle_store",
                    instance.instanceId());
        } catch (VirtualMachineError error) {
            throw error;
        } catch (Throwable failure) {
            LOGGER.error("event=runtime.isolate_failed instance={} def={} owner={} action=unresolved",
                    instance.instanceId(), runtime.definition().id(), runtime.owner(), failure);
        }
    }
}
