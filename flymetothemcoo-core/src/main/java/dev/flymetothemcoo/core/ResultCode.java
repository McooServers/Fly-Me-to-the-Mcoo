package dev.flymetothemcoo.core;

import java.util.Locale;

/**
 * Structured GUI action result frozen by {@code VEHICLE_PACK_SPEC.md} §6.6.
 *
 * <p>The order is part of the wire contract; new values must be appended and both ends versioned
 * together. Every value maps to an i18n key under {@code flymetothemcoo.result.*}.</p>
 */
public enum ResultCode {
    OK,
    UNKNOWN_DEFINITION,
    UNKNOWN_INSTANCE,
    NOT_OWNER,
    LOCKED,
    INSUFFICIENT_XP,
    MATERIALS_INCOMPLETE,
    MATERIALS_MISSING,
    MAX_OWNED,
    ALREADY_ACTIVE,
    NOT_ACTIVE,
    AIRBORNE,
    NO_SPACE,
    FUEL_FULL,
    FUEL_NOT_ACCEPTED,
    HEALTH_FULL,
    RATE_LIMITED,
    REPLAY_REJECTED,
    PROTOCOL_REJECTED,
    INVALID_REQUEST,
    DIMENSION_NOT_ALLOWED;

    public String messageKey() {
        return "flymetothemcoo.result." + name().toLowerCase(Locale.ROOT);
    }

    public boolean isOk() {
        return this == OK;
    }

    /**
     * Parses a wire name defensively.
     *
     * @param value encoded enum name
     * @return the matching code, or {@link #INVALID_REQUEST} when unknown/blank
     */
    public static ResultCode byName(String value) {
        if (value == null || value.isBlank()) {
            return INVALID_REQUEST;
        }
        try {
            return valueOf(value);
        } catch (IllegalArgumentException ignored) {
            return INVALID_REQUEST;
        }
    }
}