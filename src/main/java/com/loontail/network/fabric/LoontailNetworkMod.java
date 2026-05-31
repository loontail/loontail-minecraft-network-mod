package com.loontail.network.fabric;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common (both-sides) entrypoint. The Loontail Minecraft Network is a
 * client-only social mod, so this does little beyond announcing itself; all
 * real wiring happens in the client entrypoint.
 */
public class LoontailNetworkMod implements ModInitializer {

    public static final String MOD_ID = "loontail_minecraft_network";
    public static final Logger LOGGER = LoggerFactory.getLogger("Loontail Minecraft Network");

    @Override
    public void onInitialize() {
        LOGGER.info("Loontail Minecraft Network initializing");
    }
}
