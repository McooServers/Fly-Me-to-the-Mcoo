package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBAnimationVariables;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModel;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelRenderer;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.LodSelection;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.ModelPartContext;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.ModelPartRenderHandler;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

/**
 * Dynamic client renderer for proxy entities. Resolves each entity's BlockBench model by
 * server-synced {@code entityId ↔ definitionId} mapping; safely falls back to the vanilla entity
 * renderer when unmapped or when the model is not yet available.
 *
 * <p>Model scale and {@code lod0}/{@code lod1} threshold come from the synced pack configuration
 * ({@code model.scale} / {@code model.lod_distance}); there is no hardcoded 48-block constant.</p>
 */
public final class ProxyModelRenderer<T extends Entity>
        extends EntityRenderer<T, ProxyModelRenderer.ProxyRenderState<T>> {
    private static final ModelPartRenderHandler PARTS = ModelPartRenderHandler.platformDefault();

    private final EntityRenderer<?, ?> fallback;

    public ProxyModelRenderer(EntityRendererProvider.Context context,
                              EntityRenderer<?, ?> fallback) {
        super(context);
        this.fallback = fallback;
    }

    @Override
    public ProxyRenderState<T> createRenderState() {
        ProxyRenderState<T> state = new ProxyRenderState<>();
        state.fallbackState = ((EntityRenderer<?, ?>) fallback).createRenderState();
        return state;
    }

    @Override
    public void extractRenderState(T entity, ProxyRenderState<T> state, float tickDelta) {
        super.extractRenderState(entity, state, tickDelta);
        Identifier resolvedModel = ClientProxyStateRegistry.resolveModelId(entity).orElse(null);
        state.modelId = resolvedModel;
        state.proxy = resolvedModel != null;
        ClientProxyState proxyState = ClientProxyStateRegistry.get(entity);

        // MC 26.2's EntityRenderer lerps xOld/yOld/zOld, while Camera lerps xo/yo/zo. Mixins keep
        // both pairs on the replay clock, but explicitly pinning the render position here makes
        // model/camera lockstep independent of any other vanilla path touching the proxy entity.
        if (proxyState != null && proxyState.posInitialized) {
            state.x = proxyState.posX(tickDelta);
            state.y = proxyState.posY(tickDelta);
            state.z = proxyState.posZ(tickDelta);
        }

        // Keep the vanilla state populated even for proxies so unmapped entities fall back cleanly.
        extractFallback(entity, state.fallbackState, tickDelta);

        if (state.proxy) {
            state.entity = entity;
            state.light = getPackedLightCoords(entity, tickDelta);
            state.time = (entity.level().getGameTime() % 24000 + tickDelta) / 20.0f;

            state.modelScale = 1.0f;
            state.lodDistance = 0.0f;
            if (proxyState != null && proxyState.config != null) {
                state.modelScale = proxyState.config.modelScale();
                state.lodDistance = proxyState.config.lodDistance()
                        * ClientSettings.get().lodDistanceScale();
            }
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
                state.enginePower = proxyState.enginePower;
                state.onGround = proxyState.onGround;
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
                state.enginePower = 0.0f;
                state.onGround = entity.onGround();
            }
            state.tickCount = entity.tickCount;
            state.context = new ModelPartContext(state.time, state.engineRotation,
                    state.enginePower, state.tickCount, state.yaw, state.pitch, state.roll,
                    state.pressingX, state.pressingY, state.pressingZ,
                    state.vx, state.vy, state.vz, state.onGround);
        }
    }

    @Override
    public void submit(ProxyRenderState<T> state, PoseStack matrixStack,
                       SubmitNodeCollector collector, CameraRenderState cameraState) {
        Minecraft client = Minecraft.getInstance();
        if (state.proxy && !ClientSettings.get().firstPersonModelVisible()
                && client.options.getCameraType().isFirstPerson()
                && state.entity != null
                && state.entity.getFirstPassenger() == client.player) {
            return;
        }
        if (!state.proxy || state.modelId == null) {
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
        BBAnimationVariables.resetReserved();

        LodSelection lod = LodSelection.select((float) state.distanceToCameraSq,
                state.lodDistance, model.hasLod1Bone);
        ClientProxyStateRegistry.noteLodState(state.entity, lod.renderLod1(),
                state.distanceToCameraSq, state.lodDistance);
        DeferredRenderBuffer buffer = new DeferredRenderBuffer();
        matrixStack.pushPose();
        matrixStack.mulPose(Axis.YP.rotationDegrees(-state.yaw));
        matrixStack.mulPose(Axis.XP.rotationDegrees(state.pitch));
        matrixStack.mulPose(Axis.ZP.rotationDegrees(state.roll));
        float scale = Float.isFinite(state.modelScale) && state.modelScale > 0f
                ? state.modelScale : 1.0f;
        matrixStack.scale(scale, scale, scale);
        BBModelRenderer.renderWorldModel(model, matrixStack, buffer, state.light, state.time, lod,
                state.context, PARTS);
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
        public float enginePower;
        public float pressingX;
        public float pressingY;
        public float pressingZ;
        public float vx;
        public float vy;
        public float vz;
        public boolean onGround;
        public int tickCount;
        public float modelScale = 1.0f;
        public float lodDistance;
        public ModelPartContext context = ModelPartContext.preview(0f);
        public Identifier modelId;
        public EntityRenderState fallbackState;
    }
}