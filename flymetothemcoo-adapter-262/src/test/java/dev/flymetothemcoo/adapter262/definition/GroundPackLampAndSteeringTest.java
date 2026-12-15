package dev.flymetothemcoo.adapter262.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBAnimator;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBAnimation;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBAnimationVariables;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBBone;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModel;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBObject;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BbUtil;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import dev.flymetothemcoo.core.pack.PackReloadPlanner.EntryResult;
import dev.flymetothemcoo.core.render.LightDefinition;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * P6-5 batch 11 issue 2/3: every lamp anchor must land on the authored lens geometry, and a
 * tilted steering wheel must spin in its own disc plane through a two-layer bone rig.
 *
 * <p>The light renderer invokes {@code onBone} with the pose origin at the bone origin, so a
 * component position is bone-local. This test reconstructs the exact static bone matrix from the
 * packed model and compares {@code bone * pos} with the lamp lens centres measured from the cube
 * geometry (x/y/z in unscaled model blocks). The steering test evaluates the shipped
 * {@code ground_drive} animator at five steering values and asserts the disc normal is invariant.
 * </p>
 */
class GroundPackLampAndSteeringTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("GroundPackLampAndSteeringTest");
    private static final Map<String, String> ARCHIVES = new LinkedHashMap<>();

    static {
        ARCHIVES.put("福特野马65.zip", "ford_mustang_65:mustang_65");
        ARCHIVES.put("福特野马65赛道版.zip", "ford_mustang_65_race:mustang_65_race");
        ARCHIVES.put("侏罗纪公园吉普.zip", "jurassic_park_jeep:jurassic_park_jeep");
    }

    @Test
    void lampAnchorsMatchTheAuthoredLampGeometry() {
        Map<String, LoadedPack> packs = loadPacks();
        for (String archive : ARCHIVES.keySet()) {
            LoadedPack pack = packs.get(archive);
            BBModel model = parseModel(pack);
            LightDefinition.Result lights = LightDefinition.parse(new String(
                    asset(pack, PackAssetRef.KIND_LIGHTS), StandardCharsets.UTF_8));
            for (LightDefinition light : lights.lights()) {
                String variable = light.brightnessAnimations().isEmpty()
                        ? "" : light.brightnessAnimations().get(0).variable();
                Matrix4f bone = findBoneMatrix(model, light.objectName());
                assertNotNull(bone, () -> archive + " light bone not found: " + light.objectName());
                List<Vector3f> worlds = new ArrayList<>();
                for (LightDefinition.BlendableComponent component
                        : light.blendableComponents()) {
                    Vector3f world = new Vector3f(component.pos());
                    bone.transformPosition(world);
                    worlds.add(world);
                }
                // The local z of a tail lamp is positive because its bone origin is behind the
                // body; classify front/rear from the reconstructed world coordinate instead.
                boolean front = worlds.get(0).z() > 0.0f;
                List<float[]> expected = expectedLamps(archive, variable, front);
                assertEquals(expected.size(), worlds.size(),
                        () -> archive + " " + variable + " component count");
                for (Vector3f world : worlds) {
                    float best = Float.MAX_VALUE;
                    for (float[] target : expected) {
                        float dx = world.x - target[0];
                        float dy = world.y - target[1];
                        float dz = world.z - target[2];
                        best = Math.min(best, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
                    }
                    final float missing = best;
                    assertTrue(missing < 0.05f, () -> archive + " " + variable
                            + " lamp at " + world + " misses the authored lens by " + missing);
                }
            }
        }
    }

    @Test
    void steeringWheelKeepsItsDiscNormalWhileItSpins() {
        Map<String, LoadedPack> packs = loadPacks();
        for (String archive : ARCHIVES.keySet()) {
            LoadedPack pack = packs.get(archive);
            BBModel model = parseModel(pack);
            List<BBBone> columns = new ArrayList<>();
            for (BBObject object : model.objectsByName.values()) {
                if (object instanceof BBBone bone && bone.name.endsWith("_column")) {
                    columns.add(bone);
                }
            }
            assertFalse(columns.isEmpty(), () -> archive + " has no steering column");
            BBAnimation animation = model.findAnimation("ground_drive");
            assertNotNull(animation);
            for (BBBone column : columns) {
                BBBone pivot = column.children.stream()
                        .filter(BBBone.class::isInstance)
                        .map(BBBone.class::cast)
                        .findFirst().orElse(null);
                assertNotNull(pivot, () -> archive + " column has no pivot child");
                String columnName = column.name;
                String pivotName = pivot.name;
                assertTrue(pivot.rotation.lengthSquared() < 1.0E-8f,
                        () -> archive + " " + pivotName + " must keep a zero static rotation");
                assertTrue(column.rotation.lengthSquared() > 1.0E-6f,
                        () -> archive + " " + columnName + " must keep the authored tilt");
                BBAnimator animator = animation.findAnimator(pivot.uuid, pivot.name, true);
                assertNotNull(animator, () -> archive + " missing steering animator");

                Vector3f reference = null;
                Matrix4f halfLeft = null;
                Matrix4f halfRight = null;
                for (float steer : new float[] {-1f, -0.5f, 0f, 0.5f, 1f}) {
                    BBAnimationVariables.set("steering_wheel", steer);
                    Vector3f rotation = animator.sample(animation,
                            BBAnimator.Channel.ROTATION, 0.0f);
                    Matrix4f pose = new Matrix4f().rotate(BbUtil.fromXYZ(column.rotation))
                            .rotate(BbUtil.fromXYZ(rotation));
                    Vector3f normal = pose.transformPosition(new Vector3f(0f, 0f, 1f));
                    if (reference == null) {
                        reference = new Vector3f(normal);
                    } else {
                        assertTrue(normal.dot(reference) > 0.9999f,
                                () -> archive + " disc normal flipped at steer=" + steer);
                    }
                    if (steer == -0.5f) {
                        halfLeft = new Matrix4f(pose);
                    } else if (steer == 0.5f) {
                        halfRight = new Matrix4f(pose);
                    }
                }
                BBAnimationVariables.set("steering_wheel", 0f);
                assertNotNull(halfLeft);
                assertNotNull(halfRight);
                Vector3f leftTop = halfLeft.transformPosition(new Vector3f(0f, 1f, 0f));
                Vector3f rightTop = halfRight.transformPosition(new Vector3f(0f, 1f, 0f));
                assertTrue(leftTop.x() * rightTop.x() < 0f,
                        () -> archive + " A/D must turn the wheel top opposite ways");
            }
        }
    }

    @Test
    void packedGroundModelsTouchTheGroundWithAGripTrim() {
        Map<String, LoadedPack> packs = loadPacks();
        for (String archive : ARCHIVES.keySet()) {
            LoadedPack pack = packs.get(archive);
            float trim = pack.definition().model().originOffset().y();
            assertEquals(-0.02f, trim, 1.0E-6f,
                    () -> archive + " must keep the authored ground-contact trim");
            BBModel model = parseModel(pack);
            assertEquals(0.0f, model.minY, 0.002f,
                    () -> archive + " wheel/visual contact plane must sit on model y=0");
            float renderedBottom = model.minY + trim;
            assertTrue(renderedBottom >= -0.03f && renderedBottom <= 0.0f,
                    () -> archive + " rendered bottom " + renderedBottom
                            + " must stay within a 0.02 grip sink");
        }
    }

    /**
     * Lens centres measured by {@code tools/inspect_ground_lamps.py} (geometry plus authored
     * texture pixels) from the prepared models. Batch 12 moved the Mustang tail/brake lamps from
     * the old boot-latch blocks (+/-0.919, 0.672, -2.46) onto the real three-bar lens groups and
     * the Jeep reverse lamp from the tailgate (-1.13) to the white lens directly under the brake
     * lamp (y=0.570).
     */
    private static List<float[]> expectedLamps(String archive, String variable, boolean front) {
        List<float[]> lamps = new ArrayList<>();
        if ("headlight".equals(variable) && front) {
            if (archive.contains("吉普")) {
                lamps.add(new float[] {-0.438f, 0.347f, 1.17f});
                lamps.add(new float[] {0.438f, 0.347f, 1.17f});
            } else if (archive.contains("赛道")) {
                lamps.add(new float[] {-0.844f, 0.656f, 2.44f});
                lamps.add(new float[] {0.844f, 0.656f, 2.44f});
            } else {
                lamps.add(new float[] {-0.844f, 0.719f, 2.46f});
                lamps.add(new float[] {0.844f, 0.719f, 2.46f});
            }
        } else if (archive.contains("吉普")) {
            if ("reverse_light".equals(variable)) {
                lamps.add(new float[] {-0.389f, 0.570f, -1.142f});
                lamps.add(new float[] {0.389f, 0.570f, -1.142f});
            } else {
                lamps.add(new float[] {-0.389f, 0.692f, -1.142f});
                lamps.add(new float[] {0.389f, 0.692f, -1.142f});
            }
        } else if (archive.contains("赛道")) {
            if ("reverse_light".equals(variable)) {
                lamps.add(new float[] {-0.50f, 0.812f, -2.396f});
                lamps.add(new float[] {0.50f, 0.812f, -2.396f});
            } else {
                lamps.add(new float[] {-0.75f, 0.812f, -2.365f});
                lamps.add(new float[] {0.75f, 0.812f, -2.365f});
            }
        } else {
            if ("reverse_light".equals(variable)) {
                lamps.add(new float[] {-0.50f, 0.875f, -2.375f});
                lamps.add(new float[] {0.50f, 0.875f, -2.375f});
            } else {
                lamps.add(new float[] {-0.75f, 0.875f, -2.344f});
                lamps.add(new float[] {0.75f, 0.875f, -2.344f});
            }
        }
        return lamps;
    }

    /**
     * The Jeep reverse lamp must sit on the white lower lens, directly under the red brake lamp:
     * same X/Z, |X| well away from the tailgate centre line, and 0.09-0.13 blocks lower.
     */
    @Test
    void jeepReverseLampSitsDirectlyBelowTheBrakeLamp() {
        LoadedPack pack = loadPacks().get("侏罗纪公园吉普.zip");
        BBModel model = parseModel(pack);
        LightDefinition.Result lights = LightDefinition.parse(new String(
                asset(pack, PackAssetRef.KIND_LIGHTS), StandardCharsets.UTF_8));
        List<Vector3f> brake = worldLampPositions(model, lights, "brake_light");
        List<Vector3f> reverse = worldLampPositions(model, lights, "reverse_light");
        assertEquals(2, brake.size());
        assertEquals(2, reverse.size());
        for (int index = 0; index < 2; index++) {
            Vector3f red = brake.get(index);
            Vector3f white = reverse.get(index);
            assertEquals(Math.abs(red.x()), Math.abs(white.x()), 1.0E-3f,
                    "reverse lamp must keep the brake lamp X");
            assertEquals(red.z(), white.z(), 1.0E-3f,
                    "reverse lamp must keep the brake lamp Z");
            float drop = red.y() - white.y();
            assertTrue(drop >= 0.09f && drop <= 0.13f,
                    "reverse lamp must sit 0.09-0.13 below the brake lamp, drop=" + drop);
            assertTrue(Math.abs(white.x()) > 0.30f,
                    "reverse lamp must never sit on the tailgate centre line, x=" + white.x());
        }
    }

    private static List<Vector3f> worldLampPositions(BBModel model, LightDefinition.Result lights,
                                                      String variable) {
        List<Vector3f> worlds = new ArrayList<>();
        for (LightDefinition light : lights.lights()) {
            String bound = light.brightnessAnimations().isEmpty()
                    ? "" : light.brightnessAnimations().get(0).variable();
            if (!variable.equals(bound)) {
                continue;
            }
            Matrix4f bone = findBoneMatrix(model, light.objectName());
            assertNotNull(bone, "light bone not found: " + light.objectName());
            for (LightDefinition.BlendableComponent component : light.blendableComponents()) {
                Vector3f world = new Vector3f(component.pos());
                bone.transformPosition(world);
                worlds.add(world);
            }
        }
        return worlds;
    }

    private static Matrix4f findBoneMatrix(BBModel model, String name) {
        for (BBObject object : model.root) {
            Matrix4f found = findBoneMatrix(object, new Matrix4f(), name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Matrix4f findBoneMatrix(BBObject object, Matrix4f parent, String name) {
        Matrix4f local = new Matrix4f(parent).translate(object.origin)
                .rotate(BbUtil.fromXYZ(object.rotation));
        if (object instanceof BBBone bone) {
            if (name.equalsIgnoreCase(bone.name)) {
                return local;
            }
            Matrix4f child = new Matrix4f(local)
                    .translate(-object.origin.x(), -object.origin.y(), -object.origin.z());
            for (BBObject candidate : bone.children) {
                Matrix4f found = findBoneMatrix(candidate, child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Map<String, LoadedPack> loadPacks() {
        Path packsDir = findPacksDir();
        assumeTrue(Files.isDirectory(packsDir), "user-local 载具包/ directory is not present");
        for (String archive : ARCHIVES.keySet()) {
            assumeTrue(Files.isRegularFile(packsDir.resolve(archive)),
                    "missing local pack: " + packsDir.resolve(archive));
        }
        Map<String, LoadedPack> packs = new LinkedHashMap<>();
        for (String archive : ARCHIVES.keySet()) {
            EntryResult<LoadedPack> result = PackZipLoader.loadZip(packsDir.resolve(archive), LOGGER);
            assertTrue(result.succeeded(), () -> archive + " failed: " + result.error());
            assertNotNull(result.value());
            packs.put(archive, result.value());
        }
        return packs;
    }

    private static Path findPacksDir() {
        Path cwd = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path direct = cwd.resolve("载具包");
        if (Files.isDirectory(direct)) {
            return direct;
        }
        return cwd.resolve("..").resolve("载具包").normalize();
    }

    private static byte[] asset(LoadedPack pack, String kind) {
        return pack.assets().stream()
                .filter(asset -> kind.equals(asset.ref().kind()))
                .map(LoadedPack.PackAssetData::bytes)
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing asset kind " + kind + " in "
                        + pack.sourceKey()));
    }

    private static BBModel parseModel(LoadedPack pack) {
        JsonObject root = JsonParser.parseString(new String(
                asset(pack, PackAssetRef.KIND_MODEL), StandardCharsets.UTF_8)).getAsJsonObject();
        Identifier id = Identifier.fromNamespaceAndPath("test",
                pack.definition().id().replace(':', '_').replace('/', '_'));
        return new BBModel(root, id);
    }
}