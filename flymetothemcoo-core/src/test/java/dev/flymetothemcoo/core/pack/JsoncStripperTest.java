package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JsoncStripperTest {
    @Test
    void stripsLineBlockCommentsAndTrailingCommasPreservingStrings() {
        String jsonc = """
                {
                  // top line comment
                  "license": "GPL-3.0-only",
                  "url": "https://example.com//not-a-comment /* also literal */",
                  "note": "escaped quote \\" // still inside string",
                  /* multi-line
                     block comment */
                  "craft": {
                    "materials": [
                      { "item": "minecraft:bamboo", "count": 16, },
                    ],
                  },
                }
                """;
        String stripped = JsoncStripper.strip(jsonc);
        assertTrue(stripped.contains("\"https://example.com//not-a-comment /* also literal */\""));
        assertTrue(stripped.contains("\"escaped quote \\\" // still inside string\""));
        assertEquals(jsonc.lines().count(), stripped.lines().count());
        assertTrue(!stripped.contains("top line comment"));
        assertTrue(!stripped.contains("block comment"));
        assertTrue(!stripped.contains(",\n                  }"));
    }

    @Test
    void rejectsUnterminatedBlockComment() {
        assertThrows(IllegalArgumentException.class, () -> JsoncStripper.strip("{ /* unterminated }"));
    }
}
