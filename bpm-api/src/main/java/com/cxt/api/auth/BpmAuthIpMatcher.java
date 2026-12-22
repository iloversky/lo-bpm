package com.cxt.api.auth;

/**
 * 四期 Q-19：业务系统 IP 白名单匹配（支持逗号分隔、* 通配、IPv4 精确与 CIDR）。
 */
public final class BpmAuthIpMatcher {

    private BpmAuthIpMatcher() {
    }

    public static boolean matches(String whitelist, String clientIp) {
        if (whitelist == null || whitelist.trim().isEmpty()) {
            return true;
        }
        String ip = normalize(clientIp);
        boolean hasRule = false;
        for (String part : whitelist.split(",")) {
            String rule = part.trim();
            if (rule.isEmpty()) {
                continue;
            }
            hasRule = true;
            if ("*".equals(rule)) {
                return true;
            }
            if (ip == null) {
                continue;
            }
            if (rule.contains("/")) {
                if (matchesCidr(rule, ip)) {
                    return true;
                }
            } else if (normalize(rule) != null && normalize(rule).equals(ip)) {
                return true;
            }
        }
        return !hasRule;
    }

    private static boolean matchesCidr(String rule, String ip) {
        int slash = rule.indexOf('/');
        String base = rule.substring(0, slash).trim();
        int prefix;
        try {
            prefix = Integer.parseInt(rule.substring(slash + 1).trim());
        } catch (NumberFormatException e) {
            return false;
        }
        long baseLong = ipv4ToLong(base);
        long ipLong = ipv4ToLong(ip);
        if (baseLong < 0 || ipLong < 0 || prefix < 0 || prefix > 32) {
            return false;
        }
        if (prefix == 0) {
            return true;
        }
        long mask = 0xFFFFFFFFL << (32 - prefix) & 0xFFFFFFFFL;
        return (baseLong & mask) == (ipLong & mask);
    }

    private static long ipv4ToLong(String ip) {
        if (ip == null) {
            return -1;
        }
        String[] parts = ip.split("\\.");
        if (parts.length != 4) {
            return -1;
        }
        long result = 0;
        for (String p : parts) {
            try {
                int v = Integer.parseInt(p);
                if (v < 0 || v > 255) {
                    return -1;
                }
                result = (result << 8) | v;
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return result;
    }

    private static String normalize(String ip) {
        if (ip == null) {
            return null;
        }
        String trimmed = ip.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if ("0:0:0:0:0:0:0:1".equals(trimmed) || "::1".equals(trimmed) || "localhost".equalsIgnoreCase(trimmed)) {
            return "127.0.0.1";
        }
        if (trimmed.startsWith("::ffff:")) {
            return trimmed.substring("::ffff:".length());
        }
        return trimmed;
    }
}