package com.cloudcoco.mteam;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;
import org.json.*;
import java.util.*;

/** Opt-in observation only: no download or task mutation API can be called here. */
public final class SuiteNotifications {
  static final int JOB_ID=25001;
  static final String PREFS="suite_notifications",CHANNEL="nas_task_updates";
  private static final java.util.concurrent.ExecutorService OBSERVATIONS=java.util.concurrent.Executors.newSingleThreadExecutor();
  private SuiteNotifications(){}
  static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,0);}
  public static boolean enabled(Context c,String id){return NotificationRules.validId(id)&&prefs(c).getBoolean("enabled_"+id,false);}
  public static boolean anyEnabled(Context c){return enabled(c,"1")||enabled(c,"2")||enabled(c,"3")||enabled(c,"4");}
  public static synchronized void resetObservations(Context c){
    SharedPreferences.Editor e=prefs(c).edit();long now=System.currentTimeMillis();
    for(String id:new String[]{"1","2","3","4"}){e.remove("pending_"+id).remove("ready_"+id).remove("low_"+id).remove("failed_"+id).remove("first_failure_"+id).remove("error_notice_"+id).remove("completed_notices_"+id).putLong("observed_"+id,now);}
    e.commit();
  }
  public static boolean allowed(Context c){return ((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).areNotificationsEnabled();}
  public static String name(String id){return "1".equals(id)?"主下载器":"2".equals(id)?"HDFans 刷流":"4".equals(id)?"OurBits 刷流":"馒头刷流";}
  public static synchronized void setEnabled(Context c,String id,boolean value){
    if(!NotificationRules.validId(id))return;
    prefs(c).edit().putBoolean("enabled_"+id,value).remove("pending_"+id).remove("ready_"+id).remove("failed_"+id).remove("first_failure_"+id).remove("low_"+id).remove("error_notice_"+id).putLong("observed_"+id,System.currentTimeMillis()).commit();
    if(!value){NotificationManager n=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);for(int kind=0;kind<3;kind++)n.cancel(2500+Integer.parseInt(id)*10+kind);}
    schedule(c);
  }
  static void schedule(Context c){
    JobScheduler jobs=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    if(!anyEnabled(c)){jobs.cancel(JOB_ID);return;}
    JobInfo current=jobs.getPendingJob(JOB_ID);if(current!=null)return;
    JobInfo job=new JobInfo.Builder(JOB_ID,new ComponentName(c,NotificationJobService.class))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
        .setPeriodic(15*60*1000L,5*60*1000L).build();
    jobs.schedule(job);
  }
  public static synchronized void observe(Context context,String id,JSONArray rows,JSONObject summary){
    observe(context,id,rows,summary,System.currentTimeMillis());
  }
  public static synchronized void observe(Context context,String id,JSONArray rows,JSONObject summary,long requestStartedAt){
    if(android.os.Looper.myLooper()==android.os.Looper.getMainLooper()){Context app=context.getApplicationContext();OBSERVATIONS.execute(()->observe(app,id,rows,summary,requestStartedAt));return;}
    Context c=context.getApplicationContext();if(!enabled(c,id)||rows==null)return;
    SharedPreferences p=prefs(c);if(requestStartedAt<=p.getLong("observed_"+id,0))return;
    Set<String> prior=new HashSet<>(p.getStringSet("pending_"+id,Collections.emptySet()));
    List<JSONObject> done=p.getBoolean("ready_"+id,false)?NotificationRules.completed(prior,rows):Collections.emptyList();
    JSONObject recent;try{recent=new JSONObject(p.getString("completed_notices_"+id,"{}"));}catch(JSONException e){recent=new JSONObject();}
    long now=System.currentTimeMillis();List<String> expired=new ArrayList<>();Iterator<String> keys=recent.keys();while(keys.hasNext()){String key=keys.next();if(now-recent.optLong(key)>24*60*60*1000L)expired.add(key);}for(String key:expired)recent.remove(key);
    List<JSONObject> fresh=new ArrayList<>();for(JSONObject row:done){String hash=row.optString("hash").toLowerCase(Locale.ROOT);if(!recent.has(hash)){fresh.add(row);try{recent.put(hash,now);}catch(JSONException ignored){}}}done=fresh;
    // Persist the transition before notifying, so a repeat snapshot does not alert twice.
    p.edit().putStringSet("pending_"+id,NotificationRules.pending(rows)).putBoolean("ready_"+id,true)
        .remove("failed_"+id).remove("first_failure_"+id).putLong("observed_"+id,requestStartedAt).putString("completed_notices_"+id,recent.toString()).commit();
    if(!done.isEmpty()&&p.getBoolean("event_completed",true)){
      JSONObject first=done.get(0);String title=done.size()==1?"下载完成":"有 "+done.size()+" 个任务下载完成";
      post(c,id,0,title,done.size()==1?first.optString("name","查看下载任务"):name(id)+" · 点击查看已完成任务",done.size()==1?first.optString("hash"):"");
    }
    if(summary!=null&&summary.has("free_space")&&!summary.isNull("free_space")){
      double bytes=summary.optDouble("free_space",Double.NaN);
      boolean low=Double.isFinite(bytes)&&bytes>=0&&bytes<10L*1024*1024*1024;
      boolean already=p.getBoolean("low_"+id,false);
      p.edit().putBoolean("low_"+id,low).commit();
      if(low&&!already&&p.getBoolean("event_space",true))post(c,id,1,"下载默认存储空间不足",name(id)+" 默认保存位置所在文件系统剩余不足 10 GiB，请查看任务与目录","");
    }
  }
  static synchronized void failure(Context c,String id){
    if(!enabled(c,id)||!prefs(c).getBoolean("event_error",true))return;
    SharedPreferences p=prefs(c);long now=System.currentTimeMillis(),first=p.getLong("first_failure_"+id,now);int count=p.getInt("failed_"+id,0)+1;
    p.edit().putLong("first_failure_"+id,first).putInt("failed_"+id,count).apply();
    if(count>=2&&now-first>=10*60*1000L&&now-p.getLong("error_notice_"+id,0)>=6*60*60*1000L){
      p.edit().putLong("error_notice_"+id,now).apply();post(c,id,2,"下载状态持续读取失败",name(id)+" 的状态暂不可确认，点击检查连接；任务不会自动重试或修改","");
    }
  }
  static void poll(Context c)throws Exception{
    poll(c,()->true);
  }
  static void poll(Context c,java.util.function.BooleanSupplier current)throws Exception{
    if(!anyEnabled(c)||!current.getAsBoolean())return;
    ApiClient api=null;final long requestStartedAt=System.currentTimeMillis();
    try{
      api=SavedConnection.create(c);JSONObject overview=api.call("/overview",null);JSONArray sources=overview.getJSONArray("downloaders");
      if(Thread.currentThread().isInterrupted()||!current.getAsBoolean())return;
      for(int i=0;i<sources.length();i++){JSONObject source=sources.getJSONObject(i);String id=source.optString("id");
        if(!current.getAsBoolean())return;
        if(requestStartedAt<=prefs(c).getLong("observed_"+id,0))continue;
        if(!"ok".equals(source.optString("status"))){failure(c,id);continue;}
        JSONObject metrics=source.optJSONObject("summary");metrics=metrics==null?new JSONObject():new JSONObject(metrics.toString());JSONObject disk=source.optJSONObject("disk");
        if(disk!=null&&disk.has("free_bytes")&&!disk.isNull("free_bytes"))metrics.put("free_space",disk.get("free_bytes"));
        observe(c,id,source.optJSONArray("tasks"),metrics,requestStartedAt);
      }
    }catch(Exception e){if(!Thread.currentThread().isInterrupted()&&current.getAsBoolean())for(String id:new String[]{"1","2","3","4"})if(requestStartedAt>prefs(c).getLong("observed_"+id,0))failure(c,id);throw e;}
    finally{if(api!=null)api.transport.dispatcher().cancelAll();}
  }
  private static void post(Context c,String id,int kind,String title,String text,String hash){
    if(!allowed(c))return;
    NotificationManager manager=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
    NotificationChannel channel=new NotificationChannel(CHANNEL,"下载完成与异常",NotificationManager.IMPORTANCE_DEFAULT);channel.setDescription("仅在你选择的下载器状态发生变化时提醒");manager.createNotificationChannel(channel);
    Intent open=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra("suite_destination","downloads").putExtra("existing_downloader_id",id);
    if(NotificationRules.validHash(hash))open.putExtra("existing_task_hash",hash);
    if(kind==0)open.putExtra("existing_download_filter",1);
    int code=2500+Integer.parseInt(id)*10+kind;
    PendingIntent action=PendingIntent.getActivity(c,code,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    Notification publicView=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("Nas Download").setContentText("下载任务有更新").build();
    Notification notification=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done)
        .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
        .setContentIntent(action).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicView).build();
    try{manager.notify(code,notification);}catch(SecurityException ignored){}
  }
}
