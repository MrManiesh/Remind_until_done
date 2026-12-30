package org.json;

import java.util.LinkedHashMap;
import java.util.Map;

public class JSONObject {
    private final Map<String, Object> map = new LinkedHashMap<>();

    public JSONObject() {}

    public JSONObject(String json) throws JSONException {
        Parser p = new Parser(json);
        JSONObject parsed = p.parseObject();
        map.putAll(parsed.map);
    }

    public JSONObject put(String key, Object value) {
        map.put(key, value);
        return this;
    }

    public JSONObject put(String key, int value) {
        map.put(key, value);
        return this;
    }

    public JSONObject put(String key, long value) {
        map.put(key, value);
        return this;
    }

    public JSONObject put(String key, boolean value) {
        map.put(key, value);
        return this;
    }

    public JSONObject optJSONObject(String key) {
        Object v = map.get(key);
        return (v instanceof JSONObject) ? (JSONObject) v : null;
    }

    public JSONArray optJSONArray(String key) {
        Object v = map.get(key);
        return (v instanceof JSONArray) ? (JSONArray) v : null;
    }

    public int optInt(String key, int fallback) {
        Object v = map.get(key);
        return (v instanceof Number) ? ((Number) v).intValue() : fallback;
    }

    public long optLong(String key, long fallback) {
        Object v = map.get(key);
        return (v instanceof Number) ? ((Number) v).longValue() : fallback;
    }

    public boolean optBoolean(String key, boolean fallback) {
        Object v = map.get(key);
        return (v instanceof Boolean) ? (Boolean) v : fallback;
    }

    public String optString(String key, String fallback) {
        Object v = map.get(key);
        return (v != null) ? String.valueOf(v) : fallback;
    }

    public String toString(int indentFactor) {
        return toJsonString(indentFactor, 0);
    }

    private String toJsonString(int indent, int depth) {
        if (map.isEmpty()) return "{}";
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(escape(e.getKey())).append("\":");
            sb.append(formatValue(e.getValue(), indent, depth + 1));
        }
        sb.append('}');
        return sb.toString();
    }

    static String formatValue(Object val, int indent, int depth) {
        if (val == null) return "null";
        if (val instanceof Number || val instanceof Boolean) return String.valueOf(val);
        if (val instanceof JSONObject) return ((JSONObject) val).toJsonString(indent, depth);
        if (val instanceof JSONArray) return ((JSONArray) val).toJsonString(indent, depth);
        return "\"" + escape(String.valueOf(val)) + "\"";
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static final class Parser {
        private final String s;
        private int pos;

        Parser(String s) {
            this.s = s;
        }

        private void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        JSONObject parseObject() throws JSONException {
            skipWs();
            if (pos >= s.length() || s.charAt(pos) != '{') throw new JSONException("Expected {");
            pos++;
            JSONObject obj = new JSONObject();
            skipWs();
            if (pos < s.length() && s.charAt(pos) == '}') {
                pos++;
                return obj;
            }
            while (pos < s.length()) {
                String key = parseString();
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != ':') throw new JSONException("Expected :");
                pos++;
                Object val = parseValue();
                obj.put(key, val);
                skipWs();
                if (pos < s.length() && s.charAt(pos) == ',') {
                    pos++;
                } else if (pos < s.length() && s.charAt(pos) == '}') {
                    pos++;
                    return obj;
                } else {
                    throw new JSONException("Expected , or } at " + pos);
                }
            }
            throw new JSONException("Unterminated object");
        }

        JSONArray parseArray() throws JSONException {
            pos++; // [
            JSONArray arr = new JSONArray();
            skipWs();
            if (pos < s.length() && s.charAt(pos) == ']') {
                pos++;
                return arr;
            }
            while (pos < s.length()) {
                arr.put(parseValue());
                skipWs();
                if (pos < s.length() && s.charAt(pos) == ',') {
                    pos++;
                } else if (pos < s.length() && s.charAt(pos) == ']') {
                    pos++;
                    return arr;
                } else {
                    throw new JSONException("Expected , or ] at " + pos);
                }
            }
            throw new JSONException("Unterminated array");
        }

        Object parseValue() throws JSONException {
            skipWs();
            if (pos >= s.length()) throw new JSONException("Unexpected EOF");
            char c = s.charAt(pos);
            if (c == '{') return parseObject();
            if (c == '[') return parseArray();
            if (c == '"') return parseString();
            if (s.startsWith("true", pos)) { pos += 4; return Boolean.TRUE; }
            if (s.startsWith("false", pos)) { pos += 5; return Boolean.FALSE; }
            if (s.startsWith("null", pos)) { pos += 4; return null; }
            int start = pos;
            while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '-' || s.charAt(pos) == '.')) {
                pos++;
            }
            String num = s.substring(start, pos);
            return num.contains(".") ? Double.parseDouble(num) : Long.parseLong(num);
        }

        String parseString() throws JSONException {
            skipWs();
            if (pos >= s.length() || s.charAt(pos) != '"') throw new JSONException("Expected \"");
            pos++;
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\' && pos < s.length()) {
                    char esc = s.charAt(pos++);
                    switch (esc) {
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        default: sb.append(esc); break;
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new JSONException("Unterminated string");
        }
    }
}
