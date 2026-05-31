package com.loontail.network.fabric.client;

import com.loontail.network.core.MainThreadExecutor;
import net.minecraft.client.MinecraftClient;

/**
 * Runs work on the Minecraft client thread, so core callbacks can touch the UI
 * safely.
 */
public class FabricMainThreadExecutor implements MainThreadExecutor {

    @Override
    public void execute(Runnable command) {
        MinecraftClient.getInstance().execute(command);
    }
}
