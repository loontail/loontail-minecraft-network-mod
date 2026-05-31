package com.loontail.network.fabric.client.ui.screen;

import com.loontail.network.core.LoontailNetwork;
import com.loontail.network.core.api.Dtos;
import com.loontail.network.fabric.client.ui.NetworkToasts;
import com.loontail.network.fabric.client.ui.Style;
import com.loontail.network.fabric.client.ui.menu.GuiPanel;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import com.loontail.network.fabric.client.ui.menu.ToggleSwitch;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Management for the player's currently hosted world: connected players
 * (kick / op), invite management (pending, friend-of-friend approvals, sending
 * new invites) and session settings (free join, friend-of-friend policy,
 * commands). A centred Minecraft-style modal — a raised grey {@link GuiPanel}
 * window over the darkened world with a recessed dark body, standard
 * tabs/buttons/toggles. The player capacity is a fixed network-wide cap
 * ({@link #MAX_PLAYERS_CAP}), so there is no per-world capacity control. Player
 * operations run on the integrated server thread; network settings go through
 * the presence service.
 */
public class WorldManagementScreen extends Screen implements RefreshableScreen {

    private static final int TAB_PLAYERS = 0;
    private static final int TAB_SETTINGS = 1;
    private static final int MAX_PLAYERS_CAP = 5;
    private static final int ROW_STRIDE = Style.ROW_HEIGHT + 4;

    private record PlayerEntry(UUID id, String name, boolean op, boolean self) {
    }

    private final Screen parent;
    private final ScrollList list = new ScrollList();
    private int activeTab;

    private volatile List<PlayerEntry> players;
    private boolean playersRequested;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int bodyTop;
    private int bodyBottom;

    public WorldManagementScreen(Screen parent) {
        super(Text.translatable("loontail.network.manage.title"));
        this.parent = parent;
    }

    private IntegratedServer server() {
        return this.client == null ? null : this.client.getServer();
    }

    @Override
    protected void init() {
        panelW = Math.min(340, this.width - 40);
        panelH = Math.min(240, this.height - 40);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        bodyTop = panelY + 56;
        bodyBottom = panelY + panelH - 30;

        addTabs();
        LoontailNetwork network = LoontailNetwork.get();
        if (network == null || !network.session().isAuthenticated() || server() == null) {
            addDoneButton();
            return;
        }
        addFooter();
        switch (activeTab) {
            case TAB_SETTINGS -> initSettings(network);
            default -> initPlayers();
        }
        addDoneButton();
    }

    private void addTabs() {
        Text[] labels = {
                Text.translatable("loontail.network.manage.players"),
                Text.translatable("loontail.network.manage.settings")};
        int gap = 4;
        int tabW = (panelW - 16 - gap) / 2;
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            ButtonWidget tab = ButtonWidget.builder(labels[i], b -> selectTab(index))
                    .dimensions(panelX + 8 + i * (tabW + gap), panelY + 32, tabW, 20)
                    .build();
            tab.active = i != activeTab;
            addDrawableChild(tab);
        }
    }

    private void selectTab(int index) {
        if (index != activeTab) {
            activeTab = index;
            list.clear();
            clearAndInit();
        }
    }

    private void addDoneButton() {
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), b -> close())
                .dimensions(panelX + panelW - 78, panelY + panelH - 24, 70, 20)
                .build());
    }

    private void addFooter() {
        int footerY = panelY + panelH - 24;
        addDrawableChild(ButtonWidget.builder(Text.translatable("loontail.network.action.refresh"), b -> reload())
                .dimensions(panelX + 8, footerY, 70, 20)
                .build());
    }

    // --- Players -----------------------------------------------------------

    private void initPlayers() {
        if (!playersRequested) {
            playersRequested = true;
            refreshPlayers();
        }
        if (players == null) {
            return;
        }
        List<ListRow> rows = new ArrayList<>();
        for (PlayerEntry player : players) {
            rows.add(playerRow(player));
        }
        list.setRows(rows);
        list.layout(panelX + 8, bodyTop + 2, bodyBottom - 2, panelW - 16, this::addDrawableChild);
    }

    private EntityListRow playerRow(PlayerEntry player) {
        Text badge = player.op() ? Text.translatable("loontail.network.manage.operator") : null;
        String subtitle = player.self()
                ? Text.translatable("loontail.network.manage.you").getString()
                : null;
        EntityListRow row = new EntityListRow(player.name(), subtitle, badge, Style.IN_WORLD)
                .avatar(player.id().toString());
        if (!player.self()) {
            Text opLabel = player.op()
                    ? Text.translatable("loontail.network.action.deop")
                    : Text.translatable("loontail.network.action.op");
            row.action(opLabel, true, null, () -> toggleOp(player.id(), player.op()));
            row.action(Text.translatable("loontail.network.action.kick"), true, null, () -> kick(player.id()));
        }
        return row;
    }

    private void refreshPlayers() {
        IntegratedServer server = server();
        if (server == null) {
            return;
        }
        UUID selfId = this.client.getSession().getUuidOrNull();
        server.execute(() -> {
            List<PlayerEntry> snapshot = new ArrayList<>();
            PlayerManager manager = server.getPlayerManager();
            for (ServerPlayerEntity player : manager.getPlayerList()) {
                GameProfile profile = player.getGameProfile();
                boolean self = selfId != null && selfId.equals(player.getUuid());
                snapshot.add(new PlayerEntry(player.getUuid(), profile.getName(),
                        manager.isOperator(profile), self));
            }
            players = snapshot;
            this.client.execute(this::clearAndInit);
        });
    }

    private void kick(UUID id) {
        IntegratedServer server = server();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (player != null) {
                player.networkHandler.disconnect(Text.translatable("loontail.network.manage.kick_reason"));
            }
            this.client.execute(this::reload);
        });
    }

    private void toggleOp(UUID id, boolean currentlyOp) {
        IntegratedServer server = server();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (player != null) {
                PlayerManager manager = server.getPlayerManager();
                if (currentlyOp) {
                    manager.removeFromOperators(player.getGameProfile());
                } else {
                    manager.addToOperators(player.getGameProfile());
                }
            }
            this.client.execute(this::reload);
        });
    }

    // --- Settings ----------------------------------------------------------

    private void initSettings(LoontailNetwork network) {
        if (!network.presence().isHostingWorld()) {
            return;
        }
        int x = panelX + 8;
        int w = panelW - 16;
        int y = bodyTop + 4;

        addToggle(x, y, w, Text.translatable("loontail.network.settings.free_join"),
                network.presence().isJoinable(), () -> {
                    network.presence().setJoinable(!network.presence().isJoinable());
                    clearAndInit();
                });
        y += ROW_STRIDE;

        addToggle(x, y, w, Text.translatable("loontail.network.settings.fof"),
                friendOfFriendOn(), () -> {
                    String next = friendOfFriendOn() ? "host_only" : "friends_of_friends";
                    network.presence().updateWorldSettings(null, next)
                            .whenComplete((world, e) -> this.client.execute(this::clearAndInit));
                });
        y += ROW_STRIDE;

        IntegratedServer server = server();
        addToggle(x, y, w, Text.translatable("loontail.network.settings.commands"),
                server != null && server.getPlayerManager().areCheatsAllowed(), () -> {
                    if (server != null) {
                        server.execute(() -> {
                            PlayerManager manager = server.getPlayerManager();
                            manager.setCheatsAllowed(!manager.areCheatsAllowed());
                            this.client.execute(this::clearAndInit);
                        });
                    }
                });
    }

    private void addToggle(int x, int y, int w, Text label, boolean value, Runnable onToggle) {
        boolean current = value;
        addDrawableChild(new ToggleSwitch(x, y, w, 20, label, () -> current, onToggle));
    }

    private boolean friendOfFriendOn() {
        LoontailNetwork network = LoontailNetwork.get();
        Dtos.WorldSessionDto world = network == null ? null : network.presence().currentWorld();
        return world != null && "friends_of_friends".equals(world.invitePolicyOrDefault());
    }

    // --- Rendering ---------------------------------------------------------

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);

        GuiPanel.window(ctx, panelX, panelY, panelW, panelH);
        drawCenteredDark(ctx, this.title, panelY + 7);
        drawCenteredDark(ctx, identityLine(), panelY + 19);
        GuiPanel.inset(ctx, panelX + 6, bodyTop - 2, panelW - 12, bodyBottom - bodyTop + 4);

        LoontailNetwork network = LoontailNetwork.get();
        int cx = panelX + panelW / 2;
        int cy = (bodyTop + bodyBottom) / 2;
        if (network == null || !network.session().isAuthenticated() || server() == null) {
            ctx.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable("loontail.network.manage.unavailable.title"), cx, cy, Style.MUTED);
            return;
        }
        if (activeTab == TAB_SETTINGS) {
            return; // settings are widgets only
        }
        renderPlayers(ctx, mouseX, mouseY, cx, cy);
    }

    private void drawCenteredDark(DrawContext ctx, Text text, int y) {
        int tx = panelX + panelW / 2 - this.textRenderer.getWidth(text) / 2;
        ctx.drawText(this.textRenderer, text, tx, y, Style.TEXT_DARK, false);
    }

    private Text identityLine() {
        LoontailNetwork network = LoontailNetwork.get();
        boolean hosting = network != null && network.presence().isHostingWorld();
        if (!hosting) {
            return Text.translatable("loontail.network.manage.not_hosting");
        }
        int count = players == null ? 0 : players.size();
        Dtos.WorldSessionDto world = network.presence().currentWorld();
        int max = world != null ? world.maxPlayers() : MAX_PLAYERS_CAP;
        String mode = network.presence().isJoinable()
                ? Text.translatable("loontail.network.manage.mode.free").getString()
                : Text.translatable("loontail.network.manage.mode.approval").getString();
        return Text.translatable("loontail.network.manage.summary", count, max, mode);
    }

    private void renderPlayers(DrawContext ctx, int mouseX, int mouseY, int cx, int cy) {
        if (players == null) {
            ctx.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable("loontail.network.state.loading"), cx, cy, Style.MUTED);
        } else if (players.isEmpty()) {
            ctx.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable("loontail.network.manage.no_players.title"), cx, cy, Style.MUTED);
        } else {
            list.render(ctx, this.textRenderer, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (activeTab == TAB_PLAYERS && list.scroll(vertical)) {
            clearAndInit();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(parent);
        }
    }

    // --- Helpers -----------------------------------------------------------

    private void reload() {
        playersRequested = false;
        clearAndInit();
    }

    @Override
    public void requestRefresh() {
        if (this.client != null) {
            this.client.execute(this::reload);
        }
    }
}
