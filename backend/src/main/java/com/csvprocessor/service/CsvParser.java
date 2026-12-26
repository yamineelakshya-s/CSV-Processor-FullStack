package com.csvprocessor.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Core Java CSV parser, JSON escaper, and CSV formatter.
 *
 * Why NOT just String.split(",")?
 * 1. `split(",")` breaks quoted fields containing commas like `"Patel, Priya"`.
 * 2. `split(",")` without `-1` drops trailing empty columns like `108,Nina,Developer,`.
 *
 * This character-by-character parser handles both accurately without needing
 * any external CSV library.
 */
public final class CsvParser {

    private CsvParser() {
    }

    /**
     * Result of parsing a single CSV line.
     */
    public record ParseResult(List<String> fields, boolean empty, boolean malformed, String errorMessage) {
    }

    /**
     * Parses a single CSV line respecting RFC-4180 style double quotes.
     * Preserves trailing empty columns (e.g. "101,John,Developer," -> 4 fields).
     */
    public static ParseResult parseLine(String rawLine) {
        if (rawLine == null || rawLine.trim().isEmpty()) {
            return new ParseResult(List.of(), true, false, null);
        }

        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean fieldStartedWithQuote = false;
        boolean malformed = false;
        String errorMessage = null;

        for (int i = 0; i < rawLine.length(); i++) {
            char ch = rawLine.charAt(i);

            if (inQuotes) {
                if (ch == '"') {
                    // Escaped double quote ("") inside a quoted field
                    if (i + 1 < rawLine.length() && rawLine.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                        // Check if non-whitespace garbage immediately follows closing quote before comma
                        int next = i + 1;
                        while (next < rawLine.length() && (rawLine.charAt(next) == ' ' || rawLine.charAt(next) == '\t')) {
                            next++;
                        }
                        if (next < rawLine.length() && rawLine.charAt(next) != ',') {
                            malformed = true;
                            errorMessage = "Unexpected character after closing quote.";
                        }
                    }
                } else {
                    current.append(ch);
                }
            } else {
                if (ch == ',') {
                    fields.add(current.toString());
                    current.setLength(0);
                    fieldStartedWithQuote = false;
                } else if (ch == '"' && current.toString().trim().isEmpty() && !fieldStartedWithQuote) {
                    current.setLength(0);
                    inQuotes = true;
                    fieldStartedWithQuote = true;
                } else if (ch == '"') {
                    malformed = true;
                    errorMessage = "Unexpected quote inside unquoted field.";
                    current.append(ch);
                } else {
                    current.append(ch);
                }
            }
        }

        if (inQuotes) {
            malformed = true;
            errorMessage = "Unclosed double quote in CSV row.";
        }

        // Always add the last field (even if empty, so trailing comma counts as a column)
        fields.add(current.toString());

        return new ParseResult(fields, false, malformed, errorMessage);
    }

    /**
     * Escapes special characters so a string can safely be placed inside JSON double quotes.
     * Matches the original internship report escaping (\ and ") plus control characters.
     */
    public static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    /**
     * Serializes a list of strings to a valid JSON array string, e.g. ["a","b","c"].
     */
    public static String toJsonStringArray(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append("\"").append(escapeJson(values.get(i))).append("\"");
        }
        sb.append("]");
        return sb.toString();
    }

    /**
     * Parses a JSON array of strings produced by {@link #toJsonStringArray(List)}
     * back into a Java List<String> (simple Core Java helper, no external library needed).
     */
    public static List<String> fromJsonStringArray(String json) {
        List<String> result = new ArrayList<>();
        if (json == null) {
            return result;
        }
        String trimmed = json.trim();
        if (trimmed.isEmpty() || trimmed.equals("[]")) {
            return result;
        }
        boolean inString = false;
        boolean escaping = false;
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (!inString) {
                if (c == '"') {
                    inString = true;
                    current.setLength(0);
                }
            } else {
                if (escaping) {
                    switch (c) {
                        case '"' -> current.append('"');
                        case '\\' -> current.append('\\');
                        case 'n' -> current.append('\n');
                        case 'r' -> current.append('\r');
                        case 't' -> current.append('\t');
                        case 'b' -> current.append('\b');
                        case 'f' -> current.append('\f');
                        case 'u' -> {
                            if (i + 4 < trimmed.length()) {
                                String hex = trimmed.substring(i + 1, i + 5);
                                current.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                            }
                        }
                        default -> current.append(c);
                    }
                    escaping = false;
                } else if (c == '\\') {
                    escaping = true;
                } else if (c == '"') {
                    result.add(current.toString());
                    inString = false;
                } else {
                    current.append(c);
                }
            }
        }
        return result;
    }

    /**
     * Escapes a single CSV cell for safe CSV file export.
     */
    public static String escapeCsvField(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    /**
     * Joins a list of values into a properly escaped CSV line.
     */
    public static String toCsvLine(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(escapeCsvField(values.get(i)));
        }
        return sb.toString();
    }

    /**
     * Removes a UTF-8 BOM if present at the start of the first line.
     */
    public static String stripBom(String text) {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
            return text.substring(1);
        }
        return text;
    }
}
