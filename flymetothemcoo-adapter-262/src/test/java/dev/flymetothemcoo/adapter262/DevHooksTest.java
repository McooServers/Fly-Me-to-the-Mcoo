package dev.flymetothemcoo.adapter262;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class DevHooksTest {
    private static final String HOOK = "flymetothemcoo.testHook";

    @AfterEach
    void clearProperties() {
        System.clearProperty(DevHooks.GATE_PROPERTY);
        System.clearProperty(HOOK);
    }

    @Test
    void disabledWhenNoSystemPropertyIsPresent() {
        assertFalse(DevHooks.enabled());
        assertFalse(DevHooks.flag(HOOK));
        assertEquals(42, DevHooks.intValue(HOOK, 42));
    }

    @Test
    void perHookPropertyAloneDoesNotEnableTheHook() {
        System.setProperty(HOOK, "true");

        assertFalse(DevHooks.flag(HOOK));
    }

    @Test
    void globalGateAloneDoesNotEnableAPerHookProperty() {
        System.setProperty(DevHooks.GATE_PROPERTY, "true");

        assertTrue(DevHooks.enabled());
        assertFalse(DevHooks.flag(HOOK));
    }

    @Test
    void globalGateAndPerHookPropertyEnableTheHook() {
        System.setProperty(DevHooks.GATE_PROPERTY, "true");
        System.setProperty(HOOK, "true");

        assertTrue(DevHooks.flag(HOOK));
    }

    @Test
    void explicitFalseGateWinsOverAPerHookProperty() {
        System.setProperty(DevHooks.GATE_PROPERTY, "false");
        System.setProperty(HOOK, "true");

        assertFalse(DevHooks.enabled());
        assertFalse(DevHooks.flag(HOOK));
    }

    @Test
    void integerHooksAreGatedAndFallBackOnInvalidValues() {
        System.setProperty(HOOK, "7");

        assertEquals(3, DevHooks.intValue(HOOK, 3));

        System.setProperty(DevHooks.GATE_PROPERTY, "true");
        assertEquals(7, DevHooks.intValue(HOOK, 3));

        System.setProperty(HOOK, "not-a-number");
        assertEquals(3, DevHooks.intValue(HOOK, 3));

        System.setProperty(HOOK, "  ");
        assertEquals(3, DevHooks.intValue(HOOK, 3));
    }
}