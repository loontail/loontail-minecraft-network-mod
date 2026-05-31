package com.loontail.network.fabric.client.ui.screen;

/**
 * A Loontail screen that can reload itself when a signaling event arrives while
 * it is open (e.g. a new friend/join request or invite). The client event
 * listener calls this on whichever Loontail screen is currently showing.
 */
public interface RefreshableScreen {

    void requestRefresh();
}
