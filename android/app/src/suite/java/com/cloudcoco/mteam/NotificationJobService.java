package com.cloudcoco.mteam;

import android.app.job.*;
import java.util.concurrent.*;

/** Android schedules these optional checks; this is not a continuous foreground poller. */
public final class NotificationJobService extends JobService {
  private ExecutorService worker;private Future<?> task;private volatile int generation;
  @Override public boolean onStartJob(JobParameters params){
    final int current=++generation;final ExecutorService local=Executors.newSingleThreadExecutor();worker=local;task=local.submit(()->{
      try{SuiteNotifications.poll(getApplicationContext(),()->current==generation);}catch(Exception ignored){}
      finally{if(current==generation)jobFinished(params,false);local.shutdown();}
    });return true;
  }
  @Override public boolean onStopJob(JobParameters params){generation++;if(task!=null)task.cancel(true);if(worker!=null)worker.shutdownNow();return false;}
  @Override public void onDestroy(){generation++;if(task!=null)task.cancel(true);if(worker!=null)worker.shutdownNow();super.onDestroy();}
}
