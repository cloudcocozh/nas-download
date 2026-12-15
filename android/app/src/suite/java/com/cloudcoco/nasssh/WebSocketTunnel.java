package com.cloudcoco.nasssh;

import com.jcraft.jsch.SocketFactory;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import okhttp3.*;
import okio.ByteString;

/** Verified WSS transport; SSH encryption/authentication remains end-to-end. */
public final class WebSocketTunnel implements SocketFactory {
  private static final OkHttpClient CLIENT=new OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).readTimeout(0,TimeUnit.SECONDS).pingInterval(20,TimeUnit.SECONDS).build();
  private final String path;
  public WebSocketTunnel(String path){this.path=path;}
  public Socket createSocket(String host,int port)throws IOException {
    Tunnel s=new Tunnel();CountDownLatch ready=new CountDownLatch(1);
    HttpUrl url=new HttpUrl.Builder().scheme("https").host(host).port(port).encodedPath(path).build();
    s.ws=CLIENT.newWebSocket(new Request.Builder().url(url).build(),new WebSocketListener(){
      public void onOpen(WebSocket w,Response r){ready.countDown();}
      public void onMessage(WebSocket w,ByteString bytes){if(!s.queue.offer(bytes.toByteArray())){s.error=new IOException("终端缓冲已满");s.closed=true;w.cancel();}}
      public void onFailure(WebSocket w,Throwable t,Response r){s.error=new IOException("加密入口连接失败",t);s.closed=true;ready.countDown();s.queue.offer(new byte[0]);}
      public void onClosing(WebSocket w,int code,String reason){s.closed=true;s.queue.offer(new byte[0]);w.close(code,reason);}
      public void onClosed(WebSocket w,int code,String reason){s.closed=true;s.queue.offer(new byte[0]);}
    });
    try{if(!ready.await(20,TimeUnit.SECONDS)){s.close();throw new SocketTimeoutException("连接超时");}}
    catch(InterruptedException e){s.close();Thread.currentThread().interrupt();throw new IOException(e);}
    if(s.error!=null){s.close();throw s.error;}return s;
  }
  public InputStream getInputStream(Socket s)throws IOException{return s.getInputStream();}
  public OutputStream getOutputStream(Socket s)throws IOException{return s.getOutputStream();}
  private static final class Tunnel extends Socket {
    final BlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(256);volatile WebSocket ws;volatile boolean closed;volatile IOException error;volatile int timeout;
    private final InputStream incoming=new InputStream(){byte[] current=new byte[0];int pos;
      public int read()throws IOException{byte[] b=new byte[1];return read(b,0,1)<0?-1:b[0]&255;}
      public int read(byte[] b,int off,int len)throws IOException{
        if(len==0)return 0;
        while(pos==current.length){
          if(closed&&queue.isEmpty()){if(error!=null)throw error;return -1;}
          try{current=timeout>0?queue.poll(timeout,TimeUnit.MILLISECONDS):queue.poll(1,TimeUnit.SECONDS);}
          catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
          if(current==null){current=new byte[0];pos=0;if(timeout>0)throw new SocketTimeoutException();continue;}pos=0;
        }
        int n=Math.min(len,current.length-pos);System.arraycopy(current,pos,b,off,n);pos+=n;return n;
      }
      public int available(){return current.length-pos;}
    };
    private final OutputStream outgoing=new OutputStream(){
      public void write(int b)throws IOException{write(new byte[]{(byte)b},0,1);}
      public void write(byte[] b,int off,int len)throws IOException{if(closed)throw new IOException("连接已关闭");while(len>0){int n=Math.min(len,16384);if(!ws.send(ByteString.of(b,off,n)))throw new IOException("发送失败");off+=n;len-=n;}}
    };
    public InputStream getInputStream(){return incoming;}public OutputStream getOutputStream(){return outgoing;}
    public void setSoTimeout(int n){timeout=n;}public int getSoTimeout(){return timeout;}
    public void setTcpNoDelay(boolean b){}public boolean isConnected(){return !closed;}public boolean isClosed(){return closed;}
    public synchronized void close(){closed=true;queue.offer(new byte[0]);if(ws!=null)ws.cancel();}
  }
}
