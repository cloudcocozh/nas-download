package com.cloudcoco.mteam;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.DecelerateInterpolator;
import java.util.WeakHashMap;

/** Short user-driven transitions. Retains the actual page and its scroll position. */
public final class UiMotion {
  private static final WeakHashMap<ViewGroup,ValueAnimator> running=new WeakHashMap<>();
  private static int suppressed;
  private UiMotion(){}
  public static void cancel(ViewGroup container){ValueAnimator previous=running.remove(container);if(previous!=null)previous.cancel();}
  public static void runWithoutAnimation(Runnable change){suppressed++;try{change.run();}finally{suppressed--;}}
  static boolean enabled(View view){AccessibilityManager a=(AccessibilityManager)view.getContext().getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);return !view.getContext().getSharedPreferences(SuiteTheme.PREFS,0).getBoolean("reduce_motion",false)&&ValueAnimator.areAnimatorsEnabled()&&(a==null||!a.isTouchExplorationEnabled());}
  public static void swap(ViewGroup container,Runnable change,int direction){
    if(container==null){change.run();return;}
    cancel(container);
    int w=container.getWidth(),h=container.getHeight();
    if(suppressed>0||container.getChildCount()==0||w<=0||h<=0||!enabled(container)){change.run();return;}
    Bitmap captured=null;
    try{float scale=Math.min(1f,(float)Math.sqrt(1600000d/(w*(double)h)));captured=Bitmap.createBitmap(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(captured);canvas.scale(scale,scale);container.draw(canvas);}catch(OutOfMemoryError ignored){if(captured!=null)captured.recycle();captured=null;}
    change.run();
    if(captured==null||container.getChildCount()==0){if(captured!=null)captured.recycle();return;}
    final Bitmap bitmap=captured;final View incoming=container.getChildAt(0);final int sign=direction<0?-1:1;final float distance=direction==0?w*.07f:w;
    final float[] progress={0};final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    Drawable outgoing=new Drawable(){public void draw(Canvas c){c.save();c.clipRect(0,0,w,h);c.translate(-sign*distance*progress[0],0);c.drawBitmap(bitmap,null,new Rect(0,0,w,h),paint);c.restore();}public void setAlpha(int alpha){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return PixelFormat.TRANSLUCENT;}};
    outgoing.setBounds(0,0,w,h);container.getOverlay().add(outgoing);incoming.setTranslationX(sign*distance);incoming.setAlpha(1);
    ValueAnimator animator=ValueAnimator.ofFloat(0,1);running.put(container,animator);animator.setDuration(direction==0?150:210);animator.setInterpolator(new DecelerateInterpolator());
    animator.addUpdateListener(a->{progress[0]=(float)a.getAnimatedValue();incoming.setTranslationX(sign*distance*(1-progress[0]));outgoing.invalidateSelf();});
    animator.addListener(new AnimatorListenerAdapter(){public void onAnimationEnd(Animator a){incoming.setTranslationX(0);incoming.setAlpha(1);container.getOverlay().remove(outgoing);if(!bitmap.isRecycled())bitmap.recycle();if(running.get(container)==a)running.remove(container);}});animator.start();
  }
  public static void enter(View view){if(view==null||!enabled(view))return;view.animate().cancel();view.setAlpha(.5f);view.setTranslationY(8*view.getResources().getDisplayMetrics().density);view.animate().alpha(1).translationY(0).setDuration(150).setInterpolator(new DecelerateInterpolator()).start();}
}
