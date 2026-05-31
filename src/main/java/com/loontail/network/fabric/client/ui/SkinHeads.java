package com.loontail.network.fabric.client.ui;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Draws player skin faces, using the vanilla skin provider and
 * {@link PlayerSkinDrawer}. Suppliers are cached per UUID so drawing never
 * blocks (the default skin shows until the real texture is fetched). Unknown
 * players fall back to the vanilla default skin face.
 */
public final class SkinHeads {

    private static final Map<UUID, Supplier<SkinTextures>> CACHE = new ConcurrentHashMap<>();

    private SkinHeads() {
    }

    private static Supplier<SkinTextures> supplier(UUID id, String name) {
        return CACHE.computeIfAbsent(id, key ->
                MinecraftClient.getInstance().getSkinProvider()
                        .getSkinTexturesSupplier(new GameProfile(key, name == null ? "" : name)));
    }

    /** Draw a {@code size}×{@code size} skin face for the given player. */
    public static void draw(DrawContext ctx, int x, int y, int size, UUID id, String name) {
        SkinTextures skin = id == null ? DefaultSkinHelper.getSteve() : supplier(id, name).get();
        PlayerSkinDrawer.draw(ctx, skin, x, y, size);
    }

    /** Draw a skin face from a string UUID, falling back to the default skin. */
    public static void draw(DrawContext ctx, int x, int y, int size, String uuid, String name) {
        draw(ctx, x, y, size, parse(uuid), name);
    }

    /** Draw the local player's own skin face. */
    public static void drawSelf(DrawContext ctx, int x, int y, int size) {
        GameProfile profile = MinecraftClient.getInstance().getGameProfile();
        SkinTextures skin = MinecraftClient.getInstance().getSkinProvider().getSkinTextures(profile);
        PlayerSkinDrawer.draw(ctx, skin, x, y, size);
    }

    private static UUID parse(String uuid) {
        if (uuid == null || uuid.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(uuid);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
