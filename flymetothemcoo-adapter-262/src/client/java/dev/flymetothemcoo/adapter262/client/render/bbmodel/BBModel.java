package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Static BlockBench model graph ported from ImmersiveAircraft 26.2 (GPL-3.0).
 * Animations are intentionally omitted from this slice; cubes, meshes, bones and textures are kept.
 */
public final class BBModel {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/bbmodel");

    public final BBMeta meta;
    public final List<BBTexture> textures = new LinkedList<>();
    public final List<BBAnimation> animations = new LinkedList<>();
    public final LinkedList<BBObject> root = new LinkedList<>();
    public final HashMap<String, BBObject> objects = new HashMap<>();
    public final HashMap<String, BBObject> objectsByName = new HashMap<>();
    public final float textureWidth;
    public final float textureHeight;
    public final Identifier id;

    public final float minX;
    public final float minY;
    public final float minZ;
    public final float maxX;
    public final float maxY;
    public final float maxZ;
    public final float scale;
    /** Geometry centre in model (block) units; previews rotate around this point. */
    private final float centerX;
    private final float centerY;
    private final float centerZ;
    /** Max distance from the centre to any rendered vertex, clamped to a safe minimum. */
    private final float boundingRadius;
    /** True when the outliner contains a real {@code lod1} bone; drives graceful LOD fallback. */
    public final boolean hasLod1Bone;

    public BBModel(JsonObject model, Identifier identifier) {
        this.meta = new BBMeta(model.get("meta"));
        this.id = identifier;

        JsonObject resolution = model.get("resolution").getAsJsonObject();
        this.textureWidth = resolution.get("width").getAsFloat();
        this.textureHeight = resolution.get("height").getAsFloat();

        model.get("textures").getAsJsonArray().forEach(element -> {
            textures.add(new BBTexture(element.getAsJsonObject(), identifier));
        });

        if (model.has("animations")) {
            model.get("animations").getAsJsonArray().forEach(element ->
                    animations.add(new BBAnimation(element.getAsJsonObject())));
        }

        model.get("elements").getAsJsonArray().forEach(element -> {
            JsonObject object = element.getAsJsonObject();
            String type = object.get("type").getAsString();
            if ("cube".equals(type)) {
                BBCube cube = new BBCube(object, this);
                objects.put(cube.uuid, cube);
                objectsByName.put(cube.name, cube);
            } else if ("mesh".equals(type)) {
                BBMesh mesh = new BBMesh(object, this);
                objects.put(mesh.uuid, mesh);
                objectsByName.put(mesh.name, mesh);
            } else {
                LOGGER.warn("Unknown BlockBench object type {} in {}", type, identifier);
            }
        });

        model.get("outliner").getAsJsonArray().forEach(element -> {
            if (element.isJsonPrimitive()) {
                BBObject object = objects.get(element.getAsString());
                if (object != null) {
                    root.add(object);
                } else {
                    LOGGER.warn("BlockBench object {} not found in {}", element.getAsString(), identifier);
                }
            } else {
                BBBone bone = new BBBone(element.getAsJsonObject(), this);
                root.add(bone);
                objects.put(bone.uuid, bone);
                objectsByName.put(bone.name, bone);
            }
        });

        float x0 = Float.POSITIVE_INFINITY;
        float y0 = Float.POSITIVE_INFINITY;
        float z0 = Float.POSITIVE_INFINITY;
        float x1 = Float.NEGATIVE_INFINITY;
        float y1 = Float.NEGATIVE_INFINITY;
        float z1 = Float.NEGATIVE_INFINITY;
        for (BBObject object : objects.values()) {
            if (object instanceof BBFaceContainer container) {
                for (BBFace face : container.getFaces()) {
                    for (BBFace.BBVertex vertex : face.vertices) {
                        x0 = Math.min(x0, vertex.x);
                        y0 = Math.min(y0, vertex.y);
                        z0 = Math.min(z0, vertex.z);
                        x1 = Math.max(x1, vertex.x);
                        y1 = Math.max(y1, vertex.y);
                        z1 = Math.max(z1, vertex.z);
                    }
                }
            }
        }

        if (x0 == Float.POSITIVE_INFINITY) {
            this.minX = 0.0f;
            this.minY = 0.0f;
            this.minZ = 0.0f;
            this.maxX = 0.0f;
            this.maxY = 0.0f;
            this.maxZ = 0.0f;
            this.scale = 1.0f;
            this.centerX = 0.0f;
            this.centerY = 0.0f;
            this.centerZ = 0.0f;
            this.boundingRadius = 0.5f;
        } else {
            this.minX = x0;
            this.minY = y0;
            this.minZ = z0;
            this.maxX = x1;
            this.maxY = y1;
            this.maxZ = z1;
            float width = Math.max(0.001f, x1 - x0);
            float depth = Math.max(0.001f, z1 - z0);
            this.scale = 2.5f / Math.max(width, depth);
            this.centerX = (x0 + x1) * 0.5f;
            this.centerY = (y0 + y1) * 0.5f;
            this.centerZ = (z0 + z1) * 0.5f;
            this.boundingRadius = computeBoundingRadius(centerX, centerY, centerZ);
        }
        this.hasLod1Bone = hasBoneNamed(root, "lod1");
    }

    /**
     * Computes the largest distance from {@code (centerX, centerY, centerZ)} to any rendered
     * vertex. Calling this once per parsed model keeps per-frame preview scaling allocation-free.
     */
    private float computeBoundingRadius(float centerX, float centerY, float centerZ) {
        float radiusSq = 0.0f;
        for (BBObject object : objects.values()) {
            if (object instanceof BBFaceContainer container) {
                for (BBFace face : container.getFaces()) {
                    for (BBFace.BBVertex vertex : face.vertices) {
                        float dx = vertex.x - centerX;
                        float dy = vertex.y - centerY;
                        float dz = vertex.z - centerZ;
                        radiusSq = Math.max(radiusSq, dx * dx + dy * dy + dz * dz);
                    }
                }
            }
        }
        return Math.max(0.5f, (float) Math.sqrt(radiusSq));
    }

    public float centerX() {
        return centerX;
    }

    public float centerY() {
        return centerY;
    }

    public float centerZ() {
        return centerZ;
    }

    public float boundingRadius() {
        return boundingRadius;
    }

    private static boolean hasBoneNamed(List<BBObject> objects, String name) {
        for (BBObject object : objects) {
            if (object instanceof BBBone bone) {
                if (name.equalsIgnoreCase(bone.name) || hasBoneNamed(bone.children, name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when the outliner contains a bone whose name matches case-insensitively. */
    public boolean hasBoneNamed(String name) {
        return name != null && hasBoneNamed(root, name);
    }

    public float getTextureWidth(BBTexture texture) {
        return meta.modelFormat.equals("free") ? texture.uvWidth : textureWidth;
    }

    public float getTextureHeight(BBTexture texture) {
        return meta.modelFormat.equals("free") ? texture.uvHeight : textureHeight;
    }

    public BBTexture getTexture(int textureId) {
        return textureId >= 0 && textureId < textures.size() ? textures.get(textureId) : BBTexture.MISSING;
    }
}