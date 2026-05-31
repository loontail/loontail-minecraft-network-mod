package com.loontail.network.core.signaling;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.loontail.network.core.api.Dtos;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Maintains the per-user signaling WebSocket and dispatches server events to a
 * {@link ServerEventListener}. Reconnects automatically while running.
 */
public class SignalingClient implements WebSocket.Listener {

    private static final Logger LOGGER = System.getLogger("loontail-network/signaling");
    private static final long RECONNECT_DELAY_SECONDS = 5;

    private final HttpClient httpClient;
    private final String wsBaseUrl;
    private final Supplier<String> tokenSupplier;
    private final ServerEventListener listener;
    private final Gson gson = new Gson();
    private final ScheduledExecutorService scheduler;
    private final StringBuilder messageBuffer = new StringBuilder();

    private volatile boolean running;
    private volatile WebSocket webSocket;

    public SignalingClient(String wsBaseUrl, Supplier<String> tokenSupplier,
                           ServerEventListener listener) {
        this.wsBaseUrl = wsBaseUrl;
        this.tokenSupplier = tokenSupplier;
        this.listener = listener;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "loontail-signaling");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void connect() {
        running = true;
        openSocket();
    }

    public void disconnect() {
        running = false;
        WebSocket ws = webSocket;
        if (ws != null) {
            ws.abort();
        }
        scheduler.shutdownNow();
    }

    private void openSocket() {
        String token = tokenSupplier.get();
        if (token == null || token.isBlank()) {
            scheduleReconnect();
            return;
        }
        URI uri = URI.create(wsBaseUrl + "/signaling?token=" + token);
        httpClient.newWebSocketBuilder()
                .buildAsync(uri, this)
                .whenComplete((ws, error) -> {
                    if (error != null) {
                        LOGGER.log(Level.DEBUG, "signaling connect failed", error);
                        scheduleReconnect();
                    } else {
                        this.webSocket = ws;
                    }
                });
    }

    private void scheduleReconnect() {
        if (!running || scheduler.isShutdown()) {
            return;
        }
        scheduler.schedule(this::openSocket, RECONNECT_DELAY_SECONDS, TimeUnit.SECONDS);
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        this.webSocket = webSocket;
        webSocket.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        messageBuffer.append(data);
        if (last) {
            String payload = messageBuffer.toString();
            messageBuffer.setLength(0);
            dispatch(payload);
        }
        webSocket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        scheduleReconnect();
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        LOGGER.log(Level.DEBUG, "signaling error", error);
        scheduleReconnect();
    }

    private void dispatch(String payload) {
        try {
            JsonObject event = gson.fromJson(payload, JsonObject.class);
            if (event == null || !event.has("type")) {
                return;
            }
            switch (event.get("type").getAsString()) {
                case "friendRequest" -> listener.onFriendRequest(
                        uuid(event, "requestId"), user(event, "fromUser"));
                case "friendRequestAccepted" -> listener.onFriendRequestAccepted(
                        uuid(event, "requestId"), user(event, "byUser"));
                case "joinRequest" -> listener.onJoinRequest(
                        uuid(event, "requestId"), uuid(event, "worldSessionId"),
                        user(event, "fromUser"));
                case "joinRequestAccepted" -> listener.onJoinRequestAccepted(
                        uuid(event, "requestId"),
                        gson.fromJson(event.get("ticket"), Dtos.JoinTicketDto.class));
                case "joinRequestDeclined" -> listener.onJoinRequestDeclined(
                        uuid(event, "requestId"));
                case "guestArriving" -> listener.onGuestArriving(
                        uuid(event, "relaySessionId"), uuid(event, "worldSessionId"),
                        user(event, "guestUser"));
                case "worldInvite" -> listener.onWorldInvite(
                        uuid(event, "inviteId"), uuid(event, "worldSessionId"),
                        user(event, "inviter"), user(event, "host"));
                case "inviteApprovalRequest" -> listener.onInviteApprovalRequest(
                        uuid(event, "inviteId"), uuid(event, "worldSessionId"),
                        user(event, "inviter"), user(event, "invitee"));
                case "friendRequestDeclined" -> listener.onFriendRequestDeclined(
                        uuid(event, "requestId"));
                case "friendRemoved" -> listener.onFriendRemoved(uuid(event, "userId"));
                case "presenceUpdate" -> listener.onPresenceUpdate(uuid(event, "userId"));
                case "worldPolicyChanged" -> listener.onWorldPolicyChanged(
                        uuid(event, "worldSessionId"), event.get("invitePolicy").getAsString());
                default -> LOGGER.log(Level.DEBUG, "unknown signaling event: {0}",
                        event.get("type"));
            }
        } catch (RuntimeException ex) {
            LOGGER.log(Level.DEBUG, "failed to handle signaling event", ex);
        }
    }

    private UUID uuid(JsonObject event, String key) {
        return UUID.fromString(event.get(key).getAsString());
    }

    private Dtos.UserDto user(JsonObject event, String key) {
        return gson.fromJson(event.get(key), Dtos.UserDto.class);
    }
}
