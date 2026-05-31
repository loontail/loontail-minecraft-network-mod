package com.loontail.network.fabric.client.ui.menu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;

import java.util.function.BooleanSupplier;

/**
 * A Minecraft-Bedrock-style on/off toggle row: a label on the left and a pill
 * switch on the right whose knob slides and whose track turns green when on.
 * Java Edition has no switch widget, so this is drawn with flat pixel fills
 * (corner-cut "rounded" pill, no smooth/web styling) to match the Minecraft GUI.
 */
public class ToggleSwitch extends PressableWidget {

    private final BooleanSupplier value;
    private final Runnable onToggle;

    public ToggleSwitch(int x, int y, int width, int height, Text label,
                        BooleanSupplier value, Runnable onToggle) {
        super(x, y, width, height, label);
        this.value = value;
        this.onToggle = onToggle;
    }

    @Override
    public void onPress() {
        onToggle.run();
    }

    @Override
    protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        boolean on = value.getAsBoolean();

        ctx.drawText(tr, getMessage(), getX() + 2, getY() + (getHeight() - tr.fontHeight) / 2 + 1,
                0xFF_FFFFFF, false);

        int tw = 26;
        int th = 14;
        int tx = getX() + getWidth() - tw - 2;
        int ty = getY() + (getHeight() - th) / 2;
        boolean hovered = isHovered();
        int track = on ? (hovered ? 0xFF_5CC463 : 0xFF_4CAF50) : (hovered ? 0xFF_6A6A6A : 0xFF_555555);
        int border = on ? 0xFF_2E7D32 : 0xFF_2A2A2A;
        pill(ctx, tx, ty, tw, th, border);
        pill(ctx, tx + 1, ty + 1, tw - 2, th - 2, track);

        int knob = th - 2;
        int kx = on ? tx + tw - knob - 1 : tx + 1;
        int ky = ty + 1;
        pill(ctx, kx, ky, knob, knob, 0xFF_202020);
        pill(ctx, kx + 1, ky + 1, knob - 2, knob - 2, 0xFF_F0F0F0);
    }

    /** A corner-cut "rounded" rectangle (pixel pill), no anti-aliasing. */
    private static void pill(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 2, y, x + w - 2, y + h, color);
        ctx.fill(x, y + 2, x + 2, y + h - 2, color);
        ctx.fill(x + w - 2, y + 2, x + w, y + h - 2, color);
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        appendDefaultNarrations(builder);
    }
}
