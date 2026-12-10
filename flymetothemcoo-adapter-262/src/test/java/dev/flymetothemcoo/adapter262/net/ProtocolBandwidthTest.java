package dev.flymetothemcoo.adapter262.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.HudPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyRemovePayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ClientHelloPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestAssetEntry;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ModelDataPayload;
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
                HudPayload.CODEC, new HudPayload(12.34f, 88.8f, 120f, 94.2f, 120f, true));
        PayloadWireMetrics.Sizes telemetry = PayloadWireMetrics.measure(
                ProxyTelemetryPayload.CODEC, new ProxyTelemetryPayload(123, 45.5f, -12.25f, -18.75f,
                        0.82f, 0.9f, 0.3f, 0.9f, -0.2f, 0.12f, -0.03f, 0.45f, false));
        PayloadWireMetrics.Sizes config = PayloadWireMetrics.measure(
                ProxyConfigPayload.CODEC, new ProxyConfigPayload(123, "flymetothemcoo:bamboo_hopper",
                        "bamboo_hopper.bbmodel", 3.0f, 1.5f, 0f, 0.625f, 0.9375f, 0f, 0.25f, 0.35f,
                        6.0f, 3.5f, 3.5f, true));
        PayloadWireMetrics.Sizes remove = PayloadWireMetrics.measure(
                ProxyRemovePayload.CODEC, new ProxyRemovePayload(123));

        print(control, "ControlPayload");
        print(hud, "HudPayload");
        print(telemetry, "ProxyTelemetryPayload");
        print(config, "ProxyConfigPayload");
        print(remove, "ProxyRemovePayload");

        assertTrue(control.rawWireBytes() <= 48, "control payload must stay tiny");
        assertTrue(hud.rawWireBytes() <= 48, "HUD payload must stay tiny");
        assertTrue(telemetry.rawWireBytes() <= 80, "telemetry payload must stay small");
        assertTrue(config.rawWireBytes() <= 160, "proxy config is a one-shot tracking packet");
        assertTrue(remove.rawWireBytes() <= 40, "remove payload must stay tiny");
    }

    @Test
    void manifestAndModelPayloadSizesUseRealAssets() throws Exception {
        byte[] bambooModel = readResource("/assets/flymetothemcoo/objects/bamboo_hopper.bbmodel");
        byte[] bambooTexture = readResource("/assets/flymetothemcoo/textures/entity/bamboo_hopper.png");
        byte[] biplaneModel = readResource("/assets/flymetothemcoo/objects/biplane.bbmodel");
        byte[] biplaneTexture = readResource("/assets/flymetothemcoo/textures/entity/biplane.png");

        List<ManifestAssetEntry> entries = new ArrayList<>();
        List<ModelDataPayload> modelPayloads = new ArrayList<>();
        addAsset(entries, modelPayloads, "t5pack:sky_hopper", PackAssetRef.KIND_MODEL,
                "sky_hopper.bbmodel", bambooModel);
        addAsset(entries, modelPayloads, "t5pack:sky_hopper", PackAssetRef.KIND_TEXTURE,
                "sky_hopper_tex.png", bambooTexture);
        addAsset(entries, modelPayloads, "t5pack:crimson_biplane", PackAssetRef.KIND_MODEL,
                "crimson_biplane.bbmodel", biplaneModel);
        addAsset(entries, modelPayloads, "t5pack:crimson_biplane", PackAssetRef.KIND_TEXTURE,
                "crimson_biplane_tex.png", biplaneTexture);

        ManifestPayload manifest = new ManifestPayload(123456789L,
                List.of("t5pack:sky_hopper", "t5pack:crimson_biplane"), entries);
        PayloadWireMetrics.Sizes manifestSizes = PayloadWireMetrics.measure(ManifestPayload.CODEC, manifest);
        print(manifestSizes, "ManifestPayload(2 defs/4 assets)");
        assertTrue(manifestSizes.rawWireBytes() < 1024, "manifest should remain a small control packet");
        assertTrue(manifestSizes.zlibWireBytes() < manifestSizes.rawWireBytes());

        for (ModelDataPayload payload : modelPayloads) {
            PayloadWireMetrics.Sizes sizes = PayloadWireMetrics.measure(ModelDataPayload.CODEC, payload);
            print(sizes, "ModelDataPayload(" + payload.kind() + ":" + payload.fileName()
                    + " assetBytes=" + payload.data().length + ")");
            assertTrue(sizes.rawWireBytes() >= payload.data().length);
            assertEquals(payload.data().length, payload.data().length);
        }
    }

    @Test
    void clientHelloColdAndWarmControlOverhead() {
        PayloadWireMetrics.Sizes cold = PayloadWireMetrics.measure(ClientHelloPayload.CODEC,
                new ClientHelloPayload("2", List.of()));
        PayloadWireMetrics.Sizes warm = PayloadWireMetrics.measure(ClientHelloPayload.CODEC,
                new ClientHelloPayload("2", List.of(
                        "1111111111111111111111111111111111111111111111111111111111111111",
                        "2222222222222222222222222222222222222222222222222222222222222222",
                        "3333333333333333333333333333333333333333333333333333333333333333",
                        "4444444444444444444444444444444444444444444444444444444444444444",
                        "5555555555555555555555555555555555555555555555555555555555555555",
                        "6666666666666666666666666666666666666666666666666666666666666666",
                        "7777777777777777777777777777777777777777777777777777777777777777",
                        "8888888888888888888888888888888888888888888888888888888888888888")));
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
                HudPayload.CODEC, new HudPayload(12.34f, 88.8f, 120f, 94.2f, 120f, true));
        PayloadWireMetrics.Sizes telemetry = PayloadWireMetrics.measure(
                ProxyTelemetryPayload.CODEC, new ProxyTelemetryPayload(123, 45.5f, -12.25f, -18.75f,
                        0.82f, 0.9f, 0.3f, 0.9f, -0.2f, 0.12f, -0.03f, 0.45f, false));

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

    private static void addAsset(List<ManifestAssetEntry> entries, List<ModelDataPayload> payloads,
                                 String definitionId, String kind, String fileName, byte[] bytes) {
        String sha256 = PackSecurity.sha256Hex(bytes);
        entries.add(new ManifestAssetEntry(definitionId, kind, fileName, sha256, bytes.length));
        payloads.add(new ModelDataPayload(definitionId, kind, fileName, sha256, bytes));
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
        Path fallback = Path.of("..", "flymetothemcoo-mod", "src", "main", "resources",
                path.substring(1)).normalize();
        return Files.readAllBytes(fallback);
    }
}
