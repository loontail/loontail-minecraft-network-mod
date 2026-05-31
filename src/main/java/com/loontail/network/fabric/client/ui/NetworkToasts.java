package com.loontail.network.fabric.client.ui;

import com.loontail.network.core.api.ApiException;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;

/**
 * Thin helper for showing the mod's toasts. Uses the vanilla {@link SystemToast}
 * so behaviour stays consistent across Minecraft versions.
 */
public final class NetworkToasts {

    private NetworkToasts() {
    }

    public static void show(MinecraftClient client, Text title, Text body) {
        if (client == null) {
            return;
        }
        SystemToast.add(client.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION, title, body);
    }

    /**
     * Show an error toast from a failed async call. Surfaces the service's own
     * message (e.g. "world is full", "invite has expired") when available,
     * falling back to a generic "service unavailable" for connectivity failures.
     */
    public static void showError(MinecraftClient client, Throwable error) {
        Text body = Text.translatable("loontail.network.error.unavailable");
        Throwable cause = (error != null && error.getCause() != null) ? error.getCause() : error;
        if (cause instanceof ApiException api && !api.isServiceUnavailable()) {
            String message = api.getMessage();
            if (message != null && !message.isBlank()) {
                body = Text.literal(message);
            }
        }
        show(client, Text.translatable("loontail.network.toast.error"), body);
    }
}
