package com.loontail.network.core.notifications;

/**
 * A single local notification entry. Stored only in memory on the client; it
 * never contains tokens or other sensitive data.
 */
public record Notification(
        Kind kind,
        String title,
        String body,
        long createdAtMillis
) {
    public enum Kind {
        FRIEND_REQUEST,
        FRIEND_ACCEPTED,
        JOIN_REQUEST,
        JOIN_ACCEPTED,
        JOIN_DECLINED,
        INVITE,
        INVITE_APPROVAL,
        ERROR,
        INFO
    }
}
