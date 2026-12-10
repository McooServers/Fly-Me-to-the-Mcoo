package dev.flymetothemcoo.core.pack;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.VehicleType;

/**
 * Pure-Java {@code manifest.json(c)} model frozen by {@code VEHICLE_PACK_SPEC.md} §3.
 *
 * <p>{@code packFormat == 0} is the legacy PoC fallback where the root {@code vehicle.jsonc}
 * doubles as the manifest; only archive-level fields available in that mode are validated.
 */
public record PackManifest(
        int packFormat,
        String packId,
        String version,
        String name,
        String author,
        String license,
        VehicleType vehicleType,
        String entry,
        String minecraftVersion,
        String minPlatformVersion,
        String description,
        String homepage,
        String credits) {

    public static final int LEGACY_FORMAT = 0;
    public static final String ENTRY_JSONC = "vehicle.jsonc";
    public static final String ENTRY_JSON = "vehicle.json";

    public PackManifest {
        if (packFormat < 0) {
            throw new IllegalArgumentException("PACK_FORMAT_INVALID: negative pack_format");
        }
        packId = trim(packId);
        version = trim(version);
        name = trim(name);
        author = trim(author);
        license = trim(license);
        entry = trim(entry);
        minecraftVersion = trim(minecraftVersion);
        minPlatformVersion = trim(minPlatformVersion);
        description = trim(description);
        homepage = trim(homepage);
        credits = trim(credits);
        if (!homepage.isEmpty()
                && !homepage.startsWith("http://") && !homepage.startsWith("https://")) {
            throw new IllegalArgumentException("MANIFEST_INVALID: homepage must start with http:// or https://");
        }
        validateNoUnsafeReference(packId, "pack_id");
        validateNoUnsafeReference(version, "version");
        validateNoUnsafeReference(name, "name");
        validateNoUnsafeReference(author, "author");
        validateNoUnsafeReference(license, "license");
        validateNoUnsafeReference(entry, "entry");
        validateNoUnsafeReference(minecraftVersion, "minecraft_version");
        validateNoUnsafeReference(minPlatformVersion, "min_platform_version");
        validateNoUnsafeReference(description, "description");
        validateNoUnsafeReference(homepage, "homepage");
        validateNoUnsafeReference(credits, "credits");
        if (description.length() > 512) {
            throw new IllegalArgumentException("MANIFEST_INVALID: description exceeds 512 characters");
        }
        if (credits.length() > 512) {
            throw new IllegalArgumentException("MANIFEST_INVALID: credits exceeds 512 characters");
        }
        if (homepage.length() > 256) {
            throw new IllegalArgumentException("MANIFEST_INVALID: homepage exceeds 256 characters");
        }
        if (!minecraftVersion.isEmpty() && !FlyMeToTheMcoo.SUPPORTED_MINECRAFT_VERSION.equals(minecraftVersion)) {
            throw new IllegalArgumentException("MC_VERSION_MISMATCH: " + minecraftVersion);
        }
        if (packFormat >= FlyMeToTheMcoo.PACK_FORMAT_VERSION) {
            validateV1Fields(packFormat, packId, version, name, author, license, vehicleType, entry);
        } else if (vehicleType == null && !entry.isEmpty()) {
            throw new IllegalArgumentException("MANIFEST_INVALID: legacy manifest entry without vehicle_type");
        }
    }

    public boolean legacy() {
        return packFormat == LEGACY_FORMAT;
    }

    public String namespace() {
        return packId;
    }

    private static void validateV1Fields(int packFormat, String packId, String version, String name,
                                         String author, String license, VehicleType vehicleType,
                                         String entry) {
        if (packId.isEmpty()) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing pack_id");
        }
        PackSecurity.validatePackId(packId, false);
        if (version.isEmpty() || version.length() > 32) {
            throw new IllegalArgumentException("MANIFEST_INVALID: version is required and <= 32 characters");
        }
        if (name.isEmpty() || name.length() > 64) {
            throw new IllegalArgumentException("MANIFEST_INVALID: name is required and <= 64 characters");
        }
        if (author.isEmpty() || author.length() > 128) {
            throw new IllegalArgumentException("MANIFEST_INVALID: author is required and <= 128 characters");
        }
        if (license.isEmpty() || license.length() > 64) {
            throw new IllegalArgumentException("MANIFEST_INVALID: license is required and <= 64 characters");
        }
        if (vehicleType == null) {
            throw new IllegalArgumentException("MANIFEST_INVALID: vehicle_type is required");
        }
        if (entry.isEmpty()) {
            throw new IllegalArgumentException("MANIFEST_INVALID: entry is required for pack_format=1");
        }
        if (!ENTRY_JSONC.equals(entry) && !ENTRY_JSON.equals(entry)) {
            throw new IllegalArgumentException("MANIFEST_INVALID: entry must be vehicle.jsonc or vehicle.json");
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static void validateNoUnsafeReference(String value, String field) {
        if (value.contains("file://") || value.startsWith("/") || value.contains("\\")) {
            throw new IllegalArgumentException("MANIFEST_INVALID: unsafe reference in " + field);
        }
        for (String segment : value.split("/", -1)) {
            if ("..".equals(segment)) {
                throw new IllegalArgumentException("MANIFEST_INVALID: unsafe reference in " + field);
            }
        }
    }
}