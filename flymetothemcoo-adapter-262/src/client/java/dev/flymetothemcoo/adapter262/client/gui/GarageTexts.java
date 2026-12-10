package dev.flymetothemcoo.adapter262.client.gui;

import net.minecraft.network.chat.Component;

/** Localised strings with a Chinese fallback when the key is missing from the language file. */
final class GarageTexts {
    private GarageTexts() {
    }

    static String tr(String key, String fallback) {
        String value = Component.translatable(key).getString();
        return value == null || value.isBlank() || value.equals(key) ? fallback : value;
    }

    /** Formatted variant: {@code %s} placeholders are replaced by the language entry or fallback. */
    static String tr(String key, String fallback, Object... args) {
        String value = Component.translatable(key, args).getString();
        if (value == null || value.isBlank() || value.equals(key)) {
            try {
                return String.format(java.util.Locale.ROOT, fallback, args);
            } catch (RuntimeException exception) {
                return fallback;
            }
        }
        return value;
    }
}