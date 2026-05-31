package com.loontail.network.fabric.client;

import com.loontail.network.core.LoontailNetwork;
import com.loontail.network.core.MainThreadExecutor;
import com.loontail.network.core.NetworkConfig;
import com.loontail.network.core.api.Dtos;
import com.loontail.network.core.model.MinecraftSessionData;
import com.loontail.network.core.signaling.SignalingClient;
import com.loontail.network.fabric.LoontailNetworkMod;
import com.loontail.network.fabric.client.session.FabricSessionReader;
import com.loontail.network.fabric.client.ui.NetworkToasts;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.Text;
import net.minecraft.util.NetworkUtils;

import java.util.UUID;

/**
 * Client entrypoint. Wires the core network into the Fabric lifecycle:
 * bootstraps at the title screen (so the UI works from the main menu),
 * connects signaling, advertises the host's world when it is opened to LAN,
 * and tears relays down on disconnect.
 */
public class LoontailNetworkClient implements ClientModInitializer {

    private static LoontailNetworkClient instance;

    private LoontailNetwork network;
    private SignalingClient signaling;
    private boolean bootstrapped;
    private boolean bootstrapInProgress;
    private int advertisedLanPort = -1;
    /** The integrated server we've already tried to auto-open (once per world). */
    private IntegratedServer autoLanAttemptedFor;

    private int tickCounter;
    private int nextBootstrapTick;

    // Deferred join: connecting to the relay tunnel must happen only after the
    // client has fully left its current world, so we stage it across ticks.
    private volatile Dtos.JoinTicketDto pendingTicket;
    private boolean leaveRequested;

    // The world session we are currently connected to as a guest (via relay).
    // Lets the UI offer friend-of-friend invites into a friend's world.
    private volatile UUID joinedWorldSessionId;
    // Whether that world permits friend-of-friend invites (host setting at join
    // time); gates the guest's "invite a friend" affordance.
    private volatile boolean joinedWorldAllowsFoF;

    /** The world session we joined as a guest, or {@code null} when not a guest. */
    public static UUID joinedWorldSessionId() {
        LoontailNetworkClient self = instance;
        return self != null ? self.joinedWorldSessionId : null;
    }

    /** Whether the world we joined as a guest allows friend-of-friend invites. */
    public static boolean joinedWorldAllowsFriendInvites() {
        LoontailNetworkClient self = instance;
        return self != null && self.joinedWorldAllowsFoF;
    }

    /** Update the cached friend-of-friend flag when the host of the world we are
     *  a guest in toggles its invite policy live. No-op for other worlds. */
    public static void onJoinedWorldPolicyChanged(UUID worldSessionId, String invitePolicy) {
        LoontailNetworkClient self = instance;
        if (self != null && worldSessionId != null
                && worldSessionId.equals(self.joinedWorldSessionId)) {
            self.joinedWorldAllowsFoF = "friends_of_friends".equals(invitePolicy);
        }
    }

    /**
     * Queue a connect to a friend's world via relay. Safe to call from any
     * thread; the work is performed on the client thread by the tick handler.
     */
    public static void requestConnect(Dtos.JoinTicketDto ticket) {
        LoontailNetworkClient self = instance;
        if (self != null) {
            self.leaveRequested = false;
            self.pendingTicket = ticket;
        }
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        NetworkConfig config = NetworkConfigLoader.load();
        MainThreadExecutor mainThread = new FabricMainThreadExecutor();
        this.network = LoontailNetwork.init(config, mainThread);
        ClientEventListener listener = new ClientEventListener(network, mainThread);
        this.signaling = new SignalingClient(config.wsBaseUrl(), network.session()::token, listener);

        com.loontail.network.fabric.client.ui.menu.MenuNetworkController.register();

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onLeaveWorld());
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);

        LoontailNetworkMod.LOGGER.info("Loontail Network client ready (service: {})",
                config.httpBaseUrl());
    }

    /**
     * Bootstrap against the service as soon as the Minecraft session is
     * available — at the title screen, before entering any world — so the
     * network UI works from the main menu. Retries with a cooldown on failure.
     */
    private void ensureBootstrapped(MinecraftClient client) {
        if (bootstrapped || bootstrapInProgress || tickCounter < nextBootstrapTick) {
            return;
        }
        MinecraftSessionData session = FabricSessionReader.read(client);
        if (session.minecraftUuid() == null) {
            return;
        }
        bootstrapInProgress = true;
        String minecraftVersion = SharedConstants.getGameVersion().getName();
        network.bootstrap(session, minecraftVersion, "fabric")
                .whenComplete((response, error) -> client.execute(() -> {
                    bootstrapInProgress = false;
                    if (error != null || response == null) {
                        nextBootstrapTick = tickCounter + 100; // retry in ~5s
                        LoontailNetworkMod.LOGGER.warn("Bootstrap failed: {}",
                                String.valueOf(error));
                    } else {
                        bootstrapped = true;
                        signaling.connect();
                        com.loontail.network.fabric.client.ui.menu.MenuNetworkController.refresh();
                        NetworkToasts.show(client,
                                Text.translatable("loontail.network.toast.connected"),
                                Text.literal(response.user().username()));
                    }
                }));
    }

    private void onLeaveWorld() {
        network.relay().closeAll();
        // If we were hosting, explicitly close the backend world session (which
        // also resets presence and closes relays); otherwise just go back to the
        // plain online/menu state.
        if (network.presence().isHostingWorld()) {
            network.presence().closeWorld();
        } else {
            network.presence().setOnlineMenu();
        }
        advertisedLanPort = -1;
        autoLanAttemptedFor = null;
        joinedWorldSessionId = null;
        joinedWorldAllowsFoF = false;
    }

    private void onClientTick(MinecraftClient client) {
        tickCounter++;
        ensureBootstrapped(client);
        handlePendingConnect(client);

        // Publishing to LAN doesn't need the network session, so do it even
        // before/without bootstrap (keeps same-network LAN play working when
        // the backend is unreachable). Advertising it below does need a session.
        IntegratedServer server = client.getServer();
        if (server == null) {
            autoLanAttemptedFor = null;
        } else if (!server.isRemote()) {
            maybeAutoOpenToLan(client, server);
        }

        if (!bootstrapped) {
            return;
        }

        boolean lanOpen = server != null && server.isRemote();
        if (lanOpen) {
            int port = server.getServerPort();
            if (port > 0 && advertisedLanPort != port) {
                advertisedLanPort = port;
                // Loontail identity is handled by the network service (friends +
                // join tickets), not by Mojang. Run the LAN world in offline mode
                // so relayed guests aren't rejected with "Invalid session".
                server.setOnlineMode(false);
                network.presence().openWorld(false, port).exceptionally(error -> {
                    LoontailNetworkMod.LOGGER.warn("Failed to advertise world: {}",
                            String.valueOf(error));
                    return null;
                });
            }
        } else if (advertisedLanPort != -1) {
            advertisedLanPort = -1;
            network.presence().closeWorld();
        }
    }

    /**
     * Publish the current singleplayer world to LAN automatically, once per
     * world. Skipped while a relay join is being staged (we're leaving), when
     * disabled in config, or when already attempted for this server instance.
     * A failure is surfaced as a toast and not retried for the same world.
     */
    private void maybeAutoOpenToLan(MinecraftClient client, IntegratedServer server) {
        if (!network.config().autoOpenToLan() || pendingTicket != null || leaveRequested) {
            return;
        }
        if (autoLanAttemptedFor == server) {
            return;
        }
        // openToLan broadcasts the LAN session using the client's own play
        // network handler and profile, which only exist once the client has
        // finished joining its integrated server. Wait for that (retry next
        // tick) instead of crashing with a null network handler.
        if (client.world == null || client.player == null || client.getNetworkHandler() == null) {
            return;
        }
        autoLanAttemptedFor = server;
        int port = NetworkUtils.findLocalPort();
        boolean opened = server.openToLan(server.getDefaultGameMode(),
                network.config().openToLanAllowCommands(), port);
        if (opened) {
            LoontailNetworkMod.LOGGER.info("Auto-opened world to LAN on port {}", port);
        } else {
            LoontailNetworkMod.LOGGER.warn("Auto open-to-LAN failed on port {}", port);
            NetworkToasts.show(client,
                    Text.translatable("loontail.network.toast.lan_failed"),
                    Text.translatable("loontail.network.toast.lan_failed.body"));
        }
    }

    /**
     * Drive a deferred relay join: first leave the current world (so the
     * integrated-server teardown isn't re-entered by ConnectScreen), then,
     * once out, open the guest tunnel and connect to it.
     */
    private void handlePendingConnect(MinecraftClient client) {
        Dtos.JoinTicketDto ticket = pendingTicket;
        if (ticket == null) {
            return;
        }

        if (client.world != null || client.getServer() != null) {
            if (!leaveRequested) {
                leaveRequested = true;
                if (client.world != null) {
                    client.world.disconnect();
                }
                client.disconnect();
            }
            return;
        }

        // Fully out of any world now: safe to open the tunnel and connect.
        pendingTicket = null;
        leaveRequested = false;
        network.join().connectWithTicket(ticket).whenComplete((port, error) ->
                client.execute(() -> {
                    if (error == null && port != null) {
                        joinedWorldSessionId = ticket.worldSessionId();
                        joinedWorldAllowsFoF = ticket.allowsFriendOfFriend();
                        WorldConnector.connect(client, port);
                    } else {
                        LoontailNetworkMod.LOGGER.warn("Failed to open guest tunnel", error);
                        NetworkToasts.show(client,
                                Text.translatable("loontail.network.toast.error"),
                                Text.translatable("loontail.network.error.unavailable"));
                    }
                }));
    }
}
