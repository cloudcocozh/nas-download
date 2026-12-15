package com.cloudcoco.mteam;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;

/** A trailing clear action that leaves search submission and history untouched. */
public final class ClearableSearch {
  private static final int CLEAR = 0x01020091;
  private ClearableSearch() {}
  public static void attach(EditText input) {
    final int width=Math.round(40*input.getResources().getDisplayMetrics().density);
    Drawable cross=new Drawable(){
      final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
      public void draw(Canvas c){paint.setColor(SuiteTheme.get(input.getContext()).muted);paint.setStrokeWidth(Math.max(1,width/22f));paint.setStrokeCap(Paint.Cap.ROUND);float x=getBounds().centerX(),y=getBounds().centerY(),r=width*.14f;c.drawLine(x-r,y-r,x+r,y+r,paint);c.drawLine(x+r,y-r,x-r,y+r,paint);}
      public void setAlpha(int a){paint.setAlpha(a);}public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    };
    cross.setBounds(0,0,width,width);
    Runnable update=()->{Drawable[] d=input.getCompoundDrawablesRelative();input.setCompoundDrawablesRelative(d[0],d[1],input.length()>0?cross:null,d[3]);};
    input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){update.run();}public void afterTextChanged(Editable e){}});
    input.setOnTouchListener(new View.OnTouchListener(){
      boolean pressed;
      public boolean onTouch(View v,MotionEvent e){
        boolean rtl=input.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        boolean inside=input.length()>0&&(rtl?e.getX()<input.getPaddingLeft()+width:e.getX()>input.getWidth()-input.getPaddingRight()-width);
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){pressed=inside;if(pressed){input.getParent().requestDisallowInterceptTouchEvent(true);return true;}}
        if(!pressed)return false;
        if(e.getActionMasked()==MotionEvent.ACTION_UP){pressed=false;if(inside)input.getText().clear();input.getParent().requestDisallowInterceptTouchEvent(false);}
        else if(e.getActionMasked()==MotionEvent.ACTION_CANCEL){pressed=false;input.getParent().requestDisallowInterceptTouchEvent(false);}
        return true;
      }
    });
    input.setAccessibilityDelegate(new View.AccessibilityDelegate(){
      public void onInitializeAccessibilityNodeInfo(View v,AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(v,info);if(input.length()>0)info.addAction(new AccessibilityNodeInfo.AccessibilityAction(CLEAR,"清除输入"));}
      public boolean performAccessibilityAction(View v,int action,Bundle args){if(action==CLEAR){input.getText().clear();return true;}return super.performAccessibilityAction(v,action,args);}
    });
    update.run();
  }
}
