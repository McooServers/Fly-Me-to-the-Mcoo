package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlayerProfileTest {
    @Test
    void unlockSubmitAndClear() {
        PlayerProfile profile = new PlayerProfile(UUID.randomUUID());
        assertFalse(profile.isUnlocked("flymetothemcoo:bamboo_hopper"));
        profile.unlock("flymetothemcoo:bamboo_hopper");
        assertTrue(profile.isUnlocked("flymetothemcoo:bamboo_hopper"));

        profile.addSubmitted("flymetothemcoo:bamboo_hopper", "minecraft:bamboo", 5);
        profile.addSubmitted("flymetothemcoo:bamboo_hopper", "minecraft:bamboo", 3);
        assertEquals(8, profile.submittedCount("flymetothemcoo:bamboo_hopper", "minecraft:bamboo"));

        profile.setSubmitted("flymetothemcoo:bamboo_hopper", "minecraft:bamboo", 0);
        assertEquals(0, profile.submittedCount("flymetothemcoo:bamboo_hopper", "minecraft:bamboo"));

        profile.addSubmitted("flymetothemcoo:bamboo_hopper", "minecraft:string", 2);
        profile.clearCraftSlot("flymetothemcoo:bamboo_hopper");
        assertTrue(profile.submitted("flymetothemcoo:bamboo_hopper").isEmpty());
    }

    @Test
    void favoritesToggleAndAreClearedWithDefinition() {
        PlayerProfile profile = new PlayerProfile(UUID.randomUUID());
        assertFalse(profile.isFavorite("example:sky_hopper"));
        assertTrue(profile.toggleFavorite("example:sky_hopper"));
        assertTrue(profile.isFavorite("example:sky_hopper"));
        assertFalse(profile.toggleFavorite("example:sky_hopper"));
        assertFalse(profile.isFavorite("example:sky_hopper"));

        profile.setFavorite("example:sky_hopper", true);
        profile.unlock("example:sky_hopper");
        assertTrue(profile.removeDefinition("example:sky_hopper"));
        assertFalse(profile.isFavorite("example:sky_hopper"));
        assertFalse(profile.isUnlocked("example:sky_hopper"));
    }
}