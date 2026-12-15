package com.cloudcoco.mteam;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Shared geometry and vector strokes from the approved three-screen reference. */
public final class ReferenceUi {
  private ReferenceUi(){}
  public static int dp(Context c,int n){return SuiteTheme.dp(c,n);}
  public static GradientDrawable shape(Context c,int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;}
  public static void chip(TextView v,boolean selected){Context c=v.getContext();SuiteTheme.Palette p=SuiteTheme.get(c);GradientDrawable d=shape(c,selected?p.accent:p.surface2,9);d.setStroke(dp(c,1),selected?p.accent:p.border);v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x222563eb),d,null));v.setTextColor(selected?p.onAccent:p.ink);v.setTextSize(14);v.setGravity(Gravity.CENTER);v.setPadding(dp(c,12),0,dp(c,12),0);v.setMinHeight(dp(c,36));v.setMinimumHeight(dp(c,36));if(v instanceof Button){((Button)v).setAllCaps(false);v.setStateListAnimator(null);((Button)v).setMinWidth(0);v.setMinimumWidth(0);}}
  public static View action(Activity a,String icon,String label,Runnable run){FrameLayout box=new FrameLayout(a);box.setContentDescription(label);box.setFocusable(true);box.addView(new Glyph(a,icon,SuiteTheme.get(a).ink),new FrameLayout.LayoutParams(dp(a,22),dp(a,22),Gravity.CENTER));box.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x222563eb),null,shape(a,-1,24)));box.setOnClickListener(v->run.run());return box;}
  public static Drawable placeholder(Context context){return new Drawable(){private final Paint pen=new Paint(3);public void draw(Canvas c){Rect b=getBounds();float x=b.exactCenterX(),y=b.exactCenterY();pen.setColor(SuiteTheme.get(context).muted);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(context,1));c.drawRoundRect(x-dp(context,15),y-dp(context,12),x+dp(context,15),y+dp(context,12),dp(context,2),dp(context,2),pen);c.drawCircle(x+dp(context,7),y-dp(context,5),dp(context,2),pen);Path path=new Path();path.moveTo(x-dp(context,15),y+dp(context,8));path.lineTo(x-dp(context,5),y-dp(context,2));path.lineTo(x+dp(context,4),y+dp(context,5));path.lineTo(x+dp(context,9),y+dp(context,1));path.lineTo(x+dp(context,15),y+dp(context,7));c.drawPath(path,pen);}public void setAlpha(int alpha){pen.setAlpha(alpha);}public void setColorFilter(ColorFilter filter){pen.setColorFilter(filter);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}};}
  public static final class Glyph extends View {
    private final Paint p=new Paint(3);private final String kind;
    public Glyph(Context c,String kind,int color){super(c);this.kind=kind;p.setColor(color);p.setStrokeWidth(1.7f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    private void line(Canvas c,float...xy){for(int i=0;i+3<xy.length;i+=2)c.drawLine(xy[i],xy[i+1],xy[i+2],xy[i+3],p);}
    @Override protected void onDraw(Canvas c){c.save();c.scale(getWidth()/24f,getHeight()/24f);switch(kind){
      case "calendar":c.drawRoundRect(3,5,21,21,3,3,p);line(c,3,10,21,10);line(c,8,3,8,7);line(c,16,3,16,7);line(c,9,15,11,17);line(c,11,17,15,13);break;
      case "pulse":line(c,2,12,7,12);line(c,7,12,10,3);line(c,10,3,14,21);line(c,14,21,17,12);line(c,17,12,22,12);break;
      case "moon":Path moon=new Path();moon.moveTo(12,5);moon.cubicTo(8,11,13,16,19,14);moon.cubicTo(17,24,2,22,4,11);moon.quadTo(6,5,12,5);c.drawPath(moon,p);line(c,18,3,18,9);line(c,15,6,21,6);break;
      case "arrow":line(c,4,12,20,12);line(c,13,5,20,12);line(c,20,12,13,19);break;
      case "rx":line(c,12,3,12,21);line(c,5,14,12,21,19,14);break;
      case "tx":line(c,12,21,12,3);line(c,5,10,12,3,19,10);break;
      case "sliders":line(c,2,6,14,6);line(c,19,6,22,6);c.drawCircle(16.5f,6,2.5f,p);line(c,2,17,5,17);line(c,10,17,22,17);c.drawCircle(7.5f,17,2.5f,p);break;
      case "history":c.drawArc(3,3,21,21,193,318,false,p);line(c,2,4,2,10,8,10);line(c,12,7,12,12,16,14);break;
      case "shell":c.drawRoundRect(2,4,22,20,3,3,p);line(c,6,9,9,12,6,15);line(c,12,15,17,15);break;
      case "check":c.drawCircle(12,12,10,p);line(c,7,12,11,16,17,8);break;
      case "film":c.drawRoundRect(2,4,22,20,3,3,p);line(c,2,10,22,10);line(c,7,4,10,10);line(c,14,4,17,10);break;
      case "home":line(c,2,11,12,3,22,11);line(c,5,10,5,22,19,22,19,10);line(c,10,22,10,15,14,15,14,22);break;
      case "pt":line(c,2,8,12,3,22,8,12,13,2,8);line(c,2,13,12,18,22,13);line(c,2,18,12,23,22,18);break;
      case "search":c.drawCircle(10,10,6.5f,p);line(c,15,15,21,21);break;
      case "terminal":c.drawRoundRect(3,3,21,10,1,1,p);c.drawRoundRect(3,14,21,21,1,1,p);line(c,6,6,8,6);line(c,6,17,8,17);break;
      case "download":line(c,12,2,12,16);line(c,7,11,12,16,17,11);line(c,3,16,3,22,21,22,21,16);break;
      case "settings":Path gear=new Path();for(int i=0;i<48;i++){double t=(i-1)*Math.PI/24;float r=(i%6==0||i%6==5)?8f:10f;float x=12+(float)Math.cos(t)*r,y=12+(float)Math.sin(t)*r;if(i==0)gear.moveTo(x,y);else gear.lineTo(x,y);}gear.close();c.drawPath(gear,p);c.drawCircle(12,12,3.5f,p);break;
      case "forum":c.drawRoundRect(2,3,22,18,3,3,p);line(c,7,18,5,22,12,18);line(c,6,8,18,8);line(c,6,12,14,12);break;
      case "refresh":c.drawArc(3,3,21,21,35,285,false,p);line(c,19,2,21,8,15,8);break;
      case "globe":c.drawCircle(12,12,10,p);c.drawOval(7,2,17,22,p);line(c,2,12,22,12);line(c,4,6,20,6);line(c,4,18,20,18);break;
      case "link":c.drawArc(2,10,14,22,35,285,false,p);c.drawArc(10,2,22,14,215,285,false,p);line(c,8,16,16,8);break;
      case "display":c.drawRoundRect(2,3,22,17,1,1,p);line(c,12,17,12,22);line(c,7,22,17,22);break;
      case "bell":c.drawArc(5,3,19,20,180,180,false,p);line(c,5,11,5,17,3,19,21,19,19,17,19,11);c.drawArc(9,18,15,24,0,180,false,p);break;
      case "tool":c.drawArc(10,1,23,14,85,270,false,p);line(c,12,13,3,21,1,19,10,10);break;
      case "chevron":line(c,9,5,16,12,9,19);break;
      case "down":line(c,6,9,12,15,18,9);break;
      case "circlepause":c.drawCircle(12,12,10,p);line(c,10,9,10,15);line(c,14,9,14,15);break;
      case "pause":line(c,9,7,9,17);line(c,15,7,15,17);break;
      case "play":line(c,8,5,18,12,8,19,8,5);break;
      case "back":line(c,15,4,7,12,15,20);break;
      default:p.setStyle(Paint.Style.FILL);c.drawCircle(12,5,1.6f,p);c.drawCircle(12,12,1.6f,p);c.drawCircle(12,19,1.6f,p);p.setStyle(Paint.Style.STROKE);
    }c.restore();}
  }
}
