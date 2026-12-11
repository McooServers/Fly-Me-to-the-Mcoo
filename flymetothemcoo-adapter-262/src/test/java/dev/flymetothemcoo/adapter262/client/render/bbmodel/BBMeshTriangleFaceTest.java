package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Regression coverage for BlockBench mesh faces with fewer/more than four vertices. Vanilla uses a
 * four-vertex QUADS pipeline, so triangles are emitted as degenerate quads and polygons are fan
 * triangulated; previously every non-quad face was dropped and left holes in the hull.
 */
class BBMeshTriangleFaceTest {
    @Test
    void threeVertexFaceBecomesOneDegenerateQuadWithCorrectNormalAndUv() {
        BBMesh mesh = parseMesh("""
                "faces": {
                  "tri": {
                    "texture": 0,
                    "uv": {"a":[0,0],"b":[16,0],"c":[0,16]},
                    "vertices": ["a","b","c"]
                  }
                }
                """, """
                "vertices": {"a":[0,0,0],"b":[16,0,0],"c":[0,16,0]}
                """);

        assertEquals(1, mesh.faces.size());
        BBFace face = mesh.faces.get(0);
        assertEquals(4, face.vertices.length);
        assertVertex(face.vertices[0], 0f, 0f, 0f, 0f, 0f);
        assertVertex(face.vertices[1], 1f, 0f, 0f, 1f, 0f);
        assertVertex(face.vertices[2], 0f, 1f, 0f, 0f, 1f);
        // The fourth vertex repeats the third so the QUADS consumer receives a valid polygon.
        assertVertex(face.vertices[3], 0f, 1f, 0f, 0f, 1f);
        for (BBFace.BBVertex vertex : face.vertices) {
            assertEquals(0f, vertex.nx, 1.0E-6f);
            assertEquals(0f, vertex.ny, 1.0E-6f);
            assertEquals(1f, vertex.nz, 1.0E-6f);
        }
    }

    @Test
    void quadsKeepTheirOriginalVertexAndUvOrder() {
        BBMesh mesh = parseMesh("""
                "faces": {
                  "quad": {
                    "texture": 0,
                    "uv": {"a":[0,0],"b":[16,0],"c":[16,16],"d":[0,16]},
                    "vertices": ["a","b","c","d"]
                  }
                }
                """, """
                "vertices": {"a":[0,0,0],"b":[16,0,0],"c":[16,16,0],"d":[0,16,0]}
                """);

        assertEquals(1, mesh.faces.size());
        BBFace face = mesh.faces.get(0);
        assertVertex(face.vertices[0], 0f, 0f, 0f, 0f, 0f);
        assertVertex(face.vertices[1], 1f, 0f, 0f, 1f, 0f);
        assertVertex(face.vertices[2], 1f, 1f, 0f, 1f, 1f);
        assertVertex(face.vertices[3], 0f, 1f, 0f, 0f, 1f);
    }

    @Test
    void polygonsWithMoreThanFourVerticesAreFanTriangulated() {
        BBMesh mesh = parseMesh("""
                "faces": {
                  "pentagon": {
                    "texture": 0,
                    "uv": {"a":[0,0],"b":[16,0],"c":[16,16],"d":[0,16],"e":[-8,8]},
                    "vertices": ["a","b","c","d","e"]
                  }
                }
                """, """
                "vertices": {"a":[0,0,0],"b":[16,0,0],"c":[16,16,0],
                             "d":[0,16,8],"e":[-8,8,4]}
                """);

        // 5 vertices -> fan (0,1,2), (0,2,3), (0,3,4): three QUADS-compatible triangles.
        assertEquals(3, mesh.faces.size());
        for (BBFace face : mesh.faces) {
            assertEquals(4, face.vertices.length);
            assertTrue(face.texture != null, "triangulated faces keep the source texture");
        }
        // The fan triangles are not coplanar, so each one must get its own normal. A stale
        // "always use the first three vertices" normal would leave every face pointing +Z.
        assertEquals(1f, mesh.faces.get(0).vertices[0].nz, 1.0E-6f);
        assertTrue(mesh.faces.get(1).vertices[0].ny < -0.4f,
                "second fan triangle must use its own normal");
        assertTrue(mesh.faces.get(2).vertices[0].ny < -0.4f,
                "third fan triangle must use its own normal");
        assertTrue(mesh.faces.get(1).vertices[0].nx > 0.4f);
        assertEquals(0f, mesh.faces.get(2).vertices[0].nx, 1.0E-6f);
    }

    private static void assertVertex(BBFace.BBVertex vertex, float x, float y, float z,
                                     float u, float v) {
        assertEquals(x, vertex.x, 1.0E-6f);
        assertEquals(y, vertex.y, 1.0E-6f);
        assertEquals(z, vertex.z, 1.0E-6f);
        assertEquals(u, vertex.u, 1.0E-6f);
        assertEquals(v, vertex.v, 1.0E-6f);
    }

    private static BBMesh parseMesh(String faces, String vertices) {
        String json = """
                {
                  "meta": {"format_version":"4.10","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [{"uuid":"texture-uuid","id":"0","name":"tex.png",
                                "width":16,"height":16,"uv_width":16,"uv_height":16}],
                  "elements": [{
                    "type":"mesh",
                    "uuid":"mesh-uuid",
                    "name":"hull",
                    "origin":[0,0,0],
                    %s,
                    %s
                  }],
                  "outliner": ["mesh-uuid"]
                }
                """.formatted(vertices, faces);
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        BBModel model = new BBModel(object, Identifier.fromNamespaceAndPath("test", "mesh_faces"));
        BBObject mesh = model.objects.get("mesh-uuid");
        assertNotNull(mesh, "mesh element must parse");
        assertTrue(mesh instanceof BBMesh);
        return (BBMesh) mesh;
    }
}