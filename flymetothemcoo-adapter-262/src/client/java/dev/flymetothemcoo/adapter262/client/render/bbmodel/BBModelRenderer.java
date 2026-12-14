package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.client.render.DeferredRenderBuffer;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ia.ModelConfig;
import dev.flymetothemcoo.core.runtime.RenderFailureGate;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
    private static final float ALPHA_CUTOFF = 0.004f;
    private static final ModelPartRenderHandler PLATFORM_PARTS = ModelPartRenderHandler.platformDefault();
    private static final ModelPartRenderHandler PREVIEW_PARTS = ModelPartRenderHandler.previewDefault();
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/render");
    private static final RenderFailureGate PREVIEW_FAILURES = new RenderFailureGate(
            (key, failure) -> LOGGER.error("event=render.preview_failed model={} action=skip",
                    key, failure));
    private static final RenderFailureGate EMISSIVE_FAILURES = new RenderFailureGate(
            (key, failure) -> LOGGER.error("event=render.emissive_failed model={} action=skip",
                    key, failure));

    private BBModelRenderer() {
    }

    /**
     * Per-object extension point invoked at the exact local transform used to render that object.
     * Light rendering uses it so flares/beams inherit every parent-bone door, gear and animation
     * transform instead of recomputing a second, drifting pose.
     */
    @FunctionalInterface
    public interface ObjectRenderHook {
        void onFaceContainer(BBModel model, BBFaceContainer container, PoseStack matrixStack,
                             float time, LodSelection selection, ModelPartContext context,
                             ModelPartRenderHandler parts);

        /**
         * Called once per rendered bone after the local bone transform has been applied. At call
         * time the pose origin is the bone origin, so {@code component.pos} can be used directly
         * as a bone-local coordinate. Default no-op keeps every existing cube/mesh hook working.
         */
        default void onBone(BBModel model, BBBone bone, PoseStack matrixStack, float time,
                            LodSelection selection, ModelPartContext context,
                            ModelPartRenderHandler parts) {
        }
    }

    /**
     * Renders at the authored BlockBench 1:1 block scale. Callers own the camera transform and
     * must centre the geometry with {@link BBModel#centerX()} etc. before rendering; the GUI PIP
     * preview feeds its container-derived fit scale through the vanilla PIP state.
     */
    public static void renderModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time, boolean near) {
        renderModel(model, matrixStack, buffer, light, time, near,
                ModelPartContext.preview(time), PREVIEW_PARTS);
    }

    public static void renderModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time, boolean near, ModelPartContext context,
                                   ModelPartRenderHandler parts) {
        renderModel(model, matrixStack, buffer, light, time, near, context, parts, "", 1.0f);
    }

    /**
     * Preview render with an explicit animation selection ({@code animation.name}) and speed
     * multiplier ({@code animation.speed}). Blank names keep the legacy first-animation behavior.
     */
    public static void renderModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time, boolean near, ModelPartContext context,
                                   ModelPartRenderHandler parts, String animationName,
                                   float animationSpeed) {
        try {
            renderModelChecked(model, matrixStack, buffer, light, time, near, context, parts,
                    animationName, animationSpeed);
        } catch (VirtualMachineError error) {
            throw error;
        } catch (Throwable failure) {
            // GUI preview must never abort the whole frame because one model is malformed.
            PREVIEW_FAILURES.report(modelKey(model), failure);
        }
    }

    private static void renderModelChecked(BBModel model, PoseStack matrixStack,
                                           DeferredRenderBuffer buffer, int light, float time,
                                           boolean near, ModelPartContext context,
                                           ModelPartRenderHandler parts, String animationName,
                                           float animationSpeed) {
        if (model.root.isEmpty()) {
            return;
        }

        // Preview and any legacy caller: zero every actuator input so a previous world submission
        // cannot leak doors/gear/throttle into this model.
        BBAnimationVariables.resetAllDynamic();
        BBAnimationVariables.set("time", time);
        BBAnimationVariables.set("engine_rotation", time * PREVIEW_ENGINE_ROTATION);
        BBAnimationVariables.set("pressing_interpolated_x", 0f);
        BBAnimationVariables.set("pressing_interpolated_y", 0f);
        BBAnimationVariables.set("pressing_interpolated_z", 0f);
        BBAnimationVariables.set("yaw", 0f);
        BBAnimationVariables.set("pitch", 0f);
        BBAnimationVariables.set("roll", 0f);
        BBAnimationVariables.set("velocity_x", 0f);
        BBAnimationVariables.set("velocity_y", 0f);
        BBAnimationVariables.set("velocity_z", 0f);
        BBAnimationVariables.resetReserved();
        BBAnimationVariables.resetGround();

        LodSelection selection = LodSelection.of(near, model.hasLod1Bone);
        renderRoot(model, matrixStack, buffer, light, time, selection, context, parts, null,
                animationName, animationSpeed);
    }

    /**
     * World-space render at 1:1 BlockBench scale using externally populated
     * {@link BBAnimationVariables}. LOD selection and movable-part context come from the synced
     * pack configuration and proxy telemetry.
     */
    public static void renderWorldModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                        int light, float time, LodSelection selection,
                                        ModelPartContext context, ModelPartRenderHandler parts) {
        renderWorldModel(model, matrixStack, buffer, light, time, selection, context, parts, null);
    }

    /**
     * World-space render with an optional per-object hook (lights). The hook runs inside the exact
     * object-local pose and therefore follows animated bones, gear, doors and model scaling.
     */
    public static void renderWorldModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                        int light, float time, LodSelection selection,
                                        ModelPartContext context, ModelPartRenderHandler parts,
                                        ObjectRenderHook hook) {
        renderWorldModel(model, matrixStack, buffer, light, time, selection, context, parts, hook,
                "", 1.0f);
    }

    /** World render with pack-selected animation name and time multiplier. */
    public static void renderWorldModel(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                        int light, float time, LodSelection selection,
                                        ModelPartContext context, ModelPartRenderHandler parts,
                                        ObjectRenderHook hook, String animationName,
                                        float animationSpeed) {
        if (model.root.isEmpty()) {
            return;
        }
        renderRoot(model, matrixStack, buffer, light, time, selection, context, parts, hook,
                animationName, animationSpeed);
    }

    /**
     * Re-renders one named object (and, when the name is a bone, its subtree) with an emissive
     * tint. Used by the light renderer to make the model's own lamp faces glow.
     */
    public static boolean renderEmissiveObject(BBModel model, String objectName,
                                               PoseStack matrixStack, DeferredRenderBuffer buffer,
                                               int light, float time, LodSelection selection,
                                               ModelPartContext context, ModelPartRenderHandler parts,
                                               float red, float green, float blue, float alpha) {
        if (model == null || objectName == null || objectName.isBlank()) {
            return false;
        }
        try {
            Highlight highlight = new Highlight(objectName, red, green, blue, alpha);
            PartTransform transform = new PoseStackPartTransform(matrixStack);
            BBAnimation animation = model.findAnimation("");
            float animationTime = scaleAnimationTime(time, 1.0f);
            model.root.forEach(object -> renderObject(model, object, matrixStack, buffer, light, time,
                    selection, context, parts, transform, 1f, highlight, false, null,
                    animation, animationTime));
            return true;
        } catch (VirtualMachineError error) {
            throw error;
        } catch (Throwable failure) {
            EMISSIVE_FAILURES.report(modelKey(model) + "#" + objectName, failure);
            return false;
        }
    }

    private static String modelKey(BBModel model) {
        return model == null ? "unknown" : String.valueOf(model.id);
    }

    /** Applies {@code animation.speed} to the render clock with a finite defensive clamp. */
    static float scaleAnimationTime(float time, float animationSpeed) {
        float speed = Float.isFinite(animationSpeed)
                ? Math.max(ModelConfig.MIN_ANIMATION_SPEED,
                Math.min(ModelConfig.MAX_ANIMATION_SPEED, animationSpeed))
                : 1.0f;
        return time * speed;
    }

    private static void renderRoot(BBModel model, PoseStack matrixStack, DeferredRenderBuffer buffer,
                                   int light, float time, LodSelection selection,
                                   ModelPartContext context, ModelPartRenderHandler parts,
                                   ObjectRenderHook hook, String animationName,
                                   float animationSpeed) {
        ModelPartRenderHandler handler = parts == null ? PLATFORM_PARTS : parts;
        PartTransform transform = new PoseStackPartTransform(matrixStack);
        BBAnimation animation = model.findAnimation(animationName);
        float animationTime = scaleAnimationTime(time, animationSpeed);
        model.root.forEach(object -> renderObject(model, object, matrixStack, buffer, light, time,
                selection, context, handler, transform, 1f, null, false, hook,
                animation, animationTime));
    }

    private static void renderObject(BBModel model, BBObject object, PoseStack matrixStack,
                                     DeferredRenderBuffer buffer, int light, float time,
                                     LodSelection selection, ModelPartContext context,
                                     ModelPartRenderHandler parts, PartTransform transform,
                                     float inheritedAlpha, Highlight highlight,
                                     boolean insideHighlight, ObjectRenderHook hook,
                                     BBAnimation animation, float animationTime) {
        // Banner/weapon meshes need dedicated pipelines and are out of v1 scope (§8.5).
        if (ModelPartRenderHandler.isSuppressed(object.name)) {
            return;
        }

        matrixStack.pushPose();
        try {
            matrixStack.translate(object.origin.x(), object.origin.y(), object.origin.z());

            if (animation != null) {
                // UUID is authoritative for every object, including meshes with historical UUIDs.
                // Name fallback is reserved for bones: BlockBench can retain a legacy type="bone"
                // animator whose name matches a child mesh (Comanche DoorR/door_r), and applying it
                // to the mesh too rotates the door a second time around the mesh's origin=0.
                boolean allowNameFallback = allowsNameFallback(object);
                BBAnimator animator = animation.findAnimator(object.uuid, object.name,
                        allowNameFallback);
                if (animator != null) {
                    Vector3f position = animator.sample(animation, BBAnimator.Channel.POSITION,
                            animationTime);
                    position.mul(1.0f / 16.0f);
                    matrixStack.translate(position.x(), position.y(), position.z());

                    Vector3f rotation = animator.sample(animation, BBAnimator.Channel.ROTATION,
                            animationTime);
                    rotation.mul(DEGREES_TO_RADIANS);
                    matrixStack.mulPose(BbUtil.fromXYZ(rotation));

                    Vector3f scale = animator.sample(animation, BBAnimator.Channel.SCALE, animationTime);
                    matrixStack.scale(scale.x(), scale.y(), scale.z());
                }
            }

            matrixStack.mulPose(BbUtil.fromXYZ(object.rotation));

            if (object instanceof BBBone bone) {
                parts.animate(bone.name, context, transform);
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
                    // The pose still has its origin at the bone origin here; light anchors use
                    // this exact transform so a flare mounted on an animated door/body follows it.
                    if (hook != null) {
                        hook.onBone(model, bone, matrixStack, time, selection, context, parts);
                    }
                    matrixStack.translate(-object.origin.x(), -object.origin.y(), -object.origin.z());
                    float boneAlpha = parts.alpha(bone.name, context, inheritedAlpha);
                    boolean inside = insideHighlight
                            || (highlight != null && highlight.matches(bone.name));
                    bone.children.forEach(child -> renderObject(model, child, matrixStack, buffer,
                            light, time, selection, context, parts, transform, boneAlpha, highlight,
                            inside, hook, animation, animationTime));
                }
            } else if (object instanceof BBFaceContainer container) {
                boolean selected = insideHighlight
                        || (highlight != null && highlight.matches(container.getName()));
                if (highlight == null || selected) {
                    float alpha = parts.alpha(container.getName(), context, inheritedAlpha);
                    renderFaces(container, matrixStack, buffer, light, alpha, parts,
                            selected ? highlight : null);
                }
                if (hook != null) {
                    hook.onFaceContainer(model, container, matrixStack, time, selection, context, parts);
                }
            }
        } finally {
            // Always restore the pose stack even when a malformed child aborts this subtree; the
            // exception is isolated by the owning world/preview render entry point.
            matrixStack.popPose();
        }
    }

    /**
     * Name fallback is only legal for bones. A mesh must never replay a bone animator by name,
     * even when the outliner bone was renamed (Comanche's {@code DoorR} vs {@code door_r mesh}) and
     * the model has no bone with the exact mesh name.
     */
    static boolean allowsNameFallback(BBObject object) {
        return object instanceof BBBone;
    }

    private static void renderFaces(BBFaceContainer container, PoseStack matrixStack,
                                    DeferredRenderBuffer buffer, int light, float alpha,
                                    ModelPartRenderHandler parts, Highlight highlight) {
        if (alpha <= ALPHA_CUTOFF) {
            return;
        }
        PoseStack.Pose pose = matrixStack.last();
        Matrix4f matrix = pose.pose();
        boolean emissive = highlight != null;
        float red = emissive ? highlight.red() : 1f;
        float green = emissive ? highlight.green() : 1f;
        float blue = emissive ? highlight.blue() : 1f;
        float tintAlpha = emissive ? highlight.alpha() : 1f;
        int packedLight = emissive ? LightCoordsUtil.FULL_BRIGHT : light;
        for (BBFace face : container.getFaces()) {
            if (face.texture == null) {
                continue;
            }
            Identifier texLoc = face.texture.resolveLocation();
            VertexConsumer vertices = buffer.getBuffer(renderType(container, texLoc, alpha,
                    parts, emissive));
            int vertexAlpha = Math.round(255f * Math.max(0f, Math.min(1f, alpha * tintAlpha)));
            int redChannel = Math.round(255f * Math.max(0f, Math.min(1f, red)));
            int greenChannel = Math.round(255f * Math.max(0f, Math.min(1f, green)));
            int blueChannel = Math.round(255f * Math.max(0f, Math.min(1f, blue)));
            for (BBFace.BBVertex vertex : face.vertices) {
                vertices.addVertex(matrix, vertex.x, vertex.y, vertex.z)
                        .setColor(redChannel, greenChannel, blueChannel, vertexAlpha)
                        .setUv(vertex.u, vertex.v)
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(packedLight)
                        .setNormal(pose, vertex.nx, vertex.ny, vertex.nz);
            }
        }
    }

    private static net.minecraft.client.renderer.rendertype.RenderType renderType(
            BBFaceContainer container, Identifier texture, float alpha,
            ModelPartRenderHandler parts, boolean emissive) {
        if (emissive) {
            return RenderTypes.entityTranslucentEmissive(texture);
        }
        if (alpha < 0.999f || parts.isTranslucent(container.getName())) {
            return RenderTypes.entityTranslucent(texture);
        }
        return container.enableCulling()
                ? RenderTypes.entityCutoutCull(texture)
                : RenderTypes.entityCutout(texture);
    }

    private record Highlight(String objectName, float red, float green, float blue, float alpha) {
        private boolean matches(String candidate) {
            return candidate != null && candidate.equalsIgnoreCase(objectName);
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