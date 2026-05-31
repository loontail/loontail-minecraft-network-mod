package com.loontail.network.fabric.client.ui.screen;

import com.loontail.network.fabric.client.ui.Style;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;

import java.util.function.Consumer;

/**
 * One entry in a windowed list. The screen draws the row body in
 * {@link #render} and registers any interactive controls in {@link #addWidgets}
 * (called only for rows currently in view). Rows can be variable height via
 * {@link #height} so cards can wrap text and stack buttons.
 */
public interface ListRow {

    void render(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, boolean hovered);

    default void addWidgets(Consumer<ClickableWidget> sink, int x, int y, int w, int h) {
    }

    /** The row's height for the given content width (default: one compact row). */
    default int height(TextRenderer tr, int w) {
        return Style.ROW_HEIGHT;
    }
}
