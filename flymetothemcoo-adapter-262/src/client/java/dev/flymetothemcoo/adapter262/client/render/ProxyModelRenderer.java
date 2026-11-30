package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModel;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelRenderer;
import dev.flymetothemcoo.core.ProxyTags;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

/**
 * Client renderer for proxy entities. Proxy geometry uses the ported ImmersiveAircraft 26.2
 * BlockBench graph; non-proxy HappyGhasts/Minecarts delegate to the vanilla renderer.
 */
public final class ProxyModelRenderer<T extends Entity>
        extends EntityRenderer<T, ProxyModelRenderer.ProxyRenderState<T>> {
    private static final double LOD_FALLBACK_DISTANCE_SQUARED = 48.0 * 48.0;

    private final EntityRenderer<?, ?> fallback;
    private final Identifier modelId;

    public ProxyModelRenderer(EntityRendererProvider.Context context,
                              EntityRenderer<?, ?> fallback,
                              Identifier modelId) {
        super(context);
        this.fallback = fallback;
        this.modelId = modelId;
    }

    @Override
    public ProxyRenderState<T> createRenderState() {
        ProxyRenderState<T> state = new ProxyRenderState<>();
        state.modelId = modelId;
        state.fallbackState = ((EntityRenderer<?, ?>) fallback).createRenderState();
        return state;
    }

    @Override
    public void extractRenderState(T entity, ProxyRenderState<T> state, float tickDelta) {
        super.extractRenderState(entity, state, tickDelta);
        boolean proxy = ProxyTags.isProxy(entity.entityTags())
                || entity.getCustomName() != null
                && ProxyTags.PROXY.equals(entity.getCustomName().getString());
        state.proxy = proxy;

        // Keep the vanilla state populated even for proxies so distant LOD can fall back to it.
        extractFallback(entity, state.fallbackState, tickDelta);

        if (proxy) {
            state.entity = entity;
            state.yaw = entity.getViewYRot(tickDelta);
            state.light = getPackedLightCoords(entity, tickDelta);
            state.time = entity.tickCount + tickDelta;
        }
    }

    @Override
    public void submit(ProxyRenderState<T> state, PoseStack matrixStack,
                       SubmitNodeCollector collector, CameraRenderState cameraState) {
        if (!state.proxy || state.distanceToCameraSq > LOD_FALLBACK_DISTANCE_SQUARED) {
            submitFallback(state.fallbackState, matrixStack, collector, cameraState);
            return;
        }

        BBModel model = BBModelLoader.get(state.modelId);
        if (model == null || model.root.isEmpty()) {
            return;
        }

        DeferredRenderBuffer buffer = new DeferredRenderBuffer();
        matrixStack.pushPose();
        matrixStack.mulPose(Axis.YP.rotationDegrees(-state.yaw));
        BBModelRenderer.renderModel(model, matrixStack, buffer, state.light, state.time,
                BBModelRenderer.isNear((float) state.distanceToCameraSq));
        matrixStack.popPose();
        buffer.submit(collector);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void extractFallback(T entity, EntityRenderState state, float tickDelta) {
        ((EntityRenderer) fallback).extractRenderState(entity, state, tickDelta);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void submitFallback(EntityRenderState state, PoseStack matrixStack,
                                SubmitNodeCollector collector, CameraRenderState cameraState) {
        ((EntityRenderer) fallback).submit(state, matrixStack, collector, cameraState);
    }

    public static final class ProxyRenderState<T extends Entity> extends EntityRenderState {
        public T entity;
        public boolean proxy;
        public int light;
        public float yaw;
        public float time;
        public Identifier modelId;
        public EntityRenderState fallbackState;
    }
}