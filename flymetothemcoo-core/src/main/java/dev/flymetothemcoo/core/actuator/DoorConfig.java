package dev.flymetothemcoo.core.actuator;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Data-driven door definition. Every field is supplied by the vehicle pack; the platform never
 * special-cases a pack or vehicle id.
 */
public record DoorConfig(
        String id,
        String variable,
        int moveTicks,
        float reach,
        DoorHitbox closedHitbox,
        DoorHitbox openHitbox,
        boolean autoCloseOnMount,
        boolean autoCloseOnEngineStart,
        String openSound,
        String closeSound) {

    public static final int DEFAULT_MOVE_TICKS = 10;
    public static final int MIN_MOVE_TICKS = 1;
    public static final int MAX_MOVE_TICKS = 200;
    public static final float DEFAULT_REACH = 3.0f;
    public static final float MIN_REACH = 1.0f;
    public static final float MAX_REACH = 8.0f;
    public static final int MAX_ID_LENGTH = 64;
    public static final int MAX_SOUND_KEY_LENGTH = 128;

    private static final Pattern IDENTIFIER = Pattern.compile("^[a-z0-9_.-]+$");

    public DoorConfig {
        id = normalizeId(id, "DOOR_INVALID: id");
        variable = variable == null || variable.isBlank()
                ? id : normalizeId(variable, "DOOR_INVALID: variable");
        if (moveTicks == 0) {
            moveTicks = DEFAULT_MOVE_TICKS;
        }
        if (moveTicks < MIN_MOVE_TICKS || moveTicks > MAX_MOVE_TICKS) {
            throw new IllegalArgumentException("DOOR_INVALID: move_ticks must be within "
                    + MIN_MOVE_TICKS + ".." + MAX_MOVE_TICKS);
        }
        if (!Float.isFinite(reach) || reach == 0f) {
            reach = DEFAULT_REACH;
        }
        if (reach < MIN_REACH || reach > MAX_REACH) {
            throw new IllegalArgumentException("DOOR_INVALID: reach must be within "
                    + MIN_REACH + ".." + MAX_REACH);
        }
        closedHitbox = closedHitbox == null ? DoorHitbox.DEFAULT : closedHitbox;
        openHitbox = openHitbox == null ? closedHitbox : openHitbox;
        openSound = normalizeSoundKey(openSound);
        closeSound = normalizeSoundKey(closeSound);
    }

    private static String normalizeId(String raw, String what) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(what + " must not be blank");
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.length() > MAX_ID_LENGTH || !IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException(what + " must match ^[a-z0-9_.-]+$: " + raw);
        }
        return value;
    }

    private static String normalizeSoundKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = raw.trim();
        if (value.length() > MAX_SOUND_KEY_LENGTH) {
            throw new IllegalArgumentException("DOOR_INVALID: sound key too long");
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new IllegalArgumentException("DOOR_INVALID: sound key contains control characters");
            }
        }
        return value;
    }
}