package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBAnimationVariables;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModel;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelRenderer;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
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
 * BlockBench graph driven by {@link BBAnimationVariables}; non-proxy HappyGhasts/Minecarts
 * delegate to the vanilla renderer.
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
        boolean proxy = ClientProxyStateRegistry.isManagedProxy(entity)
                || ProxyTags.isProxy(entity.entityTags())
                || (entity.getCustomName() != null
                && ProxyTags.PROXY.equals(entity.getCustomName().getString()));
        state.proxy = proxy;

        // Keep the vanilla state populated even for proxies so distant LOD can fall back to it.
        extractFallback(entity, state.fallbackState, tickDelta);

        if (proxy) {
            state.entity = entity;
            state.light = getPackedLightCoords(entity, tickDelta);
            state.time = (entity.level().getGameTime() % 24000 + tickDelta) / 20.0f;

            ClientProxyState proxyState = ClientProxyStateRegistry.get(entity);
            if (proxyState != null && proxyState.hasTelemetry) {
                state.yaw = proxyState.yaw(tickDelta);
                state.pitch = proxyState.pitch(tickDelta);
                state.roll = proxyState.roll(tickDelta);
                state.engineRotation = proxyState.engineRotation.getSmooth(tickDelta);
                state.pressingX = proxyState.pressingInterpolatedX.getSmooth(tickDelta);
                state.pressingY = proxyState.pressingInterpolatedY.getSmooth(tickDelta);
                state.pressingZ = proxyState.pressingInterpolatedZ.getSmooth(tickDelta);
                state.vx = proxyState.vx;
                state.vy = proxyState.vy;
                state.vz = proxyState.vz;
            } else {
                state.yaw = entity.getViewYRot(tickDelta);
                state.pitch = entity.getViewXRot(tickDelta);
                state.roll = 0.0f;
                state.engineRotation = 0.0f;
                state.pressingX = 0.0f;
                state.pressingY = 0.0f;
                state.pressingZ = 0.0f;
                state.vx = 0.0f;
                state.vy = 0.0f;
                state.vz = 0.0f;
            }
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
            submitFallback(state.fallbackState, matrixStack, collector, cameraState);
            return;
        }

        BBAnimationVariables.set("time", state.time);
        BBAnimationVariables.set("engine_rotation", state.engineRotation);
        BBAnimationVariables.set("pressing_interpolated_x", state.pressingX);
        BBAnimationVariables.set("pressing_interpolated_y", state.pressingY);
        BBAnimationVariables.set("pressing_interpolated_z", state.pressingZ);
        BBAnimationVariables.set("yaw", state.yaw);
        BBAnimationVariables.set("pitch", state.pitch);
        BBAnimationVariables.set("roll", state.roll);
        BBAnimationVariables.set("velocity_x", state.vx);
        BBAnimationVariables.set("velocity_y", state.vy);
        BBAnimationVariables.set("velocity_z", state.vz);

        DeferredRenderBuffer buffer = new DeferredRenderBuffer();
        matrixStack.pushPose();
        matrixStack.mulPose(Axis.YP.rotationDegrees(-state.yaw));
        matrixStack.mulPose(Axis.XP.rotationDegrees(state.pitch));
        matrixStack.mulPose(Axis.ZP.rotationDegrees(state.roll));
        BBModelRenderer.renderWorldModel(model, matrixStack, buffer, state.light, state.time,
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
        public float pitch;
        public float roll;
        public float time;
        public float engineRotation;
        public float pressingX;
        public float pressingY;
        public float pressingZ;
        public float vx;
        public float vy;
        public float vz;
        public Identifier modelId;
        public EntityRenderState fallbackState;
    }
}
