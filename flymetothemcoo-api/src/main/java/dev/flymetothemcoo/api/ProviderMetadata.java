package dev.flymetothemcoo.api;

/**
 * Optional, immutable diagnostics metadata supplied when a flight-simulation provider registers.
 *
 * <p>The platform uses this only for structured diagnostics (for example the rate-limited error
 * log emitted when a provider throws). It never influences control authority, does not have to
 * match a Fabric mod id, and may be omitted entirely. All components are normalized: {@code null}
 * becomes the empty string, surrounding whitespace is removed and each component is capped at
 * {@value #MAX_TEXT_LENGTH} characters so a hostile or careless provider cannot flood logs.</p>
 *
 * <p>This class is deliberately a {@code final class} rather than a record so future minor
 * versions may add accessors without breaking binary compatibility.</p>
 */
public final class ProviderMetadata {
    /** Maximum length of each textual component after normalization. */
    public static final int MAX_TEXT_LENGTH = 64;

    private static final ProviderMetadata EMPTY = new ProviderMetadata("", "", "");

    private final String modId;
    private final String name;
    private final String version;

    private ProviderMetadata(String modId, String name, String version) {
        this.modId = normalize(modId);
        this.name = normalize(name);
        this.version = normalize(version);
    }

    /**
     * Creates normalized metadata.
     *
     * @param modId   Fabric mod id of the provider, or {@code null} when it has none
     * @param name    human-readable provider name; may be empty
     * @param version provider version; may be empty
     * @return immutable metadata, never {@code null}
     */
    public static ProviderMetadata of(String modId, String name, String version) {
        if (modId == null && name == null && version == null) {
            return EMPTY;
        }
        return new ProviderMetadata(modId, name, version);
    }

    /** {@return shared metadata with every component empty} */
    public static ProviderMetadata empty() {
        return EMPTY;
    }

    /** {@return normalized mod id, or {@code ""} when unavailable} */
    public String modId() {
        return modId;
    }

    /** {@return normalized display name, or {@code ""} when unavailable} */
    public String name() {
        return name;
    }

    /** {@return normalized version string, or {@code ""} when unavailable} */
    public String version() {
        return version;
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= MAX_TEXT_LENGTH
                ? trimmed : trimmed.substring(0, MAX_TEXT_LENGTH);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ProviderMetadata that)) {
            return false;
        }
        return modId.equals(that.modId) && name.equals(that.name) && version.equals(that.version);
    }

    @Override
    public int hashCode() {
        int result = modId.hashCode();
        result = 31 * result + name.hashCode();
        result = 31 * result + version.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "ProviderMetadata{modId='" + modId + "', name='" + name
                + "', version='" + version + "'}";
    }
}
