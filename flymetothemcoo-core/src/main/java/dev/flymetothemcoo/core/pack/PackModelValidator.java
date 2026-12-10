package dev.flymetothemcoo.core.pack;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java structural validator for Blockbench {@code .bbmodel} files
 * ({@code VEHICLE_PACK_SPEC.md} §4.3.1 / §5.1).
 */
public final class PackModelValidator {
    private PackModelValidator() {
    }

    public record Result(List<String> warnings) {
        public Result {
            warnings = warnings == null ? List.of() : List.copyOf(warnings);
        }
    }

    public static Result validate(String bbmodelJson) {
        String input = bbmodelJson != null && bbmodelJson.startsWith("\uFEFF")
                ? bbmodelJson.substring(1) : bbmodelJson;
        Object parsed = StrictJson.parse(input, PackSecurity.MAX_VEHICLE_JSON_DEPTH);
        Map<String, Object> root = StrictJson.requireObject(parsed, "bbmodel root");
        List<String> warnings = new ArrayList<>();

        Map<String, Object> meta = requireObject(root, "meta");
        String formatVersion = requireString(meta, "format_version", "meta.format_version");
        validateFormatVersion(formatVersion, warnings);
        String modelFormat = requireString(meta, "model_format", "meta.model_format");
        if (!"free".equals(modelFormat)) {
            throw new IllegalArgumentException("MODEL_INVALID: meta.model_format must be \"free\"");
        }

        Map<String, Object> resolution = requireObject(root, "resolution");
        double width = requireNumber(resolution, "width", "resolution.width");
        double height = requireNumber(resolution, "height", "resolution.height");
        if (width <= 0 || height <= 0 || width > 4096 || height > 4096) {
            throw new IllegalArgumentException("MODEL_INVALID: resolution out of bounds");
        }

        List<Object> textures = requireArray(root, "textures");
        for (int i = 0; i < textures.size(); i++) {
            Map<String, Object> texture = StrictJson.requireObject(textures.get(i), "textures[" + i + "]");
            requireString(texture, "uuid", "textures[" + i + "].uuid");
            requireString(texture, "id", "textures[" + i + "].id");
            requireString(texture, "name", "textures[" + i + "].name");
        }

        List<Object> elements = requireArray(root, "elements");
        if (elements.size() > PackSecurity.MAX_BBMODEL_ELEMENTS) {
            throw new IllegalArgumentException("MODEL_TOO_MANY_ELEMENTS: " + elements.size());
        }
        int totalFaces = 0;
        for (int i = 0; i < elements.size(); i++) {
            Map<String, Object> element = StrictJson.requireObject(elements.get(i), "elements[" + i + "]");
            Object type = element.get("type");
            String typeName = type instanceof String text ? text : "";
            if (!"cube".equals(typeName) && !"mesh".equals(typeName)) {
                warnings.add("event=model.unknown_element type=" + typeName);
            } else {
                Object faces = element.get("faces");
                if (faces instanceof Map<?, ?> faceMap) {
                    totalFaces += faceMap.size();
                }
            }
            checkCoordinates(element, "elements[" + i + "]");
        }
        if (totalFaces > PackSecurity.MAX_BBMODEL_FACES) {
            throw new IllegalArgumentException("MODEL_TOO_MANY_FACES: " + totalFaces);
        }

        List<Object> outliner = requireArray(root, "outliner");
        int bones = countBones(outliner);
        if (bones > PackSecurity.MAX_BBMODEL_BONES) {
            throw new IllegalArgumentException("MODEL_TOO_MANY_BONES: " + bones);
        }

        Object animations = root.get("animations");
        if (animations != null) {
            StrictJson.requireArray(animations, "animations");
        }
        return new Result(warnings);
    }

    private static void validateFormatVersion(String formatVersion, List<String> warnings) {
        int[] parsed = parseFormatVersion(formatVersion);
        int[] minimum = parseFormatVersion(FlyMeToTheMcoo.MIN_MODEL_FORMAT);
        int[] maximum = parseFormatVersion(FlyMeToTheMcoo.MAX_MODEL_FORMAT);
        if (compare(parsed, minimum) < 0 || compare(parsed, maximum) > 0) {
            throw new IllegalArgumentException("FORMAT_UNSUPPORTED: " + formatVersion);
        }
        int[] compatUpper = {4, 8};
        if (compare(parsed, compatUpper) <= 0) {
            warnings.add("event=model.compat format=" + formatVersion);
        }
    }

    private static int[] parseFormatVersion(String value) {
        if (value == null) {
            throw new IllegalArgumentException("FORMAT_UNSUPPORTED: missing format_version");
        }
        String[] parts = value.trim().split("\\.");
        if (parts.length < 2) {
            throw new IllegalArgumentException("FORMAT_UNSUPPORTED: " + value);
        }
        try {
            return new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("FORMAT_UNSUPPORTED: " + value, exception);
        }
    }

    private static int compare(int[] left, int[] right) {
        if (left[0] != right[0]) {
            return Integer.compare(left[0], right[0]);
        }
        return Integer.compare(left[1], right[1]);
    }

    private static int countBones(List<Object> outliner) {
        int count = 0;
        for (Object entry : outliner) {
            if (entry instanceof Map<?, ?> bone) {
                count++;
                Object children = bone.get("children");
                if (children instanceof List<?> childList) {
                    List<Object> childObjects = new ArrayList<>(childList);
                    count += countBones(childObjects);
                }
            }
        }
        return count;
    }

    private static void checkCoordinates(Object value, String path) {
        if (value instanceof Number number) {
            double coordinate = number.doubleValue();
            if (!Double.isFinite(coordinate) || Math.abs(coordinate) > PackSecurity.MAX_BBMODEL_COORDINATE) {
                throw new IllegalArgumentException("MODEL_COORDINATE_OUT_OF_RANGE: " + path);
            }
        } else if (value instanceof List<?> list) {
            for (Object child : list) {
                checkCoordinates(child, path);
            }
        } else if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                checkCoordinates(entry.getValue(), path);
            }
        }
    }

    private static Map<String, Object> requireObject(Map<String, Object> root, String key) {
        Object value = root.get(key);
        if (value == null) {
            throw new IllegalArgumentException("MODEL_MISSING_SECTION: " + key);
        }
        return StrictJson.requireObject(value, key);
    }

    private static List<Object> requireArray(Map<String, Object> root, String key) {
        Object value = root.get(key);
        if (value == null) {
            throw new IllegalArgumentException("MODEL_MISSING_SECTION: " + key);
        }
        return StrictJson.requireArray(value, key);
    }

    private static String requireString(Map<String, Object> object, String key, String path) {
        Object value = object.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException("MODEL_INVALID: " + path + " must be a non-empty string");
        }
        return text;
    }

    private static double requireNumber(Map<String, Object> object, String key, String path) {
        Object value = object.get(key);
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException("MODEL_INVALID: " + path + " must be a number");
        }
        return number.doubleValue();
    }
}