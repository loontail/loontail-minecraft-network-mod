package com.loontail.network.fabric.client;

import com.loontail.network.core.LoontailNetwork;
import com.loontail.network.core.MainThreadExecutor;
import com.loontail.network.core.api.Dtos;
import com.loontail.network.core.notifications.Notification;
import com.loontail.network.core.signaling.ServerEventListener;
import com.loontail.network.fabric.LoontailNetworkMod;
import com.loontail.network.fabric.client.ui.NetworkToasts;
import com.loontail.network.fabric.client.ui.screen.RefreshableScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.util.UUID;

/**
 * Reacts to signaling events: records local notifications, shows toasts, opens
 * the host relay tunnel when a guest arrives, and connects the guest when a
 * join request is accepted. All UI/connection work hops onto the game thread.
 */
public class ClientEventListener implements ServerEventListener {

    private final LoontailNetwork network;
    private final MainThreadExecutor mainThread;

    public ClientEventListener(LoontailNetwork network, MainThreadExecutor mainThread) {
        this.network = network;
        this.mainThread = mainThread;
    }

    @Override
    public void onFriendRequest(UUID requestId, Dtos.UserDto fromUser) {
        String name = fromUser != null ? fromUser.username() : "?";
        log(Notification.Kind.FRIEND_REQUEST,
                Text.translatable("loontail.network.toast.friend_request"),
                Text.translatable("loontail.network.toast.friend_request.body", name));
        refreshOpenScreen();
    }

    @Override
    public void onFriendRequestAccepted(UUID requestId, Dtos.UserDto byUser) {
        String name = byUser != null ? byUser.username() : "?";
        log(Notification.Kind.FRIEND_ACCEPTED,
                Text.translatable("loontail.network.toast.friend_accepted"),
                Text.translatable("loontail.network.toast.friend_accepted.body", name));
        refreshOpenScreen();
    }

    @Override
    public void onJoinRequest(UUID requestId, UUID worldSessionId, Dtos.UserDto fromUser) {
        String name = fromUser != null ? fromUser.username() : "?";
        log(Notification.Kind.JOIN_REQUEST,
                Text.translatable("loontail.network.toast.join_request"),
                Text.translatable("loontail.network.toast.join_request.body", name));
        refreshOpenScreen();
    }

    @Override
    public void onJoinRequestAccepted(UUID requestId, Dtos.JoinTicketDto ticket) {
        log(Notification.Kind.JOIN_ACCEPTED,
                Text.translatable("loontail.network.toast.join_accepted"),
                Text.translatable("loontail.network.toast.join_accepted.body"));
        com.loontail.network.fabric.client.ui.menu.MenuNetworkController.clearPendingJoins();
        if (ticket == null) {
            return;
        }
        // Defer to the client tick handler: it leaves the current world before
        // opening the tunnel and connecting (connecting in-world deadlocks).
        LoontailNetworkClient.requestConnect(ticket);
    }

    @Override
    public void onJoinRequestDeclined(UUID requestId) {
        log(Notification.Kind.JOIN_DECLINED,
                Text.translatable("loontail.network.toast.join_declined"),
                Text.translatable("loontail.network.toast.join_declined.body"));
        com.loontail.network.fabric.client.ui.menu.MenuNetworkController.clearPendingJoins();
    }

    @Override
    public void onGuestArriving(UUID relaySessionId, UUID worldSessionId, Dtos.UserDto guestUser) {
        // Host side: bridge the incoming guest to our LAN world.
        network.relay().startHost(relaySessionId).exceptionally(error -> {
            LoontailNetworkMod.LOGGER.warn("Failed to open host relay tunnel", error);
            return null;
        });
        // The guest is joining our world: refresh so they show as in-world.
        refreshOpenScreen();
    }

    @Override
    public void onWorldInvite(UUID inviteId, UUID worldSessionId, Dtos.UserDto inviter, Dtos.UserDto host) {
        String from = inviter != null ? inviter.username() : (host != null ? host.username() : "?");
        log(Notification.Kind.INVITE,
                Text.translatable("loontail.network.toast.invite"),
                Text.translatable("loontail.network.toast.invite.body", from));
        refreshOpenScreen();
    }

    @Override
    public void onInviteApprovalRequest(UUID inviteId, UUID worldSessionId, Dtos.UserDto inviter,
                                        Dtos.UserDto invitee) {
        String inviterName = inviter != null ? inviter.username() : "?";
        String inviteeName = invitee != null ? invitee.username() : "?";
        log(Notification.Kind.INVITE_APPROVAL,
                Text.translatable("loontail.network.toast.invite_approval"),
                Text.translatable("loontail.network.toast.invite_approval.body", inviterName, inviteeName));
        refreshOpenScreen();
    }

    @Override
    public void onFriendRequestDeclined(UUID requestId) {
        refreshOpenScreen();
    }

    @Override
    public void onFriendRemoved(UUID userId) {
        refreshOpenScreen();
    }

    @Override
    public void onPresenceUpdate(UUID userId) {
        refreshOpenScreen();
    }

    @Override
    public void onWorldPolicyChanged(UUID worldSessionId, String invitePolicy) {
        // We are a guest in this world: update our cached invite capability so the
        // "invite a friend" affordance flips on/off live with the host's setting.
        LoontailNetworkClient.onJoinedWorldPolicyChanged(worldSessionId, invitePolicy);
        refreshOpenScreen();
    }

    private void log(Notification.Kind kind, Text title, Text body) {
        network.notifications().add(new Notification(
                kind, title.getString(), body.getString(), System.currentTimeMillis()));
        mainThread.execute(() -> NetworkToasts.show(MinecraftClient.getInstance(), title, body));
    }

    private void refreshOpenScreen() {
        mainThread.execute(() -> {
            com.loontail.network.fabric.client.ui.menu.MenuNetworkController.refresh();
            if (MinecraftClient.getInstance().currentScreen instanceof RefreshableScreen screen) {
                screen.requestRefresh();
            }
        });
    }
}
