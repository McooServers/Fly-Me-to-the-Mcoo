package dev.flymetothemcoo.adapter262.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.definition.DefinitionManager.ReloadReport;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class PackZipLoaderTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("PackZipLoaderTest");

    @Test
    void loadsValidJsoncZipWithExternalPngAndMultiFuelAndIsolatesFailures(@TempDir Path root) throws Exception {
        DefinitionManager.set(dev.flymetothemcoo.core.VehicleDefinitionRegistry.empty());
        Path packsDir = root.resolve("flymetothemcoo/packs");
        Files.createDirectories(packsDir);

        byte[] pngA1 = minimalPng(4, 4, (byte) 0x10);
        byte[] pngB1 = minimalPng(4, 4, (byte) 0x40);
        Path packA = packsDir.resolve("pack_alpha.zip");
        Path packB = packsDir.resolve("pack_beta.zip");
        writeZip(packA, validManifestJsonc("t2test:alpha", "alpha.bbmodel", "alpha_tex.png",
                "[\"minecraft:coal\", \"minecraft:charcoal\"]"),
                "alpha.bbmodel", minimalBbmodel("alpha_tex.png"),
                "textures/alpha_tex.png", pngA1);
        writeZip(packB, validManifestJsonc("t2test:beta", "beta.bbmodel", "beta_tex.png",
                "\"vanilla_furnace_fuel\""),
                "beta.bbmodel", minimalBbmodel("beta_tex.png"),
                "textures/beta_tex.png", pngB1);

        ReloadReport first = DefinitionManager.reloadWithReport(root, LOGGER);
        assertEquals(0, first.errors().size());
        assertEquals(2, first.loadedCount());
        var alpha = first.registry().get("t2test:alpha").orElseThrow();
        assertEquals("FlyMe Test", alpha.author());
        assertEquals("GPL-3.0-only", alpha.license());
        assertEquals(List.of("minecraft:coal", "minecraft:charcoal"), alpha.acceptedFuels());
        assertEquals(4, DefinitionManager.allPackAssets().size());
        assertTrue(DefinitionManager.allPackAssets().stream()
                .anyMatch(a -> PackAssetRef.KIND_TEXTURE.equals(a.ref().kind())
                        && "alpha_tex.png".equals(a.ref().fileName())));

        // 2) Corrupt alpha.zip while updating beta.zip -> alpha retains snapshot, beta updates
        Files.writeString(packA, "not-a-zip-archive", StandardCharsets.UTF_8);
        byte[] pngB2 = minimalPng(4, 4, (byte) 0x99);
        writeZip(packB, validManifestJsonc("t2test:beta", "beta.bbmodel", "beta_tex.png",
                "\"minecraft:blaze_rod\""),
                "beta.bbmodel", minimalBbmodel("beta_tex.png"),
                "textures/beta_tex.png", pngB2);

        ReloadReport second = DefinitionManager.reloadWithReport(root, LOGGER);
        assertEquals(1, second.errors().size());
        assertEquals(2, second.loadedCount());
        assertTrue(second.registry().contains("t2test:alpha"));
        assertEquals(List.of("minecraft:blaze_rod"),
                second.registry().get("t2test:beta").orElseThrow().acceptedFuels());

        // 3) Delete pack_beta.zip -> reload reports t2test:beta in removedDefIds
        Files.deleteIfExists(packB);
        ReloadReport third = DefinitionManager.reloadWithReport(root, LOGGER);
        assertEquals(Set.of("t2test:beta"), third.removedDefIds());
        assertFalse(third.registry().contains("t2test:beta"));
        assertTrue(third.registry().contains("t2test:alpha"));
    }

    @Test
    void rejectsPathTraversalAndMissingLicenseOrMaterials(@TempDir Path root) throws Exception {
        Path evilZip = root.resolve("evil.zip");
        Map<String, byte[]> evilEntries = new LinkedHashMap<>();
        evilEntries.put("../escape.txt", "pwnd".getBytes(StandardCharsets.UTF_8));
        evilEntries.put("vehicle.json", validManifestJsonc("t2test:evil", "e.bbmodel", "e.png",
                "\"vanilla_furnace_fuel\"").getBytes(StandardCharsets.UTF_8));
        writeRawZip(evilZip, evilEntries);
        var evilResult = PackZipLoader.loadZip(evilZip, LOGGER);
        assertFalse(evilResult.succeeded());

        Path missingMetaZip = root.resolve("missing_license.zip");
        writeZip(missingMetaZip, """
                {
                  "schema_version": 2,
                  "id": "t2test:no_license",
                  "type": "AIR",
                  "model": { "file": "n.bbmodel", "texture": "n.png" },
                  "research": { "levels": 1 },
                  "craft": { "materials": [ { "item": "minecraft:bamboo", "count": 4 } ] },
                  "repair": { "materials": [ { "item": "minecraft:bamboo", "count": 2 } ] },
                  "fuel_system": { "enabled": true, "accepted": "vanilla_furnace_fuel" }
                }
                """, "n.bbmodel", minimalBbmodel("n.png"), "textures/n.png", minimalPng(2, 2, (byte) 0x20));
        var metaResult = PackZipLoader.loadZip(missingMetaZip, LOGGER);
        assertFalse(metaResult.succeeded());
    }

    private static String validManifestJsonc(String id, String model, String texture, String acceptedFuelJson) {
        return """
                {
                  // JSONC pack manifest comment
                  "schema_version": 2,
                  "id": "%s",
                  "author": "FlyMe Test",
                  "license": "GPL-3.0-only",
                  "type": "AIR",
                  /* block comment */
                  "display": { "name": "Test %s" },
                  "model": { "file": "%s", "texture": "%s" },
                  "research": { "levels": 2 },
                  "craft": { "materials": [ { "item": "minecraft:bamboo", "count": 8 } ] },
                  "repair": { "materials": [ { "item": "minecraft:bamboo", "count": 4 } ] },
                  "fuel_system": { "enabled": true, "capacity": 100, "consumption": 1.0, "accepted": %s },
                }
                """.formatted(id, id, model, texture, acceptedFuelJson);
    }

    private static String minimalBbmodel(String textureName) {
        return """
                {
                  "meta": { "format_version": "4.5", "model_format": "free", "box_uv": false },
                  "resolution": { "width": 16, "height": 16 },
                  "elements": [],
                  "outliner": [],
                  "textures": [
                    { "uuid": "11111111-1111-1111-1111-111111111111", "id": "0", "name": "%s", "width": 4, "height": 4, "uv_width": 16, "uv_height": 16 }
                  ]
                }
                """.formatted(textureName);
    }

    private static void writeZip(Path zipPath, String jsonc, String modelName, String modelJson,
                                 String texEntry, byte[] pngBytes) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("vehicle.jsonc", jsonc.getBytes(StandardCharsets.UTF_8));
        entries.put(modelName, modelJson.getBytes(StandardCharsets.UTF_8));
        entries.put(texEntry, pngBytes);
        writeRawZip(zipPath, entries);
    }

    private static void writeRawZip(Path zipPath, Map<String, byte[]> entries) throws Exception {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath), StandardCharsets.UTF_8)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(entry.getValue());
                zos.closeEntry();
            }
        }
    }

    private static byte[] minimalPng(int width, int height, byte fill) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        ByteBuffer ihdr = ByteBuffer.allocate(13);
        ihdr.putInt(width).putInt(height).put((byte) 8).put((byte) 6).put((byte) 0).put((byte) 0).put((byte) 0);
        writeChunk(out, "IHDR", ihdr.array());

        byte[] raw = new byte[height * (1 + width * 4)];
        for (int y = 0; y < height; y++) {
            int row = y * (1 + width * 4);
            raw[row] = 0;
            for (int x = 0; x < width; x++) {
                int p = row + 1 + x * 4;
                raw[p] = fill;
                raw[p + 1] = fill;
                raw[p + 2] = fill;
                raw[p + 3] = (byte) 0xFF;
            }
        }
        Deflater deflater = new Deflater();
        deflater.setInput(raw);
        deflater.finish();
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        byte[] buf = new byte[256];
        while (!deflater.finished()) {
            compressed.write(buf, 0, deflater.deflate(buf));
        }
        deflater.end();
        writeChunk(out, "IDAT", compressed.toByteArray());
        writeChunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void writeChunk(ByteArrayOutputStream out, String type, byte[] data) throws Exception {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        out.write(ByteBuffer.allocate(4).putInt(data.length).array());
        out.write(typeBytes);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        out.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }
}
