package dev.flymetothemcoo.core.ia;

/**
 * Exponential smoothing float ported from ImmersiveAircraft 26.2 (GPL-3.0).
 */
public final class InterpolatedFloat {
    private float value;
    private float last;
    private float valueSmooth;
    private float lastSmooth;
    private float steps;

    public InterpolatedFloat(float steps) {
        this.steps = 1.0f / Math.max(1.0f, steps);
    }

    public InterpolatedFloat() {
        this(5.0f);
    }

    public void update(float target) {
        last = value;
        value = target;
        lastSmooth = valueSmooth;
        decay(target, steps);
    }

    public void decay(float towards, float decay) {
        valueSmooth = valueSmooth * (1.0f - decay) + towards * decay;
    }

    public void setSteps(float steps) {
        this.steps = 1.0f / Math.max(1.0f, steps);
    }

    public void reset(float initial) {
        this.value = initial;
        this.last = initial;
        this.valueSmooth = initial;
        this.lastSmooth = initial;
    }

    public float get(float tickDelta) {
        return last + tickDelta * (value - last);
    }

    public float getSmooth(float tickDelta) {
        return lastSmooth + tickDelta * (valueSmooth - lastSmooth);
    }

    public float getSmooth() {
        return valueSmooth;
    }

    public float getValue() {
        return value;
    }

    public float getDiff() {
        return value - last;
    }
}
