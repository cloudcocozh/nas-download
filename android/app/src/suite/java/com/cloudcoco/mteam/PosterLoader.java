package com.cloudcoco.mteam;

import android.graphics.*;
import android.os.*;
import android.util.LruCache;
import android.view.*;
import android.widget.ImageView;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;

/** Four visible images at a time, no offscreen queue and no silently discarded work. */
final class PosterLoader implements ViewTreeObserver.OnPreDrawListener {
  private final View root;
  private final OkHttpClient client;
  private final ImageDiskCache disk;
  private final LruCache<String, Bitmap> memory;
  private final WeakHashMap<ImageView, Target> targets = new WeakHashMap<>();
  private final Map<String, Job> jobs = new HashMap<>();
  private final ExecutorService workers = Executors.newFixedThreadPool(4);
  private final Handler main = new Handler(Looper.getMainLooper());
  private boolean closed;
  private final Runnable wake=this::schedule;
  private static final Set<PosterLoader> INSTANCES=Collections.newSetFromMap(new WeakHashMap<>());
  static void clearMemory(){for(PosterLoader loader:new ArrayList<>(INSTANCES)){loader.memory.evictAll();for(Job job:loader.jobs.values()){job.cancel();job.target.retry.cancel();}loader.jobs.clear();loader.retryFailed();}}
  private static final class Target {
    final String origin, url, key; CharSequence description; boolean loaded, failed;
    final ImageRetry.State retry=new ImageRetry.State();
    Target(String origin, String url) { this.origin=origin; this.url=url; key=origin+"\n"+url; }
  }
  private final class Job {
    final Target target; final OkHttpClient transport; Future<?> future;
    Job(Target target) { this.target=target; transport=client.newBuilder().dispatcher(new Dispatcher()).build(); }
    void cancel() { transport.dispatcher().cancelAll(); if(future!=null)future.cancel(true); }
  }
  PosterLoader(View root, OkHttpClient client, ImageDiskCache disk, LruCache<String, Bitmap> memory) {
    INSTANCES.add(this);
    this.root=root; this.client=client; this.disk=disk; this.memory=memory;
    root.getViewTreeObserver().addOnPreDrawListener(this);
  }
  void unbind(ImageView view) {targets.remove(view);view.setOnClickListener(null);view.setClickable(false);}
  void bind(ImageView view, String origin, String url) {
    unbind(view);
    if (closed || !TransportPolicy.richImageUrl(origin,url)) return;
    Target target=new Target(origin,url); target.description=view.getContentDescription(); targets.put(view,target);
    Bitmap bitmap=memory.get(target.key);
    if(bitmap!=null){view.setImageBitmap(bitmap);target.loaded=true;}
    root.postInvalidateOnAnimation();
  }
  private boolean visible(ImageView view) {
    return root.hasWindowFocus() && view.isAttachedToWindow() && view.isShown() && view.getGlobalVisibleRect(new Rect());
  }
  void retryFailed(){for(Map.Entry<ImageView,Target> e:targets.entrySet()){Target t=e.getValue();if(!t.loaded&&!jobs.containsKey(t.key)){t.failed=false;t.retry.reset();e.getKey().setOnClickListener(null);e.getKey().setClickable(false);}}schedule();}
  @Override public boolean onPreDraw() { schedule(); return true; }
  private void schedule() {
    if(closed)return;
    main.removeCallbacks(wake);long now=SystemClock.uptimeMillis(),next=Long.MAX_VALUE;
    LinkedHashMap<String,Target> visible=new LinkedHashMap<>();
    // Screen order means topmost visible rows win, independent of the weak map's iteration order.
    ArrayList<ImageView> views=new ArrayList<>(targets.keySet());
    views.sort(Comparator.comparingInt(v->{int[] xy=new int[2];v.getLocationOnScreen(xy);return xy[1];}));
    for(ImageView view:views){Target t=targets.get(view);if(t!=null&&!t.loaded&&!t.failed&&visible(view))visible.putIfAbsent(t.key,t);}
    Iterator<Map.Entry<String,Job>> it=jobs.entrySet().iterator();
    while(it.hasNext()){Map.Entry<String,Job> entry=it.next();if(!visible.containsKey(entry.getKey())){entry.getValue().cancel();entry.getValue().target.retry.cancel();it.remove();}}
    for(Target target:visible.values()) {
      if(jobs.containsKey(target.key))continue;
      if(!target.retry.ready(now)){next=Math.min(next,target.retry.due);continue;}
      if(jobs.size()>=4)continue;
      target.retry.start();
      Job job=new Job(target);jobs.put(target.key,job);
      job.future=workers.submit(()->{
        Bitmap bitmap=null;Throwable failure=null;
        try {
          SecureImageLoader.ImageData data=SecureImageLoader.load(job.transport,target.origin,target.url,disk);
          BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
          BitmapFactory.decodeByteArray(data.bytes,0,data.bytes.length,options);
          options.inSampleSize=1;
          while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>900)options.inSampleSize*=2;
          options.inJustDecodeBounds=false;
          if(!Thread.currentThread().isInterrupted())bitmap=BitmapFactory.decodeByteArray(data.bytes,0,data.bytes.length,options);
        }catch(Exception|OutOfMemoryError e) {failure=e;}
        if(bitmap==null&&failure==null&&!Thread.currentThread().isInterrupted())disk.invalidate(target.origin,target.url);
        final Bitmap ready=bitmap;
        final Throwable error=failure;
        main.post(()->{
          if(closed||jobs.get(target.key)!=job)return;
          jobs.remove(target.key);
          if(ready!=null)memory.put(target.key,ready);
          boolean retrying=ready==null&&target.retry.fail(error,SystemClock.uptimeMillis());
          for(Map.Entry<ImageView,Target> entry:targets.entrySet()){
            if(!entry.getValue().key.equals(target.key))continue;
            ImageView view=entry.getKey();Target t=entry.getValue();
            if(ready!=null){view.setImageBitmap(ready);t.loaded=true;view.setContentDescription(t.description);view.setOnClickListener(null);view.setClickable(false);}
            else {t.retry.copyFrom(target.retry);t.failed=!retrying;view.setImageResource(android.R.drawable.ic_popup_sync);view.setContentDescription(retrying?"图片加载失败，稍后自动重试；点按立即重试":"图片加载失败，点按重试");view.setOnClickListener(v->{t.failed=false;t.retry.reset();view.setOnClickListener(null);view.setClickable(false);schedule();});}
          }
          schedule();
        });
      });
    }
    if(next!=Long.MAX_VALUE)main.postDelayed(wake,Math.max(1,next-SystemClock.uptimeMillis()));
  }
  void close() {
    closed=true;INSTANCES.remove(this);main.removeCallbacks(wake);
    if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnPreDrawListener(this);
    for(Job job:jobs.values())job.cancel();jobs.clear();targets.clear();workers.shutdownNow();
  }
}
