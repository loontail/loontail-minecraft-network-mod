package com.loontail.network.core.relay;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Tracks active relay tunnels and exposes the guest/host entry points used by
 * the join flow. Relays are closed together when the player leaves a world or
 * disconnects from the network.
 */
public class RelayManager {

    private final HttpClient httpClient;
    private final String wsBaseUrl;
    private final Supplier<String> sessionTokenSupplier;
    private final IntSupplier lanPortSupplier;

    private final CopyOnWriteArrayList<Runnable> closers = new CopyOnWriteArrayList<>();

    public RelayManager(String wsBaseUrl,
                        Supplier<String> sessionTokenSupplier,
                        IntSupplier lanPortSupplier) {
        this.wsBaseUrl = wsBaseUrl;
        this.sessionTokenSupplier = sessionTokenSupplier;
        this.lanPortSupplier = lanPortSupplier;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /**
     * Start a guest tunnel and return the local port to Direct Connect to.
     */
    public CompletableFuture<Integer> startGuest(UUID relaySessionId, String ticketToken) {
        GuestRelay relay = new GuestRelay(httpClient, wsBaseUrl, relaySessionId, ticketToken);
        closers.add(relay::close);
        return relay.start();
    }

    /**
     * Start a host tunnel for an arriving guest, bridging to the LAN world.
     */
    public CompletableFuture<Void> startHost(UUID relaySessionId) {
        int lanPort = lanPortSupplier.getAsInt();
        if (lanPort <= 0) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("world is not open to LAN"));
        }
        String sessionToken = sessionTokenSupplier.get();
        HostRelay relay = new HostRelay(httpClient, wsBaseUrl, relaySessionId, sessionToken, lanPort);
        closers.add(relay::close);
        return relay.start();
    }

    public void closeAll() {
        for (Runnable closer : closers) {
            closer.run();
        }
        closers.clear();
    }
}
