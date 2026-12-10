package dev.flymetothemcoo.core.pack;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Strict, dependency-free parser for vehicle pack {@code lang/<locale>.json} overlays. The adapter
 * turns the returned flat key map into a client translation overlay so third-party pack display
 * keys resolve without polluting the vanilla language registry.
 */
public final class PackLang {
    public static final int MAX_ENTRIES = 4096;
    public static final int MAX_KEY_LENGTH = 256;
    public static final int MAX_VALUE_LENGTH = 2048;

    private PackLang() {
    }

    public static Map<String, String> parse(byte[] json, int maxDepth) {
        if (json == null || json.length == 0) {
            throw new IllegalArgumentException("LANG_INVALID: empty file");
        }
        String text = new String(json, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        Object parsed = StrictJson.parse(text, maxDepth);
        Map<String, Object> object = StrictJson.requireObject(parsed, "lang");
        if (object.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("LANG_INVALID: too many entries (" + object.size() + ")");
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : object.entrySet()) {
            String key = entry.getKey();
            if (key.isBlank() || key.length() > MAX_KEY_LENGTH) {
                throw new IllegalArgumentException("LANG_INVALID: illegal key");
            }
            if (!(entry.getValue() instanceof String value)) {
                throw new IllegalArgumentException("LANG_INVALID: non-string value for " + key);
            }
            if (value.length() > MAX_VALUE_LENGTH) {
                throw new IllegalArgumentException("LANG_INVALID: value too long for " + key);
            }
            result.put(key, value);
        }
        return Map.copyOf(result);
    }

    /**
     * Picks a locale map by game locale (for example {@code zh_cn}) with an {@code en_us} fallback.
     */
    public static String resolve(Map<String, Map<String, String>> byLocale, String locale, String key) {
        if (key == null || key.isBlank() || byLocale == null) {
            return null;
        }
        String normalized = locale == null ? "" : locale.trim().toLowerCase(java.util.Locale.ROOT);
        String value = lookup(byLocale.get(normalized), key);
        if (value != null) {
            return value;
        }
        int underscore = normalized.indexOf('_');
        if (underscore > 0) {
            value = lookup(byLocale.get(normalized.substring(0, underscore)), key);
            if (value != null) {
                return value;
            }
        }
        value = lookup(byLocale.get("en_us"), key);
        if (value != null) {
            return value;
        }
        for (Map<String, String> entries : byLocale.values()) {
            value = lookup(entries, key);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static String lookup(Map<String, String> entries, String key) {
        return entries == null ? null : entries.get(key);
    }
}