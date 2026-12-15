package com.cloudcoco.mteam;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.json.*;

/** One click queues a transfer; reopening observes the same durable job. */
final class RetentionTransfer {
  static final Set<String> open=new HashSet<>();
  static void show(Activity host,ApiClient api,JSONObject item,String preferenceKey,Runnable changed,BooleanSupplier valid){
    if(!valid.getAsBoolean()||open.contains(preferenceKey))return;
    android.content.SharedPreferences prefs=host.getSharedPreferences("nas_retention",0);
    try{JSONObject receipt=new JSONObject(prefs.getString(preferenceKey,"{}"));
      if(receipt.has("job_id")||receipt.has("directory_id")){showTransfer(host,api,item,preferenceKey,changed,valid,receipt.optString("directory_id"));return;}
    }catch(Exception ignored){}
    if(!choosing.add(preferenceKey))return;
    ExecutorService loader=Executors.newSingleThreadExecutor();
    loader.execute(()->{try{
      JSONArray directories=api.call("/retention/directories",null).getJSONArray("directories");
      if(directories.length()==0)throw new java.io.IOException("主下载尚未配置分类目录");
      String[] names=new String[directories.length()];for(int i=0;i<names.length;i++)names[i]=directories.getJSONObject(i).getString("name");
      host.runOnUiThread(()->{if(!valid.getAsBoolean()){choosing.remove(preferenceKey);return;}
        AlertDialog picker=new SuiteDialog.Builder(host).setTitle("选择保存分类").setItems(names,(d,which)->{
          choosing.remove(preferenceKey);String id=directories.optJSONObject(which).optString("id");
          showTransfer(host,api,item,preferenceKey,changed,valid,id);
        }).setNegativeButton("取消",null).create();
        picker.setOnDismissListener(d->choosing.remove(preferenceKey));picker.show();
      });
    }catch(Exception e){host.runOnUiThread(()->{choosing.remove(preferenceKey);if(valid.getAsBoolean())new SuiteDialog.Builder(host).setTitle("无法读取保存分类").setMessage(ConnectionIssue.message(e)).setPositiveButton("知道了",null).show();});}finally{loader.shutdown();}});
  }
  static final Set<String> choosing=new HashSet<>();
  private static void showTransfer(Activity host,ApiClient api,JSONObject item,String preferenceKey,Runnable changed,BooleanSupplier valid,String directoryId){
    String did=item.optString("downloader_id"),hash=item.optString("hash");
    if(!Arrays.asList("2","3").contains(did)||!hash.matches("[a-f0-9]{40}")){Toast.makeText(host,"此任务暂不支持转移留存",Toast.LENGTH_LONG).show();return;}
    if(!valid.getAsBoolean()||!open.add(preferenceKey))return;
    Context context=host;SuiteTheme.Palette p=SuiteTheme.get(context);LinearLayout content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);
    TextView title=SuiteTheme.text(context,item.optString("name"),15,p.ink);title.setTypeface(null,android.graphics.Typeface.BOLD);title.setMaxLines(3);content.addView(title);
    TextView state=SuiteTheme.text(context,"正在提交留存请求…",14,p.ink);state.setTag("retention-status");state.setPadding(0,SuiteTheme.dp(context,16),0,SuiteTheme.dp(context,12));content.addView(state);
    ProgressBar bar=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setIndeterminate(true);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(p.accent));content.addView(bar,new LinearLayout.LayoutParams(-1,SuiteTheme.dp(context,6)));
    TextView detail=SuiteTheme.text(context,"后台复制并校验已有数据，再由主下载器接管。关闭此窗口后仍会继续。",13,p.muted);detail.setPadding(0,SuiteTheme.dp(context,16),0,0);content.addView(detail);
    AlertDialog dialog=new SuiteDialog.Builder(context).setTitle("转入永久保存").setView(content).setNegativeButton("关闭，后台继续",null).create();
    Handler handler=new Handler(Looper.getMainLooper());ExecutorService io=Executors.newSingleThreadExecutor();boolean[] closed={false};String[] jobId={""};
    android.content.SharedPreferences prefs=host.getSharedPreferences("nas_retention",0);
    final Runnable[] read={null};
    java.util.function.Consumer<JSONObject> render=job->{
      if(closed[0]||!valid.getAsBoolean())return;
      String status=job.optString("status");state.setText(job.optString("message","正在转移…"));long total=job.optLong("total_bytes"),copied=job.optLong("copied_bytes");bar.setIndeterminate(total<=0&&!"completed".equals(status));if(total>0)bar.setProgress((int)Math.max(0,Math.min(1000,1000d*copied/total)));
      if(total>0)detail.setText(String.format(Locale.CHINA,"已复制 %.2f / %.2f GB\n%s",copied/1073741824d,total/1073741824d,job.optString("destination","所选分类目录")));
      if("completed".equals(status)){bar.setIndeterminate(false);bar.setProgress(1000);state.setTextColor(p.success);dialog.getButton(-2).setText("完成");changed.run();}
      else if("needs_attention".equals(status)){bar.setIndeterminate(false);bar.setVisibility(View.GONE);state.setTextColor(p.danger);detail.setText("转移已暂停，原任务与已复制数据受保护。请查看留存记录中的原因；关闭窗口不会继续执行，也不会重复添加任务。");dialog.getButton(-2).setText("关闭");}
      else handler.postDelayed(read[0],2000);
    };
    read[0]=()->{if(closed[0]||!valid.getAsBoolean())return;io.execute(()->{try{JSONObject data=api.call("/retain/"+jobId[0],null);JSONObject job=data.getJSONObject("job");handler.post(()->render.accept(job));}catch(Exception e){handler.post(()->{if(!closed[0]){state.setText("暂时无法读取进度；后台任务继续运行。重新点「转入永久保存」可查看。");bar.setIndeterminate(false);}});}});};
    dialog.setOnDismissListener(d->{closed[0]=true;open.remove(preferenceKey);handler.removeCallbacksAndMessages(null);io.shutdown();});dialog.show();
    io.execute(()->{try{
      if(!valid.getAsBoolean())return;
      String saved=prefs.getString(preferenceKey,"");JSONObject receipt=saved.isEmpty()?new JSONObject().put("request_id",UUID.randomUUID().toString()):new JSONObject(saved);
      if(!directoryId.isEmpty())receipt.put("directory_id",directoryId);
      // Persist identity before the POST so a lost response can only repeat the same request.
      if(!receipt.has("job_id")){
        if(!prefs.edit().putString(preferenceKey,receipt.toString()).commit())throw new java.io.IOException("留存记录无法保存");
        JSONObject payload=new JSONObject().put("downloader_id",did).put("hash",hash).put("request_id",receipt.getString("request_id"));
        if(receipt.has("directory_id"))payload.put("directory_id",receipt.getString("directory_id"));
        JSONObject data=api.call("/retain",payload);JSONObject job=data.getJSONObject("job");jobId[0]=job.getString("job_id");receipt.put("job_id",jobId[0]);prefs.edit().putString(preferenceKey,receipt.toString()).commit();handler.post(()->render.accept(job));
      }else{jobId[0]=receipt.getString("job_id");handler.post(read[0]);}
    }catch(Exception e){handler.post(()->{if(!closed[0]){dialog.getButton(-2).setText("关闭");state.setText("请求尚未确认："+ConnectionIssue.message(e));detail.setText("尚未确认任务已启动。本次请求编号已保存，重新点「转入永久保存」会核对原请求，避免重复转移。");bar.setIndeterminate(false);}});}});
  }
}
