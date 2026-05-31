package com.loontail.network.fabric.client.ui.menu;

import com.loontail.network.fabric.client.ui.Style;
import net.minecraft.client.gui.DrawContext;

/**
 * Minecraft-style GUI surfaces with flat fills and pixel-rounded (2px
 * corner-cut) corners like the vanilla inventory window — no custom fonts,
 * sprites or smooth/web rounding. A single clean {@link #box} primitive draws a
 * rounded rectangle with one consistent 1px border (so corners never double up):
 * <ul>
 *   <li>{@link #window} — raised light-grey panel with a subtle bevel;</li>
 *   <li>{@link #inset} — recessed dark content area;</li>
 *   <li>{@link #tile} — a rounded fill (no border) for list rows.</li>
 * </ul>
 */
public final class GuiPanel {

    private GuiPanel() {
    }

    public static void window(DrawContext ctx, int x, int y, int w, int h) {
        box(ctx, x, y, w, h, Style.PANEL_FILL, Style.PANEL_OUTLINE);
        ctx.fill(x + 2, y + 1, x + w - 2, y + 2, Style.PANEL_HL);
        ctx.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, Style.PANEL_SHADOW);
    }

    public static void inset(DrawContext ctx, int x, int y, int w, int h) {
        box(ctx, x, y, w, h, Style.INSET_FILL, Style.INSET_SHADOW);
    }

    /** A rounded fill (2px corner cut), no border — for list rows. */
    public static void tile(DrawContext ctx, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        ctx.fill(x + 2, y, x + w - 2, y + h, color);
        ctx.fill(x, y + 2, x + 2, y + h - 2, color);
        ctx.fill(x + w - 2, y + 2, x + w, y + h - 2, color);
    }

    /** A clean rounded rectangle with a 1px border and fill (no corner doubling). */
    public static void box(DrawContext ctx, int x, int y, int w, int h, int fill, int border) {
        if (w <= 0 || h <= 0) {
            return;
        }
        // 1px rounded border ring.
        ctx.fill(x + 2, y, x + w - 2, y + 1, border);
        ctx.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
        ctx.fill(x, y + 2, x + 1, y + h - 2, border);
        ctx.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
        ctx.fill(x + 1, y + 1, x + 2, y + 2, border);
        ctx.fill(x + w - 2, y + 1, x + w - 1, y + 2, border);
        ctx.fill(x + 1, y + h - 2, x + 2, y + h - 1, border);
        ctx.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, border);
        // Interior fill, inset 1px (rounded).
        ctx.fill(x + 2, y + 1, x + w - 2, y + h - 1, fill);
        ctx.fill(x + 1, y + 2, x + 2, y + h - 2, fill);
        ctx.fill(x + w - 2, y + 2, x + w - 1, y + h - 2, fill);
    }
}
