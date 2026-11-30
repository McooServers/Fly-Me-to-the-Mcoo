package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.gui.preview.BbModelPreviewHandle;
import dev.flymetothemcoo.adapter262.client.gui.preview.FlyMeModelPreviewRenderer;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.api.SceneSize;
import dev.hiore.components.OreModelPreview;
import dev.hiore.components.OreWidget;
import dev.hiore.components.scene.SceneBuilder;
import dev.hiore.components.scene.SceneModel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * G3 vehicle preview screen built from HiOre scenes. The {@link OreModelPreview} widget renders the
 * real BlockBench model through the FlyMe PIP renderer; no client-side fake entity is created.
 */
public final class VehiclePreviewScreen extends Screen {
    private final Identifier modelId;
    private final String title;
    private HiOreHost host;

    public VehiclePreviewScreen(Identifier modelId, String title) {
        super(Component.literal(title));
        this.modelId = modelId;
        this.title = title;
    }

    @Override
    protected void init() {
        if (host != null) {
            return;
        }

        host = HiOreHost.mount(this, scene(), new FlyMeModelPreviewRenderer());
        attachModel(host.scene().root());
    }

    private SceneModel scene() {
        return SceneBuilder.create(SceneSize.MEDIUM)
                .label("Fly Me to the Mcoo")
                .label(title)
                .modelPreview()
                .label("Drag to rotate · Scroll to zoom")
                .build();
    }

    private void attachModel(OreWidget root) {
        List<OreModelPreview> previews = new ArrayList<>();
        collect(root, previews);
        if (previews.isEmpty()) {
            return;
        }
        OreModelPreview preview = previews.get(0);
        preview.setModel(BbModelPreviewHandle.load(modelId));
        preview.setView(0f, 15f);
    }

    private static void collect(OreWidget widget, List<OreModelPreview> previews) {
        if (widget instanceof OreModelPreview preview) {
            previews.add(preview);
        }
        for (OreWidget child : widget.children()) {
            collect(child, previews);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}