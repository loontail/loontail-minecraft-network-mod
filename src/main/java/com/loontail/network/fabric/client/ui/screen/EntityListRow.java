package com.loontail.network.fabric.client.ui.screen;

import com.loontail.network.fabric.client.ui.SkinHeads;
import com.loontail.network.fabric.client.ui.Style;
import com.loontail.network.fabric.client.ui.menu.GuiPanel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A list row showing a player/entity with right-aligned vanilla action buttons.
 * Two layouts:
 * <ul>
 *   <li>compact (default) — avatar, name + optional subtitle/status, buttons on
 *       the right; one fixed-height line (used for friends/players);</li>
 *   <li>{@link #card() card} — avatar + name on top, the message wrapped across
 *       the full width, and the buttons on their own row below; height adapts to
 *       the wrapped text (used for notification cards so nothing is truncated).</li>
 * </ul>
 */
public class EntityListRow implements ListRow {

    private record Action(Text label, boolean enabled, Text tooltip, Runnable onClick) {
    }

    private static final int BTN_H = 16;
    private static final int AV = Style.AVATAR;

    private final String name;
    private final String subtitle;
    private final Text badge;
    private final int badgeColor;
    private final List<Action> actions = new ArrayList<>();
    private String avatarUuid;
    private boolean card;

    public EntityListRow(String name, String subtitle, Text badge, int badgeColor) {
        this.name = name;
        this.subtitle = subtitle;
        this.badge = badge;
        this.badgeColor = badgeColor;
    }

    public EntityListRow avatar(String minecraftUuid) {
        this.avatarUuid = minecraftUuid;
        return this;
    }

    /** Render as a notification card (wrapped message + buttons below). */
    public EntityListRow card() {
        this.card = true;
        return this;
    }

    public EntityListRow action(Text label, boolean enabled, Text tooltip, Runnable onClick) {
        actions.add(new Action(label, enabled, tooltip, onClick));
        return this;
    }

    private int actionWidth(Action action) {
        int textW = MinecraftClient.getInstance().textRenderer.getWidth(action.label());
        return Math.max(36, textW + 10);
    }

    private int reservedRight() {
        if (actions.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (Action action : actions) {
            total += actionWidth(action) + 4;
        }
        return total + 6;
    }

    private static final int PAD = 8;
    private static final int BTN_GAP = 4;

    @Override
    public int height(TextRenderer tr, int w) {
        if (!card) {
            return Style.ROW_HEIGHT;
        }
        int rows = actions.isEmpty() ? 0 : flowRows(w - 2 * PAD).size();
        int buttonsH = rows == 0 ? 0 : rows * BTN_H + (rows - 1) * BTN_GAP;
        return cardButtonsTop(tr, w) + buttonsH + PAD;
    }

    /** Y-offset from the card top where the action buttons begin. */
    private int cardButtonsTop(TextRenderer tr, int w) {
        int msgH = subtitle == null || subtitle.isEmpty()
                ? 0 : tr.getWrappedLinesHeight(Text.literal(subtitle), w - 2 * PAD);
        return PAD + AV + (msgH > 0 ? msgH + 2 : 0) + (actions.isEmpty() ? 0 : 4);
    }

    /** Group the buttons into rows that fit within {@code contentW} (in order). */
    private List<List<Action>> flowRows(int contentW) {
        List<List<Action>> rows = new ArrayList<>();
        List<Action> current = new ArrayList<>();
        int rowW = 0;
        for (Action a : actions) {
            int aw = actionWidth(a);
            if (!current.isEmpty() && rowW + BTN_GAP + aw > contentW) {
                rows.add(current);
                current = new ArrayList<>();
                rowW = 0;
            }
            rowW += (current.isEmpty() ? 0 : BTN_GAP) + aw;
            current.add(a);
        }
        if (!current.isEmpty()) {
            rows.add(current);
        }
        return rows;
    }

    @Override
    public void render(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, boolean hovered) {
        GuiPanel.tile(ctx, x, y, w, h, hovered ? Style.ROW_HOVER : Style.ROW_BG);
        if (card) {
            renderCard(ctx, tr, x, y, w);
        } else {
            renderCompact(ctx, tr, x, y, w, h);
        }
    }

    private void renderCard(DrawContext ctx, TextRenderer tr, int x, int y, int w) {
        SkinHeads.draw(ctx, x + PAD, y + PAD, AV, avatarUuid, name);
        int tx = x + PAD + AV + 8;
        int nameY = y + PAD + (AV - tr.fontHeight) / 2;
        int nameRight = x + w - PAD;
        if (badge != null) {
            int bx = x + w - PAD - tr.getWidth(badge);
            ctx.drawText(tr, badge, bx, nameY, badgeColor, true);
            nameRight = bx - 6;
        }
        ctx.drawText(tr, tr.trimToWidth(name, Math.max(0, nameRight - tx)), tx, nameY, Style.TEXT, true);
        if (subtitle != null && !subtitle.isEmpty()) {
            int ly = y + PAD + AV + 1;
            for (OrderedText line : tr.wrapLines(Text.literal(subtitle), w - 2 * PAD)) {
                ctx.drawText(tr, line, x + PAD, ly, Style.MUTED, true);
                ly += tr.fontHeight + 1;
            }
        }
    }

    private void renderCompact(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h) {
        int ax = x + 4;
        int ay = y + (h - AV) / 2;
        SkinHeads.draw(ctx, ax, ay, AV, avatarUuid, name);

        int textX = ax + AV + 6;
        int reserved = reservedRight();
        int badgeX = x + w - reserved - 4;
        if (badge != null) {
            int badgeW = tr.getWidth(badge);
            badgeX = x + w - reserved - badgeW - 6;
            ctx.drawText(tr, badge, badgeX, y + (h - tr.fontHeight) / 2 + 1, badgeColor, true);
        }
        int nameMax = Math.max(0, badgeX - textX - 4);
        if (subtitle != null && !subtitle.isEmpty()) {
            ctx.drawText(tr, tr.trimToWidth(name, nameMax), textX, y + 4, Style.TEXT, true);
            ctx.drawText(tr, tr.trimToWidth(subtitle, nameMax), textX, y + 14, Style.MUTED, true);
        } else {
            ctx.drawText(tr, tr.trimToWidth(name, nameMax), textX,
                    y + (h - tr.fontHeight) / 2 + 1, Style.TEXT, true);
        }
    }

    @Override
    public void addWidgets(Consumer<ClickableWidget> sink, int x, int y, int w, int h) {
        if (card) {
            // Right-aligned buttons, wrapping to extra rows when they don't fit.
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;
            int by = y + cardButtonsTop(tr, w);
            for (List<Action> rowActions : flowRows(w - 2 * PAD)) {
                int rowW = (rowActions.size() - 1) * BTN_GAP;
                for (Action a : rowActions) {
                    rowW += actionWidth(a);
                }
                int sx = x + w - PAD - rowW;
                for (Action a : rowActions) {
                    int aw = actionWidth(a);
                    sink.accept(buildButton(a, sx, by, aw));
                    sx += aw + BTN_GAP;
                }
                by += BTN_H + BTN_GAP;
            }
            return;
        }
        // Compact: right-aligned single row.
        int by = y + (h - BTN_H) / 2;
        int bx = x + w - 6;
        for (int i = actions.size() - 1; i >= 0; i--) {
            Action action = actions.get(i);
            int aw = actionWidth(action);
            bx -= aw;
            sink.accept(buildButton(action, bx, by, aw));
            bx -= 4;
        }
    }

    private ButtonWidget buildButton(Action action, int x, int y, int w) {
        ButtonWidget button = ButtonWidget.builder(action.label(), b -> action.onClick().run())
                .dimensions(x, y, w, BTN_H)
                .build();
        button.active = action.enabled();
        if (action.tooltip() != null) {
            button.setTooltip(Tooltip.of(action.tooltip()));
        }
        return button;
    }
}
