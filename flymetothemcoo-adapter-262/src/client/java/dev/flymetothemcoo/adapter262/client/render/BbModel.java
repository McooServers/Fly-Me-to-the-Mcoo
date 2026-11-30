package dev.flymetothemcoo.adapter262.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal static BlockBench model used by the G3 render slice. Only cube elements are parsed;
 * bone animations and mesh elements are intentionally deferred.
 */
public final class BbModel {
    public static final BbModel EMPTY = new BbModel(List.of(), 0.0f, 0.0f, 0.0f, 1.0f);

    public final List<Cube> cubes;
    public final float centerX;
    public final float minY;
    public final float centerZ;
    public final float scale;

    private BbModel(List<Cube> cubes, float centerX, float minY, float centerZ, float scale) {
        this.cubes = cubes;
        this.centerX = centerX;
        this.minY = minY;
        this.centerZ = centerZ;
        this.scale = scale;
    }

    public static BbModel parse(JsonObject root) {
        JsonArray elements = root.getAsJsonArray("elements");
        if (elements == null) {
            return EMPTY;
        }

        List<Cube> cubes = new ArrayList<>();
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;

        for (JsonElement element : elements) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject object = element.getAsJsonObject();
            if (!object.has("from") || !object.has("to") || !object.has("type")
                    || !"cube".equals(object.get("type").getAsString())) {
                continue;
            }

            float[] from = vec(object, "from", new float[] {0, 0, 0});
            float[] to = vec(object, "to", new float[] {1, 1, 1});
            float[] origin = vec(object, "origin", new float[] {
                    (from[0] + to[0]) * 0.5f,
                    (from[1] + to[1]) * 0.5f,
                    (from[2] + to[2]) * 0.5f
            });
            float[] rotation = vec(object, "rotation", new float[] {0, 0, 0});

            cubes.add(new Cube(from, to, origin, rotation));
            minX = Math.min(minX, Math.min(from[0], to[0]));
            minY = Math.min(minY, Math.min(from[1], to[1]));
            minZ = Math.min(minZ, Math.min(from[2], to[2]));
            maxX = Math.max(maxX, Math.max(from[0], to[0]));
            maxZ = Math.max(maxZ, Math.max(from[2], to[2]));
        }

        if (cubes.isEmpty()) {
            return EMPTY;
        }

        float width = Math.max(0.001f, maxX - minX);
        float depth = Math.max(0.001f, maxZ - minZ);
        float targetSize = 2.0f;
        float scale = targetSize / Math.max(width, depth);
        return new BbModel(List.copyOf(cubes), (minX + maxX) * 0.5f, minY, (minZ + maxZ) * 0.5f, scale);
    }

    private static float[] vec(JsonObject object, String key, float[] fallback) {
        if (!object.has(key)) {
            return fallback;
        }
        JsonArray array = object.getAsJsonArray(key);
        if (array == null || array.size() < 3) {
            return fallback;
        }
        return new float[] {
                array.get(0).getAsFloat(),
                array.get(1).getAsFloat(),
                array.get(2).getAsFloat()
        };
    }

    public static final class Cube {
        public final float[] from;
        public final float[] to;
        public final float[] origin;
        public final float[] rotation;

        private Cube(float[] from, float[] to, float[] origin, float[] rotation) {
            this.from = from;
            this.to = to;
            this.origin = origin;
            this.rotation = rotation;
        }
    }
}