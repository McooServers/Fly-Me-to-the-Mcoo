package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProxyModelRegistryTest {
    @Test
    void bindsMultipleDefinitionsToSameProxyTypeIndependently() {
        ProxyModelRegistry registry = new ProxyModelRegistry();
        registry.bind(101, "flymetothemcoo:bamboo_hopper", "bamboo_hopper.bbmodel");
        registry.bind(102, "flymetothemcoo:biplane", "biplane.bbmodel");

        assertEquals(2, registry.size());
        assertEquals("bamboo_hopper.bbmodel",
                registry.resolveModelFile(101, id -> null, file -> true).orElseThrow());
        assertEquals("biplane.bbmodel",
                registry.resolveModelFile(102, id -> null, file -> true).orElseThrow());
        assertEquals("flymetothemcoo:biplane", registry.definitionOf(102).orElseThrow());
    }

    @Test
    void overwritesExistingBindingCleanly() {
        ProxyModelRegistry registry = new ProxyModelRegistry();
        registry.bind(101, "flymetothemcoo:bamboo_hopper", "bamboo_hopper.bbmodel");
        registry.bind(101, "flymetothemcoo:biplane", "biplane.bbmodel");

        assertEquals(1, registry.size());
        assertEquals("flymetothemcoo:biplane", registry.definitionOf(101).orElseThrow());
        assertEquals("biplane.bbmodel",
                registry.resolveModelFile(101, id -> null, file -> true).orElseThrow());
    }

    @Test
    void unbindAndClearTriggerSafeFallback() {
        ProxyModelRegistry registry = new ProxyModelRegistry();
        registry.bind(101, "flymetothemcoo:bamboo_hopper", "bamboo_hopper.bbmodel");
        registry.bind(102, "flymetothemcoo:biplane", "biplane.bbmodel");

        assertTrue(registry.unbind(101));
        assertFalse(registry.unbind(101));
        assertFalse(registry.isBound(101));
        assertTrue(registry.resolveModelFile(101, id -> null, file -> true).isEmpty());
        assertTrue(registry.resolveModelFile(102, id -> null, file -> true).isPresent());

        registry.clear();
        assertEquals(0, registry.size());
        assertTrue(registry.resolveModelFile(102, id -> null, file -> true).isEmpty());
    }

    @Test
    void unavailableModelOrUnsafePathFallsBackSafely() {
        ProxyModelRegistry registry = new ProxyModelRegistry();
        Set<String> available = Set.of("bamboo_hopper.bbmodel");
        Map<String, String> defs = Map.of("flymetothemcoo:bamboo_hopper", "bamboo_hopper.bbmodel");

        // Fallback lookup when modelFile omitted
        registry.bind(201, "flymetothemcoo:bamboo_hopper", "");
        assertEquals("bamboo_hopper.bbmodel",
                registry.resolveModelFile(201, defs::get, available::contains).orElseThrow());

        // Unavailable model -> empty (fallback to vanilla entity)
        registry.bind(202, "flymetothemcoo:biplane", "biplane.bbmodel");
        assertTrue(registry.resolveModelFile(202, defs::get, available::contains).isEmpty());

        // Path traversal -> empty
        registry.bind(203, "flymetothemcoo:evil", "../evil.bbmodel");
        assertTrue(registry.resolveModelFile(203, defs::get, file -> true).isEmpty());
        registry.bind(204, "flymetothemcoo:evil2", "sub/evil.bbmodel");
        assertTrue(registry.resolveModelFile(204, defs::get, file -> true).isEmpty());

        // Blank definition ignored
        registry.bind(205, "   ", "bamboo_hopper.bbmodel");
        assertFalse(registry.isBound(205));
        assertTrue(registry.resolveModelFile(999, defs::get, file -> true).isEmpty());
    }
}
