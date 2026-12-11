package dev.flymetothemcoo.core.actuator;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Data-driven retractable landing gear declaration. Gear state is purely visual; the server still
 * owns the deployed/retracted flag and persists it per instance.
 */
public record LandingGearConfig(
        boolean enabled,
        boolean deployedByDefault,
        String gearVariable,
        String hatchVariable,
        int moveTicks) {

    public static final String DEFAULT_GEAR_VARIABLE = "landing_gear";
    public static final String DEFAULT_HATCH_VARIABLE = "gear_hatch";
    public static final int DEFAULT_MOVE_TICKS = 10;
    public static final int MIN_MOVE_TICKS = 1;
    public static final int MAX_MOVE_TICKS = 200;

    private static final Pattern IDENTIFIER = Pattern.compile("^[a-z0-9_.-]+$");

    public LandingGearConfig {
        gearVariable = normalizeVariable(gearVariable, DEFAULT_GEAR_VARIABLE, "gear_variable");
        hatchVariable = normalizeVariable(hatchVariable, DEFAULT_HATCH_VARIABLE, "hatch_variable");
        if (moveTicks == 0) {
            moveTicks = DEFAULT_MOVE_TICKS;
        }
        if (moveTicks < MIN_MOVE_TICKS || moveTicks > MAX_MOVE_TICKS) {
            throw new IllegalArgumentException("LANDING_GEAR_INVALID: move_ticks must be within "
                    + MIN_MOVE_TICKS + ".." + MAX_MOVE_TICKS);
        }
    }

    public static LandingGearConfig disabled() {
        return new LandingGearConfig(false, true, DEFAULT_GEAR_VARIABLE,
                DEFAULT_HATCH_VARIABLE, DEFAULT_MOVE_TICKS);
    }

    private static String normalizeVariable(String raw, String fallback, String field) {
        String value = raw == null || raw.isBlank() ? fallback : raw.trim().toLowerCase(Locale.ROOT);
        if (value.length() > DoorConfig.MAX_ID_LENGTH || !IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException("LANDING_GEAR_INVALID: " + field
                    + " must match ^[a-z0-9_.-]+$: " + raw);
        }
        return value;
    }
}