package com.cloudcoco.mteam;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.view.animation.DecelerateInterpolator;

/** Finger-tracked page snapshots. Preparing a preview must not mutate navigation or start requests. */
public final class InteractivePager {
  public interface Host {
    ViewGroup container();
    int currentPage();
    int pageCount();
    /** A detached real page or an independently rendered local preview. Never reparent a live page. */
    View previewPage(int page);
    void commitPage(int page);
    /** Dispatch ACTION_CANCEL to the previous child target when horizontal paging wins. */
    void cancelChildTouch(MotionEvent event);
  }

  private final Host host;
  private ViewGroup container;
  private Bitmap outgoing,incoming;
  private Drawable overlay;
  private ValueAnimator settling;
  private Runnable pendingFrameCleanup;
  private VelocityTracker velocity;
  private float downX,downY,offset,slop,minFling;
  private int width,height,initial,target,direction;
  private boolean candidate,dragging,consumeRemainder;

  public InteractivePager(Host host){this.host=host;}

  /** Call before Activity.super.dispatchTouchEvent; false preserves normal child dispatch. */
  public boolean onTouchEvent(MotionEvent event,boolean eligible){
    int action=event.getActionMasked();
    if(action==MotionEvent.ACTION_DOWN){
      cancel();
      container=host.container();
      if(!eligible||container==null||container.getWidth()<=0||container.getHeight()<=0)return false;
      int[] position=new int[2];container.getLocationOnScreen(position);
      if(event.getRawX()<position[0]||event.getRawX()>=position[0]+container.getWidth()
          ||event.getRawY()<position[1]||event.getRawY()>=position[1]+container.getHeight())return false;
      ViewConfiguration configuration=ViewConfiguration.get(container.getContext());
      slop=configuration.getScaledTouchSlop()*1.5f;
      minFling=Math.max(configuration.getScaledMinimumFlingVelocity(),600*container.getResources().getDisplayMetrics().density);
      downX=event.getX();downY=event.getY();initial=host.currentPage();
      candidate=true;velocity=VelocityTracker.obtain();velocity.addMovement(event);return false;
    }
    if(consumeRemainder){
      if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)consumeRemainder=false;
      return true;
    }
    if(!candidate&&!dragging)return false;
    if(velocity!=null)velocity.addMovement(event);
    if(action==MotionEvent.ACTION_POINTER_DOWN||event.getPointerCount()>1||!eligible
        ||container!=host.container()||initial!=host.currentPage()){
      boolean owned=dragging;candidate=false;recycleVelocity();
      if(owned){settle(false);consumeRemainder=action!=MotionEvent.ACTION_UP&&action!=MotionEvent.ACTION_CANCEL;}
      return owned;
    }
    float dx=event.getX()-downX,dy=event.getY()-downY;
    if(action==MotionEvent.ACTION_MOVE){
      if(!dragging){
        if(Math.abs(dy)>slop&&Math.abs(dy)>=Math.abs(dx)*.8f){candidate=false;recycleVelocity();return false;}
        if(Math.abs(dx)<=slop||Math.abs(dx)<=Math.abs(dy)*1.4f)return false;
        if(!begin(dx)){candidate=false;recycleVelocity();return false;}
        MotionEvent cancelled=MotionEvent.obtain(event);cancelled.setAction(MotionEvent.ACTION_CANCEL);
        try{host.cancelChildTouch(cancelled);}finally{cancelled.recycle();}
      }
      drag(dx);return true;
    }
    if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
      candidate=false;
      if(!dragging){recycleVelocity();return false;}
      drag(dx);
      float speed=0;
      if(velocity!=null){velocity.computeCurrentVelocity(1000);speed=velocity.getXVelocity();}
      // A deliberate reverse fling aborts even after a long drag.
      boolean forwardFling=speed*(-direction)>=minFling&&Math.abs(offset)>slop;
      boolean reverseFling=speed*direction>=minFling;
      boolean commit=action==MotionEvent.ACTION_UP&&target>=0&&target<host.pageCount()
          &&!reverseFling&&(Math.abs(offset)>=width*.28f||forwardFling);
      recycleVelocity();settle(commit);return true;
    }
    return dragging;
  }

  private boolean begin(float dx){
    UiMotion.cancel(container);width=container.getWidth();height=container.getHeight();
    outgoing=capture(container,false);
    if(outgoing==null)return false;
    direction=0;
    if(!prepareDirection(dx<0?1:-1)){clearPictures();return false;}
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final int background=SuiteTheme.get(container.getContext()).bg;
    overlay=new Drawable(){
      public void draw(Canvas canvas){
        canvas.save();canvas.clipRect(0,0,width,height);canvas.drawColor(background);
        drawPage(canvas,outgoing,offset,paint);
        if(incoming!=null)drawPage(canvas,incoming,offset+direction*width,paint);
        canvas.restore();
      }
      public void setAlpha(int value){}
      public void setColorFilter(ColorFilter filter){}
      public int getOpacity(){return PixelFormat.OPAQUE;}
    };
    overlay.setBounds(0,0,width,height);container.getOverlay().add(overlay);dragging=true;
    drag(dx);return true;
  }

  private void drawPage(Canvas canvas,Bitmap bitmap,float x,Paint paint){
    if(bitmap==null||bitmap.isRecycled())return;
    canvas.drawBitmap(bitmap,null,new RectF(x,0,x+width,height),paint);
  }

  private boolean prepareDirection(int nextDirection){
    int next=initial+nextDirection;
    Bitmap preview=null;
    if(next>=0&&next<host.pageCount()){
      View page=host.previewPage(next);
      if(page==null||page==container||page.getParent()!=null)return false;
      preview=capture(page,true);
      if(preview==null)return false;
    }
    if(incoming!=null)incoming.recycle();
    incoming=preview;direction=nextDirection;target=next;return true;
  }

  private void drag(float dx){
    int desired=dx<0?1:-1;
    if(dx!=0&&desired!=direction&&!prepareDirection(desired)){offset=0;if(overlay!=null)overlay.invalidateSelf();return;}
    boolean boundary=target<0||target>=host.pageCount();
    offset=boundary?Math.signum(dx)*Math.min(width*.12f,Math.abs(dx)*.22f):Math.max(-width,Math.min(width,dx));
    if(overlay!=null)overlay.invalidateSelf();
  }

  private Bitmap capture(View view,boolean detached){
    Bitmap bitmap=null;
    try{
      if(detached){view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));view.layout(0,0,width,height);}
      float scale=Math.min(1f,(float)Math.sqrt(1600000d/(width*(double)height)));
      bitmap=Bitmap.createBitmap(Math.max(1,Math.round(width*scale)),Math.max(1,Math.round(height*scale)),Bitmap.Config.ARGB_8888);
      Canvas canvas=new Canvas(bitmap);canvas.drawColor(SuiteTheme.get(view.getContext()).bg);canvas.scale(scale,scale);view.draw(canvas);return bitmap;
    }catch(OutOfMemoryError ignored){if(bitmap!=null)bitmap.recycle();return null;}
  }

  private void settle(boolean commit){
    dragging=false;candidate=false;
    final int destination=target;
    float end=commit?-direction*width:0;
    if(container==null||!container.isAttachedToWindow()||!UiMotion.enabled(container)){
      finish(commit,destination);return;
    }
    ValueAnimator animator=ValueAnimator.ofFloat(offset,end);settling=animator;
    animator.setDuration(Math.max(100,Math.round(220*Math.abs(end-offset)/width)));
    animator.setInterpolator(new DecelerateInterpolator());
    animator.addUpdateListener(value->{offset=(float)value.getAnimatedValue();if(overlay!=null)overlay.invalidateSelf();});
    animator.addListener(new AnimatorListenerAdapter(){
      boolean cancelled;
      public void onAnimationCancel(Animator animation){cancelled=true;}
      public void onAnimationEnd(Animator animation){if(settling==animation){settling=null;finish(commit&&!cancelled,destination);}}
    });animator.start();
  }

  private void finish(boolean commit,int destination){
    // Keep the opaque final frame over the old page until the committed view has been laid out.
    if(commit&&container==host.container()&&initial==host.currentPage()){
      try{UiMotion.runWithoutAnimation(()->host.commitPage(destination));}
      catch(RuntimeException error){clearPictures();throw error;}
      final ViewGroup finishedContainer=container;
      final Drawable finishedOverlay=overlay;
      final Bitmap old=outgoing,next=incoming;
      overlay=null;outgoing=null;incoming=null;
      final ViewTreeObserver.OnPreDrawListener[] listener=new ViewTreeObserver.OnPreDrawListener[1];
      Runnable cleanup=()->{
        if(finishedContainer.getViewTreeObserver().isAlive())finishedContainer.getViewTreeObserver().removeOnPreDrawListener(listener[0]);
        finishedContainer.getOverlay().remove(finishedOverlay);
        if(old!=null&&!old.isRecycled())old.recycle();if(next!=null&&!next.isRecycled())next.recycle();
      };
      pendingFrameCleanup=cleanup;
      listener[0]=new ViewTreeObserver.OnPreDrawListener(){
        public boolean onPreDraw(){
          cleanup.run();if(pendingFrameCleanup==cleanup)pendingFrameCleanup=null;return true;
        }
      };
      finishedContainer.getViewTreeObserver().addOnPreDrawListener(listener[0]);
      finishedContainer.requestLayout();finishedContainer.invalidate();
    }else clearPictures();
    offset=0;
  }

  /** Lifecycle/navigation teardown: aborts rather than committing an interrupted drag. */
  public void cancel(){
    candidate=false;dragging=false;consumeRemainder=false;recycleVelocity();
    if(settling!=null){ValueAnimator previous=settling;settling=null;previous.cancel();}
    if(pendingFrameCleanup!=null){pendingFrameCleanup.run();pendingFrameCleanup=null;}
    clearPictures();offset=0;
  }
  private void recycleVelocity(){if(velocity!=null){velocity.recycle();velocity=null;}}
  private void clearPictures(){
    if(overlay!=null&&container!=null)container.getOverlay().remove(overlay);overlay=null;
    if(outgoing!=null&&!outgoing.isRecycled())outgoing.recycle();outgoing=null;
    if(incoming!=null&&!incoming.isRecycled())incoming.recycle();incoming=null;
  }
}
