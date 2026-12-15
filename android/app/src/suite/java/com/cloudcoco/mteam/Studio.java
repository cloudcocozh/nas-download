package com.cloudcoco.mteam;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import org.json.JSONObject;

/** Geometry shared by the five primary destinations. */
public final class Studio {
  private Studio(){}
  static int d(Context c,int v){return SuiteTheme.dp(c,v);}
  static int soft(Context c){return SuiteTheme.get(c).dark?0xff1c3255:0xffe4edff;}
  public static int dim(Context c){return SuiteTheme.get(c).dark?0xffa9b9ce:0xff505e72;}
  public static int blue(Context c){return SuiteTheme.get(c).dark?0xff84b2ff:0xff0852e9;}
  public static LinearLayout col(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
  public static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
  public static TextView label(Context c,String s,int size,int color,boolean bold){
    TextView t=SuiteTheme.text(c,s,size,color);t.setIncludeFontPadding(false);
    if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
    return t;
  }
  public static RippleDrawable ripple(Context c,Drawable base,int r){
    return new RippleDrawable(ColorStateList.valueOf(0x291565ed),base,ReferenceUi.shape(c,Color.WHITE,r));
  }
  public static void panel(View v,int radius){
    Context c=v.getContext();v.setBackground(ReferenceUi.shape(c,SuiteTheme.get(c).surface,radius));
    v.setClipToOutline(true);v.setElevation(d(c,1));
    if(android.os.Build.VERSION.SDK_INT>=28){v.setOutlineAmbientShadowColor(0xff3d567d);v.setOutlineSpotShadowColor(0xff526785);}
  }
  public static void picker(TextView t){
    Context c=t.getContext();t.setPadding(d(c,10),0,d(c,10),0);
    t.setTextSize(13);t.setTypeface(Typeface.DEFAULT_BOLD);t.setTextColor(blue(c));t.setGravity(Gravity.CENTER);
    t.setStateListAnimator(null);t.setMinimumWidth(0);t.setMinWidth(0);t.setMinHeight(0);t.setMinimumHeight(0);
    t.setBackground(ripple(c,new InsetDrawable(ReferenceUi.shape(c,soft(c),10),0,d(c,7),0,d(c,7)),12));
    t.setPadding(d(c,10),0,d(c,10),0);
    t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
  }
  public static void tab(TextView t,boolean on){
    Context c=t.getContext();t.setTextColor(on?blue(c):dim(c));t.setTypeface(on?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
    t.setSelected(on);t.setGravity(Gravity.CENTER);t.setTextSize(c.getResources().getConfiguration().screenWidthDp<360?14:15);
    t.setPadding(0,0,0,d(c,4));t.setStateListAnimator(null);t.setElevation(0);
    t.setMinHeight(d(c,46));t.setMinWidth(0);t.setMinimumWidth(0);
    Drawable line=null;
    if(on){
      GradientDrawable stripe=ReferenceUi.shape(c,blue(c),4);
      LayerDrawable base=new LayerDrawable(new Drawable[]{stripe});
      base.setLayerGravity(0,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
      base.setLayerSize(0,d(c,24),d(c,4));line=base;
    }
    t.setBackground(ripple(c,line,12));
  }
  public static View tile(Context c,String kind){
    FrameLayout v=new FrameLayout(c);v.setBackground(ReferenceUi.shape(c,soft(c),11));
    v.addView(new ReferenceUi.Glyph(c,kind,blue(c)),new FrameLayout.LayoutParams(d(c,20),d(c,20),Gravity.CENTER));
    return v;
  }
  public static TextView siteMark(Context c,int i){
    TextView v=label(c,new String[]{"M","H","O"}[i],17,Color.WHITE,true);v.setGravity(Gravity.CENTER);
    GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[][]{{0xffb59bfd,0xff7055eb},{0xff65b2ff,0xff2866f8},{0xffffbf62,0xfffa781f}}[i]);
    g.setCornerRadius(d(c,11));v.setBackground(g);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;
  }
  static void divider(LinearLayout group,int left){
    Context c=group.getContext();View line=new View(c);line.setBackgroundColor(SuiteTheme.get(c).border);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,1);lp.leftMargin=d(c,left);group.addView(line,lp);
  }
  public static LinearLayout section(Activity a,String label,String more,Runnable run){
    LinearLayout row=row(a);row.setPadding(d(a,3),d(a,6),0,0);
    TextView title=label(a,label,18,SuiteTheme.get(a).ink,true);title.setTag("section-heading");
    row.addView(title,new LinearLayout.LayoutParams(-2,-2));
    View spacer=new View(a);spacer.setTag("section-spacer");row.addView(spacer,new LinearLayout.LayoutParams(0,1,1));
    LinearLayout link=row(a);link.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);link.setMinimumWidth(d(a,54));
    link.addView(label(a,more,13,blue(a),true));
    link.addView(new ReferenceUi.Glyph(a,"chevron",blue(a)),new LinearLayout.LayoutParams(d(a,14),d(a,14)));
    link.setBackground(ripple(a,null,10));link.setOnClickListener(v->run.run());link.setFocusable(true);
    row.addView(link,new LinearLayout.LayoutParams(-2,d(a,48)));return row;
  }
  static String[] speed(double n){
    if(n<0||!Double.isFinite(n))return new String[]{"—",""};
    double scale=n>=1e9?1e9:n==0||n>=1e6?1e6:n>=1e3?1e3:1;
    return new String[]{String.format(Locale.ROOT,n/scale>=100?"%.0f":"%.1f",n/scale),
      scale==1e9?"GB/s":scale==1e6?"MB/s":scale==1e3?"KB/s":"B/s"};
  }
  static void speedLabel(TextView t,double v,int size,int unit){
    String[] s=speed(v);android.text.SpannableString line=new android.text.SpannableString(s[0]+" "+s[1]);
    line.setSpan(new android.text.style.RelativeSizeSpan((float)unit/size),s[0].length(),line.length(),33);
    line.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,s[0].length(),33);
    t.setTextSize(size);t.setSingleLine();t.setText(line);t.setHorizontallyScrolling(false);
    t.setAutoSizeTextTypeUniformWithConfiguration(13,size,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  }
  public static String shortName(String raw){
    String s=raw.replaceFirst("(?i)[. _-]+(?:2160p|1080[pi]|720p|4k|8k)(?:\\b|_).*","").trim();
    return s.length()>1?s:raw;
  }
  static String meta(JSONObject item){
    long n=item.optLong("size",-1);if(n<0)return "大小未知";
    double f=Math.max(0,Math.min(1,item.optDouble("progress",0)));
    double scale=n>=1000000000L?1e9:1e6;
    String q=VersionCompare.quality(item);
    if(q.isEmpty())q=VersionCompare.quality(titleOf(item.optString("name")));
    String extra=item.optString("name").toUpperCase(Locale.ROOT).contains("HDR10")?"HDR10 · ":"";
    return (q.isEmpty()?"":q+" · ")+extra+String.format(Locale.ROOT,"%.1f / %.1f %s",n*f/scale,n/scale,scale==1e9?"GB":"MB");
  }
  static JSONObject titleOf(String title){JSONObject j=new JSONObject();try{j.put("title",title);}catch(Exception ignored){}return j;}
  static void pauseIcon(Canvas canvas,Context c,int w,int h,boolean paused){
    Paint p=new Paint(3);float x=w*.5f,y=h*.5f;p.setColor(dim(c));p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(c.getResources().getDisplayMetrics().density*1.45f);canvas.drawCircle(x,y,d(c,11),p);
    p.setStrokeWidth(d(c,2));
    if(paused){Path tri=new Path();tri.moveTo(x-d(c,2),y-d(c,4));tri.lineTo(x+d(c,4),y);tri.lineTo(x-d(c,2),y+d(c,4));tri.close();canvas.drawPath(tri,p);}
    else for(int i:new int[]{-1,1})canvas.drawLine(x+i*d(c,2),y-d(c,3),x+i*d(c,2),y+d(c,3),p);
  }
}
