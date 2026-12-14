package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.server.VehicleCleanup.CleanupStats;
import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.core.PlayerProfile;
import dev.flymetothemcoo.core.VehicleInstance;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** D13 definition-removal purge: instances, craft slots, unlocks and favorites, never materials. */
class VehicleCleanupTest {
    @Test
    void removesOnlyTargetDefinitionAndClearsProfileStateWithoutRefund() {
        VehicleStore store = new VehicleStore();
        UUID owner = UUID.randomUUID();
        UUID otherOwner = UUID.randomUUID();
        VehicleInstance removed = VehicleInstance.create("example:removed", owner,
                100f, 50f, "minecraft:overworld", 0, 64, 0);
        VehicleInstance kept = VehicleInstance.create("example:kept", owner,
                100f, 50f, "minecraft:overworld", 4, 64, 4);
        VehicleInstance untouched = VehicleInstance.create("example:kept", otherOwner,
                100f, 50f, "minecraft:overworld", 8, 64, 8);
        store.put(removed);
        store.put(kept);
        store.put(untouched);

        PlayerProfile profile = store.profile(owner);
        profile.unlock("example:removed");
        profile.addSubmitted("example:removed", "minecraft:bamboo", 8);
        profile.setFavorite("example:removed", true);
        profile.unlock("example:kept");
        profile.addSubmitted("example:kept", "minecraft:iron_ingot", 2);
        profile.setFavorite("example:kept", true);
        PlayerProfile otherProfile = store.profile(otherOwner);
        otherProfile.unlock("example:kept");
        otherProfile.addSubmitted("example:kept", "minecraft:iron_ingot", 3);

        CleanupStats stats = VehicleCleanup.cleanupStore(store, Set.of("example:removed"));

        assertEquals(0, stats.dismounted());
        assertEquals(0, stats.proxiesRemoved());
        assertEquals(1, stats.instancesRemoved());
        assertEquals(1, stats.craftSlotsCleared());
        assertEquals(1, stats.unlocksRevoked());
        assertEquals(1, stats.favoritesCleared());
        assertTrue(store.instance(removed.instanceId()).isEmpty());
        assertTrue(store.instance(kept.instanceId()).isPresent());
        assertTrue(store.instance(untouched.instanceId()).isPresent());
        assertTrue(profile.submitted("example:removed").isEmpty());
        assertFalse(profile.isUnlocked("example:removed"));
        assertFalse(profile.isFavorite("example:removed"));
        assertEquals(2, profile.submittedCount("example:kept", "minecraft:iron_ingot"));
        assertTrue(profile.isUnlocked("example:kept"));
        assertTrue(profile.isFavorite("example:kept"));
        assertEquals(3, otherProfile.submittedCount("example:kept", "minecraft:iron_ingot"));
        assertTrue(otherProfile.isUnlocked("example:kept"));
    }

    @Test
    void emptyOrMissingInputIsANoOp() {
        VehicleStore store = new VehicleStore();
        UUID owner = UUID.randomUUID();
        VehicleInstance instance = VehicleInstance.create("example:kept", owner,
                100f, 50f, "minecraft:overworld", 0, 64, 0);
        store.put(instance);
        PlayerProfile profile = store.profile(owner);
        profile.unlock("example:kept");
        profile.addSubmitted("example:kept", "minecraft:bamboo", 4);
        profile.setFavorite("example:kept", true);

        assertEquals(new CleanupStats(0, 0, 0, 0, 0, 0),
                VehicleCleanup.cleanupStore(store, Set.of()));
        assertEquals(new CleanupStats(0, 0, 0, 0, 0, 0),
                VehicleCleanup.cleanupStore(store, null));
        assertEquals(new CleanupStats(0, 0, 0, 0, 0, 0),
                VehicleCleanup.cleanupStore(null, Set.of("example:kept")));

        assertTrue(store.instance(instance.instanceId()).isPresent());
        assertTrue(profile.isUnlocked("example:kept"));
        assertEquals(4, profile.submittedCount("example:kept", "minecraft:bamboo"));
        assertTrue(profile.isFavorite("example:kept"));
    }

    @Test
    void multipleRemovedDefinitionsAggregateAcrossStoresAndProfiles() {
        VehicleStore store = new VehicleStore();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        VehicleInstance one = VehicleInstance.create("example:one", first,
                100f, 50f, "minecraft:overworld", 0, 64, 0);
        VehicleInstance two = VehicleInstance.create("example:two", second,
                100f, 50f, "minecraft:overworld", 0, 64, 0);
        VehicleInstance survivor = VehicleInstance.create("example:three", first,
                100f, 50f, "minecraft:overworld", 0, 64, 0);
        store.put(one);
        store.put(two);
        store.put(survivor);
        PlayerProfile firstProfile = store.profile(first);
        firstProfile.unlock("example:one");
        firstProfile.addSubmitted("example:one", "minecraft:bamboo", 1);
        firstProfile.setFavorite("example:one", true);
        firstProfile.setFavorite("example:three", true);
        PlayerProfile secondProfile = store.profile(second);
        secondProfile.unlock("example:two");
        secondProfile.addSubmitted("example:two", "minecraft:coal", 5);

        CleanupStats stats = VehicleCleanup.cleanupStore(store,
                Set.of("example:one", "example:two"));

        assertEquals(2, stats.instancesRemoved());
        assertEquals(2, stats.craftSlotsCleared());
        assertEquals(2, stats.unlocksRevoked());
        assertEquals(1, stats.favoritesCleared());
        assertTrue(store.instance(one.instanceId()).isEmpty());
        assertTrue(store.instance(two.instanceId()).isEmpty());
        assertTrue(store.instance(survivor.instanceId()).isPresent());
        assertTrue(firstProfile.isFavorite("example:three"));
    }
}