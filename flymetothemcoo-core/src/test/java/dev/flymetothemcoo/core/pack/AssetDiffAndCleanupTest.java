package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.PlayerProfile;
import dev.flymetothemcoo.core.VehicleInstance;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AssetDiffAndCleanupTest {
    @Test
    void deltaSyncSendsZeroOnWarmHashHitAndOnlyChangedOnSinglePackEdit() {
        String hModelA = PackSecurity.sha256Hex("modelA");
        String hTexA = PackSecurity.sha256Hex("texA");
        String hModelB = PackSecurity.sha256Hex("modelB");
        String hTexB = PackSecurity.sha256Hex("texB");
        List<PackAssetRef> serverV1 = List.of(
                new PackAssetRef("p:a", PackAssetRef.KIND_MODEL, "a.bbmodel", hModelA, 10),
                new PackAssetRef("p:a", PackAssetRef.KIND_TEXTURE, "a.png", hTexA, 20),
                new PackAssetRef("p:b", PackAssetRef.KIND_MODEL, "b.bbmodel", hModelB, 30),
                new PackAssetRef("p:b", PackAssetRef.KIND_TEXTURE, "b.png", hTexB, 40));

        // Cold client: all 4 sent
        assertEquals(4, AssetDiff.computeMissing(serverV1, Set.of()).size());

        // Warm reconnect: 0 bytes sent
        Set<String> clientCache = Set.of(hModelA, hTexA, hModelB, hTexB);
        assertTrue(AssetDiff.computeMissing(serverV1, clientCache).isEmpty());

        // Single-pack texture edit: only new texture sent
        String hTexA2 = PackSecurity.sha256Hex("texA-v2");
        List<PackAssetRef> serverV2 = List.of(
                serverV1.get(0),
                new PackAssetRef("p:a", PackAssetRef.KIND_TEXTURE, "a.png", hTexA2, 22),
                serverV1.get(2),
                serverV1.get(3));
        List<PackAssetRef> delta = AssetDiff.computeMissing(serverV2, clientCache);
        assertEquals(1, delta.size());
        assertEquals(hTexA2, delta.get(0).sha256());
    }

    @Test
    void d13PurgeRemovesInstancesAndClearsCraftSlotsAndUnlocksForDeletedPackOnly() {
        UUID owner = UUID.randomUUID();
        VehicleInstance deletedInst = VehicleInstance.create("p:deleted", owner, 100, 100, "overworld", 0, 64, 0);
        deletedInst.setState(InstanceState.ACTIVE);
        VehicleInstance keptInst = VehicleInstance.create("p:kept", owner, 100, 100, "overworld", 5, 64, 5);
        keptInst.setState(InstanceState.STORED);

        PlayerProfile profile = new PlayerProfile(owner);
        profile.unlock("p:deleted");
        profile.addSubmitted("p:deleted", "minecraft:bamboo", 32);
        profile.unlock("p:kept");
        profile.addSubmitted("p:kept", "minecraft:iron_ingot", 4);

        PackCleanupPlan.Result result = PackCleanupPlan.purgeRemovedDefinitions(
                Set.of("p:deleted"),
                List.of(deletedInst, keptInst),
                List.of(profile));

        assertEquals(Set.of(deletedInst.instanceId()), result.instanceIdsToRemove());
        assertEquals(1, result.craftSlotsCleared());
        assertEquals(1, result.unlocksRevoked());
        assertFalse(profile.isUnlocked("p:deleted"));
        assertTrue(profile.submitted("p:deleted").isEmpty());
        assertTrue(profile.isUnlocked("p:kept"));
        assertEquals(4, profile.submittedCount("p:kept", "minecraft:iron_ingot"));
    }

    @Test
    void d13PurgeAlsoClearsFavoritesWithZeroRefund() {
        UUID owner = UUID.randomUUID();
        PlayerProfile profile = new PlayerProfile(owner);
        profile.unlock("p:deleted");
        profile.addSubmitted("p:deleted", "minecraft:bamboo", 32);
        profile.setFavorite("p:deleted", true);
        profile.setFavorite("p:kept", true);

        PackCleanupPlan.Result result = PackCleanupPlan.purgeRemovedDefinitions(
                Set.of("p:deleted"), List.of(), List.of(profile));

        assertEquals(1, result.craftSlotsCleared());
        assertEquals(1, result.unlocksRevoked());
        assertEquals(1, result.favoritesCleared());
        assertFalse(profile.isFavorite("p:deleted"));
        assertTrue(profile.isFavorite("p:kept"));
    }
}
