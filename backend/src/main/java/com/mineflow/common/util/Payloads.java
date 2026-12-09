package com.mineflow.common.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds ordered maps that, unlike Map.of, accept null values (used for event and audit payloads).
 */
public final class Payloads {

    private Payloads() {
    }

    public static Map<String, Object> of(Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("Key/value pairs expected");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return map;
    }
}
