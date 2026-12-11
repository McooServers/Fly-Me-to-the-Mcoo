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
 * Regression coverage for BlockBench animator UUID drift. Name fallback is only valid for bones;
 * exact UUID bindings still drive meshes and cubes.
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
        assertTrue(BBModelRenderer.allowsNameFallback(bone));

        BBAnimation animation = model.animations.get(0);
        BBAnimator animator = animation.findAnimator(bone.uuid, bone.name,
                BBModelRenderer.allowsNameFallback(bone));
        assertNotNull(animator, "name fallback must resolve the stale animator");
        assertSame(animation.animators.get("stale-uuid"), animator);
        assertEquals("bone", animator.type);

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
    void meshNeverReplaysABoneAnimatorByName() {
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
        BBObject mesh = model.objects.get("mesh-uuid");
        assertNotNull(mesh);
        assertFalse(BBModelRenderer.allowsNameFallback(mesh));
        assertNull(animation.findAnimator(mesh.uuid, mesh.name, false));
        assertNotNull(animation.findAnimator(mesh.uuid, mesh.name, true),
                "the legacy animator exists; only the renderer gate prevents replay");
    }

    @Test
    void nameFallbackNeverTargetsMeshWithASameNamedBone() {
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
        BBObject mesh = model.objects.get("mesh-uuid");
        assertNotNull(mesh);
        assertFalse(BBModelRenderer.allowsNameFallback(mesh));
        assertNull(animation.findAnimator(mesh.uuid, mesh.name, false));
        assertNotNull(animation.findAnimator(mesh.uuid, mesh.name, true));
    }

    @Test
    void exactUuidStillMatchesAMesh() {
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
        assertEquals("mesh", animator.type);
        assertEquals(2f, animator.sample(animation, BBAnimator.Channel.SCALE, 0f).z, 1.0E-6f);
    }

    @Test
    void animatorTypeDefaultsToBoneWhenTheExportOmitsIt() {
        BBModel model = parseModel("""
                "animators": {
                  "stale-uuid": {
                    "name": "door_l",
                    "keyframes": [{
                      "channel": "rotation",
                      "data_points": [{"x": "0", "y": "0", "z": "30"}],
                      "time": 0,
                      "interpolation": "linear"
                    }]
                  }
                }
                """);
        assertEquals("bone", model.animations.get(0).animators.get("stale-uuid").type);
    }

    @Test
    void comancheDoorMeshDoesNotReplayTheLegacyBoneAnimator() {
        BBModel model = parseComancheModel();
        BBAnimation animation = model.animations.get(0);
        BBObject bone = findBone(model, "DoorR");
        BBObject mesh = model.objects.get("door-mesh-uuid");
        assertNotNull(bone);
        assertNotNull(mesh);
        assertEquals("DoorR", bone.name);
        assertEquals("door_r", mesh.name);
        assertEquals(0f, mesh.origin.x, 1.0E-6f);

        assertTrue(BBModelRenderer.allowsNameFallback(bone));
        assertFalse(BBModelRenderer.allowsNameFallback(mesh));

        BBAnimator boneAnimator = animation.findAnimator(bone.uuid, bone.name,
                BBModelRenderer.allowsNameFallback(bone));
        assertNotNull(boneAnimator, "DoorR bone must hit its exact-UUID animator");
        assertEquals("bone", boneAnimator.type);

        // The legacy door_r animator still exists by name, but the mesh must not resolve it:
        // otherwise the child mesh rotates a second 50 degrees around origin=0.
        assertNull(animation.findAnimator(mesh.uuid, mesh.name,
                BBModelRenderer.allowsNameFallback(mesh)));
        assertNotNull(animation.findAnimator(mesh.uuid, mesh.name, true),
                "legacy animator remains addressable; only the renderer gate prevents replay");

        BBAnimationVariables.set("door_r", 1f);
        try {
            Vector3f rotation = boneAnimator.sample(animation, BBAnimator.Channel.ROTATION, 0f);
            assertEquals(0f, rotation.x, 1.0E-6f);
            assertEquals(50f, rotation.y, 1.0E-4f);
            assertEquals(0f, rotation.z, 1.0E-6f);
        } finally {
            BBAnimationVariables.set("door_r", 0f);
        }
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

    /** Minimal reduction of the real Comanche graph: DoorR bone -> door_r mesh with origin 0. */
    private static BBModel parseComancheModel() {
        String json = """
                {
                  "meta": {"format_version":"4.10","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [{"uuid":"texture-uuid","id":"0","name":"tex.png",
                                "width":16,"height":16,"uv_width":16,"uv_height":16}],
                  "elements": [{
                    "type":"mesh",
                    "uuid":"door-mesh-uuid",
                    "name":"door_r",
                    "origin":[0,0,0],
                    "vertices":{"v0":[0,0,0],"v1":[16,0,0],"v2":[0,16,0],"v3":[16,16,0]},
                    "faces":{"f0":{"texture":0,
                      "uv":{"v0":[0,0],"v1":[16,0],"v2":[0,16],"v3":[16,16]},
                      "vertices":["v0","v1","v2","v3"]}}
                  }],
                  "outliner": [{
                    "name":"root","uuid":"root-uuid","origin":[0,0,0],
                    "children":[{
                      "name":"DoorR",
                      "uuid":"1edb0cf1-9e35-f788-2e26-834e74828567",
                      "origin":[-14.106,32.042,-29.014],
                      "children":["door-mesh-uuid"]
                    }]
                  }],
                  "animations": [{
                    "uuid":"animation-uuid",
                    "name":"animation",
                    "loop":"loop",
                    "length":0,
                    "snapping":10,
                    "animators": {
                      "1edb0cf1-9e35-f788-2e26-834e74828567": {
                        "name":"DoorR",
                        "type":"bone",
                        "keyframes": [{
                          "channel":"rotation",
                          "data_points":[{"x":"0","y":"variable.door_r * 50","z":"0"}],
                          "time":0,
                          "interpolation":"linear"
                        }]
                      },
                      "ef70255c-1d94-7d36-bc95-f56ab03a5aca": {
                        "name":"door_r",
                        "type":"bone",
                        "keyframes": [{
                          "channel":"rotation",
                          "data_points":[{"x":"0","y":"variable.door_r * 50","z":"0"}],
                          "time":0,
                          "interpolation":"linear"
                        }]
                      }
                    }
                  }]
                }
                """;
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return new BBModel(object, Identifier.fromNamespaceAndPath("test", "comanche_door"));
    }
}