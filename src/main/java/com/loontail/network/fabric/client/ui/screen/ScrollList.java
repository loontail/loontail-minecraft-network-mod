package com.loontail.network.fabric.client.ui.screen;

import com.loontail.network.fabric.client.ui.Style;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A windowed list of variable-height rows. It shows as many whole rows as fit
 * and scrolls one row at a time (the owning screen re-inits on scroll, which
 * re-registers only the visible rows' widgets — keeping click handling correct
 * without manual clipping). Rendered with flat vanilla fills.
 */
public class ScrollList {

    private static final int GAP = Style.ROW_GAP;
    private static final int SCROLLBAR_W = 3;
    private static final int GUTTER = 6;

    private List<ListRow> rows = List.of();
    private int scrollIndex;

    private int x;
    private int top;
    private int bottom;
    private int rowWidth;
    private boolean overflow;
    private final List<int[]> visible = new ArrayList<>(); // {index, y, height}

    public void setRows(List<ListRow> rows) {
        this.rows = rows == null ? List.of() : rows;
    }

    public void reset() {
        scrollIndex = 0;
    }

    public void clear() {
        rows = List.of();
        scrollIndex = 0;
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    /** Position the visible rows' widgets and remember geometry for rendering. */
    public void layout(int x, int top, int bottom, int width, Consumer<ClickableWidget> sink) {
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        this.x = x;
        this.top = top;
        this.bottom = bottom;

        int avail = bottom - top;
        int totalH = 0;
        for (ListRow r : rows) {
            totalH += r.height(tr, width) + GAP;
        }
        this.overflow = totalH - GAP > avail;
        this.rowWidth = overflow ? width - GUTTER : width;

        scrollIndex = Math.max(0, Math.min(scrollIndex, maxStart(tr)));
        visible.clear();
        int y = top;
        for (int i = scrollIndex; i < rows.size(); i++) {
            ListRow r = rows.get(i);
            int rh = r.height(tr, rowWidth);
            if (y + rh > bottom && !visible.isEmpty()) {
                break;
            }
            visible.add(new int[]{i, y, rh});
            r.addWidgets(sink, x, y, rowWidth, rh);
            y += rh + GAP;
        }
    }

    /** The largest start index from which the remaining rows still fit. */
    private int maxStart(TextRenderer tr) {
        int avail = bottom - top;
        int used = 0;
        int start = rows.size();
        for (int i = rows.size() - 1; i >= 0; i--) {
            int rh = rows.get(i).height(tr, rowWidth);
            int add = rh + (used > 0 ? GAP : 0);
            if (used + add > avail) {
                break;
            }
            used += add;
            start = i;
        }
        return Math.max(0, start);
    }

    public void render(DrawContext ctx, TextRenderer tr, int mouseX, int mouseY) {
        for (int[] v : visible) {
            int i = v[0];
            int y = v[1];
            int h = v[2];
            boolean hovered = mouseX >= x && mouseX <= x + rowWidth && mouseY >= y && mouseY < y + h;
            rows.get(i).render(ctx, tr, x, y, rowWidth, h, hovered);
        }
        if (overflow) {
            int trackX = x + rowWidth + 2;
            int trackH = bottom - top;
            ctx.fill(trackX, top, trackX + SCROLLBAR_W, top + trackH, 0x60_000000);
            int maxStart = maxStart(tr);
            int thumbH = Math.max(12, trackH * visible.size() / Math.max(1, rows.size()));
            int thumbY = top + (maxStart == 0 ? 0 : (trackH - thumbH) * scrollIndex / maxStart);
            ctx.fill(trackX, thumbY, trackX + SCROLLBAR_W, thumbY + thumbH, 0x90_FFFFFF);
        }
    }

    /** Returns true when the scroll position changed (caller should re-init). */
    public boolean scroll(double amount) {
        if (!overflow) {
            return false;
        }
        int maxStart = maxStart(MinecraftClient.getInstance().textRenderer);
        int next = scrollIndex - (int) Math.signum(amount);
        next = Math.max(0, Math.min(next, maxStart));
        if (next != scrollIndex) {
            scrollIndex = next;
            return true;
        }
        return false;
    }
}
