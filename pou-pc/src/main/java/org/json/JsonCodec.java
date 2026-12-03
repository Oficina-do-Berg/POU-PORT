package org.json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal recursive-descent RFC 8259 JSON lexer/parser for Android {@code org.json.*}. */
final class JsonCodec {
    private final String src;
    private int pos;

    private JsonCodec(String src) {
        this.src = src;
    }

    static Object parseRoot(String json) throws JSONException {
        if (json == null) {
            throw new JSONException("JSON input is null");
        }
        JsonCodec p = new JsonCodec(json);
        p.skipWhitespace();
        if (p.pos < p.src.length() && p.src.charAt(p.pos) == '\uFEFF') {
            p.pos++;
            p.skipWhitespace();
        }
        Object val = p.readValue();
        p.skipWhitespace();
        if (p.pos != p.src.length()) {
            throw p.syntaxError("Unexpected trailing content at index " + p.pos);
        }
        return val;
    }

    static void appendEscapedString(StringBuilder out, String s) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    static void appendValue(StringBuilder out, Object value) throws JSONException {
        if (value == null || value == JSONObject.NULL) {
            out.append("null");
        } else if (value instanceof JSONObject obj) {
            out.append(obj.toString());
        } else if (value instanceof JSONArray arr) {
            out.append(arr.toString());
        } else if (value instanceof Boolean || value instanceof Byte || value instanceof Short
                || value instanceof Integer || value instanceof Long) {
            out.append(value);
        } else if (value instanceof Number n) {
            double d = n.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                throw new JSONException("JSON forbids non-finite numbers: " + n);
            }
            if (value instanceof Double && d == Math.rint(d) && !Double.toString(d).contains("E")
                    && d == (long) d && Math.abs(d) < 1e15) {
                // Keep integer look where appropriate only if input had no fraction? Wait: keep Double.toString like org.json
                out.append(Double.toString(d));
            } else {
                out.append(n);
            }
        } else {
            appendEscapedString(out, value.toString());
        }
    }

    private Object readValue() throws JSONException {
        skipWhitespace();
        if (pos >= src.length()) {
            throw syntaxError("Unexpected end of JSON");
        }
        char c = src.charAt(pos);
        return switch (c) {
            case '{' -> readObject();
            case '[' -> readArray();
            case '"' -> readString();
            case 't', 'f' -> readBoolean();
            case 'n' -> readNull();
            default -> {
                if (c == '-' || (c >= '0' && c <= '9')) {
                    yield readNumber();
                }
                throw syntaxError("Unexpected char '" + c + "' at index " + pos);
            }
        };
    }

    private Map<String, Object> readObject() throws JSONException {
        expect('{');
        Map<String, Object> map = new LinkedHashMap<>();
        skipWhitespace();
        if (peek('}')) {
            pos++;
            return map;
        }
        while (true) {
            skipWhitespace();
            if (!peek('"')) {
                throw syntaxError("Expected string key at index " + pos);
            }
            String key = readString();
            skipWhitespace();
            expect(':');
            Object val = readValue();
            map.put(key, val == null ? JSONObject.NULL : val);
            skipWhitespace();
            if (peek(',')) {
                pos++;
            } else if (peek('}')) {
                pos++;
                return map;
            } else {
                throw syntaxError("Expected ',' or '}' at index " + pos);
            }
        }
    }

    private List<Object> readArray() throws JSONException {
        expect('[');
        List<Object> list = new ArrayList<>();
        skipWhitespace();
        if (peek(']')) {
            pos++;
            return list;
        }
        while (true) {
            Object val = readValue();
            list.add(val == null ? JSONObject.NULL : val);
            skipWhitespace();
            if (peek(',')) {
                pos++;
            } else if (peek(']')) {
                pos++;
                return list;
            } else {
                throw syntaxError("Expected ',' or ']' at index " + pos);
            }
        }
    }

    private String readString() throws JSONException {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (pos < src.length()) {
            char c = src.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\\') {
                if (pos >= src.length()) {
                    throw syntaxError("Unterminated escape");
                }
                char esc = src.charAt(pos++);
                switch (esc) {
                    case '"', '\\', '/' -> sb.append(esc);
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (pos + 4 > src.length()) {
                            throw syntaxError("Invalid unicode escape");
                        }
                        String hex = src.substring(pos, pos + 4);
                        pos += 4;
                        try {
                            sb.append((char) Integer.parseInt(hex, 16));
                        } catch (NumberFormatException e) {
                            throw syntaxError("Invalid unicode hex: " + hex);
                        }
                    }
                    default -> throw syntaxError("Invalid escape \\" + esc);
                }
            } else {
                sb.append(c);
            }
        }
        throw syntaxError("Unterminated string");
    }

    private Boolean readBoolean() throws JSONException {
        if (src.startsWith("true", pos)) {
            pos += 4;
            return Boolean.TRUE;
        }
        if (src.startsWith("false", pos)) {
            pos += 5;
            return Boolean.FALSE;
        }
        throw syntaxError("Invalid boolean literal at index " + pos);
    }

    private Object readNull() throws JSONException {
        if (src.startsWith("null", pos)) {
            pos += 4;
            return JSONObject.NULL;
        }
        throw syntaxError("Invalid null literal at index " + pos);
    }

    private Number readNumber() throws JSONException {
        int start = pos;
        if (peek('-')) {
            pos++;
        }
        if (pos >= src.length() || !Character.isDigit(src.charAt(pos))) {
            throw syntaxError("Invalid number at index " + start);
        }
        if (src.charAt(pos) == '0') {
            pos++;
        } else {
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
        }
        boolean isFloat = false;
        if (pos < src.length() && src.charAt(pos) == '.') {
            isFloat = true;
            pos++;
            if (pos >= src.length() || !Character.isDigit(src.charAt(pos))) {
                throw syntaxError("Invalid fraction at index " + pos);
            }
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
        }
        if (pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
            isFloat = true;
            pos++;
            if (pos < src.length() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                pos++;
            }
            if (pos >= src.length() || !Character.isDigit(src.charAt(pos))) {
                throw syntaxError("Invalid exponent at index " + pos);
            }
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
        }
        String raw = src.substring(start, pos);
        try {
            if (isFloat) {
                return Double.parseDouble(raw);
            }
            long l = Long.parseLong(raw);
            if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                return (int) l;
            }
            return l;
        } catch (NumberFormatException e) {
            return Double.parseDouble(raw);
        }
    }

    private void skipWhitespace() {
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                pos++;
            } else {
                break;
            }
        }
    }

    private boolean peek(char expected) {
        return pos < src.length() && src.charAt(pos) == expected;
    }

    private void expect(char expected) throws JSONException {
        if (pos >= src.length() || src.charAt(pos) != expected) {
            throw syntaxError("Expected '" + expected + "' at index " + pos);
        }
        pos++;
    }

    private JSONException syntaxError(String msg) {
        return new JSONException(msg);
    }

    @SuppressWarnings("unchecked")
    static Object wrap(Object value) {
        if (value == null || value == JSONObject.NULL) {
            return JSONObject.NULL;
        }
        if (value instanceof JSONObject || value instanceof JSONArray) {
            return value;
        }
        if (value instanceof Map<?, ?> m) {
            JSONObject obj = new JSONObject();
            for (var e : m.entrySet()) {
                if (e.getKey() != null) {
                    obj.map.put(e.getKey().toString(), wrap(e.getValue()));
                }
            }
            return obj;
        }
        if (value instanceof List<?> l) {
            JSONArray arr = new JSONArray();
            for (Object item : l) {
                arr.list.add(wrap(item));
            }
            return arr;
        }
        return value;
    }
}
