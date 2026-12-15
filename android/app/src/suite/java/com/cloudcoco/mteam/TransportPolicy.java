package com.cloudcoco.mteam;

import java.net.URI;

/** Pure-Java policy shared by the application and host-side behavioral checks. */
final class TransportPolicy {
  static boolean richImageAddress(java.net.InetAddress address) {
    if(address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isSiteLocalAddress()
        || address.isLinkLocalAddress() || address.isMulticastAddress()) return false;
    byte[] b = address.getAddress();
    int first = b[0] & 255;
    if(b.length == 16) return (first & 254) != 252;
    int second = b[1] & 255;
    return first != 0 && first < 224 && !(first == 100 && second >= 64 && second <= 127)
        && !(first == 198 && (second == 18 || second == 19))
        && !(first == 192 && second == 0);
  }

  static boolean richImageUrl(String nasOrigin, String raw) {
    try {
      URI u = new URI(raw);
      String host = u.getHost();
      return "https".equalsIgnoreCase(u.getScheme()) && host != null && u.getRawUserInfo() == null
          && !sameOrigin(nasOrigin, raw) && !host.equalsIgnoreCase("local-content.invalid")
          && !host.equalsIgnoreCase("localhost") && !host.endsWith(".local")
          && !host.endsWith(".ts.net") && !host.contains(":") && !host.matches("[0-9.]+")
          && (u.getPort() == -1 || u.getPort() == 443);
    } catch (Exception e) { return false; }
  }

  static boolean richImageMime(String mime) {
    return mime.equals("image/jpeg") || mime.equals("image/png") || mime.equals("image/gif")
        || mime.equals("image/webp") || mime.equals("image/avif") || mime.equals("image/bmp");
  }

  static boolean validOrigin(String raw) {
    try {
      URI u = new URI(raw.trim());
      return "https".equalsIgnoreCase(u.getScheme())
          && u.getHost() != null
          && u.getRawUserInfo() == null
          && (u.getRawPath().isEmpty() || u.getRawPath().equals("/"))
          && u.getRawQuery() == null
          && u.getRawFragment() == null
          && (u.getPort() == -1 || (u.getPort() > 0 && u.getPort() <= 65535));
    } catch (Exception e) {
      return false;
    }
  }

  static boolean sameOrigin(String base, String target) {
    try {
      URI a = new URI(base), b = new URI(target);
      return "https".equalsIgnoreCase(b.getScheme())
          && a.getHost().equalsIgnoreCase(b.getHost())
          && port(a) == port(b)
          && b.getRawUserInfo() == null;
    } catch (Exception e) {
      return false;
    }
  }

  private static int port(URI u) {
    return u.getPort() == -1 ? 443 : u.getPort();
  }

  static boolean siteOrigin(String raw) {
    return sameOrigin("https://kp.m-team.cc", raw);
  }

  static boolean sitePageOrigin(String raw) {
    try {
      URI u = new URI(raw);
      String path = u.getPath() == null ? "" : u.getPath().toLowerCase(java.util.Locale.ROOT);
      return (siteOrigin(raw) || sameOrigin("https://wiki.m-team.cc", raw) || sameOrigin("https://ticket.m-team.io", raw))
          && !path.contains("download") && !path.contains("dlv2") && !path.endsWith(".torrent") && !path.startsWith("/api/");
    } catch (Exception e) { return false; }
  }

  static boolean publicExternalLink(String raw) {
    try {
      URI u = new URI(raw);
      String host = u.getHost();
      String path = u.getPath() == null ? "" : u.getPath().toLowerCase(java.util.Locale.ROOT);
      return "https".equalsIgnoreCase(u.getScheme())
          && host != null
          && u.getRawUserInfo() == null
          && u.getRawQuery() == null
          && u.getRawFragment() == null
          && !host.equalsIgnoreCase("api.m-team.cc")
          && !host.endsWith(".halomt.com")
          && !path.contains("download")
          && !path.contains("dlv2")
          && !path.endsWith(".torrent");
    } catch (Exception e) {
      return false;
    }
  }
}
