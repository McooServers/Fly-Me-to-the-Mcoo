package dev.flymetothemcoo.adapter262.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Regression guard: the client command tree must never reuse the server administration root,
 * otherwise Brigadier resolves the root locally and server subcommands never reach the network.
 */
class ClientCommandRootTest {
    private static final String SOURCE =
            "src/client/java/dev/flymetothemcoo/adapter262/client/FlyMeToTheMcooClient.java";
    private static final Pattern ROOT_CONSTANT =
            Pattern.compile("CLIENT_COMMAND_ROOT\\s*=\\s*\"([^\"]+)\"");

    @Test
    void clientRootIsDedicatedFmtmLiteral() throws IOException {
        String text = Files.readString(locate(SOURCE), StandardCharsets.UTF_8);
        Matcher matcher = ROOT_CONSTANT.matcher(text);
        assertTrue(matcher.find(), "FlyMeToTheMcooClient must declare CLIENT_COMMAND_ROOT");
        assertEquals("fmtm", matcher.group(1));
        assertNotEquals(FlyMeToTheMcoo.MOD_ID, matcher.group(1),
                "the client command root must differ from the server root /" + FlyMeToTheMcoo.MOD_ID);
    }

    @Test
    void clientRegistrationUsesConstantAndNotServerRoot() throws IOException {
        String text = Files.readString(locate(SOURCE), StandardCharsets.UTF_8);
        assertTrue(text.contains("ClientCommands.literal(CLIENT_COMMAND_ROOT)"),
                "the client tree must be registered from CLIENT_COMMAND_ROOT");
        assertFalse(text.contains("ClientCommands.literal(FlyMeToTheMcoo.MOD_ID)"),
                "the client tree must not register the server root literal");
        assertTrue(text.contains("\"garage\"") && text.contains("\"mouseflight\"")
                        && text.contains("\"hud\""),
                "client subcommands must stay served by the dedicated root");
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