package com.nastool.mobile;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

class ApiClient {
    static final class Response {
        final int code;
        final String body;
        final String contentType;
        final String url;

        Response(int code, String body, String contentType, String url) {
            this.code = code;
            this.body = body == null ? "" : body;
            this.contentType = contentType == null ? "" : contentType;
            this.url = url;
        }

        boolean isHttpSuccess() { return code >= 200 && code < 400; }
    }

    private static final class Session {
        final String baseUrl, token;
        final CookieManager cookies;
        final long generation;
        Session(String baseUrl, String token, CookieManager cookies, long generation) {
            this.baseUrl=baseUrl; this.token=token; this.cookies=cookies; this.generation=generation;
        }
    }
    private static CookieManager newCookies() { return new CookieManager(null, CookiePolicy.ACCEPT_ALL); }
    private volatile Session session = new Session("", "", newCookies(), 0);
    private volatile SecureStore sessionStore;
    private final Object sessionLock = new Object(), refreshLock = new Object();
    void setSessionStore(SecureStore store) { sessionStore=store; }

    private final java.util.concurrent.ConcurrentHashMap<Thread,HttpURLConnection> connections;
    void cancel(Thread worker) { if(worker==null)return;worker.interrupt();HttpURLConnection c=connections.get(worker);if(c!=null)c.disconnect(); }
    ApiClient() { this(new java.util.concurrent.ConcurrentHashMap<>()); }
    private ApiClient(java.util.concurrent.ConcurrentHashMap<Thread,HttpURLConnection> connections) { this.connections=connections; }

    void setBaseUrl(String value) {
        String normalized = value == null ? "" : value.trim();
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            normalized = "https://" + normalized;
        }
        while (normalized.endsWith("/")) normalized = normalized.substring(0, normalized.length() - 1);
        try {
            URL origin = new URL(normalized);
            boolean loopback = "127.0.0.1".equals(origin.getHost()) || "localhost".equals(origin.getHost());
            if (!"https".equals(origin.getProtocol()) && !("http".equals(origin.getProtocol()) && loopback)) {
                throw new IllegalArgumentException("服务器必须使用 HTTPS 加密连接");
            }
            if (origin.getHost().isEmpty() || origin.getUserInfo() != null
                    || origin.getQuery() != null || origin.getRef() != null) {
                throw new IllegalArgumentException("请填写有效的服务器地址，不要包含账号、查询参数或片段");
            }
        } catch (java.net.MalformedURLException error) {
            throw new IllegalArgumentException("服务器地址无效", error);
        }
        synchronized (sessionLock) {
            if (!session.baseUrl.equals(normalized))
                session=new Session(normalized,"",newCookies(),session.generation+1);
        }
    }

    String getBaseUrl() { return session.baseUrl; }
    String getBearerToken() { return session.token; }

    void clearSession() {
        synchronized (sessionLock) {
            session=new Session(session.baseUrl,"",newCookies(),session.generation+1);
        }
    }

    void setBearerToken(String token) {
        synchronized (sessionLock) {
            session=new Session(session.baseUrl,token==null?"":token,session.cookies,session.generation);
        }
    }

    Response get(String path) throws Exception {
        return execute("GET", path, null, null);
    }

    Response postForm(String path, String form) throws Exception {
        return execute("POST", path, "application/x-www-form-urlencoded; charset=UTF-8", form);
    }

    Response postJson(String path, JSONObject body) throws Exception {
        return execute("POST", path, "application/json; charset=UTF-8", body == null ? "{}" : body.toString());
    }

    Response postJsonOnce(String path, JSONObject body) throws Exception {
        return execute("POST", path, "application/json; charset=UTF-8", body == null ? "{}" : body.toString(), false);
    }

    private Response execute(String method, String path, String contentType, String body) throws Exception {
        return execute(method, path, contentType, body, true);
    }

    private Response execute(String method, String path, String contentType, String body, boolean followRedirects) throws Exception {
        Session used=session;
        Response response=executeOnce(used,method,path,contentType,body,followRedirects);
        String requestPath=new URL(path.startsWith("http")?path:used.baseUrl+(path.startsWith("/")?path:"/"+path)).getPath();
        if ((response.code==401 || response.code==403) && !isLoginPath(requestPath)) {
            Session renewed=refreshSession(used);
            if (renewed!=null) {
                // Deliberately bypass this interceptor on replay. Even a second 401/403
                // is returned to the caller; uncertain transport failures are never replayed.
                response=executeOnce(renewed,method,path,contentType,body,followRedirects);
            }
        }
        return response;
    }

    private static boolean isLoginPath(String path) {
        return path.equals("/") || path.equals("/login") || path.equals("/api/v1/user/login")
                || path.equals("/api/v1/login/access-token");
    }

    private Session refreshSession(Session failed) throws Exception {
        SecureStore store=sessionStore;
        if (store==null) return null;
        synchronized (refreshLock) {
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Search cancelled");
            Session current=session;
            if (current.generation!=failed.generation) return null;
            if (current!=failed) return current;
            SecureStore.Credentials credentials=store.credentials();
            if (!credentials.server.equals(failed.baseUrl) || credentials.username.isEmpty() || credentials.password.isEmpty()) return null;

            // Refresh in an isolated session. Failed login must not erase a working
            // token, touch MTeam storage, or mutate the cookies of in-flight requests.
            ApiClient login=new ApiClient(connections) {
                @Override HttpURLConnection openConnection(URL url) throws Exception { return ApiClient.this.openConnection(url); }
            };
            login.setBaseUrl(failed.baseUrl);
            String form="username="+java.net.URLEncoder.encode(credentials.username,"UTF-8")
                    +"&password="+java.net.URLEncoder.encode(credentials.password,"UTF-8");
            login.get("/");
            Response web=login.postForm("/",form+"&remember=on");
            if (web.code==404 || web.code==405) login.postForm("/login",form+"&remember=on");
            Response result=login.postForm("/api/v1/user/login",form);
            if (result.code<200 || result.code>=300) return null;
            String token;
            try {
                JSONObject json=new JSONObject(result.body);
                if (json.has("success") && !json.optBoolean("success",false)) return null;
                if (json.has("retcode") && json.optInt("retcode",-1)!=0) return null;
                if (json.has("code") && json.optInt("code",-1)!=0 && json.optInt("code",-1)!=200) return null;
                token=tokenFrom(json);
                if (token.isEmpty() && json.optJSONObject("data")!=null) token=tokenFrom(json.getJSONObject("data"));
            } catch (org.json.JSONException invalid) { return null; }
            if (token.isEmpty()) return null;
            synchronized (sessionLock) {
                if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Search cancelled");
                if (session!=failed || !store.replaceToken(credentials,token)) return null;
                // Durable encrypted commit precedes publication of the complete token/cookie pair.
                session=new Session(failed.baseUrl,token,login.session.cookies,failed.generation);
                return session;
            }
        }
    }

    private static String tokenFrom(JSONObject json) {
        Object token=json.opt("access_token");
        if (!(token instanceof String) || ((String)token).trim().isEmpty()) token=json.opt("token");
        return token instanceof String ? ((String)token).trim() : "";
    }

    private Response executeOnce(Session state, String method, String path, String contentType, String body, boolean followRedirects) throws Exception {
        String baseUrl=state.baseUrl;
        String bearerToken=state.token;
        CookieManager cookies=state.cookies;
        if (baseUrl.isEmpty()) throw new IllegalStateException("服务器地址为空");
        String target = path.startsWith("http") ? path : baseUrl + (path.startsWith("/") ? path : "/" + path);
        String currentMethod = method;
        String currentBody = body;
        String currentContentType = contentType;

        // Handle redirects ourselves so the session cookie returned by POST /login is
        // persisted before the browser-style GET redirect is followed.
        for (int redirect = 0; redirect <= 5; redirect++) {
            URL url = new URL(target);
            URL origin = new URL(baseUrl);
            // A redirect must never send the NAStool cookie, API token or login body
            // to another module, host, port or a downgraded HTTP destination.
            if (!origin.getProtocol().equalsIgnoreCase(url.getProtocol())
                    || !origin.getHost().equalsIgnoreCase(url.getHost())
                    || effectivePort(origin) != effectivePort(url)) {
                throw new IllegalStateException("已阻止跨服务器或不安全的登录重定向");
            }
            URI uri = url.toURI();
            if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Search cancelled");
            HttpURLConnection connection = openConnection(url);
            connections.put(Thread.currentThread(),connection);
            try {
            if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Search cancelled");
            connection.setRequestMethod(currentMethod);
            connection.setConnectTimeout(10_000);
            // PT multi-site searches can legitimately take longer than ordinary calls.
            connection.setReadTimeout("/api/v1/search/keyword".equals(url.getPath()) ? 240_000 : 60_000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json, text/plain, */*");
            connection.setRequestProperty("User-Agent", "NasDownload NAStool Android");
            connection.setRequestProperty("X-Requested-With", "XMLHttpRequest");
            // NAStool 3.x stores and validates the raw token from /api/v1/user/login.
            // Its ClientResource does not strip a "Bearer" prefix.
            // /api/v1 ClientResource endpoints require the raw API token. The classic
            // /do action bridge on this server was verified to use the Cookie Session
            // without an Authorization header; attaching the token there breaks some
            // customized NAStool middleware.
            if (!bearerToken.isEmpty() && url.getPath().startsWith("/api/v1/")) {
                connection.setRequestProperty("Authorization", bearerToken);
            }
            Map<String, List<String>> cookieHeaders = cookies.get(
                    uri, java.util.Collections.<String, List<String>>emptyMap());
            if (cookieHeaders != null) {
                List<String> values = cookieHeaders.get("Cookie");
                if (values != null && !values.isEmpty()) connection.setRequestProperty("Cookie", values.get(0));
            }
            if (currentBody != null) {
                byte[] bytes = currentBody.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", currentContentType);
                connection.setFixedLengthStreamingMode(bytes.length);
                OutputStream output = connection.getOutputStream();
                output.write(bytes);
                output.flush();
                output.close();
            }
            int status = connection.getResponseCode();
            try { cookies.put(uri, connection.getHeaderFields()); } catch (Exception ignored) {}

            String location = connection.getHeaderField("Location");
            boolean isRedirect = status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
            if (followRedirects && isRedirect && location != null && redirect < 5) {
                InputStream redirectStream = connection.getErrorStream();
                if (redirectStream == null) {
                    try { redirectStream = connection.getInputStream(); } catch (Exception ignored) {}
                }
                if (redirectStream != null) try { redirectStream.close(); } catch (Exception ignored) {}
                target = new URL(url, location).toString();
                if (status == 303 || ((status == 301 || status == 302) && "POST".equals(currentMethod))) {
                    currentMethod = "GET";
                    currentBody = null;
                    currentContentType = null;
                }
                connection.disconnect();
                continue;
            }

            InputStream input = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            StringBuilder result = new StringBuilder();
            if (input != null) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    if (result.length() < 2_000_000) result.append(line).append('\n');
                }
                reader.close();
            }
            String type = connection.getContentType();
            connection.disconnect();
            return new Response(status, result.toString().trim(), type, target);
            } finally {connections.remove(Thread.currentThread(),connection);connection.disconnect();}
        }
        throw new IllegalStateException("服务器重定向次数过多");
    }

    private static int effectivePort(URL url) {
        return url.getPort() < 0 ? url.getDefaultPort() : url.getPort();
    }

    HttpURLConnection openConnection(URL url) throws Exception {
        return (HttpURLConnection) url.openConnection();
    }
}
