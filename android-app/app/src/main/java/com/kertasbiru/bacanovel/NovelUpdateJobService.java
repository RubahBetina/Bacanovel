package com.kertasbiru.bacanovel;

import android.app.job.JobParameters;
import android.app.job.JobService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NovelUpdateJobService extends JobService {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile boolean stopped = false;

    private static class ParsedEntry {
        String id;
        String title;
        boolean isChapter;
        String parentNovelName;
        Set<String> seriesCodes;
        List<String> lowerLabels;
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        stopped = false;
        executor.execute(() -> {
            try {
                if (!stopped && NovelUpdateNotifier.hasNotificationPermission(getApplicationContext())) {
                    checkFeedUpdates();
                }
            } finally {
                jobFinished(params, false);
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        stopped = true;
        return true;
    }

    @Override
    public void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void checkFeedUpdates() {
        String baseUrl = getString(R.string.kertasbiru_url).trim().replaceAll("/+$", "");
        if (baseUrl.isEmpty()) return;

        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + "/api/feed");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("Accept", "application/json");

            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return;

            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)
            )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (stopped) return;
                    sb.append(line);
                }
            }

            JSONObject root = new JSONObject(sb.toString());
            JSONObject feed = root.optJSONObject("feed");
            if (feed == null) return;
            JSONArray entries = feed.optJSONArray("entry");
            if (entries == null || entries.length() == 0) return;

            List<ParsedEntry> parsed = new ArrayList<>();
            Set<String> latestIds = new LinkedHashSet<>();

            for (int i = 0; i < entries.length(); i++) {
                JSONObject item = entries.optJSONObject(i);
                if (item == null) continue;

                JSONObject idObj = item.optJSONObject("id");
                String id = idObj != null ? idObj.optString("$t", "").trim() : "";
                if (id.isEmpty()) continue;

                JSONObject titleObj = item.optJSONObject("title");
                String title = titleObj != null ? titleObj.optString("$t", "").trim() : "";
                if (title.isEmpty()) title = "Update Terbaru";

                List<String> lowerLabels = new ArrayList<>();
                Set<String> codes = new HashSet<>();
                String parentNovelName = "";
                boolean hasSeriesTag = false;
                boolean hasChapterTag = false;

                JSONArray cats = item.optJSONArray("category");
                if (cats != null) {
                    for (int j = 0; j < cats.length(); j++) {
                        JSONObject cat = cats.optJSONObject(j);
                        if (cat == null) continue;
                        String term = cat.optString("term", "").trim();
                        if (term.isEmpty()) continue;
                        String low = term.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
                        lowerLabels.add(low);

                        if (low.equals("series") || low.equals("novel")) {
                            hasSeriesTag = true;
                        }
                        if (low.contains("bab") || low.contains("chapter")) {
                            hasChapterTag = true;
                        }
                        if (low.startsWith("novel:")) {
                            parentNovelName = low.substring(6).trim();
                        }
                        String code = extractCodeValue(low);
                        if (!code.isEmpty()) {
                            codes.add(code);
                        }
                    }
                }

                ParsedEntry entry = new ParsedEntry();
                entry.id = id;
                entry.title = title;
                entry.isChapter = !hasSeriesTag && hasChapterTag;
                entry.parentNovelName = parentNovelName;
                entry.seriesCodes = codes;
                entry.lowerLabels = lowerLabels;
                parsed.add(entry);
                latestIds.add(id);
            }

            Set<String> knownIds = NovelUpdateNotifier.getKnownPostIds(getApplicationContext());
            if (knownIds.isEmpty()) {
                NovelUpdateNotifier.saveKnownPostIds(getApplicationContext(), latestIds);
                return;
            }

            List<ParsedEntry> newEntries = new ArrayList<>();
            for (ParsedEntry entry : parsed) {
                if (!knownIds.contains(entry.id)) {
                    newEntries.add(entry);
                }
            }
            if (newEntries.isEmpty()) return;

            Set<String> updatedKnown = new LinkedHashSet<>(knownIds);
            updatedKnown.addAll(latestIds);
            NovelUpdateNotifier.saveKnownPostIds(getApplicationContext(), updatedKnown);

            List<NovelUpdateNotifier.BookmarkedNovel> bookmarks =
                    NovelUpdateNotifier.getBookmarkedNovels(getApplicationContext());

            int bookmarkNotifCount = 0;
            int novelNotifCount = 0;

            for (ParsedEntry entry : newEntries) {
                if (!entry.isChapter) {
                    if (novelNotifCount < 1) {
                        novelNotifCount++;
                        NovelUpdateNotifier.showUpdateNotification(
                                getApplicationContext(),
                                entry.id,
                                "Novel Baru: " + entry.title,
                                "Novel \"" + entry.title + "\" baru saja hadir di Kertas Biru. Yuk mulai baca!",
                                entry.id,
                                "",
                                false
                        );
                    }
                    continue;
                }

                NovelUpdateNotifier.BookmarkedNovel matchedBookmark = findMatchedBookmark(entry, bookmarks);
                if (matchedBookmark != null && bookmarkNotifCount < 2) {
                    bookmarkNotifCount++;
                    String nTitle = matchedBookmark.title.isEmpty() ? "Novel Favoritmu" : matchedBookmark.title;
                    NovelUpdateNotifier.showUpdateNotification(
                            getApplicationContext(),
                            entry.id,
                            "Update Bookmark: " + nTitle,
                            entry.title + " baru saja terbit! Ketuk untuk lanjut membaca.",
                            matchedBookmark.id,
                            entry.id,
                            true
                    );
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private NovelUpdateNotifier.BookmarkedNovel findMatchedBookmark(
            ParsedEntry chapter,
            List<NovelUpdateNotifier.BookmarkedNovel> bookmarks
    ) {
        if (bookmarks == null || bookmarks.isEmpty()) return null;

        for (NovelUpdateNotifier.BookmarkedNovel bm : bookmarks) {
            for (String code : chapter.seriesCodes) {
                if (bm.seriesCodes.contains(code)) {
                    return bm;
                }
            }
        }

        for (NovelUpdateNotifier.BookmarkedNovel bm : bookmarks) {
            String bmTitle = bm.title.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
            if (bmTitle.isEmpty()) continue;

            if (!chapter.parentNovelName.isEmpty() &&
                    (bmTitle.equals(chapter.parentNovelName) || bmTitle.contains(chapter.parentNovelName))) {
                return bm;
            }
            if (chapter.lowerLabels.contains(bmTitle)) {
                return bm;
            }
            if (bmTitle.length() >= 3 && chapter.title.toLowerCase(Locale.ROOT).contains(bmTitle)) {
                return bm;
            }
        }

        return null;
    }

    private String extractCodeValue(String low) {
        if (low.matches("^\\d+$")) {
            try {
                return String.valueOf(Integer.parseInt(low));
            } catch (Exception e) {
                return low;
            }
        }
        if (low.matches("^#\\d+$")) {
            return low.substring(1);
        }
        if (low.startsWith("kode:")) return low.substring(5).trim();
        if (low.startsWith("id:")) return low.substring(3).trim();
        if (low.startsWith("seri:")) return low.substring(5).trim();
        if (low.startsWith("series:")) return low.substring(7).trim();
        return "";
    }
}
