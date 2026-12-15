package com.cloudcoco.mteam;
import android.app.*;import android.widget.*;import org.json.*;
/** Read-only observed upload report, including explicit collection gaps. */
final class UploadReportDialog {
 static String bytes(JSONObject data,String key){if(data==null||!data.has(key)||data.isNull(key))return "尚无连续观测";double n=data.optDouble(key,-1);return n<0||!Double.isFinite(n)?"未知":String.format(java.util.Locale.CHINA,"%.2f GiB",n/1073741824d);}
 static String time(JSONObject data,String key){long t=data==null?0:data.optLong(key,0);return t<=0?"尚未采样":new java.text.SimpleDateFormat("MM-dd HH:mm",java.util.Locale.CHINA).format(new java.util.Date(t*1000));}
 static String format(JSONObject data){
  StringBuilder text=new StringBuilder("今日已观测上传：").append(bytes(data,"today_uploaded_bytes")).append("\n近 7 日已观测上传：").append(bytes(data,"seven_day_uploaded_bytes"));JSONObject coverage=data.optJSONObject("coverage");
  text.append("\n\n采集起点：").append(time(coverage,"started_at")).append("\n最近采样：").append(time(coverage,"last_sample_at")).append("（手机时区）");
  if(coverage!=null){text.append("\n缺失区间：").append(coverage.optInt("missing_intervals")).append(" · 计数重置：").append(coverage.optInt("counter_resets"));if(coverage.optBoolean("stale"))text.append("\n采集已延迟，请检查 NAS 统计服务");}
  text.append("\n仅统计连续观测区间；安装前、离线、跨日和重置期间未知，不能当作完整全天数据。");
  JSONArray days=data.optJSONArray("days");if(days!=null){text.append("\n\n每日记录（北京时间）");for(int i=0;i<days.length();i++){JSONObject day=days.optJSONObject(i);if(day!=null)text.append("\n").append(day.optString("date")).append(" · ").append(bytes(day,"uploaded_bytes"));}}
  JSONArray rows=data.optJSONArray("contributions");if(rows!=null&&rows.length()>0){text.append("\n\n种子上传贡献 · 前 ").append(Math.min(20,rows.length())).append(" 项\n仅按精确任务标识统计已观测增量");for(int i=0;i<Math.min(20,rows.length());i++){JSONObject row=rows.optJSONObject(i);if(row!=null)text.append("\n\n").append(i+1).append(". ").append(row.optString("name")).append("\n").append(bytes(row,"uploaded_bytes"));}}
  return text.toString();
 }
 static void choose(Activity a){new com.cloudcoco.mteam.SuiteDialog.Builder(a).setTitle("上传观察统计").setItems(new String[]{"主下载器","HDFans 刷流","馒头刷流","OurBits 刷流"},(d,i)->show(a,String.valueOf(i+1))).setNegativeButton("关闭",null).show();}
 static void show(Activity a,String id){
  TextView content=SuiteTheme.text(a,"正在读取统计…",14,SuiteTheme.get(a).ink);content.setPadding(SuiteTheme.dp(a,18),SuiteTheme.dp(a,10),SuiteTheme.dp(a,18),SuiteTheme.dp(a,10));content.setTextIsSelectable(true);ScrollView scroll=new ScrollView(a);scroll.addView(content);
  AlertDialog dialog=new com.cloudcoco.mteam.SuiteDialog.Builder(a).setTitle(SuiteNotifications.name(id)+" · 上传统计").setView(scroll).setPositiveButton("关闭",null).create();java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();final ApiClient[] client={null};final java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
  dialog.setOnDismissListener(d->{closed.set(true);if(client[0]!=null)client[0].transport.dispatcher().cancelAll();worker.shutdownNow();});dialog.show();
  worker.execute(()->{String value;try{ApiClient api=SavedConnection.create(a);client[0]=api;if(closed.get())return;value=format(api.call("/upload-observations?downloader_id="+id,null));}catch(Exception e){value=ConnectionIssue.message(e);}finally{worker.shutdown();}final String result=value;a.runOnUiThread(()->{if(!closed.get()&&!a.isFinishing()&&!a.isDestroyed())content.setText(result);});});
 }
}
