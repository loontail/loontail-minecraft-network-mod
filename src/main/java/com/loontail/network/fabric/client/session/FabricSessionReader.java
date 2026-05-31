package com.loontail.network.fabric.client.session;

import com.loontail.network.core.model.MinecraftSessionData;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

import java.util.Locale;
import java.util.UUID;

/**
 * Reads the safe subset of the current Minecraft session. The access token is
 * deliberately never read here — it must not leave the client.
 */
public final class FabricSessionReader {

    private FabricSessionReader() {
    }

    public static MinecraftSessionData read(MinecraftClient client) {
        Session session = client.getSession();
        String username = session.getUsername();
        UUID uuid = session.getUuidOrNull();
        String accountType = session.getAccountType() != null
                ? session.getAccountType().name().toLowerCase(Locale.ROOT)
                : null;
        String uuidString = uuid != null ? uuid.toString() : null;
        return new MinecraftSessionData(uuidString, username, accountType);
    }
}
