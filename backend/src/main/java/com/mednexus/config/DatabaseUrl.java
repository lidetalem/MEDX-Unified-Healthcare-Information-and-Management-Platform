package com.mednexus.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Turns a postgresql://user:password@host/db link (Neon, Render) into Spring settings. */
public final class DatabaseUrl {

    private DatabaseUrl() {}

    public static void apply(String url) {
        if (url == null || url.isBlank()) return;
        URI uri = URI.create(url.trim());
        String jdbc = "jdbc:postgresql://" + uri.getHost()
                + (uri.getPort() == -1 ? "" : ":" + uri.getPort())
                + uri.getRawPath()
                // channel_binding is a libpq option that the Java driver does not use
                + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery().replace("&channel_binding=require", ""));
        System.setProperty("spring.datasource.url", jdbc);
        String info = uri.getRawUserInfo();
        if (info != null) {
            String[] parts = info.split(":", 2);
            System.setProperty("spring.datasource.username", decode(parts[0]));
            if (parts.length == 2) System.setProperty("spring.datasource.password", decode(parts[1]));
        }
    }

    private static String decode(String value) {
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
