package dev.flymetothemcoo.adapter262.client.gui.preview;

import dev.hiore.adapter262.IModelPreviewRenderer;
import dev.hiore.adapter262.OreGuiScale;
import dev.hiore.components.platform.IModelPreviewHandle;
import dev.hiore.core.geom.Rect2f;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

/**
 * FlyMe side of the HiOre model-preview contract: turns a {@link BbModelPreviewHandle} into a PIP
 * state. The actual geometry stays in this adapter and never enters HiOre.
 */
public final class FlyMeModelPreviewRenderer implements IModelPreviewRenderer {
    private static final float MODEL_SCALE = 44f;

    @Override
    public void submit(IModelPreviewHandle handle, GuiGraphicsExtractor extractor, Rect2f rect,
                       float yaw, float pitch, float zoom, boolean orthographic,
                       float partialTick) {
        if (!(handle instanceof BbModelPreviewHandle modelHandle) || !modelHandle.isReady()) {
            return;
        }
        GuiRenderState state = GuiRenderStateAccess.renderState(extractor);
        if (state == null) {
            return;
        }
        float renderScale = OreGuiScale.renderScale();
        int x0 = Math.round(rect.x() * renderScale);
        int y0 = Math.round(rect.y() * renderScale);
        int x1 = x0 + Math.round(rect.width() * renderScale);
        int y1 = y0 + Math.round(rect.height() * renderScale);
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        ScreenRectangle scissor = GuiRenderStateAccess.scissorArea(extractor);
        state.addPicturesInPictureState(new ModelPreviewState(modelHandle, x0, y0, x1, y1,
                MODEL_SCALE * renderScale, scissor, yaw, pitch, zoom, partialTick));
    }
}