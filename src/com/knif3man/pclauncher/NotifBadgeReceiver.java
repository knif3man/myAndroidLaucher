package com.knif3man.pclauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Refreshes the bell badge when NotifService reports a change. */
public class NotifBadgeReceiver extends BroadcastReceiver {

    private final HomeActivity activity;

    public NotifBadgeReceiver(HomeActivity activity) {
        this.activity = activity;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        activity.updateNotificationBadge();
    }
}
