package dev.flymetothemcoo.adapter262.client.gui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.TypeRole;
import java.util.function.IntConsumer;

/**
 * Fixed 90×20 garage tab strip with an external 12×12 texture icon, label and a 2px
 * selected/unselected underline. Built directly on {@link OreWidget}/{@link IRenderContext}
 * because HiOre's {@code OreTabs} only understands built-in {@code IconKey} bitmaps.
 */
final class GarageTabBar extends GarageWidget {
    private static final String[] LABELS = {
            GarageTexts.tr("flymetothemcoo.gui.tab.warehouse", "仓库"),
            GarageTexts.tr("flymetothemcoo.gui.tab.settings", "设置"),
            GarageTexts.tr("flymetothemcoo.gui.tab.about", "关于")};
    private static final String[] ICONS = {
            GarageTexture.TAB_WAREHOUSE, GarageTexture.TAB_SETTINGS, GarageTexture.TAB_ABOUT};
    private static final float TAB_WIDTH = 90f;
    private static final float TAB_HEIGHT = 20f;
    private static final int STRIP = 0xFF232425;
    private static final int SELECTED = 0xFF3C8527;
    private static final int UNSELECTED = 0xFF202021;
    private static final int HOVER = 0xFF3C3D3E;

    private int current;
    private int hovered = -1;
    private IntConsumer onSelect;

    GarageTabBar(ComponentContext context, int current) {
        super(context);
        this.current = Math.max(0, Math.min(LABELS.length - 1, current));
        style().position(LayoutStyle.Position.ABSOLUTE)
                .left(1f).top(21f).width(798f).height(TAB_HEIGHT);
    }

    void setCurrent(int index) {
        if (index >= 0 && index < LABELS.length) {
            current = index;
        }
        hovered = -1;
    }

    void setOnSelect(IntConsumer onSelect) {
        this.onSelect = onSelect;
    }

    @Override
    public void setHovered(boolean hovered) {
        super.setHovered(hovered);
        if (!hovered) {
            this.hovered = -1;
        }
    }

    @Override
    public boolean pointerMove(float x, float y) {
        hovered = indexAt(x, y);
        return false;
    }

    @Override
    public boolean pointerDown(float x, float y) {
        return indexAt(x, y) >= 0;
    }

    @Override
    public boolean pointerUp(float x, float y) {
        int index = indexAt(x, y);
        if (index < 0) {
            return false;
        }
        current = index;
        hovered = -1;
        if (onSelect != null) {
            onSelect.accept(index);
        }
        return true;
    }

    private int indexAt(float x, float y) {
        if (!contains(x, y)) {
            return -1;
        }
        int index = (int) ((x - bounds().x()) / TAB_WIDTH);
        return index >= 0 && index < LABELS.length ? index : -1;
    }

    @Override
    public void renderBackground(IRenderContext ctx) {
        float x = bounds().x();
        float y = bounds().y();
        rect(ctx, x, y, bounds().width(), TAB_HEIGHT, STRIP);
        for (int i = 0; i < LABELS.length; i++) {
            float tabX = x + i * TAB_WIDTH;
            if (i == hovered && i != current) {
                rect(ctx, tabX, y, TAB_WIDTH, TAB_HEIGHT, HOVER);
            }
        }
        // The 1px outer border must be drawn first; the 2px indicator then sits above it and is
        // no longer clipped to a single physical pixel.
        rect(ctx, x, y + TAB_HEIGHT - 1f, bounds().width(), 1f, 0xFF141415);
        for (int i = 0; i < LABELS.length; i++) {
            float tabX = x + i * TAB_WIDTH;
            rect(ctx, tabX, y + TAB_HEIGHT - 3f, TAB_WIDTH, 2f,
                    i == current ? SELECTED : UNSELECTED);
        }
    }

    @Override
    public void renderForeground(IRenderContext ctx) {
        float x = bounds().x();
        float y = bounds().y();
        for (int i = 0; i < LABELS.length; i++) {
            float tabX = x + i * TAB_WIDTH;
            int tint = i == current ? WHITE : MUTED;
            iconTexture(ctx, ICONS[i], tabX + 8f, y + 4f, 12f, tint);
            text(ctx, LABELS[i], tabX + 24f, y + (TAB_HEIGHT - TypeRole.BODY.lineHeight()) / 2f,
                    TypeRole.BODY, tint);
        }
    }
}