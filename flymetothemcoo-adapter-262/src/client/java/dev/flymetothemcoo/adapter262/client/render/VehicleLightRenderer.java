package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModel;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelRenderer;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.LodSelection;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.ModelPartContext;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.ModelPartRenderHandler;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.actuator.LightsConfig;
import dev.flymetothemcoo.core.render.LightDefinition;
import dev.flymetothemcoo.core.render.LightEvaluator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Independent GPL-3.0 Blaze3D light renderer.
 *
 * <p>Pack lights are pure data: {@code lights/<sha>.json} is parsed once by
 * {@link ClientModelCache} and brightness is evaluated by {@link LightEvaluator}. Emissive lamp
 * faces reuse the model texture through {@code RenderTypes.entityTranslucentEmissive}; flares and
 * beams use one procedurally generated 32x32 radial texture. No raw OpenGL, no dynamic light
 * blocks, no registered registry entries.</p>
 */
public final class VehicleLightRenderer {
    private static final Identifier FLARE_TEXTURE = Identifier.fromNamespaceAndPath(
            FlyMeToTheMcoo.MOD_ID, "dynamic/light_flare");
    private static final int FLARE_SIZE = 32;
    private static final LightEvaluator.Brightness BRIGHTNESS = new LightEvaluator.Brightness();
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector3f CAMERA_LOCAL = new Vector3f();
    private static final Vector3f SCRATCH = new Vector3f();
    private static boolean flareRegistered;

    private VehicleLightRenderer() {
    }

    /** Creates the one shared flare texture during client startup. */
    public static void init() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            ensureFlareTexture(client);
        }
    }

    static void submit(ClientProxyState proxyState, PoseStack matrixStack,
                       DeferredRenderBuffer buffer, CameraRenderState cameraState,
                       BBModel model, LodSelection selection, ModelPartContext context,
                       ModelPartRenderHandler parts, float time, int packedLight,
                       double entityX, double entityY, double entityZ, float partialTick) {
        if (proxyState == null || proxyState.config == null || model == null) {
            return;
        }
        LightsConfig lights = proxyState.actuatorConfig.lights();
        if (!lights.enabled() || !proxyState.lightsOn()) {
            return;
        }
        List<LightDefinition> definitions = ClientModelCache.lightsFor(
                proxyState.config.actuators().lights().lightsSha256());
        if (definitions.isEmpty()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        ensureFlareTexture(client);

        Vector3f cameraWorld = new Vector3f((float) cameraState.pos.x,
                (float) cameraState.pos.y, (float) cameraState.pos.z);
        Vector3f entityOrigin = new Vector3f((float) entityX, (float) entityY, (float) entityZ);
        INVERSE.set(matrixStack.last().pose()).invert();
        INVERSE.transformPosition(SCRATCH.set(cameraWorld).sub(entityOrigin), CAMERA_LOCAL);

        float distanceSq = cameraWorld.distanceSquared(entityOrigin);
        float lodDistance = lights.lodDistance();
        boolean renderGlow = distanceSq <= lodDistance * lodDistance;
        int skyDarken = client.level.getSkyDarken();
        float darkness = 1f + 0.5f * Mth.clamp(skyDarken / 11f, 0f, 1f);
        float fuelRatio = fuelRatio(proxyState);
        boolean deployed = proxyState.gearDeployed();
boolean moving = proxyState.gearMoving;
        long tick = client.level.getGameTime();

        for (LightDefinition light : definitions) {
            if (light == null) {
                continue;
            }
            LightEvaluator.applyAnimations(light.brightnessAnimations(), BRIGHTNESS,
                    proxyState.lightsOn(), proxyState.lightState.nearGround(),
                    proxyState.lightState.terrainDistance(), fuelRatio(proxyState), deployed, moving,
                    tick);
            float brightness = BRIGHTNESS.brightness;
            if (!(brightness > 0.01f)) {
                continue;
            }
            float red = ((light.colorRgb() >> 16) & 0xFF) / 255f;
            float green = ((light.colorRgb() >> 8) & 0xFF) / 255f;
            float blue = (light.colorRgb() & 0xFF) / 255f;
            float tx = BRIGHTNESS.translationX;
            float ty = BRIGHTNESS.translationY;
            float tz = BRIGHTNESS.translationZ;
            if (light.emissive() || !light.blendableComponents().isEmpty()) {
                BBModelRenderer.renderEmissiveObject(model, light.objectName(), matrixStack, buffer,
                        packedLight, time, selection, context, parts, red, green, blue, brightness);
            }

            if (!renderGlow) {
                continue;
            }
            List<LightDefinition.BlendableComponent> components = light.blendableComponents();
            for (LightDefinition.BlendableComponent component : components) {
                float[] pos = component.pos();
                float[] axis = component.axis();
                float posX = pos[0] + tx;
                float posY = pos[1] + ty;
                float posZ = pos[2] + tz;
                float alpha = Mth.clamp(brightness * darkness, 0f, 1f);
                submitFlare(buffer, matrixStack, posX, posY + tintOffset(light),
                        posZ, component.flareWidth(), component.flareHeight(),
                        red, green, blue, alpha);
                if (isFiniteAxis(axis)) {
                    submitBeam(buffer, matrixStack, posX, posY, posZ, axis,
                            Math.max(0.05f, component.flareWidth()),
                            Math.max(0.05f, component.flareHeight()),
                            red, green, blue, alpha);
                }
            }
        }
    }

    private static float tintOffset(LightDefinition light) {
        // Model-space vertical nudge keeps coplanar flares from z-fighting the lamp face.
        return 0.01f;
    }

    private static float fuelRatio(ClientProxyState state) {
        // Only the vehicle the local player is riding has an authoritative fuel sample; using the
        // HUD reading for nearby unrelated vehicles would light their fuel-gated lamps incorrectly.
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.player.getVehicle() == null || state.config == null
                || client.player.getVehicle().getId() != state.config.entityId()) {
            return 0f;
        }
        dev.flymetothemcoo.adapter262.VehicleNetworking.HudPayload hud =
                dev.flymetothemcoo.adapter262.client.hud.VehicleHudState.payload();
        if (hud == null || hud.maxFuel() <= 0f) {
            return 0f;
        }
        return Mth.clamp(hud.fuel() / hud.maxFuel(), 0f, 1f);
    }

    private static boolean isFiniteAxis(float[] axis) {
        return Float.isFinite(axis[0]) && Float.isFinite(axis[1]) && Float.isFinite(axis[2])
                && (Math.abs(axis[0]) + Math.abs(axis[1]) + Math.abs(axis[2])) > 0.001f;
    }

    private static void submitFlare(DeferredRenderBuffer buffer, PoseStack matrixStack,
                                    float centerX, float centerY, float centerZ,
                                    float halfWidth, float halfHeight,
                                    float red, float green, float blue, float alpha) {
        float safeWidth = Math.max(0.02f, halfWidth);
        float safeHeight = Math.max(0.02f, halfHeight);
        Vector3f center = new Vector3f(centerX, centerY, centerZ);
        Vector3f towardCamera = SCRATCH.set(CAMERA_LOCAL).sub(center);
        if (towardCamera.lengthSquared() < 1.0E-6f) {
            towardCamera.set(0f, 0f, 1f);
        }
        towardCamera.normalize();
        Vector3f right = new Vector3f(towardCamera).cross(0f, 1f, 0f);
        if (right.lengthSquared() < 1.0E-6f) {
            right.set(1f, 0f, 0f);
        }
        right.normalize();
        Vector3f up = new Vector3f(right).cross(towardCamera).normalize();

        VertexConsumer vertices = buffer.getBuffer(RenderTypes.entityTranslucentEmissive(
                FLARE_TEXTURE));
        Matrix4f matrix = matrixStack.last().pose();
        int packedAlpha = Math.round(255f * Mth.clamp(alpha, 0f, 1f));
        int packedRed = Math.round(255f * Mth.clamp(red, 0f, 1f));
        int packedGreen = Math.round(255f * Mth.clamp(green, 0f, 1f));
        int packedBlue = Math.round(255f * Mth.clamp(blue, 0f, 1f));
        quad(vertices, matrix, center, right, up, safeWidth, safeHeight,
                packedRed, packedGreen, packedBlue, packedAlpha);
    }

    private static void quad(VertexConsumer vertices, Matrix4f matrix, Vector3f center,
                             Vector3f right, Vector3f up, float width, float height,
                             int red, int green, int blue, int alpha) {
        addVertex(vertices, matrix, corner(center, right, -width, up, -height),
                red, green, blue, alpha, 0f, 0f);
        addVertex(vertices, matrix, corner(center, right, width, up, -height),
                red, green, blue, alpha, 1f, 0f);
        addVertex(vertices, matrix, corner(center, right, width, up, height),
                red, green, blue, alpha, 1f, 1f);
        addVertex(vertices, matrix, corner(center, right, -width, up, height),
                red, green, blue, alpha, 0f, 1f);
    }

    private static Vector3f corner(Vector3f center, Vector3f right, float rightAmount,
                                   Vector3f up, float upAmount) {
        Vector3f result = new Vector3f(right).mul(rightAmount);
        result.add(new Vector3f(up).mul(upAmount));
        result.add(center);
        return result;
    }

    private static void addVertex(VertexConsumer vertices, Matrix4f matrix, Vector3f position,
                                  int red, int green, int blue, int alpha, float u, float v) {
        vertices.addVertex(matrix, position.x, position.y, position.z)
                .setColor(red, green, blue, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(0f, 1f, 0f);
    }

    private static void submitBeam(DeferredRenderBuffer buffer, PoseStack matrixStack,
                                   float centerX, float centerY, float centerZ, float[] axis,
                                   float startWidth, float flareHeight,
                                   float red, float green, float blue, float alpha) {
        Vector3f direction = new Vector3f(axis[0], axis[1], axis[2]).normalize();
        Vector3f start = new Vector3f(direction).mul(0.05f).add(centerX, centerY, centerZ);
        float length = Math.max(3f, flareHeight * 12f);
        Vector3f end = new Vector3f(direction).mul(length).add(start);
        Vector3f view = new Vector3f(CAMERA_LOCAL).sub(start);
        if (view.lengthSquared() < 1.0E-6f) {
            view.set(0f, 0f, 1f);
        }
        view.normalize();
        Vector3f side = new Vector3f(direction).cross(view);
        if (side.lengthSquared() < 1.0E-6f) {
            side.set(0f, 1f, 0f).cross(direction);
        }
        side.normalize();
        Vector3f side2 = new Vector3f(direction).cross(side).normalize();

        VertexConsumer vertices = buffer.getBuffer(RenderTypes.entityTranslucentEmissive(
                FLARE_TEXTURE));
        Matrix4f matrix = matrixStack.last().pose();
        int packedAlpha = Math.round(255f * Mth.clamp(alpha, 0f, 1f));
        int packedRed = Math.round(255f * Mth.clamp(red, 0f, 1f));
        int packedGreen = Math.round(255f * Mth.clamp(green, 0f, 1f));
        int packedBlue = Math.round(255f * Mth.clamp(blue, 0f, 1f));
        float endWidth = Math.max(0.01f, startWidth * 0.25f);
        strip(vertices, matrix, start, end, side, startWidth, endWidth,
                packedRed, packedGreen, packedBlue, packedAlpha);
        strip(vertices, matrix, start, end, side2, startWidth, endWidth,
                packedRed, packedGreen, packedBlue, Math.round(packedAlpha * 0.6f));
        submitCone(vertices, matrix, start, end, direction, startWidth, endWidth,
                packedRed, packedGreen, packedBlue, Math.round(packedAlpha * 0.45f));
    }

    /**
     * Soft truncated cone around the beam axis, rendered as an 8-segment emissive frustum and
     * emitted with both windings so it stays visible when the camera sits inside the beam.
     */
    private static void submitCone(VertexConsumer vertices, Matrix4f matrix, Vector3f start,
                                   Vector3f end, Vector3f axis, float startWidth, float endWidth,
                                   int red, int green, int blue, int alpha) {
        Vector3f u = new Vector3f(axis).cross(0f, 1f, 0f);
        if (u.lengthSquared() < 1.0E-6f) {
            u.set(0f, 0f, 1f).cross(axis);
        }
        u.normalize();
        Vector3f v = new Vector3f(axis).cross(u).normalize();
        int segments = 8;
        for (int i = 0; i < segments; i++) {
            float angle0 = (float) (Math.PI * 2.0 * i / segments);
            float angle1 = (float) (Math.PI * 2.0 * (i + 1) / segments);
            Vector3f p0 = ringPoint(start, u, v, startWidth, angle0);
            Vector3f p1 = ringPoint(start, u, v, startWidth, angle1);
            Vector3f q0 = ringPoint(end, u, v, endWidth, angle0);
            Vector3f q1 = ringPoint(end, u, v, endWidth, angle1);
            float u0 = i / (float) segments;
            float u1 = (i + 1) / (float) segments;
            addVertex(vertices, matrix, p0, red, green, blue, alpha, u0, 0f);
            addVertex(vertices, matrix, q0, red, green, blue, 0, u0, 1f);
            addVertex(vertices, matrix, q1, red, green, blue, 0, u1, 1f);
            addVertex(vertices, matrix, p0, red, green, blue, alpha, u0, 0f);
            addVertex(vertices, matrix, q1, red, green, blue, 0, u1, 1f);
            addVertex(vertices, matrix, p1, red, green, blue, alpha, u1, 0f);

            addVertex(vertices, matrix, p0, red, green, blue, alpha, u0, 0f);
            addVertex(vertices, matrix, q1, red, green, blue, 0, u1, 1f);
            addVertex(vertices, matrix, q0, red, green, blue, 0, u0, 1f);
            addVertex(vertices, matrix, p0, red, green, blue, alpha, u0, 0f);
            addVertex(vertices, matrix, p1, red, green, blue, alpha, u1, 0f);
            addVertex(vertices, matrix, q1, red, green, blue, 0, u1, 1f);
        }
    }

    private static Vector3f ringPoint(Vector3f center, Vector3f u, Vector3f v, float radius,
                                      float angle) {
        float cosine = (float) Math.cos(angle);
        float sine = (float) Math.sin(angle);
        Vector3f point = new Vector3f(u).mul(cosine);
        point.add(new Vector3f(v).mul(sine));
        point.mul(radius);
        point.add(center);
        return point;
    }

    private static void strip(VertexConsumer vertices, Matrix4f matrix, Vector3f start,
                              Vector3f end, Vector3f side, float startWidth, float endWidth,
                              int red, int green, int blue, int alpha) {
        Vector3f a = new Vector3f(side).mul(startWidth).add(start);
        Vector3f b = new Vector3f(side).mul(-startWidth).add(start);
        Vector3f c = new Vector3f(side).mul(endWidth).add(end);
        Vector3f d = new Vector3f(side).mul(-endWidth).add(end);
        addVertex(vertices, matrix, a, red, green, blue, alpha, 0f, 0f);
        addVertex(vertices, matrix, b, red, green, blue, alpha, 0f, 1f);
        addVertex(vertices, matrix, d, red, green, blue, 0, 1f, 1f);
        addVertex(vertices, matrix, c, red, green, blue, 0, 1f, 0f);
    }

    private static void ensureFlareTexture(Minecraft client) {
        if (flareRegistered && client.getTextureManager().getTexture(FLARE_TEXTURE) != null) {
            return;
        }
        try {
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, FLARE_SIZE, FLARE_SIZE,
                    false);
            float center = (FLARE_SIZE - 1) / 2f;
            for (int y = 0; y < FLARE_SIZE; y++) {
                for (int x = 0; x < FLARE_SIZE; x++) {
                    float dx = (x - center) / center;
                    float dy = (y - center) / center;
                    float distance = (float) Math.sqrt(dx * dx + dy * dy);
                    float falloff = Math.max(0f, 1f - distance);
                    int alpha = Math.round(255f * falloff * falloff);
                    image.setPixelABGR(x, y, (alpha << 24) | 0x00FFFFFF);
                }
            }
            DynamicTexture texture = new DynamicTexture(() -> "flyme_light_flare", image);
            texture.upload();
            client.getTextureManager().register(FLARE_TEXTURE, texture);
            flareRegistered = true;
        } catch (RuntimeException exception) {
            flareRegistered = false;
        }
    }
}