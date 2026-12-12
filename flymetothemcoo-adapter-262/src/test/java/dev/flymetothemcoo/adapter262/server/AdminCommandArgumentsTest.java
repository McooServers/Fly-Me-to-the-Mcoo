package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import org.junit.jupiter.api.Test;

/**
 * Parsing-level regression for the admin command ID arguments: Brigadier's quoted-string
 * argument rejects an unquoted {@code :}, which made {@code /flymetothemcoo give @s
 * example_biplane:biplane} fail before the command ran. Greedy strings accept it and the
 * quotes stay an optional alternative.
 */
class AdminCommandArgumentsTest {
    private static final String UNQUOTED = "give example_biplane:biplane";
    private static final String QUOTED = "give \"example_biplane:biplane\"";

    @Test
    void greedyStringAcceptsNamespacedDefinitionIdWithoutQuotes() throws Exception {
        var parsed = dispatcherWithGreedy().parse(UNQUOTED, new Object());
        assertEquals("example_biplane:biplane", StringArgumentType.getString(
                parsed.getContext().build(UNQUOTED), "defId"));
    }

    @Test
    void greedyStringStillAcceptsQuotedDefinitionId() throws Exception {
        var parsed = dispatcherWithGreedy().parse(QUOTED, new Object());
        assertEquals("\"example_biplane:biplane\"", StringArgumentType.getString(
                parsed.getContext().build(QUOTED), "defId"));
    }

    @Test
    void quotedStringArgumentRejectsUnquotedColon() {
        CommandDispatcher<Object> dispatcher = new CommandDispatcher<>();
        dispatcher.register(LiteralArgumentBuilder.<Object>literal("give")
                .then(RequiredArgumentBuilder.<Object, String>argument(
                                "defId", StringArgumentType.string())
                        .executes(context -> 1)));
        assertFalse(dispatcher.parse(UNQUOTED, new Object()).getExceptions().isEmpty(),
                "Brigadier quoted-string must reject an unquoted ':' in " + UNQUOTED);
    }

    private static CommandDispatcher<Object> dispatcherWithGreedy() {
        CommandDispatcher<Object> dispatcher = new CommandDispatcher<>();
        dispatcher.register(LiteralArgumentBuilder.<Object>literal("give")
                .then(RequiredArgumentBuilder.<Object, String>argument(
                                "defId", StringArgumentType.greedyString())
                        .executes(context -> 1)));
        return dispatcher;
    }
}