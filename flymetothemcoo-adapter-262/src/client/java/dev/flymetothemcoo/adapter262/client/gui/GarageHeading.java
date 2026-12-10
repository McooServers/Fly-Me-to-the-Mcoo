package dev.flymetothemcoo.adapter262.client.gui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.platform.IRenderContext;

/** A non-interactive large heading that scales CJK text to the design title size. */
final class GarageHeading extends GarageWidget {
    private final String text;
    private final int argb;

    GarageHeading(ComponentContext context, String text, int argb) {
        super(context);
        this.text = text == null ? "" : text;
        this.argb = argb;
    }

    @Override
    public boolean contains(float x, float y) {
        return false;
    }

    @Override
    public void renderBackground(IRenderContext ctx) {
        title(ctx, text, bounds().x(), bounds().y(), argb);
    }
}