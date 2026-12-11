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

        float time = minecraft.level != null
                ? minecraft.level.getGameTime() + state.partialTick()
                : state.partialTick();
        DeferredRenderBuffer buffer = new DeferredRenderBuffer();
        BBModelRenderer.renderModel(state.handle().model(), poseStack, buffer,
                LightCoordsUtil.FULL_BRIGHT, time, true);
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