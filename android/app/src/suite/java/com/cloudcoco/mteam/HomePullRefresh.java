package com.cloudcoco.mteam;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/** A pull starts only on a fresh downward gesture at the very top of the home list. */
final class HomePullRefresh extends FrameLayout {
  private static final int TRIGGER_DP=144;
  private enum State { IDLE, PULL, READY, BUSY, RESULT }
  private final ScrollView scroll;
  private final HomeOverview overview;
  private final SuiteTheme.Palette palette;
  private final LinearLayout hint;
  private final TextView label;
  private final View glyph;
  private final float density, trigger;
  private final int slop;
  private final boolean motion;
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path wave=new Path();
  private final Runnable hide=this::collapse;
  private State state=State.IDLE;
  private boolean candidate,dragging,ticked;
  private float startX,startY,reveal,progress;
  private ValueAnimator animator;
  private long started;

  HomePullRefresh(Context c,ScrollView content,HomeOverview home){
    super(c);
    scroll=content;
    overview=home;
    palette=SuiteTheme.get(c);
    density=getResources().getDisplayMetrics().density;
    trigger=TRIGGER_DP*density;
    slop=ViewConfiguration.get(c).getScaledTouchSlop();
    motion=ValueAnimator.areAnimatorsEnabled()&&!c.getSharedPreferences(SuiteTheme.PREFS,0).getBoolean("reduce_motion",false);
    setWillNotDraw(false);
    scroll.setOverScrollMode(OVER_SCROLL_NEVER);
    addView(scroll,new LayoutParams(-1,-1));
    hint=Studio.row(c);
    hint.setGravity(Gravity.CENTER);
    hint.setVisibility(INVISIBLE);
    glyph=new View(c){
      @Override protected void onDraw(Canvas canvas){drawGlyph(canvas);}
    };
    hint.addView(glyph,new LinearLayout.LayoutParams(dp(26),dp(26)));
    label=Studio.label(c,"下拉刷新",14,palette.accent,true);
    label.setPadding(dp(9),0,0,0);
    label.setTag("home-pull-label");
    label.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
    hint.addView(label);
    addView(hint,new LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
  }

  private int dp(int value){return Math.round(value*density);}

  @Override public boolean onInterceptTouchEvent(MotionEvent e){
    switch(e.getActionMasked()){
      case MotionEvent.ACTION_DOWN:
        candidate=state==State.IDLE&&!scroll.canScrollVertically(-1);
        startX=e.getX();startY=e.getY();ticked=false;
        break;
      case MotionEvent.ACTION_MOVE:
        if(!candidate)break;
        float dy=e.getY()-startY,dx=Math.abs(e.getX()-startX);
        if(e.getPointerCount()!=1||scroll.canScrollVertically(-1)||dy < -slop||dx>slop&&dx>=dy){
          candidate=false;
        }else if(dy>slop&&dy>dx*1.25f){
          candidate=false;
          dragging=true;
          drag(dy);
          return true; // Android cancels the pressed card, including its tap target.
        }
        break;
      case MotionEvent.ACTION_POINTER_DOWN:
      case MotionEvent.ACTION_CANCEL:
      case MotionEvent.ACTION_UP:
        candidate=false;
        break;
    }
    return false;
  }

  @Override public boolean onTouchEvent(MotionEvent e){
    if(!dragging)return false;
    switch(e.getActionMasked()){
      case MotionEvent.ACTION_MOVE:drag(e.getY()-startY);break;
      case MotionEvent.ACTION_UP:
        dragging=false;
        if(state==State.READY&&e.getY()-startY-slop>=trigger)begin();
        else collapse();
        break;
      case MotionEvent.ACTION_POINTER_DOWN:
      case MotionEvent.ACTION_CANCEL:
        dragging=false;
        collapse();
        break;
    }
    return true;
  }

  private void drag(float dy){
    float distance=Math.max(0,dy-slop);
    progress=Math.min(1,distance/trigger);
    boolean ready=distance>=trigger;
    State next=ready?State.READY:State.PULL;
    if(state!=next){
      state=next;
      label.setText(ready?"松开刷新":"下拉刷新");
      label.setTextColor(palette.accent);
      if(ready&&!ticked){
        ticked=true;
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
      }
    }
    // Resistance increases after arming. Reversing the gesture always disarms it.
    float extra=Math.max(0,distance-trigger);
    position(76*density*progress+24*density*extra/(extra+trigger));
  }

  private void begin(){
    state=State.BUSY;
    started=SystemClock.uptimeMillis();
    label.setText("正在刷新…");
    animateTo(dp(54));
    overview.pullRefresh(this::complete);
  }
  private void complete(HomeOverview.ReadResult result){
    if(state!=State.BUSY)return;
    state=State.RESULT;
    label.setText(result.text);
    label.setTextColor(result==HomeOverview.ReadResult.OK?palette.success:palette.danger);
    glyph.invalidate();
    postDelayed(hide,result==HomeOverview.ReadResult.OK?650:1500);
  }
  private void collapse(){animateTo(0);}
  private void animateTo(float end){
    if(animator!=null)animator.cancel();
    if(!motion||reveal==end){position(end);return;}
    animator=ValueAnimator.ofFloat(reveal,end);
    animator.setDuration(end==0?230:160);
    animator.setInterpolator(new DecelerateInterpolator());
    animator.addUpdateListener(a->position((Float)a.getAnimatedValue()));
    animator.start();
  }
  private void position(float amount){
    reveal=amount;
    scroll.setTranslationY(amount);
    if(amount<=0&&!dragging)state=State.IDLE;
    hint.setVisibility(amount>0?VISIBLE:INVISIBLE);
    hint.setTranslationY((amount-hint.getHeight())*.5f);
    hint.setAlpha(Math.min(1,Math.max(0,(amount/density-10)/26)));
    glyph.invalidate();
    invalidate();
  }
  void resetPull(){
    removeCallbacks(hide);
    if(animator!=null)animator.cancel();
    dragging=candidate=false;
    position(0);
  }
  @Override protected void onDetachedFromWindow(){resetPull();super.onDetachedFromWindow();}

  @Override protected void onDraw(Canvas c){
    if(reveal<=0)return;
    float w=getWidth();
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(palette.accent);
    // Two soft arcs stretch with the drag and recede just above the device card.
    for(int i=0;i<2;i++){
      float side=reveal*(i==0?.33f:.15f);
      wave.rewind();
      wave.moveTo(0,0);wave.lineTo(w,0);wave.lineTo(w,side);
      wave.cubicTo(.70f*w,1.18f*reveal,.30f*w,1.18f*reveal,0,side);
      wave.close();
      paint.setAlpha(palette.dark?20:14);
      c.drawPath(wave,paint);
    }
  }

  private void drawGlyph(Canvas c){
    c.save();
    c.translate(glyph.getWidth()/2f,glyph.getHeight()/2f);
    c.scale(density,density);
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(1.9f);
    paint.setStrokeCap(Paint.Cap.ROUND);
    int color=label.getCurrentTextColor();
    paint.setColor(color);paint.setAlpha(50);
    c.drawCircle(0,0,10,paint);
    paint.setColor(color);
    if(state==State.BUSY){
      float angle=motion?(SystemClock.uptimeMillis()-started)%850*360f/850:-90;
      c.drawArc(-10,-10,10,10,angle,250,false,paint);
      if(motion)glyph.postInvalidateOnAnimation();
    }else if(state==State.RESULT){
      c.drawCircle(0,0,10,paint);
      if(color==palette.success){
        c.drawLine(-4,0,-1,3,paint);c.drawLine(-1,3,5,-3,paint);
      }else{
        c.drawLine(0,-4,0,1,paint);c.drawPoint(0,4,paint);
      }
    }else{
      c.drawArc(-10,-10,10,10,-90,360*progress,false,paint);
      if(state==State.READY)c.rotate(180);
      c.drawLine(0,-4,0,4,paint);c.drawLine(-3.6f,.5f,0,4,paint);c.drawLine(0,4,3.6f,.5f,paint);
    }
    c.restore();
  }
}
