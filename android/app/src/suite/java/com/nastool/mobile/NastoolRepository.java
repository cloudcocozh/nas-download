package com.nastool.mobile;

import android.os.Handler;
import android.os.Looper;
import android.text.Html;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class NastoolRepository {
    enum Operation {
        DASHBOARD,
        MEDIA_SEARCH,
        TORRENT_SEARCH,
        DOWNLOAD_RESOURCE,
        DOWNLOADS,
        RECENT,
        SUBSCRIPTIONS,
        SITES,
        AUTO_BRUSH,
        ORGANIZE,
        SERVICES,
        SETTINGS
    }

    static final class Result {
        final boolean ok;
        final boolean uncertain;
        final String body;
        final String message;
        final String endpoint;
        final List<String> attempts;

        Result(boolean ok, String body, String message, String endpoint, List<String> attempts) {
            this(ok, body, message, endpoint, attempts, false);
        }

        Result(boolean ok, String body, String message, String endpoint, List<String> attempts, boolean uncertain) {
            this.ok = ok;
            this.uncertain = uncertain;
            this.body = body == null ? "" : body;
            this.message = message == null ? "" : message;
            this.endpoint = endpoint == null ? "" : endpoint;
            this.attempts = attempts;
        }
    }

    interface Callback { void onResult(Result result); }

    private static final class SearchRun {volatile boolean cancelled;volatile Thread worker;}
    private static final java.util.concurrent.atomic.AtomicReference<SearchRun> searchPending = new java.util.concurrent.atomic.AtomicReference<>();
    private volatile SearchRun ownedSearch;
    void cancelSearch(){SearchRun run=ownedSearch;if(run==null)return;run.cancelled=true;searchPending.compareAndSet(run,null);client.cancel(run.worker);if(ownedSearch==run)ownedSearch=null;}
    private boolean startSearch(SearchRun run){if(!searchPending.compareAndSet(null,run))return false;ownedSearch=run;return true;}
    private void finishSearch(SearchRun run,Callback callback,Result result){if(!run.cancelled&&searchPending.compareAndSet(run,null)){if(ownedSearch==run)ownedSearch=null;callback.onResult(result);}}

    private final ApiClient client;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final ExecutorService metadataExecutor = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final java.util.concurrent.atomic.AtomicBoolean loginPending = new java.util.concurrent.atomic.AtomicBoolean();

    NastoolRepository(ApiClient client) { this.client = client; }

    void login(final String server, final String username, final String password, final Callback callback) {
        // Admission occurs before queuing: concurrent credentials must never mutate the shared origin.
        if (!loginPending.compareAndSet(false, true)) {
            deliver(callback, new Result(false, "", "已有登录正在进行，请等待完成", "", new ArrayList<>()));
            return;
        }
        executor.execute(new Runnable() {
            @Override public void run() {
                final List<String> attempts = new ArrayList<>();
                Result result;
                try {
                    client.setBaseUrl(server);
                    client.clearSession();
                    // Establish a session and collect any CSRF/session cookies first.
                    try { client.get("/"); } catch (Exception ignored) {}

                    String form = "username=" + enc(username) + "&password=" + enc(password) + "&remember=on";
                    String apiLogin = "username=" + enc(username) + "&password=" + enc(password);

                    // Match the sequence verified by the Windows diagnostic tool exactly:
                    // create the Flask Cookie Session first, then obtain the API token. Sending
                    // an Authorization header during POST / breaks login on some NAStool builds.
                    Result webLogin = tryLoginForm("/", form, attempts);
                    Result webFailure = webLogin;
                    boolean webReady = webLogin.ok;

                    // Only probe alternate web-login routes when POST / is genuinely absent.
                    // A returned login page means the server rejected the credentials; trying
                    // unrelated paths afterwards only hides that useful error behind HTTP 405.
                    if (!webReady && isMissingEndpoint(webLogin)) {
                        webLogin = tryLoginForm("/login", form, attempts);
                        webReady = webLogin.ok;
                        if (!webReady && !isLoginPageFailure(webLogin)) {
                            String alternate = "user_name=" + enc(username) + "&password=" + enc(password);
                            webLogin = tryLoginForm("/login", alternate, attempts);
                            webReady = webLogin.ok;
                        }
                    }

                    // Fetch the raw API token only after the cookie session attempt. The /do
                    // action bridge needs the cookie; /api/v1 resources need this token.
                    Result tokenLogin = tryLoginForm("/api/v1/user/login", apiLogin, attempts);
                    boolean tokenReady = tokenLogin.ok;
                    if (tokenReady) extractBearer(tokenLogin.body);
                    if (!tokenReady && isMissingEndpoint(tokenLogin)) {
                        JSONObject json = new JSONObject().put("username", username).put("password", password);
                        tokenLogin = tryLoginJson("/api/v1/user/login", json, attempts);
                        tokenReady = tokenLogin.ok;
                        if (tokenReady) extractBearer(tokenLogin.body);
                    }
                    if (!tokenReady && isMissingEndpoint(tokenLogin)) {
                        String oauth = "username=" + enc(username) + "&password=" + enc(password);
                        tokenLogin = tryLoginForm("/api/v1/login/access-token", oauth, attempts);
                        tokenReady = tokenLogin.ok;
                        if (tokenReady) extractBearer(tokenLogin.body);
                    }

                    result = webReady ? webLogin : (tokenReady ? tokenLogin : betterLoginFailure(webFailure, tokenLogin));
                    if (webReady || tokenReady) {
                        Result probe = probeSession(attempts);
                        result = probe.ok
                                ? new Result(true, probe.body, "连接成功", probe.endpoint, attempts)
                                : new Result(false, probe.body, "登录返回成功，但无法读取 NAStool 数据：" + probe.message,
                                        probe.endpoint, attempts);
                    }
                } catch (Exception error) {
                    result = new Result(false, "", humanError(error), "", attempts);
                }
                final Result completed = result;
                main.post(() -> { loginPending.set(false); callback.onResult(completed); });
            }
        });
    }

    void fetch(final Operation operation, final JSONObject payload, final Callback callback) {
        final boolean search=operation==Operation.MEDIA_SEARCH||operation==Operation.TORRENT_SEARCH;
        final SearchRun run=search?new SearchRun():null;
        if(search && !startSearch(run)){deliver(callback,new Result(false,"","已有搜索正在进行，请等待当前搜索结束","",new ArrayList<>()));return;}
        final Callback resultCallback=search?result->finishSearch(run,callback,result):callback;
        executor.execute(new Runnable() {
            @Override public void run() {
                if(run!=null){run.worker=Thread.currentThread();if(run.cancelled)return;}
                List<String> attempts = new ArrayList<>();
                Result result;
                try {
                    JSONObject actualPayload = payload == null ? new JSONObject() : payload;
                    if(operation==Operation.AUTO_BRUSH){deliver(resultCallback,fetchBrush(attempts));return;}
                    if(operation==Operation.MEDIA_SEARCH){deliver(resultCallback,tryFormEndpoint("/api/v1/media/search",actualPayload,attempts));return;}
                    if(operation==Operation.TORRENT_SEARCH){deliver(resultCallback,apiTorrentSearch(actualPayload,attempts));return;}
                    if (operation == Operation.DOWNLOAD_RESOURCE) {
                        // The live server has two custom qBittorrent instances selected by
                        // downloader ID (1=main, 2=brush). Its verified /do JSON bridge must
                        // receive the downloader fields; the stock REST parser drops them.
                        result = callActionOnce("download", actualPayload, attempts, true);
                        deliver(resultCallback, result);
                        return;
                    }
                    if (operation == Operation.DOWNLOADS) {
                        // The classic NAStool downloading page reads the default/manual
                        // downloader through get_downloading. Some customized builds also
                        // expose get_downloading_async for downloader IDs 1/2, but that
                        // action may return a successful empty list for ID 1 even while the
                        // standard page shows active torrents. Prefer the same action as the
                        // verified web page, then fall back to the customized ID-aware action.
                        result = fetchDownloads(actualPayload, attempts);
                        deliver(resultCallback, result);
                        return;
                    }
                    // Prefer endpoints used by NAStool 3.x itself before trying compatibility aliases.
                    result = tryKnownApi(operation, actualPayload, attempts);
                    if (!result.ok) result = tryActionCandidates(operation, actualPayload, attempts);
                    if (!result.ok) result = tryRestCandidates(operation, actualPayload, attempts);
                    if (!result.ok && operation == Operation.SETTINGS) {
                        result = tryFormEndpoint("/api/v1/config/info", new JSONObject(), attempts);
                    }
                    if (!result.ok && operation == Operation.TORRENT_SEARCH) {
                        result = legacyTorrentSearch(actualPayload, attempts);
                    }
                    if (!result.ok && operation == Operation.SUBSCRIPTIONS) {
                        result = combinedSubscriptions(attempts);
                    }
                    if (!result.ok && operation == Operation.DASHBOARD) {
                        result = combinedStatus(attempts, false);
                    }
                    if (!result.ok && operation == Operation.SERVICES) {
                        result = combinedStatus(attempts, true);
                    }
                } catch (Exception error) {
                    result = new Result(false, "", humanError(error), "", attempts);
                }
                deliver(resultCallback, result);
            }
        });
    }

    void invokeActions(final String[] actionNames, final JSONObject payload, final Callback callback) {
        executor.execute(new Runnable() {
            @Override public void run() {
                List<String> attempts = new ArrayList<>();
                Result result = new Result(false, "", "操作接口不可用", "", attempts);
                // A mutation cannot safely probe aliases after an ambiguous response.
                if (actionNames != null && actionNames.length > 0) {
                    result = callActionOnce(actionNames[0], payload == null ? new JSONObject() : payload, attempts, true);
                }
                deliver(callback, result);
            }
        });
    }

    private Result fetchDownloads(JSONObject payload, List<String> attempts) {
        String downloader = payload == null ? "" : payload.optString(
                "downloader", payload.optString("downloader_id", ""));

        // Main/manual downloader: every source sees a slightly different qBittorrent
        // subset on customized NAStool deployments. Merge all successful responses so
        // a short standard list cannot hide older, queued, stalled, or paused tasks.
        if (downloader.isEmpty() || "1".equals(downloader)) {
            JSONObject idPayload = new JSONObject();
            JSONObject allPayload = new JSONObject();
            try {
                idPayload.put("downloader", "1").put("downloader_id", "1");
                allPayload.put("downloader", "1")
                        .put("downloader_id", "1")
                        .put("status", "all")
                        .put("filter", "all")
                        .put("include_paused", true);
            } catch (Exception ignored) {}

            Result custom = callActionOnce("get_downloading_async", idPayload, attempts, false);
            Result customAll = callActionOnce("get_downloading_async", allPayload, attempts, false);
            Result standard = callActionOnce("get_downloading", new JSONObject(), attempts, false);
            Result api = tryFormEndpoint("/api/v1/download/now", new JSONObject(), attempts);

            // Last-resort compatibility for customized 3.2.3 builds whose JSON
            // actions report an empty list while the authenticated /downloading
            // route renders active tasks. This only parses the HTTP response into
            // native models; it never embeds the server page in a WebView.
            Result page = tryDownloadingPage(attempts);

            Result merged = mergeDownloadResults(
                    new Result[]{custom, customAll, standard, api, page}, attempts);
            if (merged != null) return merged;

            // Preserve a valid empty response only after every real source was checked.
            if (custom.ok) return custom;
            if (customAll.ok) return customAll;
            if (standard.ok) return standard;
            if (api.ok) return api;
            return page;
        }

        // Brush downloader ID 2 is intentionally kept separate from manual downloads.
        Result custom = callActionOnce("get_downloading_async", payload, attempts, false);
        if (custom.ok) return custom;
        return callActionOnce("get_downloading", payload, attempts, false);
    }

    private Result mergeDownloadResults(Result[] sources, List<String> attempts) {
        LinkedHashMap<String, JSONObject> merged = new LinkedHashMap<>();
        for (Result source : sources) {
            if (source == null || !source.ok || source.body.isEmpty()) continue;
            try {
                collectDownloadItems(new JSONTokener(source.body).nextValue(), merged);
            } catch (Exception ignored) {}
        }
        if (merged.isEmpty()) return null;
        try {
            JSONArray result = new JSONArray();
            for (JSONObject item : merged.values()) result.put(item);
            JSONObject body = new JSONObject()
                    .put("code", 0)
                    .put("result", result)
                    .put("source", "merged_qbittorrent");
            return new Result(true, body.toString(), "已同步主下载器全部未完成任务",
                    "qBittorrent ID 1", attempts);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void collectDownloadItems(Object value, Map<String, JSONObject> output) {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) collectDownloadItems(array.opt(i), output);
            return;
        }
        if (!(value instanceof JSONObject)) return;
        JSONObject object = (JSONObject) value;
        if (looksLikeDownloadItem(object)) {
            String key = firstText(object, "hash", "id", "download_id", "torrent_id", "tid");
            if (key.isEmpty()) {
                key = firstText(object, "name", "title", "torrent_name") + "|"
                        + firstText(object, "size", "total_size", "save_path");
            }
            JSONObject existing = output.get(key);
            if (existing == null) {
                try { output.put(key, new JSONObject(object.toString())); }
                catch (Exception ignored) { output.put(key, object); }
            } else {
                Iterator<String> keys = object.keys();
                while (keys.hasNext()) {
                    String field = keys.next();
                    Object old = existing.opt(field);
                    Object incoming = object.opt(field);
                    if ((old == null || old == JSONObject.NULL || String.valueOf(old).trim().isEmpty())
                            && incoming != null && incoming != JSONObject.NULL) {
                        try { existing.put(field, incoming); } catch (Exception ignored) {}
                    }
                }
            }
            return;
        }
        Iterator<String> keys = object.keys();
        while (keys.hasNext()) collectDownloadItems(object.opt(keys.next()), output);
    }

    private static boolean looksLikeDownloadItem(JSONObject object) {
        boolean hasIdentity = !firstText(object, "hash", "id", "download_id", "torrent_id", "tid").isEmpty()
                || !firstText(object, "name", "title", "torrent_name").isEmpty();
        boolean hasTaskData = !firstText(object, "state", "status", "progress", "percent",
                "speed", "dlspeed", "download_speed").isEmpty();
        return hasIdentity && hasTaskData;
    }

    private static String firstText(JSONObject object, String... keys) {
        for (String key : keys) {
            Object value = object.opt(key);
            if (value == null || value == JSONObject.NULL) continue;
            String text = String.valueOf(value).trim();
            if (!text.isEmpty() && !"null".equalsIgnoreCase(text)) return text;
        }
        return "";
    }

    private static boolean hasResultItems(Result result) {
        if (result == null || !result.ok || result.body.isEmpty()) return false;
        try {
            Object parsed = new JSONTokener(result.body).nextValue();
            JSONArray array = findArray(parsed);
            return array != null && array.length() > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static JSONArray findArray(Object value) {
        if (value instanceof JSONArray) return (JSONArray) value;
        if (!(value instanceof JSONObject)) return null;
        JSONObject object = (JSONObject) value;
        String[] keys = {"result", "data", "list", "items", "torrents", "downloads", "tasks"};
        for (String key : keys) {
            Object child = object.opt(key);
            if (child instanceof JSONArray) return (JSONArray) child;
        }
        for (String key : keys) {
            Object child = object.opt(key);
            if (child instanceof JSONObject) {
                JSONArray nested = findArray(child);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private Result tryDownloadingPage(List<String> attempts) {
        attempts.add("GET /downloading → native parser");
        try {
            ApiClient.Response response = client.get("/downloading");
            if (!response.isHttpSuccess() || looksLikeLoginPage(response.body)) {
                return fail(response, attempts);
            }
            JSONArray items = new JSONArray();
            Pattern cardPattern = Pattern.compile(
                    "<div\\s+class=\\\"card\\\"[^>]*>(.*?)<input[^>]*class=\\\"download_ids\\\"[^>]*value=\\\"([^\\\"]+)\\\"[^>]*>",
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
            Matcher cards = cardPattern.matcher(response.body);
            while (cards.find()) {
                String card = cards.group(1);
                String id = cleanHtml(cards.group(2));
                String title = extractHtml(card,
                        "<h3[^>]*class=\\\"[^\\\"]*card-title[^\\\"]*\\\"[^>]*>(.*?)</h3>");
                String speed = extractHtml(card,
                        "<div[^>]*id=\\\"speed_text_[^\\\"]+\\\"[^>]*>(.*?)</div>");
                String progressText = extractHtml(card,
                        "<div[^>]*id=\\\"progress_text_[^\\\"]+\\\"[^>]*>(.*?)</div>");
                String image = extractAttribute(card, "<img[^>]*src=\\\"([^\\\"]*)\\\"");
                if (id.isEmpty()) continue;
                JSONObject item = new JSONObject();
                item.put("id", id);
                item.put("name", title.isEmpty() ? id : title);
                item.put("title", title.isEmpty() ? id : title);
                item.put("speed", speed);
                item.put("progress", progressText.replace("%", "").trim());
                item.put("state", speed.contains("暂停") ? "Stoped" : "Downloading");
                item.put("image", image);
                items.put(item);
            }
            JSONObject result = new JSONObject().put("code", 0).put("result", items);
            return new Result(true, result.toString(), "加载成功", "/downloading", attempts);
        } catch (Exception error) {
            return new Result(false, "", humanError(error), "/downloading", attempts);
        }
    }

    private static String extractHtml(String html, String regex) {
        Matcher matcher = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        return matcher.find() ? cleanHtml(matcher.group(1)) : "";
    }

    private static String extractAttribute(String html, String regex) {
        Matcher matcher = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        return matcher.find() ? cleanHtml(matcher.group(1)) : "";
    }

    private static String cleanHtml(String value) {
        if (value == null || value.isEmpty()) return "";
        return Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().replace('\u00a0', ' ').trim();
    }

    private Result tryLoginForm(String path, String form, List<String> attempts) {
        attempts.add("POST " + path);
        try {
            ApiClient.Response response = client.postForm(path, form);
            if (response.isHttpSuccess() && looksLikeLoginPage(response.body)) {
                return new Result(false, response.body, "登录后仍是登录页，请检查用户名和密码", path, attempts);
            }
            if (isUsableLogin(response)) {
                extractBearer(response.body);
                return new Result(true, response.body, "登录成功", path, attempts);
            }
            return fail(response, attempts);
        } catch (Exception error) {
            return new Result(false, "", humanError(error), path, attempts);
        }
    }

    private Result tryLoginJson(String path, JSONObject json, List<String> attempts) {
        attempts.add("POST " + path);
        try {
            ApiClient.Response response = client.postJson(path, json);
            if (response.isHttpSuccess() && looksLikeLoginPage(response.body)) {
                return new Result(false, response.body, "登录后仍是登录页，请检查用户名和密码", path, attempts);
            }
            if (isUsableLogin(response)) {
                extractBearer(response.body);
                return new Result(true, response.body, "登录成功", path, attempts);
            }
            return fail(response, attempts);
        } catch (Exception error) {
            return new Result(false, "", humanError(error), path, attempts);
        }
    }

    private Result probeSession(List<String> attempts) {
        // The authenticated root returns navigation.html; an unauthenticated request returns
        // login.html. This is the most reliable session check and does not depend on internet
        // access (the "version" action may fail when GitHub cannot be reached).
        attempts.add("GET /");
        try {
            ApiClient.Response response = client.get("/");
            if (response.isHttpSuccess() && !looksLikeLoginPage(response.body)) {
                return new Result(true, "{\"code\":0,\"session\":\"ok\"}", "连接成功", "/", attempts);
            }
        } catch (Exception ignored) {}

        // /do is the authenticated action endpoint used by the classic NAStool UI.
        Result actionProbe = callActionOnce("get_sites", new JSONObject(), attempts, false);
        if (actionProbe.ok) return actionProbe;

        // Token-based deployments use ClientResource endpoints. The site list succeeds even
        // when empty and does not depend on an external version server.
        Result apiProbe = tryFormEndpoint("/api/v1/site/list", withDefaults(new JSONObject(), "basic", "1"), attempts);
        if (apiProbe.ok) return apiProbe;

        String[] probes = {"/api/v1/system/status", "/api/v1/system/env"};
        Result last = new Result(false, "", "无法验证登录会话", "", attempts);
        for (String path : probes) {
            attempts.add("GET " + path);
            try {
                ApiClient.Response response = client.get(path);
                if (response.isHttpSuccess() && !looksLikeLoginPage(response.body)) {
                    return new Result(true, response.body, "连接成功", path, attempts);
                }
                last = fail(response, attempts);
            } catch (Exception error) {
                last = new Result(false, "", humanError(error), path, attempts);
            }
        }
        return last;
    }

    private Result tryKnownApi(Operation op, JSONObject payload, List<String> attempts) {
        switch (op) {
            case MEDIA_SEARCH:
                return tryFormEndpoint("/api/v1/media/search", payload, attempts);
            case TORRENT_SEARCH:
                return apiTorrentSearch(payload, attempts);
            case DOWNLOAD_RESOURCE:
                return tryFormEndpoint("/api/v1/download/search", payload, attempts, true);
            case DOWNLOADS:
                // This server exposes its two concrete qBittorrent instances through
                // get_downloading_async: downloader 1 is manual/main, downloader 2 is brush.
                // /api/v1/download/now represents the generic/default downloader and can be
                // empty even immediately after a successful setting=1 submission.
                if (!payload.optString("downloader", payload.optString("downloader_id", "")).isEmpty()) {
                    return new Result(false, "", "指定下载器使用动作接口", "", attempts);
                }
                return tryFormEndpoint("/api/v1/download/now", payload, attempts);
            case RECENT:
                return tryFormEndpoint("/api/v1/download/history", withDefaults(payload, "page", "1"), attempts);
            case SITES:
                return tryFormEndpoint("/api/v1/site/list", withDefaults(payload, "basic", "1"), attempts);
            case AUTO_BRUSH:
                return tryFormEndpoint("/api/v1/brushtask/list", payload, attempts);
            case ORGANIZE:
                JSONObject history = withDefaults(payload, "page", "1");
                try { if (!history.has("pagenum")) history.put("pagenum", "50"); } catch (Exception ignored) {}
                return tryFormEndpoint("/api/v1/organization/history/list", history, attempts);
            case SUBSCRIPTIONS:
                return combinedApiSubscriptions(attempts);
            case DASHBOARD:
            case SERVICES:
                return combinedApiStatus(attempts, op == Operation.SERVICES);
            default:
                return new Result(false, "", "没有已知 API", "", attempts);
        }
    }

    private Result fetchBrush(List<String> attempts) {
        String insightsPath="/mteam-mobile/v1/brush-insights";
        attempts.add("GET "+insightsPath);
        try {
            ApiClient.Response response=client.get(insightsPath);
            JSONObject document=new JSONObject(response.body);JSONArray sites=document.optJSONArray("sites");
            if(response.isHttpSuccess()&&document.optBoolean("ok")&&sites!=null&&sites.length()>0){
                for(int i=0;i<sites.length();i++){JSONObject site=sites.optJSONObject(i);if(site!=null){
                    site.put("cached",document.has("cached")?document.opt("cached"):JSONObject.NULL);
                    site.put("age_seconds",document.has("age_seconds")?document.opt("age_seconds"):JSONObject.NULL);
                }}
                return new Result(true,new JSONObject().put("brush_insights",true).put("items",sites).toString(),"加载成功",insightsPath,attempts);
            }
        }catch(Exception ignored){}
        JSONArray tasks=new JSONArray(); boolean classicOk=false,mteamOk=false;
        String classicError="读取失败",mteamError="读取失败";
        Result classic=tryFormEndpoint("/api/v1/brushtask/list",new JSONObject(),attempts);
        try {
            if(classic.ok){JSONObject data=new JSONObject(classic.body).optJSONObject("data");JSONArray rows=data==null?null:data.optJSONArray("tasks");
                if(rows!=null){classicOk=true;for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item==null)continue;JSONObject copy=new JSONObject(item.toString());String state=item.optString("state");copy.put("status",state.equals("Y")?"自动新增已启用":state.equals("S")?"暂停新增 · 保留做种":state.equals("N")?"已停用":state);copy.remove("state");tasks.put(copy);}}}
            else classicError=classic.message;
        }catch(Exception ignored){classicError="任务数据格式异常";}
        attempts.add("GET /mteam-controls");
        try {
            ApiClient.Response response=client.get("/mteam-controls");
            if(isUsableData(response,false)){JSONObject doc=new JSONObject(response.body),policy=doc.optJSONObject("policy"),status=doc.optJSONObject("status");
                if(policy!=null&&policy.optJSONObject("settings")!=null&&status!=null){JSONObject settings=policy.getJSONObject("settings");JSONArray rows=status.optJSONArray("torrents");int count=rows==null?0:rows.length();
                    String condition=status.optBoolean("stale",true)?"状态待更新":!status.optString("error","").isEmpty()&&!status.optString("error").equals("null")?"运行异常":settings.optBoolean("auto_add",false)?"自动新增已启用":"暂停新增 · 保留做种";
                    tasks.put(new JSONObject().put("name","馒头 MTeam").put("site","MTeam").put("status",condition).put("quality",count+" 个任务 · 同时下载 "+settings.optInt("max_downloads",8)));mteamOk=true;
                }else mteamError="状态数据格式异常";
            }else mteamError=fail(response,attempts).message;
        }catch(Exception e){mteamError=humanError(e);}
        if(!classicOk&&!mteamOk)return new Result(false,"","原生刷流："+classicError+"；馒头："+mteamError,"刷流状态",attempts);
        try {if(!classicOk)tasks.put(new JSONObject().put("name","原生刷流任务").put("status","读取失败").put("quality",classicError));if(!mteamOk)tasks.put(new JSONObject().put("name","馒头 MTeam").put("status","读取失败").put("quality",mteamError));return new Result(true,new JSONObject().put("items",tasks).toString(),"加载成功","刷流状态",attempts);}catch(Exception e){return new Result(false,"","状态解析失败","刷流状态",attempts);}
    }

    /** One authenticated, read-only batch; failures never affect search or trigger a submit. */
    void nasBatch(JSONObject body, String id, Callback callback) {
        executor.execute(() -> {
            String path = "/mteam-mobile/v1/download-batches";
            Result result;
            try {
                ApiClient.Response response;
                if (body == null) response = client.get(path + "/" + java.util.UUID.fromString(id));
                else {
                    ApiClient.Response token = client.get(path + "/token");
                    if (!token.isHttpSuccess()) throw new java.io.IOException();
                    JSONObject payload = new JSONObject(body.toString())
                            .put("csrf", new JSONObject(token.body).getString("csrf"));
                    response = client.postJsonOnce(path, payload);
                }
                JSONObject data = new JSONObject(response.body);
                boolean accepted = response.isHttpSuccess() && data.optBoolean("ok");
                result = new Result(accepted, response.body, data.optString("error", "NAS 批次暂不可用"), path, java.util.Collections.emptyList());
            } catch (Exception error) {
                result = new Result(false, "", "无法确认 NAS 批次，请打开批量记录核对", path, java.util.Collections.emptyList());
            }
            deliver(callback, result);
        });
    }
    void lookupDownloadPresence(JSONArray items, Callback callback) {
        executor.execute(() -> {
            String path = "/mteam-mobile/v1/download-presence";
            List<String> attempts = new ArrayList<>(); attempts.add("POST " + path);
            Result result;
            try {
                ApiClient.Response response = client.postJsonOnce(path, new JSONObject().put("items", items));
                JSONObject data = new JSONObject(response.body);
                if (!response.isHttpSuccess() || !data.optBoolean("ok") || data.optJSONArray("items") == null)
                    result = new Result(false, "", "下载记录暂不可用", path, attempts);
                else result = new Result(true, data.toString(), "", path, attempts);
            } catch (Exception error) { result = new Result(false, "", "下载记录暂不可用", path, attempts); }
            deliver(callback, result);
        });
    }

    void searchResourceDetail(String id, Callback callback) {
        final String origin=client.getBaseUrl();
        metadataExecutor.execute(()->{
            String path="/mteam-mobile/v1/search-detail/hdfans/"+id;
            Result result;
            try {
                if(!id.matches("[0-9]{1,20}"))throw new IllegalArgumentException();
                ApiClient.Response response=client.get(path);JSONObject body=new JSONObject(response.body);
                if(!origin.equals(client.getBaseUrl()))throw new java.io.IOException("Server changed");
                boolean ok=response.isHttpSuccess()&&body.optBoolean("ok")&&body.optJSONObject("item")!=null;
                result=new Result(ok,ok?body.toString():"",ok?"":body.optString("error","详情暂不可用，请重试"),path,new ArrayList<>());
            } catch(Exception error){result=new Result(false,"","详情暂不可用，请重试",path,new ArrayList<>());}
            deliver(callback,result);
        });
    }

    void closeMetadata(){metadataExecutor.shutdownNow();}

    void searchProgressively(JSONObject payload, Callback progress, Callback completed) {
        final SearchRun run=new SearchRun();
        if(!startSearch(run)){deliver(completed,new Result(false,"","已有搜索正在进行，请等待当前搜索结束","",new ArrayList<>()));return;}
        executor.execute(()->{
            run.worker=Thread.currentThread();if(run.cancelled)return;
            List<String> attempts=new ArrayList<>();String path="/mteam-mobile/v1/search-jobs",last="";
            Result result;
            try {
                ApiClient.Response capability=client.get("/mteam-mobile/v1/search-capabilities");
                if(capability.code==404||capability.code==405){
                    result=apiTorrentSearch(payload,attempts);
                }else{
                    JSONObject caps=checkedSearchResponse(capability);
                    if(caps.optInt("progressive_search")!=1)throw new IllegalStateException("当前服务未启用分批搜索，请更新服务后重试");
                    if(run.cancelled)return;
                    String rid=java.util.UUID.randomUUID().toString();JSONObject request=new JSONObject(payload.toString()).put("request_id",rid);
                    JSONObject state=null;
                    // Submit exactly once. If the response is lost, only read this UUID.
                    ApiClient.Response submitted=null;
                    try {submitted=client.postJsonOnce(path,request);}catch(java.io.IOException uncertain){}
                    if(submitted!=null){state=checkedSearchResponse(submitted);rid=state.getString("request_id");}
                    long deadline=android.os.SystemClock.elapsedRealtime()+240000;int version=-1,failures=0;
                    while(true){
                        if(run.cancelled)return;
                        if(state==null){
                            try {state=checkedSearchResponse(client.get(path+"/"+rid));failures=0;}
                            catch(java.io.IOException readFailure){if(++failures>=3)throw readFailure;Thread.sleep(1500);continue;}
                        }
                        last=state.toString();
                        if(state.optInt("version")!=version){version=state.optInt("version");String stateBody=last;main.post(()->{if(!run.cancelled&&searchPending.get()==run)progress.onResult(new Result(true,stateBody,"",path,attempts));});}
                        if(state.optBoolean("done"))break;
                        if(android.os.SystemClock.elapsedRealtime()>=deadline)throw new IllegalStateException("部分站点仍未结束，已保留收到的结果；未重新提交查询");
                        Thread.sleep(1200);state=null;
                    }
                    result=new Result(true,last,"查询完成",path,attempts);
                }
            }catch(Exception e){result=new Result(false,last,"搜索未完成："+humanError(e),path,attempts);}
            Result finalResult=result;main.post(()->finishSearch(run,completed,finalResult));
        });
    }
    private JSONObject checkedSearchResponse(ApiClient.Response response)throws Exception{
        if(!response.isHttpSuccess())throw new IllegalStateException(response.code==401?"登录已失效，请重新连接 NAS":response.code==404?"查询已失效，未自动重新提交":"站点查询服务返回 "+response.code);
        JSONObject data=new JSONObject(response.body);if(!data.optBoolean("ok"))throw new IllegalStateException(data.optString("error","搜索响应无效"));return data;
    }

    private Result apiTorrentSearch(JSONObject payload, List<String> attempts) {
        JSONObject mapped = new JSONObject();
        try {
            String type = payload.optString("type", payload.optString("media_type", ""));
            String legacyType = ("movie".equalsIgnoreCase(type) || "电影".equals(type) || "MOV".equalsIgnoreCase(type)) ? "MOV" : "TV";
            mapped.put("search_word", payload.optString("keyword", payload.optString("title", "")));
            mapped.put("tmdbid", payload.optString("tmdbid", ""));
            mapped.put("media_type", legacyType);
            mapped.put("unident", payload.optString("tmdbid", "").trim().isEmpty()?"1":"0");
        } catch (Exception ignored) {}
        Result start = tryFormEndpoint("/api/v1/search/keyword", mapped, attempts);
        try {JSONObject status=new JSONObject(start.body);if(status.optInt("code",-1)==1 && status.optString("msg", "").contains("未搜索到任何资源"))return new Result(true,"{\"data\":[]}","没有匹配资源",start.endpoint,attempts);}catch(Exception ignored){}
        if (!start.ok) return new Result(false,start.body,"搜索尚未完成或连接失败；未重复发起搜索。"+start.message,start.endpoint,attempts);
        try {JSONObject status=new JSONObject(start.body);if(status.optInt("code",-1)==1 && status.optString("msg", "").contains("未搜索到任何资源"))return new Result(true,"{\"data\":[]}","没有匹配资源",start.endpoint,attempts);if(status.optInt("code",-1)!=0)return new Result(false,start.body,status.optString("msg","服务器仍在搜索，请稍后再试"),start.endpoint,attempts);}catch(Exception e){return new Result(false,start.body,"无法确认本次搜索完成，请稍后再试",start.endpoint,attempts);}
        return tryFormEndpoint("/api/v1/search/result", new JSONObject(), attempts);
    }

    private Result combinedApiSubscriptions(List<String> attempts) {
        Result movies = tryFormEndpoint("/api/v1/subscribe/movie/list", new JSONObject(), attempts);
        Result television = tryFormEndpoint("/api/v1/subscribe/tv/list", new JSONObject(), attempts);
        if (!movies.ok && !television.ok) return television;
        JSONArray combined = new JSONArray();
        appendResultArray(combined, movies.body, "电影");
        appendResultArray(combined, television.body, "电视剧");
        try {
            return new Result(true, new JSONObject().put("code", 0).put("result", combined).toString(),
                    "加载成功", "订阅列表", attempts);
        } catch (Exception ignored) {
            return movies.ok ? movies : television;
        }
    }

    private Result combinedApiStatus(List<String> attempts, boolean detailed) {
        JSONObject summary = new JSONObject();
        try { summary.put("连接状态", "在线"); } catch (Exception ignored) {}
        String[] paths = detailed
                ? new String[]{"/api/v1/system/version", "/api/v1/library/sync/status", "/api/v1/library/mediaserver/statistics", "/api/v1/library/space"}
                : new String[]{"/api/v1/system/version", "/api/v1/library/mediaserver/statistics", "/api/v1/library/space"};
        boolean any = false;
        Result last = new Result(false, "", "状态接口不可用", "", attempts);
        for (String path : paths) {
            Result item = tryFormEndpoint(path, new JSONObject(), attempts);
            if (item.ok) {
                any = true;
                try { summary.put(apiPathLabel(path), compactStatus(item.body)); } catch (Exception ignored) {}
            } else last = item;
        }
        return any ? new Result(true, summary.toString(), "加载成功", "状态组合", attempts) : last;
    }

    private static String apiPathLabel(String path) {
        if (path.endsWith("/version")) return "版本";
        if (path.endsWith("/sync/status")) return "媒体同步";
        if (path.endsWith("/statistics")) return "媒体库";
        if (path.endsWith("/space")) return "存储空间";
        return path;
    }

    private static JSONObject withDefaults(JSONObject source, String key, String value) {
        JSONObject copy;
        try { copy = source == null ? new JSONObject() : new JSONObject(source.toString()); }
        catch (Exception ignored) { copy = new JSONObject(); }
        try { if (!copy.has(key)) copy.put(key, value); } catch (Exception ignored) {}
        return copy;
    }

    private Result tryRestCandidates(Operation op, JSONObject payload, List<String> attempts) {
        String[] paths = restPaths(op);
        if (paths.length == 0) return new Result(false, "", "没有 REST 候选接口", "", attempts);
        boolean post = op == Operation.MEDIA_SEARCH || op == Operation.TORRENT_SEARCH
                || op == Operation.DOWNLOAD_RESOURCE || op == Operation.ORGANIZE;
        Result last = new Result(false, "", "接口不可用", "", attempts);
        for (String path : paths) {
            try {
                String actualPath = post ? path : appendQuery(path, payload);
                attempts.add((post ? "POST " : "GET ") + actualPath);
                ApiClient.Response response = post ? client.postJson(path, payload) : client.get(actualPath);
                if (isUsableData(response, op == Operation.DOWNLOAD_RESOURCE)) {
                    return new Result(true, normalizeJson(response.body), "加载成功", path, attempts);
                }
                last = fail(response, attempts);
            } catch (Exception error) {
                last = new Result(false, "", humanError(error), path, attempts);
            }
        }
        return last;
    }

    private Result tryActionCandidates(Operation op, JSONObject payload, List<String> attempts) {
        String[] actions = actionNames(op);
        Result last = new Result(false, "", "NAStool 未返回可识别的数据", "", attempts);
        for (String action : actions) {
            last = callActionOnce(action, payload, attempts, op == Operation.DOWNLOAD_RESOURCE);
            if (last.ok) return last;
        }
        return last;
    }

    private Result tryFormEndpoint(String path, JSONObject payload, List<String> attempts) {
        return tryFormEndpoint(path, payload, attempts, false);
    }

    private Result tryFormEndpoint(String path, JSONObject payload, List<String> attempts, boolean mutation) {
        attempts.add("POST " + path);
        try {
            ApiClient.Response response = client.postForm(path, formFromJson(payload));
            if (isUsableData(response, mutation)) {
                return new Result(true, normalizeJson(response.body), mutation ? "操作成功" : "加载成功", path, attempts);
            }
            return fail(response, attempts);
        } catch (Exception error) {
            return new Result(false, "", humanError(error), path, attempts);
        }
    }

    private Result callActionOnce(String action, JSONObject payload, List<String> attempts, boolean mutation) {
        Result last = new Result(false, "", "动作不可用", action, attempts);
        // Verified against this user's live customized server with the Windows
        // connection debugger: Cookie Session + application/json + data object.
        try {
            JSONObject envelope = new JSONObject().put("cmd", action).put("data", payload == null ? new JSONObject() : payload);
            attempts.add("POST /do JSON → " + action);
            ApiClient.Response response = mutation ? client.postJsonOnce("/do", envelope) : client.postJson("/do", envelope);
            if (mutation) {
                if (response.code >= 200 && response.code < 300 && !looksLikeLoginPage(response.body)) {
                    try {
                        JSONObject reply = new JSONObject(response.body);
                        boolean hasOutcome = reply.has("code") || reply.has("retcode") || reply.has("success");
                        if (hasOutcome) {
                            if (isUsableData(response, true)) {
                                return new Result(true, normalizeJson(response.body), "操作成功", action, attempts);
                            }
                            return fail(response, attempts);
                        }
                    } catch (Exception ignored) { /* No explicit acknowledgement: preserve uncertainty. */ }
                }
                return mutationUncertain(action, attempts, "HTTP " + response.code);
            }
            if (isUsableData(response, mutation)) {
                return new Result(true, normalizeJson(response.body), mutation ? "操作成功" : "加载成功", action, attempts);
            }
            last = fail(response, attempts);
        } catch (Exception error) {
            if (mutation) { return mutationUncertain(action, attempts, humanError(error)); }
            last = new Result(false, "", humanError(error), action, attempts);
        }

        // Compatibility fallbacks for stock/other NAStool 3.x deployments.
        String form = "cmd=" + enc(action) + "&data=" + enc(payload == null ? "{}" : payload.toString());
        attempts.add("POST /do FORM → " + action);
        try {
            ApiClient.Response response = client.postForm("/do", form);
            if (isUsableData(response, mutation)) {
                return new Result(true, normalizeJson(response.body), mutation ? "操作成功" : "加载成功", action, attempts);
            }
            last = fail(response, attempts);
        } catch (Exception error) {
            last = new Result(false, "", humanError(error), action, attempts);
        }
        for (String endpoint : new String[]{"/web/action", "/api/v1/action"}) {
            attempts.add("POST " + endpoint + " → " + action);
            try {
                ApiClient.Response response = client.postForm(endpoint, form);
                if (isUsableData(response, mutation)) {
                    return new Result(true, normalizeJson(response.body), mutation ? "操作成功" : "加载成功", action, attempts);
                }
                last = fail(response, attempts);
            } catch (Exception error) {
                last = new Result(false, "", humanError(error), action, attempts);
            }
        }
        return last;
    }

    private Result mutationUncertain(String action, List<String> attempts, String detail) {
        return new Result(false, "", "提交结果尚未确认，服务器可能已执行。请先查看任务状态，勿直接重复提交。"
                + "\n" + detail, action, attempts, true);
    }

    private Result legacyTorrentSearch(JSONObject payload, List<String> attempts) {
        JSONObject mapped = new JSONObject();
        try {
            String type = payload.optString("type", payload.optString("media_type", ""));
            String legacyType = ("movie".equalsIgnoreCase(type) || "电影".equals(type) || "MOV".equalsIgnoreCase(type)) ? "MOV" : "TV";
            mapped.put("search_word", payload.optString("keyword", payload.optString("title", "")));
            mapped.put("tmdbid", payload.optString("tmdbid", ""));
            mapped.put("media_type", legacyType);
            mapped.put("unident", 0);
        } catch (Exception ignored) {}
        Result start = callActionOnce("search", mapped, attempts, false);
        if (!start.ok) return start;
        return callActionOnce("get_search_result", new JSONObject(), attempts, false);
    }

    private Result combinedSubscriptions(List<String> attempts) {
        Result movies = callActionOnce("get_movie_rss_list", new JSONObject(), attempts, false);
        Result television = callActionOnce("get_tv_rss_list", new JSONObject(), attempts, false);
        if (!movies.ok && !television.ok) return television;
        JSONArray combined = new JSONArray();
        appendResultArray(combined, movies.body, "电影");
        appendResultArray(combined, television.body, "电视剧");
        try {
            return new Result(true, new JSONObject().put("code", 0).put("result", combined).toString(),
                    "加载成功", "订阅列表", attempts);
        } catch (Exception ignored) {
            return movies.ok ? movies : television;
        }
    }

    private void appendResultArray(JSONArray target, String body, String type) {
        try {
            JSONObject root = new JSONObject(body);
            JSONArray list = root.optJSONArray("result");
            if (list == null) list = root.optJSONArray("Items");
            if (list == null) list = root.optJSONArray("data");
            JSONObject dataObject = root.optJSONObject("data");
            if (list == null && dataObject != null) {
                list = dataObject.optJSONArray("result");
                if (list == null) list = dataObject.optJSONArray("Items");
                if (list == null) list = dataObject.optJSONArray("list");
                if (list == null) list = dataObject.optJSONArray("data");
            }
            if (list == null) return;
            for (int i = 0; i < list.length(); i++) {
                Object value = list.opt(i);
                if (value instanceof JSONObject && !((JSONObject) value).has("media_type")) {
                    ((JSONObject) value).put("media_type", type);
                }
                target.put(value);
            }
        } catch (Exception ignored) {}
    }

    private Result combinedStatus(List<String> attempts, boolean detailed) {
        JSONObject summary = new JSONObject();
        try { summary.put("连接状态", "在线"); } catch (Exception ignored) {}
        String[] actions = detailed
                ? new String[]{"version", "mediasync_state", "get_system_processes", "get_indexer_statistics"}
                : new String[]{"version", "get_library_mediacount", "get_library_spacesize"};
        boolean any = false;
        Result last = new Result(false, "", "状态接口不可用", "", attempts);
        for (String action : actions) {
            Result item = callActionOnce(action, new JSONObject(), attempts, false);
            if (item.ok) {
                any = true;
                try { summary.put(actionLabel(action), compactStatus(item.body)); } catch (Exception ignored) {}
            } else last = item;
        }
        return any ? new Result(true, summary.toString(), "加载成功", "状态组合", attempts) : last;
    }

    private static String actionLabel(String action) {
        if ("version".equals(action)) return "版本";
        if ("mediasync_state".equals(action)) return "媒体同步";
        if ("get_system_processes".equals(action)) return "系统进程";
        if ("get_indexer_statistics".equals(action)) return "索引器";
        if ("get_library_mediacount".equals(action)) return "媒体库";
        if ("get_library_spacesize".equals(action)) return "存储空间";
        return action;
    }

    private static String compactStatus(String body) {
        String text = body == null ? "" : body.replace('\n', ' ').trim();
        try {
            Object parsed = new JSONTokener(text).nextValue();
            String compact = compactStatusValue(parsed);
            if (!compact.isEmpty()) return compact;
        } catch (Exception ignored) {}
        return text.length() > 120 ? text.substring(0, 120) + "…" : text;
    }

    private static String compactStatusValue(Object value) {
        if (value instanceof JSONArray) return ((JSONArray) value).length() + " 项";
        if (!(value instanceof JSONObject)) return value == null ? "" : String.valueOf(value);
        JSONObject object = (JSONObject) value;
        for (String key : new String[]{"result", "data", "status", "system"}) {
            Object nested = object.opt(key);
            if (nested instanceof JSONObject || nested instanceof JSONArray) {
                String compact = compactStatusValue(nested);
                if (!compact.isEmpty()) return compact;
            }
        }
        StringBuilder out = new StringBuilder();
        int count = 0;
        Iterator<String> keys = object.keys();
        while (keys.hasNext() && count < 4) {
            String key = keys.next();
            if ("code".equals(key) || "success".equals(key) || "message".equals(key)) continue;
            Object item = object.opt(key);
            if (item == null || item == JSONObject.NULL || item instanceof JSONObject || item instanceof JSONArray) continue;
            String label = statusFieldLabel(key);
            if (out.length() > 0) out.append(" · ");
            if ("version".equals(key) || "status".equals(key)) out.append(item);
            else out.append(label).append(' ').append(item);
            count++;
        }
        return out.toString();
    }

    private static String statusFieldLabel(String key) {
        if ("movies".equals(key) || "movie".equals(key)) return "电影";
        if ("tv".equals(key) || "tvs".equals(key)) return "剧集";
        if ("episodes".equals(key)) return "单集";
        if ("total".equals(key)) return "总计";
        if ("free".equals(key) || "available".equals(key)) return "可用";
        if ("used".equals(key)) return "已用";
        return key.replace('_', ' ');
    }

    private String[] restPaths(Operation op) {
        switch (op) {
            case DASHBOARD: return new String[]{"/api/v1/dashboard", "/api/v1/system/status"};
            case MEDIA_SEARCH: return new String[]{"/api/v1/search/media", "/api/v1/media/search"};
            case TORRENT_SEARCH: return new String[]{"/api/v1/search/torrents", "/api/v1/resource/search"};
            case DOWNLOAD_RESOURCE: return new String[]{"/api/v1/download", "/api/v1/resource/download"};
            case DOWNLOADS: return new String[]{"/api/v1/downloads", "/api/v1/downloading"};
            case RECENT: return new String[]{"/api/v1/download/history", "/api/v1/downloaded"};
            case SUBSCRIPTIONS: return new String[]{"/api/v1/subscribe", "/api/v1/subscriptions"};
            case SITES: return new String[]{"/api/v1/sites", "/api/v1/site"};
            case AUTO_BRUSH: return new String[]{"/api/v1/brush", "/api/v1/brush/tasks"};
            case ORGANIZE: return new String[]{"/api/v1/transfer", "/api/v1/media/organize"};
            case SERVICES: return new String[]{"/api/v1/system/status", "/api/v1/services"};
            case SETTINGS: return new String[]{"/api/v1/config", "/api/v1/system/env"};
            default: return new String[0];
        }
    }

    private String[] actionNames(Operation op) {
        switch (op) {
            case DASHBOARD: return new String[]{"get_dashboard", "get_dashboard_data", "get_system_status"};
            case MEDIA_SEARCH: return new String[]{"search_media_infos", "search_media", "get_search_media", "search_media_info"};
            case TORRENT_SEARCH: return new String[]{"get_search_result", "search_torrents", "search_pt_resource", "search_result"};
            case DOWNLOAD_RESOURCE: return new String[]{"download", "download_link", "download_resource", "download_torrent"};
            case DOWNLOADS: return new String[]{"get_downloading_async", "get_downloading"};
            case RECENT: return new String[]{"get_downloaded", "get_download_history", "get_recent_downloads"};
            case SUBSCRIPTIONS: return new String[]{"get_movie_rss_list", "get_tv_rss_list", "get_subscribe", "get_subscriptions"};
            case SITES: return new String[]{"get_sites", "get_site_list", "get_site"};
            case AUTO_BRUSH: return new String[]{"get_brush_tasks", "get_brush_task", "get_brush"};
            case ORGANIZE: return new String[]{"get_transfer_history", "get_transfer_tasks", "get_media_transfer"};
            case SERVICES: return new String[]{"version", "mediasync_state", "get_service_status", "get_system_status"};
            case SETTINGS: return new String[]{"get_config", "get_setting", "get_system_config"};
            default: return new String[0];
        }
    }

    private boolean isUsableLogin(ApiClient.Response response) {
        if (!response.isHttpSuccess() || response.body.isEmpty()) return false;
        String lower = response.body.toLowerCase();
        if (lower.contains("invalid password") || lower.contains("密码错误") || lower.contains("登录失败")) return false;
        if (response.code >= 300 && response.code < 400) return true;
        if (lower.startsWith("{") || lower.startsWith("[")) {
            try {
                Object parsed = new JSONTokener(response.body).nextValue();
                if (parsed instanceof JSONObject) {
                    JSONObject obj = (JSONObject) parsed;
                    if (obj.has("success")) return obj.optBoolean("success", false);
                    if (obj.has("code")) return obj.optInt("code", -1) == 0;
                    if (obj.has("retcode")) return obj.optInt("retcode", -1) == 0;
                    return obj.has("access_token") || obj.has("token") || obj.has("data");
                }
            } catch (Exception ignored) {}
        }
        return !looksLikeLoginPage(response.body);
    }

    private static boolean isMissingEndpoint(Result result) {
        if (result == null) return false;
        return result.message.contains("HTTP 404") || result.message.contains("HTTP 405");
    }

    private static boolean isLoginPageFailure(Result result) {
        return result != null && result.message.contains("登录后仍是登录页");
    }

    private static Result betterLoginFailure(Result webFailure, Result tokenFailure) {
        if (tokenFailure != null
                && !tokenFailure.message.isEmpty()
                && !isMissingEndpoint(tokenFailure)
                && !tokenFailure.message.contains("服务器返回了网页")) {
            return tokenFailure;
        }
        return webFailure != null ? webFailure : tokenFailure;
    }

    private boolean isUsableData(ApiClient.Response response, boolean mutation) {
        if (!response.isHttpSuccess() || looksLikeLoginPage(response.body)) return false;
        if (response.body.isEmpty()) return mutation;
        String trimmed = response.body.trim();
        if (!(trimmed.startsWith("{") || trimmed.startsWith("["))) return false;
        try {
            Object parsed = new JSONTokener(trimmed).nextValue();
            if (parsed instanceof JSONObject) {
                JSONObject obj = (JSONObject) parsed;
                if (obj.has("code") && (mutation ? obj.optInt("code", 0) != 0 : obj.optInt("code", 0) < 0)) return false;
                if (obj.has("retcode") && (mutation ? obj.optInt("retcode", 0) != 0 : obj.optInt("retcode", 0) < 0)) return false;
                if (obj.has("success") && !obj.optBoolean("success", true)) return false;
                if (!mutation && obj.length() == 0) return false;
            }
            return parsed instanceof JSONObject || parsed instanceof JSONArray;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void extractBearer(String body) {
        try {
            JSONObject obj = new JSONObject(body);
            String token = obj.optString("access_token", obj.optString("token", ""));
            if (token.isEmpty() && obj.optJSONObject("data") != null) {
                JSONObject data = obj.optJSONObject("data");
                token = data.optString("access_token", data.optString("token", ""));
            }
            if (!token.isEmpty()) client.setBearerToken(token);
        } catch (Exception ignored) {}
    }

    private static String normalizeJson(String body) {
        try {
            Object value = new JSONTokener(body).nextValue();
            if (value instanceof JSONObject) return ((JSONObject) value).toString();
            if (value instanceof JSONArray) return ((JSONArray) value).toString();
        } catch (Exception ignored) {}
        return body;
    }

    private static boolean looksLikeLoginPage(String body) {
        if (body == null) return false;
        String lower = body.toLowerCase();
        // navigation.html intentionally contains hidden username/password inputs for
        // browser password managers, so a generic password-field check is a false positive.
        return lower.contains("<title>登录 - nastool</title>")
                || (lower.contains("id=\"login_retmsg\"")
                && lower.contains("name=\"username\"")
                && lower.contains("name=\"password\""));
    }

    private static Result fail(ApiClient.Response response, List<String> attempts) {
        if(response.code==401)return new Result(false,response.body,"HTTP 401 · "+com.cloudcoco.mteam.ConnectionIssue.http(401,"","server",""),response.url,attempts);
        String snippet = response.body == null ? "" : response.body.replace('\n', ' ').trim();
        String lower = snippet.toLowerCase();
        if (lower.startsWith("<!doctype html") || lower.startsWith("<html") || response.contentType.toLowerCase().contains("text/html")) {
            String message = response.code == 404
                    ? "HTTP 404 · 当前 NAStool 不存在该接口"
                    : "HTTP " + response.code + " · 服务器返回了网页，不是数据接口";
            return new Result(false, response.body, message, response.url, attempts);
        }
        try {
            JSONObject object = new JSONObject(snippet);
            String serverMessage = object.optString("msg", object.optString("message", object.optString("retmsg", object.optString("error", "")))).trim();
            if (!serverMessage.isEmpty() || object.has("error_code") || object.has("component")) {
                return new Result(false, response.body, "HTTP "+response.code+" · "+com.cloudcoco.mteam.ConnectionIssue.http(response.code,object.optString("error_code"),object.optString("component","server"),serverMessage), response.url, attempts);
            }
        } catch (Exception ignored) {}
        if (snippet.length() > 180) snippet = snippet.substring(0, 180) + "…";
        String message = "HTTP " + response.code + " · " + com.cloudcoco.mteam.ConnectionIssue.http(response.code,"","server","");
        return new Result(false, response.body, message, response.url, attempts);
    }

    private static String appendQuery(String path, JSONObject payload) {
        if (payload == null || payload.length() == 0) return path;
        StringBuilder query = new StringBuilder(path).append('?');
        JSONArray names = payload.names();
        if (names == null) return path;
        for (int i = 0; i < names.length(); i++) {
            String key = names.optString(i);
            if (i > 0) query.append('&');
            query.append(enc(key)).append('=').append(enc(payload.optString(key)));
        }
        return query.toString();
    }

    private static String formFromJson(JSONObject payload) {
        if (payload == null || payload.length() == 0) return "";
        StringBuilder form = new StringBuilder();
        JSONArray names = payload.names();
        if (names == null) return "";
        for (int i = 0; i < names.length(); i++) {
            String key = names.optString(i);
            if (i > 0) form.append('&');
            form.append(enc(key)).append('=').append(enc(payload.optString(key)));
        }
        return form.toString();
    }

    private static String enc(String value) {
        try { return URLEncoder.encode(value == null ? "" : value, "UTF-8"); }
        catch (Exception ignored) { return ""; }
    }

    private static String humanError(Exception error) { return com.cloudcoco.mteam.ConnectionIssue.message(error); }

    private void deliver(final Callback callback, final Result result) {
        main.post(new Runnable() {
            @Override public void run() { callback.onResult(result); }
        });
    }
}
