package org.json;

import java.util.ArrayList;
import java.util.List;

public class JSONArray {
    final List<Object> items = new ArrayList<>();

    public JSONArray() {}

    public JSONArray put(Object value) {
        items.add(value);
        return this;
    }

    public int length() {
        return items.size();
    }

    public JSONObject getJSONObject(int index) throws JSONException {
        Object o = items.get(index);
        if (o instanceof JSONObject) return (JSONObject) o;
        throw new JSONException("Not a JSONObject at " + index);
    }

    String toJsonString(int indent, int depth) {
        if (items.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(JSONObject.formatValue(items.get(i), indent, depth + 1));
        }
        sb.append(']');
        return sb.toString();
    }
}
