package com.cloudcoco.mteam;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import static com.cloudcoco.mteam.Studio.*;

/** Both pages remain measured. Only horizontal translations change during a gesture. */
final class HomeTransferPager extends FrameLayout {
  private final int slop,gap;
  private final boolean motion;
  private final View[] pages;
  private final View[] dots=new View[2];
  private final LinearLayout controls;
  private float x,y,position,origin;
  private boolean tracking,dragging;
  private int selected;
  private VelocityTracker velocity;
  private ValueAnimator animator;

  HomeTransferPager(Context c,View tasks,View downloaders){
    super(c);
    slop=ViewConfiguration.get(c).getScaledTouchSlop();
    gap=d(c,16);
    motion=ValueAnimator.areAnimatorsEnabled()&&!c.getSharedPreferences(SuiteTheme.PREFS,0).getBoolean("reduce_motion",false);
    setTag("home-transfer-pager");
    setMeasureAllChildren(true);
    pages=new View[]{tasks,downloaders};
    controls=row(c);
    controls.setLayoutDirection(LAYOUT_DIRECTION_LTR);
    for(int i=0;i<pages.length;i++){
      final int index=i;
      addView(pages[i],new LayoutParams(-1,-2));
      FrameLayout hit=new FrameLayout(c);
      hit.setTag("home-page-"+i);
      hit.setContentDescription(i==0?"正在下载，第 1 页，共 2 页":"下载器概览，第 2 页，共 2 页");
      hit.setFocusable(true);
      hit.setOnClickListener(v->select(index,true));
      View dot=dots[i]=new View(c);
      dot.setBackground(ReferenceUi.shape(c,blue(c),4));
      LayoutParams p=new LayoutParams(d(c,7),d(c,7),Gravity.CENTER_VERTICAL|(i==0?Gravity.RIGHT:Gravity.LEFT));
      p.setMargins(d(c,4),0,d(c,4),d(c,6));
      hit.addView(dot,p);
      controls.addView(hit,new LinearLayout.LayoutParams(d(c,32),d(c,32)));
    }
    select(0,false);
  }

  View controls(){return controls;}
  int page(){return selected;}

  @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
    super.onSizeChanged(w,h,oldW,oldH);
    move(position);
  }
  private void move(float value){
    position=Math.max(0,Math.min(1,value));
    for(int i=0;i<2;i++){
      float distance=i-position;
      pages[i].setTranslationX(distance*(getWidth()+gap));
      pages[i].setVisibility(Math.abs(distance)==1?INVISIBLE:VISIBLE);
      float weight=1-Math.abs(distance);
      dots[i].setAlpha(.28f+.72f*weight);
      dots[i].setScaleX(.78f+.22f*weight);
      dots[i].setScaleY(.78f+.22f*weight);
    }
  }

  void select(int page,boolean animate){
    if(animator!=null)animator.cancel();
    selected=page==1?1:0;
    for(int i=0;i<2;i++){
      controls.getChildAt(i).setSelected(i==selected);
      pages[i].setImportantForAccessibility(i==selected?IMPORTANT_FOR_ACCESSIBILITY_AUTO:IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    if(!animate||!motion||selected==position){move(selected);return;}
    animator=ValueAnimator.ofFloat(position,selected);
    animator.setDuration(140+Math.round(100*Math.abs(selected-position)));
    animator.setInterpolator(new DecelerateInterpolator());
    animator.addUpdateListener(a->move((Float)a.getAnimatedValue()));
    animator.start();
  }

  private void drag(MotionEvent e){
    move(origin+(x-e.getX())/(getWidth()+gap));
  }
  private boolean claim(MotionEvent e){
    if(!tracking||e.getPointerCount()!=1)return false;
    float dx=Math.abs(e.getX()-x),dy=Math.abs(e.getY()-y);
    if(dy>slop&&dy>=dx){tracking=false;return false;}
    if(dx<=slop||dx<=dy)return false;
    dragging=true;
    getParent().requestDisallowInterceptTouchEvent(true);
    drag(e);
    return true;
  }
  @Override public boolean dispatchTouchEvent(MotionEvent e){
    int action=e.getActionMasked();
    if(action==MotionEvent.ACTION_DOWN){
      recycleVelocity();
      x=e.getX();y=e.getY();origin=position;
      tracking=true;dragging=false;
      velocity=VelocityTracker.obtain();
    }
    if(velocity!=null)velocity.addMovement(e);
    if(action==MotionEvent.ACTION_POINTER_DOWN){
      tracking=false;
      if(dragging){dragging=false;select(selected,true);}
    }
    boolean handled=super.dispatchTouchEvent(e);
    if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP){
      tracking=dragging=false;
      recycleVelocity();
    }
    return handled;
  }
  @Override public boolean onInterceptTouchEvent(MotionEvent e){
    if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&animator!=null&&animator.isRunning()){
      animator.cancel();
      return true;
    }
    return dragging||e.getActionMasked()==MotionEvent.ACTION_MOVE&&claim(e);
  }
  @Override public boolean onTouchEvent(MotionEvent e){
    switch(e.getActionMasked()){
      case MotionEvent.ACTION_MOVE:
        if(dragging)drag(e);else claim(e);
        break;
      case MotionEvent.ACTION_UP:
        int target=selected;
        if(dragging){
          drag(e);
          velocity.computeCurrentVelocity(1000);
          float vx=velocity.getXVelocity(),dx=e.getX()-x;
          if(Math.abs(vx)>d(getContext(),550)&&Math.abs(dx)>slop*2)target=vx<0?1:0;
          else if(Math.abs(dx)>getWidth()*.24f)target=dx<0?1:0;
          else target=Math.round(position);
        }
        select(target,true);
        break;
      case MotionEvent.ACTION_CANCEL:select(selected,true);break;
    }
    return true;
  }

  private void recycleVelocity(){
    if(velocity!=null){velocity.recycle();velocity=null;}
  }
  @Override protected void onDetachedFromWindow(){
    recycleVelocity();select(selected,false);
    super.onDetachedFromWindow();
  }

  /** Let the pager claim a horizontal swipe before ScrollView sees a small vertical drift. */
  static final class ScrollHost extends ScrollView {
    private float startX,startY;
    ScrollHost(Context c){super(c);}
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
      if(e.getActionMasked()==MotionEvent.ACTION_DOWN){startX=e.getX();startY=e.getY();}
      if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&Math.abs(e.getX()-startX)>Math.abs(e.getY()-startY))return false;
      return super.onInterceptTouchEvent(e);
    }
  }
}
