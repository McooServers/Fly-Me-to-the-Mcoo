package dev.flymetothemcoo.core.pack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Strict, dependency-free JSON parser used only for pack validation (duplicate keys, depth,
 * {@code .bbmodel} structure). It does not replace the adapter's Gson DTO mapping.
 */
public final class StrictJson {
    private StrictJson() {
    }

    public static Object parse(String json, int maxDepth) {
        if (json == null) {
            throw new IllegalArgumentException("JSON input must not be null");
        }
        Parser parser = new Parser(json, maxDepth);
        Object value = parser.parseValue(0);
        parser.skipWhitespace();
        if (!parser.atEnd()) {
            throw parser.error("TRAILING_CHARACTERS");
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> requireObject(Object value, String what) {
        if (!(value instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("JSON_TYPE_INVALID: " + what + " must be an object");
        }
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> requireArray(Object value, String what) {
        if (!(value instanceof List<?>)) {
            throw new IllegalArgumentException("JSON_TYPE_INVALID: " + what + " must be an array");
        }
        return (List<Object>) value;
    }

    private static final class Parser {
        private final String text;
        private final int maxDepth;
        private int index;

        private Parser(String text, int maxDepth) {
            this.text = text;
            this.maxDepth = maxDepth;
        }

        private Object parseValue(int depth) {
            if (depth > maxDepth) {
                throw error("JSON_DEPTH_EXCEEDED: max " + maxDepth);
            }
            skipWhitespace();
            if (atEnd()) {
                throw error("UNEXPECTED_END");
            }
            char c = text.charAt(index);
            return switch (c) {
                case '{' -> parseObject(depth);
                case '[' -> parseArray(depth);
                case '"' -> parseString();
                case 't' -> parseLiteral("true", Boolean.TRUE);
                case 'f' -> parseLiteral("false", Boolean.FALSE);
                case 'n' -> parseLiteral("null", null);
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        yield parseNumber();
                    }
                    throw error("UNEXPECTED_CHARACTER");
                }
            };
        }

        private Map<String, Object> parseObject(int depth) {
            index++;
            Map<String, Object> result = new LinkedHashMap<>();
            skipWhitespace();
            if (consume('}')) {
                return result;
            }
            while (true) {
                skipWhitespace();
                if (atEnd() || text.charAt(index) != '"') {
                    throw error("OBJECT_KEY_EXPECTED");
                }
                String key = parseString();
                skipWhitespace();
                if (!consume(':')) {
                    throw error("COLON_EXPECTED");
                }
                Object value = parseValue(depth + 1);
                if (result.containsKey(key)) {
                    throw error("DUPLICATE_JSON_KEY: " + key);
                }
                result.put(key, value);
                skipWhitespace();
                if (consume('}')) {
                    return result;
                }
                if (!consume(',')) {
                    throw error("OBJECT_COMMA_EXPECTED");
                }
            }
        }

        private List<Object> parseArray(int depth) {
            index++;
            List<Object> result = new ArrayList<>();
            skipWhitespace();
            if (consume(']')) {
                return result;
            }
            while (true) {
                result.add(parseValue(depth + 1));
                skipWhitespace();
                if (consume(']')) {
                    return result;
                }
                if (!consume(',')) {
                    throw error("ARRAY_COMMA_EXPECTED");
                }
            }
        }

        private String parseString() {
            if (!consume('"')) {
                throw error("STRING_EXPECTED");
            }
            StringBuilder builder = new StringBuilder();
            while (!atEnd()) {
                char c = text.charAt(index++);
                if (c == '"') {
                    return builder.toString();
                }
                if (c == '\\') {
                    if (atEnd()) {
                        throw error("UNTERMINATED_STRING");
                    }
                    char escape = text.charAt(index++);
                    switch (escape) {
                        case '"' -> builder.append('"');
                        case '\\' -> builder.append('\\');
                        case '/' -> builder.append('/');
                        case 'b' -> builder.append('\b');
                        case 'f' -> builder.append('\f');
                        case 'n' -> builder.append('\n');
                        case 'r' -> builder.append('\r');
                        case 't' -> builder.append('\t');
                        case 'u' -> {
                            if (index + 4 > text.length()) {
                                throw error("INVALID_UNICODE_ESCAPE");
                            }
                            String hex = text.substring(index, index + 4);
                            try {
                                builder.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException exception) {
                                throw new IllegalArgumentException("INVALID_UNICODE_ESCAPE: " + hex, exception);
                            }
                            index += 4;
                        }
                        default -> throw error("INVALID_ESCAPE");
                    }
                } else {
                    if (c < 0x20) {
                        throw error("CONTROL_CHARACTER_IN_STRING");
                    }
                    builder.append(c);
                }
            }
            throw error("UNTERMINATED_STRING");
        }

        private Double parseNumber() {
            int start = index;
            if (consume('-')) {
                if (atEnd()) {
                    throw error("INVALID_NUMBER");
                }
            }
            if (consume('0')) {
                // no leading zeroes allowed
            } else {
                if (atEnd() || text.charAt(index) < '1' || text.charAt(index) > '9') {
                    throw error("INVALID_NUMBER");
                }
                while (!atEnd() && Character.isDigit(text.charAt(index))) {
                    index++;
                }
            }
            if (consume('.')) {
                if (atEnd() || !Character.isDigit(text.charAt(index))) {
                    throw error("INVALID_NUMBER");
                }
                while (!atEnd() && Character.isDigit(text.charAt(index))) {
                    index++;
                }
            }
            if (!atEnd() && (text.charAt(index) == 'e' || text.charAt(index) == 'E')) {
                index++;
                if (!atEnd() && (text.charAt(index) == '+' || text.charAt(index) == '-')) {
                    index++;
                }
                if (atEnd() || !Character.isDigit(text.charAt(index))) {
                    throw error("INVALID_NUMBER");
                }
                while (!atEnd() && Character.isDigit(text.charAt(index))) {
                    index++;
                }
            }
            try {
                return Double.valueOf(text.substring(start, index));
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("INVALID_NUMBER", exception);
            }
        }

        private Object parseLiteral(String literal, Object value) {
            if (!text.startsWith(literal, index)) {
                throw error("INVALID_LITERAL");
            }
            index += literal.length();
            return value;
        }

        private boolean consume(char expected) {
            if (!atEnd() && text.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void skipWhitespace() {
            while (!atEnd()) {
                char c = text.charAt(index);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    index++;
                } else {
                    return;
                }
            }
        }

        private boolean atEnd() {
            return index >= text.length();
        }

        private IllegalArgumentException error(String code) {
            return new IllegalArgumentException(code + " at offset " + index);
        }
    }
}