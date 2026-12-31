package com.web2apk.runtime;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Persistent background Web Message engine for generated Web2APK apps.
 * Runs via persisted JobScheduler + AlarmManager + BOOT_COMPLETED receiver so web messages
 * continue delivering even after the app is swiped away or the device restarts.
 */
public final class WebPushEngine {

    public static final String ACTION_POLL = "com.web2apk.runtime.ACTION_POLL_WEB_MESSAGES";
    public static final String EXTRA_TARGET_URL = "target_url";

    private static final String PREFS_NAME = "web2apk_push_prefs";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_ENDPOINT = "endpoint";
    private static final String KEY_AUTH = "auth";
    private static final String KEY_INTERVAL_MIN = "interval_min";
    private static final String KEY_ETAG = "etag";
    private static final String KEY_SEEN_IDS = "seen_ids";
    private static final String KEY_APP_NAME = "app_name";
    private static final String KEY_DEFAULT_URL = "default_url";

    private static final String CHANNEL_ID = "web2apk_web_messages";
    private static final int JOB_ID = 42091;
    private static final int ALARM_REQ_CODE = 42092;

    private WebPushEngine() {}

    public static final class PushConfig {
        public boolean enabled;
        public String endpointUrl;
        public String authHeader;
        public long intervalMinutes;
        public String appName;
        public String defaultUrl;
    }

    public static PushConfig loadConfig(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        PushConfig cfg = new PushConfig();

        JSONObject assetCfg = readAssetConfig(app);
        boolean assetEnabled = assetCfg != null && assetCfg.optBoolean("bgPushEnabled", false);
        String assetEndpoint = assetCfg != null ? assetCfg.optString("bgPushEndpointUrl", "") : "";
        String assetAuth = assetCfg != null ? assetCfg.optString("bgPushAuthHeader", "") : "";
        long assetInterval = assetCfg != null ? assetCfg.optLong("bgPushIntervalMinutes", 15L) : 15L;
        String assetAppName = assetCfg != null ? assetCfg.optString("appName", "Web App") : "Web App";
        String assetUrl = assetCfg != null ? assetCfg.optString("url", "") : "";

        cfg.enabled = prefs.contains(KEY_ENABLED) ? prefs.getBoolean(KEY_ENABLED, assetEnabled) : assetEnabled;
        cfg.endpointUrl = prefs.contains(KEY_ENDPOINT) ? prefs.getString(KEY_ENDPOINT, assetEndpoint) : assetEndpoint;
        cfg.authHeader = prefs.contains(KEY_AUTH) ? prefs.getString(KEY_AUTH, assetAuth) : assetAuth;
        cfg.intervalMinutes = prefs.contains(KEY_INTERVAL_MIN) ? prefs.getLong(KEY_INTERVAL_MIN, assetInterval) : assetInterval;
        if (cfg.intervalMinutes < 15L) cfg.intervalMinutes = 15L;
        cfg.appName = prefs.getString(KEY_APP_NAME, assetAppName);
        if (TextUtils.isEmpty(cfg.appName)) cfg.appName = assetAppName;
        cfg.defaultUrl = prefs.getString(KEY_DEFAULT_URL, assetUrl);
        if (TextUtils.isEmpty(cfg.defaultUrl)) cfg.defaultUrl = assetUrl;
        return cfg;
    }

    public static void saveConfig(
            Context context,
            boolean enabled,
            String endpointUrl,
            String authHeader,
            long intervalMinutes,
            String appName,
            String defaultUrl
    ) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long safeInterval = Math.max(15L, Math.min(720L, intervalMinutes));
        prefs.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putString(KEY_ENDPOINT, endpointUrl != null ? endpointUrl.trim() : "")
                .putString(KEY_AUTH, authHeader != null ? authHeader.trim() : "")
                .putLong(KEY_INTERVAL_MIN, safeInterval)
                .putString(KEY_APP_NAME, appName != null ? appName : "Web App")
                .putString(KEY_DEFAULT_URL, defaultUrl != null ? defaultUrl : "")
                .apply();
    }

    public static void setEnabled(Context context, boolean enabled) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply();
        if (enabled) {
            ensureScheduled(app);
        } else {
            cancelScheduled(app);
        }
    }

    public static void ensureScheduled(Context context) {
        Context app = context.getApplicationContext();
        PushConfig cfg = loadConfig(app);
        if (!cfg.enabled || TextUtils.isEmpty(cfg.endpointUrl)) {
            cancelScheduled(app);
            return;
        }
        long periodMs = Math.max(15L, cfg.intervalMinutes) * 60_000L;

        try {
            JobScheduler scheduler = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler != null) {
                ComponentName service = new ComponentName(app, WebPushJobService.class);
                JobInfo.Builder builder = new JobInfo.Builder(JOB_ID, service)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true);
                if (Build.VERSION.SDK_INT >= 24) {
                    builder.setPeriodic(periodMs, Math.min(periodMs / 3L, 5 * 60_000L));
                } else {
                    builder.setPeriodic(periodMs);
                }
                scheduler.schedule(builder.build());
            }
        } catch (Throwable ignored) {}

        scheduleBackupAlarm(app, periodMs);
    }

    public static void scheduleBackupAlarm(Context context, long delayMs) {
        try {
            Context app = context.getApplicationContext();
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent intent = new Intent(app, WebPushReceiver.class);
            intent.setAction(ACTION_POLL);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(app, ALARM_REQ_CODE, intent, flags);
            long triggerAt = SystemClock.elapsedRealtime() + Math.max(60_000L, delayMs);
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
            }
        } catch (Throwable ignored) {}
    }

    public static void cancelScheduled(Context context) {
        Context app = context.getApplicationContext();
        try {
            JobScheduler scheduler = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler != null) scheduler.cancel(JOB_ID);
        } catch (Throwable ignored) {}
        try {
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                Intent intent = new Intent(app, WebPushReceiver.class);
                intent.setAction(ACTION_POLL);
                int flags = PendingIntent.FLAG_NO_CREATE;
                if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
                PendingIntent pi = PendingIntent.getBroadcast(app, ALARM_REQ_CODE, intent, flags);
                if (pi != null) am.cancel(pi);
            }
        } catch (Throwable ignored) {}
    }

    public static void pollNowBlocking(Context context) {
        Context app = context.getApplicationContext();
        PushConfig cfg = loadConfig(app);
        if (!cfg.enabled || TextUtils.isEmpty(cfg.endpointUrl)) return;

        SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        HttpURLConnection conn = null;
        try {
            URL url = new URL(cfg.endpointUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "Web2APK-BackgroundPush/7.0");
            String etag = prefs.getString(KEY_ETAG, "");
            if (!TextUtils.isEmpty(etag)) {
                conn.setRequestProperty("If-None-Match", etag);
            }
            if (!TextUtils.isEmpty(cfg.authHeader)) {
                String hdr = cfg.authHeader.trim();
                int colon = hdr.indexOf(':');
                if (colon > 0 && !hdr.toLowerCase().startsWith("bearer ") && !hdr.toLowerCase().startsWith("basic ")) {
                    conn.setRequestProperty(hdr.substring(0, colon).trim(), hdr.substring(colon + 1).trim());
                } else {
                    conn.setRequestProperty("Authorization", hdr);
                }
            }

            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return;
            }
            if (code < 200 || code >= 300) {
                return;
            }
            String newEtag = conn.getHeaderField("ETag");
            String rawJson = readStream(conn.getInputStream());
            if (!TextUtils.isEmpty(newEtag)) {
                prefs.edit().putString(KEY_ETAG, newEtag).apply();
            }
            if (TextUtils.isEmpty(rawJson)) return;

            List<JSONObject> messages = extractMessages(rawJson);
            if (messages.isEmpty()) return;

            Set<String> seen = loadSeenIds(prefs);
            boolean seenChanged = false;
            for (JSONObject msg : messages) {
                String title = msg.optString("title", cfg.appName);
                String body = msg.optString("body", msg.optString("message", msg.optString("text", "")));
                String targetUrl = msg.optString("url", msg.optString("link", cfg.defaultUrl));
                String id = msg.optString("id", "");
                if (TextUtils.isEmpty(id)) {
                    id = Integer.toHexString((title + "|" + body + "|" + targetUrl).hashCode());
                }
                if (seen.contains(id)) continue;
                seen.add(id);
                seenChanged = true;
                if (!TextUtils.isEmpty(title) || !TextUtils.isEmpty(body)) {
                    showNotification(app, id, title, body, targetUrl, cfg.appName);
                }
            }
            if (seenChanged) {
                saveSeenIds(prefs, seen);
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
            scheduleBackupAlarm(app, Math.max(15L, cfg.intervalMinutes) * 60_000L);
        }
    }

    public static void showNotification(
            Context context,
            String id,
            String title,
            String body,
            String targetUrl,
            String fallbackAppName
    ) {
        try {
            Context app = context.getApplicationContext();
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID,
                        "Web Messages",
                        NotificationManager.IMPORTANCE_HIGH
                );
                ch.setDescription("Background notifications from wrapped website");
                nm.createNotificationChannel(ch);
            }

            Intent launch = new Intent(app, WebAppActivity.class);
            launch.setAction(Intent.ACTION_VIEW);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (!TextUtils.isEmpty(targetUrl)) {
                launch.putExtra(EXTRA_TARGET_URL, targetUrl);
            }

            int notifId = (id != null && !id.isEmpty()) ? id.hashCode() : (int) (System.currentTimeMillis() & 0x7FFFFFFF);
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(app, notifId, launch, piFlags);

            Notification.Builder builder = (Build.VERSION.SDK_INT >= 26)
                    ? new Notification.Builder(app, CHANNEL_ID)
                    : new Notification.Builder(app);

            String safeTitle = TextUtils.isEmpty(title) ? fallbackAppName : title;
            int smallIcon = app.getApplicationInfo().icon;
            if (smallIcon == 0) smallIcon = android.R.drawable.ic_dialog_info;

            builder.setSmallIcon(smallIcon)
                    .setContentTitle(safeTitle)
                    .setContentText(body != null ? body : "")
                    .setStyle(new Notification.BigTextStyle().bigText(body != null ? body : ""))
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .setPriority(Notification.PRIORITY_HIGH);

            try {
                Bitmap large = BitmapFactory.decodeResource(app.getResources(), smallIcon);
                if (large != null) builder.setLargeIcon(large);
            } catch (Throwable ignored) {}

            nm.notify(notifId, builder.build());
        } catch (Throwable ignored) {}
    }

    private static List<JSONObject> extractMessages(String raw) {
        List<JSONObject> list = new ArrayList<>();
        String trimmed = raw.trim();
        try {
            if (trimmed.startsWith("[")) {
                JSONArray arr = new JSONArray(trimmed);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.optJSONObject(i);
                    if (obj != null) list.add(obj);
                }
            } else if (trimmed.startsWith("{")) {
                JSONObject root = new JSONObject(trimmed);
                JSONArray arr = root.optJSONArray("messages");
                if (arr == null) arr = root.optJSONArray("notifications");
                if (arr == null) arr = root.optJSONArray("items");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.optJSONObject(i);
                        if (obj != null) list.add(obj);
                    }
                } else if (root.has("title") || root.has("body") || root.has("message") || root.has("text")) {
                    list.add(root);
                }
            }
        } catch (Throwable ignored) {}
        return list;
    }

    private static Set<String> loadSeenIds(SharedPreferences prefs) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        String joined = prefs.getString(KEY_SEEN_IDS, "");
        if (!TextUtils.isEmpty(joined)) {
            for (String part : joined.split("\n")) {
                if (!part.isEmpty()) set.add(part);
            }
        }
        return set;
    }

    private static void saveSeenIds(SharedPreferences prefs, Set<String> seen) {
        List<String> all = new ArrayList<>(seen);
        if (all.size() > 100) {
            all = all.subList(all.size() - 100, all.size());
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < all.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(all.get(i));
        }
        prefs.edit().putString(KEY_SEEN_IDS, sb.toString()).apply();
    }

    private static JSONObject readAssetConfig(Context context) {
        try (InputStream is = context.getAssets().open("webapp_config.json")) {
            return new JSONObject(readStream(is));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String readStream(InputStream is) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int r;
            int total = 0;
            while ((r = is.read(buf)) > 0 && total < 262_144) {
                out.write(buf, 0, r);
                total += r;
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return "";
        }
    }
}
