package dev.flymetothemcoo.core.pack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure-Java path, archive limit, namespace, PNG dimension, and SHA-256 verification helpers for
 * vehicle packs ({@code VEHICLE_PACK_SPEC.md} §2.4, §3, §5.1, §5.2).
 */
public final class PackSecurity {
    public static final long MAX_ZIP_BYTES = 16L * 1024L * 1024L;
    public static final long MAX_UNCOMPRESSED_TOTAL_BYTES = 32L * 1024L * 1024L;
    public static final int MAX_ENTRY_BYTES = 8 * 1024 * 1024;
    public static final long MAX_MANIFEST_BYTES = 64L * 1024L;
    public static final long MAX_VEHICLE_BYTES = 512L * 1024L;
    public static final long MAX_LANG_BYTES = 64L * 1024L;
    public static final long MAX_BBMODEL_BYTES = 4L * 1024L * 1024L;
    public static final int MAX_ENTRIES = 128;
    public static final int MAX_PATH_DEPTH = 6;
    public static final int MAX_TEXTURE_DIMENSION = 2048;
    public static final int MAX_MANIFEST_JSON_DEPTH = 8;
    public static final int MAX_VEHICLE_JSON_DEPTH = 32;
    public static final int MAX_COMPRESSION_RATIO = 200;
    public static final long COMPRESSION_RATIO_TINY_ENTRY_BYTES = 64L * 1024L;
    public static final int MAX_PACK_ID_LENGTH = 64;
    public static final int MAX_DEFINITION_ID_LENGTH = 128;
    public static final int MAX_ASSET_FILE_NAME_LENGTH = 128;
    public static final int MAX_ASSET_PATH_LENGTH = 192;
    public static final long MAX_SOUND_BYTES = 1024L * 1024L;
    public static final long MAX_PACK_SOUNDS_BYTES = 8L * 1024L * 1024L;
    public static final long MAX_LIGHTS_BYTES = 64L * 1024L;
    public static final int MAX_LIGHTS_COUNT = 64;
    public static final int MAX_DOORS = 4;
    public static final int MAX_PROPELLER_BLURS = 8;
    public static final int MAX_TRANSLUCENT_PARTS = 32;
    public static final int MAX_SOUND_ASSETS = 64;
    /** The unlock modal renders every craft material on one row; more than 10 cannot fit. */
    public static final int MAX_CRAFT_MATERIALS = 10;
    /** The maintenance modal renders every repair material on one row; more than 10 cannot fit. */
    public static final int MAX_REPAIR_MATERIALS = 10;
    public static final int MAX_BBMODEL_FACES = 3000;
    public static final int MAX_BBMODEL_ELEMENTS = 512;
    public static final int MAX_BBMODEL_BONES = 256;
    public static final int MAX_BBMODEL_COORDINATE = 4096;

    private static final Pattern PACK_ID_PATTERN = Pattern.compile("^[a-z0-9_.-]+$");
    private static final Pattern DEFINITION_ID_PATTERN =
            Pattern.compile("^[a-z0-9_.-]+:[a-z0-9_./-]+$");
    private static final Pattern ARCHIVE_FILE_PATTERN = Pattern.compile("^[\\p{IsHan}a-z0-9_.-]+\\.zip$");
    private static final Pattern FLAT_FILE_PATTERN = Pattern.compile("^[a-z0-9_.-]+$");
    private static final Pattern ITEM_OR_TAG_PATTERN =
            Pattern.compile("^[a-z0-9_.-]+:[a-z0-9_./-]+$");
    private static final String[] FORBIDDEN_EXECUTABLE_SUFFIXES = {
        ".class", ".jar", ".js", ".mjs", ".cjs", ".sh", ".bat", ".cmd", ".ps1",
        ".exe", ".dll", ".so", ".dylib"
    };
    private static final byte[] PNG_SIGNATURE = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private PackSecurity() {
    }

    /**
     * Validates and normalizes a zip entry path, rejecting traversal, drive prefixes, backslashes,
     * NUL/control bytes, leading slashes, empty/{@code .}/{@code ..} segments, and excessive depth.
     */
    public static String normalizeZipEntryPath(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new IllegalArgumentException("Zip entry path must not be blank");
        }
        if (rawName.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Zip entry contains NUL byte");
        }
        for (int i = 0; i < rawName.length(); i++) {
            char c = rawName.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new IllegalArgumentException("Zip entry contains control character: " + rawName);
            }
        }
        if (rawName.indexOf('\\') >= 0 || rawName.startsWith("/")) {
            throw new IllegalArgumentException("Illegal path separator or absolute path: " + rawName);
        }
        if (rawName.length() >= 2 && Character.isLetter(rawName.charAt(0)) && rawName.charAt(1) == ':') {
            throw new IllegalArgumentException("Windows drive prefix rejected: " + rawName);
        }
        String trimmed = rawName.endsWith("/") ? rawName.substring(0, rawName.length() - 1) : rawName;
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Empty zip entry path: " + rawName);
        }
        String[] parts = trimmed.split("/", -1);
        if (parts.length > MAX_PATH_DEPTH) {
            throw new IllegalArgumentException("Zip entry path exceeds depth " + MAX_PATH_DEPTH + ": " + rawName);
        }
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) {
                throw new IllegalArgumentException("Unsafe zip path segment in " + rawName);
            }
        }
        return String.join("/", parts);
    }

    public static boolean isValidArchiveFileName(String fileName) {
        return fileName != null && ARCHIVE_FILE_PATTERN.matcher(fileName).matches();
    }

    public static void validateArchiveFileName(String fileName) {
        if (!isValidArchiveFileName(fileName)) {
            throw new IllegalArgumentException(
                    "UNSAFE_ARCHIVE: archive filename must match " + ARCHIVE_FILE_PATTERN.pattern() + ": " + fileName);
        }
    }

    public static void validatePackId(String packId, boolean allowPlatformNamespace) {
        if (packId == null || packId.isBlank() || packId.length() > MAX_PACK_ID_LENGTH
                || !PACK_ID_PATTERN.matcher(packId).matches()) {
            throw new IllegalArgumentException("PACK_ID_INVALID: " + packId);
        }
        if ("minecraft".equals(packId)) {
            throw new IllegalArgumentException("PACK_ID_RESERVED: minecraft");
        }
        if ("flymetothemcoo".equals(packId) && !allowPlatformNamespace) {
            throw new IllegalArgumentException("PACK_ID_RESERVED: flymetothemcoo");
        }
    }

    /**
     * Validates {@code <pack_id>:<vehicle_id>} and optional expected namespace matching (§2.4).
     */
    public static void validateDefinitionId(String definitionId, String expectedPackId,
                                            boolean allowPlatformNamespace) {
        if (definitionId == null || definitionId.isBlank()
                || definitionId.length() > MAX_DEFINITION_ID_LENGTH
                || !DEFINITION_ID_PATTERN.matcher(definitionId).matches()) {
            throw new IllegalArgumentException("DEFINITION_ID_INVALID: " + definitionId);
        }
        int colon = definitionId.indexOf(':');
        String packId = definitionId.substring(0, colon);
        String vehicleId = definitionId.substring(colon + 1);
        validatePackId(packId, allowPlatformNamespace);
        if (vehicleId.isEmpty() || vehicleId.startsWith("/") || vehicleId.endsWith("/")
                || vehicleId.contains("..") || vehicleId.contains("//")) {
            throw new IllegalArgumentException("DEFINITION_ID_INVALID: " + definitionId);
        }
        for (String segment : vehicleId.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IllegalArgumentException("DEFINITION_ID_INVALID: " + definitionId);
            }
        }
        if (expectedPackId != null && !expectedPackId.isEmpty() && !expectedPackId.equals(packId)) {
            throw new IllegalArgumentException("DEFINITION_ID_NAMESPACE_MISMATCH: expected "
                    + expectedPackId + " got " + definitionId);
        }
    }

    public static void validateItemOrTagId(String value, boolean requireTag) {
        if (value == null) {
            throw new IllegalArgumentException("ITEM_ID_INVALID: null");
        }
        String id = value;
        if (requireTag != value.startsWith("#")) {
            throw new IllegalArgumentException("ITEM_ID_INVALID: expected "
                    + (requireTag ? "tag" : "item") + " id: " + value);
        }
        if (requireTag) {
            id = value.substring(1);
        }
        if (!ITEM_OR_TAG_PATTERN.matcher(id).matches() || id.contains("..")
                || id.startsWith("/") || id.endsWith("/") || id.contains("//")) {
            throw new IllegalArgumentException("ITEM_ID_INVALID: " + value);
        }
    }

    /**
     * Strict single-segment asset filename check for {@code model.file}, textures, and lang files.
     */
    public static String sanitizeFlatFileName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("ASSET_FILE_INVALID: blank filename");
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.length() > MAX_ASSET_FILE_NAME_LENGTH || lower.contains("/")
                || lower.contains("\\") || lower.contains("..")) {
            throw new IllegalArgumentException("ASSET_FILE_INVALID: " + raw);
        }
        if (!FLAT_FILE_PATTERN.matcher(lower).matches() || ".".equals(lower)) {
            throw new IllegalArgumentException("ASSET_FILE_INVALID: " + raw);
        }
        return lower;
    }

    /**
     * Normalizes and validates a pack-relative asset path (for example a sound or light file)
     * against a required prefix/suffix. Rejects traversal, absolute paths and overlength silently
     * hostile inputs before any file is read.
     */
    public static String normalizePackAssetPath(String raw, String requiredPrefix,
                                                String requiredSuffix) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("ASSET_PATH_INVALID: blank path");
        }
        String normalized = normalizeZipEntryPath(raw.trim()).toLowerCase(Locale.ROOT);
        if (normalized.length() > MAX_ASSET_PATH_LENGTH) {
            throw new IllegalArgumentException("ASSET_PATH_INVALID: path too long");
        }
        String prefix = requiredPrefix == null ? "" : requiredPrefix.toLowerCase(Locale.ROOT);
        String suffix = requiredSuffix == null ? "" : requiredSuffix.toLowerCase(Locale.ROOT);
        if (!normalized.startsWith(prefix) || !normalized.endsWith(suffix)) {
            throw new IllegalArgumentException("ASSET_PATH_INVALID: " + raw
                    + " must start with " + requiredPrefix + " and end with " + requiredSuffix);
        }
        return normalized;
    }

    /**
     * Validates an Ogg Vorbis payload: non-empty, within {@link #MAX_SOUND_BYTES}, and prefixed with
     * the {@code OggS} capture pattern. The decoder itself is never invoked by the platform.
     */
    public static void validateOggHeader(byte[] data) {
        if (data == null || data.length < 4) {
            throw new IllegalArgumentException("SOUND_INVALID: Ogg payload too small");
        }
        if (data.length > MAX_SOUND_BYTES) {
            throw new IllegalArgumentException("SOUND_INVALID: Ogg payload exceeds " + MAX_SOUND_BYTES);
        }
        if (data[0] != 'O' || data[1] != 'g' || data[2] != 'g' || data[3] != 'S') {
            throw new IllegalArgumentException("SOUND_INVALID: missing OggS capture pattern");
        }
    }

    public static boolean isForbiddenExecutableEntry(String normalizedPath) {
        String lower = normalizedPath.toLowerCase(Locale.ROOT);
        for (String segment : lower.split("/", -1)) {
            if ("meta-inf".equals(segment)) {
                return true;
            }
        }
        for (String suffix : FORBIDDEN_EXECUTABLE_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Lightweight JSON nesting-depth guard that ignores braces/brackets inside string literals.
     */
    public static void validateJsonDepth(String json, int maxDepth) {
        if (json == null) {
            throw new IllegalArgumentException("JSON input must not be null");
        }
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                depth++;
                if (depth > maxDepth) {
                    throw new IllegalArgumentException("JSON_DEPTH_EXCEEDED: max " + maxDepth);
                }
            } else if (c == '}' || c == ']') {
                depth--;
            }
        }
    }

    /**
     * Validates PNG signature and IHDR width/height within [1, maxDimension].
     */
    public static void validatePngHeader(byte[] data, int maxDimension) {
        if (data == null || data.length < 24) {
            throw new IllegalArgumentException("PNG payload too small");
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (data[i] != PNG_SIGNATURE[i]) {
                throw new IllegalArgumentException("Invalid PNG signature");
            }
        }
        if (data[12] != 'I' || data[13] != 'H' || data[14] != 'D' || data[15] != 'R') {
            throw new IllegalArgumentException("PNG missing IHDR header chunk");
        }
        int width = readIntBigEndian(data, 16);
        int height = readIntBigEndian(data, 20);
        if (width <= 0 || height <= 0 || width > maxDimension || height > maxDimension) {
            throw new IllegalArgumentException("PNG dimensions out of bounds (" + width + "x" + height
                    + ", max " + maxDimension + ")");
        }
    }

    /**
     * Parses the zip central directory before extraction so symlinks, duplicates, size limits,
     * compression ratio, executable content, and file-type caps are rejected up front (§5.1/§5.2).
     */
    public static ZipArchiveInspection inspectZipArchive(Path zipPath) throws IOException {
        if (Files.isSymbolicLink(zipPath)) {
            throw new IllegalArgumentException("UNSAFE_ARCHIVE: symbolic link archive");
        }
        long size = Files.size(zipPath);
        if (size <= 0L || size > MAX_ZIP_BYTES) {
            throw new IllegalArgumentException("ARCHIVE_TOO_LARGE: " + size + " bytes");
        }
        byte[] bytes = Files.readAllBytes(zipPath);
        int eocd = findEndOfCentralDirectory(bytes);
        if (eocd < 0) {
            throw new IllegalArgumentException("ARCHIVE_INVALID: missing end of central directory");
        }
        int diskNumber = readU16(bytes, eocd + 4);
        int centralDisk = readU16(bytes, eocd + 6);
        int entryCount = readU16(bytes, eocd + 10);
        long centralSize = readU32(bytes, eocd + 12);
        long centralOffset = readU32(bytes, eocd + 16);
        if (diskNumber != 0 || centralDisk != 0 || entryCount == 0xFFFF
                || centralSize == 0xFFFFFFFFL || centralOffset == 0xFFFFFFFFL) {
            throw new IllegalArgumentException("ARCHIVE_INVALID: ZIP64/multi-disk archives are not supported");
        }
        if (entryCount > MAX_ENTRIES) {
            throw new IllegalArgumentException("ARCHIVE_TOO_MANY_ENTRIES: " + entryCount);
        }
        if (centralOffset + centralSize > bytes.length || centralOffset < 0) {
            throw new IllegalArgumentException("ARCHIVE_INVALID: central directory out of bounds");
        }
        List<ZipEntryInfo> entries = new ArrayList<>(entryCount);
        Map<String, String> seenNames = new LinkedHashMap<>();
        long totalUncompressed = 0L;
        int offset = (int) centralOffset;
        for (int i = 0; i < entryCount; i++) {
            if (offset + 46 > bytes.length || readU32(bytes, offset) != 0x02014B50L) {
                throw new IllegalArgumentException("ARCHIVE_INVALID: corrupt central directory");
            }
            int flags = readU16(bytes, offset + 8);
            long compressedSize = readU32(bytes, offset + 20);
            long uncompressedSize = readU32(bytes, offset + 24);
            int nameLength = readU16(bytes, offset + 28);
            int extraLength = readU16(bytes, offset + 30);
            int commentLength = readU16(bytes, offset + 32);
            int externalAttributes = readU32Int(bytes, offset + 38);
            int next = offset + 46 + nameLength + extraLength + commentLength;
            if (next > bytes.length) {
                throw new IllegalArgumentException("ARCHIVE_INVALID: truncated central directory entry");
            }
            String rawName = new String(bytes, offset + 46, nameLength, StandardCharsets.UTF_8);
            String normalized = normalizeZipEntryPath(rawName);
            boolean directory = rawName.endsWith("/");
            int unixMode = (externalAttributes >>> 16) & 0xFFFF;
            boolean symlink = (unixMode & 0xF000) == 0xA000;
            if (symlink) {
                throw new IllegalArgumentException("UNSAFE_ARCHIVE: symbolic link entry " + normalized);
            }
            if ((flags & 0x0001) != 0) {
                throw new IllegalArgumentException("UNSAFE_ARCHIVE: encrypted entry " + normalized);
            }
            if (isForbiddenExecutableEntry(normalized)) {
                throw new IllegalArgumentException("EXECUTABLE_CONTENT_FORBIDDEN: " + normalized);
            }
            String duplicateKey = normalized.toLowerCase(Locale.ROOT);
            String previous = seenNames.put(duplicateKey, normalized);
            if (previous != null) {
                throw new IllegalArgumentException("DUPLICATE_ENTRY: " + normalized);
            }
            if (!directory) {
                validateEntrySizeCaps(normalized, uncompressedSize);
                totalUncompressed += uncompressedSize;
                if (totalUncompressed > MAX_UNCOMPRESSED_TOTAL_BYTES) {
                    throw new IllegalArgumentException("ARCHIVE_UNCOMPRESSED_TOO_LARGE: " + totalUncompressed);
                }
                if (uncompressedSize > COMPRESSION_RATIO_TINY_ENTRY_BYTES) {
                    if (compressedSize <= 0L
                            || uncompressedSize / compressedSize > MAX_COMPRESSION_RATIO) {
                        throw new IllegalArgumentException("COMPRESSION_RATIO_EXCEEDED: " + normalized);
                    }
                }
            }
            entries.add(new ZipEntryInfo(normalized, uncompressedSize, compressedSize, directory, false));
            offset = next;
        }
        return new ZipArchiveInspection(Collections.unmodifiableList(entries), totalUncompressed);
    }

    private static void validateEntrySizeCaps(String normalized, long uncompressedSize) {
        if (uncompressedSize > MAX_ENTRY_BYTES) {
            throw new IllegalArgumentException("ZIP_ENTRY_TOO_LARGE: " + normalized);
        }
        String lower = normalized.toLowerCase(Locale.ROOT);
        String leaf = lower.contains("/") ? lower.substring(lower.lastIndexOf('/') + 1) : lower;
        long cap = MAX_ENTRY_BYTES;
        if ("manifest.json".equals(lower) || "manifest.jsonc".equals(lower)) {
            cap = MAX_MANIFEST_BYTES;
        } else if ("vehicle.json".equals(lower) || "vehicle.jsonc".equals(lower)) {
            cap = MAX_VEHICLE_BYTES;
        } else if (lower.startsWith("lang/") && leaf.endsWith(".json")) {
            cap = MAX_LANG_BYTES;
        } else if (lower.startsWith("lights/") && leaf.endsWith(".json")) {
            cap = MAX_LIGHTS_BYTES;
        } else if (leaf.endsWith(".ogg")) {
            cap = MAX_SOUND_BYTES;
        } else if (leaf.endsWith(".bbmodel")) {
            cap = MAX_BBMODEL_BYTES;
        }
        if (uncompressedSize > cap) {
            throw new IllegalArgumentException("PACK_FILE_TOO_LARGE: " + normalized);
        }
    }

    private static int findEndOfCentralDirectory(byte[] bytes) {
        int minimum = Math.max(0, bytes.length - 22 - 0xFFFF);
        for (int i = bytes.length - 22; i >= minimum; i--) {
            if (readU32(bytes, i) == 0x06054B50L) {
                int commentLength = readU16(bytes, i + 20);
                if (i + 22 + commentLength == bytes.length) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static int readU16(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | ((bytes[offset + 1] & 0xFF) << 8);
    }

    private static long readU32(byte[] bytes, int offset) {
        if (offset < 0 || offset + 4 > bytes.length) {
            return -1L;
        }
        return ((long) (bytes[offset] & 0xFF))
                | ((long) (bytes[offset + 1] & 0xFF) << 8)
                | ((long) (bytes[offset + 2] & 0xFF) << 16)
                | ((long) (bytes[offset + 3] & 0xFF) << 24);
    }

    private static int readU32Int(byte[] bytes, int offset) {
        return (int) readU32(bytes, offset);
    }

    private static int readIntBigEndian(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24)
                | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFF);
    }

    public static String sha256Hex(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("Cannot hash null byte array");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] raw = digest.digest(data);
            return toHex(raw);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }

    public static String sha256Hex(String text) {
        return sha256Hex(text.getBytes(StandardCharsets.UTF_8));
    }

    public static boolean isValidSha256(String hash) {
        if (hash == null || hash.length() != 64) {
            return false;
        }
        for (int i = 0; i < 64; i++) {
            char c = hash.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    /**
     * Extracts and validates a safe lowercase leaf filename suitable for Identifier paths and cache
     * keys. Use {@link #sanitizeFlatFileName(String)} when sub-directory traversal must be rejected.
     */
    public static String sanitizeFileName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Asset filename must not be blank");
        }
        String normalized = raw.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String leaf = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        String lower = leaf.toLowerCase(Locale.ROOT);
        if (lower.isEmpty() || ".".equals(lower) || "..".equals(lower) || lower.contains("..")) {
            throw new IllegalArgumentException("Unsafe asset filename: " + raw);
        }
        if (lower.length() > MAX_ASSET_FILE_NAME_LENGTH) {
            throw new IllegalArgumentException("Asset filename too long: " + raw);
        }
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-';
            if (!ok) {
                throw new IllegalArgumentException("Illegal character in asset filename: " + raw);
            }
        }
        return lower;
    }

    private static String toHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            builder.append(Character.forDigit((b >> 4) & 0xF, 16));
            builder.append(Character.forDigit(b & 0xF, 16));
        }
        return builder.toString();
    }

    public record ZipEntryInfo(
            String name,
            long uncompressedSize,
            long compressedSize,
            boolean directory,
            boolean symlink) {
    }

    public record ZipArchiveInspection(List<ZipEntryInfo> entries, long totalUncompressedBytes) {
        public ZipArchiveInspection {
            entries = entries == null ? List.of() : List.copyOf(entries);
        }
    }
}
