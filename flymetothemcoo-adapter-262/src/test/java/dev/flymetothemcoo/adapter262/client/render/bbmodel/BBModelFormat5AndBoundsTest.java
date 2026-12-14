package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Blockbench 5.0 split-outliner compatibility and render-accurate preview bounds.
 */
class BBModelFormat5AndBoundsTest {
    @Test
    void mergesTopLevelGroupMetadataIntoOutlinerBones() {
        BBModel model = new BBModel(JsonParser.parseString("""
                {
                  "meta": {"format_version":"5.0","model_format":"free","box_uv":false},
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
                  "groups": [{
                    "name":"chassis","uuid":"bone-uuid","origin":[0,16,0],
                    "rotation":[0,45,0],"visibility":false,"export":true,"color":3
                  }],
                  "outliner": [{"uuid":"bone-uuid","isOpen":true,"children":["cube-uuid"]}]
                }
                """).getAsJsonObject(), Identifier.fromNamespaceAndPath("test", "format5"));

        BBObject root = model.root.get(0);
        BBBone bone = assertInstanceOf(BBBone.class, root);
        assertEquals("chassis", bone.name);
        assertEquals(0f, bone.origin.x, 1.0E-6f);
        assertEquals(1f, bone.origin.y, 1.0E-6f);
        assertEquals(0f, bone.origin.z, 1.0E-6f);
        assertEquals(45f * (float) (Math.PI / 180.0), bone.rotation.y, 1.0E-5f);
        assertFalse(bone.visibility);
        assertTrue(bone.export);
        assertEquals(3, bone.color);
        assertEquals(1, bone.children.size());
        assertEquals("cube", bone.children.get(0).name);
    }

    @Test
    void legacyEmbeddedOutlinerStillParsesIdentically() {
        BBModel model = new BBModel(JsonParser.parseString("""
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
                  "outliner": [{
                    "name":"chassis","uuid":"bone-uuid","origin":[0,16,0],
                    "rotation":[0,45,0],"visibility":false,"export":true,"color":3,
                    "children":["cube-uuid"]
                  }]
                }
                """).getAsJsonObject(), Identifier.fromNamespaceAndPath("test", "format4"));

        BBBone bone = assertInstanceOf(BBBone.class, model.root.get(0));
        assertEquals("chassis", bone.name);
        assertEquals(1f, bone.origin.y, 1.0E-6f);
        assertEquals(45f * (float) (Math.PI / 180.0), bone.rotation.y, 1.0E-5f);
        assertFalse(bone.visibility);
        assertEquals(3, bone.color);
    }

    @Test
    void cubeBoundsApplyItsOwnOriginAndRotation() {
        BBModel model = cubeModel("[0,0,0]", "[0,90,0]", "[0,0,0]", "[32,16,16]");

        assertEquals(0f, model.minX, 1.0E-5f);
        assertEquals(0f, model.minY, 1.0E-5f);
        assertEquals(-2f, model.minZ, 1.0E-5f);
        assertEquals(1f, model.maxX, 1.0E-5f);
        assertEquals(1f, model.maxY, 1.0E-5f);
        assertEquals(0f, model.maxZ, 1.0E-5f);
        assertEquals(0.5f, model.centerX(), 1.0E-5f);
        assertEquals(0.5f, model.centerY(), 1.0E-5f);
        assertEquals(-1f, model.centerZ(), 1.0E-5f);
        assertEquals((float) Math.sqrt(1.5), model.boundingRadius(), 1.0E-5f);
    }

    @Test
    void cubeBoundsApplyParentBoneStaticTransform() {
        BBModel model = new BBModel(JsonParser.parseString("""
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
                  "outliner": [{
                    "name":"bone","uuid":"bone-uuid","origin":[0,16,0],
                    "rotation":[0,90,0],"children":["cube-uuid"]
                  }]
                }
                """).getAsJsonObject(), Identifier.fromNamespaceAndPath("test", "bone_bounds"));

        assertEquals(0f, model.minX, 1.0E-5f);
        assertEquals(0f, model.minY, 1.0E-5f);
        assertEquals(-1f, model.minZ, 1.0E-5f);
        assertEquals(1f, model.maxX, 1.0E-5f);
        assertEquals(1f, model.maxY, 1.0E-5f);
        assertEquals(0f, model.maxZ, 1.0E-5f);
        assertEquals(0.5f, model.centerX(), 1.0E-5f);
        assertEquals(0.5f, model.centerY(), 1.0E-5f);
        assertEquals(-0.5f, model.centerZ(), 1.0E-5f);
    }

    @Test
    void meshBoundsApplyOriginAndRotation() {
        BBModel model = new BBModel(JsonParser.parseString("""
                {
                  "meta": {"format_version":"4.10","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [{"uuid":"tex-uuid","id":"0","name":"tex.png"}],
                  "elements": [{
                    "type":"mesh","uuid":"mesh-uuid","name":"mesh","origin":[16,8,0],
                    "rotation":[0,0,90],
                    "vertices": {
                      "a":[0,0,0],"b":[16,0,0],"c":[16,16,0],"d":[0,16,0]
                    },
                    "faces": {
                      "surface": {
                        "texture":0,
                        "uv":{"a":[0,0],"b":[16,0],"c":[16,16],"d":[0,16]},
                        "vertices":["a","b","c","d"]
                      }
                    }
                  }],
                  "outliner": ["mesh-uuid"]
                }
                """).getAsJsonObject(), Identifier.fromNamespaceAndPath("test", "mesh_bounds"));

        assertEquals(0f, model.minX, 1.0E-5f);
        assertEquals(0.5f, model.minY, 1.0E-5f);
        assertEquals(0f, model.minZ, 1.0E-5f);
        assertEquals(1f, model.maxX, 1.0E-5f);
        assertEquals(1.5f, model.maxY, 1.0E-5f);
        assertEquals(0f, model.maxZ, 1.0E-5f);
        assertEquals(0.5f, model.centerX(), 1.0E-5f);
        assertEquals(1f, model.centerY(), 1.0E-5f);
        assertEquals(0f, model.centerZ(), 1.0E-5f);
        assertEquals((float) Math.sqrt(0.5), model.boundingRadius(), 1.0E-5f);
    }

    @Test
    void invalidGeometryKeepsFiniteFallbackValues() {
        BBModel model = new BBModel(JsonParser.parseString("""
                {
                  "meta": {"format_version":"5.0","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [],
                  "elements": [],
                  "groups": [],
                  "outliner": []
                }
                """).getAsJsonObject(), Identifier.fromNamespaceAndPath("test", "empty5"));

        assertEquals(0f, model.centerX(), 1.0E-6f);
        assertEquals(0.5f, model.boundingRadius(), 1.0E-6f);
        assertFalse(Float.isNaN(model.boundingRadius()));
        assertFalse(Float.isInfinite(model.boundingRadius()));
    }

    private static BBModel cubeModel(String origin, String rotation, String from, String to) {
        String json = """
                {
                  "meta": {"format_version":"4.10","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [{"uuid":"tex-uuid","id":"0","name":"tex.png"}],
                  "elements": [{
                    "type":"cube","uuid":"cube-uuid","name":"cube",
                    "origin": %s, "rotation": %s, "from": %s, "to": %s,
                    "faces": {
                      "north":{"texture":0,"uv":[0,0,16,16]},
                      "east":{"texture":0,"uv":[0,0,16,16]},
                      "south":{"texture":0,"uv":[0,0,16,16]},
                      "west":{"texture":0,"uv":[0,0,16,16]},
                      "up":{"texture":0,"uv":[0,0,16,16]},
                      "down":{"texture":0,"uv":[0,0,16,16]}
                    }
                  }],
                  "outliner": ["cube-uuid"]
                }
                """.formatted(origin, rotation, from, to);
        return new BBModel(JsonParser.parseString(json).getAsJsonObject(),
                Identifier.fromNamespaceAndPath("test", "cube_bounds"));
    }
}
