package com.knif3man.pclauncher;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects recent notifications so the launcher can show them in its own panel.
 * Requires the user to grant "Notification access" in system settings.
 */
public class NotifService extends NotificationListenerService {

    public static final String ACTION_CHANGED = "com.knif3man.pclauncher.NOTIFICATIONS_CHANGED";

    public static class Item {
        public String key;
        public String pkg;
        public String app;
        public String title;
        public String text;
        public long time;
        public PendingIntent intent;
        public boolean read;
    }

    private static final List<Item> ITEMS = new ArrayList<>();
    private static final int MAX = 40;

    private static NotifService instance;
    private static Context appContext;

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        appContext = getApplicationContext();
    }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    public static List<Item> snapshot() {
        synchronized (ITEMS) {
            return new ArrayList<>(ITEMS);
        }
    }

    public static int unreadCount() {
        synchronized (ITEMS) {
            int n = 0;
            for (Item item : ITEMS) if (!item.read) n++;
            return n;
        }
    }

    public static void open(Context context, Item item) {
        if (item.intent != null) {
            try {
                item.intent.send();
                return;
            } catch (Exception ignored) { }
        }
        try {
            Intent launch = context.getPackageManager().getLaunchIntentForPackage(item.pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(launch);
            }
        } catch (Exception ignored) { }
    }

    /**
     * Marks a notification as read and tries to dismiss it from the system shade.
     * Dismissing is only possible while the listener service is connected.
     */
    public static void markRead(String key) {
        boolean changed = false;
        synchronized (ITEMS) {
            for (Item item : ITEMS) {
                if (item.key.equals(key) && !item.read) {
                    item.read = true;
                    changed = true;
                }
            }
        }
        NotifService service = instance;
        if (service != null) {
            try {
                service.cancelNotification(key);
            } catch (Exception ignored) { }
        }
        if (changed) broadcastChanged();
    }

    private static void broadcastChanged() {
        if (appContext == null) return;
        try {
            appContext.sendBroadcast(new Intent(ACTION_CHANGED).setPackage(appContext.getPackageName()));
        } catch (Exception ignored) { }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;

        Bundle extras = n.extras;
        Item item = new Item();
        item.key = sbn.getKey();
        item.pkg = sbn.getPackageName();
        item.time = sbn.getPostTime();
        item.intent = n.contentIntent;
        item.app = appLabel(item.pkg);
        item.title = text(extras.getCharSequence(Notification.EXTRA_TITLE));
        item.text = text(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (TextUtils.isEmpty(item.text)) {
            item.text = text(extras.getCharSequence(Notification.EXTRA_TEXT));
        }
        if (TextUtils.isEmpty(item.title) && TextUtils.isEmpty(item.text)) return;

        synchronized (ITEMS) {
            for (int i = ITEMS.size() - 1; i >= 0; i--) {
                if (item.key.equals(ITEMS.get(i).key)) ITEMS.remove(i);
            }
            ITEMS.add(0, item);
            while (ITEMS.size() > MAX) ITEMS.remove(ITEMS.size() - 1);
        }
        broadcastChanged();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        synchronized (ITEMS) {
            for (int i = ITEMS.size() - 1; i >= 0; i--) {
                if (sbn.getKey().equals(ITEMS.get(i).key)) ITEMS.remove(i);
            }
        }
        broadcastChanged();
    }

    private String appLabel(String pkg) {
        try {
            return String.valueOf(getPackageManager()
                    .getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    private String text(CharSequence cs) {
        if (cs == null) return "";
        String s = cs.toString().replace('\n', ' ').trim();
        return s.length() > 160 ? s.substring(0, 160) + "…" : s;
    }
}
