package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackSecurityTest {
    @Test
    void rejectsPathTraversalAndUnsafeEntries() {
        assertEquals("textures/sky.png", PackSecurity.normalizeZipEntryPath("textures/sky.png/"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.normalizeZipEntryPath("../secret.txt"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.normalizeZipEntryPath("a/../b.json"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.normalizeZipEntryPath("/etc/passwd"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.normalizeZipEntryPath("C:\\win\\a.png"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.normalizeZipEntryPath("a/b/c/d/e/f/g.png"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.normalizeZipEntryPath("bad\0.png"));
    }

    @Test
    void validatesPngDimensionsAndRejectsCorruptOrOversizedImages() {
        byte[] valid = fakePngHeader(256, 256);
        PackSecurity.validatePngHeader(valid, PackSecurity.MAX_TEXTURE_DIMENSION);

        byte[] oversized = fakePngHeader(4096, 256);
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validatePngHeader(oversized, PackSecurity.MAX_TEXTURE_DIMENSION));

        byte[] invalidMagic = new byte[24];
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validatePngHeader(invalidMagic, PackSecurity.MAX_TEXTURE_DIMENSION));
    }

    @Test
    void computesAndValidatesSha256AndSanitizesNames() {
        String hash = PackSecurity.sha256Hex("flyme-t2-test");
        assertTrue(PackSecurity.isValidSha256(hash));
        assertFalse(PackSecurity.isValidSha256("not-a-hash"));
        assertEquals("sky_hopper.png", PackSecurity.sanitizeFileName("textures/SKY_HOPPER.PNG"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.sanitizeFileName(".."));
    }

    private static byte[] fakePngHeader(int w, int h) {
        ByteBuffer buf = ByteBuffer.allocate(24);
        buf.put(new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        buf.putInt(13);
        buf.put(new byte[] {'I', 'H', 'D', 'R'});
        buf.putInt(w);
        buf.putInt(h);
        return buf.array();
    }

    @Test
    void validatesArchiveNamespacesAndExecutableContent() {
        assertTrue(PackSecurity.isValidArchiveFileName("sky_pack.zip"));
        assertTrue(PackSecurity.isValidArchiveFileName("水滴.zip"));
        assertTrue(PackSecurity.isValidArchiveFileName("水滴-2.zip"));
        assertFalse(PackSecurity.isValidArchiveFileName("Sky Pack.zip"));
        assertFalse(PackSecurity.isValidArchiveFileName("水滴 样例.zip"));
        assertFalse(PackSecurity.isValidArchiveFileName("sky_pack.ZIP"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.validateArchiveFileName("../sky.zip"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.validateArchiveFileName("../水滴.zip"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.validateArchiveFileName("目录\\水滴.zip"));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.validateArchiveFileName("水滴\u202e.zip"));

        PackSecurity.validatePackId("example", false);
        PackSecurity.validatePackId("flymetothemcoo", true);
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.validatePackId("minecraft", true));
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validatePackId("flymetothemcoo", false));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.validatePackId("Bad ID", false));

        PackSecurity.validateDefinitionId("example:sky_hopper", "example", false);
        PackSecurity.validateDefinitionId("example:vehicles/sky_hopper", "example", false);
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validateDefinitionId("other:sky_hopper", "example", false));
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validateDefinitionId("example:../evil", "example", false));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.validateDefinitionId(
                "minecraft:boat", "minecraft", true));

        assertTrue(PackSecurity.isForbiddenExecutableEntry("META-INF/MANIFEST.MF"));
        assertTrue(PackSecurity.isForbiddenExecutableEntry("assets/evil.class"));
        assertTrue(PackSecurity.isForbiddenExecutableEntry("evil.jar"));
        assertTrue(PackSecurity.isForbiddenExecutableEntry("evil.DLL"));
        assertFalse(PackSecurity.isForbiddenExecutableEntry("models/sky.bbmodel"));
    }

    @Test
    void validatesJsonDepthAndBbmodelStructure() {
        assertEquals("{\"a\":1}", JsoncStripper.strip("\uFEFF{ /* c */ \"a\": 1, }").replace(" ", ""));
        assertThrows(IllegalArgumentException.class, () -> JsoncStripper.strip("{\"a\": \"unterminated}"));
        assertThrows(IllegalArgumentException.class,
                () -> StrictJson.parse("{\"a\":1,\"a\":2}", PackSecurity.MAX_VEHICLE_JSON_DEPTH));
        assertThrows(IllegalArgumentException.class,
                () -> StrictJson.parse("[[[[[[[[[[]]]]]]]]]]", 8));
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validateJsonDepth("[[[[[[[[[[]]]]]]]]]]", 8));

        PackModelValidator.Result accepted = PackModelValidator.validate(bbmodelJson("4.10", 4));
        assertTrue(accepted.warnings().isEmpty());
        PackModelValidator.Result compat = PackModelValidator.validate(bbmodelJson("4.5", 4));
        assertTrue(compat.warnings().stream().anyMatch(w -> w.contains("event=model.compat")));
        assertThrows(IllegalArgumentException.class,
                () -> PackModelValidator.validate(bbmodelJson("3.9", 4)));
        assertThrows(IllegalArgumentException.class,
                () -> PackModelValidator.validate(bbmodelJson("4.11", 4)));
        assertThrows(IllegalArgumentException.class, () -> PackModelValidator.validate("""
                { "meta": { "format_version": "4.10", "model_format": "free" },
                  "resolution": { "width": 16, "height": 16 },
                  "textures": [], "elements": [] }
                """));
        assertThrows(IllegalArgumentException.class,
                () -> PackModelValidator.validate(bbmodelJson("4.10", 3001)));
        PackModelValidator.Result dense = PackModelValidator.validate(bbmodelJson("4.10", 3000));
        assertTrue(dense.warnings().isEmpty());
    }

    @Test
    void validatesOggMagicAndNewHardLimits() {
        PackSecurity.validateOggHeader(new byte[] {'O', 'g', 'g', 'S', 0, 0, 0, 0});
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validateOggHeader(new byte[] {0, 0, 0, 0}));
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validateOggHeader(new byte[3]));
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validateOggHeader(null));
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.validateOggHeader(
                        new byte[(int) PackSecurity.MAX_SOUND_BYTES + 1]));

        assertEquals(1024L * 1024L, PackSecurity.MAX_SOUND_BYTES);
        assertEquals(8L * 1024L * 1024L, PackSecurity.MAX_PACK_SOUNDS_BYTES);
        assertEquals(64L * 1024L, PackSecurity.MAX_LIGHTS_BYTES);
        assertEquals(64, PackSecurity.MAX_LIGHTS_COUNT);
        assertEquals(4, PackSecurity.MAX_DOORS);
        assertEquals(8, PackSecurity.MAX_PROPELLER_BLURS);
        assertEquals(32, PackSecurity.MAX_TRANSLUCENT_PARTS);
        assertEquals(64, PackSecurity.MAX_SOUND_ASSETS);
        assertEquals(128, PackSecurity.MAX_ENTRIES);
        assertEquals(3000, PackSecurity.MAX_BBMODEL_FACES);
        assertEquals("lights/vehicle.json",
                PackSecurity.normalizePackAssetPath("LIGHTS/Vehicle.JSON", "lights/", ".json"));
        assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.normalizePackAssetPath("../lights/a.json", "lights/", ".json"));
    }

    @Test
    void accepts128ZipEntries(@TempDir Path root) throws Exception {
        Path zip = root.resolve("entries128.zip");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (int i = 0; i < 128; i++) {
            entries.put("f" + i + ".txt", new byte[] {1});
        }
        writeZip(zip, entries);
        assertEquals(128, PackSecurity.inspectZipArchive(zip).entries().size());
    }

    @Test
    void inspectsZipCentralDirectoryForSymlinksAndHardLimits(@TempDir Path root) throws Exception {
        Path symlinkZip = root.resolve("symlink.zip");
        Map<String, byte[]> symlinkEntries = new LinkedHashMap<>();
        symlinkEntries.put("link", "C:/Windows/system32".getBytes(StandardCharsets.UTF_8));
        writeZip(symlinkZip, symlinkEntries);
        patchExternalAttributes(symlinkZip, "link", 0xA1FF0000);
        IllegalArgumentException symlinkError = assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(symlinkZip));
        assertTrue(symlinkError.getMessage().contains("symbolic link"));

        Path executableZip = root.resolve("executable.zip");
        writeZip(executableZip, Map.of("META-INF/MANIFEST.MF",
                "Manifest-Version: 1.0".getBytes(StandardCharsets.UTF_8)));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(executableZip)).getMessage()
                .contains("EXECUTABLE_CONTENT_FORBIDDEN"));

        Path ratioZip = root.resolve("ratio.zip");
        writeZip(ratioZip, Map.of("big.txt", new byte[1024 * 1024]));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(ratioZip)).getMessage()
                .contains("COMPRESSION_RATIO_EXCEEDED"));

        Path countZip = root.resolve("count.zip");
        Map<String, byte[]> manyEntries = new LinkedHashMap<>();
        for (int i = 0; i < 129; i++) {
            manyEntries.put("f" + i + ".txt", new byte[] {1});
        }
        writeZip(countZip, manyEntries);
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(countZip)).getMessage()
                .contains("ARCHIVE_TOO_MANY_ENTRIES"));

        Path depthZip = root.resolve("depth.zip");
        writeZip(depthZip, Map.of("a/b/c/d/e/f/g.txt", new byte[] {1}));
        assertThrows(IllegalArgumentException.class, () -> PackSecurity.inspectZipArchive(depthZip));

        Path bigManifestZip = root.resolve("big_manifest.zip");
        writeZip(bigManifestZip, Map.of("manifest.json", new byte[70 * 1024]));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(bigManifestZip)).getMessage()
                .contains("PACK_FILE_TOO_LARGE"));

        Path bigModelZip = root.resolve("big_model.zip");
        writeZip(bigModelZip, Map.of("models/big.bbmodel", new byte[5 * 1024 * 1024]));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(bigModelZip)).getMessage()
                .contains("PACK_FILE_TOO_LARGE"));

        Path bigVehicleZip = root.resolve("big_vehicle.zip");
        writeZip(bigVehicleZip, Map.of("vehicle.json", new byte[513 * 1024]));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(bigVehicleZip)).getMessage()
                .contains("PACK_FILE_TOO_LARGE"));

        Path bigLangZip = root.resolve("big_lang.zip");
        writeZip(bigLangZip, Map.of("lang/zh_cn.json", new byte[65 * 1024]));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(bigLangZip)).getMessage()
                .contains("PACK_FILE_TOO_LARGE"));

        Path bigEntryZip = root.resolve("big_entry.zip");
        writeZip(bigEntryZip, Map.of("data.bin", new byte[9 * 1024 * 1024]));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(bigEntryZip)).getMessage()
                .contains("ZIP_ENTRY_TOO_LARGE"));

        Path bigTotalZip = root.resolve("big_total.zip");
        Map<String, byte[]> bigTotalEntries = new LinkedHashMap<>();
        for (int i = 0; i < 5; i++) {
            bigTotalEntries.put("blob" + i + ".bin", compressibleBytes(7 * 1024 * 1024));
        }
        writeZip(bigTotalZip, bigTotalEntries);
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(bigTotalZip)).getMessage()
                .contains("ARCHIVE_UNCOMPRESSED_TOO_LARGE"));
    }

    @Test
    void rejectsArchiveLargerThanSixteenMebibytes(@TempDir Path root) throws IOException {
        Path oversized = root.resolve("oversized.zip");
        Files.write(oversized, new byte[17 * 1024 * 1024]);
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> PackSecurity.inspectZipArchive(oversized)).getMessage()
                .contains("ARCHIVE_TOO_LARGE"));
    }

    private static byte[] compressibleBytes(int size) {
        byte[] block = new byte[1024];
        new java.util.Random(42L).nextBytes(block);
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) {
            data[i] = block[i % block.length];
        }
        return data;
    }

    private static String bbmodelJson(String formatVersion, int faces) {
        StringBuilder faceJson = new StringBuilder();
        for (int i = 0; i < faces; i++) {
            if (i > 0) {
                faceJson.append(',');
            }
            faceJson.append("\"f").append(i).append("\":{\"uv\":[0,0,0,0]}");
        }
        return """
                {
                  "meta": { "format_version": "%s", "model_format": "free" },
                  "resolution": { "width": 16, "height": 16 },
                  "textures": [ { "uuid": "11111111-1111-1111-1111-111111111111",
                                  "id": "0", "name": "sky.png" } ],
                  "elements": [ { "type": "cube", "from": [0,0,0], "to": [1,1,1],
                                  "faces": { %s } } ],
                  "outliner": []
                }
                """.formatted(formatVersion, faceJson);
    }

    private static void writeZip(Path zipPath, Map<String, byte[]> entries) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zipPath),
                StandardCharsets.UTF_8)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
    }

    private static void patchExternalAttributes(Path zipPath, String entryName, int attributes)
            throws IOException {
        byte[] zip = Files.readAllBytes(zipPath);
        int eocd = findEocd(zip);
        long centralOffset = readU32(zip, eocd + 16);
        int entries = readU16(zip, eocd + 10);
        int cursor = (int) centralOffset;
        for (int i = 0; i < entries; i++) {
            int nameLength = readU16(zip, cursor + 28);
            int extraLength = readU16(zip, cursor + 30);
            int commentLength = readU16(zip, cursor + 32);
            String name = new String(zip, cursor + 46, nameLength, StandardCharsets.UTF_8);
            if (entryName.equals(name)) {
                writeU32(zip, cursor + 38, attributes);
                break;
            }
            cursor += 46 + nameLength + extraLength + commentLength;
        }
        Files.write(zipPath, zip);
    }

    private static int findEocd(byte[] zip) {
        for (int i = zip.length - 22; i >= 0; i--) {
            if (readU32(zip, i) == 0x06054B50L) {
                return i;
            }
        }
        throw new IllegalStateException("EOCD not found");
    }

    private static int readU16(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | ((bytes[offset + 1] & 0xFF) << 8);
    }

    private static long readU32(byte[] bytes, int offset) {
        return ((long) (bytes[offset] & 0xFF))
                | ((long) (bytes[offset + 1] & 0xFF) << 8)
                | ((long) (bytes[offset + 2] & 0xFF) << 16)
                | ((long) (bytes[offset + 3] & 0xFF) << 24);
    }

    private static void writeU32(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) value;
        bytes[offset + 1] = (byte) (value >>> 8);
        bytes[offset + 2] = (byte) (value >>> 16);
        bytes[offset + 3] = (byte) (value >>> 24);
    }
}
