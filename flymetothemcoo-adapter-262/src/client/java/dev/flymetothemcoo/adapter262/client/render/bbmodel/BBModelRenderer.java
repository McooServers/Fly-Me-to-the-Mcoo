package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.flymetothemcoo.adapter262.client.render.DeferredRenderBuffer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;

/**
 * Static renderer for the ported ImmersiveAircraft 26.2 BlockBench graph.
 * Animators (mxparser expressions) are deliberately not ported yet.
 */
public final class BBModelRenderer {
    private BBModelRenderer() {
    }

    public static void renderModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time) {
        if (model.root.isEmpty()) {
            return;
        }

        matrixStack.pushPose();
        matrixStack.scale(model.scale, model.scale, model.scale);
        matrixStack.translate(-(model.minX + model.maxX) * 0.5f, -(model.minY + model.maxY) * 0.5f,
                -(model.minZ + model.maxZ) * 0.5f);
        model.root.forEach(object -> renderObject(object, matrixStack, buffer, light, time));
        matrixStack.popPose();
    }

    private static void renderObject(BBObject object, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                     int light, float time) {
        // Banner meshes need the banner-pattern pipeline; rendering them with the model atlas
        // paints the whole crafting-table texture over the wings. Skip until banner support exists.
        if (object.name.startsWith("banner_")) {
            return;
        }
        matrixStack.pushPose();
        matrixStack.translate(object.origin.x(), object.origin.y(), object.origin.z());
        matrixStack.mulPose(BbUtil.fromXYZ(object.rotation));

        if (object instanceof BBBone bone) {
            matrixStack.translate(-object.origin.x(), -object.origin.y(), -object.origin.z());
            if (!"lod1".equals(bone.name)) {
                bone.children.forEach(child -> renderObject(child, matrixStack, buffer, light, time));
            }
        } else if (object instanceof BBFaceContainer container) {
            renderFaces(container, matrixStack, buffer, light);
        }

        matrixStack.popPose();
    }

    private static void renderFaces(BBFaceContainer container, PoseStack matrixStack,
                                    DeferredRenderBuffer buffer, int light) {
        PoseStack.Pose pose = matrixStack.last();
        Matrix4f matrix = pose.pose();
        for (BBFace face : container.getFaces()) {
            if (face.texture == null) {
                continue;
            }
            VertexConsumer vertices = buffer.getBuffer(container.enableCulling()
                    ? RenderTypes.entityCutoutCull(face.texture.location)
                    : RenderTypes.entityCutout(face.texture.location));
            for (BBFace.BBVertex vertex : face.vertices) {
                vertices.addVertex(matrix, vertex.x, vertex.y, vertex.z)
                        .setColor(255, 255, 255, 255)
                        .setUv(vertex.u, vertex.v)
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light)
                        .setNormal(pose, vertex.nx, vertex.ny, vertex.nz);
            }
        }
    }
}