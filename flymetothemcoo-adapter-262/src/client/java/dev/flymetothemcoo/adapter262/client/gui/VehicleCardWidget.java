package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.gui.preview.GarageGameObjectRenderer;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.OreWidget;
import dev.hiore.components.platform.IModelPreviewHandle;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.TypeRole;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * One 100×116 vehicle card: a 100×100 model preview with a 1px border plus a 14px name row.
 * Unlocked-but-not-owned entries render the lock badge to the left of the name.
 */
final class VehicleCardWidget extends GarageWidget {
    static final float CARD_WIDTH = 100f;
    static final float CARD_HEIGHT = 116f;

    private static final int FRAME_FILL = 0xFF1E1E1F;
    private static final int FRAME_BORDER = 0xFF141415;
    private static final int NAME_BAR = 0xFF3C3D3E;
    private static final int HOVER = 0x33FFFFFF;
    /** Model zoom tuned on 1600×900 / guiScale=2 so the widest demo model keeps an 8px gutter. */
    private static final float MODEL_ZOOM = 0.65f;
    /**
     * The PIP perspective makes the rotated silhouette lean left of the AABB centre; shifting the
     * preview window recentres it without changing the authored 3/4 view. The window narrows by the
     * same amount so the right edge stays inside the 1px frame.
     */
    private static final float MODEL_SHIFT_X = 4f;

    private final String defId;
    private final String name;
    private final boolean locked;
    private final Identifier modelId;
    private final Rect2f previewRect = new Rect2f();
    private final Rect2f lockRect = new Rect2f();

    private IModelPreviewHandle model;
    private Runnable onClick;
    private float yaw = -12f;
    private boolean hovered;
    private int retryTicks;

    VehicleCardWidget(ComponentContext context, String defId, String name, boolean locked,
                      @Nullable Identifier modelId, Runnable onClick) {
        super(context);
        this.defId = defId;
        this.name = name == null ? defId : name;
        this.locked = locked;
        this.modelId = modelId;
        this.onClick = onClick;
        this.model = modelId == null ? null : GarageGameObjectRenderer.handleFor(modelId);
        style().position(LayoutStyle.Position.ABSOLUTE)
                .width(CARD_WIDTH).height(CARD_HEIGHT);
    }

    void place(float x, float y) {
        style().left(x).top(y);
    }

    void setOnClick(Runnable onClick) {
        this.onClick = onClick;
    }

    String defId() {
        return defId;
    }

    @Override
    public void setHovered(boolean hovered) {
        this.hovered = hovered;
    }

    @Override
    public boolean pointerDown(float x, float y) {
        return contains(x, y);
    }

    @Override
    public boolean pointerUp(float x, float y) {
        if (!contains(x, y) || onClick == null) {
            return false;
        }
        onClick.run();
        return true;
    }

    @Override
    public void update(float deltaSeconds) {
        if (ClientSettings.get().previewAutoRotate()) {
            yaw = (yaw + deltaSeconds * 24f) % 360f;
        }
        retryTicks++;
        if ((model == null || !model.isReady()) && modelId != null && retryTicks % 40 == 0) {
            model = GarageGameObjectRenderer.handleFor(modelId);
        }
        super.update(deltaSeconds);
    }

    @Override
    public void renderBackground(IRenderContext ctx) {
        float x = bounds().x();
        float y = bounds().y();
        rect(ctx, x, y, CARD_WIDTH, 100f, FRAME_FILL);
        outline(ctx, x, y, CARD_WIDTH, 100f, 1f, FRAME_BORDER);
        previewRect.set(x + 1f + 4f, y + 1f, 94f, 98f);
        if (model != null && model.isReady()) {
            context.gameObjectRenderer().submitModel(model, previewRect, yaw, 18f, 0.65f, false);
        } else {
            textCentered(ctx, "?", x + CARD_WIDTH * 0.5f, y + 40f, TypeRole.TITLE, 0xFF5A5B5C);
        }
        if (hovered) {
            rect(ctx, x + 1f, y + 1f, 98f, 98f, HOVER);
        }
        rect(ctx, x, y + 100f, CARD_WIDTH, 16f, NAME_BAR);
    }

    @Override
    public void renderForeground(IRenderContext ctx) {
        float x = bounds().x();
        float y = bounds().y();
        String display = ellipsize(name, locked ? 80f : 94f);
        float textWidth = textWidth(display, TypeRole.BODY);
        float textTop = y + 102f;
        if (locked) {
            float total = 12f + 3f + textWidth;
            float start = x + Math.max(0f, (CARD_WIDTH - total) * 0.5f);
            lockRect.set(start, y + 102f, 12f, 12f);
            ctx.submitTexture(GarageTexture.BADGE_LOCKED, lockRect, 0xFFFFFFFF);
            text(ctx, display, start + 15f, textTop, TypeRole.BODY, TEXT_SECONDARY);
        } else {
            text(ctx, display, x + Math.max(0f, (CARD_WIDTH - textWidth) * 0.5f), textTop,
                    TypeRole.BODY, TEXT_PRIMARY);
        }
    }

    private String ellipsize(String value, float maxWidth) {
        if (value == null || value.isEmpty() || maxWidth <= 0f) {
            return "";
        }
        String display = value;
        while (display.length() > 1 && textWidth(display, TypeRole.BODY) > maxWidth) {
            display = display.substring(0, display.length() - 1);
        }
        return display;
    }
}