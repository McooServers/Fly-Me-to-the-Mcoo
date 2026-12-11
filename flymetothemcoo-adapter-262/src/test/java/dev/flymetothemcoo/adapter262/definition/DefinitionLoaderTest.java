package dev.flymetothemcoo.adapter262.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.VehicleDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Schema v3 additions: per-vehicle allowed dimensions and distance-based fuel declarations. */
class DefinitionLoaderTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("DefinitionLoaderTest");

    @Test
    void allowedDimensionsDefaultsToOverworldWhenOmitted() {
        VehicleDefinition definition = parse("{\"id\":\"test:default\"}");

        assertEquals(List.of("minecraft:overworld"), definition.allowedDimensions());
        assertEquals(VehicleDefinition.DEFAULT_ALLOWED_DIMENSIONS,
                definition.allowedDimensions());
        assertTrue(definition.isDimensionAllowed("minecraft:overworld"));
        assertTrue(definition.isDimensionAllowed("Overworld"));
        assertFalse(definition.isDimensionAllowed("minecraft:the_nether"));
        assertFalse(definition.isDimensionAllowed(""));
        assertFalse(definition.isDimensionAllowed(null));
    }

    @Test
    void allowedDimensionsAcceptsSingleStringAndShorthandArrays() {
        VehicleDefinition single = parse("""
                {"id":"test:single","limits":{"allowed_dimensions":"overworld"}}
                """);
        assertEquals(List.of("minecraft:overworld"), single.allowedDimensions());

        VehicleDefinition multi = parse("""
                {"id":"test:multi","limits":{"allowed_dimensions":["overworld","the_nether","end"]}}
                """);
        assertEquals(List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"),
                multi.allowedDimensions());
        assertTrue(multi.isDimensionAllowed("nether"));
        assertTrue(multi.isDimensionAllowed("minecraft:the_end"));
        assertFalse(multi.isDimensionAllowed("minecraft:overworld_custom"));
        assertFalse(multi.isDimensionAllowed("minecraft:.."));
    }

    @Test
    void allowedDimensionsFallsBackToTopLevelAndDeduplicates() {
        VehicleDefinition topLevel = parse("""
                {"id":"test:top","allowed_dimensions":["minecraft:overworld","overworld","OVERWORLD"]}
                """);
        assertEquals(List.of("minecraft:overworld"), topLevel.allowedDimensions());
    }

    @Test
    void invalidAllowedDimensionsAreRejectedWithLimitsInvalid() {
        assertLimitsInvalid("""
                {"id":"test:empty","limits":{"allowed_dimensions":[]}}
                """);
        assertLimitsInvalid("""
                {"id":"test:number","limits":{"allowed_dimensions":[1]}}
                """);
        assertLimitsInvalid("""
                {"id":"test:object","limits":{"allowed_dimensions":{"id":"minecraft:overworld"}}}
                """);
        assertLimitsInvalid("""
                {"id":"test:traversal","limits":{"allowed_dimensions":["minecraft:.."]}}
                """);
        assertLimitsInvalid("""
                {"id":"test:nosep","limits":{"allowed_dimensions":["overworldish"]}}
                """);
    }

    @Test
    void distanceFuelParsesForStrictPacksWithoutLegacyConsumption() {
        VehicleDefinition definition = parseStrict(strictPackJson());
        assertEquals(150f, definition.fuelCapacity(), 0.001f);
        assertEquals(30f, definition.blocksPerFuel(), 0.001f);
        assertEquals(1.0f, definition.fuelItems().get(0).fuelValue(), 0.001f);
        assertEquals(List.of("minecraft:overworld", "minecraft:the_nether"),
                definition.allowedDimensions());
    }

    @Test
    void blocksPerFuelDefaultsToFortyOnlyWhenConsumptionIsAlsoOmitted() {
        VehicleDefinition modern = parse("""
                {"id":"test:modern","fuel_system":{"enabled":true}}
                """);
        assertEquals(40f, modern.blocksPerFuel(), 0.001f);

        VehicleDefinition legacy = parse("""
                {"id":"test:legacy","fuel_system":{"enabled":true,"consumption":1.5}}
                """);
        assertEquals(0f, legacy.blocksPerFuel(), 0.001f);
    }

    @Test
    void collisionLimitsParseDefaultsAliasAndRejectInvalidValues() {
        VehicleDefinition defaults = parse("{\"id\":\"test:collision_defaults\"}");
        assertEquals(VehicleDefinition.DEFAULT_COLLISION_SAFE_SPEED,
                defaults.collisionSafeSpeed(), 0.0001f);
        assertEquals(VehicleDefinition.DEFAULT_COLLISION_DAMAGE_SCALE,
                defaults.collisionDamageScale(), 0.0001f);

        VehicleDefinition limits = parse("""
                {"id":"test:collision_limits","limits":{
                 "collision_safe_speed":7.0,"collision_damage_scale":2.5}}
                """);
        assertEquals(7.0f, limits.collisionSafeSpeed(), 0.0001f);
        assertEquals(2.5f, limits.collisionDamageScale(), 0.0001f);

        VehicleDefinition alias = parse("""
                {"id":"test:collision_alias","collision":{"safe_speed":6.0,"damage_scale":4.0}}
                """);
        assertEquals(6.0f, alias.collisionSafeSpeed(), 0.0001f);
        assertEquals(4.0f, alias.collisionDamageScale(), 0.0001f);

        // limits.* wins over the alias section when both are present.
        VehicleDefinition mixed = parse("""
                {"id":"test:collision_mixed","limits":{"collision_safe_speed":9.0},
                 "collision":{"safe_speed":1.0,"damage_scale":5.0}}
                """);
        assertEquals(9.0f, mixed.collisionSafeSpeed(), 0.0001f);
        assertEquals(5.0f, mixed.collisionDamageScale(), 0.0001f);

        VehicleDefinition zero = parse("""
                {"id":"test:collision_zero","limits":{
                 "collision_safe_speed":0,"collision_damage_scale":0}}
                """);
        assertEquals(0f, zero.collisionSafeSpeed(), 0.0001f);
        assertEquals(0f, zero.collisionDamageScale(), 0.0001f);

        assertLimitsInvalid("""
                {"id":"test:collision_negative_speed","limits":{"collision_safe_speed":-1}}
                """);
        assertLimitsInvalid("""
                {"id":"test:collision_negative_scale","limits":{"collision_damage_scale":-0.5}}
                """);
        assertLimitsInvalid("""
                {"id":"test:collision_string","limits":{"collision_safe_speed":"fast"}}
                """);
        assertLimitsInvalid("""
                {"id":"test:collision_alias_negative","collision":{"safe_speed":-3}}
                """);
        assertLimitsInvalid("""
                {"id":"test:collision_alias_not_object","collision":5}
                """);
    }

    @Test
    void invalidBlocksPerFuelIsRejected() {
        assertFuelInvalid("""
                {"id":"test:zero","fuel_system":{"enabled":true,"blocks_per_fuel":0}}
                """);
        assertFuelInvalid("""
                {"id":"test:negative","fuel_system":{"enabled":true,"blocks_per_fuel":-3}}
                """);
    }

    @Test
    void explicitFuelValueDefaultsToOneAndNonPositiveIsRejected() {
        VehicleDefinition definition = parse("""
                {"id":"test:fuel","fuel_system":{"enabled":true,
                 "accepted":[{"item":"minecraft:coal","count":1},
                             {"item":"minecraft:charcoal","count":1,"fuel_value":4.0}]}}
                """);
        assertEquals(1.0f, definition.fuelItems().get(0).fuelValue(), 0.001f);
        assertEquals(4.0f, definition.fuelItems().get(1).fuelValue(), 0.001f);

        assertFuelInvalid("""
                {"id":"test:fuelzero","fuel_system":{"enabled":true,
                 "accepted":[{"item":"minecraft:coal","count":1,"fuel_value":0}]}}
                """);
    }

    @Test
    void trailsParseWithTypeDefaultsAndClamps() {
        VehicleDefinition air = parse("""
                {"id":"test:trail_air","type":"AIR","trails":[{"x":1.5,"y":-0.5,"z":-2.0}]}
                """);
        assertEquals(1, air.trails().size());
        var emitter = air.trails().get(0);
        assertEquals(1.5f, emitter.x(), 0.001f);
        assertEquals(-0.5f, emitter.y(), 0.001f);
        assertEquals(-2.0f, emitter.z(), 0.001f);
        assertEquals(4.0f, emitter.minSpeed(), 0.001f);
        assertEquals(1, emitter.interval());
        assertEquals(20, emitter.lifetime());
        assertEquals(0.04f, emitter.spread(), 0.001f);

        VehicleDefinition ground = parse("""
                {"id":"test:trail_ground","type":"GROUND","trails":[
                  {"x":0,"y":0,"z":0,"min_speed":3.5,"interval":99,"lifetime":500,"spread":2.0}
                ]}
                """);
        var clamped = ground.trails().get(0);
        assertEquals(3.5f, clamped.minSpeed(), 0.001f);
        assertEquals(20, clamped.interval());
        assertEquals(100, clamped.lifetime());
        assertEquals(1.0f, clamped.spread(), 0.001f);

        VehicleDefinition groundDefault = parse("""
                {"id":"test:trail_ground_default","type":"GROUND",
                 "trails":[{"x":0,"y":0,"z":0}]}
                """);
        assertEquals(2.0f, groundDefault.trails().get(0).minSpeed(), 0.001f);
    }

    @Test
    void trailsAcceptIaLengthAndIgnoreHarmlessVisualKeys() {
        VehicleDefinition definition = parse("""
                {"id":"test:trail_ia","type":"AIR","trails":[
                  {"x":1,"y":2,"z":3,"length":40,"size":0.5,"rotate":true,"gray":false}
                ]}
                """);
        assertEquals(1, definition.trails().size());
        assertEquals(20, definition.trails().get(0).lifetime());
    }

    @Test
    void invalidTrailsAreRejectedWithTrailsInvalid() {
        assertTrailsInvalid("""
                {"id":"test:trails_object","trails":{}}
                """);
        assertTrailsInvalid("""
                {"id":"test:trails_entry","trails":[1]}
                """);
        assertTrailsInvalid("""
                {"id":"test:trails_x","trails":[{"x":"one","y":0,"z":0}]}
                """);
        assertTrailsInvalid("""
                {"id":"test:trails_missing","trails":[{"y":0,"z":0}]}
                """);
        assertTrailsInvalid("""
                {"id":"test:trails_neg","trails":[{"x":0,"y":0,"z":0,"min_speed":-1}]}
                """);
        assertTrailsInvalid("""
                {"id":"test:trails_spread","trails":[{"x":0,"y":0,"z":0,"spread":-0.1}]}
                """);
        assertTrailsInvalid("""
                {"id":"test:trails_lifetime","trails":[{"x":0,"y":0,"z":0,"lifetime":-1}]}
                """);
        StringBuilder many = new StringBuilder("{\"id\":\"test:trails_many\",\"trails\":[");
        for (int i = 0; i < 17; i++) {
            if (i > 0) {
                many.append(',');
            }
            many.append("{\"x\":0,\"y\":0,\"z\":0}");
        }
        many.append("]}");
        assertTrailsInvalid(many.toString());
    }

    @Test
    void soundDefaultsFollowFlightProfileWithoutVehicleIds() {
        VehicleDefinition airplane = parse("""
                {"id":"test:sound_airplane","type":"AIR","flight_profile":"AIRPLANE"}
                """);
        assertEquals("propeller", airplane.sound().engineSound());
        assertEquals("engine_start", airplane.sound().engineStartSound());
        assertEquals(0.35f, airplane.sound().volume(), 0.001f);
        assertEquals(1.0f, airplane.sound().pitch(), 0.001f);
        assertFalse(airplane.sound().silent());

        VehicleDefinition airship = parse("""
                {"id":"test:sound_airship","type":"AIR","flight_profile":"AIRSHIP"}
                """);
        assertEquals("propeller_small", airship.sound().engineSound());
        assertEquals("engine_start", airship.sound().engineStartSound());

        VehicleDefinition rotorcraft = parse("""
                {"id":"test:sound_rotor","type":"AIR","flight_profile":"ROTORCRAFT"}
                """);
        assertEquals("woosh", rotorcraft.sound().engineSound());
        assertEquals("woosh", rotorcraft.sound().engineStartSound());

        VehicleDefinition quadcopter = parse("""
                {"id":"test:sound_quad","type":"AIR","flight_profile":"QUADCOPTER"}
                """);
        assertEquals("propeller_tiny", quadcopter.sound().engineSound());
        assertEquals("engine_start", quadcopter.sound().engineStartSound());

        VehicleDefinition ground = parse("""
                {"id":"test:sound_ground","type":"GROUND"}
                """);
        assertEquals("propeller_small", ground.sound().engineSound());
        assertEquals("engine_start", ground.sound().engineStartSound());
        assertEquals(0.30f, ground.sound().volume(), 0.001f);
        assertEquals(0.85f, ground.sound().pitch(), 0.001f);
    }

    @Test
    void soundBlockOverridesPresetsRangesAndSupportsSilence() {
        VehicleDefinition custom = parse("""
                {"id":"test:sound_custom","type":"AIR","sound":{
                  "engine":"warship","engine_start":"","volume":2.0,"pitch":0.25}}
                """);
        assertEquals("warship", custom.sound().engineSound());
        assertEquals("", custom.sound().engineStartSound());
        assertEquals(2.0f, custom.sound().volume(), 0.001f);
        assertEquals(0.25f, custom.sound().pitch(), 0.001f);
        assertFalse(custom.sound().silent());

        VehicleDefinition silent = parse("""
                {"id":"test:sound_silent","type":"AIR","sound":{
                  "engine":"","engine_start":""}}
                """);
        assertTrue(silent.sound().silent());

        VehicleDefinition partial = parse("""
                {"id":"test:sound_partial","type":"AIR","sound":{"engine":""}}
                """);
        assertEquals("engine_start", partial.sound().engineStartSound());
        assertEquals(0.35f, partial.sound().volume(), 0.001f);

        VehicleDefinition uppercase = parse("""
                {"id":"test:sound_case","type":"AIR","sound":{"engine":"PROPELLER_TINY"}}
                """);
        assertEquals("propeller_tiny", uppercase.sound().engineSound());
    }

    @Test
    void invalidSoundValuesAreRejectedWithSoundInvalid() {
        assertSoundInvalid("""
                {"id":"test:sound_preset","sound":{"engine":"jet_turbine"}}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_start","sound":{"engine_start":"not_a_preset"}}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_volume_high","sound":{"volume":2.5}}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_volume_negative","sound":{"volume":-0.1}}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_pitch_low","sound":{"pitch":0.1}}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_pitch_high","sound":{"pitch":2.1}}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_string","sound":{"engine":5}}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_nan","sound":{"pitch":"1.0"}}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_not_object","sound":5}
                """);
        assertSoundInvalid("""
                {"id":"test:sound_array","sound":[]}
                """);
    }

    private static void assertSoundInvalid(String json) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> parse(json));
        assertTrue(error.getMessage().startsWith("SOUND_INVALID:"), error.getMessage());
    }

    private static void assertTrailsInvalid(String json) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> parse(json));
        assertTrue(error.getMessage().startsWith("TRAILS_INVALID:"), error.getMessage());
    }

    private static String strictPackJson() {
        return """
                {
                  "schema_version": 3,
                  "id": "test:strict",
                  "type": "AIR",
                  "author": "Test Author",
                  "license": "GPL-3.0-only",
                  "model": { "file": "model.bbmodel" },
                  "proxy": { "baby": true },
                  "research": { "levels": 1 },
                  "craft": { "materials": [ { "item": "minecraft:bamboo", "count": 1 } ] },
                  "repair": {
                    "materials": [ { "item": "minecraft:bamboo", "count": 1 } ],
                    "health_per_batch": 10.0
                  },
                  "fuel_system": {
                    "enabled": true,
                    "capacity": 150.0,
                    "blocks_per_fuel": 30.0,
                    "accepted": [ { "item": "minecraft:coal", "count": 1 } ]
                  },
                  "limits": {
                    "allowed_dimensions": [ "minecraft:overworld", "minecraft:the_nether" ]
                  }
                }
                """;
    }

    private static VehicleDefinition parse(String json) {
        return DefinitionLoader.parseJsonObject(parseObject(json), "test", false, LOGGER);
    }

    private static VehicleDefinition parseStrict(String json) {
        return DefinitionLoader.parseJsonObject(parseObject(json), "test", true, LOGGER);
    }

    private static JsonObject parseObject(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private static void assertLimitsInvalid(String json) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> parse(json));
        assertTrue(error.getMessage().startsWith("LIMITS_INVALID:"), error.getMessage());
    }

    private static void assertFuelInvalid(String json) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> parse(json));
        assertTrue(error.getMessage().startsWith("FUEL_INVALID:"), error.getMessage());
    }
}