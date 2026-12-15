package com.nastool.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

final class SearchStateStore {
    private static final int MAX_HISTORY = 100;
    private final SharedPreferences prefs;

    SearchStateStore(Context context) {
        prefs = context.getSharedPreferences("nastool_search_state_v1", Context.MODE_PRIVATE);
    }

    String keyword() { return prefs.getString("active.keyword", ""); }
    String type() { return prefs.getString("active.type", "movie"); }
    String stage() { return prefs.getString("active.stage", "empty"); }
    String mediaBody() { return prefs.getString("active.media_body", ""); }
    String torrentBody() { return prefs.getString("active.torrent_body", ""); }
    String selectedMedia() { return prefs.getString("active.selected_media", ""); }

    void saveMedia(String keyword, String type, String body) {
        prefs.edit()
                .putString("active.keyword", safe(keyword))
                .putString("active.type", safeType(type))
                .putString("active.stage", "media")
                .putString("active.media_body", safe(body))
                .remove("active.torrent_body")
                .remove("active.selected_media")
                .apply();
        addHistory(keyword, type);
    }

    void saveTorrent(String keyword, String type, JSONObject media, String body) {
        boolean keepMediaResults = safe(keyword).trim().equalsIgnoreCase(keyword())
                && safeType(type).equals(type());
        SharedPreferences.Editor editor = prefs.edit()
                .putString("active.keyword", safe(keyword))
                .putString("active.type", safeType(type))
                .putString("active.stage", "torrent")
                .putString("active.torrent_body", safe(body))
                .putString("active.selected_media", media == null ? "{}" : media.toString());
        if (!keepMediaResults) editor.remove("active.media_body");
        editor.apply();
        addHistory(keyword, type);
    }

    void showInput(String keyword,String type) {
        prefs.edit().putString("active.keyword",safe(keyword)).putString("active.type",safeType(type))
            .putString("active.stage","empty").remove("active.media_body").remove("active.torrent_body").remove("active.selected_media").apply();
    }
    void showMediaStage() {
        prefs.edit().putString("active.stage", mediaBody().isEmpty() ? "empty" : "media").apply();
    }

    void addHistory(String keyword, String type) {
        String normalized = safe(keyword).trim();
        if (normalized.isEmpty()) return;
        JSONArray old = history();
        JSONArray next = new JSONArray();
        try {
            next.put(new JSONObject()
                    .put("keyword", normalized)
                    .put("type", safeType(type))
                    .put("time", System.currentTimeMillis()));
            for (int i = 0; i < old.length() && next.length() < MAX_HISTORY; i++) {
                JSONObject item = old.optJSONObject(i);
                if (item == null) continue;
                if (normalized.equalsIgnoreCase(item.optString("keyword"))
                        && safeType(type).equals(item.optString("type"))) continue;
                next.put(item);
            }
        } catch (Exception ignored) {}
        prefs.edit().putString("history", next.toString()).apply();
    }

    JSONArray history() {
        try { return new JSONArray(prefs.getString("history", "[]")); }
        catch (Exception ignored) { return new JSONArray(); }
    }

    void removeHistory(String keyword,String type) {
        JSONArray previous=history(),next=new JSONArray();
        for(int i=0;i<previous.length();i++){JSONObject item=previous.optJSONObject(i);if(item==null)continue;
            if(safe(keyword).trim().equalsIgnoreCase(item.optString("keyword"))&&safeType(type).equals(safeType(item.optString("type"))))continue;next.put(item);}
        prefs.edit().putString("history",next.toString()).apply();
    }
    void clearHistory(){prefs.edit().remove("history").apply();}

    void clear() { prefs.edit().clear().apply(); }

    private static String safe(String value) { return value == null ? "" : value; }
    private static String safeType(String value) {
        return "tv".equals(value) || "anime".equals(value) ? value : "movie";
    }
}
