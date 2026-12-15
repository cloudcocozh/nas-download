package com.cloudcoco.nasssh;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.net.wifi.WifiManager;
import com.jcraft.jsch.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.*;
import org.json.JSONObject;

/** User-started SSH session, independent of Activity lifetime. No automatic re-login. */
public final class SshService extends Service {
  public interface Listener extends SessionState.View { boolean trust(String message, int token); }
  public final class LocalBinder extends Binder { public SshService service(){return SshService.this;} }
  private final LocalBinder binder=new LocalBinder();
  private final SessionState state=new SessionState();
  private final Handler main=new Handler(Looper.getMainLooper());
  private final ExecutorService writer=Executors.newSingleThreadExecutor();
  private volatile Listener listener;
  private volatile Connection connection;
  private volatile int token;
  private int cols=80,rows=24;
  private String name="",user="",host="";
  private PowerManager.WakeLock wakeLock;
  private WifiManager.WifiLock wifiLock;
  private static final String CHANNEL="ssh-session",DISCONNECT="com.cloudcoco.nasssh.DISCONNECT";
  private boolean foreground,attempted;
  public boolean attempted(){return attempted;}
  public void clearHistory(){state.clearHistory();}

  @Override public void onCreate(){
    super.onCreate();
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"SSH 连接",NotificationManager.IMPORTANCE_LOW));
    wakeLock=((PowerManager)getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"NasDownload:SSH");wakeLock.setReferenceCounted(false);
    WifiManager wifi=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
    if(wifi!=null){wifiLock=wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF,"NasDownload:SSH");wifiLock.setReferenceCounted(false);}
  }
  @Override public IBinder onBind(Intent intent){return binder;}
  @Override public int onStartCommand(Intent intent,int flags,int id){
    if(intent!=null&&DISCONNECT.equals(intent.getAction())){disconnect();return START_NOT_STICKY;}
    promote();
    // A queued start can arrive after a very fast failure/cancel. Do not leave an idle notification.
    if(!state.active())releaseForeground();
    return START_NOT_STICKY;
  }
  public void attach(Listener view){listener=view;state.attach(view);}
  public void detach(Listener view){state.detach(view);if(listener==view)listener=null;}
  public boolean active(){return state.active();}
  public boolean current(int generation){return state.current(generation);}
  public String name(){return name;}public String user(){return user;}public String host(){return host;}
  public void connect(JSONObject source,int width,int height)throws Exception {
    final JSONObject p=new JSONObject(source.toString());
    attempted=true;
    final Connection next=new Connection();
    int nextToken=state.begin(next);token=nextToken;connection=next;
    cols=width;rows=height;name=p.optString("name");user=p.optString("user");host=p.optString("host");
    try {
      // Called only while the terminal Activity is visible/unlocked.
      startForegroundService(new Intent(this,SshService.class));promote();
      if(!wakeLock.isHeld())wakeLock.acquire();
      if(wifiLock!=null&&!wifiLock.isHeld())wifiLock.acquire();
      new Thread(()->runSession(next,nextToken,p),"ssh-session").start();
    } catch(Exception e){state.finish(nextToken,"连接失败 · "+friendly(e));releaseForeground();throw e;}
  }
  private void promote(){
    Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    PendingIntent content=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,SshService.class).setAction(DISCONNECT),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload_done)
      .setContentTitle("Nas Download · SSH 保持连接").setContentText("切换应用可继续会话；点此返回终端")
      .setContentIntent(content).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
      .addAction(new Notification.Action.Builder(null,"断开连接",stop).build()).build();
    if(Build.VERSION.SDK_INT>=34)startForeground(43,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);else startForeground(43,n);
    foreground=true;
  }
  private void releaseForeground(){
    if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();
    if(wifiLock!=null&&wifiLock.isHeld())wifiLock.release();
    if(foreground){stopForeground(STOP_FOREGROUND_REMOVE);foreground=false;}stopSelf();
  }
  public void disconnect(){state.disconnect();connection=null;releaseForeground();}
  private void runSession(Connection owner,int generation,JSONObject p){
    String ended="连接已结束 · 点击连接重连";
    try {

      if(!state.current(generation))return;
      JSch j=new JSch();File known=new File(getFilesDir(),"known_hosts");if(known.exists())j.setKnownHosts(known.getAbsolutePath());
      String key=p.optString("auth",p.optString("privateKey").isEmpty()?"password":"key").equals("password")?"":p.optString("privateKey");
      if(!key.isEmpty())j.addIdentity("phone-key",key.getBytes(StandardCharsets.UTF_8),null,p.optString("passphrase").getBytes(StandardCharsets.UTF_8));
      Session s=j.getSession(p.optString("user"),p.optString("host"),p.optInt("port",22));if(!owner.session(s))return;
      if(p.optBoolean("tls"))s.setSocketFactory(p.optString("wsPath").isEmpty()?new TlsSocketFactory():new WebSocketTunnel(p.optString("wsPath")));
      s.setConfig("StrictHostKeyChecking","ask");s.setConfig("PreferredAuthentications",key.isEmpty()?"password,keyboard-interactive":"publickey");s.setPassword(p.optString("password"));
      s.setUserInfo(new UserInfo(){
        public String getPassphrase(){return p.optString("passphrase");}public String getPassword(){return p.optString("password");}
        public boolean promptPassword(String m){return false;}public boolean promptPassphrase(String m){return false;}
        public void showMessage(String m){state.status(generation,m);}
        public boolean promptYesNo(String m){Listener view=listener;return !m.toLowerCase(Locale.ROOT).contains("changed")&&view!=null&&view.trust(m,generation)&&state.current(generation);}
      });
      s.setTimeout(15000);s.setServerAliveInterval(15000);s.setServerAliveCountMax(3);s.connect(15000);
      if(!state.current(generation))return;
      synchronized(SshService.this){
        if(!state.current(generation))return;
        try(FileOutputStream f=new FileOutputStream(known)){for(HostKey k:j.getHostKeyRepository().getHostKey())f.write((k.getHost()+" "+k.getType()+" "+k.getKey()+"\n").getBytes(StandardCharsets.UTF_8));}
      }
      ChannelShell c=(ChannelShell)s.openChannel("shell");if(!owner.channel(c))return;
      c.setPtyType("xterm-256color",cols,rows,0,0);InputStream out=c.getInputStream();owner.input=c.getOutputStream();c.connect(15000);
      if(!state.current(generation))return;
      state.status(generation,"● 已连接 · "+p.optString("user")+"@"+p.optString("host"));
      state.output(generation,"\r\n\u001b[36m—— 新 SSH 会话 ——\u001b[0m\r\n");
      InputStreamReader reader=new InputStreamReader(out,StandardCharsets.UTF_8);char[] buffer=new char[4096];int n;
      while(state.current(generation)&&(n=reader.read(buffer))!=-1)state.output(generation,new String(buffer,0,n));
    }catch(Exception e){ended="连接失败 / 已断线 · "+friendly(e);}
    finally {
      owner.close();final String message=ended;
      main.post(()->{if(state.current(generation)){state.finish(generation,message);connection=null;releaseForeground();}});
    }
  }
  public void send(String text){
    Connection owner=connection;int generation=token;
    final OutputStream dest=owner==null?null:owner.input;
    if(dest==null){state.status(generation,"正在连接，请稍候");return;}
    writer.execute(()->{if(!state.current(generation))return;try{dest.write(text.getBytes(StandardCharsets.UTF_8));dest.flush();}catch(IOException e){owner.close();}});
  }
  public void resize(int width,int height){cols=width;rows=height;Connection owner=connection;int generation=token;if(owner!=null&&owner.channel!=null)writer.execute(()->{if(state.current(generation))owner.channel.setPtySize(width,height,0,0);});}
  private static String friendly(Exception e){String m=e.getMessage();if(m==null)return e.getClass().getSimpleName();if(m.contains("Auth fail"))return "认证失败，请检查用户名、密码或私钥";if(m.toLowerCase(Locale.ROOT).contains("hostkey"))return "主机指纹未通过校验，请核对 NAS 身份";return m;}
  @Override public void onDestroy(){state.disconnect();listener=null;writer.shutdownNow();releaseForeground();super.onDestroy();}
  private static final class Connection implements SessionState.Resource {
    volatile Session session;volatile ChannelShell channel;volatile OutputStream input;private boolean closed;
    synchronized boolean session(Session s){if(closed){s.disconnect();return false;}session=s;return true;}
    synchronized boolean channel(ChannelShell c){if(closed){c.disconnect();return false;}channel=c;return true;}
    public synchronized void close(){if(closed)return;closed=true;input=null;Session s=session;ChannelShell c=channel;new Thread(()->{if(c!=null)c.disconnect();if(s!=null)s.disconnect();},"ssh-close").start();}
  }
}
