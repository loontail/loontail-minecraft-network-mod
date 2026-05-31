package com.loontail.network.fabric.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.loontail.network.core.NetworkConfig;
import com.loontail.network.fabric.LoontailNetworkMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Resolves the network service base URL, in order:
 * <ol>
 *   <li>system property {@code loontail.network.serviceUrl};</li>
 *   <li>environment variable {@code LOONTAIL_NETWORK_SERVICE_URL};</li>
 *   <li>{@code config/loontail_minecraft_network.json} ({@code serviceUrl});</li>
 *   <li>the built-in default ({@code http://localhost:8080}).</li>
 * </ol>
 * The launcher can drive any of these (see README).
 */
public final class NetworkConfigLoader {

    private static final String CONFIG_FILE = "loontail_minecraft_network.json";
    private static final Gson GSON = new Gson();

    private NetworkConfigLoader() {
    }

    public static NetworkConfig load() {
        JsonObject file = readConfigFile();

        String url = fromSystemProperty();
        if (url == null) {
            url = fromEnvironment();
        }
        if (url == null && file != null && file.has("serviceUrl")) {
            url = blankToNull(file.get("serviceUrl").getAsString());
        }
        if (url == null || url.isBlank()) {
            url = NetworkConfig.DEFAULT_BASE_URL;
        }

        boolean autoOpenToLan = boolOrDefault(file, "autoOpenToLan",
                NetworkConfig.DEFAULT_AUTO_OPEN_TO_LAN);
        boolean allowCommands = boolOrDefault(file, "openToLanAllowCommands",
                NetworkConfig.DEFAULT_OPEN_TO_LAN_ALLOW_COMMANDS);

        if (file == null) {
            writeDefaultConfig(url, autoOpenToLan, allowCommands);
        }
        return new NetworkConfig(url, modVersion(), autoOpenToLan, allowCommands);
    }

    private static String fromSystemProperty() {
        return blankToNull(System.getProperty("loontail.network.serviceUrl"));
    }

    private static String fromEnvironment() {
        return blankToNull(System.getenv("LOONTAIL_NETWORK_SERVICE_URL"));
    }

    private static JsonObject readConfigFile() {
        Path path = configPath();
        if (!Files.exists(path)) {
            return null;
        }
        try {
            String content = Files.readString(path, StandardCharsets.UTF_8);
            return GSON.fromJson(content, JsonObject.class);
        } catch (IOException | RuntimeException ex) {
            LoontailNetworkMod.LOGGER.warn("Failed to read {}: {}", CONFIG_FILE, ex.toString());
            return null;
        }
    }

    private static boolean boolOrDefault(JsonObject json, String key, boolean fallback) {
        if (json != null && json.has(key)) {
            try {
                return json.get(key).getAsBoolean();
            } catch (RuntimeException ignored) {
                // Malformed value: fall back to the default below.
            }
        }
        return fallback;
    }

    private static void writeDefaultConfig(String url, boolean autoOpenToLan, boolean allowCommands) {
        Path path = configPath();
        if (Files.exists(path)) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("serviceUrl", url);
        json.addProperty("autoOpenToLan", autoOpenToLan);
        json.addProperty("openToLanAllowCommands", allowCommands);
        try {
            Files.writeString(path, GSON.toJson(json) + System.lineSeparator(),
                    StandardCharsets.UTF_8);
        } catch (IOException ex) {
            LoontailNetworkMod.LOGGER.warn("Failed to write default {}: {}", CONFIG_FILE,
                    ex.toString());
        }
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE);
    }

    private static String modVersion() {
        return FabricLoader.getInstance()
                .getModContainer(LoontailNetworkMod.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("0.0.0");
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
