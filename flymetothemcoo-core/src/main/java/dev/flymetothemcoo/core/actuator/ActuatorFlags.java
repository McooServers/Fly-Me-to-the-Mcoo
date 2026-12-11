package dev.flymetothemcoo.core.actuator;

/**
 * Pure-Java bit layout for per-instance actuator state (pack-persisted, server-authoritative).
 *
 * <pre>
 * bit 0..3 = door 0..3 open
 * bit 4    = all lights on
 * bit 5    = landing gear deployed
 * </pre>
 */
public final class ActuatorFlags {
    public static final int DOOR_COUNT = 4;
    public static final int DOOR_MASK = 0x0F;
    public static final int LIGHTS_BIT = 1 << 4;
    public static final int GEAR_BIT = 1 << 5;
    public static final int KNOWN_MASK = DOOR_MASK | LIGHTS_BIT | GEAR_BIT;
    public static final int DEFAULT_FLAGS = 0;

    private ActuatorFlags() {
    }

    public static int doorBit(int index) {
        if (index < 0 || index >= DOOR_COUNT) {
            throw new IllegalArgumentException("Door index out of range: " + index);
        }
        return 1 << index;
    }

    public static boolean isDoorOpen(int flags, int index) {
        if (index < 0 || index >= DOOR_COUNT) {
            return false;
        }
        return (flags & doorBit(index)) != 0;
    }

    public static int setDoorOpen(int flags, int index, boolean open) {
        int bit = doorBit(index);
        return open ? (flags | bit) : (flags & ~bit);
    }

    public static int closeAllDoors(int flags) {
        return flags & ~DOOR_MASK;
    }

    public static boolean allDoorsClosed(int flags) {
        return (flags & DOOR_MASK) == 0;
    }

    public static boolean lightsOn(int flags) {
        return (flags & LIGHTS_BIT) != 0;
    }

    public static int setLightsOn(int flags, boolean on) {
        return on ? (flags | LIGHTS_BIT) : (flags & ~LIGHTS_BIT);
    }

    public static boolean gearDeployed(int flags) {
        return (flags & GEAR_BIT) != 0;
    }

    public static int setGearDeployed(int flags, boolean deployed) {
        return deployed ? (flags | GEAR_BIT) : (flags & ~GEAR_BIT);
    }

    /** Initial flags derived from a pack definition: doors closed, lights per defaultOn, gear per deployedByDefault. */
    public static int defaultFlags(ActuatorConfig config) {
        ActuatorConfig normalized = config == null ? ActuatorConfig.NONE : config;
        int flags = 0;
        if (normalized.lights().enabled() && normalized.lights().defaultOn()) {
            flags = setLightsOn(flags, true);
        }
        if (normalized.landingGear().enabled() && normalized.landingGear().deployedByDefault()) {
            flags = setGearDeployed(flags, true);
        }
        return sanitize(flags, normalized);
    }

    /** Clears unknown bits and bits for features that the current pack does not expose. */
    public static int sanitize(int flags, ActuatorConfig config) {
        ActuatorConfig normalized = config == null ? ActuatorConfig.NONE : config;
        int result = flags & KNOWN_MASK;
        int doorMask = 0;
        for (int i = 0; i < Math.min(normalized.doorCount(), DOOR_COUNT); i++) {
            doorMask |= doorBit(i);
        }
        result &= ~DOOR_MASK | doorMask;
        if (!normalized.lights().enabled()) {
            result &= ~LIGHTS_BIT;
        }
        if (!normalized.landingGear().enabled()) {
            result &= ~GEAR_BIT;
        }
        return result;
    }
}