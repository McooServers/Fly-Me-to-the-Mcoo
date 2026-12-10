package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class PackLangAndCooldownTest {
    @Test
    void parsesFlatLangOverlayAndRejectsNonStringValues() {
        Map<String, String> parsed = PackLang.parse("""
                {"flymetothemcoo.vehicle.sky_hopper.name":"天空跳跃者","flymetothemcoo.result.ok":"OK"}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8), 8);
        assertEquals("天空跳跃者", parsed.get("flymetothemcoo.vehicle.sky_hopper.name"));

        assertThrows(IllegalArgumentException.class, () -> PackLang.parse(
                "{\"k\":1}".getBytes(java.nio.charset.StandardCharsets.UTF_8), 8));
        assertThrows(IllegalArgumentException.class, () -> PackLang.parse(
                "{\"k\":{\"nested\":\"value\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8), 8));
        assertThrows(IllegalArgumentException.class, () -> PackLang.parse(
                "{\"k\":\"v\",\"k\":\"v2\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8), 8));
    }

    @Test
    void resolvesLocaleWithEnglishAndAnyPackFallback() {
        Map<String, Map<String, String>> byLocale = Map.of(
                "zh_cn", Map.of("name.key", "中文名"),
                "en_us", Map.of("name.key", "English Name", "other.key", "Only EN"));

        assertEquals("中文名", PackLang.resolve(byLocale, "zh_cn", "name.key"));
        assertEquals("Only EN", PackLang.resolve(byLocale, "fr_fr", "other.key"));
        assertNull(PackLang.resolve(byLocale, "zh_cn", "missing.key"));
        assertNull(PackLang.resolve(null, "zh_cn", "name.key"));
        assertNull(PackLang.resolve(byLocale, "zh_cn", ""));
        assertEquals("中文名", PackLang.resolve(byLocale, "zh_cn", "name.key"));
    }

    @Test
    void cooldownGateEnforcesFiveSecondSyncRateLimit() {
        CooldownGate gate = CooldownGate.ofSeconds(5);
        long start = 1_000L;
        assertTrue(gate.tryAcquire(start));
        assertFalse(gate.tryAcquire(start + 4_999_999_999L));
        assertEquals(1L, gate.remainingNanos(start + 4_999_999_999L));
        assertTrue(gate.tryAcquire(start + 5_000_000_000L));
        gate.reset();
        assertTrue(gate.tryAcquire(start));
    }
}