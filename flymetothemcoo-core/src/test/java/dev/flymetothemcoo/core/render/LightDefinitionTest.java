package dev.flymetothemcoo.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.pack.PackSecurity;
import org.junit.jupiter.api.Test;

class LightDefinitionTest {
    @Test
    void parsesArrayWrappedAndSingleObjectLayouts() {
        LightDefinition.Result result = LightDefinition.parse("""
                [
                  {
                    "objectName": "&NavigationLight",
                    "emissive": true,
                    "color": "#FF8000",
                    "center": [1.0, 2.0, 3.0],
                    "brightnessAnimations": [
                      { "variable": "!autopilot", "animationType": "visibility",
                        "clampMin": 0.0, "clampMax": 1.0, "axis": [0.0, 1.0, 0.0] }
                    ],
                    "blendableComponents": [
                      { "pos": [1.0, 2.0, 3.0], "axis": [0.0, 1.0, 0.0],
                        "flareWidth": 0.2, "flareHeight": 0.3 }
                    ]
                  }
                ]
                """);
        assertEquals(1, result.lights().size());
        LightDefinition light = result.lights().get(0);
        assertEquals("&NavigationLight", light.objectName());
        assertTrue(light.emissive());
        assertEquals(0xFF8000, light.colorRgb());
        assertEquals(2.0f, light.center()[1], 0.001f);
        assertEquals(1, light.brightnessAnimations().size());
        BrightnessAnimationParser.assertNegated(light);
        assertEquals(1, light.blendableComponents().size());

        LightDefinition.Result wrapped = LightDefinition.parse("""
                {"lights":[{"objectName":"&Landing","color_rgb":16777215}]}
                """);
        assertEquals(1, wrapped.lights().size());
        assertEquals(0xFFFFFF, wrapped.lights().get(0).colorRgb());
        assertFalse(wrapped.lights().get(0).emissive());

        LightDefinition.Result single = LightDefinition.parse("{\"objectName\":\"&Strobe\"}");
        assertEquals(1, single.lights().size());
    }

    @Test
    void rejectsInvalidAnimationsColorsAndCounts() {
        assertThrows(IllegalArgumentException.class, () -> LightDefinition.parse("""
                [{"objectName":"&Bad","brightnessAnimations":[{"variable":"x",
                  "animationType":"spin"}]}]
                """));
        assertThrows(IllegalArgumentException.class, () -> LightDefinition.parse("""
                [{"objectName":"&Bad","color":"XYZ"}]
                """));
        assertThrows(IllegalArgumentException.class, () -> LightDefinition.parse("""
                {"lights":[{"objectName":""}]}
                """));
        StringBuilder many = new StringBuilder("[");
        for (int i = 0; i <= PackSecurity.MAX_LIGHTS_COUNT; i++) {
            if (i > 0) {
                many.append(',');
            }
            many.append("{\"objectName\":\"&L").append(i).append("\"}");
        }
        many.append(']');
        assertThrows(IllegalArgumentException.class, () -> LightDefinition.parse(many.toString()));
    }

    @Test
    void parsesBeamDimensionsAndKeepsMissingCenterRelative() {
        LightDefinition.Result result = LightDefinition.parse("""
                [{
                  "objectName": "&TaxiLight",
                  "color": "FFFFFF",
                  "blendableComponents": [{
                    "pos": [1.0, 2.0, 3.0], "axis": [0.0, 0.0, -1.0],
                    "flareWidth": 1.5, "flareHeight": 1.5,
                    "beamDiameter": 25, "beamLength": 20
                  }]
                }]
                """);
        LightDefinition light = result.lights().get(0);
        assertEquals(null, light.center(), "absent center must stay absent for local anchoring");
        LightDefinition.BlendableComponent component = light.blendableComponents().get(0);
        assertEquals(25f, component.beamDiameter(), 0.001f);
        assertEquals(20f, component.beamLength(), 0.001f);
        assertEquals(1.5f, component.flareWidth(), 0.001f);

        LightDefinition.Result centered = LightDefinition.parse("""
                [{"objectName":"&Nav","center":[0.0,1.0,2.0],
                  "blendableComponents":[{"pos":[0.0,1.0,2.0],"axis":[1.0,0.0,0.0]}]}]
                """);
        assertEquals(2f, centered.lights().get(0).center()[2], 0.001f);
        assertEquals(0f, centered.lights().get(0).blendableComponents().get(0)
                .beamDiameter(), 0.001f,
                "a flare-only component must not emit a beam");

        assertThrows(IllegalArgumentException.class, () -> LightDefinition.parse("""
                [{"objectName":"&Bad","blendableComponents":[
                  {"pos":[0,0,0],"axis":[0,1,0],"beamDiameter":-1}]}]
                """));
    }

    private static final class BrightnessAnimationParser {
        private static void assertNegated(LightDefinition light) {
            assertTrue(light.brightnessAnimations().get(0).negated());
            assertEquals("autopilot", light.brightnessAnimations().get(0).variable());
        }
    }
}