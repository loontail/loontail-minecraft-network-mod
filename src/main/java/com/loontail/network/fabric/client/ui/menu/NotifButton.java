package com.loontail.network.fabric.client.ui.menu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * The notifications button: a standard Minecraft button with a small bell icon
 * (flat pixels) and, when there are pending items, a red counter badge in the
 * corner showing how many arrived.
 */
public class NotifButton extends ButtonWidget {

    private final int count;

    public NotifButton(int x, int y, int width, int height, int count, PressAction onPress) {
        super(x, y, width, height, Text.empty(), onPress, DEFAULT_NARRATION_SUPPLIER);
        this.count = count;
    }

    @Override
    protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderWidget(ctx, mouseX, mouseY, delta);
        int cx = getX() + getWidth() / 2;
        int cy = getY() + getHeight() / 2;
        int c = 0xFF_383838;
        ctx.fill(cx - 1, cy - 5, cx + 1, cy - 4, c);   // top nub
        ctx.fill(cx - 2, cy - 4, cx + 2, cy - 1, c);   // upper bell
        ctx.fill(cx - 3, cy - 1, cx + 3, cy + 1, c);   // lower bell
        ctx.fill(cx - 4, cy + 1, cx + 4, cy + 2, c);   // rim
        ctx.fill(cx - 1, cy + 2, cx + 1, cy + 4, c);   // clapper

        if (count > 0) {
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;
            String label = count > 9 ? "9+" : Integer.toString(count);
            int bw = tr.getWidth(label) + 5;
            int bh = 9;
            int bx = getX() + getWidth() - bw + 2;
            int by = getY() - 3;
            GuiPanel.tile(ctx, bx, by, bw, bh, 0xFF_D03030);
            ctx.drawText(tr, label, bx + 3, by + 1, 0xFF_FFFFFF, false);
        }
    }
}
