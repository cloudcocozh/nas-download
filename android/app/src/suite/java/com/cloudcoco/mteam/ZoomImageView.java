package com.cloudcoco.mteam;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.ImageView;

/** Fit-to-screen image with focal-point pinch, double-tap zoom and bounded dragging. */
final class ZoomImageView extends ImageView {
  private final Matrix transform = new Matrix();
  private final ScaleGestureDetector pinch;
  private final GestureDetector gestures;
  private float baseScale = 1, zoom = 1;
  private boolean multiTouch;

  ZoomImageView(Context context) {
    super(context);setScaleType(ScaleType.MATRIX);setClickable(true);
    pinch = new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener() {
      @Override public boolean onScale(ScaleGestureDetector detector) {
        scale(detector.getScaleFactor(),detector.getFocusX(),detector.getFocusY());return true;
      }
    });
    gestures = new GestureDetector(context,new GestureDetector.SimpleOnGestureListener() {
      @Override public boolean onDown(MotionEvent e) {return true;}
      @Override public boolean onSingleTapUp(MotionEvent e) {performClick();return true;}
      @Override public boolean onDoubleTap(MotionEvent e) {
        if(zoom > 1.05f)reset();else scale(2.5f,e.getX(),e.getY());return true;
      }
      @Override public boolean onScroll(MotionEvent start,MotionEvent end,float dx,float dy) {
        if(!multiTouch && !pinch.isInProgress() && zoom > 1) {transform.postTranslate(-dx,-dy);constrain();}return true;
      }
    });
  }

  @Override public void setImageBitmap(Bitmap bitmap) {super.setImageBitmap(bitmap);reset();}
  @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {super.onSizeChanged(w,h,oldw,oldh);reset();}
  void reset() {
    Drawable drawable=getDrawable();if(drawable==null||getWidth()==0||getHeight()==0)return;
    baseScale=Math.min((float)getWidth()/drawable.getIntrinsicWidth(),(float)getHeight()/drawable.getIntrinsicHeight());zoom=1;
    transform.reset();transform.postScale(baseScale,baseScale);constrain();
  }
  private void scale(float factor,float x,float y) {
    if(getDrawable()==null||!Float.isFinite(factor))return;
    float next=Math.max(1,Math.min(8,zoom*factor));transform.postScale(next/zoom,next/zoom,x,y);zoom=next;constrain();
  }
  private void constrain() {
    Drawable drawable=getDrawable();if(drawable==null)return;
    RectF box=new RectF(0,0,drawable.getIntrinsicWidth(),drawable.getIntrinsicHeight());transform.mapRect(box);
    float dx=box.width()<=getWidth()?(getWidth()-box.width())/2-box.left:box.left>0?-box.left:box.right<getWidth()?getWidth()-box.right:0;
    float dy=box.height()<=getHeight()?(getHeight()-box.height())/2-box.top:box.top>0?-box.top:box.bottom<getHeight()?getHeight()-box.bottom:0;
    transform.postTranslate(dx,dy);setImageMatrix(transform);
  }
  @Override public boolean onTouchEvent(MotionEvent event) {
    if(event.getActionMasked()==MotionEvent.ACTION_DOWN)multiTouch=false;
    if(event.getPointerCount()>1)multiTouch=true;
    pinch.onTouchEvent(event);gestures.onTouchEvent(event);
    return true;
  }
  @Override public boolean performClick() {super.performClick();return true;}
}
