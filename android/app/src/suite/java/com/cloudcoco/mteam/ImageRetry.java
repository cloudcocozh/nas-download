package com.cloudcoco.mteam;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.ProtocolException;
import javax.net.ssl.SSLException;

/** Bounded retries for read-only artwork. Task submissions never use this policy. */
public final class ImageRetry {
  private ImageRetry() {}
  public static final class HttpFailure extends IOException {
    public final int status;
    public HttpFailure(int status){super("图床返回 "+status);this.status=status;}
  }
  public static final class Unavailable extends IOException {
    public Unavailable(String message){super(message);}
  }
  public static long delay(Throwable failure,int attempt) {
    if(attempt<1||attempt>3)return -1;
    int status=0;
    if(failure instanceof HttpFailure)status=((HttpFailure)failure).status;
    else if(failure instanceof ApiClient.Failure)status=((ApiClient.Failure)failure).status;
    if(status!=0){if(status==429)return 60000;if(status!=408&&status!=425&&status<500)return -1;}
    else if(!(failure instanceof IOException)||failure instanceof Unavailable||failure instanceof SSLException||failure instanceof MalformedURLException||failure instanceof ProtocolException)return -1;
    return new long[]{2000,5000,15000}[attempt-1];
  }
  public static final class State {
    public int attempts;
    public long due;
    public boolean ready(long now){return due!=Long.MAX_VALUE&&now>=due;}
    public void start(){attempts++;due=Long.MAX_VALUE;}
    public boolean fail(Throwable failure,long now){long delay=ImageRetry.delay(failure,attempts);due=delay<0?Long.MAX_VALUE:now+delay;return delay>=0;}
    public void reset(){attempts=0;due=0;}
    public void cancel(){attempts=Math.max(0,attempts-1);due=0;}
    public void copyFrom(State other){attempts=other.attempts;due=other.due;}
  }
}
