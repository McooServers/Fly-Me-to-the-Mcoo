package dev.flymetothemcoo.api.internal;

import dev.flymetothemcoo.api.GroundControlProvider;
import dev.flymetothemcoo.api.ProviderMetadata;

/**
 * Immutable ground-control registration record exposed to the platform's compatibility bridge.
 *
 * <p><strong>Internal platform hook, not part of the public modder API.</strong> Third-party
 * mods should use {@link dev.flymetothemcoo.api.FlyMeApi} instead of constructing entries.</p>
 *
 * @since 1.3
 */
public final class GroundProviderEntry {
    private final GroundControlProvider provider;
    private final ProviderMetadata metadata;

    /**
     * Creates an entry.
     *
     * @param provider provider instance; must not be {@code null}
     * @param metadata diagnostics metadata; {@code null} becomes {@link ProviderMetadata#empty()}
     */
    public GroundProviderEntry(GroundControlProvider provider, ProviderMetadata metadata) {
        if (provider == null) {
            throw new IllegalArgumentException("provider must not be null");
        }
        this.provider = provider;
        this.metadata = metadata == null ? ProviderMetadata.empty() : metadata;
    }

    /** {@return the registered provider instance} */
    public GroundControlProvider provider() {
        return provider;
    }

    /** {@return diagnostics metadata, never {@code null}} */
    public ProviderMetadata metadata() {
        return metadata;
    }
}
