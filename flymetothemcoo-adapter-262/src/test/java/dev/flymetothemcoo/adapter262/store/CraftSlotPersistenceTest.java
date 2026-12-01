package dev.flymetothemcoo.adapter262.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import dev.flymetothemcoo.core.PlayerProfile;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class CraftSlotPersistenceTest {
    @Test
    void submittedCraftSlotSurvivesRoundTrip() {
        UUID owner = UUID.randomUUID();
        VehicleStore store = new VehicleStore();
        PlayerProfile profile = store.profile(owner);
        profile.unlock("flymetothemcoo:bamboo_hopper");
        profile.addSubmitted("flymetothemcoo:bamboo_hopper", "minecraft:bamboo", 64);

        Tag tag = VehicleStore.CODEC.encodeStart(NbtOps.INSTANCE, store).getOrThrow();
        VehicleStore loaded = VehicleStore.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        PlayerProfile restored = loaded.profileIfPresent(owner);
        assertNotNull(restored);
        assertEquals(64, restored.submittedCount("flymetothemcoo:bamboo_hopper", "minecraft:bamboo"));
        assertEquals(64, restored.craftSlots().get("flymetothemcoo:bamboo_hopper").get("minecraft:bamboo"));
        assertFalse(restored.craftSlots().isEmpty());
    }
}