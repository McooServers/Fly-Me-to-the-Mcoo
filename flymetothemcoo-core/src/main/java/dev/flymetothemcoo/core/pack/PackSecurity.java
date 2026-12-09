package dev.flymetothemcoo.core.pack;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * Pure-Java path, archive limit, PNG dimension, and SHA-256 verification helpers for vehicle packs.
 */
public final class PackSecurity {
    public static final long MAX_ZIP_BYTES = 16L * 1024L * 1024L;
    public static final long MAX_UNCOMPRESSED_TOTAL_BYTES = 32L * 1024L * 1024L;
    public static final int MAX_ENTRY_BYTES = 8 * 1024 * 1024;
    public static final int MAX_ENTRIES = 64;
    public static final int MAX_PATH_DEPTH = 6;
    public static final int MAX_TEXTURE_DIMENSION = 2048;

    private static final byte[] PNG_SIGNATURE = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private PackSecurity() {
    }

    /**
     * Validates and normalizes a zip entry path, rejecting traversal, drive prefixes, backslashes,
     * NUL bytes, leading slashes, and excessive nesting depth.
     */
    public static String normalizeZipEntryPath(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new IllegalArgumentException("Zip entry path must not be blank");
        }
        if (rawName.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Zip entry contains NUL byte");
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
     * Extracts and validates a safe single-segment lowercase filename suitable for Identifier paths
     * and local cache keys.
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
}
