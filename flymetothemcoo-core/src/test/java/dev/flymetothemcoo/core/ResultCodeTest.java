package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ResultCodeTest {
    @Test
    void exposesExactlyTheTwentyOneSpecValuesInWireOrder() {
        String[] expected = {
                "OK", "UNKNOWN_DEFINITION", "UNKNOWN_INSTANCE", "NOT_OWNER", "LOCKED",
                "INSUFFICIENT_XP", "MATERIALS_INCOMPLETE", "MATERIALS_MISSING", "MAX_OWNED",
                "ALREADY_ACTIVE", "NOT_ACTIVE", "AIRBORNE", "NO_SPACE", "FUEL_FULL",
                "FUEL_NOT_ACCEPTED", "HEALTH_FULL", "RATE_LIMITED", "REPLAY_REJECTED",
                "PROTOCOL_REJECTED", "INVALID_REQUEST", "DIMENSION_NOT_ALLOWED"};
        assertEquals(21, ResultCode.values().length);
        assertEquals(Arrays.asList(expected),
                Arrays.stream(ResultCode.values()).map(Enum::name).toList());
    }

    @Test
    void messageKeysAreLowercaseAndLocaleStable() {
        assertEquals("flymetothemcoo.result.ok", ResultCode.OK.messageKey());
        assertEquals("flymetothemcoo.result.materials_missing",
                ResultCode.MATERIALS_MISSING.messageKey());
        assertEquals("flymetothemcoo.result.fuel_not_accepted",
                ResultCode.FUEL_NOT_ACCEPTED.messageKey());
        assertEquals("flymetothemcoo.result.invalid_request",
                ResultCode.INVALID_REQUEST.messageKey());
        assertEquals("flymetothemcoo.result.dimension_not_allowed",
                ResultCode.DIMENSION_NOT_ALLOWED.messageKey());
    }

    @Test
    void parsesNamesDefensively() {
        assertEquals(ResultCode.REPLAY_REJECTED, ResultCode.byName("REPLAY_REJECTED"));
        assertEquals(ResultCode.INVALID_REQUEST, ResultCode.byName("NOT_A_RESULT"));
        assertEquals(ResultCode.INVALID_REQUEST, ResultCode.byName(""));
        assertEquals(ResultCode.INVALID_REQUEST, ResultCode.byName(null));
        assertTrue(ResultCode.OK.isOk());
        for (ResultCode code : ResultCode.values()) {
            if (code != ResultCode.OK) {
                assertFalse(code.isOk());
            }
        }
    }
}