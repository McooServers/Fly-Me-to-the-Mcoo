package dev.flymetothemcoo.adapter262.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProxyRenderDistanceTest {
    @Test
    void proxiesUseTwelveChunksAndVanillaEntitiesKeepTheirRegisteredRange() {
        assertEquals(192, ProxyRenderDistance.BLOCKS);
        assertEquals(192, ProxyRenderDistance.trackingRange(true, 80));
        // A vanilla range that is already larger must never be reduced by the platform.
        assertEquals(512, ProxyRenderDistance.trackingRange(true, 512));
        assertEquals(80, ProxyRenderDistance.trackingRange(false, 80));
        assertEquals(0, ProxyRenderDistance.trackingRange(false, 0));
    }

    @Test
    void proxyRenderCullStopsExactlyAtOneHundredNinetyTwoBlocks() {
        assertTrue(ProxyRenderDistance.shouldRenderProxy(0.0));
        assertTrue(ProxyRenderDistance.shouldRenderProxy(191.99 * 191.99));
        assertTrue(ProxyRenderDistance.shouldRenderProxy(192.0 * 192.0));
        assertFalse(ProxyRenderDistance.shouldRenderProxy(192.01 * 192.01));
        assertFalse(ProxyRenderDistance.shouldRenderProxy(256.0 * 256.0));
    }
}