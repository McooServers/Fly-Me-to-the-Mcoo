package dev.flymetothemcoo.adapter262.client.gui.preview;

import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModel;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.hiore.components.platform.IModelPreviewHandle;
import net.minecraft.resources.Identifier;

/**
 * HiOre model preview handle backed by a parsed BlockBench graph. Only the stable resource id is
 * exposed as the cache key; the model itself stays inside the FlyMe adapter.
 */
public final class BbModelPreviewHandle implements IModelPreviewHandle {
    private final Identifier modelId;
    private final BBModel model;

    private BbModelPreviewHandle(Identifier modelId, BBModel model) {
        this.modelId = modelId;
        this.model = model;
    }

    public static BbModelPreviewHandle load(Identifier modelId) {
        return new BbModelPreviewHandle(modelId, BBModelLoader.get(modelId));
    }

    @Override
    public String key() {
        return modelId.toString();
    }

    @Override
    public boolean isReady() {
        return model != null && !model.root.isEmpty();
    }

    public BBModel model() {
        return model;
    }
}