package dev.flymetothemcoo.adapter262.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.HudPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyRemovePayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.AssetDataPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ClientHelloPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefinitionAssetSummary;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestFileRef;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.core.ia.TrailEmitterConfig;
import dev.flymetothemcoo.core.pack.AssetIndexEntry;
import dev.flymetothemcoo.core.pack.GlobalAssetIndex;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import dev.flymetothemcoo.core.pack.PackSecurity;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.CompressionEncoder;
import org.junit.jupiter.api.Test;

/**
 * Deterministic FriendlyByteBuf codec measurements for Iron Rule 11 bandwidth accounting.
 * Sizes are payload-type Identifier + codec body, then vanilla zlib framing at threshold 256.
 */
class ProtocolBandwidthTest {
    private static final int INPUT_HZ = 20;
    private static final int HUD_HZ = 10;
    private static final int TELEMETRY_HZ = 10;

    @Test
    void steadyStatePayloadSizes() {
        PayloadWireMetrics.Sizes control = PayloadWireMetrics.measure(
                ControlPayload.CODEC, new ControlPayload(12345, 1.0f, -0.5f, 0.25f, false));
        PayloadWireMetrics.Sizes hud = PayloadWireMetrics.measure(
                HudPayload.CODEC, new HudPayload(12.34f, 88.8f, 120f, 94.2f, 120f, true, false,
                        false, false, true, 0.75f, 128f));
        PayloadWireMetrics.Sizes telemetry = PayloadWireMetrics.measure(
                ProxyTelemetryPayload.CODEC,
                new ProxyTelemetryPayload(123, 1_234_567, 128.25, 64.5, -88.75, 45.5f, -12.25f, -18.75f,
                        0.82f, 0.9f, 0.3f, 0.9f, -0.2f, 0.12f, -0.03f, 0.45f, false, true,
                        false, false, true));
        PayloadWireMetrics.Sizes config = PayloadWireMetrics.measure(
                ProxyConfigPayload.CODEC, new ProxyConfigPayload(123, "flymetothemcoo:bamboo_hopper",
                        "bamboo_hopper.bbmodel", 3.0f, 1.5f, 0f, 0.625f, 0.9375f, 0f, 0.25f, 0.35f,
                        6.0f, 3.5f, 3.5f, 1.0f, 48.0f, 1.275f, 0f, 0f, true, 1.0f, 0.05f, true,
                        "01234567-89ab-cdef-0123-456789abcdef", true, true, List.of(),
                        "propeller", "engine_start", 0.35f, 1.0f));
        PayloadWireMetrics.Sizes remove = PayloadWireMetrics.measure(
                ProxyRemovePayload.CODEC, new ProxyRemovePayload(123, ProxyRemovePayload.REASON_D13));

        print(control, "ControlPayload");
        print(hud, "HudPayload");
        print(telemetry, "ProxyTelemetryPayload");
        print(config, "ProxyConfigPayload");
        print(remove, "ProxyRemovePayload");

        assertTrue(control.rawWireBytes() <= 48, "control payload must stay tiny");
        assertTrue(hud.rawWireBytes() <= 64, "HUD payload must stay tiny");
        // Authoritative position (3 doubles) plus the monotonic server-tick varint still leaves the
        // 10 Hz telemetry packet below the Iron Rule 11 budget (112 B at 10 Hz = 1.1 KB/s).
        assertTrue(telemetry.rawWireBytes() <= 112, "telemetry payload must stay small");
        assertTrue(config.rawWireBytes() <= 256, "proxy config is a one-shot tracking packet");
        assertTrue(remove.rawWireBytes() <= 40, "remove payload must stay tiny");
    }

    @Test
    void proxyConfigWithMaximumTrailsStaysOneShotSized() {
        List<TrailEmitterConfig> trails = new ArrayList<>(16);
        for (int i = 0; i < 16; i++) {
            trails.add(new TrailEmitterConfig(i * 0.1f, 0.0f, 0.0f, 4.0f, 1, 20, 0.04f));
        }
        PayloadWireMetrics.Sizes config = PayloadWireMetrics.measure(
                ProxyConfigPayload.CODEC, new ProxyConfigPayload(123,
                        "flymetothemcoo:trail_hopper", "trail_hopper.bbmodel", 3.0f, 1.5f,
                        0f, 0.625f, 0.9375f, 0f, 0.25f, 0.35f, 6.0f, 3.5f, 3.5f, 1.0f,
                        48.0f, 1.275f, 0f, 0f, true, 1.0f, 0.05f, true,
                        "01234567-89ab-cdef-0123-456789abcdef", true, true, trails,
                        "propeller_small", "engine_start", 0.35f, 1.0f));
        print(config, "ProxyConfigPayload(16 trails)");
        // One-shot tracking packet: 16 emitters add 16 x 22 B on top of the ~197 B baseline.
        assertTrue(config.rawWireBytes() <= 768, "max-trail config must stay a one-shot packet");
    }

    @Test
    void manifestAndAssetPayloadSizesUseRealAssetsWithSharedTextureDedup() throws Exception {
        byte[] bambooModel = readResource("/test-fixtures/bamboo_hopper.bbmodel");
        byte[] bambooTexture = readResource("/test-fixtures/bamboo_hopper.png");
        byte[] biplaneModel = readResource("/test-fixtures/biplane.bbmodel");

        List<PackAssetRef> refs = new ArrayList<>();
        refs.add(assetRef("t5pack:sky_hopper", PackAssetRef.KIND_MODEL, "sky_hopper.bbmodel", bambooModel));
        refs.add(assetRef("t5pack:sky_hopper", PackAssetRef.KIND_TEXTURE, "sky_hopper_tex.png", bambooTexture));
        refs.add(assetRef("t5pack:crimson_biplane", PackAssetRef.KIND_MODEL,
                "crimson_biplane.bbmodel", biplaneModel));
        // Deliberately share the exact same PNG bytes with the other definition.
        refs.add(assetRef("t5pack:crimson_biplane", PackAssetRef.KIND_TEXTURE,
                "crimson_biplane_tex.png", bambooTexture));

        List<AssetIndexEntry> index = GlobalAssetIndex.build(refs);
        assertEquals(3, index.size(), "shared texture must be listed once");
        assertEquals(1, index.stream()
                .filter(entry -> entry.sha256().equals(PackSecurity.sha256Hex(bambooTexture))).count());

        List<DefinitionAssetSummary> defs = List.of(
                new DefinitionAssetSummary("t5pack:sky_hopper", "sky_hopper.bbmodel",
                        PackSecurity.sha256Hex(bambooModel),
                        List.of(new ManifestFileRef("sky_hopper_tex.png", PackSecurity.sha256Hex(bambooTexture))),
                        List.of()),
                new DefinitionAssetSummary("t5pack:crimson_biplane", "crimson_biplane.bbmodel",
                        PackSecurity.sha256Hex(biplaneModel),
                        List.of(new ManifestFileRef("crimson_biplane_tex.png",
                                PackSecurity.sha256Hex(bambooTexture))),
                        List.of()));
        ManifestPayload manifest = new ManifestPayload(123456789L, "0123456789abcdef", defs, index);
        PayloadWireMetrics.Sizes manifestSizes = PayloadWireMetrics.measure(ManifestPayload.CODEC, manifest);
        print(manifestSizes, "ManifestPayload(2 defs/3 unique assets)");
        assertTrue(manifestSizes.rawWireBytes() < 2048, "manifest should remain a small control packet");
        assertTrue(manifestSizes.zlibWireBytes() < manifestSizes.rawWireBytes());

        for (AssetIndexEntry entry : index) {
            byte[] data = entry.kind().equals(PackAssetRef.KIND_MODEL)
                    ? (entry.fileName().startsWith("sky") ? bambooModel : biplaneModel)
                    : bambooTexture;
            AssetDataPayload payload = new AssetDataPayload(entry.sha256(), entry.kind(),
                    entry.fileName(), data);
            PayloadWireMetrics.Sizes sizes = PayloadWireMetrics.measure(AssetDataPayload.CODEC, payload);
            print(sizes, "AssetDataPayload(" + payload.kind() + ":" + payload.fileName()
                    + " assetBytes=" + data.length + ")");
            assertTrue(sizes.rawWireBytes() >= data.length);
        }
        assertEquals(3, index.size());
    }

    @Test
    void clientHelloColdAndWarmControlOverhead() {
        PayloadWireMetrics.Sizes cold = PayloadWireMetrics.measure(ClientHelloPayload.CODEC,
                new ClientHelloPayload("3", List.of(), VehicleProtocol.CAPABILITY_HAS_GUI));
        PayloadWireMetrics.Sizes warm = PayloadWireMetrics.measure(ClientHelloPayload.CODEC,
                new ClientHelloPayload("3", List.of(
                        "1111111111111111111111111111111111111111111111111111111111111111",
                        "2222222222222222222222222222222222222222222222222222222222222222",
                        "3333333333333333333333333333333333333333333333333333333333333333",
                        "4444444444444444444444444444444444444444444444444444444444444444",
                        "5555555555555555555555555555555555555555555555555555555555555555",
                        "6666666666666666666666666666666666666666666666666666666666666666",
                        "7777777777777777777777777777777777777777777777777777777777777777",
                        "8888888888888888888888888888888888888888888888888888888888888888"),
                        VehicleProtocol.CAPABILITY_HAS_GUI | VehicleProtocol.CAPABILITY_HAS_HUD));
        print(cold, "ClientHelloPayload(knownHashes=0)");
        print(warm, "ClientHelloPayload(knownHashes=8)");
        assertTrue(cold.rawWireBytes() <= 40);
        assertTrue(warm.rawWireBytes() <= 600);
    }

    @Test
    void steadyStateProjectionForOneHundredPilots() {
        PayloadWireMetrics.Sizes control = PayloadWireMetrics.measure(
                ControlPayload.CODEC, new ControlPayload(12345, 1.0f, -0.5f, 0.25f, false));
        PayloadWireMetrics.Sizes hud = PayloadWireMetrics.measure(
                HudPayload.CODEC, new HudPayload(12.34f, 88.8f, 120f, 94.2f, 120f, true, false,
                        false, false, true, 0.75f, 128f));
        PayloadWireMetrics.Sizes telemetry = PayloadWireMetrics.measure(
                ProxyTelemetryPayload.CODEC,
                new ProxyTelemetryPayload(123, 1_234_567, 128.25, 64.5, -88.75, 45.5f, -12.25f, -18.75f,
                        0.82f, 0.9f, 0.3f, 0.9f, -0.2f, 0.12f, -0.03f, 0.45f, false, true,
                        false, false, true));

        double c2sBytesPerSecond = control.rawWireBytes() * (double) INPUT_HZ;
        double s2cBytesPerSecond = (hud.rawWireBytes() + telemetry.rawWireBytes())
                * (double) HUD_HZ;
        System.out.println(String.format(Locale.ROOT,
                "[t5-bandwidth] per-pilot C2S=%.1f B/s (%.2f KB/s) | S2C=%.1f B/s (%.2f KB/s)"
                        + " | 100 pilots C2S=%.1f KB/s S2C=%.1f KB/s",
                c2sBytesPerSecond, c2sBytesPerSecond / 1024.0,
                s2cBytesPerSecond, s2cBytesPerSecond / 1024.0,
                c2sBytesPerSecond * 100 / 1024.0, s2cBytesPerSecond * 100 / 1024.0));

        assertTrue(c2sBytesPerSecond < 2048.0, "C2S must stay far below 2 KB/s per pilot");
        assertTrue(s2cBytesPerSecond < 10240.0, "S2C HUD+telemetry must stay below 10 KB/s per pilot");
        assertEquals(INPUT_HZ, 20);
        assertEquals(HUD_HZ, 10);
        assertEquals(TELEMETRY_HZ, 10);
    }

    @Test
    void zlibWireSizeMatchesVanillaCompressionEncoder() {
        byte[] small = "flymetothemcoo".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] large = new byte[4096];
        for (int i = 0; i < large.length; i++) {
            large[i] = (byte) (i * 31 + 7);
        }
        assertEquals(small.length + 1, PayloadWireMetrics.zlibWireSize(small));
        assertEquals(encodedSize(small), PayloadWireMetrics.zlibWireSize(small));
        assertEquals(encodedSize(large), PayloadWireMetrics.zlibWireSize(large));
    }

    private static int encodedSize(byte[] data) {
        EmbeddedChannel channel = new EmbeddedChannel(new CompressionEncoder(
                PayloadWireMetrics.VANILLA_COMPRESSION_THRESHOLD));
        try {
            channel.writeOutbound(Unpooled.wrappedBuffer(data));
            ByteBuf encoded = channel.readOutbound();
            try {
                return encoded.readableBytes();
            } finally {
                encoded.release();
            }
        } finally {
            channel.finishAndReleaseAll();
        }
    }

    private static PackAssetRef assetRef(String definitionId, String kind, String fileName, byte[] bytes) {
        String sha256 = PackSecurity.sha256Hex(bytes);
        return new PackAssetRef(definitionId, kind, fileName, sha256, bytes.length);
    }

    private static void print(PayloadWireMetrics.Sizes sizes, String label) {
        System.out.println("[t5-bandwidth] " + sizes.format(label));
    }

    private static byte[] readResource(String path) throws Exception {
        try (InputStream stream = ProtocolBandwidthTest.class.getResourceAsStream(path)) {
            if (stream != null) {
                return stream.readAllBytes();
            }
        }
        Path fallback = Path.of("src", "test", "resources", path.substring(1)).normalize();
        return Files.readAllBytes(fallback);
    }
}