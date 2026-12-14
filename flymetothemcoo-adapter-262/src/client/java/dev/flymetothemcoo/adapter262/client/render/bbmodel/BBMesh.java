package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

public class BBMesh extends BBObject implements BBFaceContainer {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/bbmodel");
    public final List<BBFace> faces = new LinkedList<>();

    private static Map<String, float[]> getArrayMap(JsonElement element, int size) {
        Map<String, float[]> vertices = new HashMap<>();
        if (element == null || element.isJsonNull() || !element.isJsonObject()) {
            return vertices;
        }
        element.getAsJsonObject().entrySet().forEach(entry -> {
            JsonElement raw = entry.getValue();
            if (raw == null || !raw.isJsonArray()) {
                return;
            }
            JsonArray j = raw.getAsJsonArray();
            float[] v = new float[size];
            for (int i = 0; i < size; i++) {
                JsonElement value = i < j.size() ? j.get(i) : null;
                if (value == null || !value.isJsonPrimitive()
                        || !value.getAsJsonPrimitive().isNumber()) {
                    // Community meshes routinely leave a few face UVs as [null, null]; treating
                    // them as (0,0) would render a visible texture-corner artefact, so the face is
                    // dropped by the missing-UV guard in addFace instead.
                    return;
                }
                v[i] = value.getAsFloat();
            }
            vertices.put(entry.getKey(), v);
        });
        return vertices;
    }

    private static float[] getNormal(List<String> vertexIdentifiers, Map<String, float[]> positions,
                                    int first, int second, int third) {
        float[] p1 = positions.get(vertexIdentifiers.get(first));
        float[] p2 = positions.get(vertexIdentifiers.get(second));
        float[] p3 = positions.get(vertexIdentifiers.get(third));

        float[] v1 = new float[]{p2[0] - p1[0], p2[1] - p1[1], p2[2] - p1[2]};
        float[] v2 = new float[]{p3[0] - p1[0], p3[1] - p1[1], p3[2] - p1[2]};

        float[] normal = new float[]{
                v1[1] * v2[2] - v1[2] * v2[1],
                v1[2] * v2[0] - v1[0] * v2[2],
                v1[0] * v2[1] - v1[1] * v2[0]
        };

        float length = (float) Math.sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2]);
        if (length < 1.0E-6f) {
            // Degenerate triangle (repeated vertices): keep a finite normal instead of NaN.
            return new float[] {0f, 1f, 0f};
        }
        normal[0] /= length;
        normal[1] /= length;
        normal[2] /= length;

        return normal;
    }

    /**
     * Emits one quad using four vertex identifiers. Triangles are emitted as a degenerate quad
     * {@code (v0, v1, v2, v2)} because the vanilla {@code QUADS} pipeline requires four vertices;
     * the repeated vertex contributes no area and keeps texture/normal order intact.
     */
    private void addFace(BBModel model, List<String> vertexIdentifiers, Map<String, float[]> positions,
                         Map<String, float[]> uvs, BBTexture texture, int a, int b, int c, int d) {
        float[] n = getNormal(vertexIdentifiers, positions, a, b, c);
        float textureWidth = model.getTextureWidth(texture);
        float textureHeight = model.getTextureHeight(texture);
        int[] order = {a, b, c, d};
        BBFace.BBVertex[] vertices = new BBFace.BBVertex[4];
        for (int index = 0; index < order.length; index++) {
            String identifier = vertexIdentifiers.get(order[index]);
            float[] uv = uvs.get(identifier);
            float[] pos = positions.get(identifier);
            if (uv == null || pos == null) {
                LOGGER.warn("Face vertex {} missing position/uv in model: {}!", identifier, model.id);
                return;
            }

            BBFace.BBVertex vd = new BBFace.BBVertex();
            vd.x = pos[0] / 16.0f;
            vd.y = pos[1] / 16.0f;
            vd.z = pos[2] / 16.0f;
            vd.nx = n[0];
            vd.ny = n[1];
            vd.nz = n[2];
            vd.u = uv[0] / textureWidth;
            vd.v = uv[1] / textureHeight;
            vertices[index] = vd;
        }

        BBFace f = new BBFace(vertices);
        f.texture = texture;
        this.faces.add(f);
    }

    public BBMesh(JsonObject element, BBModel model) {
        super(element);

        // Get the vertex positions
        Map<String, float[]> positions = getArrayMap(element.get("vertices"), 3);

        element.get("faces").getAsJsonObject().entrySet().forEach(face -> {
            JsonObject faceObject = face.getValue().getAsJsonObject();

            if (!BbUtil.isNull(faceObject, "texture")) {
                // Get the texture
                int id = BbUtil.getIntElement(faceObject, "texture");
                BBTexture texture = model.getTexture(id);

                // Get the uv
                Map<String, float[]> uvs = getArrayMap(faceObject.get("uv"), 2);

                // Get the vertex identifiers spanning the face
                List<String> vertexIdentifiers = new LinkedList<>();
                for (JsonElement jsonElement : faceObject.getAsJsonArray("vertices")) {
                    vertexIdentifiers.add(jsonElement.getAsString());
                }

                int size = vertexIdentifiers.size();
                if (size < 3) {
                    LOGGER.warn("Face with {} vertices found in model: {}!", size, model.id);
                } else if (size == 3) {
                    addFace(model, vertexIdentifiers, positions, uvs, texture, 0, 1, 2, 2);
                } else if (size == 4) {
                    addFace(model, vertexIdentifiers, positions, uvs, texture, 0, 1, 2, 3);
                } else {
                    // Fan triangulation keeps every authored polygon visible; each triangle is
                    // emitted as the same degenerate quad used for native 3-vertex faces.
                    for (int index = 1; index < size - 1; index++) {
                        addFace(model, vertexIdentifiers, positions, uvs, texture,
                                0, index, index + 1, index + 1);
                    }
                }
            }
        });
    }

    @Override
    public Iterable<BBFace> getFaces() {
        return faces;
    }
}
