package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.regex.Pattern;
import org.joml.Vector3f;
import org.mariuszgromada.math.mxparser.Expression;

/**
 * One BlockBench keyframe ported from ImmersiveAircraft 26.2 (GPL-3.0). Numeric literals are cached;
 * expressions tied to animation variables are re-evaluated against the live variable registry.
 */
public final class BBKeyframe {
    private static final Pattern NUMERIC_LITERAL =
            Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    private static final float NOT_CACHED = Float.NaN;

    public final BBAnimator.Channel channel;
    public final float time;
    private final Expression[] expressions;
    private final float[] constants = {NOT_CACHED, NOT_CACHED, NOT_CACHED};

    public BBKeyframe(JsonObject element) {
        this.channel = BBAnimator.Channel.valueOf(
                element.getAsJsonPrimitive("channel").getAsString().toUpperCase(Locale.ROOT));
        this.time = element.getAsJsonPrimitive("time").getAsFloat();
        this.expressions = new Expression[3];
        JsonObject point = element.getAsJsonArray("data_points").get(0).getAsJsonObject();
        this.expressions[0] = expression(point, "x", 0);
        this.expressions[1] = expression(point, "y", 1);
        this.expressions[2] = expression(point, "z", 2);
    }

    private Expression expression(JsonObject point, String axis, int index) {
        String value = point.getAsJsonPrimitive(axis).getAsString();
        Expression expression = new Expression(value.replace("variable.", "variable_"),
                BBAnimationVariables.arguments());
        if (expression.checkSyntax()) {
            if (NUMERIC_LITERAL.matcher(value.trim()).matches()) {
                constants[index] = (float) expression.calculate();
            }
        }
        return expression;
    }

    public Vector3f evaluate() {
        return new Vector3f(calculate(0), calculate(1), calculate(2));
    }

    private float calculate(int index) {
        if (!Float.isNaN(constants[index])) {
            return constants[index];
        }
        Expression expression = expressions[index];
        if (!expression.getSyntaxStatus()) {
            return 0f;
        }
        float value;
        try {
            value = (float) expression.calculate();
        } catch (RuntimeException exception) {
            // A third-party expression may reference unknown variables or unsupported functions;
            // never let a bad pack inject NaN into the transform matrices.
            return 0f;
        }
        return Float.isFinite(value) ? value : 0f;
    }
}