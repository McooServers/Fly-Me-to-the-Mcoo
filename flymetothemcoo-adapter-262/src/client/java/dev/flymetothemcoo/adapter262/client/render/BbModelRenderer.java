package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

/**
 * Static cube renderer for the G3 slice. It follows the ImmersiveAircraft 26.2 deferred-buffer
 * pattern; bones, animations, textures and meshes are later work.
 */
public final class BbModelRenderer {
    private static final Identifier WHITE_TEXTURE =
            Identifier.withDefaultNamespace("textures/block/white_concrete.png");

    private BbModelRenderer() {
    }

    public static void render(BbModel model, PoseStack matrixStack, DeferredRenderBuffer buffer, int light) {
        if (model.cubes.isEmpty()) {
            return;
        }

        VertexConsumer vertices = buffer.getBuffer(RenderTypes.entityCutout(WHITE_TEXTURE));
        matrixStack.pushPose();
        matrixStack.scale(model.scale, model.scale, model.scale);
        matrixStack.translate(-model.centerX, -model.minY, -model.centerZ);

        for (BbModel.Cube cube : model.cubes) {
            matrixStack.pushPose();
            matrixStack.translate(cube.origin[0], cube.origin[1], cube.origin[2]);
            if (cube.rotation[0] != 0.0f) {
                matrixStack.mulPose(Axis.XP.rotationDegrees(cube.rotation[0]));
            }
            if (cube.rotation[1] != 0.0f) {
                matrixStack.mulPose(Axis.YP.rotationDegrees(cube.rotation[1]));
            }
            if (cube.rotation[2] != 0.0f) {
                matrixStack.mulPose(Axis.ZP.rotationDegrees(cube.rotation[2]));
            }
            matrixStack.translate(-cube.origin[0], -cube.origin[1], -cube.origin[2]);
            renderCube(cube, matrixStack, vertices, light);
            matrixStack.popPose();
        }

        matrixStack.popPose();
    }

    private static void renderCube(BbModel.Cube cube, PoseStack matrixStack, VertexConsumer vertices, int light) {
        PoseStack.Pose pose = matrixStack.last();
        Matrix4f matrix = pose.pose();

        float x0 = Math.min(cube.from[0], cube.to[0]);
        float y0 = Math.min(cube.from[1], cube.to[1]);
        float z0 = Math.min(cube.from[2], cube.to[2]);
        float x1 = Math.max(cube.from[0], cube.to[0]);
        float y1 = Math.max(cube.from[1], cube.to[1]);
        float z1 = Math.max(cube.from[2], cube.to[2]);

        quad(vertices, pose, matrix, light, 235, 235, 235, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1);
        quad(vertices, pose, matrix, light, 180, 180, 180, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1);
        quad(vertices, pose, matrix, light, 205, 205, 205, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0);
        quad(vertices, pose, matrix, light, 225, 225, 225, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0);
        quad(vertices, pose, matrix, light, 255, 255, 255, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0);
        quad(vertices, pose, matrix, light, 140, 140, 140, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0);
    }

    private static void quad(VertexConsumer vertices, PoseStack.Pose pose, Matrix4f matrix, int light,
                             int red, int green, int blue,
                             float ax, float ay, float az,
                             float bx, float by, float bz,
                             float cx, float cy, float cz,
                             float dx, float dy, float dz,
                             float nx, float ny, float nz) {
        vertex(vertices, pose, matrix, light, red, green, blue, ax, ay, az, 0.0f, 0.0f, nx, ny, nz);
        vertex(vertices, pose, matrix, light, red, green, blue, bx, by, bz, 1.0f, 0.0f, nx, ny, nz);
        vertex(vertices, pose, matrix, light, red, green, blue, cx, cy, cz, 1.0f, 1.0f, nx, ny, nz);
        vertex(vertices, pose, matrix, light, red, green, blue, dx, dy, dz, 0.0f, 1.0f, nx, ny, nz);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, Matrix4f matrix, int light,
                               int red, int green, int blue,
                               float x, float y, float z, float u, float v,
                               float nx, float ny, float nz) {
        vertices.addVertex(matrix, x, y, z)
                .setColor(red, green, blue, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}