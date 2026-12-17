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

/** Local +Z points out of the nozzle. Use the white center of the existing soft wake texture. */
final class ShipPlumeRenderer {
    private static final class Layer {
        static final RenderType PLUME = RenderTypes.beaconBeam(
            Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "textures/effects/wing_wake.png"), true);
    }
    private static final int SIDES = 16;
    private static final float[] X = new float[SIDES], Y = new float[SIDES];
    static {
        for (int i=0; i<SIDES; i++) {
            X[i] = (float)Math.cos(2*Math.PI*i/SIDES);
            Y[i] = (float)Math.sin(2*Math.PI*i/SIDES);
        }
    }

    static void submit(PoseStack stack, SubmitNodeCollector collector, List<ExhaustPort> ports,
                       ProxyModelRenderer.ProxyRenderState<?> state, boolean boost) {
        float power = Math.clamp(state.enginePower, 0f, 1f);
        float speed = (float)Math.min(1, Math.sqrt(state.vx*state.vx + state.vy*state.vy + state.vz*state.vz)/2);
        float extent = power * (.55f + 2.4f*speed + (boost ? 2f : 0f))
                * (1 + .035f*(float)Math.sin(state.time*31));
        for (int i=0; i<ports.size(); i++) {
            var port = ports.get(i);
            if (port.type() != EngineStatus.Type.SPACESHIP) continue;
            var p = port.position();
            var a = port.axis();
            var back = new Vector3f((float)-a.x(), (float)-a.y(), (float)-a.z()).normalize();
            var up = Math.abs(back.y) > .999f ? new Vector3f(0,0,1) : new Vector3f(0,1,0);
            stack.pushPose();
            try {
                stack.translate(p.x(),p.y(),p.z());
                stack.mulPose(new Quaternionf().lookAlong(back,up).conjugate());
                stack.scale(port.rx(), port.ry(), Math.max(port.rx(),port.ry())*extent);
                float phase = state.time * (boost ? 2.5f : 1.25f) + i * .381966f;
                float glow = power * (boost ? 215 : 65 + 85*speed);
                collector.submitCustomGeometry(stack,Layer.PLUME,(pose,out) -> draw(pose,out,port.colorRgb(),power,phase,glow));
            } finally {
                stack.popPose();
            }
        }
    }

    static void draw(PoseStack.Pose pose, VertexConsumer out, int rgb, float power,
                             float phase, float glow) {
        // Concentric tapered shells and a luminous aperture visible directly from behind.
        int core = 0x808080 | ((rgb & 0xfefefe) >>> 1);
        for (int i=0; i<SIDES; i++) {
            int j = (i+1)%SIDES;
            band(pose,out,i,j,1,0,rgb,(int)(160*power),.12f,1,rgb,0);
            band(pose,out,i,j,.62f,0,core,(int)(220*power),.04f,.62f,rgb,0);
            band(pose,out,i,j,1,0,rgb,(int)(160*power),0,.035f,core,(int)(255*power));
            if ((i & 1) == 0) {
                // Stagger thin streaks around the cone. Fade both ends before the phase wraps.
                float cycle = phase + i * .3125f;
                float t = cycle - (float)Math.floor(cycle);
                float z = .22f + .66f*t;
                int peak = (int)(glow * 4*t*(1-t));
                if (peak > 0) {
                    float radius = 1.018f - .88f*z;
                    band(pose,out,i,j,radius+.1936f,z-.22f,rgb,0,radius,z,core,peak);
                    band(pose,out,i,j,radius,z,core,peak,radius-.1056f,z+.12f,rgb,0);
                }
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
}
