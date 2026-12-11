package dev.flymetothemcoo.core;

/**
 * Stable, platform-independent identifiers shared by the server, client, and adapter modules.
 */
public final class FlyMeToTheMcoo {
    public static final String MOD_ID = "flymetothemcoo";
    public static final String SUPPORTED_MINECRAFT_VERSION = "26.2";

    /** Network protocol version. v4 uses versioned identifiers {@code flymetothemcoo:v4/*}. */
    public static final String PROTOCOL_VERSION = "4";

    /** Frozen vehicle pack archive layout version ({@code manifest.pack_format}). */
    public static final int PACK_FORMAT_VERSION = 1;

    /** Current vehicle definition schema version ({@code vehicle.jsonc schema_version}). */
    public static final int SCHEMA_VERSION = 4;

    /** First schema generation whose structural rules (actuators, repair, fuel) are mandatory. */
    public static final int MODERN_SCHEMA_VERSION = 3;

    /** Backwards-compatible PoC schema constant; new code must use {@link #SCHEMA_VERSION}. */
    public static final int DEFINITION_SCHEMA_VERSION = 2;

    /** Lowest Blockbench model {@code meta.format_version} accepted by the platform. */
    public static final String MIN_MODEL_FORMAT = "4.0";

    /** Highest Blockbench model {@code meta.format_version} accepted by the platform. */
    public static final String MAX_MODEL_FORMAT = "4.10";

    /** Legacy PoC model-format constant kept for compatibility; V5 is a string range now. */
    public static final int MODEL_FORMAT_VERSION = 1;

    private FlyMeToTheMcoo() {
    }
}