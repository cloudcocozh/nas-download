package com.cloudcoco.mteam;

/** User-facing classifications never infer a NAS outage from a site/downloader failure. */
public final class ConnectionIssue {
  private ConnectionIssue() {}
  public static String message(Throwable error) {
    if(error instanceof ApiClient.Failure)return error.getMessage();
    switch(diagnostic(error)){
      case "TLS_CERT_EXPIRED":return "服务器证书已过期，或手机日期超出证书有效期，请核对日期与服务器证书";
      case "TLS_CERT_NOT_YET_VALID":return "服务器证书尚未生效，请核对手机日期与证书有效期";
      case "TLS_CERT_TRUST":return "服务器证书未通过信任校验，请检查服务器证书链或网络代理";
      case "TLS_PEER_IDENTITY":return "无法验证服务器身份，请核对服务器地址与证书";
      case "TLS_HANDSHAKE":return "与 NAS 的加密连接未能建立，请检查远程连接或 VPN 网络后重试";
      case "TLS_INTERRUPTED":return "与 NAS 的加密连接中断，请检查远程连接或 VPN 网络后重试";
      case "DNS":return "找不到 NAS 地址，请检查网络和服务器地址";
      case "CONNECT":return "暂时连接不到 NAS，请检查网络或远程连接";
      case "TIMEOUT":return "NAS 响应超时，已有内容已保留；可重试读取";
      case "IO_INTERRUPTED":return "与 NAS 的连接中断，已有内容已保留；可重试读取";
      default:return "本次读取未完成，请稍后重试";
    }
  }
  /** Fixed labels only: diagnostic export must never include raw exception text. */
  public static String diagnostic(Throwable error){
    if(error==null)return "";
    if(error instanceof ApiClient.Failure)return "HTTP_"+((ApiClient.Failure)error).status;
    boolean trust=false,identity=false,dns=false,connect=false,timeout=false,handshake=false,tls=false,io=false;
    java.util.Set<Throwable> seen=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable,Boolean>());
    for(Throwable e=error;e!=null&&seen.size()<32&&seen.add(e);e=e.getCause()){
      if(e instanceof java.security.cert.CertificateExpiredException)return "TLS_CERT_EXPIRED";
      if(e instanceof java.security.cert.CertificateNotYetValidException)return "TLS_CERT_NOT_YET_VALID";
      trust|=e instanceof java.security.cert.CertificateException||e instanceof java.security.cert.CertPathValidatorException;
      identity|=e instanceof javax.net.ssl.SSLPeerUnverifiedException;
      dns|=e instanceof java.net.UnknownHostException;
      connect|=e instanceof java.net.ConnectException||e instanceof java.net.NoRouteToHostException;
      timeout|=e instanceof java.net.SocketTimeoutException||e instanceof java.io.InterruptedIOException;
      handshake|=e instanceof javax.net.ssl.SSLHandshakeException;
      tls|=e instanceof javax.net.ssl.SSLException;
      io|=e instanceof java.io.IOException;
    }
    if(trust)return "TLS_CERT_TRUST";
    if(identity)return "TLS_PEER_IDENTITY";
    if(dns)return "DNS";
    if(connect)return "CONNECT";
    if(timeout)return "TIMEOUT";
    if(handshake)return "TLS_HANDSHAKE";
    if(tls)return "TLS_INTERRUPTED";
    return io?"IO_INTERRUPTED":"OTHER";
  }
  public static String http(int status,String code,String component,String safeMessage){
    code=code==null?"":code.toLowerCase(java.util.Locale.ROOT);
    if("task_not_found".equals(code))return "该任务已不存在，请刷新下载列表";
    if(status==401||"session_expired".equals(code)||"auth_required".equals(code))return "登录已过期，请重新登录 NAS";
    if(status==429)return "请求过于频繁，请稍后再试";
    if(status==404)return "请求的内容或接口不存在，请刷新列表或检查后端版本";
    if(status==405)return "后端尚不支持此操作，请检查版本兼容";
    if(status==409&&"downloader_read_failed".equals(code)&&"主下载器剩余空间不足".equals(safeMessage))return safeMessage;
    if("downloader".equals(component)||code.startsWith("downloader_"))return "下载器暂未响应，NAS 连接仍可用；可重试读取或打开对应下载器";
    if("site".equals(component)||code.startsWith("site_"))return "站点暂未正常响应，已有内容已保留；可稍后重试";
    if(status==502||status==504)return "NAS 上游服务暂未响应，请稍后重试";
    if(status>=500)return "NAS 服务暂时无法完成请求，请稍后重试";
    return safeMessage==null||safeMessage.isEmpty()?"请求未完成，请刷新后再试":safeMessage;
  }
}
