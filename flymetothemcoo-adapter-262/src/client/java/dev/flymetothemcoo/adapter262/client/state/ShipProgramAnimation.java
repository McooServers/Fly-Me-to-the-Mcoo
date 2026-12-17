package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.api.ShipProgram;

/** One visual track per proxy. Retarget from the displayed value even on early packets. */
final class ShipProgramAnimation {
    private static final int SAMPLE_TICKS = 2;
    private ShipProgram target = ShipProgram.IDLE;
    private double start;
    private float from;

    void accept(ShipProgram next, double now) {
        boolean same = next.isTakingOff() && target.isTakingOff() || next.isLanding() && target.isLanding();
        from = same && now-start <= 10 ? sample(now) : 0f;
        target = next;
        start = now;
    }

    float sample(double now) {
        float t = (float)Math.clamp((now-start)/SAMPLE_TICKS,0,1);
        return from + t*(target.progress()-from);
    }
}
