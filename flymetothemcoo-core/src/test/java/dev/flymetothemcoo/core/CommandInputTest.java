package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CommandInputTest {
    @Test
    void unwrapQuotesTrimsAndStripsMatchingPair() {
        assertEquals("example:biplane", CommandInput.unwrapQuotes("  example:biplane  "));
        assertEquals("example:biplane", CommandInput.unwrapQuotes("\"example:biplane\""));
        assertEquals("example:biplane", CommandInput.unwrapQuotes("'example:biplane'"));
        assertEquals("example:biplane", CommandInput.unwrapQuotes("  \"example:biplane\"  "));
    }

    @Test
    void unwrapQuotesLeavesUnpairedOrInnerQuotesAlone() {
        assertEquals("\"example:biplane", CommandInput.unwrapQuotes("\"example:biplane"));
        assertEquals("example:\"biplane", CommandInput.unwrapQuotes("example:\"biplane"));
        assertEquals("'example:biplane\"", CommandInput.unwrapQuotes("'example:biplane\""));
        assertEquals("", CommandInput.unwrapQuotes(null));
        assertEquals("", CommandInput.unwrapQuotes("  "));
    }

    @Test
    void resolveDefinitionIdAddsNamespaceOnlyWhenMissing() {
        assertEquals("flymetothemcoo:biplane",
                CommandInput.resolveDefinitionId("biplane", "flymetothemcoo"));
        assertEquals("example:biplane",
                CommandInput.resolveDefinitionId("example:biplane", "flymetothemcoo"));
        assertEquals("example:biplane",
                CommandInput.resolveDefinitionId("\"example:biplane\"", "flymetothemcoo"));
    }
}