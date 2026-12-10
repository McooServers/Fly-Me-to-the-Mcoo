package dev.flymetothemcoo.core.pack;

/**
 * Finite-state JSONC stripper: removes {@code //} line comments, {@code /* ... *\/} block comments
 * (preserving newlines), and trailing commas outside string literals without altering string
 * contents.
 */
public final class JsoncStripper {
    private JsoncStripper() {
    }

    public static String strip(String input) {
        if (input == null) {
            throw new IllegalArgumentException("JSONC input must not be null");
        }
        String withoutBom = input.startsWith("\uFEFF") ? input.substring(1) : input;
        StringBuilder withoutComments = stripComments(withoutBom);
        return stripTrailingCommas(withoutComments);
    }

    private static StringBuilder stripComments(String input) {
        StringBuilder out = new StringBuilder(input.length());
        int n = input.length();
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < n; i++) {
            char c = input.charAt(i);
            if (inString) {
                out.append(c);
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
                out.append(c);
                continue;
            }
            if (c == '/' && i + 1 < n) {
                char next = input.charAt(i + 1);
                if (next == '/') {
                    i += 2;
                    while (i < n && input.charAt(i) != '\n') {
                        i++;
                    }
                    if (i < n) {
                        out.append('\n');
                    }
                    continue;
                }
                if (next == '*') {
                    i += 2;
                    boolean closed = false;
                    while (i < n) {
                        char bc = input.charAt(i);
                        if (bc == '\n') {
                            out.append('\n');
                        } else if (bc == '*' && i + 1 < n && input.charAt(i + 1) == '/') {
                            i++;
                            closed = true;
                            break;
                        }
                        i++;
                    }
                    if (!closed) {
                        throw new IllegalArgumentException("Unterminated block comment in JSONC");
                    }
                    continue;
                }
            }
            out.append(c);
        }
        if (inString) {
            throw new IllegalArgumentException("Unterminated string literal in JSONC");
        }
        return out;
    }

    private static String stripTrailingCommas(CharSequence input) {
        StringBuilder out = new StringBuilder(input.length());
        int n = input.length();
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < n; i++) {
            char c = input.charAt(i);
            if (inString) {
                out.append(c);
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
                out.append(c);
                continue;
            }
            if (c == ',') {
                int j = i + 1;
                while (j < n && Character.isWhitespace(input.charAt(j))) {
                    j++;
                }
                if (j < n && (input.charAt(j) == '}' || input.charAt(j) == ']')) {
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
