package com.cloudcoco.nasssh;

import com.jcraft.jsch.SocketFactory;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import javax.net.ssl.*;

/** SSH carried inside verified TLS, for a TLS-terminated TCP Funnel endpoint. */
public final class TlsSocketFactory implements SocketFactory {
  public Socket createSocket(String host, int port) throws IOException {
    Socket raw = new Socket();
    try {
      raw.connect(new InetSocketAddress(host, port), 15000);
      SSLSocket tls =
          (SSLSocket)
              ((SSLSocketFactory) SSLSocketFactory.getDefault())
                  .createSocket(raw, host, port, true);
      SSLParameters params = tls.getSSLParameters();
      params.setEndpointIdentificationAlgorithm("HTTPS");
      params.setServerNames(java.util.Collections.singletonList(new SNIHostName(host)));
      tls.setSSLParameters(params);
      tls.setSoTimeout(15000);
      tls.startHandshake();
      return tls;
    } catch (IOException | RuntimeException e) {
      raw.close();
      throw e;
    }
  }

  public InputStream getInputStream(Socket s) throws IOException {
    return s.getInputStream();
  }

  public OutputStream getOutputStream(Socket s) throws IOException {
    return s.getOutputStream();
  }
}
