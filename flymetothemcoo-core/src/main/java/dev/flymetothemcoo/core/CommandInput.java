package dev.flymetothemcoo.core;

/**
 * Minecraft-free helpers for normalizing Brigadier command argument text.
 *
 * <p>Brigadier's quoted-string argument rejects unquoted {@code :} and other special
 * characters. Administration commands therefore accept trailing IDs as greedy strings and
 * strip one pair of surrounding quotes here, so {@code example:biplane} and
 * {@code "example:biplane"} are equivalent.</p>
 */
public final class CommandInput {
    private CommandInput() {
    }

    /**
     * Trims the raw argument and strips one pair of matching surrounding quotes.
     *
     * @param raw raw argument text as delivered by Brigadier; may be {@code null}
     * @return trimmed, unquoted text; never {@code null}
     */
    public static String unwrapQuotes(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.length() >= 2) {
            char quote = value.charAt(0);
            if ((quote == '"' || quote == '\'') && value.charAt(value.length() - 1) == quote) {
                value = value.substring(1, value.length() - 1).trim();
            }
        }
        return value;
    }

    /**
     * Normalizes a definition id, adding the default namespace when none is present.
     *
     * @param raw argument text with or without surrounding quotes
     * @param defaultNamespace namespace used for unqualified ids
     * @return normalized {@code namespace:path} definition id
     */
    public static String resolveDefinitionId(String raw, String defaultNamespace) {
        String value = unwrapQuotes(raw);
        return value.contains(":") ? value : defaultNamespace + ":" + value;
    }
}