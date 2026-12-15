package com.cloudcoco.mteam;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** One index for all PT entry points. Resource titles and paths come from authenticated reads. */
final class BatchJournal {
  private static final String PATH="/pt/download-batches/";
  private static final ExecutorService reads=Executors.newFixedThreadPool(2);
  private final SharedPreferences prefs;
  private final String partition;
  static String digest(String value) throws Exception {
    byte[] b=java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    return android.util.Base64.encodeToString(b,android.util.Base64.NO_WRAP|android.util.Base64.URL_SAFE);
  }
  BatchJournal(Context context) throws Exception {
    String saved=new SessionStore(context).load();
    if(saved.isEmpty())throw new ApiClient.Failure(401,"请先登录 NAS");
    partition=digest(saved);
    prefs=context.getSharedPreferences("pt_receipts_v3",0);
  }
  private JSONArray list(){
    try{return new JSONArray(prefs.getString(partition,"[]"));}catch(Exception e){return new JSONArray();}
  }
  static JSONArray compact(List<JSONObject> items,String defaultSite)throws Exception{
    JSONArray rows=new JSONArray();
    for(JSONObject item:items){
      JSONObject slim=new JSONObject();
      slim.put("site",item.optString("site",defaultSite)).put("id",item.getString("id"));
      for(String key:new String[]{"title","content_type","category","category_label","is_adult"}){
        if(!item.has(key)||item.isNull(key))continue;
        Object value=item.get(key);
        if("title".equals(key)&&value instanceof String){
          String title=(String)value;
          if(title.codePointCount(0,title.length())>160)value=title.substring(0,title.offsetByCodePoints(0,160));
        }
        slim.put(key,value);
      }
      rows.put(slim);
    }
    return rows;
  }
  /** Preserve a single request identity across lost responses and process death. */
  static final class Reservation{
    final String id; final boolean fresh;
    Reservation(String id,boolean fresh){this.id=id;this.fresh=fresh;}
  }
  Reservation prepare(JSONArray items,String site,String dir)throws Exception{
    ArrayList<String> ids=new ArrayList<>();
    for(int i=0;i<items.length();i++){
      JSONObject item=items.getJSONObject(i);
      ids.add(item.getString("site")+":"+item.getString("id"));
    }
    Collections.sort(ids);
    String key=digest(dir+"|"+ids);
    synchronized(BatchJournal.class){
      JSONArray old=list(), next=new JSONArray();
      for(int i=0;i<old.length();i++){
        JSONObject e=old.getJSONObject(i);
        if(key.equals(e.optString("key"))&&e.optBoolean("pending"))return new Reservation(e.getString("id"),false);
      }
      String id=UUID.randomUUID().toString();
      next.put(new JSONObject().put("id",id).put("key",key).put("site",site)
          .put("total",items.length()).put("time",System.currentTimeMillis()).put("pending",true));
      for(int i=0;i<old.length();i++){
        JSONObject e=old.getJSONObject(i);
        if(i<49||e.optBoolean("pending"))next.put(e);
      }
      if(!prefs.edit().putString(partition,next.toString()).commit())throw new java.io.IOException("无法保存请求编号");
      return new Reservation(id,true);
    }
  }
  void mark(String id,String label,boolean pending){
    synchronized(BatchJournal.class){
      try{
        JSONArray all=list();
        for(int i=0;i<all.length();i++){
          JSONObject row=all.getJSONObject(i);
          if(id.equals(row.optString("id"))){
            row.put("label",label).put("pending",pending);
            prefs.edit().putString(partition,all.toString()).apply();return;
          }
        }
      }catch(JSONException ignored){}
    }
  }
  static String siteLabel(String id){
    switch(id){case "ourbits":return "OurBits";case "hdfans":return "HDFans";case "mteam":return "馒头";default:return "跨站";}
  }
  static void updateLink(Activity a,TextView link){
    reads.execute(()->{
      int count=0;
      try{
        JSONArray rows=new BatchJournal(a).list();
        for(int i=0;i<rows.length();i++)if(rows.getJSONObject(i).optBoolean("pending"))count++;
      }catch(Exception ignored){}
      final int pending=count;
      a.runOnUiThread(()->{
        if(a.isDestroyed()||a.isFinishing())return;
        if("home-receipts".equals(link.getTag())){
          link.setVisibility(pending>0?android.view.View.VISIBLE:android.view.View.GONE);
          link.setBackground(ReferenceUi.shape(a,SuiteTheme.get(a).danger,5));
          ((android.view.View)link.getParent()).setContentDescription(pending>0?pending+" 批下载待核对":"下载记录");
          return;
        }
        link.setText(pending==0?"PT 提交记录   ›":"有 "+pending+" 批下载待核对   ›");
        link.setTextColor(pending==0?SuiteTheme.get(a).accent:SuiteTheme.get(a).danger);
      });
    });
  }
  static void show(Activity a){
    try{
      BatchJournal j=new BatchJournal(a);
      JSONArray rows=j.list();
      ArrayList<String> labels=new ArrayList<>(),ids=new ArrayList<>();
      java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("MM/dd HH:mm",Locale.CHINA);
      for(int i=0;i<rows.length();i++){
        JSONObject entry=rows.getJSONObject(i);ids.add(entry.getString("id"));
        labels.add(siteLabel(entry.optString("site"))+" · "+entry.optInt("total")+" 项    "+fmt.format(new Date(entry.optLong("time")))
            +"\n"+entry.optString("label","提交待确认")+"   ›");
      }
      // Old clients stored only the latest UUID per site. The NAS enforces owner isolation.
      for(String site:new String[]{"all","mteam","hdfans","ourbits"}){
        String id=a.getSharedPreferences("PtActivity",0).getString("batch:"+site,"");
        if(id.matches("[a-f0-9-]{36}")&&!ids.contains(id)){ids.add(id);labels.add("核对旧版记录 · "+siteLabel(site));}
      }
      SuiteDialog.Builder b=new SuiteDialog.Builder(a).setTitle("PT 提交记录").setNegativeButton("关闭",null);
      labels.add(0,"全部 NAS 记录 · 含搜索与旧版下载   ›");
      b.setItems(labels.toArray(new String[0]),(d,n)->{if(n==0)j.history(a,0);else j.read(a,ids.get(n-1));});
      b.show();
    }catch(Exception e){Toast.makeText(a,ConnectionIssue.message(e),Toast.LENGTH_SHORT).show();}
  }
  private void history(Activity a,int page){
    TextView loading=SuiteTheme.text(a,"正在读取 NAS 记录…",14,SuiteTheme.get(a).ink);
    AlertDialog request=new SuiteDialog.Builder(a).setTitle("全部 NAS 记录").setView(loading)
        .setNegativeButton("关闭",null).show();
    reads.execute(()->{
      try{
        if(!partition.equals(new BatchJournal(a).partition))throw new ApiClient.Failure(401,"登录已变更");
        JSONObject data=SavedConnection.create(a).call("/pt/records?page="+page,null);
        JSONArray items=data.getJSONArray("items");
        ArrayList<String> labels=new ArrayList<>();
        ArrayList<Runnable> actions=new ArrayList<>();
        if(page>0){labels.add("‹   上一页");actions.add(()->history(a,page-1));}
        for(int i=0;i<items.length();i++){
          JSONObject row=items.getJSONObject(i);
          String id=UUID.fromString(row.getString("batch_id")).toString();
          boolean legacy=row.optBoolean("legacy");
          int processed=row.getInt("processed"),total=row.getInt("total"),failed=row.optInt("failed");
          labels.add((legacy?"搜索 / 旧版":siteLabel(row.optString("site")))+" · "+id.substring(0,8)
              +"\n已处理 "+processed+" / "+total+(failed>0?" · 失败 "+failed:"")+(processed<total?" · 排队中":"")+"   ›");
          actions.add(()->read(a,id,legacy));
        }
        if(data.optBoolean("more")){labels.add("下一页   ›");actions.add(()->history(a,page+1));}
        a.runOnUiThread(()->{
          if(a.isFinishing()||a.isDestroyed()||!request.isShowing())return;
          if(labels.isEmpty()){loading.setText("这个账号暂无下载记录");return;}
          request.dismiss();
          new SuiteDialog.Builder(a).setTitle("全部 NAS 记录 · 第 "+(page+1)+" 页")
              .setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run()).setNegativeButton("关闭",null).show();
        });
      }catch(Exception e){
        a.runOnUiThread(()->{if(request.isShowing())loading.setText(e instanceof ApiClient.Failure&&((ApiClient.Failure)e).status==404
            ?"当前 NAS 未提供全部记录，可返回查看本机记录。":ConnectionIssue.message(e));});
      }
    });
  }
  static String describe(JSONObject data,StringBuilder lines)throws Exception{
    JSONArray results=data.getJSONArray("results");int total=data.getInt("total"),added=0,exists=0,failed=0,mismatch=0;
    for(int i=0;i<results.length();i++){
      JSONObject r=results.getJSONObject(i);String state;
      switch(r.optString("status")){
        case "added":added++;state="已添加到主下载器";break;
        case "exists":
          if(!r.optBoolean("path_matches",true)){mismatch++;state="已有任务 · 目录不同";}
          else{exists++;state="主下载器已有任务";}
          break;
        case "failed":failed++;state="失败";break;
        default:state="待确认";
      }
      lines.append("\n\n").append(r.optString("title",r.optString("id","资源"))).append("\n");
      if(r.has("site"))lines.append(siteLabel(r.optString("site"))).append(" · ");
      lines.append(state);
      if(!r.optString("message").isEmpty())lines.append("\n").append(r.optString("message"));
      if(!r.optString("save_path").isEmpty())lines.append("\n").append(r.optString("save_path"));
    }
    JSONArray queue=data.optJSONArray("waiting");
    if(queue!=null)for(int i=0;i<queue.length();i++){
      JSONObject r=queue.getJSONObject(i);
      int retry=r.optInt("retry_in");
      lines.append("\n\n").append(r.optString("title","资源")).append("\n").append(siteLabel(r.optString("site")))
          .append(retry>0?" · 站点限流，约 "+retry+" 秒后重试":" · NAS 处理中");
    }
    int waiting=total-added-exists-failed-mismatch;
    return "新增 "+added+" · 已有 "+exists+" · 失败 "+failed+(mismatch>0?" · 目录不同 "+mismatch:"")+(waiting>0?" · 待确认 "+waiting:"");
  }
  void read(Activity a,String id){read(a,id,false);}
  private void read(Activity a,String id,boolean legacy){
    TextView message=SuiteTheme.text(a,"正在核对主下载器回执…",14,SuiteTheme.get(a).ink);
    android.os.Handler ui=new android.os.Handler(Looper.getMainLooper());
    java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
    ApiClient api;
    try{api=SavedConnection.create(a);}catch(Exception e){Toast.makeText(a,ConnectionIssue.message(e),Toast.LENGTH_SHORT).show();return;}
    Runnable poll=new Runnable(){
      int n=0;
      public void run(){
        if(closed.get()||a.isFinishing()||a.isDestroyed())return;
        reads.execute(()->{
          try{
            JSONObject data=api.call((legacy?"/download-batches/":PATH)+id,null);
            StringBuilder rows=new StringBuilder();String label=describe(data,rows);
            boolean pending=label.contains("待确认"); if(!legacy)mark(id,label,pending);
            ui.post(()->{
              if(closed.get()||a.isDestroyed()||a.isFinishing())return;
              TextView homeLink=a.findViewById(android.R.id.content).findViewWithTag("home-receipts");
              if(homeLink!=null)updateLink(a,homeLink);
              message.setText(label+(pending?"\n只查询原请求，不重复添加。":"")+rows);
              if(pending&&n<3)ui.postDelayed(this,new long[]{1800,3500,7000}[n++]);
            });
          }catch(Exception e){
            boolean absent=e instanceof ApiClient.Failure&&((ApiClient.Failure)e).status==404;
            if(absent&&!legacy)mark(id,"未找到批次",false);
            ui.post(()->{if(!closed.get())message.setText(absent?"NAS 未找到该批次，请核对已选资源和下载列表。":ConnectionIssue.message(e));});
          }
        });
      }
    };
    new SuiteDialog.Builder(a).setTitle("下载结果").setView(message)
      .setPositiveButton("重新核对",(d,w)->read(a,id,legacy))
      .setNegativeButton("关闭",null).setOnDismissListener(d->{
        closed.set(true);ui.removeCallbacksAndMessages(null);api.transport.dispatcher().cancelAll();
      }).show();
    poll.run();
  }
}
