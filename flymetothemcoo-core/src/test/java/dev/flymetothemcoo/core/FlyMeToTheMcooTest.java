package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FlyMeToTheMcooTest {
    @Test
    void exposesStableIdentifiers() {
        assertEquals("flymetothemcoo", FlyMeToTheMcoo.MOD_ID);
        assertEquals("4", FlyMeToTheMcoo.PROTOCOL_VERSION);
        assertEquals(2, FlyMeToTheMcoo.DEFINITION_SCHEMA_VERSION);
        assertEquals(4, FlyMeToTheMcoo.SCHEMA_VERSION);
        assertEquals(3, FlyMeToTheMcoo.MODERN_SCHEMA_VERSION);
        assertEquals(1, FlyMeToTheMcoo.PACK_FORMAT_VERSION);
        assertEquals("4.0", FlyMeToTheMcoo.MIN_MODEL_FORMAT);
        assertEquals("4.10", FlyMeToTheMcoo.MAX_MODEL_FORMAT);
        assertEquals(1, FlyMeToTheMcoo.MODEL_FORMAT_VERSION);
    }
}