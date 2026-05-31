package com.loontail.network.core;

/**
 * Connection configuration for the network service.
 *
 * <p>The HTTP base URL drives the REST API; the WebSocket base URL is derived
 * from it ({@code http→ws}, {@code https→wss}) and used for signaling and
 * relay. The launcher may later inject a production URL here (see README).
 */
public final class NetworkConfig {

    public static final String DEFAULT_BASE_URL = "http://localhost:8080";
    public static final boolean DEFAULT_AUTO_OPEN_TO_LAN = true;
    public static final boolean DEFAULT_OPEN_TO_LAN_ALLOW_COMMANDS = false;

    private final String httpBaseUrl;
    private final String wsBaseUrl;
    private final String modVersion;
    private final boolean autoOpenToLan;
    private final boolean openToLanAllowCommands;

    public NetworkConfig(String httpBaseUrl, String modVersion,
                         boolean autoOpenToLan, boolean openToLanAllowCommands) {
        this.httpBaseUrl = stripTrailingSlash(httpBaseUrl);
        this.wsBaseUrl = deriveWebSocketUrl(this.httpBaseUrl);
        this.modVersion = modVersion;
        this.autoOpenToLan = autoOpenToLan;
        this.openToLanAllowCommands = openToLanAllowCommands;
    }

    public String httpBaseUrl() {
        return httpBaseUrl;
    }

    public String wsBaseUrl() {
        return wsBaseUrl;
    }

    public String modVersion() {
        return modVersion;
    }

    /** When true, singleplayer worlds are published to LAN automatically. */
    public boolean autoOpenToLan() {
        return autoOpenToLan;
    }

    /** Whether the auto-published LAN world allows commands (cheats). */
    public boolean openToLanAllowCommands() {
        return openToLanAllowCommands;
    }

    private static String stripTrailingSlash(String url) {
        if (url == null || url.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private static String deriveWebSocketUrl(String httpUrl) {
        if (httpUrl.startsWith("https://")) {
            return "wss://" + httpUrl.substring("https://".length());
        }
        if (httpUrl.startsWith("http://")) {
            return "ws://" + httpUrl.substring("http://".length());
        }
        return httpUrl;
    }
}
