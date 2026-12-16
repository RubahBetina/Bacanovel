package com.kertasbiru.bacanovel;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class NovelUpdateNotifier {

    public static final String CHANNEL_ID = "kertasbiru_updates";
    private static final String PREFS_NAME = "kertasbiru_notifier_prefs";
    private static final String KEY_KNOWN_IDS = "known_post_ids";
    private static final String KEY_BOOKMARKS = "bookmark_watch_list";
    private static final String KEY_ASKED_PERMISSION = "asked_notif_permission";
    private static final int JOB_ID = 8042;
    private static final long JOB_INTERVAL_MS = 30L * 60L * 1000L;

    public static class BookmarkedNovel {
        public final String id;
        public final String title;
        public final Set<String> seriesCodes;

        public BookmarkedNovel(String id, String title, Set<String> seriesCodes) {
            this.id = id;
            this.title = title;
            this.seriesCodes = seriesCodes;
        }
    }

    private NovelUpdateNotifier() {
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel existing = manager.getNotificationChannel(CHANNEL_ID);
        if (existing != null) return;

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Update Novel & Bab",
                NotificationManager.IMPORTANCE_DEFAULT
        );
        channel.setDescription("Pemberitahuan bab baru dari novel bookmark dan rilis novel baru di Kertas Biru");
        manager.createNotificationChannel(channel);
    }

    public static boolean hasNotificationPermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    public static String getPermissionState(Context context) {
        if (hasNotificationPermission(context)) {
            return "granted";
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return "denied";
        }
        return hasAskedPermissionBefore(context) ? "denied" : "prompt";
    }

    public static boolean hasAskedPermissionBefore(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_ASKED_PERMISSION, false);
    }

    public static void markPermissionAsked(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_ASKED_PERMISSION, true).apply();
    }

    public static void saveWatchState(Context context, String bookmarksJson, String knownIdsJson) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        if (bookmarksJson != null && !bookmarksJson.trim().isEmpty()) {
            editor.putString(KEY_BOOKMARKS, bookmarksJson);
        }
        if (knownIdsJson != null && !knownIdsJson.trim().isEmpty()) {
            try {
                JSONArray incoming = new JSONArray(knownIdsJson);
                Set<String> merged = new LinkedHashSet<>(getKnownPostIds(context));
                for (int i = 0; i < incoming.length(); i++) {
                    String id = incoming.optString(i, "").trim();
                    if (!id.isEmpty()) merged.add(id);
                }
                editor.putString(KEY_KNOWN_IDS, serializeTrimmedIds(merged));
            } catch (Exception ignored) {
            }
        }
        editor.apply();
    }

    public static Set<String> getKnownPostIds(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_KNOWN_IDS, "[]");
        Set<String> result = new LinkedHashSet<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String id = arr.optString(i, "").trim();
                if (!id.isEmpty()) result.add(id);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public static void saveKnownPostIds(Context context, Set<String> ids) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_KNOWN_IDS, serializeTrimmedIds(ids)).apply();
    }

    private static String serializeTrimmedIds(Set<String> ids) {
        List<String> list = new ArrayList<>(ids);
        int start = Math.max(0, list.size() - 800);
        JSONArray out = new JSONArray();
        for (int i = start; i < list.size(); i++) {
            out.put(list.get(i));
        }
        return out.toString();
    }

    public static List<BookmarkedNovel> getBookmarkedNovels(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_BOOKMARKS, "[]");
        List<BookmarkedNovel> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                String id = obj.optString("id", "").trim();
                if (id.isEmpty()) continue;
                String title = obj.optString("title", "").trim();
                Set<String> codes = new HashSet<>();
                JSONArray codeArr = obj.optJSONArray("seriesCodes");
                if (codeArr != null) {
                    for (int j = 0; j < codeArr.length(); j++) {
                        String code = codeArr.optString(j, "").trim().toLowerCase();
                        if (!code.isEmpty()) codes.add(code);
                    }
                }
                list.add(new BookmarkedNovel(id, title, codes));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public static void showUpdateNotification(
            Context context,
            String postId,
            String title,
            String body,
            String novelId,
            String chapterId,
            boolean isBookmarkUpdate
    ) {
        if (!hasNotificationPermission(context)) return;
        ensureChannel(context);

        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (novelId != null && !novelId.trim().isEmpty()) {
            intent.putExtra(MainActivity.EXTRA_OPEN_NOVEL, novelId.trim());
        }
        if (chapterId != null && !chapterId.trim().isEmpty()) {
            intent.putExtra(MainActivity.EXTRA_OPEN_CHAPTER, chapterId.trim());
        }

        int notifId = (postId != null && !postId.isEmpty() ? postId : title).hashCode();
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(context, notifId, intent, pendingFlags);

        Bitmap largeIcon = BitmapFactory.decodeResource(context.getResources(), R.mipmap.ic_launcher);
        String safeTitle = (title != null && !title.trim().isEmpty())
                ? title.trim()
                : (isBookmarkUpdate ? "Bab Baru Bookmark" : "Update Kertas Biru");
        String safeBody = (body != null && !body.trim().isEmpty())
                ? body.trim()
                : "Cerita baru telah tersedia. Ketuk untuk membaca sekarang.";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setLargeIcon(largeIcon)
                .setContentTitle(safeTitle)
                .setContentText(safeBody)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(safeBody))
                .setPriority(isBookmarkUpdate
                        ? NotificationCompat.PRIORITY_HIGH
                        : NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build());
        } catch (SecurityException ignored) {
        }
    }

    public static void scheduleBackgroundCheck(Context context) {
        JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler == null) return;

        for (JobInfo info : scheduler.getAllPendingJobs()) {
            if (info.getId() == JOB_ID) {
                return;
            }
        }

        ComponentName component = new ComponentName(context, NovelUpdateJobService.class);
        JobInfo jobInfo = new JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(JOB_INTERVAL_MS)
                .setPersisted(true)
                .build();

        try {
            scheduler.schedule(jobInfo);
        } catch (Exception ignored) {
        }
    }
}
