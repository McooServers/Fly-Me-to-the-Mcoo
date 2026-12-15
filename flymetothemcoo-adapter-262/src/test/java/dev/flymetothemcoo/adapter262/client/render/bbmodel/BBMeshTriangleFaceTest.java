package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    @Test
    void bowTieQuadIsRestoredIntoASimpleRingBeforeEmission() {
        // Blockbench community meshes frequently store a quad as v0, v1, v3, v2. Emitting that
        // order makes vanilla draw two crossing triangles: one half flips away and the other
        // raises a triangular sliver (the Jurassic Park Jeep tyre/hood holes).
        BBMesh mesh = parseMesh("""
                "faces": {
                  "quad": {
                    "texture": 0,
                    "uv": {"a":[0,0],"b":[16,0],"c":[16,16],"d":[0,16]},
                    "vertices": ["a","b","d","c"]
                  }
                }
                """, """
                "vertices": {"a":[0,0,0],"b":[16,0,0],"c":[16,16,0],"d":[0,16,0]}
                """);

        assertEquals(1, mesh.faces.size());
        BBFace face = mesh.faces.get(0);
        // Ring order restored; UVs travel with their vertex identifiers.
        assertVertex(face.vertices[0], 0f, 0f, 0f, 0f, 0f);
        assertVertex(face.vertices[1], 1f, 0f, 0f, 1f, 0f);
        assertVertex(face.vertices[2], 1f, 1f, 0f, 1f, 1f);
        assertVertex(face.vertices[3], 0f, 1f, 0f, 0f, 1f);
        for (BBFace.BBVertex vertex : face.vertices) {
            assertEquals(0f, vertex.nx, 1.0E-6f);
            assertEquals(0f, vertex.ny, 1.0E-6f);
            assertEquals(1f, vertex.nz, 1.0E-6f);
        }
        assertTrue(isSimpleRing(face), "restored quad must not self-intersect");
    }

    @Test
    void unorderedPentagonIsRestoredBeforeFanTriangulation() {
        Map<String, float[]> positions = new LinkedHashMap<>();
        positions.put("a", new float[]{0f, 0f, 0f});
        positions.put("b", new float[]{16f, 0f, 0f});
        positions.put("c", new float[]{16f, 16f, 0f});
        positions.put("d", new float[]{0f, 16f, 0f});
        positions.put("e", new float[]{-8f, 8f, 0f});
        List<String> ordered = BBMesh.orderFaceVertices(
                List.of("a", "c", "b", "e", "d"), positions);

        assertEquals("a", ordered.get(0), "the authored first vertex starts the restored ring");
        assertEquals(Set.of("a", "b", "c", "d", "e"), Set.copyOf(ordered));
        assertTrue(isSimpleRing(ordered, positions), "restored pentagon must not self-intersect");
        // Both valid rings (a,b,c,d,e) and its reverse (a,e,d,c,b) are accepted; what matters is
        // that all five vertices form one simple polygon without crossing edges.
        assertEquals(5, ordered.size());
    }

    @Test
    void oppositeAuthoredWindingIsFlippedToFaceOutward() {
        // Two faces of a cube-like element: "top" is authored outward (+Y), "side" is authored
        // inward (-X). After the ring fix both normals must point away from the element centroid.
        BBMesh mesh = parseMesh("""
                "faces": {
                  "top": {
                    "texture": 0,
                    "uv": {"a":[0,0],"b":[16,0],"c":[16,16],"d":[0,16]},
                    "vertices": ["a","b","c","d"]
                  },
                  "inward": {
                    "texture": 0,
                    "uv": {"e":[0,0],"h":[16,0],"g":[16,16],"f":[0,16]},
                    "vertices": ["e","h","g","f"]
                  }
                }
                """, """
                "vertices": {
                  "a":[0,16,0],"b":[16,16,0],"c":[16,16,16],"d":[0,16,16],
                  "e":[0,0,0],"f":[0,0,16],"g":[0,16,16],"h":[0,16,0]
                }
                """);

        assertEquals(2, mesh.faces.size());
        BBFace top = mesh.faces.get(0);
        BBFace side = mesh.faces.get(1);
        assertTrue(top.vertices[0].ny > 0.9f, "top face must keep its outward +Y normal");
        assertTrue(side.vertices[0].nx < -0.9f, "inward-authored side face must be flipped to -X");
    }

    private static boolean isSimpleRing(List<String> ring, Map<String, float[]> positions) {
        float[] n = null;
        for (int i = 0; i < ring.size(); i++) {
            float[] a = positions.get(ring.get(i));
            float[] b = positions.get(ring.get((i + 1) % ring.size()));
            float[] c = positions.get(ring.get((i + 2) % ring.size()));
            float ax = b[0] - a[0];
            float ay = b[1] - a[1];
            float az = b[2] - a[2];
            float bx = c[0] - b[0];
            float by = c[1] - b[1];
            float bz = c[2] - b[2];
            float cx = ay * bz - az * by;
            float cy = az * bx - ax * bz;
            float cz = ax * by - ay * bx;
            if (cx * cx + cy * cy + cz * cz < 1.0E-9f) {
                continue;
            }
            if (n == null) {
                n = new float[]{cx, cy, cz};
            } else if (n[0] * cx + n[1] * cy + n[2] * cz <= 0f) {
                return false;
            }
        }
        return n != null;
    }

    /** Cross products of consecutive edges must all point at the same normal. */
    private static boolean isSimpleRing(BBFace face) {
        float[] n = null;
        BBFace.BBVertex[] v = face.vertices;
        for (int i = 0; i < v.length; i++) {
            BBFace.BBVertex a = v[i];
            BBFace.BBVertex b = v[(i + 1) % v.length];
            BBFace.BBVertex c = v[(i + 2) % v.length];
            float ax = b.x - a.x;
            float ay = b.y - a.y;
            float az = b.z - a.z;
            float bx = c.x - b.x;
            float by = c.y - b.y;
            float bz = c.z - b.z;
            float cx = ay * bz - az * by;
            float cy = az * bx - ax * bz;
            float cz = ax * by - ay * bx;
            if (cx * cx + cy * cy + cz * cz < 1.0E-9f) {
                continue;
            }
            if (n == null) {
                n = new float[]{cx, cy, cz};
            } else if (n[0] * cx + n[1] * cy + n[2] * cz <= 0f) {
                return false;
            }
        }
        return true;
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