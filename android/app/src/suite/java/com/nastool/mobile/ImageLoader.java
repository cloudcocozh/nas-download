package com.nastool.mobile;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.util.LruCache;
import android.view.*;
import android.widget.ImageView;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import com.cloudcoco.mteam.ImageRetry;
/** Visible-only native search thumbnails. Each failed image has its own explicit retry. */
public final class ImageLoader {
 private static final Set<ImageLoader> INSTANCES=Collections.newSetFromMap(new WeakHashMap<>());
 private final LruCache<String,Bitmap> memory=new LruCache<String,Bitmap>(16*1024){protected int sizeOf(String k,Bitmap b){return Math.max(1,b.getByteCount()/1024);}};
 private final ExecutorService executor=Executors.newFixedThreadPool(3);
 private final Handler main=new Handler(Looper.getMainLooper());private final File cacheDir;
 private final View root;private final ViewTreeObserver.OnPreDrawListener redraw=()->{schedule();return true;};
 private final WeakHashMap<View,ViewTreeObserver.OnPreDrawListener> windows=new WeakHashMap<>();
 private final WeakHashMap<ImageView,Target> targets=new WeakHashMap<>();private int active;private volatile long generation;private boolean closed;
 private final Runnable wake=this::schedule;
 private static final class Target{final String url;boolean loaded,failed,pending;View.OnAttachStateChangeListener attachment;final ImageRetry.State retry=new ImageRetry.State();Target(String u){url=u;}}
 ImageLoader(Context context){root=((android.app.Activity)context).getWindow().getDecorView();root.getViewTreeObserver().addOnPreDrawListener(redraw);cacheDir=new File(context.getCacheDir(),"nastool_posters_v1");synchronized(INSTANCES){INSTANCES.add(this);}}
 public static void clearMemory(){synchronized(INSTANCES){for(ImageLoader l:INSTANCES){synchronized(l){l.generation++;l.memory.evictAll();}}}}
 void load(String url,ImageView view){Target old=targets.remove(view);if(old!=null&&old.attachment!=null)view.removeOnAttachStateChangeListener(old.attachment);view.setOnClickListener(null);view.setClickable(false);view.setTag(url);if(url==null||url.trim().isEmpty()||closed)return;
  Target t=new Target(url);targets.put(view,t);Bitmap cached=memory.get(url);if(cached!=null){view.setImageBitmap(cached);t.loaded=true;return;}
  t.attachment=new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){watch(v.getRootView());main.post(wake);}public void onViewDetachedFromWindow(View v){}};view.addOnAttachStateChangeListener(t.attachment);
  if(view.isAttachedToWindow())watch(view.getRootView());root.postInvalidateOnAnimation();main.post(wake);
 }
 private void watch(View window){if(window==root||windows.containsKey(window)||closed)return;ViewTreeObserver.OnPreDrawListener listener=()->{schedule();return true;};windows.put(window,listener);window.getViewTreeObserver().addOnPreDrawListener(listener);}
 void retryFailed(){for(Map.Entry<ImageView,Target> e:targets.entrySet()){Target t=e.getValue();if(!t.loaded&&!t.pending){t.failed=false;t.retry.reset();e.getKey().setOnClickListener(null);e.getKey().setClickable(false);}}schedule();}
 private void schedule(){
  if(closed)return;
  main.removeCallbacks(wake);long now=SystemClock.uptimeMillis(),next=Long.MAX_VALUE;
  for(Map.Entry<ImageView,Target> entry:new ArrayList<>(targets.entrySet())){
   ImageView v=entry.getKey();Target t=entry.getValue();
   if(t.loaded||t.failed||t.pending||!v.hasWindowFocus()||!v.isAttachedToWindow()||!v.isShown()||!v.getGlobalVisibleRect(new Rect()))continue;
   if(!t.retry.ready(now)){next=Math.min(next,t.retry.due);continue;}
   if(active>=3)continue;
   t.pending=true;t.retry.start();active++;final long token=generation;
   executor.execute(()->{
    Bitmap bitmap=null;Throwable failure=null;try{bitmap=read(t.url,token);}catch(Exception|OutOfMemoryError error){failure=error;}
    final Bitmap ready=bitmap;final Throwable error=failure;
    main.post(()->{
     active--;t.pending=false;if(closed)return;
     if(token==generation&&ready!=null)memory.put(t.url,ready);
     if(targets.get(v)==t){
      if(token!=generation){t.retry.cancel();}
      else if(ready!=null){v.setImageBitmap(ready);t.loaded=true;v.setContentDescription("资源海报");v.setOnClickListener(null);v.setClickable(false);}
      else {boolean retrying=t.retry.fail(error,SystemClock.uptimeMillis());t.failed=!retrying;v.setImageResource(android.R.drawable.ic_popup_sync);v.setContentDescription(retrying?"图片加载失败，稍后自动重试；点按立即重试":"图片加载失败，点按重试");v.setOnClickListener(x->{t.failed=false;t.retry.reset();v.setOnClickListener(null);v.setClickable(false);schedule();});}
     }
     schedule();
    });
   });
  }
  if(next!=Long.MAX_VALUE)main.postDelayed(wake,Math.max(1,next-SystemClock.uptimeMillis()));
 }
 private Bitmap read(String raw,long token)throws Exception{
  String url=thumbnail(raw);File disk=new File(cacheDir,hash(url)+".img");byte[] bytes=null;
  if(disk.isFile()&&System.currentTimeMillis()-disk.lastModified()<30L*86400000&&disk.length()<=8000000){bytes=java.nio.file.Files.readAllBytes(disk.toPath());}
  if(bytes==null){HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(15000);c.setRequestProperty("User-Agent","NASTool-Mobile/2.5");String host=c.getURL().getHost();if("img.m-team.cc".equalsIgnoreCase(host)||"doubanio.com".equalsIgnoreCase(host)||host.toLowerCase(Locale.ROOT).endsWith(".doubanio.com"))c.setRequestProperty("Referer","https://kp.m-team.cc/");try{int status=c.getResponseCode();if(status<200||status>=300)throw new ImageRetry.HttpFailure(status);try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>8000000)throw new ImageRetry.Unavailable("image too large");out.write(buf,0,n);}bytes=out.toByteArray();}}finally{c.disconnect();}}
  BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>900)o.inSampleSize*=2;o.inJustDecodeBounds=false;Bitmap image=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
  synchronized(this){if(image==null&&token==generation)disk.delete();if(image!=null&&token==generation){cacheDir.mkdirs();try(FileOutputStream out=new FileOutputStream(disk)){out.write(bytes);}trim();}}return image;
 }
 static String thumbnail(String raw){try{URL u=new URL(raw);if("image.tmdb.org".equalsIgnoreCase(u.getHost()))return raw.replace("/t/p/original/","/t/p/w500/");}catch(Exception ignored){}return raw;}
 private void trim(){File[] files=cacheDir.listFiles();if(files==null)return;Arrays.sort(files,Comparator.comparingLong(File::lastModified));long size=0;for(File f:files)size+=f.length();for(File f:files){if(size<=32L*1024*1024)break;long n=f.length();if(f.delete())size-=n;}}
 void clearDisk(){synchronized(this){generation++;memory.evictAll();File[] files=cacheDir.listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();}}
 void close(){closed=true;main.removeCallbacks(wake);if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnPreDrawListener(redraw);for(Map.Entry<View,ViewTreeObserver.OnPreDrawListener> e:windows.entrySet())if(e.getKey().getViewTreeObserver().isAlive())e.getKey().getViewTreeObserver().removeOnPreDrawListener(e.getValue());windows.clear();for(Map.Entry<ImageView,Target> e:targets.entrySet())if(e.getValue().attachment!=null)e.getKey().removeOnAttachStateChangeListener(e.getValue().attachment);targets.clear();executor.shutdownNow();}
 private static String hash(String v)throws Exception{byte[] b=MessageDigest.getInstance("SHA-256").digest(v.getBytes("UTF-8"));StringBuilder out=new StringBuilder();for(byte x:b)out.append(String.format(Locale.ROOT,"%02x",x&255));return out.toString();}
}
