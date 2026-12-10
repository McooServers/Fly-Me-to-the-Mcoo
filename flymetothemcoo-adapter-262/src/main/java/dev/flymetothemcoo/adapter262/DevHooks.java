package dev.flymetothemcoo.adapter262;

/**
 * Central gate for development-only probes, auto-pilots, demo screens and debug commands.
 *
 * <p>Every dev hook requires the explicit JVM flag {@code -Dflymetothemcoo.devHooks=true} on top
 * of its own {@code flymetothemcoo.*} property. Production launches therefore cannot enable a
 * test hook by accident, even if a stale per-hook property is present.</p>
 */
public final class DevHooks {
    /** JVM property that must be true before any dev-only hook is honoured. */
    public static final String GATE_PROPERTY = "flymetothemcoo.devHooks";

    private DevHooks() {
    }

    /** @return true only when the global development-hook gate is explicitly enabled. */
    public static boolean enabled() {
        return Boolean.getBoolean(GATE_PROPERTY);
    }

    /**
     * Reads a boolean hook property, but only while the global gate is enabled.
     *
     * @param property the per-hook JVM property name
     * @return true only when the gate and the per-hook property are both true
     */
    public static boolean flag(String property) {
        return enabled() && Boolean.getBoolean(property);
    }

    /**
     * Reads an integer hook property, but only while the global gate is enabled.
     *
     * @param property the per-hook JVM property name
     * @param fallback value returned when the gate is disabled or the value is absent/invalid
     * @return parsed integer or {@code fallback}
     */
    public static int intValue(String property, int fallback) {
        if (!enabled()) {
            return fallback;
        }
        String raw = System.getProperty(property);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}