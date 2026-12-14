package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Blockbench 5.0 split-outliner validation: top-level {@code groups[]} metadata must be accepted,
 * counted against the bone budget, coordinate-checked, and cross-checked with package textures.
 */
class PackModelValidator5Test {
    @Test
    void acceptsBlockbench50GroupsAndTheirOutlinerReferences() {
        PackModelValidator.Result result = PackModelValidator.validate(model50(
                "[{\"name\":\"body\",\"uuid\":\"bone-a\",\"origin\":[0,8,0],\"rotation\":[0,0,0]},"
                        + "{\"name\":\"wheel\",\"uuid\":\"bone-b\",\"origin\":[1,2,3],\"rotation\":[0,0,0]}]",
                "[{\"uuid\":\"bone-a\",\"isOpen\":true,\"children\":[{\"uuid\":\"bone-b\","
                        + "\"isOpen\":false,\"children\":[\"element-a\"]}]}]"), null);
        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
    }

    @Test
    void rejectsMoreThanTwoHundredFiftySixGroups() {
        StringBuilder groups = new StringBuilder("[");
        for (int i = 0; i < 257; i++) {
            if (i > 0) {
                groups.append(',');
            }
            groups.append("{\"name\":\"bone").append(i).append("\",\"uuid\":\"b").append(i)
                    .append("\",\"origin\":[0,0,0]}");
        }
        groups.append(']');
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PackModelValidator.validate(model50(groups.toString(), "[]"), null));
        assertTrue(error.getMessage().startsWith("MODEL_TOO_MANY_BONES"), error.getMessage());
    }

    @Test
    void rejectsOutOfRangeGroupCoordinates() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PackModelValidator.validate(model50(
                        "[{\"name\":\"body\",\"uuid\":\"bone-a\",\"origin\":[5000,0,0]}]",
                        "[{\"uuid\":\"bone-a\",\"children\":[\"element-a\"]}]"), null));
        assertTrue(error.getMessage().startsWith("MODEL_COORDINATE_OUT_OF_RANGE"), error.getMessage());
    }

    @Test
    void warnsWhenTextureNameHasNoPackagePng() {
        PackModelValidator.Result result = PackModelValidator.validate(
                model50("[{\"name\":\"body\",\"uuid\":\"bone-a\",\"origin\":[0,0,0]}]",
                        "[{\"uuid\":\"bone-a\",\"children\":[\"element-a\"]}]"),
                Set.of("other.png"));
        assertTrue(result.warnings().stream()
                        .anyMatch(warning -> warning.contains("event=model.texture_missing")
                                && warning.contains("tex.png")),
                result.warnings().toString());
    }

    @Test
    void warnsOutOfRangeFaceTextureIndexes() {
        String json = model50("[{\"name\":\"body\",\"uuid\":\"bone-a\",\"origin\":[0,0,0]}]",
                "[{\"uuid\":\"bone-a\",\"children\":[\"element-a\"]}]")
                .replace("\"texture\":0", "\"texture\":3");
        PackModelValidator.Result result = assertDoesNotThrow(
                () -> PackModelValidator.validate(json, null));
        assertTrue(result.warnings().stream()
                        .anyMatch(warning -> warning.contains("event=model.texture_index_invalid")),
                result.warnings().toString());
    }

    @Test
    void acceptsLegacyEmbeddedOutlinerAlongside50() {
        String legacy = """
                {
                  "meta": { "format_version": "4.10", "model_format": "free" },
                  "resolution": { "width": 16, "height": 16 },
                  "textures": [ { "uuid": "t", "id": "0", "name": "tex.png" } ],
                  "elements": [ { "type": "cube", "uuid": "e", "from": [0,0,0], "to": [1,1,1] } ],
                  "outliner": [ { "name": "root", "uuid": "b", "origin": [0,0,0],
                                  "children": ["e"] } ]
                }
                """;
        assertEquals(List.of(), PackModelValidator.validate(legacy).warnings());
    }

    private static String model50(String groups, String outliner) {
        return """
                {
                  "meta": { "format_version": "5.0", "model_format": "free", "box_uv": false },
                  "resolution": { "width": 16, "height": 16 },
                  "textures": [ { "uuid": "t", "id": "0", "name": "tex.png" } ],
                  "elements": [ { "type": "cube", "uuid": "element-a", "name": "cube",
                                  "origin": [0,0,0], "from": [0,0,0], "to": [16,16,16],
                                  "faces": {
                                    "north": {"texture":0,"uv":[0,0,16,16]},
                                    "east": {"texture":0,"uv":[0,0,16,16]},
                                    "south": {"texture":0,"uv":[0,0,16,16]},
                                    "west": {"texture":0,"uv":[0,0,16,16]},
                                    "up": {"texture":0,"uv":[0,0,16,16]},
                                    "down": {"texture":0,"uv":[0,0,16,16]}
                                  } } ],
                  "groups": %s,
                  "outliner": %s
                }
                """.formatted(groups, outliner);
    }
}
