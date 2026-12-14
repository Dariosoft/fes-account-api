package com.friendlyeshop.account.util;

public final class UrlUtils {
    private UrlUtils() {
    }

    public static String join(String base, String path) {
        String normalizedBase = base == null ? "" : base.strip();
        String normalizedPath = path == null ? "" : path.strip();
        while (normalizedBase.endsWith("/")) {
            normalizedBase = normalizedBase.substring(0, normalizedBase.length() - 1);
        }
        if (!normalizedPath.isEmpty() && !normalizedPath.startsWith("/")) {
            normalizedPath = "/" + normalizedPath;
        }
        return normalizedBase + normalizedPath;
    }
}
