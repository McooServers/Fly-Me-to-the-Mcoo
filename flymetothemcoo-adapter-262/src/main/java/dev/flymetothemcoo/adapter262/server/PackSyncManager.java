package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.definition.DefinitionManager;
import dev.flymetothemcoo.adapter262.definition.LoadedPack.PackAssetData;
import dev.flymetothemcoo.adapter262.net.PayloadWireMetrics;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ClientHelloPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ModelDataPayload;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.pack.AssetDiff;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Authoritative SHA-256 delta pack sync coordinator. Vanilla clients never send
 * {@link ClientHelloPayload} and are excluded from all asset transfers via
 * {@link ServerPlayNetworking#canSend}.
 */
public final class PackSyncManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/packsync");
    private static final int MAX_BYTES_PER_TICK_PER_PLAYER = 256 * 1024;
    private static final int MAX_ASSETS_PER_TICK_PER_PLAYER = 2;

    private static final Map<UUID, Set<String>> KNOWN_HASHES = new ConcurrentHashMap<>();
    private static final Map<UUID, Deque<PackAssetData>> SEND_QUEUES = new ConcurrentHashMap<>();

    private PackSyncManager() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(ClientHelloPayload.TYPE,
                (payload, context) -> context.server().execute(() -> onHello(context.player(), payload)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUUID();
            KNOWN_HASHES.remove(id);
            SEND_QUEUES.remove(id);
        });
        ServerTickEvents.END_SERVER_TICK.register(PackSyncManager::tickQueues);
        LOGGER.info("SHA-256 delta pack sync registered (rate-limited chunkless queue, canSend-isolated).");
    }

    private static void onHello(ServerPlayer player, ClientHelloPayload payload) {
        Set<String> known = ConcurrentHashMap.newKeySet();
        if (payload.knownHashes() != null) {
            for (String hash : payload.knownHashes()) {
                if (PackSecurity.isValidSha256(hash)) {
                    known.add(hash);
                }
            }
        }
        KNOWN_HASHES.put(player.getUUID(), known);

        ManifestPayload manifest = VehicleService.buildManifest();
        if (DevHooks.enabled()) {
            PayloadWireMetrics.Sizes hello = PayloadWireMetrics.measure(ClientHelloPayload.CODEC, payload);
            PayloadWireMetrics.Sizes manifestSizes = PayloadWireMetrics.measure(
                    ManifestPayload.CODEC, manifest);
            LOGGER.info("[packsync] sizes player={} {} ; {}", player.getScoreboardName(),
                    hello.format("hello"), manifestSizes.format("manifest"));
        }
        if (ServerPlayNetworking.canSend(player, ManifestPayload.TYPE)) {
            ServerPlayNetworking.send(player, manifest);
        }

        List<PackAssetData> allAssets = DefinitionManager.allPackAssets();
        int deltaBytes = enqueueMissing(player.getUUID(), known, allAssets);
        Deque<PackAssetData> queue = SEND_QUEUES.get(player.getUUID());
        int deltaAssets = queue == null ? 0 : queue.size();
        LOGGER.info("[packsync] hello player={} protocol={} knownHashes={} serverAssets={} deltaAssets={} deltaBytes={}",
                player.getScoreboardName(), payload.protocolVersion(), known.size(),
                allAssets.size(), deltaAssets, deltaBytes);
    }

    public static void onReload(MinecraftServer server, Set<String> removedDefIds) {
        ManifestPayload manifest = VehicleService.buildManifest();
        if (DevHooks.enabled()) {
            LOGGER.info("[packsync] sizes reload {}",
                    PayloadWireMetrics.measure(ManifestPayload.CODEC, manifest).format("manifest"));
        }
        List<PackAssetData> allAssets = DefinitionManager.allPackAssets();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!ServerPlayNetworking.canSend(player, ManifestPayload.TYPE)) {
                continue;
            }
            ServerPlayNetworking.send(player, manifest);
            Set<String> known = KNOWN_HASHES.computeIfAbsent(player.getUUID(), k -> ConcurrentHashMap.newKeySet());
            int deltaBytes = enqueueMissing(player.getUUID(), known, allAssets);
            Deque<PackAssetData> queue = SEND_QUEUES.get(player.getUUID());
            int deltaAssets = queue == null ? 0 : queue.size();
            LOGGER.info("[packsync] reload player={} removedDefs={} deltaAssets={} deltaBytes={}",
                    player.getScoreboardName(), removedDefIds.size(), deltaAssets, deltaBytes);

            if (ServerPlayNetworking.canSend(player, GuiStatePayload.TYPE)) {
                ServerPlayNetworking.send(player,
                        VehicleService.buildStateForPlayer(player, "Definitions reloaded"));
            }
        }
    }

    private static int enqueueMissing(UUID playerId, Set<String> known, List<PackAssetData> allAssets) {
        List<PackAssetRef> refs = new ArrayList<>(allAssets.size());
        Map<String, PackAssetData> byKey = new HashMap<>(allAssets.size());
        for (PackAssetData data : allAssets) {
            refs.add(data.ref());
            String key = data.ref().kind() + "|" + data.ref().fileName() + "|" + data.ref().sha256();
            byKey.putIfAbsent(key, data);
        }
        List<PackAssetRef> missing = AssetDiff.computeMissing(refs, known);
        Deque<PackAssetData> queue = new ArrayDeque<>(missing.size());
        int totalBytes = 0;
        for (PackAssetRef ref : missing) {
            String key = ref.kind() + "|" + ref.fileName() + "|" + ref.sha256();
            PackAssetData data = byKey.get(key);
            if (data != null) {
                queue.add(data);
                totalBytes += data.bytes().length;
            }
        }
        if (queue.isEmpty()) {
            SEND_QUEUES.remove(playerId);
        } else {
            SEND_QUEUES.put(playerId, queue);
        }
        return totalBytes;
    }

    private static void tickQueues(MinecraftServer server) {
        if (SEND_QUEUES.isEmpty()) {
            return;
        }
        for (UUID playerId : new ArrayList<>(SEND_QUEUES.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null || !ServerPlayNetworking.canSend(player, ModelDataPayload.TYPE)) {
                SEND_QUEUES.remove(playerId);
                continue;
            }
            Deque<PackAssetData> queue = SEND_QUEUES.get(playerId);
            if (queue == null || queue.isEmpty()) {
                SEND_QUEUES.remove(playerId);
                continue;
            }
            Set<String> known = KNOWN_HASHES.computeIfAbsent(playerId, k -> ConcurrentHashMap.newKeySet());
            int sentAssets = 0;
            int sentBytes = 0;
            while (!queue.isEmpty() && sentAssets < MAX_ASSETS_PER_TICK_PER_PLAYER) {
                PackAssetData next = queue.peek();
                if (sentAssets > 0 && sentBytes + next.bytes().length > MAX_BYTES_PER_TICK_PER_PLAYER) {
                    break;
                }
                queue.poll();
                PackAssetRef ref = next.ref();
                ModelDataPayload payload = new ModelDataPayload(
                        ref.definitionId(), ref.kind(), ref.fileName(), ref.sha256(), next.bytes());
                if (DevHooks.enabled()) {
                    LOGGER.info("[packsync] sizes player={} {}",
                            player.getScoreboardName(),
                            PayloadWireMetrics.measure(ModelDataPayload.CODEC, payload)
                                    .format("model def=" + ref.definitionId() + " file=" + ref.fileName()));
                }
                ServerPlayNetworking.send(player, payload);
                known.add(ref.sha256());
                sentAssets++;
                sentBytes += next.bytes().length;
                LOGGER.info("[packsync] sent player={} kind={} def={} file={} sha256={} bytes={}",
                        player.getScoreboardName(), ref.kind(), ref.definitionId(),
                        ref.fileName(), ref.sha256(), next.bytes().length);
            }
            if (sentAssets > 0) {
                LOGGER.info("[packsync] tick player={} assets={} bytes={} queueRemaining={}",
                        player.getScoreboardName(), sentAssets, sentBytes, queue.size());
            }
            if (queue.isEmpty()) {
                SEND_QUEUES.remove(playerId);
            }
        }
    }
}
