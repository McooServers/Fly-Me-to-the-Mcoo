package dev.flymetothemcoo.adapter262.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.VehicleDefinition;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

/**
 * Guards the v4 {@code physics.engine_reaction_speed} block from the legacy {@code physics}
 * migration warning: modern-only physics must log zero {@code deprecated_field} events, while
 * legacy physics-property payloads keep warning.
 */
class DefinitionLoaderPhysicsWarningTest {
    @Test
    void modernPhysicsEngineReactionSpeedLogsNoDeprecatedWarning() {
        List<String> warnings = new ArrayList<>();
        VehicleDefinition definition = parse("""
                {
                  "schema_version": 4,
                  "id": "test:modern_physics",
                  "type": "AIR",
                  "repair": { "health_per_batch": 10.0 },
                  "physics": { "engine_reaction_speed": 72.0 }
                }
                """, warnings);

        assertEquals(72.0f, definition.engineReactionSpeed(), 0.001f);
        assertFalse(hasDeprecatedPhysicsWarning(warnings), warnings.toString());
    }

    @Test
    void legacyPhysicsPropertyKeysStillWarn() {
        List<String> warnings = new ArrayList<>();
        VehicleDefinition definition = parse("""
                {
                  "schema_version": 2,
                  "id": "test:legacy_physics",
                  "type": "AIR",
                  "physics": { "engineSpeed": 0.032, "rollFactor": 35.0 }
                }
                """, warnings);

        assertEquals(0.032f, definition.iaProperties().get(
                dev.flymetothemcoo.core.ia.VehicleStat.ENGINE_SPEED), 0.0001f);
        assertTrue(hasDeprecatedPhysicsWarning(warnings), warnings.toString());
    }

    @Test
    void modernPhysicsNextToPropertiesDoesNotClaimAPhysicsMigration() {
        List<String> warnings = new ArrayList<>();
        parse("""
                {
                  "schema_version": 2,
                  "id": "test:mixed_modern",
                  "type": "AIR",
                  "properties": { "engineSpeed": 0.025 },
                  "physics": { "engine_reaction_speed": 55.0 }
                }
                """, warnings);

        assertFalse(hasDeprecatedPhysicsWarning(warnings), warnings.toString());
    }

    @Test
    void legacyPhysicsNextToPropertiesKeepsBothMigrationWarnings() {
        List<String> warnings = new ArrayList<>();
        parse("""
                {
                  "schema_version": 2,
                  "id": "test:mixed_legacy",
                  "type": "AIR",
                  "properties": { "engineSpeed": 0.025 },
                  "physics": { "rollFactor": 35.0 }
                }
                """, warnings);

        assertTrue(hasDeprecatedPhysicsWarning(warnings), warnings.toString());
    }

    private static boolean hasDeprecatedPhysicsWarning(List<String> warnings) {
        return warnings.stream().anyMatch(message ->
                message.contains("deprecated_field") && message.contains("physics"));
    }

    private static VehicleDefinition parse(String json, List<String> warnings) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return DefinitionLoader.parseJsonObject(object, "test", false, capturingLogger(warnings));
    }

    /**
     * Minimal {@link Logger} proxy that records warn templates and their arguments. Avoids pulling
     * a logging backend into the unit-test classpath just to assert a warning is absent.
     */
    private static Logger capturingLogger(List<String> warnings) {
        return (Logger) Proxy.newProxyInstance(Logger.class.getClassLoader(),
                new Class<?>[] {Logger.class}, (proxy, method, args) -> {
                    if ("warn".equals(method.getName()) && args != null && args.length > 0) {
                        StringBuilder message = new StringBuilder(String.valueOf(args[0]));
                        for (int index = 1; index < args.length; index++) {
                            message.append(' ').append(args[index]);
                        }
                        warnings.add(message.toString());
                        return null;
                    }
                    if ("isWarnEnabled".equals(method.getName())) {
                        return true;
                    }
                    Class<?> returnType = method.getReturnType();
                    if (returnType == boolean.class) {
                        return false;
                    }
                    if (returnType == int.class) {
                        return 0;
                    }
                    if (returnType == long.class) {
                        return 0L;
                    }
                    return null;
                });
    }
}