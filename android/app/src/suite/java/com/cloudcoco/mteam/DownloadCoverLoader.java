package com.cloudcoco.mteam;

import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.widget.ImageView;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Resolve covers only for visible download rows; metadata never blocks the task list. */
final class DownloadCoverLoader implements ViewTreeObserver.OnPreDrawListener {
  private final MainActivity host;
  private final ApiClient api;
  private final View root;
  private final ExecutorService workers=Executors.newFixedThreadPool(2);
  private final WeakHashMap<ImageView,String> targets=new WeakHashMap<>();
  static final long EMPTY_TTL=5*60*1000L;
  static final class Cached {
    final String url;final long expires;
    Cached(String url,long now){this.url=url;expires=now+(url.isEmpty()?EMPTY_TTL:60*60*1000L);}
  }
  private final Map<String,Cached> cache=new HashMap<>();
  private final Map<String,ImageRetry.State> retries=new HashMap<>();
  private final Set<String> running=new HashSet<>();
  private final Handler main=new Handler(Looper.getMainLooper());
  private final Runnable wake=this::schedule;
  private boolean closed;
  DownloadCoverLoader(MainActivity host,ApiClient api){this.host=host;this.api=api;root=host.getWindow().getDecorView();root.getViewTreeObserver().addOnPreDrawListener(this);}
  void bind(ImageView view,JSONObject item){
    targets.remove(view);host.clearPoster(view);
    String poster=item.optString("poster","");
    if(!poster.isEmpty()){host.loadPoster(view,poster);return;}
    String hash=item.optString("hash","");
    if(!hash.matches("(?:[a-fA-F0-9]{40}|[a-fA-F0-9]{64})")){view.setContentDescription("暂无封面");return;}
    String scope=item.optString("downloader_id","1");if(!scope.matches("[1234]")){view.setContentDescription("下载器无效");return;}hash=scope+":"+hash.toLowerCase(Locale.ROOT);targets.put(view,hash);
    Cached cached=cached(hash);if(cached!=null)apply(view,cached.url);
    root.postInvalidateOnAnimation();
  }
  private void apply(ImageView view,String url){
    view.setOnClickListener(null);view.setClickable(false);
    if(url.isEmpty()){view.setContentDescription("暂无封面，稍后自动补查");return;}
    targets.remove(view);
    host.loadPoster(view,url);
  }
  private Cached cached(String key){Cached value=cache.get(key);if(value!=null&&SystemClock.elapsedRealtime()>=value.expires){cache.remove(key);retries.remove(key);return null;}return value;}
  private void retry(String key){if(running.contains(key))return;cache.remove(key);retries.remove(key);schedule();}
  void retryUnresolved(){for(String key:new HashSet<>(targets.values()))if(!running.contains(key)){Cached c=cache.get(key);if(c==null||c.url.isEmpty()){cache.remove(key);retries.remove(key);}}schedule();}
  @Override public boolean onPreDraw(){schedule();return true;}
  private void schedule(){
    if(closed)return;
    main.removeCallbacks(wake);long now=SystemClock.uptimeMillis(),next=Long.MAX_VALUE;
    for(Map.Entry<ImageView,String> e:new ArrayList<>(targets.entrySet())){
      ImageView v=e.getKey();String hash=e.getValue();
      if(!root.hasWindowFocus()||!v.isAttachedToWindow()||!v.isShown()||!v.getGlobalVisibleRect(new Rect()))continue;
      Cached c=cached(hash);
      if(c!=null){apply(v,c.url);if(c.url.isEmpty())next=Math.min(next,now+Math.max(1,c.expires-SystemClock.elapsedRealtime()));continue;}
      ImageRetry.State state=retries.get(hash);if(state==null){state=new ImageRetry.State();retries.put(hash,state);}final ImageRetry.State retry=state;
      if(running.contains(hash))continue;
      if(!retry.ready(now)){next=Math.min(next,retry.due);continue;}
      if(running.size()>=2)continue;
      running.add(hash);retry.start();
      workers.submit(()->{
        String url=null;Throwable failure=null;
        try{url=api.call("/download-cover/"+hash.substring(2)+"?downloader_id="+hash.substring(0,1),null).optString("poster","");}catch(Exception error){failure=error;}
        final String result=url;
        final Throwable error=failure;
        host.runOnUiThread(()->{
          running.remove(hash);if(closed)return;
          boolean retrying=result==null&&retry.fail(error,SystemClock.uptimeMillis());
          if(result!=null){cache.put(hash,new Cached(result,SystemClock.elapsedRealtime()));retries.remove(hash);}
          for(Map.Entry<ImageView,String> target:new ArrayList<>(targets.entrySet()))if(hash.equals(target.getValue())){
            ImageView image=target.getKey();
            if(result!=null)apply(image,result);
            else {image.setImageResource(android.R.drawable.ic_popup_sync);image.setContentDescription(retrying?"封面查询失败，稍后自动重试；点按立即重试":"封面暂不可用，点按重试");image.setOnClickListener(clicked->retry(hash));}
          }
          schedule();
        });
      });
    }
    if(next!=Long.MAX_VALUE)main.postDelayed(wake,Math.max(1,next-SystemClock.uptimeMillis()));
  }
  void close(){closed=true;main.removeCallbacks(wake);if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnPreDrawListener(this);workers.shutdownNow();targets.clear();cache.clear();retries.clear();}
}

