package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.ExhaustPort;
import dev.flymetothemcoo.api.EngineStatus;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Local +Z points out of the nozzle. Use the white center of the existing soft wake texture. */
final class ShipPlumeRenderer {
    private static final class Layer {
        static final RenderType PLUME = RenderTypes.beaconBeam(
            Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "textures/effects/wing_wake.png"), true);
    }
    private static final int SIDES = 16;
    private static final float[] X = new float[SIDES], Y = new float[SIDES];
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/ship_plume");
    private static final long ERROR_LOG_INTERVAL_NANOS = 5_000_000_000L;
    // submit only runs on the client render thread. These scratch instances remove the per-port
    // vector/quaternion allocations from the hot path and are never shared across threads.
    private static final Vector3f SCRATCH_BACK = new Vector3f();
    private static final Vector3f SCRATCH_UP = new Vector3f();
    private static final Quaternionf SCRATCH_ROTATION = new Quaternionf();
    private static long lastErrorNanos;

    static {
        for (int i=0; i<SIDES; i++) {
            X[i] = (float)Math.cos(2*Math.PI*i/SIDES);
            Y[i] = (float)Math.sin(2*Math.PI*i/SIDES);
        }
    }

    static void submit(PoseStack stack, SubmitNodeCollector collector, List<ExhaustPort> ports,
                       ProxyModelRenderer.ProxyRenderState<?> state, boolean boost) {
        if (state == null || state.proxyState == null) {
            return;
        }
        try {
            submitPorts(stack, collector, ports, state, boost);
        } catch (RuntimeException | LinkageError exception) {
            // A single plume failure must never make the whole proxy fall back to the vanilla
            // entity renderer. Skip only this frame's plume pass and keep the structured log
            // throttled so a broken pack cannot flood the client log every frame.
            logFailure(exception);
        }
    }

    private static void submitPorts(PoseStack stack, SubmitNodeCollector collector,
                                    List<ExhaustPort> ports,
                                    ProxyModelRenderer.ProxyRenderState<?> state, boolean boost) {
        float power = Float.isFinite(state.enginePower)
                ? Math.clamp(state.enginePower, 0f, 1f) : 0f;
        float rawThrottle = state.proxyState.targetPressingZ;
        float throttle = Float.isFinite(rawThrottle)
                ? Math.clamp(Math.abs(rawThrottle), 0f, 1f) : 0f;
        for (int i=0; i<ports.size(); i++) {
            var port = ports.get(i);
            if (port.type() != EngineStatus.Type.SPACESHIP) continue;
            var p = port.position();
            var a = port.axis();
            if (!Double.isFinite(a.x()) || !Double.isFinite(a.y()) || !Double.isFinite(a.z())) {
                continue;
            }
            SCRATCH_BACK.set((float)-a.x(), (float)-a.y(), (float)-a.z());
            if (SCRATCH_BACK.lengthSquared() < 1.0E-12f) {
                continue;
            }
            SCRATCH_BACK.normalize();
            if (Math.abs(SCRATCH_BACK.y) > .999f) {
                SCRATCH_UP.set(0,0,1);
            } else {
                SCRATCH_UP.set(0,1,0);
            }
            stack.pushPose();
            try {
                stack.translate(p.x(),p.y(),p.z());
                stack.mulPose(SCRATCH_ROTATION.lookAlong(SCRATCH_BACK, SCRATCH_UP).conjugate());
                stack.scale(port.rx(), port.ry(), Math.max(port.rx(),port.ry()));
                float phase = state.time * (boost ? 2.5f : 1.25f) + i * .381966f;
                collector.submitCustomGeometry(stack,Layer.PLUME,(pose,out) ->
                        draw(pose,out,port.colorRgb(),power,phase,throttle,boost));
            } finally {
                stack.popPose();
            }
        }
    }

    static void draw(PoseStack.Pose pose, VertexConsumer out, int rgb, float power,
                     float phase, float throttle, boolean boost) {
        // Numeric telemetry can briefly contain NaN while a pack or telemetry frame is rebuilt.
        // Sanitize here as well so no NaN ever reaches a vertex.
        power = Float.isFinite(power) ? Math.clamp(power, 0f, 1f) : 0f;
        throttle = Float.isFinite(throttle) ? Math.clamp(throttle, 0f, 1f) : 0f;
        phase = Float.isFinite(phase) ? phase : 0f;
        // Concentric tapered shells and a luminous aperture visible directly from behind.
        int core = 0x808080 | ((rgb & 0xfefefe) >>> 1);
        float length = 5*throttle;
        float width = .5f + .5f*throttle;
        float glow = power * (boost ? 248 : 145 + 85*throttle);
        float angle = phase * (float)Math.PI;
        float cos = (float)Math.cos(angle), sin = (float)Math.sin(angle);
        for (int i=0; i<SIDES; i++) {
            int j = (i+1)%SIDES;
            float sweep = Math.max(0,X[i]*cos+Y[i]*sin);
            int rim = (int)(power*(135+120*sweep*sweep));
            band(pose,out,i,j,1.25f,0,rgb,0,1,0,rgb,rim);
            band(pose,out,i,j,1,0,sweep>.75f?core:rgb,rim,0,0,core,(int)(105*power));
            if (throttle <= 0) continue;
            band(pose,out,i,j,width,0,rgb,(int)(145*power),.12f*width,length,rgb,0);
            band(pose,out,i,j,.62f*width,0,core,(int)(220*power),.04f*width,.62f*length,rgb,0);
            // Two traveling highlights, with a soft leading edge and a long trailing fade.
            for (int k=0;k<2;k++) {
                float cycle = phase + k*.5f + .045f*Y[i];
                float t = cycle - (float)Math.floor(cycle);
                float z = .22f + .66f*t;
                int peak = (int)(glow * 4*t*(1-t));
                float radius = 1.055f - .88f*z;
                band(pose,out,i,j,(radius+.1936f)*width,(z-.22f)*length,rgb,0,radius*width,z*length,core,peak);
                band(pose,out,i,j,radius*width,z*length,core,peak,(radius-.1056f)*width,(z+.12f)*length,rgb,0);
            }
        }
    }

    private static void band(PoseStack.Pose pose, VertexConsumer out, int i, int j,
                             float r, float z, int rgb, int alpha, float endR, float endZ, int tint, int fade) {
        vertex(pose,out,i,r,z,rgb,alpha);
        vertex(pose,out,j,r,z,rgb,alpha);
        vertex(pose,out,j,endR,endZ,tint,fade);
        vertex(pose,out,i,endR,endZ,tint,fade);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, int i, float r, float z, int rgb, int alpha) {
        out.addVertex(pose,X[i]*r,Y[i]*r,z).setColor(rgb>>16,(rgb>>8)&255,rgb&255,alpha)
                .setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose,0f,0f,1f);
    }

    private static synchronized void logFailure(Throwable exception) {
        long now = System.nanoTime();
        if (lastErrorNanos == 0L || now - lastErrorNanos >= ERROR_LOG_INTERVAL_NANOS) {
            lastErrorNanos = now;
            LOGGER.warn("event=ship_plume.render_error error={} action=skip_plume",
                    exception.toString());
        }
    }
}
