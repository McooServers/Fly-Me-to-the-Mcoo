package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.client.render.DeferredRenderBuffer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Static and animated renderer for the ported ImmersiveAircraft 26.2 BlockBench graph.
 * Animators are sampled through mXparser; {@code lod0}/{@code lod1} bones switch on the
 * data-driven {@link LodSelection} threshold, and movable bones receive
 * {@link ModelPartRenderHandler} callbacks. The {@code DeferredRenderBuffer} /
 * {@code SubmitNodeCollector} path is unchanged, so Sodium/Iris remain compatible.
 */
public final class BBModelRenderer {
    private static final float DEGREES_TO_RADIANS = (float) (Math.PI / 180.0);
    private static final float PREVIEW_ENGINE_ROTATION = 0.1f;
    private static final ModelPartRenderHandler PLATFORM_PARTS = ModelPartRenderHandler.platformDefault();

    private BBModelRenderer() {
    }

    /**
     * Renders at the authored BlockBench 1:1 block scale. Callers own the camera transform and
     * must centre the geometry with {@link BBModel#centerX()} etc. before rendering; the GUI PIP
     * preview feeds its container-derived fit scale through the vanilla PIP state.
     */
    public static void renderModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time, boolean near) {
        renderModel(model, matrixStack, buffer, light, time, near,
                ModelPartContext.preview(time), PLATFORM_PARTS);
    }

    public static void renderModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time, boolean near, ModelPartContext context,
                                   ModelPartRenderHandler parts) {
        if (model.root.isEmpty()) {
            return;
        }

        BBAnimationVariables.set("time", time);
        BBAnimationVariables.set("engine_rotation", time * PREVIEW_ENGINE_ROTATION);
        BBAnimationVariables.set("pressing_interpolated_x", 0f);
        BBAnimationVariables.set("pressing_interpolated_y", 0f);
        BBAnimationVariables.set("pressing_interpolated_z", 0f);
        BBAnimationVariables.resetReserved();

        LodSelection selection = LodSelection.of(near, model.hasLod1Bone);
        renderRoot(model, matrixStack, buffer, light, time, selection, context, parts);
    }

    /**
     * World-space render at 1:1 BlockBench scale using externally populated
     * {@link BBAnimationVariables}. LOD selection and movable-part context come from the synced
     * pack configuration and proxy telemetry.
     */
    public static void renderWorldModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                        int light, float time, LodSelection selection,
                                        ModelPartContext context, ModelPartRenderHandler parts) {
        if (model.root.isEmpty()) {
            return;
        }
        renderRoot(model, matrixStack, buffer, light, time, selection, context, parts);
    }

    private static void renderRoot(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time, LodSelection selection,
                                   ModelPartContext context, ModelPartRenderHandler parts) {
        ModelPartRenderHandler handler = parts == null ? PLATFORM_PARTS : parts;
        PartTransform transform = new PoseStackPartTransform(matrixStack);
        model.root.forEach(object -> renderObject(model, object, matrixStack, buffer, light, time,
                selection, context, handler, transform));
    }

    private static void renderObject(BBModel model, BBObject object, PoseStack matrixStack,
                                     DeferredRenderBuffer buffer, int light, float time,
                                     LodSelection selection, ModelPartContext context,
                                     ModelPartRenderHandler parts, PartTransform transform) {
        // Banner/weapon meshes need dedicated pipelines and are out of v1 scope (§8.5).
        if (ModelPartRenderHandler.isSuppressed(object.name)) {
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
            parts.animate(bone.name, context, transform);
            matrixStack.translate(-object.origin.x(), -object.origin.y(), -object.origin.z());
            boolean shouldRender = bone.visibility;
            if ("lod0".equals(bone.name)) {
                shouldRender = selection.renderLod0();
            } else if ("lod1".equals(bone.name)) {
                shouldRender = selection.renderLod1();
            }
            if (parts.hasVisibility(bone.name)) {
                shouldRender = parts.isVisible(bone.name, context, shouldRender);
            }
            if (shouldRender) {
                bone.children.forEach(child -> renderObject(model, child, matrixStack, buffer, light,
                        time, selection, context, parts, transform));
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

    /** Adapter from {@link PartTransform} to the world-render {@code PoseStack}. */
    private static final class PoseStackPartTransform implements PartTransform {
        private final PoseStack matrixStack;

        private PoseStackPartTransform(PoseStack matrixStack) {
            this.matrixStack = matrixStack;
        }

        @Override
        public void translate(float x, float y, float z) {
            matrixStack.translate(x, y, z);
        }

        @Override
        public void rotateDegrees(float x, float y, float z) {
            matrixStack.mulPose(Axis.XP.rotationDegrees(x));
            matrixStack.mulPose(Axis.YP.rotationDegrees(y));
            matrixStack.mulPose(Axis.ZP.rotationDegrees(z));
        }

        @Override
        public void scale(float x, float y, float z) {
            matrixStack.scale(x, y, z);
        }
    }
}