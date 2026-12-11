package dev.flymetothemcoo.adapter262.proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpearDismountGuardTest {
    @Test
    void spearDismountIsBlockedOnlyForPlayersRidingAManagedProxy() {
        assertFalse(SpearDismountGuard.allowSpearDismount(true, true),
                "a spear must not knock a player off a FlyMe proxy");
        assertTrue(SpearDismountGuard.allowSpearDismount(true, false),
                "vanilla mobs/vehicles keep the vanilla spear dismount");
        assertTrue(SpearDismountGuard.allowSpearDismount(false, true),
                "non-player entities must not be protected by the player-only guard");
        assertTrue(SpearDismountGuard.allowSpearDismount(false, false));
    }
}