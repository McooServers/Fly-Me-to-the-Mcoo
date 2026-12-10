package dev.flymetothemcoo.adapter262.client.gui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.layout.LayoutStyle;

/** Flat 5px progress bar used by the maintenance modal. */
final class GarageBarWidget extends GarageWidget {
    private final int fillColor;
    private float ratio;

    GarageBarWidget(ComponentContext context, int fillColor) {
        super(context);
        this.fillColor = fillColor;
        style().position(LayoutStyle.Position.ABSOLUTE);
    }

    void setRatio(float ratio) {
        this.ratio = Math.max(0f, Math.min(1f, ratio));
    }

    @Override
    public boolean contains(float x, float y) {
        return false;
    }

    @Override
    public void renderBackground(IRenderContext ctx) {
        float x = bounds().x();
        float y = bounds().y();
        float w = bounds().width();
        float h = Math.max(3f, bounds().height());
        rect(ctx, x, y, w, h, 0xFF141415);
        rect(ctx, x + 1f, y + 1f, w - 2f, h - 2f, 0xFF4F4F4F);
        float fill = (w - 2f) * ratio;
        if (fill > 0f) {
            rect(ctx, x + 1f, y + 1f, fill, h - 2f, fillColor);
        }
    }
}