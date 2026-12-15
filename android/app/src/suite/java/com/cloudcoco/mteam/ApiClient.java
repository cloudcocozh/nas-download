package com.cloudcoco.mteam;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import org.json.*;

final class ApiClient {
  static final String DEFAULT_ORIGIN = "https://unconfigured.invalid";
  // Only sockets are shared. Cancellation, cookies and CSRF stay with their owner.
  private static final OkHttpClient BASE =
      new OkHttpClient.Builder()
          .followRedirects(false)
          .followSslRedirects(false)
          .retryOnConnectionFailure(false)
          .connectTimeout(20, TimeUnit.SECONDS)
          .readTimeout(50, TimeUnit.SECONDS)
          .callTimeout(65, TimeUnit.SECONDS)
          .build();
  final OkHttpClient transport;

  private OkHttpClient policy(String path, boolean write) {
    OkHttpClient.Builder client = transport.newBuilder();
    if (!write) {
      // Allow OkHttp to discard stale pooled connections for GETs only.
      client.retryOnConnectionFailure(true);
      int deadline = path.startsWith("/pt/") && path.contains("/poster/") ? 18
          : path.startsWith("/pt/") && path.endsWith("/status") ? 12
          : path.startsWith("/download-status/") || path.startsWith("/pt/download-batches/")
            || path.equals("/overview") || path.endsWith("/bootstrap") ? 15 : 65;
      client.connectTimeout(10, TimeUnit.SECONDS).callTimeout(deadline, TimeUnit.SECONDS);
    }
    if (path.startsWith("/mteam-control"))
      client.connectTimeout(8,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS)
          .callTimeout(ControlFeedback.timeoutSeconds(write),TimeUnit.SECONDS);
    return client.build();
  }

  private static RequestBody singleUse(String json) {
    final byte[] bytes=json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    return new RequestBody() {
      @Override public MediaType contentType(){return MediaType.get("application/json; charset=utf-8");}
      @Override public long contentLength(){return bytes.length;}
      @Override public boolean isOneShot(){return true;}
      @Override public void writeTo(okio.BufferedSink out)throws IOException{out.write(bytes);}
    };
  }
  final SessionStore store;
  final HttpUrl origin;
  private final Map<String, Cookie> cookies = new LinkedHashMap<>();
  private String storedSession="";
  volatile String csrf = "";

  static final class Failure extends Exception {
    final int status;
    final boolean uncertain;
    final String code, component;

    Failure(int status, String message) {
      this(status, message, false);
    }

    Failure(int status, String message, boolean uncertain) {
      this(status,message,uncertain,"","");
    }
    Failure(int status,String message,boolean uncertain,String code,String component) {
      super(message);
      this.status = status;
      this.uncertain = uncertain;
      this.code=code; this.component=component;
    }
  }

  static HttpUrl validateOrigin(String raw) {
    HttpUrl u = HttpUrl.parse(raw.trim());
    if (!TransportPolicy.validOrigin(raw)
        || u == null
        || !u.isHttps()
        || !u.username().isEmpty()
        || !u.password().isEmpty()
        || !u.encodedPath().equals("/")
        || u.query() != null
        || u.fragment() != null)
      throw new IllegalArgumentException("请输入 HTTPS 服务器地址，不包含路径、账号或查询参数");
    return u;
  }

  ApiClient(SessionStore store, String base) {
    this.store = store;
    origin = validateOrigin(base);
    transport=NasRoute.client(BASE,origin);
    restore();
  }

  synchronized void restore() {
    try {
      storedSession=store.load();JSONObject data = new JSONObject(storedSession);
      if (!data.optString("origin").equals(origin.toString())) return;
      JSONArray list = data.optJSONArray("cookies");
      if (list != null)
        for (int i = 0; i < list.length(); i++) {
          Cookie c = Cookie.parse(origin, list.getString(i));
          if (c != null && c.matches(origin) && c.expiresAt() > System.currentTimeMillis())
            cookies.put(c.name(), c);
        }
    } catch (Exception ignored) {
    }
  }

  synchronized String scope(){
    return cookies.isEmpty()||storedSession.isEmpty()?"":origin.toString()+"|"+storedSession;
  }

  synchronized void clear() {
    cookies.clear();
    csrf = "";
    if(store.clearIfCurrent(storedSession))storedSession="";
  }

  private synchronized String cookieHeader(HttpUrl url) {
    StringBuilder b = new StringBuilder();
    for (Cookie c : cookies.values())
      if (c.expiresAt() > System.currentTimeMillis() && c.matches(url)) {
        if (b.length() > 0) b.append("; ");
        b.append(c.name()).append('=').append(c.value());
      }
    return b.toString();
  }

  private synchronized void receive(Response response) throws Exception {
    // When /downloads has already expired the session, a late /overview Set-Cookie
    // must not recreate it. Only an explicit login can start an empty session.
    boolean login=response.request().url().encodedPath().endsWith("/login");
    if(storedSession.isEmpty()&&!login)return;
    List<Cookie> incoming = Cookie.parseAll(response.request().url(), response.headers());
    if (incoming.isEmpty()) return;
    for (Cookie c : incoming) {
      if (c.expiresAt() <= System.currentTimeMillis()) cookies.remove(c.name());
      else cookies.put(c.name(), c);
    }
    JSONArray list = new JSONArray();
    for (Cookie c : cookies.values()) list.put(c.toString());
    String next=new JSONObject().put("origin", origin.toString()).put("cookies", list).toString();
    if(store.saveIfCurrent(storedSession,next,login))storedSession=next;
  }

  String browserSessionCookie() throws Exception {
    HttpUrl target=origin.resolve("/mteam-browser/session");
    String saved=cookieHeader(origin.resolve("/mteam-mobile/v1/browse"));
    if(saved.isEmpty())return null;
    Request request=new Request.Builder().url(target).header("Cookie",saved)
      .header("Origin",origin.toString().replaceAll("/$",""))
      .post(singleUse("{}")).build();
    try(Response r=transport.newBuilder().callTimeout(12,TimeUnit.SECONDS).build().newCall(request).execute()){
      if(r.code()==401)return null;
      if(!r.isSuccessful())throw new IOException("网页登录暂不可用");
      for(Cookie c:Cookie.parseAll(target,r.headers()))
        if(c.name().equals("cc_nas_browser")&&c.secure()&&c.httpOnly()&&c.hostOnly()&&c.path().equals("/mteam-browser/")&&c.matches(target))return c.toString()+"; SameSite=Strict";
      throw new IOException("网页登录会话未建立");
    }
  }

  JSONObject call(String path, JSONObject body) throws Exception {return call(path,body,null);}
  JSONObject call(String path, JSONObject body,java.util.function.Consumer<Call> ready) throws Exception {
    if (!path.startsWith("/") || path.startsWith("//"))
      throw new IllegalArgumentException("无效接口路径");
    HttpUrl url = origin.resolve("/mteam-mobile/v1" + path);
    if (url == null || !TransportPolicy.sameOrigin(origin.toString(), url.toString()))
      throw new IOException("已阻止跨域请求");
    Request.Builder b = new Request.Builder().url(url).header("Accept", "application/json");
    String cookie = cookieHeader(url);
    if (!cookie.isEmpty()) b.header("Cookie", cookie);
    if (body != null) {
      if (!path.equals("/login")) {
        if (csrf.isEmpty()) throw new Failure(403, "会话尚未就绪，请刷新后再试");
        b.header("X-MTeam-Mobile-CSRF", csrf);
      }
      b.post(singleUse(body.toString()));
    }
    OkHttpClient client = policy(path, body!=null);
    Call call=client.newCall(b.build());if(ready!=null)ready.accept(call);
    try (Response r = call.execute()) {
      if (r.code() == 401) {
        clear();
        throw new Failure(401, path.equals("/login") ? "账号或密码不正确，请检查后重试" : "登录已过期，请重新登录");
      }
      if (r.isRedirect()) throw new Failure(r.code(), "服务器返回跳转，请检查地址；为保护账号已阻止跳转");
      String raw = r.body() == null ? "" : r.body().string();
      JSONObject data;
      try {
        data = new JSONObject(raw);
      } catch (JSONException e) {
        throw new Failure(r.code(), "服务器未返回有效数据（HTTP " + r.code() + "）");
      }
      if (!r.isSuccessful() || !data.optBoolean("ok"))
        throw new Failure(
            r.code(),
            "uncertain".equals(data.optString("status")) ? data.optString("error", "操作结果待确认，请查看原请求回执") : ConnectionIssue.http(r.code(),data.optString("error_code"),data.optString("component"),data.optString("error", "请求失败")),
            "uncertain".equals(data.optString("status")),data.optString("error_code"),data.optString("component"));
      receive(r);
      return data;
    }
  }

  JSONObject downloadWithConfirmation(JSONObject body) throws Exception {
    String rid = body.getString("request_id");
    if (!UUID.fromString(rid).toString().equals(rid)) throw new IllegalArgumentException("无效请求编号");
    try { return call("/download", body); }
    catch (Failure e) { if (!e.uncertain && e.status >= 300 && e.status < 500) throw e; }
    catch (IOException e) { /* A lost response does not authorize another POST. */ }
    for (long delay : new long[] {300, 700, 1500}) {
      Thread.sleep(delay);
      try {
        JSONObject result = call("/download-status/" + rid, null);
        String status = result.optString("status");
        if (status.equals("added") || status.equals("exists")) return result;
      } catch (Failure e) {
        if (e.status == 401 || e.status == 403)
          throw new Failure(e.status, e.getMessage(), true, e.code, e.component);
      } catch (IOException e) { /* Read failures leave the original receipt intact. */ }
    }
    throw new Failure(409, "暂未确认下载结果，请查看下载列表；不会重复添加任务。", true);
  }
}
