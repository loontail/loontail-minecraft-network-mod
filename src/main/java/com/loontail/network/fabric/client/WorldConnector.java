package com.loontail.network.fabric.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;

/**
 * Direct-connects Minecraft to a local relay tunnel endpoint
 * ({@code 127.0.0.1:<port>}). The guest tunnel forwards that connection to the
 * friend's world through the network service relay.
 *
 * <p>NOTE: {@link ConnectScreen#connect} is Minecraft-version sensitive. This
 * targets 1.21.4; if you bump the Minecraft version, double-check the signature.
 */
public final class WorldConnector {

    private WorldConnector() {
    }

    public static void connect(MinecraftClient client, int port) {
        String addressText = "127.0.0.1:" + port;
        ServerAddress address = ServerAddress.parse(addressText);
        ServerInfo info = new ServerInfo("Loontail Network", addressText, ServerInfo.ServerType.OTHER);
        ConnectScreen.connect(new TitleScreen(), client, address, info, false, null);
    }
}
