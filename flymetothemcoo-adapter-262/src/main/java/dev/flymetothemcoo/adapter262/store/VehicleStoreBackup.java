package dev.flymetothemcoo.adapter262.store;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Rotates the previous {@code vehicles.dat} to {@code vehicles.dat.bak} once per server session.
 *
 * <p>The rotation runs before {@code SavedData} is loaded for the first time, so the backup always
 * contains the last complete on-disk save instead of a file the current session may already have
 * overwritten. Failures are logged and never block server startup or the store itself.</p>
 */
public final class VehicleStoreBackup {
    private static final Logger LOGGER =
            LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/store");

    private final Set<Path> attempted = new HashSet<>();

    /**
     * Copies a non-empty regular data file to its sibling {@code .bak} at most once per instance.
     *
     * @param dataFile world save file (for example {@code data/flymetothemcoo/vehicles.dat})
     * @return true when a backup copy was actually written
     */
    public boolean rotateOnce(Path dataFile) {
        if (dataFile == null) {
            return false;
        }
        Path normalized = dataFile.toAbsolutePath().normalize();
        if (!attempted.add(normalized)) {
            return false;
        }
        Path temporary = null;
        try {
            if (!Files.isRegularFile(normalized) || Files.size(normalized) <= 0L) {
                return false;
            }
            Path backup = normalized.resolveSibling(normalized.getFileName() + ".bak");
            temporary = backup.resolveSibling(backup.getFileName() + ".tmp");
            Files.copy(normalized, temporary, StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(temporary, backup, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            LOGGER.info("event=store.backup_rotated path={}", backup);
            return true;
        } catch (IOException | SecurityException exception) {
            LOGGER.warn("event=store.backup_failed path={} error={}", dataFile,
                    exception.toString());
            return false;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // A failed cleanup must not mask the original copy/move result.
                }
            }
        }
    }
}
