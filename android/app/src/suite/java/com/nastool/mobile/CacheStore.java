package com.nastool.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Map;

final class CacheStore {
    private final SharedPreferences prefs;

    CacheStore(Context context) {
        // v3 drops composite status strings cached before the compact 1.6 UI renderer.
        prefs = context.getSharedPreferences("nastool_cache_v3", Context.MODE_PRIVATE);
    }

    void put(String key, String json) {
        if (json == null || json.length() > 700_000) return;
        prefs.edit()
                .putString(key + ".json", json)
                .putLong(key + ".time", System.currentTimeMillis())
                .apply();
    }

    String get(String key, long maxAgeMs) {
        long time = prefs.getLong(key + ".time", 0L);
        if (time == 0L || System.currentTimeMillis() - time > maxAgeMs) return "";
        return prefs.getString(key + ".json", "");
    }

    void remove(String key) {
        prefs.edit().remove(key + ".json").remove(key + ".time").apply();
    }

    void removePrefix(String prefix) {
        SharedPreferences.Editor editor = prefs.edit();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getKey().startsWith(prefix)) editor.remove(entry.getKey());
        }
        editor.apply();
    }

    void clear() {
        prefs.edit().clear().apply();
    }
}
