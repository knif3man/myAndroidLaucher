package com.knif3man.pclauncher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;

import java.io.InputStream;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class HomeActivity extends Activity {

    private static final String PREF = "pc";
    private static final int REQ_PICK_WALL = 1001;
    private static final int REQ_STORAGE = 1002;
    private static final int REQ_NOTIFICATIONS = 1003;
    private final List<View> tiles = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", new Locale("ru"));
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("EEE, d MMM", new Locale("ru"));

    private final BroadcastReceiver notifReceiver = new NotifBadgeReceiver(this);

    private ImageView wall;
    private TextView clock, date, status;
    private TextView bellBadge;
    private ImageView netIcon;
    private ImageView vpnIcon;
    private SharedPreferences prefs;
    private PackageManager pm;
    private List<AppEntry> allApps = new ArrayList<>();
    private List<AppEntry> shownApps = new ArrayList<>();
    private String movingKey = null;

    private static final String[][] THEMES = {
            // имя, фон панели, текст, акцент
            {"Breeze (KDE)", "#CC232629", "#EFF0F1", "#3DAEE9"},
            {"Adwaita (GNOME)", "#CC303030", "#FFFFFF", "#3584E4"},
            {"Papirus", "#CC2B2B2B", "#FFFFFF", "#4A90D9"},
            {"Windows 11", "#CC1F1F1F", "#FFFFFF", "#0078D4"},
            {"macOS", "#CC1E1E1E", "#F5F5F7", "#0A84FF"},
            {"Nord", "#CC2E3440", "#ECEFF4", "#88C0D0"},
            {"Dracula", "#CC282A36", "#F8F8F2", "#BD93F9"}
    };

    private static final java.util.Map<String, Integer> PAPIRUS = new java.util.HashMap<>();
    static {
        PAPIRUS.put("com.google.android.youtube.tv", R.drawable.papirus_youtube);
        PAPIRUS.put("com.google.android.youtube.tvmusic", R.drawable.papirus_youtubemusic);
        PAPIRUS.put("org.videolan.vlc", R.drawable.papirus_vlc);
        PAPIRUS.put("org.jellyfin.androidtv", R.drawable.papirus_jellyfin);
        PAPIRUS.put("com.limelight", R.drawable.papirus_moonlight);
        PAPIRUS.put("com.yandex.browser.tv", R.drawable.papirus_yandexbrowser);
        PAPIRUS.put("com.vk.tv", R.drawable.papirus_vk);
        PAPIRUS.put("com.android.vending", R.drawable.papirus_googleplay);
    }

    private int themeIndex() {
        String name = prefs.getString("theme", THEMES[0][0]);
        for (int i = 0; i < THEMES.length; i++) if (THEMES[i][0].equals(name)) return i;
        return 0;
    }

    private int themeBar() { return Color.parseColor(THEMES[themeIndex()][1]); }
    private int themeText() { return Color.parseColor(THEMES[themeIndex()][2]); }
    private int themeAccent() { return Color.parseColor(THEMES[themeIndex()][3]); }

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private GradientDrawable round(int fill, int strokeWidth, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(14));
        g.setColor(fill);
        if (strokeWidth > 0) g.setStroke(strokeWidth, stroke);
        return g;
    }

    private StateListDrawable focusBg() {
        int accent = themeAccent();
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, round(withAlpha(accent, 0x44), dp(2), accent));
        d.addState(new int[]{android.R.attr.state_pressed}, round(withAlpha(accent, 0x66), 0, accent));
        d.addState(new int[]{}, round(Color.TRANSPARENT, 0, Color.TRANSPARENT));
        return d;
    }

    private void applyTheme() {
        View topbar = findViewById(R.id.topbar);
        if (topbar != null) topbar.setBackgroundColor(themeBar());
        View scrim = findViewById(R.id.scrim);
        if (scrim != null) scrim.setBackgroundColor(withAlpha(themeBar(), 0x55));
        if (clock != null) clock.setTextColor(themeText());
        if (date != null) date.setTextColor(withAlpha(themeText(), 0xCC));
        if (status != null) status.setTextColor(withAlpha(themeText(), 0xCC));
        int tint = themeText();
        if (netIcon != null) netIcon.setColorFilter(tint);
        if (vpnIcon != null) { vpnIcon.setColorFilter(tint); vpnIcon.setBackground(focusBg()); }
        View bell = findViewById(R.id.bell_icon);
        if (bell != null) { ((ImageView) bell).setColorFilter(tint); bell.setBackground(focusBg()); }
        View gear = findViewById(R.id.taskbar_settings);
        if (gear != null) { ((ImageView) gear).setColorFilter(tint); gear.setBackground(focusBg()); }
        if (netIcon != null) netIcon.setBackground(focusBg());
    }

    private void chooseTheme() {
        final String[] names = new String[THEMES.length];
        for (int i = 0; i < THEMES.length; i++) names[i] = THEMES[i][0];
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Цветовая схема")
                .setSingleChoiceItems(names, themeIndex(), (d, which) -> {
                    prefs.edit().putString("theme", names[which]).apply();
                    d.dismiss();
                    applyTheme();
                    build();
                    focusFirst();
                })
                .show();
    }

    private static class AppEntry {
        String key, pkg, activity, label;
        ResolveInfo ri;
    }

    private void scheduleTick() {
        handler.postDelayed(() -> {
            Date now = new Date();
            clock.setText(timeFmt.format(now));
            date.setText(dateFmt.format(now));
            updateNetwork();
            scheduleTick();
        }, 15000);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.home);

        pm = getPackageManager();
        prefs = getSharedPreferences(PREF, MODE_PRIVATE);
        try {
            IntentFilter filter = new IntentFilter(NotifService.ACTION_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(notifReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(notifReceiver, filter);
            }
        } catch (Exception ignored) { }
        requestNotificationPermissionIfNeeded();

        wall = findViewById(R.id.wall);
        loadWallpaper();

        clock = findViewById(R.id.clock);
        date = findViewById(R.id.date);
        status = findViewById(R.id.status);
        netIcon = findViewById(R.id.net_icon);
        vpnIcon = findViewById(R.id.vpn_icon);
        bellBadge = findViewById(R.id.bell_badge);
        findViewById(R.id.taskbar_settings).setOnClickListener(v -> showSettings());
        findViewById(R.id.bell_icon).setOnClickListener(v -> openNotifications());
        netIcon.setOnClickListener(v -> openNetworkSettings());
        vpnIcon.setOnClickListener(v -> openVpnSettings());

        Date now = new Date();
        clock.setText(timeFmt.format(now));
        date.setText(dateFmt.format(now));
        scheduleTick();
        applyTheme();
        build();
        updateNotificationBadge();
    }

    @Override protected void onResume() {
        super.onResume();
        allApps.clear();
        build();
        updateNetwork();
        updateNotificationBadge();
        focusFirst();
    }

    @Override public void onBackPressed() {
        if (movingKey != null) { movingKey = null; build(); focusFirst(); return; }
        // stay on the desktop, like a PC
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(notifReceiver); } catch (Exception ignored) { }
        super.onDestroy();
    }

    // ---------------- wallpaper ----------------

    private File customWallFile() {
        return new File(getFilesDir(), "wall_custom.jpg");
    }

    private void loadWallpaper() {
        File custom = customWallFile();
        Bitmap bmp = custom.isFile() ? decodeWallpaper(custom) : null;
        if (bmp != null) {
            wall.setImageBitmap(bmp);
            return;
        }
        try (InputStream in = getAssets().open("wall.jpg")) {
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = 2;
            bmp = BitmapFactory.decodeStream(in, null, opt);
            if (bmp != null) wall.setImageBitmap(bmp);
        } catch (Exception ignored) { }
    }

    private Bitmap decodeWallpaper(File f) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int reqW = getResources().getDisplayMetrics().widthPixels;
            int reqH = getResources().getDisplayMetrics().heightPixels;
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= reqW
                    && bounds.outHeight / (sample * 2) >= reqH) sample *= 2;

            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), opt);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    private boolean saveWallpaperFrom(Uri uri) {
        File tmp = new File(getFilesDir(), "wall_custom.tmp");
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(tmp)) {
            if (in == null) return false;
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (Exception e) {
            tmp.delete();
            return false;
        }
        File dst = customWallFile();
        if (!tmp.renameTo(dst)) {
            tmp.delete();
            return false;
        }
        return true;
    }

    private void chooseWallpaper() {
        final String[] items = {"Изображения на устройстве", "Системный выбор…", "Стандартные обои"};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Обои")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        if (hasImagePermission()) scanImagesThenShow();
                        else requestPermissions(new String[]{imagePermission()}, REQ_STORAGE);
                    } else if (which == 1) {
                        pickWallpaper();
                    } else {
                        resetWallpaper();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private String imagePermission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasImagePermission() {
        return granted(imagePermission());
    }

    private boolean granted(String permission) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasNotificationPermission() {
        return Build.VERSION.SDK_INT < 33
                || granted(Manifest.permission.POST_NOTIFICATIONS);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (hasNotificationPermission() || prefs.getBoolean("asked_notif", false)) return;
        prefs.edit().putBoolean("asked_notif", true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
    }

    private void showPermissions() {
        final String[] items = {
                "Доступ к файлам: " + (hasImagePermission() ? "разрешён" : "нет"),
                "Показ уведомлений: " + (hasNotificationPermission() ? "разрешён" : "нет"),
                "Доступ к уведомлениям: " + (hasNotificationAccess() ? "разрешён" : "нет"),
                "Настройки приложения"
        };
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Разрешения")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        if (hasImagePermission()) {
                            Toast.makeText(this, "Доступ к файлам уже разрешён", Toast.LENGTH_SHORT).show();
                        } else {
                            requestPermissions(new String[]{imagePermission()}, REQ_STORAGE);
                        }
                    } else if (which == 1) {
                        if (hasNotificationPermission()) {
                            Toast.makeText(this, "Уведомления уже разрешены", Toast.LENGTH_SHORT).show();
                        } else if (Build.VERSION.SDK_INT >= 33) {
                            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
                        } else {
                            openNotificationSettings();
                        }
                    } else if (which == 2) {
                        if (hasNotificationAccess()) {
                            Toast.makeText(this, "Доступ к уведомлениям уже разрешён", Toast.LENGTH_SHORT).show();
                        } else {
                            openNotificationAccessSettings();
                        }
                    } else {
                        openAppDetails();
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void openNotificationSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
        } catch (Exception e) {
            openAppDetails();
        }
    }

    private void openAppDetails() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) { }
    }

    private static class ImageItem {
        final Uri uri;
        final String name;
        final long date;

        ImageItem(Uri uri, String name, long date) {
            this.uri = uri;
            this.name = name;
            this.date = date;
        }
    }

    private void scanImagesThenShow() {
        Toast.makeText(this, "Поиск изображений…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<ImageItem> found = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            collectMediaStoreImages(found, seen);
            for (File dir : imageDirs()) collectImageFiles(dir, 0, found, seen);
            Collections.sort(found, (a, b) -> Long.compare(b.date, a.date));
            final List<ImageItem> result = found.size() > 80
                    ? new ArrayList<>(found.subList(0, 80)) : found;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) showWallpaperChooser(result);
            });
        }, "wallpaper-scan").start();
    }

    private void collectMediaStoreImages(List<ImageItem> out, Set<String> seen) {
        String[] projection = {
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_MODIFIED
        };
        try (Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection, null, null, MediaStore.Images.Media.DATE_MODIFIED + " DESC")) {
            if (c == null) return;
            int idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID);
            int nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME);
            int sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE);
            int dateCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED);
            while (c.moveToNext() && out.size() < 400) {
                String name = c.getString(nameCol);
                long size = c.getLong(sizeCol);
                if (!seen.add(name + "|" + size)) continue;
                Uri uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        c.getLong(idCol));
                out.add(new ImageItem(uri, name != null ? name : "image",
                        c.getLong(dateCol) * 1000L));
            }
        } catch (Exception ignored) { }
    }

    private List<File> imageDirs() {
        List<File> dirs = new ArrayList<>();
        File ext = Environment.getExternalStorageDirectory();
        if (ext != null) {
            for (String name : new String[]{"Pictures", "DCIM", "Download", "Movies", "Documents", "Images"}) {
                File d = new File(ext, name);
                if (d.isDirectory()) dirs.add(d);
            }
        }
        File[] volumes = new File("/storage").listFiles();
        if (volumes != null) {
            for (File v : volumes) {
                String name = v.getName();
                if ("emulated".equals(name) || "self".equals(name)) continue;
                if (v.isDirectory()) dirs.add(v);
            }
        }
        return dirs;
    }

    private void collectImageFiles(File dir, int depth, List<ImageItem> out, Set<String> seen) {
        if (depth > 3 || out.size() >= 400) return;
        File[] files;
        try {
            files = dir.listFiles();
        } catch (Exception e) {
            return;
        }
        if (files == null) return;
        for (File f : files) {
            if (out.size() >= 400) return;
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (depth < 3 && !"Android".equals(name)) collectImageFiles(f, depth + 1, out, seen);
            } else if (isImageFile(name)) {
                Uri uri = Uri.fromFile(f);
                if (seen.add(name + "|" + f.length())) {
                    out.add(new ImageItem(uri, name, f.lastModified()));
                }
            }
        }
    }

    private boolean isImageFile(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")
                || n.endsWith(".webp") || n.endsWith(".bmp");
    }

    private void showWallpaperChooser(final List<ImageItem> images) {
        if (images.isEmpty()) {
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Изображения не найдены")
                    .setMessage("В памяти устройства не нашлось картинок. Проверьте доступ к файлам "
                            + "или выберите изображение через системный выбор.")
                    .setPositiveButton("Системный выбор", (d, w) -> pickWallpaper())
                    .setNeutralButton("Назад", (d, w) -> chooseWallpaper())
                    .setNegativeButton("Закрыть", null)
                    .show();
            return;
        }

        final int screenW = getResources().getDisplayMetrics().widthPixels;
        final int screenH = getResources().getDisplayMetrics().heightPixels;
        final SimpleDateFormat fmt = new SimpleDateFormat("dd.MM.yyyy HH:mm", new Locale("ru"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(8), dp(20), dp(8));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(screenH * 0.58f)));

        ScrollView scroll = new ScrollView(this);
        content.addView(scroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.38f));

        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(16), 0, 0, 0);
        content.addView(right, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.62f));

        final ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackgroundColor(0xFF101010);
        right.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final TextView caption = new TextView(this);
        caption.setTextColor(Color.WHITE);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        caption.setSingleLine(true);
        caption.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        caption.setPadding(0, dp(8), 0, 0);
        right.addView(caption, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        buttons.setPadding(0, dp(10), 0, 0);
        Button apply = new Button(this);
        apply.setText("Применить");
        Button back = new Button(this);
        back.setText("Назад");
        Button cancel = new Button(this);
        cancel.setText("Отмена");
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = dp(8);
        buttons.addView(apply, bp);
        buttons.addView(back, bp);
        buttons.addView(cancel, bp);
        root.addView(buttons, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog[] holder = new AlertDialog[1];
        final ImageItem[] selected = new ImageItem[1];
        final String[] pending = {null};
        final boolean[] goBack = {false};

        TextView firstRow = null;
        for (int i = 0; i < images.size(); i++) {
            final ImageItem item = images.get(i);
            TextView row = new TextView(this);
            row.setText(item.name + "\n" + fmt.format(new Date(item.date)));
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            row.setTextColor(themeText());
            row.setMaxLines(2);
            row.setEllipsize(TextUtils.TruncateAt.END);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setFocusable(true);
            row.setFocusableInTouchMode(true);
            row.setClickable(true);
            row.setBackground(focusBg());
            row.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) {
                    selected[0] = item;
                    loadChooserPreview(holder[0], preview, caption, item, pending);
                }
            });
            row.setOnClickListener(v -> {
                selected[0] = item;
                loadChooserPreview(holder[0], preview, caption, item, pending);
            });
            list.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (i == 0) firstRow = row;
        }

        holder[0] = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Обои")
                .setView(root)
                .create();

        apply.setOnClickListener(v -> {
            if (selected[0] == null) return;
            if (saveWallpaperFrom(selected[0].uri)) {
                loadWallpaper();
                Toast.makeText(this, "Обои обновлены", Toast.LENGTH_SHORT).show();
                holder[0].dismiss();
            } else {
                Toast.makeText(this, "Не удалось открыть изображение", Toast.LENGTH_SHORT).show();
            }
        });
        back.setOnClickListener(v -> {
            goBack[0] = true;
            holder[0].dismiss();
        });
        cancel.setOnClickListener(v -> holder[0].dismiss());
        holder[0].setOnDismissListener(d -> {
            if (goBack[0]) chooseWallpaper();
        });

        holder[0].show();
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().setLayout(Math.round(screenW * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        selected[0] = images.get(0);
        loadChooserPreview(holder[0], preview, caption, images.get(0), pending);
        if (firstRow != null) {
            final TextView focusRow = firstRow;
            focusRow.post(focusRow::requestFocus);
        }
    }

    private void loadChooserPreview(AlertDialog dialog, ImageView preview, TextView caption,
                                    ImageItem item, String[] pending) {
        if (dialog == null) return;
        caption.setText(item.name);
        final String uriKey = item.uri.toString();
        pending[0] = uriKey;
        new Thread(() -> {
            final Bitmap bmp = decodeUri(item.uri);
            runOnUiThread(() -> {
                if (dialog.isShowing() && uriKey.equals(pending[0]) && bmp != null) {
                    preview.setImageBitmap(bmp);
                }
            });
        }, "wallpaper-preview").start();
    }

    private Bitmap decodeUri(Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int reqW = getResources().getDisplayMetrics().widthPixels;
            int reqH = getResources().getDisplayMetrics().heightPixels;
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= reqW
                    && bounds.outHeight / (sample * 2) >= reqH) sample *= 2;

            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                return BitmapFactory.decodeStream(in, null, opt);
            }
        } catch (OutOfMemoryError | Exception e) {
            return null;
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        if (request == REQ_STORAGE) {
            if (granted) {
                scanImagesThenShow();
            } else {
                Toast.makeText(this, "Доступ к файлам не выдан, открою системный выбор",
                        Toast.LENGTH_SHORT).show();
                pickWallpaper();
            }
        } else if (request == REQ_NOTIFICATIONS) {
            Toast.makeText(this, granted ? "Уведомления разрешены" : "Уведомления запрещены",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void pickWallpaper() {
        if (Build.VERSION.SDK_INT >= 33) {
            Intent pick = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
            try {
                startActivityForResult(pick, REQ_PICK_WALL);
                return;
            } catch (Exception ignored) { }
        }
        Intent get = new Intent(Intent.ACTION_GET_CONTENT)
                .setType("image/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(get, REQ_PICK_WALL);
            return;
        } catch (Exception ignored) { }
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(open, REQ_PICK_WALL);
        } catch (Exception e) {
            Toast.makeText(this, "На этом устройстве нет выбора изображений",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void resetWallpaper() {
        boolean deleted = customWallFile().delete();
        loadWallpaper();
        Toast.makeText(this, deleted ? "Стандартные обои" : "Обои уже стандартные",
                Toast.LENGTH_SHORT).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_PICK_WALL || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        String name = "Выбранное изображение";
        try {
            String last = uri.getLastPathSegment();
            if (last != null) name = last.substring(last.lastIndexOf('/') + 1);
        } catch (Exception ignored) { }
        ImageItem item = new ImageItem(uri, name, System.currentTimeMillis());
        showWallpaperChooser(Collections.singletonList(item));
    }

    // ---------------- data ----------------

    private String sortMode() { return prefs.getString("sort", "usage"); }

    private int cols() { return rows() == 1 ? 10 : 7; }
    private int rows() { return prefs.getInt("rows", 3); }

    private Set<String> hidden() {
        return new HashSet<>(prefs.getStringSet("hidden", Collections.emptySet()));
    }

    private int usage(String key) { return prefs.getInt("c:" + key, 0); }

    private List<String> manualOrder() {
        String raw = prefs.getString("order", "");
        List<String> out = new ArrayList<>();
        if (!raw.isEmpty()) Collections.addAll(out, raw.split("\n"));
        return out;
    }

    private void saveManualOrder(List<String> order) {
        prefs.edit().putString("order", TextUtils.join("\n", order)).apply();
    }

    private void loadAllApps() {
        Map<String, AppEntry> map = new java.util.LinkedHashMap<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                if (ri.activityInfo == null) continue;
                if (getPackageName().equals(ri.activityInfo.packageName)) continue;
                AppEntry e = new AppEntry();
                e.key = ri.activityInfo.packageName + "/" + ri.activityInfo.name;
                e.pkg = ri.activityInfo.packageName;
                e.activity = ri.activityInfo.name;
                e.label = String.valueOf(ri.loadLabel(pm));
                e.ri = ri;
                if (!map.containsKey(e.pkg)) map.put(e.pkg, e);
            }
        }
        allApps = new ArrayList<>(map.values());
        final Collator col = Collator.getInstance(new Locale("ru"));
        Collections.sort(allApps, (a, b) -> col.compare(a.label, b.label));
    }

    private List<AppEntry> computeShown() {
        Set<String> hid = hidden();
        List<AppEntry> list = new ArrayList<>();
        for (AppEntry e : allApps) if (!hid.contains(e.key)) list.add(e);

        String mode = sortMode();
        final Collator col = Collator.getInstance(new Locale("ru"));
        if ("manual".equals(mode)) {
            final Map<String, Integer> pos = new HashMap<>();
            List<String> order = manualOrder();
            for (int i = 0; i < order.size(); i++) pos.put(order.get(i), i);
            Collections.sort(list, (a, b) -> {
                int pa = pos.containsKey(a.key) ? pos.get(a.key) : Integer.MAX_VALUE;
                int pb = pos.containsKey(b.key) ? pos.get(b.key) : Integer.MAX_VALUE;
                if (pa != pb) return Integer.compare(pa, pb);
                return col.compare(a.label, b.label);
            });
        } else if ("usage".equals(mode)) {
            Collections.sort(list, (a, b) -> {
                int ua = usage(a.key), ub = usage(b.key);
                if (ua != ub) return Integer.compare(ub, ua);
                return col.compare(a.label, b.label);
            });
        } else {
            Collections.sort(list, (a, b) -> col.compare(a.label, b.label));
        }
        return list;
    }

    private void seedManualOrder() {
        if (prefs.contains("order")) return;
        saveManualOrder(keys(computeShownUnfiltered()));
    }

    private List<AppEntry> computeShownUnfiltered() {
        List<AppEntry> list = new ArrayList<>(allApps);
        final Collator col = Collator.getInstance(new Locale("ru"));
        Collections.sort(list, (a, b) -> col.compare(a.label, b.label));
        return list;
    }

    private List<String> keys(List<AppEntry> list) {
        List<String> k = new ArrayList<>();
        for (AppEntry e : list) k.add(e.key);
        return k;
    }

    // ---------------- UI ----------------

    private void build() {
        if (allApps.isEmpty()) loadAllApps();
        seedManualOrder();
        shownApps = computeShown();

        LinearLayout grid = findViewById(R.id.grid);
        grid.removeAllViews();
        tiles.clear();

        int cols = cols();
        int w = getResources().getDisplayMetrics().widthPixels;
        int pad = dp(40) * 2;
        int gap = dp(12);
        int tileW = (w - pad - gap * (cols - 1)) / cols;
        int rws = rows();
        int iconDp = rws == 1 ? 64 : (rws == 2 ? 84 : 60);
        int capacity = cols * rws;
        boolean overflow = shownApps.size() > capacity;
        int appCount = overflow ? capacity - 1 : shownApps.size();

        if (shownApps.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Все приложения скрыты. Откройте Настройки.");
            empty.setTextColor(Color.WHITE);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            grid.addView(empty);
        }

        LinearLayout row = null;
        int slot = 0;
        for (int i = 0; i < appCount; i++) {
            if (slot % cols == 0) row = newRow(grid);
            row.addView(makeTile(shownApps.get(i), tileW, iconDp), tileParams(tileW, slot % cols == 0 ? 0 : gap));
            slot++;
        }
        if (overflow) {
            if (slot % cols == 0) row = newRow(grid);
            row.addView(makeMoreTile(tileW, iconDp, shownApps.size() - appCount), tileParams(tileW, slot % cols == 0 ? 0 : gap));
        }
        updateStatus();
    }

    private LinearLayout newRow(LinearLayout grid) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.bottomMargin = dp(16);
        grid.addView(row, rp);
        return row;
    }

    private View makeMoreTile(int w, int iconDp, int rest) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setFocusable(true);
        t.setFocusableInTouchMode(true);
        t.setClickable(true);
        t.setBackground(focusBg());
        t.setPadding(dp(8), dp(10), dp(8), dp(8));

        ImageView dots = new ImageView(this);
        dots.setImageResource(R.drawable.ic_more);
        dots.setColorFilter(themeText());
        dots.setLayoutParams(new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp)));
        t.addView(dots);

        TextView tv = new TextView(this);
        tv.setText("Ещё (" + rest + ")");
        tv.setTextColor(themeText());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setGravity(Gravity.CENTER);
        tv.setShadowLayer(6f, 0f, 2f, 0xCC000000);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = dp(6);
        t.addView(tv, tp);

        t.setOnClickListener(v -> showAllApps());
        tiles.add(t);
        return t;
    }

    private void showAllApps() {
        final List<AppEntry> list = new ArrayList<>(shownApps);
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) labels[i] = list.get(i).label;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Все приложения")
                .setItems(labels, (d, which) -> launchApp(list.get(which)))
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void launchApp(AppEntry e) {
        prefs.edit().putInt("c:" + e.key, usage(e.key) + 1).apply();
        Intent launch = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(e.pkg, e.activity))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(launch); } catch (Exception ignored) { }
    }

    private void updateStatus() {
        if (movingKey != null) {
            status.setText("Перемещение: стрелки — двигать, OK — готово");
            status.setVisibility(View.VISIBLE);
        } else {
            status.setVisibility(View.GONE);
        }
    }

    private void updateNetwork() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            boolean eth = false, wifi = false, vpn = false;
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities c = cm.getNetworkCapabilities(n);
                if (c == null) continue;
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) eth = true;
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi = true;
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) vpn = true;
            }
            if (vpnIcon != null) {
                vpnIcon.setAlpha(vpn ? 1f : 0.35f);
                vpnIcon.setContentDescription(vpn ? "VPN включён" : "VPN выключен");
            }
            if (eth) {
                netIcon.setImageResource(R.drawable.ic_eth);
                netIcon.setAlpha(1f);
                netIcon.setContentDescription("Проводная сеть");
            } else if (wifi) {
                netIcon.setImageResource(R.drawable.ic_wifi);
                netIcon.setAlpha(1f);
                netIcon.setContentDescription("Wi-Fi");
            } else {
                netIcon.setImageResource(R.drawable.ic_wifi);
                netIcon.setAlpha(0.35f);
                netIcon.setContentDescription("Нет сети");
            }
        } catch (Exception ignored) { }
    }

    private void openVpnSettings() {
        try { startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS)); return; }
        catch (Exception ignored) { }
        try { startActivity(new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)); return; }
        catch (Exception ignored) { }
        try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
    }

    private void openNetworkSettings() {
        try { startActivity(new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)); return; }
        catch (Exception ignored) { }
        try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
    }

    void updateNotificationBadge() {
        if (bellBadge == null) return;
        int count = hasNotificationAccess() ? NotifService.unreadCount() : 0;
        View bell = findViewById(R.id.bell_icon);
        if (bell != null) {
            bell.setContentDescription(count > 0 ? "Уведомления: " + count : "Уведомления");
        }
        if (count <= 0) {
            bellBadge.setVisibility(View.GONE);
        } else {
            bellBadge.setText(count > 9 ? "9+" : String.valueOf(count));
            bellBadge.setVisibility(View.VISIBLE);
        }
    }

    private void openNotifications() {
        if (!hasNotificationAccess()) {
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Доступ к уведомлениям")
                    .setMessage("Чтобы показывать уведомления приложений, разрешите лаунчеру "
                            + "доступ к уведомлениям в системных настройках.")
                    .setPositiveButton("Открыть настройки", (d, w) -> openNotificationAccessSettings())
                    .setNegativeButton("Отмена", null)
                    .show();
            return;
        }
        final List<NotifService.Item> items = NotifService.snapshot();
        if (items.isEmpty()) {
            Toast.makeText(this, "Нет уведомлений", Toast.LENGTH_SHORT).show();
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", new Locale("ru"));
        String[] labels = new String[items.size()];
        for (int i = 0; i < items.size(); i++) {
            NotifService.Item item = items.get(i);
            StringBuilder sb = new StringBuilder();
            sb.append(item.read ? "✓ " : "● ");
            sb.append(item.app).append(" · ").append(fmt.format(new Date(item.time)));
            if (!TextUtils.isEmpty(item.title)) sb.append('\n').append(item.title);
            if (!TextUtils.isEmpty(item.text)) sb.append(" — ").append(item.text);
            labels[i] = sb.toString();
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Уведомления (" + items.size() + ")")
                .setItems(labels, (d, which) -> {
                    NotifService.Item item = items.get(which);
                    NotifService.open(this, item);
                    NotifService.markRead(item.key);
                    updateNotificationBadge();
                })
                .setNeutralButton("Настройки", (d, w) -> openNotificationAccessSettings())
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private boolean hasNotificationAccess() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        for (String s : flat.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (cn != null && getPackageName().equals(cn.getPackageName())) return true;
        }
        return false;
    }

    private void openNotificationAccessSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Exception e) {
            openAppDetails();
        }
    }

    private void focusFirst() {
        if (movingKey == null) {
            if (!tiles.isEmpty()) tiles.get(0).requestFocus();
        } else {
            for (int i = 0; i < shownApps.size() && i < tiles.size(); i++) {
                if (shownApps.get(i).key.equals(movingKey)) { tiles.get(i).requestFocus(); break; }
            }
        }
    }

    private LinearLayout.LayoutParams tileParams(int w, int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = leftMargin;
        return lp;
    }

    private View makeTile(final AppEntry e, int w, int iconDp) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setFocusable(true);
        t.setFocusableInTouchMode(true);
        t.setClickable(true);
        t.setBackground(focusBg());
        t.setPadding(dp(8), dp(10), dp(8), dp(8));
        if (e.key.equals(movingKey)) t.setBackgroundColor(withAlpha(themeAccent(), 0x88));

        ImageView iv = new ImageView(this);
        int icon = dp(iconDp);
        iv.setLayoutParams(new LinearLayout.LayoutParams(icon, icon));
        Integer pap = PAPIRUS.get(e.pkg);
        Drawable d = pap != null ? getDrawable(pap) : e.ri.loadIcon(pm);
        iv.setImageDrawable(d);
        t.addView(iv);

        TextView tv = new TextView(this);
        tv.setText(e.label);
        tv.setTextColor(themeText());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, rows() == 1 ? 11 : 12);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(rows() == 1 ? 2 : 1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setShadowLayer(6f, 0f, 2f, 0xCC000000);
        tv.setTypeface(Typeface.DEFAULT);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = dp(6);
        t.addView(tv, tp);

        t.setOnClickListener(v -> {
            if (movingKey != null) { movingKey = null; build(); focusFirst(); return; }
            launchApp(e);
        });
        t.setOnLongClickListener(v -> {
            if (movingKey != null) { movingKey = null; build(); focusFirst(); return true; }
            showAppMenu(e);
            return true;
        });
        tiles.add(t);
        return t;
    }

    // ---------------- dialogs ----------------

    private void showAppMenu(final AppEntry e) {
        String[] items = {"Переместить", "Скрыть", "О приложении"};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(e.label)
                .setItems(items, (d, which) -> {
                    if (which == 0) enterMoveMode(e);
                    else if (which == 1) hideApp(e);
                    else openAppInfo(e);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void openAppInfo(AppEntry e) {
        try {
            Intent ai = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + e.pkg));
            ai.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(ai);
        } catch (Exception ignored) { }
    }

    private void hideApp(AppEntry e) {
        Set<String> h = hidden();
        h.add(e.key);
        prefs.edit().putStringSet("hidden", h).apply();
        build();
        focusFirst();
    }

    private void enterMoveMode(AppEntry e) {
        // switch to manual, seeded with current display order
        if (!"manual".equals(sortMode())) {
            List<String> order = new ArrayList<>();
            for (AppEntry a : shownApps) order.add(a.key);
            for (AppEntry a : allApps) if (!order.contains(a.key)) order.add(a.key);
            prefs.edit().putString("order", TextUtils.join("\n", order)).putString("sort", "manual").apply();
        }
        movingKey = e.key;
        build();
        focusFirst();
    }

    private void showSettings() {
        final String[] items = {
                "Сортировка",
                "Строк на экране",
                "Обои",
                "Разрешения и уведомления",
                "Цветовая схема",
                "Скрытые приложения",
                "Сохранить пресет",
                "Восстановить пресет",
                "Сбросить статистику",
                "Системные настройки"
        };
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Настройки лаунчера")
                .setItems(items, (d, which) -> {
                    if (which == 0) chooseSort();
                    else if (which == 1) chooseRows();
                    else if (which == 2) chooseWallpaper();
                    else if (which == 3) showPermissions();
                    else if (which == 4) chooseTheme();
                    else if (which == 5) chooseHidden();
                    else if (which == 6) savePreset();
                    else if (which == 7) restorePreset();
                    else if (which == 8) {
                        SharedPreferences.Editor ed = prefs.edit();
                        for (AppEntry e : allApps) ed.remove("c:" + e.key);
                        ed.apply();
                        build();
                    } else {
                        try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
                        catch (Exception ignored) { }
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void savePreset() {
        prefs.edit()
                .putString("preset.order", prefs.getString("order", ""))
                .putStringSet("preset.hidden", hidden())
                .putInt("preset.rows", rows())
                .putString("preset.sort", sortMode())
                .putString("preset.theme", prefs.getString("theme", THEMES[0][0]))
                .putLong("preset.saved", System.currentTimeMillis())
                .apply();
        writePresetFile();
        Toast.makeText(this, "Базовый пресет сохранён", Toast.LENGTH_SHORT).show();
    }

    private void restorePreset() {
        if (!prefs.contains("preset.saved")) {
            Toast.makeText(this, "Пресет ещё не сохранён", Toast.LENGTH_SHORT).show();
            return;
        }
        prefs.edit()
                .putString("order", prefs.getString("preset.order", ""))
                .putStringSet("hidden", prefs.getStringSet("preset.hidden", Collections.emptySet()))
                .putInt("rows", prefs.getInt("preset.rows", 3))
                .putString("sort", prefs.getString("preset.sort", "manual"))
                .putString("theme", prefs.getString("preset.theme", THEMES[0][0]))
                .apply();
        applyTheme();
        build();
        focusFirst();
        Toast.makeText(this, "Базовый пресет восстановлен", Toast.LENGTH_SHORT).show();
    }

    private void writePresetFile() {
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) return;
            File f = new File(dir, "preset.txt");
            StringBuilder sb = new StringBuilder();
            sb.append("saved=").append(System.currentTimeMillis()).append('\n');
            sb.append("sort=").append(sortMode()).append('\n');
            sb.append("rows=").append(rows()).append('\n');
            sb.append("theme=").append(prefs.getString("theme", THEMES[0][0])).append('\n');
            for (String k : manualOrder()) sb.append("order=").append(k).append('\n');
            for (String k : hidden()) sb.append("hidden=").append(k).append('\n');
            FileWriter w = new FileWriter(f, false);
            w.write(sb.toString());
            w.close();
        } catch (Exception ignored) { }
    }

    private void chooseSort() {
        final String[] labels = {"По использованию", "Вручную", "По алфавиту"};
        final String[] keys = {"usage", "manual", "alpha"};
        int checked = 0;
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(sortMode())) checked = i;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Сортировка")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    if ("manual".equals(keys[which])) {
                        List<String> order = new ArrayList<>(keys(shownApps));
                        for (AppEntry e : allApps) if (!order.contains(e.key)) order.add(e.key);
                        prefs.edit().putString("order", TextUtils.join("\n", order)).apply();
                    }
                    prefs.edit().putString("sort", keys[which]).apply();
                    d.dismiss();
                    build();
                    focusFirst();
                })
                .show();
    }

    private void chooseRows() {
        final String[] labels = {"1 строка", "2 строки", "3 строки"};
        int checked = rows() - 1;
        if (checked < 0 || checked > 2) checked = 2;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Строк на экране")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    prefs.edit().putInt("rows", which + 1).apply();
                    d.dismiss();
                    build();
                    focusFirst();
                })
                .show();
    }

    private void chooseHidden() {
        final List<AppEntry> list = new ArrayList<>(allApps);
        final Collator col = Collator.getInstance(new Locale("ru"));
        Collections.sort(list, (a, b) -> col.compare(a.label, b.label));
        final String[] labels = new String[list.size()];
        final boolean[] checked = new boolean[list.size()];
        final Set<String> hid = hidden();
        for (int i = 0; i < list.size(); i++) {
            labels[i] = list.get(i).label;
            checked[i] = hid.contains(list.get(i).key);
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Скрыть приложения")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> {
                    if (isChecked) hid.add(list.get(which).key);
                    else hid.remove(list.get(which).key);
                })
                .setPositiveButton("Готово", (d, w) -> {
                    prefs.edit().putStringSet("hidden", hid).apply();
                    build();
                    focusFirst();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ---------------- move mode ----------------

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (movingKey != null) {
            int pos = indexOfShown(movingKey);
            if (pos < 0) { movingKey = null; return true; }
            int cols = cols();
            int target = -1;
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_LEFT: target = pos - 1; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT: target = pos + 1; break;
                case KeyEvent.KEYCODE_DPAD_UP: target = pos - cols; break;
                case KeyEvent.KEYCODE_DPAD_DOWN: target = pos + cols; break;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER: movingKey = null; build(); focusFirst(); return true;
                case KeyEvent.KEYCODE_BACK: movingKey = null; build(); focusFirst(); return true;
                default: return super.onKeyDown(keyCode, event);
            }
            if (target >= 0 && target < shownApps.size() && pos < shownApps.size()) {
                swapInManualOrder(shownApps.get(pos).key, shownApps.get(target).key);
                build();
                focusFirst();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int indexOfShown(String key) {
        for (int i = 0; i < shownApps.size(); i++) if (shownApps.get(i).key.equals(key)) return i;
        return -1;
    }

    private void swapInManualOrder(String a, String b) {
        List<String> order = manualOrder();
        int ia = order.indexOf(a), ib = order.indexOf(b);
        if (ia < 0) { order.add(a); ia = order.size() - 1; }
        if (ib < 0) { order.add(b); ib = order.size() - 1; }
        Collections.swap(order, ia, ib);
        saveManualOrder(order);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
