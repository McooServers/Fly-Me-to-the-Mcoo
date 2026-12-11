package dev.flymetothemcoo.core.render;

import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pack-declared rendering extensions: which model parts render translucent and how propeller blur
 * bones are bound. Empty lists are the safe default for every legacy pack.
 */
public record RenderConfig(
        List<String> translucentParts,
        List<PropellerBlurConfig> propellerBlurs) {

    public static final RenderConfig DEFAULT = new RenderConfig(List.of(), List.of());

    public RenderConfig {
        Set<String> parts = new LinkedHashSet<>();
        if (translucentParts != null) {
            for (String raw : translucentParts) {
                if (parts.size() >= PackSecurity.MAX_TRANSLUCENT_PARTS) {
                    break;
                }
                String normalized = normalizePart(raw);
                if (normalized != null) {
                    parts.add(normalized);
                }
            }
        }
        translucentParts = List.copyOf(parts);
        List<PropellerBlurConfig> blurs = new ArrayList<>();
        if (propellerBlurs != null) {
            for (PropellerBlurConfig blur : propellerBlurs) {
                if (blurs.size() >= PackSecurity.MAX_PROPELLER_BLURS) {
                    break;
                }
                if (blur != null) {
                    blurs.add(blur);
                }
            }
        }
        propellerBlurs = List.copyOf(blurs);
    }

    public boolean isTranslucentPart(String partName) {
        return partName != null && translucentParts.contains(partName.trim().toLowerCase(java.util.Locale.ROOT));
    }

    private static String normalizePart(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (value.length() > 128 || value.contains("..")) {
            throw new IllegalArgumentException("RENDER_INVALID: translucent part is invalid: " + raw);
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new IllegalArgumentException(
                        "RENDER_INVALID: translucent part contains control characters");
            }
        }
        return value.toLowerCase(java.util.Locale.ROOT);
    }
}