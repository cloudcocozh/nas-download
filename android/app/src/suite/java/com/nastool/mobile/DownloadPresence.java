package com.nastool.mobile;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Exact resource identity only. A native search-result row ID is never a torrent ID. */
public final class DownloadPresence {
    private DownloadPresence() {}

    static JSONObject request(JSONObject resource) {
        JSONObject out = new JSONObject();
        try {
            String hash = first(resource, "infohash", "info_hash", "hash").toLowerCase(Locale.ROOT);
            if (!hash.matches("[a-f0-9]{40}|[a-f0-9]{64}")) hash = "";
            String page = first(resource, "page_url", "pageurl", "detail_url");
            String site = first(resource, "site", "site_name");
            String tid = first(resource, "tid", "torrent_id");
            // Explicit torrent IDs are accepted; generic `id`/`result_id` are deliberately ignored.
            if (!tid.matches("[0-9]{1,20}")) tid = "";
            if (hash.isEmpty() && page.isEmpty() && (site.isEmpty() || tid.isEmpty())) return out;
            String identity = hash + "|" + site + "|" + tid + "|" + page;
            byte[] bytes = java.security.MessageDigest.getInstance("SHA-256").digest(identity.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder key = new StringBuilder();
            for (byte b : bytes) key.append(String.format(Locale.ROOT, "%02x", b & 255));
            out.put("key", key.toString()).put("site", site).put("tid", tid).put("hash", hash).put("page_url", page);
        } catch (Exception ignored) {}
        return out;
    }

    static String key(JSONObject resource) { return request(resource).optString("key"); }

    public static JSONObject unknown(String reason) {
        JSONObject out = new JSONObject();
        try { out.put("status", "unknown").put("reason", reason).put("matches", new JSONArray()); }
        catch (Exception ignored) {}
        return out;
    }

    public static List<JSONObject> matches(JSONObject presence) {
        List<JSONObject> result = new ArrayList<>();
        JSONArray matches = presence == null ? null : presence.optJSONArray("matches");
        if (matches != null) for (int i = 0; i < matches.length(); i++) {
            JSONObject match = matches.optJSONObject(i);
            if (match == null) continue;
            String id = match.optString("downloader_id");
            if (!"1".equals(id) && !"2".equals(id) && !"3".equals(id)) continue;
            if (!match.optString("hash").matches("(?i)[a-f0-9]{40}|[a-f0-9]{64}")) continue;
            result.add(match);
        }
        return result;
    }

    public static String label(JSONObject match) {
        String state="状态未知";
        if(match.has("complete")&&!match.isNull("complete")){
            if(match.optBoolean("complete"))state="已完成";
            else{
                String raw=match.optString("state").toLowerCase(Locale.ROOT);
                state=raw.contains("error")||raw.contains("missing")?"任务异常"
                        :raw.contains("paused")||raw.contains("stopped")?"已暂停"
                        :raw.contains("queued")?"排队中":raw.contains("checking")?"校验中"
                        :raw.contains("stalled")?"等待数据":raw.contains("downloading")||raw.contains("metadl")||raw.contains("forceddl")?"下载中":"未完成";
            }
        }
        return ("1".equals(match.optString("downloader_id")) ? "主下载器已有" : "刷流下载器已有") + " · " + state;
    }

    public static String text(JSONObject presence) {
        if (presence == null) return "已有任务：查询中…";
        List<JSONObject> matches = matches(presence);
        StringBuilder text = new StringBuilder();
        for (JSONObject match : matches) {
            if (text.length() > 0) text.append('\n');
            text.append(label(match));
        }
        if (!matches.isEmpty()) {
            if ("unknown".equals(presence.optString("status"))) text.append("\n另一下载器：未知");
            return text.toString();
        }
        return "absent".equals(presence.optString("status")) ? "已有任务：未发现" : "已有任务：未知";
    }

    private static String first(JSONObject value, String... keys) {
        for (String key : keys) { String text = value.isNull(key) ? "" : value.optString(key, "").trim(); if (!text.isEmpty()) return text; }
        return "";
    }
}
