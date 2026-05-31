package com.loontail.network.core.session;

import com.loontail.network.core.api.Dtos;

/**
 * Holds the current network session token and identity in memory. The token is
 * never persisted to disk and never logged.
 */
public class NetworkSessionManager {

    private volatile String token;
    private volatile Dtos.UserDto currentUser;
    private volatile String expiresAt;

    public void apply(Dtos.BootstrapResponse response) {
        this.token = response.token();
        this.currentUser = response.user();
        this.expiresAt = response.expiresAt();
    }

    /** Token accessor for the API client's auth supplier. */
    public String token() {
        return token;
    }

    public Dtos.UserDto currentUser() {
        return currentUser;
    }

    public String expiresAt() {
        return expiresAt;
    }

    public boolean isAuthenticated() {
        return token != null && !token.isBlank();
    }

    public void clear() {
        this.token = null;
        this.currentUser = null;
        this.expiresAt = null;
    }
}
