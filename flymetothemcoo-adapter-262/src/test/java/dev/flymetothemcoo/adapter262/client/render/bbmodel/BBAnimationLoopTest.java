package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Loop-mode clamp, animation selection and speed-scaling contracts for pack animations. */
class BBAnimationLoopTest {
    @Test
    void onceLoopClampsToTheFinalFrameInsteadOfWrapping() {
        BBAnimation animation = parseAnimation("once");
        BBAnimator animator = animation.animators.get("bone-uuid");
        assertNotNull(animator);

        Vector3f atEnd = animator.sample(animation, BBAnimator.Channel.ROTATION, 1.0f);
        Vector3f afterEnd = animator.sample(animation, BBAnimator.Channel.ROTATION, 25.0f);
        assertEquals(90f, atEnd.x, 1.0E-5f);
        assertEquals(90f, afterEnd.x, 1.0E-5f);
    }

    @Test
    void loopModeKeepsWrapping() {
        BBAnimation animation = parseAnimation("loop");
        BBAnimator animator = animation.animators.get("bone-uuid");

        Vector3f wrapped = animator.sample(animation, BBAnimator.Channel.ROTATION, 2.0f);
        assertEquals(0f, wrapped.x, 1.0E-5f);
    }

    @Test
    void namedAnimationSelectionIsCaseInsensitiveAndBlankFallsBackToFirst() {
        BBModel model = parseModel("loop");

        assertSame(model.animations.get(0), model.findAnimation(""));
        assertSame(model.animations.get(0), model.findAnimation("drive"));
        assertSame(model.animations.get(0), model.findAnimation("DRIVE"));
        assertSame(model.animations.get(0), model.findAnimation("missing"));
    }

    @Test
    void animationSpeedScalesTimeAndClampsInvalidValues() {
        assertEquals(5.0f, BBModelRenderer.scaleAnimationTime(2.0f, 2.5f), 1.0E-6f);
        assertEquals(2.0f, BBModelRenderer.scaleAnimationTime(2.0f, Float.NaN), 1.0E-6f);
        assertEquals(0.2f, BBModelRenderer.scaleAnimationTime(2.0f, 0.0f), 1.0E-6f);
        assertEquals(20.0f, BBModelRenderer.scaleAnimationTime(2.0f, 100.0f), 1.0E-6f);
    }

    private static BBAnimation parseAnimation(String loop) {
        return parseModel(loop).animations.get(0);
    }

    private static BBModel parseModel(String loop) {
        JsonObject json = JsonParser.parseString("""
                {
                  "meta": {"format_version":"4.10","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [{"uuid":"tex-uuid","id":"0","name":"tex.png"}],
                  "elements": [{
                    "type":"cube","uuid":"cube-uuid","name":"cube","origin":[0,0,0],
                    "from":[0,0,0],"to":[16,16,16],
                    "faces": {
                      "north":{"texture":0,"uv":[0,0,16,16]},
                      "east":{"texture":0,"uv":[0,0,16,16]},
                      "south":{"texture":0,"uv":[0,0,16,16]},
                      "west":{"texture":0,"uv":[0,0,16,16]},
                      "up":{"texture":0,"uv":[0,0,16,16]},
                      "down":{"texture":0,"uv":[0,0,16,16]}
                    }
                  }],
                  "outliner": [{"name":"wheel","uuid":"bone-uuid","origin":[0,0,0],
                                "children":["cube-uuid"]}],
                  "animations": [{
                    "uuid":"anim-uuid","name":"drive","loop":"%s","length":1.0,"snapping":24,
                    "animators": {
                      "bone-uuid": {
                        "name":"wheel","type":"bone",
                        "keyframes":[
                          {"channel":"rotation","data_points":[{"x":"0","y":"0","z":"0"}],
                           "time":0,"interpolation":"linear"},
                          {"channel":"rotation","data_points":[{"x":"90","y":"0","z":"0"}],
                           "time":1,"interpolation":"linear"}
                        ]
                      }
                    }
                  }]
                }
                """.formatted(loop)).getAsJsonObject();
        return new BBModel(json, Identifier.fromNamespaceAndPath("test", "loop_test"));
    }
}
