package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AssetTransferSchedulerTest {
    private static final int KIB = 1024;
    private static final int MIB = 1024 * 1024;

    @Test
    void sharedTextureAcrossTwoDefinitionsIsIndexedAndTransferredOnce() {
        String sharedSha = PackSecurity.sha256Hex("shared-texture-bytes");
        List<PackAssetRef> refs = List.of(
                new PackAssetRef("p:alpha", PackAssetRef.KIND_MODEL, "alpha.bbmodel",
                        PackSecurity.sha256Hex("alpha-model"), 100),
                new PackAssetRef("p:alpha", PackAssetRef.KIND_TEXTURE, "alpha_tex.png", sharedSha, 2048),
                new PackAssetRef("p:beta", PackAssetRef.KIND_MODEL, "beta.bbmodel",
                        PackSecurity.sha256Hex("beta-model"), 200),
                new PackAssetRef("p:beta", PackAssetRef.KIND_TEXTURE, "beta_tex.png", sharedSha, 2048));

        List<AssetIndexEntry> index = GlobalAssetIndex.build(refs);
        assertEquals(3, index.size(), "shared texture must appear exactly once");
        assertEquals(1, index.stream().filter(e -> e.sha256().equals(sharedSha)).count());

        AssetTransferScheduler scheduler = new AssetTransferScheduler();
        scheduler.enqueue("pilot", index);
        scheduler.enqueue("pilot", index); // duplicate enqueue must not duplicate transfer
        assertEquals(3, scheduler.pendingAssetCount("pilot"));

        List<String> sentHashes = new ArrayList<>();
        while (scheduler.pendingAssetCount("pilot") > 0) {
            AssetTransferScheduler.TickResult tick = scheduler.tick();
            for (AssetIndexEntry entry : tick.assetsOf("pilot")) {
                sentHashes.add(entry.sha256());
            }
        }
        assertEquals(3, sentHashes.size());
        assertEquals(1, sentHashes.stream().filter(sharedSha::equals).count());
    }

    @Test
    void sharedOggAcrossDefinitionsIsIndexedOnce() {
        byte[] ogg = new byte[] {'O', 'g', 'g', 'S', 42, 1, 2, 3};
        PackSecurity.validateOggHeader(ogg);
        String sharedSha = PackSecurity.sha256Hex(ogg);
        List<PackAssetRef> refs = List.of(
                new PackAssetRef("p:alpha", PackAssetRef.KIND_SOUND, "loop.ogg", sharedSha, ogg.length),
                new PackAssetRef("p:beta", PackAssetRef.KIND_SOUND, "loop_alias.ogg", sharedSha,
                        ogg.length));
        List<AssetIndexEntry> index = GlobalAssetIndex.build(refs);
        assertEquals(1, index.size(), "shared Ogg bytes must be listed once");
        assertEquals(PackAssetRef.KIND_SOUND, index.get(0).kind());
    }

    @Test
    void perPlayerBudgetAllowsTwoAssetsAndSingleOversizedHead() {
        AssetTransferScheduler scheduler = new AssetTransferScheduler();
        List<AssetIndexEntry> small = List.of(
                asset("a", PackAssetRef.KIND_TEXTURE, "a.png", 100 * KIB),
                asset("b", PackAssetRef.KIND_TEXTURE, "b.png", 100 * KIB),
                asset("c", PackAssetRef.KIND_TEXTURE, "c.png", 100 * KIB));
        scheduler.enqueue("p1", small);

        AssetTransferScheduler.TickResult first = scheduler.tick();
        assertEquals(2, first.totalAssets());
        assertEquals(200 * KIB, first.totalBytes());
        AssetTransferScheduler.TickResult second = scheduler.tick();
        assertEquals(1, second.totalAssets());
        assertEquals(100 * KIB, second.totalBytes());

        scheduler.enqueue("p2", List.of(asset("big", PackAssetRef.KIND_MODEL, "big.bbmodel", 300 * KIB)));
        AssetTransferScheduler.TickResult oversize = scheduler.tick();
        assertEquals(1, oversize.totalAssets(), "oversized single asset must go out alone");
        assertEquals(300 * KIB, oversize.totalBytes());
        assertTrue(scheduler.pendingAssetCount("p2") == 0);
    }

    @Test
    void globalCapAndRoundRobinGiveOneHundredColdJoinersNoStarvation() {
        AssetTransferScheduler scheduler = new AssetTransferScheduler();
        Map<String, Integer> remaining = new LinkedHashMap<>();
        for (int i = 0; i < 100; i++) {
            String player = "pilot-" + i;
            scheduler.enqueue(player, List.of(
                    asset(player + "-m", PackAssetRef.KIND_MODEL, player + ".bbmodel", 60 * KIB),
                    asset(player + "-t", PackAssetRef.KIND_TEXTURE, player + ".png", 40 * KIB),
                    asset(player + "-l", PackAssetRef.KIND_LANG, "zh_cn.json", 1 * KIB)));
            remaining.put(player, 3);
        }

        Map<String, Integer> firstServedTick = new HashMap<>();
        Map<String, Integer> lastServedTick = new HashMap<>();
        int tickIndex = 0;
        int globalCapViolations = 0;
        int playerBudgetViolations = 0;
        int sentTotal = 0;

        while (scheduler.activePlayers() > 0 && tickIndex < 300) {
            tickIndex++;
            AssetTransferScheduler.TickResult tick = scheduler.tick();
            if (tick.totalBytes() > AssetTransferScheduler.MAX_BYTES_GLOBAL_PER_TICK
                    && !(tick.totalAssets() == 1
                    && tick.sends().get(0).assets().get(0).sizeBytes() > MIB)) {
                globalCapViolations++;
            }
            for (AssetTransferScheduler.PlayerSend send : tick.sends()) {
                if (send.assets().size() > AssetTransferScheduler.MAX_ASSETS_PER_PLAYER_PER_TICK
                        || (send.bytes() > AssetTransferScheduler.MAX_BYTES_PER_PLAYER_PER_TICK
                        && send.assets().size() != 1)) {
                    playerBudgetViolations++;
                }
                firstServedTick.putIfAbsent(send.playerKey(), tickIndex);
                lastServedTick.put(send.playerKey(), tickIndex);
                remaining.merge(send.playerKey(), -send.assets().size(), Integer::sum);
                sentTotal += send.assets().size();
            }
        }

        assertEquals(0, globalCapViolations, "global 1 MiB/tick cap must hold");
        assertEquals(0, playerBudgetViolations, "per-player 2 assets / 256 KiB cap must hold");
        assertEquals(300, sentTotal, "every asset must be transferred exactly once");
        assertEquals(0, scheduler.activePlayers());
        assertTrue(tickIndex < 200, "100 cold joiners must finish quickly, took " + tickIndex + " ticks");
        for (int i = 0; i < 100; i++) {
            String player = "pilot-" + i;
            assertEquals(0, remaining.get(player), player + " still has pending assets");
            assertTrue(firstServedTick.getOrDefault(player, Integer.MAX_VALUE) <= 100,
                    player + " starved past 100 ticks");
        }
        int maxGap = 0;
        for (String player : firstServedTick.keySet()) {
            int gap = lastServedTick.get(player) - firstServedTick.get(player);
            maxGap = Math.max(maxGap, gap);
        }
        assertTrue(maxGap <= 200, "round-robin gap must stay below 200 ticks, was " + maxGap);
    }

    @Test
    void oversizedGlobalAssetOccupiesItsOwnTickWithoutDeadlock() {
        AssetTransferScheduler scheduler = new AssetTransferScheduler();
        for (int i = 0; i < 40; i++) {
            scheduler.enqueue("pilot-" + i, List.of(
                    asset("small-" + i, PackAssetRef.KIND_TEXTURE, "t" + i + ".png", 30 * KIB)));
        }
        AssetIndexEntry huge = asset("huge", PackAssetRef.KIND_MODEL, "huge.bbmodel", 2 * MIB);
        scheduler.enqueue("huge-pilot", List.of(huge, asset("huge-tex", PackAssetRef.KIND_TEXTURE,
                "huge.png", 10 * KIB)));

        boolean sentHuge = false;
        int ticks = 0;
        while (scheduler.activePlayers() > 0 && ticks < 100) {
            ticks++;
            AssetTransferScheduler.TickResult tick = scheduler.tick();
            boolean tickHasHuge = tick.sends().stream()
                    .flatMap(send -> send.assets().stream())
                    .anyMatch(entry -> entry.sha256().equals(huge.sha256()));
            if (tickHasHuge) {
                sentHuge = true;
                assertEquals(1, tick.totalAssets(), "asset over the global cap must travel alone");
                assertTrue(tick.totalBytes() > MIB);
            } else {
                assertTrue(tick.totalBytes() <= AssetTransferScheduler.MAX_BYTES_GLOBAL_PER_TICK);
            }
        }
        assertTrue(sentHuge, "oversized asset must eventually be sent");
        assertEquals(0, scheduler.activePlayers());
        assertFalse(ticks >= 100, "oversized asset must not deadlock the scheduler");
    }

    @Test
    void removingDisconnectedPlayerDropsQueuedAssets() {
        AssetTransferScheduler scheduler = new AssetTransferScheduler();
        scheduler.enqueue("p1", List.of(asset("a", PackAssetRef.KIND_TEXTURE, "a.png", 10)));
        scheduler.enqueue("p2", List.of(asset("b", PackAssetRef.KIND_TEXTURE, "b.png", 10)));
        assertTrue(scheduler.removePlayer("p1"));
        assertFalse(scheduler.removePlayer("p1"));
        assertEquals(1, scheduler.activePlayers());
        assertEquals("p2", scheduler.tick().sends().get(0).playerKey());
    }

    private static AssetIndexEntry asset(String seed, String kind, String fileName, int size) {
        return new AssetIndexEntry(PackSecurity.sha256Hex("asset-" + seed), kind, fileName, size);
    }
}