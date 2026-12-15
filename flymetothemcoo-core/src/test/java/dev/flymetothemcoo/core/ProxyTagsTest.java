package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProxyTagsTest {
    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void recognizesProxyAndOwner() {
        Set<String> tags = Set.of(ProxyTags.PROXY, ProxyTags.TYPE_AIR, ProxyTags.ownerTag(OWNER));

        assertTrue(ProxyTags.isProxy(tags));
        assertTrue(ProxyTags.isAir(tags));
        assertTrue(ProxyTags.isOwner(tags, OWNER));
        assertFalse(ProxyTags.isOwner(tags, OTHER));
        assertFalse(ProxyTags.isAir(Set.of(ProxyTags.PROXY)));
    }

    @Test
    void proxyIgnoresPlayerExplosionAndProjectileDamageButNotGenericKill() {
        Set<String> ground = Set.of(ProxyTags.PROXY, ProxyTags.TYPE_GROUND);
        // Survival punch, creative punch, weapons, projectiles and explosions all arrive as a
        // regular damage source; none of them may destroy a managed proxy.
        assertTrue(ProxyTags.shouldIgnoreDamage(ground, false));
        assertTrue(ProxyTags.shouldIgnoreDamage(Set.of(ProxyTags.PROXY, ProxyTags.TYPE_AIR), false));
        // /kill remains available to operators.
        assertFalse(ProxyTags.shouldIgnoreDamage(ground, true));
        // Ordinary vanilla vehicles are untouched.
        assertFalse(ProxyTags.shouldIgnoreDamage(Set.of(ProxyTags.TYPE_GROUND), false));
        assertFalse(ProxyTags.shouldIgnoreDamage(Set.of(), false));
    }
}