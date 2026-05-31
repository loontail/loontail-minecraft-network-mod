package com.loontail.network.fabric.client.ui.menu;

/**
 * Geometry for the title/pause friends panel (kept in one place so both screens
 * size it identically). The vanilla menu buttons are left in their normal
 * positions, so only the panel needs shared sizing.
 */
public final class MenuLayout {

    public static final int PANEL_MARGIN = 8;
    public static final int PANEL_WIDTH = 230;

    private MenuLayout() {
    }

    public static int panelWidth(int screenW) {
        return Math.min(PANEL_WIDTH, Math.max(150, screenW / 3));
    }

    public static int panelHeight(int screenH) {
        return screenH - 2 * PANEL_MARGIN;
    }
}
