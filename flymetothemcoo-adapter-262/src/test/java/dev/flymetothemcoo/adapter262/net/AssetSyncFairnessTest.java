package dev.flymetothemcoo.adapter262.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.pack.AssetIndexEntry;
import dev.flymetothemcoo.core.pack.AssetTransferScheduler;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Cold-join fairness and dual-budget stress for the v3 asset transfer scheduler.
 *
 * <p>100 clients join simultaneously and request the same 8-asset catalog (~64 KiB each,
 * ~51.2 MiB aggregate). The deterministic test drives the real {@link AssetTransferScheduler}
 * tick loop and asserts the per-player 2 assets / 256 KiB limits, the server-wide 1 MiB per tick
 * limit, zero starvation (every client receives its first asset within a bounded number of ticks)
 * and full completion within a bounded number of ticks. The wall-clock scheduling-cost check lives
 * in the {@code benchmark} tag so slow CI cannot flake the correctness gate.</p>
 */
class AssetSyncFairnessTest {
    private static final int PLAYERS = 100;
    private static final int ASSETS_PER_PLAYER = 8;
    private static final int ASSET_BYTES = 64 * 1024;
    private static final int MAX_FIRST_ASSET_TICKS = 120;
    private static final int MAX_COMPLETE_TICKS = 200;

    @Test
    void hundredColdJoinsStayWithinDualBudgetsWithoutStarvation() throws Exception {
        runScenario();
    }

    @Test
    @Tag("benchmark")
    void hundredColdJoinsKeepAverageSchedulingCostBelowFiveMs() throws Exception {
        Scenario scenario = runScenario();
        assertTrue(scenario.averageScheduleMs() < 5.0,
                "average scheduling cost must stay well below one tick: "
                        + scenario.averageScheduleMs());
    }

    private static Scenario runScenario() throws Exception {
        List<AssetIndexEntry> catalog = buildCatalog();
        long catalogBytes = 0L;
        for (AssetIndexEntry entry : catalog) {
            catalogBytes += entry.sizeBytes();
        }
        assertEquals(ASSETS_PER_PLAYER * (long) ASSET_BYTES, catalogBytes,
                "each cold client must request ~512 KiB");

        AssetTransferScheduler scheduler = new AssetTransferScheduler();
        ExecutorService pool = Executors.newFixedThreadPool(PLAYERS);
        CountDownLatch ready = new CountDownLatch(PLAYERS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> joins = new ArrayList<>(PLAYERS);
        try {
            for (int i = 0; i < PLAYERS; i++) {
                String key = playerKey(i);
                joins.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    scheduler.enqueue(key, catalog);
                    return null;
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "join workers did not become ready");
            long enqueueStart = System.nanoTime();
            start.countDown();
            for (Future<?> join : joins) {
                join.get(10, TimeUnit.SECONDS);
            }
            long enqueueNanos = System.nanoTime() - enqueueStart;
            assertEquals(PLAYERS, scheduler.activePlayers(),
                    "every cold join must be queued before the first scheduler tick");

            Map<String, Integer> firstAssetTick = new HashMap<>();
            Map<String, Integer> received = new HashMap<>();
            int tick = 0;
            long schedulingNanos = 0L;
            while (scheduler.activePlayers() > 0 && tick < MAX_COMPLETE_TICKS) {
                long startNanos = System.nanoTime();
                AssetTransferScheduler.TickResult result = scheduler.tick();
                schedulingNanos += System.nanoTime() - startNanos;
                tick++;
                assertTrue(result.totalBytes() <= AssetTransferScheduler.MAX_BYTES_GLOBAL_PER_TICK,
                        "global budget exceeded on tick " + tick + ": " + result.totalBytes());
                Map<String, Integer> sentThisTick = new HashMap<>();
                for (AssetTransferScheduler.PlayerSend send : result.sends()) {
                    assertTrue(send.assets().size()
                                    <= AssetTransferScheduler.MAX_ASSETS_PER_PLAYER_PER_TICK,
                            "per-player asset cap exceeded for " + send.playerKey());
                    assertTrue(send.bytes() <= AssetTransferScheduler.MAX_BYTES_PER_PLAYER_PER_TICK,
                            "per-player byte cap exceeded for " + send.playerKey());
                    assertTrue(sentThisTick.put(send.playerKey(), send.assets().size()) == null,
                            "a player must not be scheduled twice in one tick");
                    firstAssetTick.putIfAbsent(send.playerKey(), tick);
                    received.merge(send.playerKey(), send.assets().size(), Integer::sum);
                }
            }

            assertEquals(0, scheduler.activePlayers(),
                    "all queues must drain within " + MAX_COMPLETE_TICKS + " ticks");
            assertEquals(PLAYERS, received.size(), "every cold-join client must receive assets");
            for (int i = 0; i < PLAYERS; i++) {
                assertEquals(ASSETS_PER_PLAYER, received.get(playerKey(i)),
                        "player " + i + " must receive the full catalog exactly once");
            }
            int maxFirstTick = 0;
            for (Map.Entry<String, Integer> entry : firstAssetTick.entrySet()) {
                maxFirstTick = Math.max(maxFirstTick, entry.getValue());
            }
            assertTrue(maxFirstTick <= MAX_FIRST_ASSET_TICKS,
                    "starvation: last first asset arrived on tick " + maxFirstTick);
            assertTrue(tick <= MAX_COMPLETE_TICKS, "completion took " + tick + " ticks");
            double averageScheduleMs = schedulingNanos / 1_000_000.0 / Math.max(1, tick);

            System.out.printf(Locale.ROOT,
                    "[asset-fairness] players=%d assetsPerPlayer=%d catalogKiB=%d "
                            + "firstAssetMaxTick=%d completeTick=%d ticks=%d avgScheduleMs=%.4f "
                            + "joinWallMs=%.2f%n",
                    PLAYERS, ASSETS_PER_PLAYER, catalogBytes / 1024,
                    maxFirstTick, tick, tick, averageScheduleMs, enqueueNanos / 1_000_000.0);
            return new Scenario(catalogBytes, tick, maxFirstTick, averageScheduleMs, enqueueNanos);
        } finally {
            pool.shutdownNow();
        }
    }

    private static List<AssetIndexEntry> buildCatalog() {
        List<AssetIndexEntry> catalog = new ArrayList<>(ASSETS_PER_PLAYER);
        for (int i = 0; i < ASSETS_PER_PLAYER; i++) {
            String sha = String.format(Locale.ROOT, "%064x", 0xA55E7L + i);
            String kind = switch (i % 3) {
                case 0 -> PackAssetRef.KIND_MODEL;
                case 1 -> PackAssetRef.KIND_TEXTURE;
                default -> PackAssetRef.KIND_LANG;
            };
            String fileName = "asset_" + i + switch (kind) {
                case PackAssetRef.KIND_MODEL -> ".bbmodel";
                case PackAssetRef.KIND_TEXTURE -> ".png";
                default -> ".json";
            };
            catalog.add(new AssetIndexEntry(sha, kind, fileName, ASSET_BYTES));
        }
        return catalog;
    }

    private static String playerKey(int index) {
        return "cold-join-" + index;
    }

    private record Scenario(long catalogBytes, int tick, int maxFirstTick,
                            double averageScheduleMs, long enqueueNanos) {
    }
}
