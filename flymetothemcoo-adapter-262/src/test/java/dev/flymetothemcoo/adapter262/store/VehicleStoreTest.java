package dev.flymetothemcoo.adapter262.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.PlayerProfile;
import dev.flymetothemcoo.core.VehicleInstance;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class VehicleStoreTest {
    @Test
    void roundTripsAcrossRestart() {
        UUID owner = UUID.randomUUID();
        VehicleStore store = new VehicleStore();
        VehicleInstance instance = VehicleInstance.create("flymetothemcoo:bamboo_hopper", owner,
                100f, 50f, "minecraft:overworld", 1.5, 64.0, -3.5);
        instance.setState(InstanceState.ACTIVE);
        instance.setFuel(42f);
        instance.setHealth(77f);
        instance.setRotation(90f, 15f);
        store.put(instance);
        UUID instanceId = instance.instanceId();

        PlayerProfile profile = store.profile(owner);
        profile.unlock("flymetothemcoo:bamboo_hopper");
        profile.addSubmitted("flymetothemcoo:bamboo_hopper", "minecraft:bamboo", 10);

        Tag savedTag = VehicleStore.CODEC.encodeStart(NbtOps.INSTANCE, store).getOrThrow();
        VehicleStore loaded = VehicleStore.CODEC.parse(NbtOps.INSTANCE, savedTag).getOrThrow();

        assertEquals(1, loaded.instances().size());
        VehicleInstance restored = loaded.instance(instanceId).orElseThrow();
        assertEquals("flymetothemcoo:bamboo_hopper", restored.definitionId());
        assertEquals(owner, restored.owner());
        assertEquals(InstanceState.ACTIVE, restored.state());
        assertEquals(42f, restored.fuel(), 0.001f);
        assertEquals(77f, restored.health(), 0.001f);
        assertEquals(1.5, restored.x(), 0.001);
        assertEquals(64.0, restored.y(), 0.001);
        assertEquals(-3.5, restored.z(), 0.001);
        assertEquals(90f, restored.yaw(), 0.001f);
        assertEquals(15f, restored.pitch(), 0.001f);

        PlayerProfile restoredProfile = loaded.profileIfPresent(owner);
        assertNotNull(restoredProfile);
        assertTrue(restoredProfile.isUnlocked("flymetothemcoo:bamboo_hopper"));
        assertEquals(10, restoredProfile.submittedCount("flymetothemcoo:bamboo_hopper", "minecraft:bamboo"));
    }

    @Test
    void favoriteDefinitionsSurviveRoundTrip() {
        UUID owner = UUID.randomUUID();
        VehicleStore store = new VehicleStore();
        PlayerProfile profile = store.profile(owner);
        profile.setFavorite("example:sky_hopper", true);
        profile.setFavorite("example:ground_buggy", true);

        Tag savedTag = VehicleStore.CODEC.encodeStart(NbtOps.INSTANCE, store).getOrThrow();
        VehicleStore loaded = VehicleStore.CODEC.parse(NbtOps.INSTANCE, savedTag).getOrThrow();

        PlayerProfile restored = loaded.profileIfPresent(owner);
        assertNotNull(restored);
        assertTrue(restored.isFavorite("example:sky_hopper"));
        assertTrue(restored.isFavorite("example:ground_buggy"));
        assertEquals(2, restored.favorites().size());
    }
}