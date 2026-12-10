package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.pack.PackLang;
import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side translation overlay for third-party pack {@code lang/*.json} assets. Display keys
 * resolved here never touch the vanilla language registry; unrelated keys fall back to the raw
 * string so ordinary display names are shown unchanged.
 */
public final class ClientPackLangOverlay {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/packlang");
    private static final Map<String, Map<String, String>> BY_FILE = new ConcurrentHashMap<>();
    private static volatile Map<String, Map<String, String>> byLocale = Map.of();
    private static volatile int generation;
    private static final Set<String> LOGGED_KEYS = ConcurrentHashMap.newKeySet();

    private ClientPackLangOverlay() {
    }

    static boolean accept(String fileName, byte[] data) {
        if (fileName == null || fileName.isBlank() || data == null) {
            return false;
        }
        try {
            Map<String, String> parsed = PackLang.parse(data, PackSecurity.MAX_VEHICLE_JSON_DEPTH);
            BY_FILE.put(fileName, parsed);
            rebuild();
            return true;
        } catch (RuntimeException exception) {
            LOGGER.warn("Rejected pack lang overlay {}: {}", fileName, exception.getMessage());
            return false;
        }
    }

    /** Drops lang files no longer referenced by the active manifest (D13). */
    static void retain(Set<String> activeFiles) {
        Set<String> keep = activeFiles == null ? Set.of() : activeFiles;
        List<String> removed = new ArrayList<>();
        for (String fileName : BY_FILE.keySet()) {
            if (!keep.contains(fileName)) {
                removed.add(fileName);
            }
        }
        for (String fileName : removed) {
            BY_FILE.remove(fileName);
        }
        if (!removed.isEmpty()) {
            rebuild();
            LOGGER.info("[packlang] pruned files={}", removed.size());
        }
    }

    static void clear() {
        BY_FILE.clear();
        byLocale = Map.of();
        generation++;
    }

    public static int generation() {
        return generation;
    }

    /**
     * Resolves a translation key (for example {@code flymetothemcoo.vehicle.sky_hopper.name}) using
     * the current game locale with an {@code en_us} fallback. Plain display names pass through.
     */
    public static String resolve(String textOrKey) {
        if (textOrKey == null || textOrKey.isBlank() || !looksLikeTranslationKey(textOrKey)) {
            return textOrKey;
        }
        Minecraft client = Minecraft.getInstance();
        String locale = client == null || client.getLanguageManager() == null
                ? "en_us" : client.getLanguageManager().getSelected();
        String resolved = PackLang.resolve(byLocale, locale, textOrKey);
        if (resolved != null && !resolved.equals(textOrKey) && DevHooks.enabled()
                && LOGGED_KEYS.add(textOrKey)) {
            LOGGER.info("[packlang] resolved key={} locale={} -> {}", textOrKey, locale, resolved);
        }
        return resolved == null ? textOrKey : resolved;
    }

    private static boolean looksLikeTranslationKey(String value) {
        if (!value.contains(".") || value.length() > PackLang.MAX_KEY_LENGTH) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static void rebuild() {
        Map<String, Map<String, String>> merged = new TreeMap<>();
        for (Map.Entry<String, Map<String, String>> entry : BY_FILE.entrySet()) {
            String fileName = entry.getKey();
            if (!fileName.endsWith(".json")) {
                continue;
            }
            String locale = fileName.substring(0, fileName.length() - ".json".length())
                    .toLowerCase(Locale.ROOT);
            Map<String, String> target = merged.computeIfAbsent(locale, key -> new LinkedHashMap<>());
            target.putAll(entry.getValue());
        }
        Map<String, Map<String, String>> immutable = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, String>> entry : merged.entrySet()) {
            immutable.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        byLocale = Map.copyOf(immutable);
        generation++;
    }
}