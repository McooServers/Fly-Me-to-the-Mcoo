package dev.flymetothemcoo.adapter262.store;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VehicleStoreBackupTest {
    @TempDir
    Path tempDir;

    @BeforeAll
    static void bootstrapGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void rotatesExistingNonEmptyFile() throws IOException {
        Path data = tempDir.resolve("vehicles.dat");
        byte[] content = "previous-save".getBytes(StandardCharsets.UTF_8);
        Files.write(data, content);

        VehicleStoreBackup backup = new VehicleStoreBackup();
        assertTrue(backup.rotateOnce(data));
        Path backupFile = tempDir.resolve("vehicles.dat.bak");
        assertTrue(Files.isRegularFile(backupFile));
        assertArrayEquals(content, Files.readAllBytes(backupFile));
    }

    @Test
    void secondCallInSameSessionDoesNotOverwriteBackup() throws IOException {
        Path data = tempDir.resolve("vehicles.dat");
        Files.writeString(data, "first");

        VehicleStoreBackup backup = new VehicleStoreBackup();
        assertTrue(backup.rotateOnce(data));
        Files.writeString(data, "second");
        assertFalse(backup.rotateOnce(data));
        assertEquals("first", Files.readString(tempDir.resolve("vehicles.dat.bak")));
    }

    @Test
    void missingOrEmptyFileIsSkipped() throws IOException {
        VehicleStoreBackup backup = new VehicleStoreBackup();
        Path missing = tempDir.resolve("missing.dat");
        assertFalse(backup.rotateOnce(missing));
        assertFalse(Files.exists(tempDir.resolve("missing.dat.bak")));

        Path empty = tempDir.resolve("empty.dat");
        Files.createFile(empty);
        assertFalse(backup.rotateOnce(empty));
        assertFalse(Files.exists(tempDir.resolve("empty.dat.bak")));
    }

    @Test
    void resolveStoreFileUsesMc262DimensionStorageFolder() throws IOException {
        Path worldRoot = tempDir.resolve("world");
        Path data = VehicleStoreManager.resolveStoreFile(worldRoot, Level.OVERWORLD);

        assertEquals(worldRoot.resolve(
                "dimensions/minecraft/overworld/data/flymetothemcoo/vehicles.dat"), data);

        Files.createDirectories(data.getParent());
        Files.writeString(data, "prior-session");
        assertTrue(new VehicleStoreBackup().rotateOnce(data));

        Path backup = data.resolveSibling("vehicles.dat.bak");
        assertTrue(Files.isRegularFile(backup));
        assertEquals("prior-session", Files.readString(backup));
    }

    @Test
    void newSessionCanRotateAgain() throws IOException {
        Path data = tempDir.resolve("vehicles.dat");
        Files.writeString(data, "session-one");
        assertTrue(new VehicleStoreBackup().rotateOnce(data));

        Files.writeString(data, "session-two");
        assertTrue(new VehicleStoreBackup().rotateOnce(data));
        assertEquals("session-two", Files.readString(tempDir.resolve("vehicles.dat.bak")));
    }
}
