package com.cxt.api.event;

import java.util.Date;
import java.util.Map;

/**
 * B-05 Map 结果读取工具。
 */
public final class BpmEventMaps {
    private BpmEventMaps() {
    }

    public static String str(Map<String, Object> map, String key) {
        if (map == null) {
            return null;
        }
        Object v = map.get(key);
        return v == null ? null : String.valueOf(v);
    }

    public static String str(Map<String, Object> map, String key, String defaultValue) {
        String v = str(map, key);
        return v == null || v.trim().isEmpty() ? defaultValue : v;
    }

    public static Integer intVal(Map<String, Object> map, String key, Integer defaultValue) {
        if (map == null) {
            return defaultValue;
        }
        Object v = map.get(key);
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        if (v != null) {
            try {
                return Integer.valueOf(String.valueOf(v));
            } catch (NumberFormatException ignore) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    public static Date date(Map<String, Object> map, String key) {
        if (map == null) {
            return null;
        }
        Object v = map.get(key);
        if (v instanceof Date) {
            return (Date) v;
        }
        if (v instanceof Number) {
            return new Date(((Number) v).longValue());
        }
        return null;
    }

    public static boolean isTrue(Object v) {
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof Number) {
            return ((Number) v).intValue() == 1;
        }
        return v != null && ("true".equalsIgnoreCase(String.valueOf(v)) || "1".equals(String.valueOf(v)));
    }
}