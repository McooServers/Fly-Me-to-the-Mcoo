package dev.flymetothemcoo.adapter262.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.ia.VehicleStat;
import dev.flymetothemcoo.core.pack.PackSecurity;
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
    void modernPhysicsParsesGroundTaxiSpeedAndRejectsOutOfRange() {
        VehicleDefinition taxi = parse("""
                {"id":"test:taxi","physics":{"ground_taxi_speed":4.5}}
                """);
        assertEquals(4.5f, taxi.iaProperties().get(VehicleStat.GROUND_TAXI_SPEED), 0.001f);

        VehicleDefinition legacy = parse("""
                {"id":"test:no_taxi","physics":{"engine_reaction_speed":36.0}}
                """);
        assertEquals(-1f, legacy.iaProperties().get(VehicleStat.GROUND_TAXI_SPEED), 0.001f);

        // CA packs keep the legacy IA `properties` block and add ground_taxi_speed in `physics`.
        VehicleDefinition mixed = parse("""
                {"id":"test:taxi_props","properties":{"pushSpeed":0.055},
                 "physics":{"engine_reaction_speed":72.0,"ground_taxi_speed":4.5}}
                """);
        assertEquals(4.5f, mixed.iaProperties().get(VehicleStat.GROUND_TAXI_SPEED), 0.001f);
        assertEquals(0.055f, mixed.iaProperties().get(VehicleStat.PUSH_SPEED), 0.001f);

        IllegalArgumentException tooFast = assertThrows(IllegalArgumentException.class,
                () -> parse("""
                        {"id":"test:taxi_fast","physics":{"ground_taxi_speed":20.1}}
                        """));
        assertTrue(tooFast.getMessage().startsWith("PHYSICS_INVALID:"), tooFast.getMessage());

        IllegalArgumentException negative = assertThrows(IllegalArgumentException.class,
                () -> parse("""
                        {"id":"test:taxi_negative","physics":{"ground_taxi_speed":-0.1}}
                        """));
        assertTrue(negative.getMessage().startsWith("PHYSICS_INVALID:"), negative.getMessage());
    }

    @Test
    void craftAndRepairMaterialsAreLimitedToTenSingleRowSlots() {
        assertMaterialCount("craft", PackSecurity.MAX_CRAFT_MATERIALS, true);
        assertMaterialCount("craft", PackSecurity.MAX_CRAFT_MATERIALS + 1, false);
        assertMaterialCount("repair", PackSecurity.MAX_REPAIR_MATERIALS, true);
        assertMaterialCount("repair", PackSecurity.MAX_REPAIR_MATERIALS + 1, false);
    }

    private static void assertMaterialCount(String section, int count, boolean accepted) {
        StringBuilder materials = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                materials.append(',');
            }
            materials.append("{\"item\":\"minecraft:iron_ingot\",\"count\":1}");
        }
        String json = "{\"id\":\"test:materials\",\"" + section
                + "\":{\"materials\":[" + materials + "]}}";
        if (accepted) {
            VehicleDefinition definition = parse(json);
            int actual = "craft".equals(section)
                    ? definition.craftMaterials().size()
                    : definition.repairMaterials().size();
            assertEquals(count, actual);
            return;
        }
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> parse(json));
        assertTrue(error.getMessage().startsWith("MATERIALS_TOO_MANY:"), error.getMessage());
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

    @Test
    void parsesActuatorsRenderLoopSoundsAndHelicopterPhysics() {
        VehicleDefinition definition = parse("""
                {
                  "schema_version": 4,
                  "id": "test:heli",
                  "type": "AIR",
                  "flight_profile": "HELICOPTER",
                  "physics": { "engine_reaction_speed": 35.0 },
                  "repair": { "health_per_batch": 10.0 },
                  "actuators": {
                    "doors": [
                      {
                        "id": "left",
                        "variable": "door_l",
                        "move_ticks": 12,
                        "reach": 3.5,
                        "closed_hitbox": {
                          "center": [0.0, 1.0, 0.0],
                          "half": [0.4, 0.7, 0.2]
                        },
                        "open_hitbox": {
                          "center_x": 0.1, "center_y": 1.1, "center_z": 0.5,
                          "half_x": 0.5, "half_y": 0.8, "half_z": 0.3
                        },
                        "auto_close_on_mount": true,
                        "auto_close_on_engine_start": false,
                        "open_sound": "door_open",
                        "close_sound": "minecraft:block.iron_door.close"
                      }
                    ],
                    "lights": {
                      "enabled": true,
                      "default_on": true,
                      "definition_file": "lights/heli.json",
                      "lod_distance": 0.0
                    },
                    "landing_gear": {
                      "enabled": true,
                      "deployed_by_default": false,
                      "gear_variable": "landing_gear",
                      "hatch_variable": "gear_hatch",
                      "move_ticks": 8
                    }
                  },
                  "render": {
                    "translucent_parts": ["#translucent_blur"],
                    "propeller_blurs": [
                      { "blade_bone": "propeller", "blur_bone": "blur_propeller",
                        "blur_start": 0.4, "blur_full": 0.8 }
                    ]
                  },
                  "sound": {
                    "engine": "woosh",
                    "loop_profile": {
                      "start_key": "engine_start",
                      "stop_key": "engine_stop",
                      "sputter_key": "sputter",
                      "crank_key": "crank",
                      "crank_inside_key": "crank_inside",
                      "distant_start": 20.0,
                      "far_distant_start": 60.0,
                      "max_distance": 150.0,
                      "bands": [
                        {
                          "center": 0.25, "width": 0.5,
                          "pitch_min": 0.9, "pitch_max": 1.2, "volume": 0.8,
                          "exterior": "heli_loop", "interior": "heli_inside",
                          "distant": "heli_distant", "far_distant": "heli_far"
                        }
                      ]
                    },
                    "assets": [
                      { "key": "heli_loop", "file": "sounds/heli/loop.ogg" }
                    ]
                  }
                }
                """);

        assertEquals(VehicleDefinition.FLIGHT_PROFILE_HELICOPTER, definition.flightProfile());
        assertEquals(35.0f, definition.engineReactionSpeed(), 0.001f);
        assertEquals(1, definition.actuators().doorCount());
        var door = definition.actuators().doors().get(0);
        assertEquals("left", door.id());
        assertEquals("door_l", door.variable());
        assertEquals(12, door.moveTicks());
        assertEquals(3.5f, door.reach(), 0.001f);
        assertEquals(0.4f, door.closedHitbox().halfX(), 0.001f);
        assertEquals(0.5f, door.openHitbox().halfX(), 0.001f);
        assertTrue(door.autoCloseOnMount());
        assertFalse(door.autoCloseOnEngineStart());
        assertEquals("door_open", door.openSound());
        assertTrue(definition.actuators().lights().enabled());
        assertTrue(definition.actuators().lights().defaultOn());
        assertEquals("lights/heli.json", definition.actuators().lights().definitionFile());
        assertEquals(0.0f, definition.actuators().lights().lodDistance(), 0.001f);
        assertTrue(definition.actuators().landingGear().enabled());
        assertFalse(definition.actuators().landingGear().deployedByDefault());
        assertEquals(8, definition.actuators().landingGear().moveTicks());
        assertEquals(List.of("#translucent_blur"), definition.render().translucentParts());
        assertEquals(1, definition.render().propellerBlurs().size());
        assertEquals(0.4f, definition.render().propellerBlurs().get(0).blurStart(), 0.001f);
        assertEquals(1, definition.sound().loopProfile().bands().size());
        assertEquals("heli_loop",
                definition.sound().loopProfile().bands().get(0).exteriorKey());
        assertEquals(150.0f, definition.sound().loopProfile().maxDistance(), 0.001f);
        assertEquals(1, definition.sound().assets().size());
        assertEquals("sounds/heli/loop.ogg", definition.sound().assets().get(0).file());
    }

    @Test
    void v4AcceptsAllTwentyNineAnimationVariablesAndRejectsUnknownOnes() {
        String[] names = {
            "time", "engine_rotation", "pressing_interpolated_x", "pressing_interpolated_y",
            "pressing_interpolated_z", "yaw", "pitch", "roll", "velocity_x", "velocity_y",
            "velocity_z", "turret_yaw", "turret_pitch", "turret_cooldown", "balloon_pitch",
            "balloon_roll", "chest", "door_l", "door_r", "sidedoor_l", "sidedoor_r",
            "landing_gear", "gear_hatch", "gear_state", "lever_stick", "lever_stick_z",
            "stick", "stick_animation", "throttle"
        };
        StringBuilder variables = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            if (i > 0) {
                variables.append(',');
            }
            variables.append('"').append(names[i]).append("\":0.0");
        }
        VehicleDefinition definition = parse("""
                {"schema_version":4,"id":"test:variables","type":"AIR",
                 "repair":{"health_per_batch":10.0},
                 "animation":{"variables":{%s}}}
                """.formatted(variables));
        assertEquals("test:variables", definition.id());
        assertEquals(29, names.length);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> parse("""
                        {"schema_version":4,"id":"test:badvar","type":"AIR",
                         "repair":{"health_per_batch":10.0},
                         "animation":{"variables":{"hook":0.0}}}
                        """));
        assertTrue(error.getMessage().startsWith("UNKNOWN_ANIMATION_VARIABLE:"),
                error.getMessage());
    }

    @Test
    void invalidActuatorAndSoundAssetDeclarationsAreIsolated() {
        String fiveDoors = """
                {"schema_version":4,"id":"test:doors","type":"AIR","actuators":{"doors":[
                  {"id":"a","variable":"door_l"},{"id":"b","variable":"door_r"},
                  {"id":"c","variable":"sidedoor_l"},{"id":"d","variable":"sidedoor_r"},
                  {"id":"e","variable":"door_l"}]}}
                """;
        IllegalArgumentException doorsError = assertThrows(IllegalArgumentException.class,
                () -> parse(fiveDoors));
        assertTrue(doorsError.getMessage().startsWith("ACTUATORS_INVALID:"),
                doorsError.getMessage());

        IllegalArgumentException variableError = assertThrows(IllegalArgumentException.class,
                () -> parse("""
                        {"schema_version":4,"id":"test:doorvar","type":"AIR",
                         "actuators":{"doors":[{"id":"a","variable":"not_registered"}]}}
                        """));
        assertTrue(variableError.getMessage().contains("UNKNOWN_ANIMATION_VARIABLE"),
                variableError.getMessage());

        IllegalArgumentException lightsError = assertThrows(IllegalArgumentException.class,
                () -> parse("""
                        {"schema_version":4,"id":"test:lights","type":"AIR",
                         "actuators":{"lights":{"enabled":true,
                           "definition_file":"../evil/lights.json"}}}
                        """));
        assertTrue(lightsError.getMessage().startsWith("ACTUATORS_INVALID:"),
                lightsError.getMessage());

        assertSoundInvalid("""
                {"schema_version":4,"id":"test:soundpath","type":"AIR","sound":{
                  "assets":[{"key":"bad","file":"textures/bad.ogg"}]}}
                """);
        assertSoundInvalid("""
                {"schema_version":4,"id":"test:band","type":"AIR","sound":{
                  "loop_profile":{"bands":[{"center":2.0,"exterior":"a"}]}}}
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

    @Test
    void modelOrientationAndAnimationOverridesParseAndRejectOutOfRangeValues() {
        VehicleDefinition parsed = parse("""
                {"id":"test:p6","model":{
                   "file":"car.bbmodel",
                   "yaw_offset":180,
                   "origin_offset":[1.5,-2,3]
                 },
                 "animation":{"name":"pose","speed":2.5}}
                """);
        assertEquals(180f, parsed.model().yawOffset(), 0.0001f);
        assertEquals(1.5f, parsed.model().originOffset().x(), 0.0001f);
        assertEquals(-2f, parsed.model().originOffset().y(), 0.0001f);
        assertEquals(3f, parsed.model().originOffset().z(), 0.0001f);
        assertEquals("pose", parsed.model().animationName());
        assertEquals(2.5f, parsed.model().animationSpeed(), 0.0001f);

        VehicleDefinition defaults = parse("{\"id\":\"test:p6_defaults\"}");
        assertEquals(0f, defaults.model().yawOffset(), 0.0001f);
        assertEquals(0f, defaults.model().originOffset().x(), 0.0001f);
        assertEquals("", defaults.model().animationName());
        assertEquals(1f, defaults.model().animationSpeed(), 0.0001f);

        assertThrows(IllegalArgumentException.class, () -> parse("""
                {"id":"test:p6_yaw","model":{"file":"car.bbmodel","yaw_offset":361}}
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                {"id":"test:p6_yaw_nan","model":{"file":"car.bbmodel","yaw_offset":1e999}}
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                {"id":"test:p6_origin","model":{"file":"car.bbmodel","origin_offset":[0,17,0]}}
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                {"id":"test:p6_origin_nan","model":{"file":"car.bbmodel","origin_offset":[0,1e999,0]}}
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                {"id":"test:p6_origin_size","model":{"file":"car.bbmodel","origin_offset":[0,0]}}
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                {"id":"test:p6_speed_low","model":{"file":"car.bbmodel"},"animation":{"speed":0.09}}
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                {"id":"test:p6_speed_high","model":{"file":"car.bbmodel"},"animation":{"speed":10.1}}
                """));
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