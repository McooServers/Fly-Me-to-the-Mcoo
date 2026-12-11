package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Regression coverage for BlockBench animator UUID drift: the animator map key is not always the
 * outliner bone UUID, but the authored animator {@code name} still matches the bone/mesh name.
 */
class BBAnimationAnimatorFallbackTest {
    @Test
    void nameFallbackDrivesABoneWhoseStoredAnimatorUuidIsStale() {
        BBModel model = parseModel("""
                "animators": {
                  "stale-uuid": {
                    "name": "door_l",
                    "type": "bone",
                    "keyframes": [{
                      "channel": "rotation",
                      "data_points": [{"x": "0", "y": "0", "z": "30"}],
                      "time": 0,
                      "interpolation": "linear"
                    }]
                  }
                }
                """);

        BBObject bone = findBone(model, "door_l");
        assertNotNull(bone);
        assertEquals("door-uuid", bone.uuid);

        BBAnimation animation = model.animations.get(0);
        BBAnimator animator = animation.findAnimator(bone.uuid, bone.name, true);
        assertNotNull(animator, "name fallback must resolve the stale animator");
        assertSame(animation.animators.get("stale-uuid"), animator);

        Vector3f rotation = animator.sample(animation, BBAnimator.Channel.ROTATION, 0f);
        assertEquals(0f, rotation.x, 1.0E-6f);
        assertEquals(0f, rotation.y, 1.0E-6f);
        assertEquals(30f, rotation.z, 1.0E-6f);
        assertTrue(animation.hasAnimator("stale-uuid"));
        assertNull(animation.findAnimator("missing-uuid", "missing_name", true));
    }

    @Test
    void exactUuidWinsOverANameMatch() {
        BBModel model = parseModel("""
                "animators": {
                  "door-uuid": {
                    "name": "other_bone",
                    "type": "bone",
                    "keyframes": [{
                      "channel": "rotation",
                      "data_points": [{"x": "0", "y": "0", "z": "10"}],
                      "time": 0,
                      "interpolation": "linear"
                    }]
                  },
                  "stale-uuid": {
                    "name": "door_l",
                    "type": "bone",
                    "keyframes": [{
                      "channel": "rotation",
                      "data_points": [{"x": "0", "y": "0", "z": "30"}],
                      "time": 0,
                      "interpolation": "linear"
                    }]
                  }
                }
                """);

        BBAnimation animation = model.animations.get(0);
        BBAnimator animator = animation.findAnimator("door-uuid", "door_l", true);
        assertNotNull(animator);
        assertEquals(10f, animator.sample(animation, BBAnimator.Channel.ROTATION, 0f).z, 1.0E-6f);
    }

    @Test
    void nameFallbackNeverTargetsMeshElementsWithASameNamedBone() {
        BBModel model = parseModel("""
                "animators": {
                  "stale-mesh-uuid": {
                    "name": "propeller",
                    "type": "mesh",
                    "keyframes": [{
                      "channel": "scale",
                      "data_points": [{"x": "1", "y": "1", "z": "2"}],
                      "time": 0,
                      "interpolation": "linear"
                    }]
                  }
                }
                """, """
                {"name":"propeller","uuid":"propeller-bone-uuid","origin":[0,0,0],
                 "children":["mesh-uuid"]}""");

        BBAnimation animation = model.animations.get(0);
        assertTrue(model.hasBoneNamed("propeller"));
        // The renderer passes false for this mesh; replaying the bone animator would double-rotate
        // it and pull the door off its hinge.
        assertNull(animation.findAnimator("mesh-uuid", "propeller", false));
        assertNotNull(animation.findAnimator("mesh-uuid", "propeller", true));
    }

    @Test
    void nameFallbackAlsoTargetsMeshElements() {
        BBModel model = parseModel("""
                "animators": {
                  "stale-mesh-uuid": {
                    "name": "propeller",
                    "type": "mesh",
                    "keyframes": [{
                      "channel": "scale",
                      "data_points": [{"x": "1", "y": "1", "z": "2"}],
                      "time": 0,
                      "interpolation": "linear"
                    }]
                  }
                }
                """);

        BBAnimation animation = model.animations.get(0);
        assertFalse(model.hasBoneNamed("propeller"));
        BBAnimator animator = animation.findAnimator("mesh-uuid", "propeller", true);
        assertNotNull(animator);
        assertEquals(2f, animator.sample(animation, BBAnimator.Channel.SCALE, 0f).z, 1.0E-6f);
    }

    @Test
    void exactUuidStillMatchesAMeshWithoutNameFallback() {
        BBModel model = parseModel("""
                "animators": {
                  "mesh-uuid": {
                    "name": "propeller",
                    "type": "mesh",
                    "keyframes": [{
                      "channel": "scale",
                      "data_points": [{"x": "1", "y": "1", "z": "2"}],
                      "time": 0,
                      "interpolation": "linear"
                    }]
                  }
                }
                """);

        BBAnimation animation = model.animations.get(0);
        BBAnimator animator = animation.findAnimator("mesh-uuid", "propeller", false);
        assertNotNull(animator);
        assertEquals(2f, animator.sample(animation, BBAnimator.Channel.SCALE, 0f).z, 1.0E-6f);
    }

private static BBObject findBone(BBModel model, String name) {
        for (BBObject root : model.root) {
            BBObject found = findBone(root, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static BBObject findBone(BBObject object, String name) {
        if (object instanceof BBBone bone) {
            if (name.equals(bone.name)) {
                return bone;
            }
            for (BBObject child : bone.children) {
                BBObject found = findBone(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static BBModel parseModel(String animators) {
        return parseModel(animators, "");
    }

    private static BBModel parseModel(String animators, String extraRootChild) {
        String child = extraRootChild == null || extraRootChild.isBlank()
                ? "" : ",\n" + extraRootChild;
        String json = """
                {
                  "meta": {"format_version":"4.10","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [{"uuid":"texture-uuid","id":"0","name":"tex.png",
                                "width":16,"height":16,"uv_width":16,"uv_height":16}],
                  "elements": [{
                    "type":"mesh",
                    "uuid":"mesh-uuid",
                    "name":"propeller",
                    "origin":[0,0,0],
                    "vertices":{"v0":[0,0,0],"v1":[16,0,0],"v2":[0,16,0],"v3":[16,16,0]},
                    "faces":{"f0":{"texture":0,
                      "uv":{"v0":[0,0],"v1":[16,0],"v2":[0,16],"v3":[16,16]},
                      "vertices":["v0","v1","v2","v3"]}}
                  }],
                  "outliner": [{
                    "name":"root","uuid":"root-uuid","origin":[0,0,0],
                    "children":[{
                      "name":"door_l","uuid":"door-uuid","origin":[0,0,0],
                      "children":["mesh-uuid"]
                    }%2$s]
                  }],
                  "animations": [{
                    "uuid":"animation-uuid",
                    "name":"animation",
                    "loop":"loop",
                    "length":0,
                    "snapping":10,
                    %1$s
                  }]
                }
                """.formatted(animators, child);
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return new BBModel(object, Identifier.fromNamespaceAndPath("test", "animator_fallback"));
    }
}