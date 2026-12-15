package com.cloudcoco.mteam;

import java.io.*;
import java.util.Locale;
import okhttp3.*;

/** Shared, credential-free image transport for inline content and the full-screen viewer. */
final class SecureImageLoader {
  static final class ImageData {
    final String mime;
    final byte[] bytes;
    final long expiresAt;
    ImageData(String mime, byte[] bytes) { this(mime, bytes, 0); }
    ImageData(String mime, byte[] bytes, long expiresAt) { this.mime = mime; this.bytes = bytes; this.expiresAt = expiresAt; }
  }

  static ImageData load(OkHttpClient client, String nasOrigin, String raw, ImageDiskCache cache) throws IOException {
    return cache.load(nasOrigin, raw, () -> load(client, nasOrigin, raw));
  }

  static ImageData load(OkHttpClient client, String nasOrigin, String raw) throws IOException {
    HttpUrl current = HttpUrl.parse(raw);
    for (int i = 0; i < 4; i++) {
      if (Thread.currentThread().isInterrupted()) throw new ImageRetry.Unavailable("图片加载已取消");
      if (current == null || !TransportPolicy.richImageUrl(nasOrigin, current.toString()))
        throw new ImageRetry.Unavailable("图片地址不受支持");
      // Recreate each request: never copy headers or credentials from the prior origin.
      try (Response response = client.newCall(ImageRequests.create(nasOrigin, current.toString())).execute()) {
        if (response.isRedirect()) {
          String location = response.header("Location");
          current = location == null ? null : current.resolve(location);
          continue;
        }
        String mime = response.header("Content-Type", "").split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!response.isSuccessful()) throw new ImageRetry.HttpFailure(response.code());
        if (response.body() == null || !TransportPolicy.richImageMime(mime)) throw new ImageRetry.Unavailable("图床未返回图片");
        if (response.body().contentLength() > 8_000_000) throw new ImageRetry.Unavailable("图片超过大小限制");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = response.body().byteStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
          if (Thread.currentThread().isInterrupted()) throw new ImageRetry.Unavailable("图片加载已取消");
          if (out.size() + n > 8_000_000) throw new ImageRetry.Unavailable("图片超过大小限制");
          out.write(buffer, 0, n);
        }
        // Keep static image bytes for at most a day, respecting explicit no-cache/no-store.
        CacheControl policy = response.cacheControl();
        long seconds = policy.maxAgeSeconds() < 0 ? 86400 : Math.min(86400, policy.maxAgeSeconds());
        try { seconds = Math.max(0, seconds - Long.parseLong(response.header("Age", "0"))); } catch (NumberFormatException ignored) { }
        long expiry = policy.noStore() || policy.noCache() || seconds == 0 ? 0 : System.currentTimeMillis() + seconds * 1000;
        return new ImageData(mime, out.toByteArray(), expiry);
      }
    }
    throw new ImageRetry.Unavailable("图片跳转过多");
  }
}
