package dev.flymetothemcoo.adapter262.client.hiore;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Guards that optional HiOre support never imports the HiOre library directly. */
class HiOreIsolationTest {
    @Test
    void hiOreSupportHasNoDevHioreImports() throws IOException {
        Path source = locate("src/client/java/dev/flymetothemcoo/adapter262/client/hiore/"
                + "HiOreSupport.java");
        String text = Files.readString(source, StandardCharsets.UTF_8);
        assertFalse(text.lines().map(String::strip)
                        .anyMatch(line -> line.startsWith("import dev.hiore.")),
                "HiOreSupport must never import dev.hiore.* so it loads without HiOre");
    }

    private static Path locate(String relative) {
        Path direct = Path.of(relative);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path nested = Path.of("flymetothemcoo-adapter-262").resolve(relative);
        assertTrue(Files.isRegularFile(nested), "source not found: " + relative);
        return nested;
    }
}
