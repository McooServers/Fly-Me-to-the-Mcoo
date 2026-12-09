package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.flymetothemcoo.adapter262.client.render.DeferredRenderBuffer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Static and animated renderer for the ported ImmersiveAircraft 26.2 BlockBench graph.
 * Animators are sampled through mXparser; LOD bones switch on camera distance.
 */
public final class BBModelRenderer {
    private static final float LOD_DISTANCE_SQUARED = 48f * 48f;
    private static final float DEGREES_TO_RADIANS = (float) (Math.PI / 180.0);
    private static final float PREVIEW_ENGINE_ROTATION = 0.1f;

    private BBModelRenderer() {
    }

    public static void renderModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time, boolean near) {
        if (model.root.isEmpty()) {
            return;
        }

        BBAnimationVariables.set("time", time);
        BBAnimationVariables.set("engine_rotation", time * PREVIEW_ENGINE_ROTATION);
        BBAnimationVariables.set("pressing_interpolated_x", 0f);
        BBAnimationVariables.set("pressing_interpolated_y", 0f);
        BBAnimationVariables.set("pressing_interpolated_z", 0f);

        matrixStack.pushPose();
        matrixStack.scale(model.scale, model.scale, model.scale);
        matrixStack.translate(-(model.minX + model.maxX) * 0.5f, -(model.minY + model.maxY) * 0.5f,
                -(model.minZ + model.maxZ) * 0.5f);
        model.root.forEach(object ->
                renderObject(model, object, matrixStack, buffer, light, time, near));
        matrixStack.popPose();
    }

    /**
     * World-space render at 1:1 BlockBench scale using externally populated {@link BBAnimationVariables}.
     */
    public static void renderWorldModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                        int light, float time, boolean near) {
        if (model.root.isEmpty()) {
            return;
        }
        model.root.forEach(object ->
                renderObject(model, object, matrixStack, buffer, light, time, near));
    }

    public static boolean isNear(float distanceToCameraSquared) {
        return distanceToCameraSquared < LOD_DISTANCE_SQUARED;
    }

    private static void renderObject(BBModel model, BBObject object, PoseStack matrixStack,
                                     DeferredRenderBuffer buffer, int light, float time, boolean near) {
        // Banner meshes need the banner-pattern pipeline; rendering them with the model atlas
        // paints the whole crafting-table texture over the wings. Skip until banner support exists.
        if (object.name.startsWith("banner_")) {
            return;
        }

        matrixStack.pushPose();
        matrixStack.translate(object.origin.x(), object.origin.y(), object.origin.z());

        if (!model.animations.isEmpty()) {
            BBAnimation animation = model.animations.get(0);
            if (animation.hasAnimator(object.uuid)) {
                Vector3f position = animation.sample(object.uuid, BBAnimator.Channel.POSITION, time);
                position.mul(1.0f / 16.0f);
                matrixStack.translate(position.x(), position.y(), position.z());

                Vector3f rotation = animation.sample(object.uuid, BBAnimator.Channel.ROTATION, time);
                rotation.mul(DEGREES_TO_RADIANS);
                matrixStack.mulPose(BbUtil.fromXYZ(rotation));

                Vector3f scale = animation.sample(object.uuid, BBAnimator.Channel.SCALE, time);
                matrixStack.scale(scale.x(), scale.y(), scale.z());
            }
        }

        matrixStack.mulPose(BbUtil.fromXYZ(object.rotation));

        if (object instanceof BBBone bone) {
            matrixStack.translate(-object.origin.x(), -object.origin.y(), -object.origin.z());
            boolean shouldRender = bone.visibility;
            if ("lod0".equals(bone.name)) {
                shouldRender = near;
            } else if ("lod1".equals(bone.name)) {
                shouldRender = !near;
            }
            if (shouldRender) {
                bone.children.forEach(child ->
                        renderObject(model, child, matrixStack, buffer, light, time, near));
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
            net.minecraft.resources.Identifier texLoc = face.texture.resolveLocation();
            VertexConsumer vertices = buffer.getBuffer(container.enableCulling()
                    ? RenderTypes.entityCutoutCull(texLoc)
                    : RenderTypes.entityCutout(texLoc));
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