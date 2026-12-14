package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyRemovePayload;
import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.adapter262.store.VehicleStoreManager;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ProxyTags;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.pack.PackCleanupPlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * D13 authoritative cleanup for definitions removed during hot reload: safely dismounts riders,
 * discards live proxy entities (notifying clients via ProxyRemovePayload), removes owned instances
 * and clears craft slots/unlocks from {@link VehicleStore} without refunding materials.
 */
public final class VehicleCleanup {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/d13");

    private VehicleCleanup() {
    }

    public record CleanupStats(
            int dismounted,
            int proxiesRemoved,
            int instancesRemoved,
            int craftSlotsCleared,
            int unlocksRevoked,
            int favoritesCleared) {
    }

    public static CleanupStats cleanupRemovedDefinitions(MinecraftServer server, Set<String> removedDefIds) {
        if (server == null || removedDefIds == null || removedDefIds.isEmpty()) {
            return new CleanupStats(0, 0, 0, 0, 0, 0);
        }
        VehicleStore store = VehicleStoreManager.get(server);
        int dismounted = 0;
        int proxiesRemoved = 0;

        for (ServerLevel level : server.getAllLevels()) {
            List<Entity> matches = new ArrayList<>();
            for (Entity entity : level.getAllEntities()) {
                if (!ProxyTags.isProxy(entity.entityTags())) {
                    continue;
                }
                String defId = resolveDefinitionId(entity, store);
                if (defId != null && removedDefIds.contains(defId)) {
                    matches.add(entity);
                }
            }
            for (Entity proxy : matches) {
                Entity passenger = proxy.getFirstPassenger();
                if (passenger != null) {
                    passenger.stopRiding();
                    passenger.resetFallDistance();
                    dismounted++;
                }
                VehicleRuntimeRegistry.despawn(proxy, ProxyRemovePayload.REASON_D13);
                proxiesRemoved++;
            }
        }

        CleanupStats storeStats = cleanupStore(store, removedDefIds);
        int instancesRemoved = storeStats.instancesRemoved();
        int craftSlotsCleared = storeStats.craftSlotsCleared();
        int unlocksRevoked = storeStats.unlocksRevoked();
        int favoritesCleared = storeStats.favoritesCleared();

        CleanupStats stats = new CleanupStats(dismounted, proxiesRemoved, instancesRemoved,
                craftSlotsCleared, unlocksRevoked, favoritesCleared);
        LOGGER.info("[d13] Purged removed definition(s) {}: dismounted={}, proxiesRemoved={}, instancesRemoved={}, "
                        + "craftSlotsCleared={}, unlocksRevoked={}, favoritesCleared={}",
                removedDefIds, dismounted, proxiesRemoved, instancesRemoved, craftSlotsCleared,
                unlocksRevoked, favoritesCleared);
        return stats;
    }

    /**
     * Store-side D13 purge, split from the live-entity walk so it can be exercised without a
     * minecraft server. It removes owned instances and clears craft slots, unlocks and favorites
     * for the removed definition ids without refunding any materials.
     */
    static CleanupStats cleanupStore(VehicleStore store, Set<String> removedDefIds) {
        if (store == null || removedDefIds == null || removedDefIds.isEmpty()) {
            return new CleanupStats(0, 0, 0, 0, 0, 0);
        }
        PackCleanupPlan.Result result = PackCleanupPlan.purgeRemovedDefinitions(
                removedDefIds, store.instances(), store.profiles());
        int instancesRemoved = 0;
        for (UUID instanceId : result.instanceIdsToRemove()) {
            store.remove(instanceId);
            instancesRemoved++;
        }
        store.setDirty();
        return new CleanupStats(0, 0, instancesRemoved, result.craftSlotsCleared(),
                result.unlocksRevoked(), result.favoritesCleared());
    }

    private static String resolveDefinitionId(Entity proxy, VehicleStore store) {
        VehicleRuntime runtime = VehicleRuntimeRegistry.find(proxy);
        if (runtime != null) {
            return runtime.definition().id();
        }
        if (store != null) {
            UUID instanceId = ProxyTags.instanceOf(proxy.entityTags());
            if (instanceId != null) {
                VehicleInstance instance = store.instance(instanceId).orElse(null);
                if (instance != null) {
                    return instance.definitionId();
                }
            }
        }
        return null;
    }
}
