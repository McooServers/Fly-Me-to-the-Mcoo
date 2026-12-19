package dev.flymetothemcoo.adapter262.client.gui.preview;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.client.render.DeferredRenderBuffer;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.LightCoordsUtil;

/**
 * Renders one {@link ModelPreviewState} into the PIP texture. The vanilla PIP base already
 * translates to the texture centre, applies the GUI scale and flips Z, so this renderer only adds
 * the user view rotation and zoom before submitting the ported BlockBench geometry.
 */
public final class ModelPreviewPipRenderer extends PictureInPictureRenderer<ModelPreviewState> {
    private static final double NANOS_PER_ANIMATION_TICK = 50_000_000.0;
    private static final long ANIMATION_START_NANOS = System.nanoTime();
    private final DeferredRenderBuffer buffer = new DeferredRenderBuffer();

    @Override
    public Class<ModelPreviewState> getRenderStateClass() {
        return ModelPreviewState.class;
    }

    @Override
    protected void renderToTexture(ModelPreviewState state, PoseStack poseStack,
                                   SubmitNodeCollector collector) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);

        poseStack.pushPose();
        // MC 26.2 PIP uses a +Y-down orthographic projection without flipping Y: flip the authored
        // +Y-up BlockBench model, then apply pitch/yaw as a turntable so back-face culling stays valid.
        poseStack.mulPose(Axis.XP.rotationDegrees(180f));
        poseStack.mulPose(Axis.XP.rotationDegrees(state.pitch()));
        poseStack.mulPose(Axis.YP.rotationDegrees(state.yaw()));
        poseStack.scale(state.zoom(), state.zoom(), state.zoom());
        // The authored geometry keeps its BlockBench origin; move the true AABB centre onto the
        // rotation pivot so pitch/yaw orbit the model centre regardless of pack asymmetry.
        poseStack.translate(-state.handle().model().centerX(), -state.handle().model().centerY(),
                -state.handle().model().centerZ());

        // The preview clock is local to the renderer. A world's accumulated tick count can
        // jump on sync, and converting a large count to float erases the render fraction.
        long elapsedNanos = System.nanoTime() - ANIMATION_START_NANOS;
        float animationTime = (float) (elapsedNanos / NANOS_PER_ANIMATION_TICK);
        buffer.begin();
        BBModelRenderer.renderModel(state.handle().model(), poseStack, buffer,
                LightCoordsUtil.FULL_BRIGHT, animationTime, true);
        poseStack.popPose();
        buffer.submit(collector);
    }

    @Override
    protected float getTranslateY(int textureHeight, int guiScale) {
        return textureHeight / 2f;
    }

    @Override
    protected String getTextureLabel() {
        return "flymetothemcoo_model_preview";
    }
}