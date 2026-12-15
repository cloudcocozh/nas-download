package com.cloudcoco.mteam;

import android.content.Context;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.BooleanSupplier;

/** Gesture-only pagination: one next-page request per swipe/fling, no layout-driven fetch loop. */
final class PagingScrollView extends ScrollView {
  private Runnable refresh, next;
  private BooleanSupplier canRefresh, canNext;
  private TextView status;
  private CharSequence oldStatus;
  private float startX, startY;
  private boolean top, pulling, requested, userGesture, scrolling;
  private boolean paginationLoading, bottomPull;
  private float bottomStart;
  private final android.graphics.Paint hintPaint=new android.graphics.Paint(3);
  private final int refreshAction = View.generateViewId(), nextAction = View.generateViewId();
  PagingScrollView(Context context) { super(context); setFillViewport(true);setOverScrollMode(OVER_SCROLL_NEVER); }
  void loading(boolean active){paginationLoading=active;if(active)announceForAccessibility("正在加载");invalidate();}
  @Override protected void dispatchDraw(android.graphics.Canvas canvas){
    super.dispatchDraw(canvas);if(!paginationLoading)return;
    SuiteTheme.Palette p=SuiteTheme.get(getContext());float cx=getWidth()/2f,cy=getScrollY()+getHeight()-dp(23);
    hintPaint.setColor(p.surface);canvas.drawRoundRect(cx-dp(68),cy-dp(17),cx+dp(68),cy+dp(17),dp(17),dp(17),hintPaint);
    hintPaint.setColor(p.accent);hintPaint.setTextSize(dp(12));hintPaint.setTextAlign(android.graphics.Paint.Align.CENTER);canvas.drawText("正在加载…",cx,cy-(hintPaint.ascent()+hintPaint.descent())/2,hintPaint);
  }
  private void rebound(){bottomPull=false;if(getChildCount()>0){View child=getChildAt(0);child.animate().cancel();if(android.animation.ValueAnimator.areAnimatorsEnabled())child.animate().translationY(0).setDuration(200).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();else child.setTranslationY(0);}}
  void paging(Runnable refresh, Runnable next, BooleanSupplier canRefresh, BooleanSupplier canNext, TextView status) {
    this.refresh=refresh; this.next=next; this.canRefresh=canRefresh; this.canNext=canNext; this.status=status;
  }
  private float dp(int n) { return n*getResources().getDisplayMetrics().density; }
  private boolean bottom() { return getChildCount()>0 && getChildAt(0).getBottom()-getScrollY()-getHeight() <= dp(80); }
  private void more() {
    if (!requested && next!=null && canNext.getAsBoolean() && bottom()) { requested=true; next.run(); }
  }
  private void restoreHint() { if (pulling && status!=null) status.setText(oldStatus); pulling=false; }
  @Override public boolean dispatchTouchEvent(MotionEvent e) {
    int action=e.getActionMasked();
    if(action==MotionEvent.ACTION_DOWN) {
      rebound();
      restoreHint();startX=e.getX();startY=e.getY();top=!canScrollVertically(-1);requested=false;userGesture=true;
    }
    if(e.getPointerCount()>1) { restoreHint();top=false;userGesture=false; }
    float dy=e.getY()-startY;
    if(action==MotionEvent.ACTION_MOVE && userGesture && !pulling && dy<0 && Math.abs(dy)>Math.abs(e.getX()-startX) && !canScrollVertically(1) && getChildCount()>0){
      if(!bottomPull){bottomPull=true;bottomStart=e.getY();}
      getChildAt(0).animate().cancel();getChildAt(0).setTranslationY(-Math.min(dp(28),Math.max(0,(bottomStart-e.getY())*.28f)));
    }
    if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)rebound();
    if(action==MotionEvent.ACTION_MOVE && userGesture && top && canRefresh!=null && canRefresh.getAsBoolean()
        && dy>ViewConfiguration.get(getContext()).getScaledTouchSlop()*2 && dy>Math.abs(e.getX()-startX)) {
      if(!pulling) {
        oldStatus=status.getText();MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();pulling=true;
      }
      status.setText(dy>=dp(80)?"松开刷新":"下拉刷新");return true;
    }
    if(pulling && (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL)) {
      boolean run=action==MotionEvent.ACTION_UP && dy>=dp(80) && canRefresh.getAsBoolean();restoreHint();userGesture=false;
      if(run)refresh.run();return true;
    }
    scrolling=true;boolean handled;
    try { handled=super.dispatchTouchEvent(e); } finally { scrolling=false; }
    if(action==MotionEvent.ACTION_UP && userGesture && dy < -dp(48)) more();
    if(action==MotionEvent.ACTION_CANCEL)userGesture=false;
    return handled;
  }
  @Override public void computeScroll() {
    scrolling=userGesture;
    try { super.computeScroll(); } finally { scrolling=false; }
  }
  @Override protected void onScrollChanged(int x,int y,int oldX,int oldY) {
    super.onScrollChanged(x,y,oldX,oldY);
    if(scrolling && userGesture && y>oldY)more();
  }
  @Override public boolean onGenericMotionEvent(MotionEvent e) {
    requested=false;userGesture=true;scrolling=true;
    try { return super.onGenericMotionEvent(e); } finally { scrolling=false; }
  }
  @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
    super.onInitializeAccessibilityNodeInfo(info);
    if(canRefresh!=null && canRefresh.getAsBoolean())info.addAction(new AccessibilityNodeInfo.AccessibilityAction(refreshAction,"刷新列表"));
    if(canNext!=null && canNext.getAsBoolean())info.addAction(new AccessibilityNodeInfo.AccessibilityAction(nextAction,"加载下一页"));
  }
  @Override public boolean performAccessibilityAction(int action,Bundle arguments) {
    if(action==refreshAction && canRefresh.getAsBoolean()){refresh.run();return true;}
    if(action==nextAction && canNext.getAsBoolean()){next.run();return true;}
    requested=false;return super.performAccessibilityAction(action,arguments);
  }
  @Override protected void onDetachedFromWindow() {restoreHint();userGesture=false;bottomPull=false;if(getChildCount()>0){getChildAt(0).animate().cancel();getChildAt(0).setTranslationY(0);}super.onDetachedFromWindow();}
}
