package com.loontail.network.fabric.client.ui.menu;

import com.loontail.network.core.LoontailNetwork;
import com.loontail.network.core.api.Dtos;
import com.loontail.network.core.model.NetworkStatus;
import com.loontail.network.fabric.client.LoontailNetworkClient;
import com.loontail.network.fabric.client.ui.NetworkToasts;
import com.loontail.network.fabric.client.ui.SkinHeads;
import com.loontail.network.fabric.client.ui.Style;
import com.loontail.network.fabric.client.ui.screen.EntityListRow;
import com.loontail.network.fabric.client.ui.screen.ListRow;
import com.loontail.network.fabric.client.ui.screen.ScrollList;
import com.loontail.network.fabric.client.ui.screen.WorldManagementScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Embeds the Loontail Network into the title and pause menus in the vanilla
 * Minecraft look: a Minecraft-style GUI panel (raised grey frame + recessed dark
 * content) docked on the RIGHT showing the player header, search and the friends
 * list (friends only); the bell button opens a full-height Notifications window
 * (same panel) listing all actionable inbox items — friend/join requests and
 * invites/approvals — with a close button. The vanilla menu buttons keep their
 * normal positions (only Realms / Open-to-LAN are removed). The panel surface
 * and rows are drawn from a {@code renderBackground} mixin, beneath the widgets.
 */
public final class MenuNetworkController {

    private static final String REALMS_KEY = "menu.online";
    private static final String OPEN_TO_LAN_KEY = "menu.shareToLan";
    private static final int SEARCH_H = 16;

    private static Screen active;
    private static final ScrollList list = new ScrollList();
    private static final List<ClickableWidget> ours = new ArrayList<>();

    private static List<Dtos.FriendPresenceDto> friends;
    private static List<Dtos.FriendRequestDto> friendRequests;
    private static List<Dtos.JoinRequestDto> joinRequests;
    private static List<Dtos.WorldInviteDto> invites;
    private static List<Dtos.WorldInviteDto> approvals;
    private static List<Dtos.WorldInviteDto> outgoingInvites;
    private static boolean offline;

    // Pending outgoing actions (disable their buttons until resolved).
    private static final Set<UUID> pendingInviteIds = new HashSet<>();
    private static final Set<UUID> pendingJoinWorlds = new HashSet<>();
    // Usernames currently connected to our hosted world (so we don't re-invite them).
    private static Set<String> worldMemberNames = Set.of();

    private static TextFieldWidget searchField;
    private static String query = "";
    private static List<Dtos.SearchResultDto> searchResults;

    private static boolean popupOpen;

    private static int panelX;
    private static int panelY;
    private static int panelW;
    private static int panelH;

    private MenuNetworkController() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof TitleScreen) && !(screen instanceof GameMenuScreen)) {
                return;
            }
            onInit(screen);
            ScreenMouseEvents.afterMouseScroll(screen).register((s, mx, my, hAmount, vAmount) -> {
                if (inPanel(mx, my) && list.scroll(vAmount)) {
                    rebuild();
                }
            });
            ScreenMouseEvents.afterMouseClick(screen).register((s, mx, my, button) -> {
                if (popupOpen && !inPanel(mx, my)) {
                    popupOpen = false;
                    rebuild();
                }
            });
            ScreenKeyboardEvents.afterKeyPress(screen).register((s, key, scancode, modifiers) -> {
                if (!popupOpen && searchField != null && searchField.isFocused()
                        && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
                    doSearch();
                }
            });
        });
    }

    // --- Layout & build ----------------------------------------------------

    private static void onInit(Screen screen) {
        active = screen;
        popupOpen = false;
        MinecraftClient client = MinecraftClient.getInstance();
        int w = screen.width;
        int h = screen.height;

        panelW = MenuLayout.panelWidth(w);
        panelH = MenuLayout.panelHeight(h);
        panelX = w - panelW - MenuLayout.PANEL_MARGIN;
        panelY = MenuLayout.PANEL_MARGIN;

        removeVanillaButtons(screen);

        searchField = new TextFieldWidget(client.textRenderer,
                panelX + 8, panelY + 30, panelW - 16, SEARCH_H,
                Text.translatable("loontail.network.find.placeholder"));
        searchField.setMaxLength(32);
        searchField.setText(query);
        searchField.setPlaceholder(Text.translatable("loontail.network.find.placeholder"));
        searchField.setChangedListener(v -> query = v);

        if (LoontailNetwork.isReady()) {
            loadData();
        }
        rebuild();
    }

    /** Remove the vanilla buttons the network UI supersedes; leaves the rest centred. */
    private static void removeVanillaButtons(Screen screen) {
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        if (screen instanceof TitleScreen) {
            removeByKey(buttons, REALMS_KEY);
        } else if (screen instanceof GameMenuScreen) {
            removeByKey(buttons, OPEN_TO_LAN_KEY);
        }
    }

    private static void removeByKey(List<ClickableWidget> buttons, String key) {
        String target = Text.translatable(key).getString();
        buttons.removeIf(b -> target.equals(b.getMessage().getString()));
    }

    /** Re-add our widgets for the current mode (friends list or notifications). */
    private static void rebuild() {
        if (active == null) {
            return;
        }
        List<ClickableWidget> buttons = Screens.getButtons(active);
        buttons.removeAll(ours);
        ours.clear();
        if (!LoontailNetwork.isReady()) {
            return;
        }

        LoontailNetwork network = LoontailNetwork.get();
        worldMemberNames = computeWorldMembers(network);
        if (popupOpen) {
            add(ButtonWidget.builder(Text.literal("×"), b -> {
                        popupOpen = false;
                        rebuild();
                    })
                    .dimensions(panelX + panelW - 26, panelY + 4, 18, 18)
                    .tooltip(Tooltip.of(Text.translatable("loontail.network.screen.close")))
                    .build());
            list.setRows(buildInboxRows(network));
            list.layout(panelX + 10, contentTop(), listBottom(), panelW - 20, MenuNetworkController::add);
            return;
        }

        NotifButton notif = new NotifButton(panelX + panelW - 26, panelY + 4, 18, 18, inboxCount(),
                b -> {
                    popupOpen = true;
                    list.reset();
                    rebuild();
                });
        notif.setTooltip(Tooltip.of(Text.translatable("loontail.network.tab.activity")));
        add(notif);

        add(searchField);
        if (network.presence().isHostingWorld()) {
            add(ButtonWidget.builder(Text.translatable("loontail.network.action.manage"),
                            b -> MinecraftClient.getInstance().setScreen(new WorldManagementScreen(active)))
                    .dimensions(panelX + 8, manageY(), panelW - 16, 20)
                    .build());
        }

        list.setRows(buildFriendRows(network));
        list.layout(panelX + 10, contentTop(), listBottom(), panelW - 20, MenuNetworkController::add);
    }

    private static boolean hostingNow() {
        return LoontailNetwork.isReady() && LoontailNetwork.get().presence().isHostingWorld();
    }

    private static int contentTop() {
        return popupOpen ? panelY + 30 : panelY + 52;
    }

    private static int insetTop() {
        return contentTop() - 3;
    }

    /** Bottom of the dark content inset; leaves room for the Manage World footer
     *  when hosting, and a symmetric grey border otherwise. */
    private static int insetBottom() {
        return (!popupOpen && hostingNow()) ? panelY + panelH - 30 : panelY + panelH - 6;
    }

    private static int listBottom() {
        return insetBottom() - 3;
    }

    private static int manageY() {
        return panelY + panelH - 26;
    }

    private static void add(ClickableWidget widget) {
        ours.add(widget);
        Screens.getButtons(active).add(widget);
    }

    private static int inboxCount() {
        return orEmpty(friendRequests).size() + orEmpty(joinRequests).size()
                + orEmpty(invites).size() + orEmpty(approvals).size();
    }

    /** Friends list: search results while searching, otherwise friends only. */
    private static List<ListRow> buildFriendRows(LoontailNetwork network) {
        List<ListRow> rows = new ArrayList<>();
        String q = query == null ? "" : query.trim();
        if (q.length() >= 2 && searchResults != null) {
            for (Dtos.SearchResultDto r : searchResults) {
                rows.add(searchRow(network, r));
            }
            return rows;
        }
        UUID inviteWorld = inviteWorld(network);
        for (Dtos.FriendPresenceDto f : orEmpty(friends)) {
            rows.add(friendRow(network, f, inviteWorld));
        }
        return rows;
    }

    /**
     * The world this player can invite friends into: the world they host, or —
     * only when that world permits friend-of-friend invites — the world they
     * joined as a guest. {@code null} means no invite affordance (so a guest in a
     * host-only world cannot invite, per the host's setting).
     */
    private static UUID inviteWorld(LoontailNetwork network) {
        if (network.presence().isHostingWorld()) {
            return network.presence().currentWorldSessionId();
        }
        if (LoontailNetworkClient.joinedWorldAllowsFriendInvites()) {
            return LoontailNetworkClient.joinedWorldSessionId();
        }
        return null;
    }

    /** Notifications window: all actionable requests/invites with buttons. */
    private static List<ListRow> buildInboxRows(LoontailNetwork network) {
        List<ListRow> rows = new ArrayList<>();
        for (Dtos.FriendRequestDto r : orEmpty(friendRequests)) {
            String name = r.fromUser() != null ? r.fromUser().username() : "?";
            String uuid = r.fromUser() != null ? r.fromUser().minecraftUuid() : null;
            UUID id = r.id();
            rows.add(new EntityListRow(name, Text.translatable("loontail.network.inbox.friend_sub").getString(),
                    null, 0).avatar(uuid).card()
                    .action(Text.translatable("loontail.network.action.accept"), true,
                            null, () -> run(network.api().acceptFriendRequest(id)))
                    .action(Text.translatable("loontail.network.action.decline"), true,
                            null, () -> run(network.api().declineFriendRequest(id))));
        }
        for (Dtos.JoinRequestDto r : orEmpty(joinRequests)) {
            String name = r.requester() != null ? r.requester().username() : "?";
            String uuid = r.requester() != null ? r.requester().minecraftUuid() : null;
            UUID id = r.id();
            rows.add(new EntityListRow(name, Text.translatable("loontail.network.inbox.join_sub").getString(),
                    null, 0).avatar(uuid).card()
                    .action(Text.translatable("loontail.network.action.accept"), true,
                            null, () -> run(network.api().acceptJoinRequest(id)))
                    .action(Text.translatable("loontail.network.action.decline"), true,
                            null, () -> run(network.api().declineJoinRequest(id))));
        }
        for (Dtos.WorldInviteDto inv : orEmpty(invites)) {
            String host = inv.host() != null ? inv.host().username() : "?";
            String uuid = inv.inviter() != null ? inv.inviter().minecraftUuid()
                    : (inv.host() != null ? inv.host().minecraftUuid() : null);
            UUID id = inv.id();
            rows.add(new EntityListRow(inv.inviter() != null ? inv.inviter().username() : host,
                    Text.translatable("loontail.network.inbox.invite_sub", host).getString(),
                    null, 0).avatar(uuid).card()
                    .action(Text.translatable("loontail.network.action.join"), true,
                            null, () -> acceptInvite(network, id))
                    .action(Text.translatable("loontail.network.action.decline"), true,
                            null, () -> run(network.api().declineInvite(id))));
        }
        for (Dtos.WorldInviteDto inv : orEmpty(approvals)) {
            String invitee = inv.invitee() != null ? inv.invitee().username() : "?";
            String uuid = inv.invitee() != null ? inv.invitee().minecraftUuid() : null;
            UUID id = inv.id();
            rows.add(new EntityListRow(invitee,
                    Text.translatable("loontail.network.inbox.approval_sub",
                            inv.inviter() != null ? inv.inviter().username() : "?").getString(),
                    null, 0).avatar(uuid).card()
                    .action(Text.translatable("loontail.network.action.approve"), true,
                            null, () -> run(network.api().approveInvite(id)))
                    .action(Text.translatable("loontail.network.action.decline"), true,
                            null, () -> runVoid(network.api().revokeInvite(id))));
        }
        return rows;
    }

    private static EntityListRow friendRow(LoontailNetwork network, Dtos.FriendPresenceDto f, UUID inviteWorld) {
        NetworkStatus status = f.networkStatus();
        UUID worldId = f.currentWorldSessionId();
        UUID friendId = f.id();

        // Already connected to this friend's world as a guest: show that, no join.
        UUID joined = LoontailNetworkClient.joinedWorldSessionId();
        boolean inTheirWorld = joined != null && worldId != null && joined.equals(worldId);
        boolean inMyWorld = network.presence().isHostingWorld() && worldMemberNames.contains(f.username());

        Text badge;
        int badgeColor;
        if (inMyWorld) {
            badge = Text.translatable("loontail.network.status.in_your_world");
            badgeColor = Style.ONLINE;
        } else if (inTheirWorld) {
            badge = Text.translatable("loontail.network.status.connected");
            badgeColor = Style.ONLINE;
        } else {
            badge = Text.translatable(status.translationKey());
            badgeColor = Style.status(status);
        }
        EntityListRow row = new EntityListRow(f.username(), null, badge, badgeColor)
                .avatar(f.minecraftUuid()).card();

        if (!inTheirWorld && !inMyWorld) {
            if (status == NetworkStatus.JOINABLE && worldId != null) {
                row.action(Text.translatable("loontail.network.action.join"), true,
                        null, () -> directJoin(network, worldId));
            } else if (status == NetworkStatus.IN_WORLD && worldId != null) {
                // Ask to join their world; disabled while a request is pending.
                row.action(Text.translatable("loontail.network.action.ask"),
                        !pendingJoinWorlds.contains(worldId),
                        Text.translatable("loontail.network.action.ask.tip"),
                        () -> askJoin(network, worldId));
            } else if (status == NetworkStatus.ONLINE && inviteWorld != null) {
                // Invite a free (online, not in a world) friend; disabled while pending.
                row.action(Text.translatable("loontail.network.action.invite"),
                        !isInvited(friendId),
                        Text.translatable("loontail.network.action.invite.tip"),
                        () -> sendInvite(network, inviteWorld, friendId));
            }
        }
        // Always allow removing the friend.
        row.action(Text.translatable("loontail.network.action.remove"), true,
                Text.translatable("loontail.network.action.remove.tip"),
                () -> run(network.api().removeFriend(friendId)));
        return row;
    }

    /** Usernames connected to our hosted world (so we don't re-invite them). */
    private static Set<String> computeWorldMembers(LoontailNetwork network) {
        if (network == null || !network.presence().isHostingWorld()) {
            return Set.of();
        }
        IntegratedServer server = MinecraftClient.getInstance().getServer();
        if (server == null) {
            return Set.of();
        }
        Set<String> names = new HashSet<>();
        try {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                names.add(player.getGameProfile().getName());
            }
        } catch (RuntimeException ignored) {
            // Player list mutated concurrently; fall back to what we have.
        }
        return names;
    }

    /** Whether we have a pending outgoing invite to this friend. */
    private static boolean isInvited(UUID friendId) {
        if (pendingInviteIds.contains(friendId)) {
            return true;
        }
        for (Dtos.WorldInviteDto inv : orEmpty(outgoingInvites)) {
            if (inv.invitee() != null && friendId.equals(inv.invitee().id())) {
                return true;
            }
        }
        return false;
    }

    /** Send a join request, optimistically disabling Ask until it resolves. */
    private static void askJoin(LoontailNetwork network, UUID worldId) {
        pendingJoinWorlds.add(worldId);
        rebuild();
        requestJoin(network, worldId);
    }

    /** Send an invite, optimistically disabling Invite until it resolves. */
    private static void sendInvite(LoontailNetwork network, UUID worldId, UUID friendId) {
        pendingInviteIds.add(friendId);
        rebuild();
        invite(network, worldId, friendId);
    }

    /** Clear pending join requests (called when one is accepted/declined). */
    public static void clearPendingJoins() {
        pendingJoinWorlds.clear();
        MinecraftClient.getInstance().execute(MenuNetworkController::rebuild);
    }

    private static EntityListRow searchRow(LoontailNetwork network, Dtos.SearchResultDto r) {
        // An existing friend renders as a normal friend row (status + Join/Ask/Invite).
        if (r.isFriend()) {
            Dtos.FriendPresenceDto friend = findFriend(r.id());
            if (friend != null) {
                return friendRow(network, friend, inviteWorld(network));
            }
        }
        EntityListRow row = new EntityListRow(r.username(), null, null, 0).avatar(r.minecraftUuid());
        if (r.isFriend()) {
            row.action(Text.translatable("loontail.network.action.friend"), false, null, () -> { });
        } else if (r.hasOutgoingRequest()) {
            row.action(Text.translatable("loontail.network.action.added"), false, null, () -> { });
        } else {
            UUID id = r.id();
            row.action(Text.translatable("loontail.network.action.add"), true, null,
                    () -> addFriend(network, id));
        }
        return row;
    }

    private static Dtos.FriendPresenceDto findFriend(UUID id) {
        for (Dtos.FriendPresenceDto f : orEmpty(friends)) {
            if (f.id().equals(id)) {
                return f;
            }
        }
        return null;
    }

    /** Send a friend request from a search row, with optimistic feedback. */
    private static void addFriend(LoontailNetwork network, UUID id) {
        markOutgoingRequest(id, true);
        rebuild();
        network.api().sendFriendRequest(id).whenComplete((res, error) ->
                MinecraftClient.getInstance().execute(() -> {
                    if (error != null) {
                        markOutgoingRequest(id, false);
                        NetworkToasts.showError(MinecraftClient.getInstance(), error);
                    }
                    refresh();
                    rebuild();
                }));
    }

    private static void markOutgoingRequest(UUID id, boolean value) {
        if (searchResults == null) {
            return;
        }
        List<Dtos.SearchResultDto> updated = new ArrayList<>(searchResults.size());
        for (Dtos.SearchResultDto r : searchResults) {
            if (r.id().equals(id)) {
                updated.add(new Dtos.SearchResultDto(r.id(), r.minecraftUuid(), r.username(),
                        r.avatarUrl(), r.skinHash(), r.isFriend(), r.hasIncomingRequest(), value));
            } else {
                updated.add(r);
            }
        }
        searchResults = updated;
    }

    // --- Rendering (panel from the renderBackground mixin) -----------------

    public static void renderPanel(Screen screen, DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (screen != active) {
            return;
        }
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        boolean ready = LoontailNetwork.isReady();

        GuiPanel.window(ctx, panelX, panelY, panelW, panelH);

        if (popupOpen) {
            ctx.drawText(tr, Text.literal("Notifications"), panelX + 8, panelY + 6, Style.TEXT_DARK, false);
        } else if (!ready) {
            ctx.drawText(tr, Text.literal("Loontail Network"), panelX + 8, panelY + 6, Style.TEXT_DARK, false);
        } else {
            Dtos.UserDto self = LoontailNetwork.get().session().currentUser();
            SkinHeads.drawSelf(ctx, panelX + 8, panelY + 6, Style.AVATAR);
            int textX = panelX + 8 + Style.AVATAR + 6;
            String name = self != null ? self.username() : "Player";
            ctx.drawText(tr, Text.literal(name), textX, panelY + 6, Style.TEXT_DARK, false);
            ctx.fill(textX, panelY + 18, textX + 4, panelY + 22, Style.ONLINE);
            ctx.drawText(tr, Text.translatable("loontail.network.conn.online"),
                    textX + 8, panelY + 17, Style.MUTED_DARK, false);
        }

        GuiPanel.inset(ctx, panelX + 6, insetTop(), panelW - 12, insetBottom() - insetTop());

        int cx = panelX + panelW / 2;
        int cy = (insetTop() + insetBottom()) / 2;
        if (popupOpen) {
            if (!ready || list.isEmpty()) {
                ctx.drawCenteredTextWithShadow(tr, Text.translatable("loontail.network.inbox.empty.title"),
                        cx, cy, Style.MUTED);
            } else {
                list.render(ctx, tr, mouseX, mouseY);
            }
            return;
        }
        if (!ready) {
            ctx.drawCenteredTextWithShadow(tr, Text.translatable(offline
                            ? "loontail.network.state.error.title" : "loontail.network.state.offline.title"),
                    cx, cy, Style.MUTED);
        } else if (list.isEmpty()) {
            String q = query == null ? "" : query.trim();
            if (q.length() >= 2 && searchResults != null) {
                ctx.drawCenteredTextWithShadow(tr, Text.translatable("loontail.network.find.empty"), cx, cy, Style.MUTED);
            } else if (friends == null) {
                ctx.drawCenteredTextWithShadow(tr, Text.translatable("loontail.network.state.loading"), cx, cy, Style.MUTED);
            } else {
                ctx.drawCenteredTextWithShadow(tr, Text.translatable("loontail.network.friends.empty.title"),
                        cx, cy, Style.MUTED);
            }
        } else {
            list.render(ctx, tr, mouseX, mouseY);
        }
    }

    // --- Actions -----------------------------------------------------------

    private static void loadData() {
        LoontailNetwork network = LoontailNetwork.get();
        load(network.api().listFriends(), v -> friends = v);
        load(network.api().incomingFriendRequests(), v -> friendRequests = v);
        load(network.api().incomingJoinRequests(), v -> joinRequests = v);
        load(network.api().incomingInvites(), v -> invites = v);
        load(network.api().pendingApprovalInvites(), v -> approvals = v);
        load(network.api().outgoingInvites(), v -> {
            outgoingInvites = v;
            pendingInviteIds.clear();
        });
    }

    private static <T> void load(CompletableFuture<List<T>> future, Consumer<List<T>> sink) {
        future.whenComplete((data, error) -> MinecraftClient.getInstance().execute(() -> {
            if (error == null) {
                sink.accept(data);
                offline = false;
            } else {
                offline = true;
            }
            rebuild();
        }));
    }

    private static void doSearch() {
        LoontailNetwork network = LoontailNetwork.get();
        String q = query == null ? "" : query.trim();
        if (network == null || q.length() < 2) {
            searchResults = null;
            rebuild();
            return;
        }
        network.api().searchUsers(q).whenComplete((data, error) -> MinecraftClient.getInstance().execute(() -> {
            searchResults = error == null ? data : List.of();
            list.reset();
            rebuild();
        }));
    }

    private static void directJoin(LoontailNetwork network, UUID worldId) {
        network.join().createDirectTicket(worldId).whenComplete((ticket, error) ->
                MinecraftClient.getInstance().execute(() -> {
                    if (error == null && ticket != null) {
                        LoontailNetworkClient.requestConnect(ticket);
                    } else {
                        NetworkToasts.showError(MinecraftClient.getInstance(), error);
                    }
                }));
    }

    private static void requestJoin(LoontailNetwork network, UUID worldId) {
        network.join().requestJoin(worldId).whenComplete((r, error) -> MinecraftClient.getInstance().execute(() -> {
            if (error == null) {
                NetworkToasts.show(MinecraftClient.getInstance(),
                        Text.translatable("loontail.network.toast.request_sent"),
                        Text.translatable("loontail.network.toast.request_sent.body"));
            } else {
                NetworkToasts.showError(MinecraftClient.getInstance(), error);
            }
        }));
    }

    private static void invite(LoontailNetwork network, UUID worldId, UUID friendId) {
        network.api().createInvite(worldId, friendId).whenComplete((r, error) ->
                MinecraftClient.getInstance().execute(() -> {
                    if (error == null) {
                        NetworkToasts.show(MinecraftClient.getInstance(),
                                Text.translatable("loontail.network.toast.invite_sent"),
                                Text.translatable("loontail.network.toast.invite_sent.body"));
                    } else {
                        pendingInviteIds.remove(friendId);
                        NetworkToasts.showError(MinecraftClient.getInstance(), error);
                    }
                    refresh();
                }));
    }

    private static void acceptInvite(LoontailNetwork network, UUID id) {
        network.api().acceptInvite(id).whenComplete((ticket, error) -> MinecraftClient.getInstance().execute(() -> {
            if (error == null && ticket != null) {
                LoontailNetworkClient.requestConnect(ticket);
            } else {
                NetworkToasts.showError(MinecraftClient.getInstance(), error);
            }
        }));
    }

    private static void run(CompletableFuture<?> future) {
        future.whenComplete((r, error) -> MinecraftClient.getInstance().execute(MenuNetworkController::refresh));
    }

    private static void runVoid(CompletableFuture<Void> future) {
        future.whenComplete((r, error) -> MinecraftClient.getInstance().execute(MenuNetworkController::refresh));
    }

    /** Reload all data for the active menu (called by signaling + after actions). */
    public static void refresh() {
        MinecraftClient.getInstance().execute(() -> {
            if (active == null || !LoontailNetwork.isReady()) {
                return;
            }
            loadData();
            // Re-run the active search so its rows (Add/Requested/Friend) stay fresh.
            String q = query == null ? "" : query.trim();
            if (q.length() >= 2) {
                doSearch();
            }
        });
    }

    // --- Helpers -----------------------------------------------------------

    private static boolean inPanel(double x, double y) {
        return x >= panelX && x <= panelX + panelW && y >= panelY && y <= panelY + panelH;
    }

    private static <T> List<T> orEmpty(List<T> in) {
        return in == null ? List.of() : in;
    }
}
