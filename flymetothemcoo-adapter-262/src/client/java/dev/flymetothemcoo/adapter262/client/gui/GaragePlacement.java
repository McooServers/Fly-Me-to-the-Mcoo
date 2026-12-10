package dev.flymetothemcoo.adapter262.client.gui;

import dev.hiore.components.OreButton;
import dev.hiore.components.OreWidget;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ControlState;
import dev.hiore.theme.OreTokens;

/** Absolute placement helpers shared by the garage pages and modals. */
final class GaragePlacement {
    private GaragePlacement() {
    }

    static void place(OreWidget widget, float x, float y, float width, float height) {
        widget.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(x).top(y).width(width).height(height);
    }

    /**
     * HiOre's disabled button state uses {@code offsetY = 2}, which shortens the visible face and
     * creates a 2px step against an enabled sibling. Compensate the bounds so both faces align.
     */
    static void button(OreButton button, float x, float y, float width, float height) {
        float offset = 0f;
        if (!button.isEnabled()) {
            // Pre-settle the disabled visual state before HiOre's first rendered frame.
            button.update(1.0f);
            offset = OreTokens.DARK.state(button.variant(), ControlState.DISABLED).offsetY();
        }
        place(button, x, y - offset, width, height + offset);
    }
}