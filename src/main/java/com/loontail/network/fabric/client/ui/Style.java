package com.loontail.network.fabric.client.ui;

import com.loontail.network.core.model.NetworkStatus;

/**
 * Shared colours and sizes for the Minecraft Network UI, all in the classic
 * Minecraft GUI palette — a raised light-grey panel (highlight/shadow bevel)
 * with a recessed dark content area, vanilla-style status colours and the
 * vanilla font. Not a design system: no radii, no custom fonts, no glass.
 */
public final class Style {

    private Style() {
    }

    public static final int ROW_HEIGHT = 24;
    public static final int ROW_GAP = 2;
    public static final int AVATAR = 16;
    public static final int PAD = 6;

    // Raised panel (Minecraft GUI window background).
    public static final int PANEL_FILL = 0xFF_C6C6C6;
    public static final int PANEL_HL = 0xFF_FFFFFF;
    public static final int PANEL_SHADOW = 0xFF_545454;
    public static final int PANEL_OUTLINE = 0xFF_000000;

    // Recessed dark content area (inset slot/list background).
    public static final int INSET_FILL = 0xFF_2E2E2E;
    public static final int INSET_HL = 0xFF_6E6E6E;
    public static final int INSET_SHADOW = 0xFF_171717;

    // Rows on the dark inset.
    public static final int ROW_BG = 0x22_FFFFFF;
    public static final int ROW_HOVER = 0x44_FFFFFF;

    // Text.
    public static final int TEXT = 0xFF_FFFFFF;        // on dark inset
    public static final int TEXT_DARK = 0xFF_404040;   // on grey panel
    public static final int MUTED = 0xFF_A0A0A0;       // on dark inset
    public static final int MUTED_DARK = 0xFF_5A5A5A;  // on grey panel

    // Status (vanilla formatting-style colours).
    public static final int ONLINE = 0xFF_55FF55;
    public static final int IN_WORLD = 0xFF_FFAA00;
    public static final int JOINABLE = 0xFF_55FFFF;
    public static final int OFFLINE = 0xFF_808080;
    public static final int ALERT = 0xFF_FF5555;

    public static int status(NetworkStatus status) {
        return switch (status) {
            case ONLINE -> ONLINE;
            case IN_WORLD -> IN_WORLD;
            case JOINABLE -> JOINABLE;
            case OFFLINE -> OFFLINE;
        };
    }
}
