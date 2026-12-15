package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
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

    private static float[] vertexCentroid(Map<String, float[]> positions) {
        if (positions.isEmpty()) {
            return null;
        }
        float[] center = new float[3];
        for (float[] point : positions.values()) {
            center[0] += point[0];
            center[1] += point[1];
            center[2] += point[2];
        }
        center[0] /= positions.size();
        center[1] /= positions.size();
        center[2] /= positions.size();
        return center;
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
     * Orders a face's vertex identifiers into a simple (non self-intersecting) ring.
     *
     * <p>Blockbench does not guarantee that {@code mesh.faces[].vertices} is stored in ring
     * order: community meshes commonly store a quad as {@code v0, v1, v3, v2} (a "bow tie"),
     * which vanilla's four-vertex QUADS pipeline renders as two crossing triangles — one half
     * flips away and the other raises spiky slivers. Sorting the vertices by their polar angle
     * around the face centroid in the face plane restores the authored ring while preserving the
     * original winding direction and UV binding. The first authored vertex stays first so a
     * well-formed quad is emitted exactly as before.</p>
     *
     * @param elementCenter average position of every vertex in the mesh element, used to point
     *                      each sorted face outward; {@code null} keeps the authored winding
     */
    static List<String> orderFaceVertices(List<String> identifiers, Map<String, float[]> positions) {
        return orderFaceVertices(identifiers, positions, null);
    }

    static List<String> orderFaceVertices(List<String> identifiers, Map<String, float[]> positions,
                                          float[] elementCenter) {
        int count = identifiers.size();
        if (count < 3) {
            return identifiers;
        }
        float[] centroid = new float[3];
        double nx = 0.0;
        double ny = 0.0;
        double nz = 0.0;
        for (int index = 0; index < count; index++) {
            float[] current = positions.get(identifiers.get(index));
            float[] next = positions.get(identifiers.get((index + 1) % count));
            if (current == null || next == null) {
                return identifiers;
            }
            centroid[0] += current[0];
            centroid[1] += current[1];
            centroid[2] += current[2];
            // Newell normal: stable for planar polygons regardless of authored vertex order.
            nx += (current[1] - next[1]) * (current[2] + next[2]);
            ny += (current[2] - next[2]) * (current[0] + next[0]);
            nz += (current[0] - next[0]) * (current[1] + next[1]);
        }
        centroid[0] /= count;
        centroid[1] /= count;
        centroid[2] /= count;
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(length > 1.0E-6) || !Double.isFinite(length)) {
            // A bow-tie quad (v0, v1, v3, v2) cancels its Newell normal exactly. Fall back to the
            // largest non-degenerate triangle of the face, which is always parallel to the plane.
            double best = 0.0;
            for (int i = 0; i < count && !(best > 1.0E-6); i++) {
                float[] p0 = positions.get(identifiers.get(i));
                for (int j = i + 1; j < count; j++) {
                    float[] p1 = positions.get(identifiers.get(j));
                    for (int k = j + 1; k < count; k++) {
                        float[] p2 = positions.get(identifiers.get(k));
                        double ax = p1[0] - p0[0];
                        double ay = p1[1] - p0[1];
                        double az = p1[2] - p0[2];
                        double bx = p2[0] - p0[0];
                        double by = p2[1] - p0[1];
                        double bz = p2[2] - p0[2];
                        double cx = ay * bz - az * by;
                        double cy = az * bx - ax * bz;
                        double cz = ax * by - ay * bx;
                        double candidate = Math.sqrt(cx * cx + cy * cy + cz * cz);
                        if (candidate > best) {
                            best = candidate;
                            nx = cx;
                            ny = cy;
                            nz = cz;
                        }
                    }
                }
            }
            length = best;
            if (!(length > 1.0E-6) || !Double.isFinite(length)) {
                return identifiers;
            }
        }
        nx /= length;
        ny /= length;
        nz /= length;
        // Pick an in-plane reference axis that is not parallel to the normal.
        double refX = 0.0;
        double refY = 0.0;
        double refZ = 0.0;
        if (Math.abs(nx) <= Math.abs(ny) && Math.abs(nx) <= Math.abs(nz)) {
            refX = 1.0;
        } else if (Math.abs(ny) <= Math.abs(nz)) {
            refY = 1.0;
        } else {
            refZ = 1.0;
        }
        double ux = ny * refZ - nz * refY;
        double uy = nz * refX - nx * refZ;
        double uz = nx * refY - ny * refX;
        double uLength = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (!(uLength > 1.0E-6)) {
            return identifiers;
        }
        ux /= uLength;
        uy /= uLength;
        uz /= uLength;
        // v = n x u completes a right-handed frame, so increasing atan2 is a counter-clockwise
        // ring around the Newell normal (the same winding the authored face had).
        double vx = ny * uz - nz * uy;
        double vy = nz * ux - nx * uz;
        double vz = nx * uy - ny * ux;

        final double[] angle = new double[count];
        Integer[] order = new Integer[count];
        for (int index = 0; index < count; index++) {
            float[] point = positions.get(identifiers.get(index));
            double dx = point[0] - centroid[0];
            double dy = point[1] - centroid[1];
            double dz = point[2] - centroid[2];
            angle[index] = Math.atan2(dx * vx + dy * vy + dz * vz,
                    dx * ux + dy * uy + dz * uz);
            order[index] = index;
        }
        Arrays.sort(order, Comparator.comparingDouble(index -> angle[index]));

        List<String> sorted = new ArrayList<>(count);
        for (Integer index : order) {
            sorted.add(identifiers.get(index));
        }
        // Keep the authored first vertex as the ring start so an already-valid face keeps its
        // exact vertex order (and therefore its exact UV order).
        int start = sorted.indexOf(identifiers.get(0));
        List<String> ring = sorted;
        if (start > 0) {
            ring = new ArrayList<>(count);
            ring.addAll(sorted.subList(start, count));
            ring.addAll(sorted.subList(0, start));
        }
        return orientOutward(ring, positions, elementCenter);
    }

    /**
     * A community mesh may author a face with the opposite winding; with back-face culling off the
     * geometry is still visible, but the inherited normal lights the whole face like a black
     * reverse patch. Point each face away from the element's own vertex centroid. Thin sheets have
     * a centroid on the face itself, so their authored winding is preserved untouched.
     */
    private static List<String> orientOutward(List<String> ring, Map<String, float[]> positions,
                                              float[] elementCenter) {
        int count = ring.size();
        if (elementCenter == null || count < 3) {
            return ring;
        }
        double cx = 0.0;
        double cy = 0.0;
        double cz = 0.0;
        for (String identifier : ring) {
            float[] point = positions.get(identifier);
            cx += point[0];
            cy += point[1];
            cz += point[2];
        }
        cx /= count;
        cy /= count;
        cz /= count;
        float[] normal = getNormal(ring, positions, 0, 1, 2);
        double dot = normal[0] * (cx - elementCenter[0])
                + normal[1] * (cy - elementCenter[1])
                + normal[2] * (cz - elementCenter[2]);
        if (dot >= -1.0E-6) {
            return ring;
        }
        List<String> flipped = new ArrayList<>(count);
        flipped.add(ring.get(0));
        for (int index = count - 1; index >= 1; index--) {
            flipped.add(ring.get(index));
        }
        return flipped;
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
        float[] elementCenter = vertexCentroid(positions);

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
                    List<String> ring = orderFaceVertices(vertexIdentifiers, positions, elementCenter);
                    addFace(model, ring, positions, uvs, texture, 0, 1, 2, 2);
                } else if (size == 4) {
                    List<String> ring = orderFaceVertices(vertexIdentifiers, positions, elementCenter);
                    addFace(model, ring, positions, uvs, texture, 0, 1, 2, 3);
                } else {
                    // Fan triangulation keeps every authored polygon visible; each triangle is
                    // emitted as the same degenerate quad used for native 3-vertex faces.
                    List<String> ring = orderFaceVertices(vertexIdentifiers, positions, elementCenter);
                    for (int index = 1; index < ring.size() - 1; index++) {
                        addFace(model, ring, positions, uvs, texture,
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
