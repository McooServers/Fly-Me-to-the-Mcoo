package dev.flymetothemcoo.core.pack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java fair round-robin asset transfer scheduler enforcing both per-player and global budgets
 * ({@code VEHICLE_PACK_SPEC.md} §6.5 / §6.7):
 *
 * <ul>
 *   <li>per player: {@code <= 2 assets/tick} and {@code <= 256 KiB/tick};</li>
 *   <li>global server aggregate: {@code <= 1 MiB/tick} across all players.</li>
 * </ul>
 *
 * <p>A single queue-head asset larger than a budget is allowed to go out alone in its tick so valid
 * 4–8 MiB {@code .bbmodel} assets never deadlock. The starting player rotates every tick, which
 * guarantees no player starves when many clients cold-join at once.</p>
 */
public final class AssetTransferScheduler {
    public static final int MAX_ASSETS_PER_PLAYER_PER_TICK = 2;
    public static final long MAX_BYTES_PER_PLAYER_PER_TICK = 256L * 1024L;
    public static final long MAX_BYTES_GLOBAL_PER_TICK = 1024L * 1024L;

    private final Map<String, Deque<AssetIndexEntry>> queues = new LinkedHashMap<>();
    private int cursor;

    public synchronized void enqueue(String playerKey, Collection<AssetIndexEntry> entries) {
        if (playerKey == null || playerKey.isBlank() || entries == null || entries.isEmpty()) {
            return;
        }
        Deque<AssetIndexEntry> queue = queues.computeIfAbsent(playerKey, key -> new ArrayDeque<>());
        Set<String> queued = new HashSet<>();
        for (AssetIndexEntry entry : queue) {
            queued.add(entry.sha256());
        }
        for (AssetIndexEntry entry : entries) {
            if (entry != null && queued.add(entry.sha256())) {
                queue.addLast(entry);
            }
        }
        if (queue.isEmpty()) {
            queues.remove(playerKey);
        }
    }

    public synchronized boolean removePlayer(String playerKey) {
        return playerKey != null && queues.remove(playerKey) != null;
    }

    public synchronized int pendingAssetCount(String playerKey) {
        Deque<AssetIndexEntry> queue = playerKey == null ? null : queues.get(playerKey);
        return queue == null ? 0 : queue.size();
    }

    public synchronized long pendingBytes(String playerKey) {
        Deque<AssetIndexEntry> queue = playerKey == null ? null : queues.get(playerKey);
        if (queue == null) {
            return 0L;
        }
        long total = 0L;
        for (AssetIndexEntry entry : queue) {
            total += entry.sizeBytes();
        }
        return total;
    }

    public synchronized int activePlayers() {
        return queues.size();
    }

    /**
     * Plans one tick of sends. The caller performs the actual network writes and should only invoke
     * this once per server tick.
     */
    public synchronized TickResult tick() {
        if (queues.isEmpty()) {
            return TickResult.EMPTY;
        }
        List<String> keys = new ArrayList<>(queues.keySet());
        int size = keys.size();
        int start = Math.floorMod(cursor, size);
        cursor = (start + 1) % size;

        List<PlayerSend> sends = new ArrayList<>();
        long globalBytes = 0L;
        int globalAssets = 0;
        boolean globalExhausted = false;

        for (int offset = 0; offset < size && !globalExhausted; offset++) {
            String playerKey = keys.get((start + offset) % size);
            Deque<AssetIndexEntry> queue = queues.get(playerKey);
            if (queue == null || queue.isEmpty()) {
                continue;
            }
            List<AssetIndexEntry> batch = new ArrayList<>(MAX_ASSETS_PER_PLAYER_PER_TICK);
            long playerBytes = 0L;
            while (!queue.isEmpty() && batch.size() < MAX_ASSETS_PER_PLAYER_PER_TICK) {
                AssetIndexEntry next = queue.peek();
                long nextBytes = next.sizeBytes();
                boolean overPlayerCap = nextBytes > MAX_BYTES_PER_PLAYER_PER_TICK;
                boolean overGlobalCap = nextBytes > MAX_BYTES_GLOBAL_PER_TICK;
                if (!batch.isEmpty() && playerBytes + nextBytes > MAX_BYTES_PER_PLAYER_PER_TICK) {
                    break;
                }
                if (globalAssets > 0 && globalBytes + nextBytes > MAX_BYTES_GLOBAL_PER_TICK) {
                    globalExhausted = true;
                    break;
                }
                queue.pollFirst();
                batch.add(next);
                playerBytes += nextBytes;
                globalBytes += nextBytes;
                globalAssets++;
                if (overPlayerCap) {
                    // A single oversized asset may go out alone, then this player stops for the tick.
                    break;
                }
                if (overGlobalCap) {
                    globalExhausted = true;
                    break;
                }
            }
            if (!batch.isEmpty()) {
                sends.add(new PlayerSend(playerKey, Collections.unmodifiableList(batch), playerBytes));
            }
            if (queue.isEmpty()) {
                queues.remove(playerKey);
            }
        }
        if (sends.isEmpty()) {
            return TickResult.EMPTY;
        }
        List<PlayerSend> immutable = Collections.unmodifiableList(sends);
        return new TickResult(immutable, globalAssets, globalBytes);
    }

    public record PlayerSend(String playerKey, List<AssetIndexEntry> assets, long bytes) {
    }

    public record TickResult(List<PlayerSend> sends, int totalAssets, long totalBytes) {
        public static final TickResult EMPTY = new TickResult(List.of(), 0, 0L);

        public TickResult {
            sends = sends == null ? List.of() : List.copyOf(sends);
        }

        public boolean isEmpty() {
            return sends.isEmpty();
        }

        public List<AssetIndexEntry> assetsOf(String playerKey) {
            for (PlayerSend send : sends) {
                if (send.playerKey().equals(playerKey)) {
                    return send.assets();
                }
            }
            return List.of();
        }
    }
}