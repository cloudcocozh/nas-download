package com.cloudcoco.mteam;
import android.content.Context;
import java.io.File;
/** Only known image caches. Never clears accounts, sessions, receipts or search history. */
public final class ImageCacheTools {
 private ImageCacheTools(){}
 public static long size(Context c){long n=ImageDiskCache.shared(c).size();File[] files=new File(c.getCacheDir(),"nastool_posters_v1").listFiles();if(files!=null)for(File f:files)if(f.isFile())n+=f.length();return n;}
 public static void clear(Context c){ImageDiskCache.shared(c).clear();com.nastool.mobile.ImageLoader.clearMemory();File[] files=new File(c.getCacheDir(),"nastool_posters_v1").listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();Runnable clear=PosterLoader::clearMemory;if(android.os.Looper.myLooper()==android.os.Looper.getMainLooper())clear.run();else new android.os.Handler(android.os.Looper.getMainLooper()).post(clear);}
}
