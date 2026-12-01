package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FlyMeToTheMcooTest {
    @Test
    void exposesStableIdentifiers() {
        assertEquals("flymetothemcoo", FlyMeToTheMcoo.MOD_ID);
        assertEquals("2", FlyMeToTheMcoo.PROTOCOL_VERSION);
        assertEquals(2, FlyMeToTheMcoo.DEFINITION_SCHEMA_VERSION);
        assertEquals(1, FlyMeToTheMcoo.MODEL_FORMAT_VERSION);
    }
}