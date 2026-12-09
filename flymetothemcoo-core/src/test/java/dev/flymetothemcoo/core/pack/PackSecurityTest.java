package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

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
}
