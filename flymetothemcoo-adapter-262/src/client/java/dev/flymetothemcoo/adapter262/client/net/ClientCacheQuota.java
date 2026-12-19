package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.core.pack.PackSecurity;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;

/**
 * Enforces the global byte quota over every per-server client model cache directory and evicts
 * least-recently-used entries first: stale {@code serverKey} directories ordered by their last
 * activity, then unpinned files inside the current {@code serverKey} ordered by file mtime.
 *
 * <p>Every candidate path is normalized and checked against the cache root before any deletion,
 * and symbolic links are skipped so a crafted cache tree cannot escape the managed directory.
 * I/O failures are logged and never propagate to the caller, keeping cache maintenance off the
 * client's critical path. The class is package-private and free of Minecraft/Fabric types so the
 * eviction policy can be unit-tested against a temporary directory.</p>
 */
final class ClientCacheQuota {
    private static final String BIN_SUFFIX = ".bin";

    private ClientCacheQuota() {
    }

    /** Outcome of one quota enforcement pass. */
    record Result(int evictedFiles, long evictedBytes, long remainingBytes, long quotaBytes,
                  int pinnedRetainedFiles) {
    }

    /**
     * Scans {@code cacheRoot}, computes the managed byte total and evicts LRU entries until the
     * quota is met. {@code pinnedHashes} are manifest-referenced files of the current server key
     * and are never evicted within that key; if they alone exceed the quota the pass retains them
     * and logs a warning instead of risking a broken manifest.
     */
    static Result enforce(Path cacheRoot, String currentServerKey, long quotaBytes,
                          Set<String> pinnedHashes, Logger logger) {
        List<ServerCache> caches = scan(cacheRoot, logger);
        long total = 0L;
        for (ServerCache cache : caches) {
            total += cache.bytes();
        }
        if (quotaBytes <= 0L || total <= quotaBytes) {
            return new Result(0, 0L, total, quotaBytes, 0);
        }

        long evictedBytes = 0L;
        int evictedFiles = 0;
        List<ServerCache> ordered = new ArrayList<>(caches);
        ordered.sort(Comparator.comparing(ServerCache::lastActive).thenComparing(ServerCache::key));

        for (ServerCache cache : ordered) {
            if (total <= quotaBytes) {
                break;
            }
            if (cache.key().equals(currentServerKey)) {
                continue;
            }
            for (CachedFile file : cache.files()) {
                if (total <= quotaBytes) {
                    break;
                }
                if (delete(file.path(), logger)) {
                    total -= file.size();
                    evictedBytes += file.size();
                    evictedFiles++;
                }
            }
            deleteIfEmpty(cache.dir(), logger);
        }

        int pinnedRetained = 0;
        if (total > quotaBytes) {
            for (ServerCache cache : ordered) {
                if (!cache.key().equals(currentServerKey)) {
                    continue;
                }
                for (CachedFile file : cache.files()) {
                    if (total <= quotaBytes) {
                        break;
                    }
                    if (pinnedHashes != null && pinnedHashes.contains(file.sha256())) {
                        pinnedRetained++;
                        continue;
                    }
                    if (delete(file.path(), logger)) {
                        total -= file.size();
                        evictedBytes += file.size();
                        evictedFiles++;
                    }
                }
            }
        }

        if (total > quotaBytes) {
            logger.warn("event=client_cache.quota_pinned server_key={} remaining_bytes={} "
                            + "quota_bytes={} pinned_files={}",
                    currentServerKey, total, quotaBytes, pinnedRetained);
        }
        if (evictedFiles > 0) {
            logger.info("event=client_cache.evict evicted_files={} evicted_bytes={} "
                            + "remaining_bytes={} quota_bytes={}",
                    evictedFiles, evictedBytes, total, quotaBytes);
        }
        return new Result(evictedFiles, evictedBytes, total, quotaBytes, pinnedRetained);
    }

    /** Refreshes the LRU activity timestamp of a {@code serverKey} directory; failures are ignored. */
    static boolean touchServerKey(Path cacheRoot, String serverKey) {
        Path dir = resolveServerDir(cacheRoot, serverKey);
        if (dir == null) {
            return false;
        }
        try {
            Files.setLastModifiedTime(dir, FileTime.fromMillis(System.currentTimeMillis()));
            return true;
        } catch (IOException | RuntimeException exception) {
            // File systems without settable timestamps must not break the cache path.
            return false;
        }
    }

    /** Refreshes the LRU timestamp of one cached blob; failures are ignored. */
    static boolean touchFile(Path cacheRoot, String serverKey, String sha256) {
        Path dir = resolveServerDir(cacheRoot, serverKey);
        if (dir == null || sha256 == null || !PackSecurity.isValidSha256(sha256)) {
            return false;
        }
        Path file = dir.resolve(sha256 + BIN_SUFFIX).normalize();
        if (!file.startsWith(dir) || Files.isSymbolicLink(file)
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        try {
            Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
            return true;
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }

    private static List<ServerCache> scan(Path cacheRoot, Logger logger) {
        List<ServerCache> caches = new ArrayList<>();
        if (cacheRoot == null) {
            return caches;
        }
        Path root;
        try {
            root = cacheRoot.toAbsolutePath().normalize();
        } catch (RuntimeException exception) {
            logger.warn("event=client_cache.scan_invalid root={} error={}",
                    cacheRoot, exception.toString());
            return caches;
        }
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            return caches;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
            for (Path candidate : stream) {
                inspectServerDir(root, candidate, caches, logger);
            }
        } catch (IOException | RuntimeException exception) {
            logger.warn("event=client_cache.scan_failed root={} error={}",
                    root, exception.toString());
        }
        return caches;
    }

    private static void inspectServerDir(Path root, Path candidate, List<ServerCache> out,
                                         Logger logger) {
        try {
            if (Files.isSymbolicLink(candidate)
                    || !Files.isDirectory(candidate, LinkOption.NOFOLLOW_LINKS)) {
                return;
            }
            String key = candidate.getFileName().toString();
            if (!ClientModelCache.isValidCacheKey(key)) {
                return;
            }
            Path dir = candidate.toAbsolutePath().normalize();
            if (!dir.startsWith(root)) {
                return;
            }
            FileTime lastActive;
            try {
                lastActive = Files.getLastModifiedTime(candidate, LinkOption.NOFOLLOW_LINKS);
            } catch (IOException exception) {
                lastActive = FileTime.fromMillis(0L);
            }
            List<CachedFile> files = new ArrayList<>();
            long bytes = 0L;
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir, "*" + BIN_SUFFIX)) {
                for (Path file : entries) {
                    CachedFile cached = inspectFile(file, logger);
                    if (cached != null) {
                        files.add(cached);
                        bytes += cached.size();
                    }
                }
            } catch (IOException exception) {
                // A partially readable directory must never inform deletion decisions.
                logger.warn("event=client_cache.scan_dir_failed dir={} error={}",
                        dir, exception.toString());
                return;
            }
            files.sort(Comparator.comparing(CachedFile::lastModified)
                    .thenComparing(file -> file.path().toString()));
            out.add(new ServerCache(key, dir, lastActive, List.copyOf(files), bytes));
        } catch (RuntimeException exception) {
            logger.warn("event=client_cache.scan_skip path={} error={}",
                    candidate, exception.toString());
        }
    }

    private static CachedFile inspectFile(Path file, Logger logger) {
        try {
            if (Files.isSymbolicLink(file)) {
                return null;
            }
            BasicFileAttributes attributes = Files.readAttributes(file,
                    BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!attributes.isRegularFile()) {
                return null;
            }
            String name = file.getFileName().toString();
            String hash = name.substring(0, name.length() - BIN_SUFFIX.length());
            if (!PackSecurity.isValidSha256(hash)) {
                return null;
            }
            return new CachedFile(file, hash, attributes.size(), attributes.lastModifiedTime());
        } catch (IOException | RuntimeException exception) {
            logger.warn("event=client_cache.scan_file_skip path={} error={}",
                    file, exception.toString());
            return null;
        }
    }

    private static Path resolveServerDir(Path cacheRoot, String serverKey) {
        if (cacheRoot == null || !ClientModelCache.isValidCacheKey(serverKey)) {
            return null;
        }
        try {
            Path root = cacheRoot.toAbsolutePath().normalize();
            Path dir = root.resolve(serverKey).normalize();
            if (!dir.startsWith(root) || Files.isSymbolicLink(dir)
                    || !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
                return null;
            }
            return dir;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static boolean delete(Path file, Logger logger) {
        try {
            return Files.deleteIfExists(file);
        } catch (IOException | RuntimeException exception) {
            logger.warn("event=client_cache.delete_failed path={} error={}",
                    file, exception.toString());
            return false;
        }
    }

    private static void deleteIfEmpty(Path dir, Logger logger) {
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            if (entries.iterator().hasNext()) {
                return;
            }
        } catch (IOException | RuntimeException exception) {
            logger.warn("event=client_cache.dir_scan_failed dir={} error={}",
                    dir, exception.toString());
            return;
        }
        try {
            Files.deleteIfExists(dir);
        } catch (IOException | RuntimeException exception) {
            logger.warn("event=client_cache.dir_delete_failed dir={} error={}",
                    dir, exception.toString());
        }
    }

    private record ServerCache(String key, Path dir, FileTime lastActive, List<CachedFile> files,
                               long bytes) {
    }

    private record CachedFile(Path path, String sha256, long size, FileTime lastModified) {
    }
}
