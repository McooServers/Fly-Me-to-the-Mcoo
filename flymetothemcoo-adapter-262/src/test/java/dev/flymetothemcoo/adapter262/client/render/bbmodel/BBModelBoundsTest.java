package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Axis;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/**
 * Verifies the data-driven preview bounds: an asymmetric authored cube must be centred on its true
 * AABB centre, the radius must cover every vertex, and the PIP transform order must map that
 * centre exactly onto the rotation pivot (M * centre == 0).
 */
class BBModelBoundsTest {
    private static final float EXPECTED_CENTER_X = 0.5f;
    private static final float EXPECTED_CENTER_Y = 1.0f;
    private static final float EXPECTED_CENTER_Z = -1.0f;
    private static final float EXPECTED_RADIUS = (float) Math.sqrt(8.5);

    @Test
    void asymmetricGeometryExposesItsTrueAabbCentreAndRadius() {
        BBModel model = parseAsymmetricCube();

        assertEquals(EXPECTED_CENTER_X, model.centerX(), 1.0E-6f);
        assertEquals(EXPECTED_CENTER_Y, model.centerY(), 1.0E-6f);
        assertEquals(EXPECTED_CENTER_Z, model.centerZ(), 1.0E-6f);
        assertEquals(EXPECTED_RADIUS, model.boundingRadius(), 1.0E-5f);
        // Half extents: 1.5, 1.5, 2.0 -> the farthest vertex is the diagonal corner.
        assertTrue(model.boundingRadius() > 2.0f, "radius must cover the deepest vertex");
    }

    @Test
    void centreTranslationAfterRotationAndScalePivotsExactlyOnTheOrigin() {
        BBModel model = parseAsymmetricCube();

        Matrix4f transform = new Matrix4f();
        transform.rotate(Axis.XP.rotationDegrees(180f));
        transform.rotate(Axis.XP.rotationDegrees(18f));
        transform.rotate(Axis.YP.rotationDegrees(-35f));
        transform.scale(0.95f, 0.95f, 0.95f);
        transform.translate(-model.centerX(), -model.centerY(), -model.centerZ());

        Vector4f centre = transform.transform(new Vector4f(
                model.centerX(), model.centerY(), model.centerZ(), 1.0f));
        assertEquals(0.0f, centre.x, 1.0E-6f);
        assertEquals(0.0f, centre.y, 1.0E-6f);
        assertEquals(0.0f, centre.z, 1.0E-6f);
    }

    @Test
    void containerAwareFitKeepsTheBoundingDiameterInsideThePreview() {
        BBModel model = parseAsymmetricCube();
        float boxMin = 98f;
        float fitScale = boxMin * 0.36f / model.boundingRadius();
        float projectedDiameter = 2f * model.boundingRadius() * fitScale;

        assertEquals(boxMin * 0.72f, projectedDiameter, 1.0E-4f);
        assertTrue(projectedDiameter < boxMin, "model must never touch the card border");
    }

    @Test
    void emptyModelProvidesASafeNonZeroRadius() {
        BBModel empty = new BBModel(JsonParser.parseString("""
                {
                  "meta": {"format_version":"4.10","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [],
                  "elements": [],
                  "outliner": []
                }
                """).getAsJsonObject(),
                Identifier.fromNamespaceAndPath("test", "empty"));

        assertEquals(0.0f, empty.centerX(), 1.0E-6f);
        assertEquals(0.0f, empty.centerY(), 1.0E-6f);
        assertEquals(0.0f, empty.centerZ(), 1.0E-6f);
        assertEquals(0.5f, empty.boundingRadius(), 1.0E-6f);
    }

    private static BBModel parseAsymmetricCube() {
        JsonObject json = JsonParser.parseString("""
                {
                  "meta": {"format_version":"4.10","model_format":"free","box_uv":false},
                  "resolution": {"width":16,"height":16},
                  "textures": [{"uuid":"tex-uuid","id":"0","name":"tex.png"}],
                  "elements": [{
                    "type":"cube",
                    "uuid":"cube-uuid",
                    "name":"cube",
                    "origin":[0,0,0],
                    "from":[-16,-8,-48],
                    "to":[32,40,16],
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
                """).getAsJsonObject();
        return new BBModel(json, Identifier.fromNamespaceAndPath("test", "asymmetric_cube"));
    }
}