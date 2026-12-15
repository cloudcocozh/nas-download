package com.cloudcoco.mteam;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import android.widget.Toast;
import com.nastool.mobile.DownloadPresence;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Coalesced exact-ID read-only presence for browse/actress cards. Call close on owner teardown. */
final class ResourcePresenceLoader {
    private static final long TTL_MS=45000;
    private final Activity activity;
    interface Reader { JSONObject read(JSONObject request) throws Exception; }
    private final Reader reader;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<TextView,String> bound=new WeakHashMap<>();
    private final LinkedHashMap<String,CacheEntry> cache=new LinkedHashMap<String,CacheEntry>(128,.75f,true){protected boolean removeEldestEntry(Map.Entry<String,CacheEntry> eldest){return size()>512;}};
    private boolean closed,pending;
    private final Runnable flush=this::flush;
    private final ViewTreeObserver.OnScrollChangedListener scroll=()->schedule(100);
    private final ViewTreeObserver.OnWindowFocusChangeListener focus=hasFocus->{if(hasFocus)schedule(100);};
    private final View.OnAttachStateChangeListener attach=new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View view){schedule(100);}public void onViewDetachedFromWindow(View view){}};
    private ViewTreeObserver observer;
    private static final class CacheEntry { final JSONObject value;final long at;CacheEntry(JSONObject value,long at){this.value=value;this.at=at;} }

    ResourcePresenceLoader(Activity activity,ApiClient api){
        this(activity,request->api.call("/download-presence",request));
    }
    ResourcePresenceLoader(Activity activity,Reader reader){
        this.activity=activity;this.reader=reader;
        observer=activity.getWindow().getDecorView().getViewTreeObserver();observer.addOnScrollChangedListener(scroll);observer.addOnWindowFocusChangeListener(focus);
    }

    void bind(TextView badge,JSONObject resource){
        if(closed)return;
        badge.removeOnAttachStateChangeListener(attach);
        String id=resource.optString("id","");
        if(!id.matches("[0-9]{1,20}")){bound.remove(badge);render(badge,DownloadPresence.unknown("资源缺少种子编号"));return;}
        badge.addOnAttachStateChangeListener(attach);
        String key="mteam:"+id;bound.put(badge,key);CacheEntry entry=cache.get(key);
        render(badge,entry!=null&&SystemClock.elapsedRealtime()-entry.at<TTL_MS?entry.value:null);
        schedule(100);
    }

    private void schedule(long delay){if(closed)return;main.removeCallbacks(flush);main.postDelayed(flush,delay);}

    private void flush(){
        if(closed||pending||activity.isFinishing()||activity.isDestroyed()||!activity.hasWindowFocus())return;
        LinkedHashMap<String,String> wanted=new LinkedHashMap<>();long now=SystemClock.elapsedRealtime();
        for(Map.Entry<TextView,String> binding:new ArrayList<>(bound.entrySet())){
            TextView view=binding.getKey();if(view==null||!view.isAttachedToWindow()||!view.isShown()||!view.getGlobalVisibleRect(new Rect()))continue;
            CacheEntry cached=cache.get(binding.getValue());
            if(cached==null||now-cached.at>=TTL_MS)wanted.put(binding.getValue(),binding.getValue().substring(6));
            if(wanted.size()>=100)break;
        }
        if(wanted.isEmpty())return;
        pending=true;
        worker.execute(()->{
            JSONObject response=null;
            try{JSONArray items=new JSONArray();for(Map.Entry<String,String> item:wanted.entrySet())items.put(new JSONObject().put("key",item.getKey()).put("site","mteam").put("tid",item.getValue()));response=reader.read(new JSONObject().put("items",items));}catch(Exception ignored){}
            JSONObject completed=response;
            main.post(()->{
                if(closed)return;pending=false;long time=SystemClock.elapsedRealtime();
                for(String key:wanted.keySet())cache.put(key,new CacheEntry(DownloadPresence.unknown("下载记录暂不可用"),time));
                JSONArray rows=completed==null?null:completed.optJSONArray("items");
                if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row!=null&&wanted.containsKey(row.optString("key")))cache.put(row.optString("key"),new CacheEntry(row,time));}
                for(Map.Entry<TextView,String> binding:new ArrayList<>(bound.entrySet())){TextView view=binding.getKey();CacheEntry value=cache.get(binding.getValue());if(view!=null&&value!=null)render(view,value.value);}
                // New visible cards may have arrived during the one in-flight read.
                flush();if(!pending)schedule(TTL_MS);
            });
        });
    }

    private void render(TextView badge,JSONObject presence){
        List<JSONObject> matches=DownloadPresence.matches(presence);
        badge.setText(presence!=null&&"absent".equals(presence.optString("status"))?"":DownloadPresence.text(presence));
        badge.setContentDescription(matches.isEmpty()?DownloadPresence.text(presence):DownloadPresence.text(presence)+"。点击查看已有任务");
        badge.setOnClickListener(null);badge.setClickable(false);badge.setFocusable(!matches.isEmpty());
        if(!matches.isEmpty())badge.setOnClickListener(v->{
            if(matches.size()==1){open(matches.get(0));return;}
            String[] labels=new String[matches.size()];for(int i=0;i<labels.length;i++)labels[i]=matches.get(i).optString("site",matches.get(i).optString("downloader_name","下载器 "+matches.get(i).optString("downloader_id")))+" · "+DownloadPresence.label(matches.get(i));
            new com.cloudcoco.mteam.SuiteDialog.Builder(activity).setTitle("已有下载任务").setItems(labels,(dialog,index)->open(matches.get(index))).setNegativeButton("取消",null).show();
        });
    }

    static Uri verifiedDownloaderUri(String raw){
        try{Uri uri=Uri.parse(raw);if(("https".equals(uri.getScheme())||"http".equals(uri.getScheme()))&&uri.getHost()!=null&&uri.getUserInfo()==null&&uri.getQuery()==null&&uri.getFragment()==null)return uri;}catch(Exception ignored){}
        return null;
    }

    private void open(JSONObject match){
        if(closed)return;
        String hash=match.optString("hash");
        if("1".equals(match.optString("downloader_id"))){activity.startActivity(new Intent(activity,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("suite_destination","downloads").putExtra("existing_downloader_id","1").putExtra("existing_task_hash",hash));return;}
        Uri uri=verifiedDownloaderUri(match.optString("downloader_url"));
        AlertDialog.Builder dialog=new com.cloudcoco.mteam.SuiteDialog.Builder(activity).setTitle(match.optString("site",match.optString("downloader_name","刷流下载器"))+" · 已有任务")
                .setMessage(DownloadPresence.label(match)+"\n\n种子哈希："+hash+(uri==null?"\n\n下载器地址未知，可复制哈希定位。":"\n\n打开对应下载器后可按哈希定位。"))
                .setNegativeButton("关闭",null).setNeutralButton("复制哈希",(d,w)->{ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Activity.CLIPBOARD_SERVICE);clipboard.setPrimaryClip(ClipData.newPlainText("种子哈希",hash));Toast.makeText(activity,"哈希已复制",Toast.LENGTH_SHORT).show();});
        if(uri!=null)dialog.setPositiveButton("打开刷流下载器",(d,w)->{try{activity.startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(android.content.ActivityNotFoundException error){Toast.makeText(activity,"没有可用浏览器",Toast.LENGTH_SHORT).show();}});
        dialog.show();
    }

    void close(){closed=true;main.removeCallbacksAndMessages(null);worker.shutdownNow();
        if(observer!=null&&observer.isAlive()){observer.removeOnScrollChangedListener(scroll);observer.removeOnWindowFocusChangeListener(focus);}
        ViewTreeObserver current=activity.getWindow().getDecorView().getViewTreeObserver();if(current.isAlive()&&current!=observer){current.removeOnScrollChangedListener(scroll);current.removeOnWindowFocusChangeListener(focus);}
        for(TextView view:new ArrayList<>(bound.keySet()))if(view!=null){view.removeOnAttachStateChangeListener(attach);view.setOnClickListener(null);view.setClickable(false);}
        bound.clear();cache.clear();
    }
}
