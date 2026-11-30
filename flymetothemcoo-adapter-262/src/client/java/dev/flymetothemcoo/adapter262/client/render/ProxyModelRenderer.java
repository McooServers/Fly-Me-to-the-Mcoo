package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.flymetothemcoo.core.ProxyTags;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;


/**
 * G3 placeholder renderer for proxy entities. Replaces the vanilla renderer for the proxy entity
 * types, hides their vanilla model, and renders a model through the 26.2 SubmitNodeCollector path.
 *
 * The first slice draws a white cube; the .bbmodel renderer replaces the cube geometry next.
 */
public final class ProxyModelRenderer<T extends Entity>
        extends EntityRenderer<T, ProxyModelRenderer.ProxyRenderState<T>> {

    private static final Identifier PLACEHOLDER_TEXTURE =
            Identifier.withDefaultNamespace("textures/block/white_concrete.png");

    public ProxyModelRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ProxyRenderState<T> createRenderState() {
        return new ProxyRenderState<>();
    }

    @Override
    public void extractRenderState(T entity, ProxyRenderState<T> state, float tickDelta) {
        super.extractRenderState(entity, state, tickDelta);
        state.entity = entity;
        state.light = getPackedLightCoords(entity, tickDelta);
        state.proxy = ProxyTags.isProxy(entity.entityTags())
                || entity.getCustomName() != null
                && ProxyTags.PROXY.equals(entity.getCustomName().getString());
        
    }

    @Override
    public void submit(ProxyRenderState<T> state, PoseStack matrixStack,
                       SubmitNodeCollector collector, CameraRenderState cameraState) {
        if (!state.proxy) {
            return;
        }

        DeferredRenderBuffer buffer = new DeferredRenderBuffer();
        VertexConsumer vertices = buffer.getBuffer(RenderTypes.entityCutout(PLACEHOLDER_TEXTURE));
        PoseStack.Pose pose = matrixStack.last();
        Matrix4f matrix = pose.pose();

        float x0 = -0.5f;
        float x1 = 0.5f;
        float y0 = 0.0f;
        float y1 = 1.0f;
        float z0 = -0.5f;
        float z1 = 0.5f;

        quad(vertices, pose, matrix, state.light, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1);
        quad(vertices, pose, matrix, state.light, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1);
        quad(vertices, pose, matrix, state.light, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0);
        quad(vertices, pose, matrix, state.light, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0);
        quad(vertices, pose, matrix, state.light, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0);
        quad(vertices, pose, matrix, state.light, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0);

        buffer.submit(collector);
    }

    private static void quad(VertexConsumer vertices, PoseStack.Pose pose, Matrix4f matrix, int light,
                             float ax, float ay, float az,
                             float bx, float by, float bz,
                             float cx, float cy, float cz,
                             float dx, float dy, float dz,
                             float nx, float ny, float nz) {
        vertex(vertices, pose, matrix, light, ax, ay, az, 0.0f, 0.0f, nx, ny, nz);
        vertex(vertices, pose, matrix, light, bx, by, bz, 1.0f, 0.0f, nx, ny, nz);
        vertex(vertices, pose, matrix, light, cx, cy, cz, 1.0f, 1.0f, nx, ny, nz);
        vertex(vertices, pose, matrix, light, dx, dy, dz, 0.0f, 1.0f, nx, ny, nz);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, Matrix4f matrix, int light,
                               float x, float y, float z, float u, float v,
                               float nx, float ny, float nz) {
        vertices.addVertex(matrix, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    public static final class ProxyRenderState<T extends Entity> extends EntityRenderState {
        public T entity;
        public boolean proxy;
        public int light;
    }
}