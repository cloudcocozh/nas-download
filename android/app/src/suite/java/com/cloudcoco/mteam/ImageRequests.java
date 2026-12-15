package com.cloudcoco.mteam;

import okhttp3.Request;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Dns;

/** Independent image requests never carry NAS credentials. */
final class ImageRequests {
  private static final okhttp3.ConnectionPool POOL = new okhttp3.ConnectionPool();
  static Request create(String nasOrigin, String raw) {
    if (!TransportPolicy.richImageUrl(nasOrigin, raw)) throw new IllegalArgumentException("Invalid image URL");
    HttpUrl url = HttpUrl.get(raw);
    Request.Builder request = new Request.Builder().url(url);
    // The site's image host requires its public page origin; no account or resource ID is sent.
    if (url.host().equals("img.m-team.cc") || url.host().equals("doubanio.com") || url.host().endsWith(".doubanio.com"))
      request.header("Referer", "https://kp.m-team.cc/");
    return request.build();
  }
  static OkHttpClient client() {
    return new OkHttpClient.Builder().connectionPool(POOL).followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .dns(hostname -> {
          java.util.List<java.net.InetAddress> addresses = new java.util.ArrayList<>();
          for (java.net.InetAddress address : Dns.SYSTEM.lookup(hostname))
            if (TransportPolicy.richImageAddress(address)) addresses.add(address);
          if (addresses.isEmpty()) throw new java.net.UnknownHostException("No public image address");
          return addresses;
        }).build();
  }
}
