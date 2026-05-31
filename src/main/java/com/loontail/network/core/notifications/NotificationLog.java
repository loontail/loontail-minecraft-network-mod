package com.loontail.network.core.notifications;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Local-only notification history with a bounded size and TTL. Nothing is sent
 * to or stored on the server; tokens are never recorded.
 */
public class NotificationLog {

    private static final int MAX_ENTRIES = 50;
    private static final long TTL_MILLIS = 60L * 60L * 1000L; // 1 hour

    private final Deque<Notification> entries = new ArrayDeque<>();

    public synchronized void add(Notification notification) {
        entries.addFirst(notification);
        while (entries.size() > MAX_ENTRIES) {
            entries.removeLast();
        }
    }

    /** A defensive copy of current, non-expired notifications (newest first). */
    public synchronized List<Notification> snapshot(long nowMillis) {
        entries.removeIf(entry -> nowMillis - entry.createdAtMillis() > TTL_MILLIS);
        return new ArrayList<>(entries);
    }

    public synchronized void clear() {
        entries.clear();
    }
}
