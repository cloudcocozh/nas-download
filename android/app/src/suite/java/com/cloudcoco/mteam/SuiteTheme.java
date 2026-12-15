package com.cloudcoco.mteam;
import com.nasdownload.app.R;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.WeakHashMap;

/** Shared presentation only. Never reads or changes account/SSH preferences. */
public final class SuiteTheme {
  public static final String PREFS="suite_appearance";
  public static final String[] SKINS={"classic","editorial","brutalist","glass","mono","clay","cleanblue"};
  private static final WeakHashMap<GradientDrawable,Integer> SHAPE_RADII=new WeakHashMap<>();
  private SuiteTheme() {}
  public static String style(Context c) { return "compact"; }
  public static String layout(Context c) {
    android.content.SharedPreferences p=c.getSharedPreferences(PREFS,0);
    String value=p.getString("resource_layout",null);
    if(value==null) value=p.contains("style")&&!"poster".equals(p.getString("style",""))?"list":"grid";
    return "xl".equals(value)||"list".equals(value)?value:"grid";
  }
  public static void setLayout(Context c,String value) {
    if(!"xl".equals(value)&&!"grid".equals(value)&&!"list".equals(value))throw new IllegalArgumentException("layout");
    c.getSharedPreferences(PREFS,0).edit().putString("resource_layout",value).apply();
  }
  public static String layoutLabel(Context c) { return "xl".equals(layout(c))?"超大图":"list".equals(layout(c))?"列表":"大图"; }
  public static String mode(Context c) { String s=c.getSharedPreferences(PREFS,0).getString("mode","system");return "light".equals(s)||"dark".equals(s)?s:"system"; }
  public static String skin(Context c) { String s=c.getSharedPreferences(PREFS,0).getString("skin","classic");for(String key:SKINS)if(key.equals(s))return s;return "classic"; }
  public static void setSkin(Context c,String s) { for(String key:SKINS)if(key.equals(s)){c.getSharedPreferences(PREFS,0).edit().putString("skin",s).apply();return;}throw new IllegalArgumentException("skin"); }
  public static String skinLabel(String s) { switch(s){case "editorial":return "留白编辑体";case "brutalist":return "新粗野主义";case "glass":return "玻璃极光";case "mono":return "终端 CRT";case "clay":return "柔暖陶土";case "cleanblue":return "洁净蓝";default:return "经典云灰蓝";} }
  public static String skinDescription(String s) { switch(s){case "editorial":return "克制留白 · 朱橙强调";case "brutalist":return "硬边高对比 · 柠檬黄";case "glass":return "柔和渐变 · 紫青光感";case "mono":return "终端风格 · 磷光绿";case "clay":return "暖调柔和 · 陶土色";case "cleanblue":return "浅灰白卡 · 品牌蓝点缀";default:return "当前外观 · 保持原样";} }
  public static void setStyle(Context c,String s) { if(!"clean".equals(s)&&!"poster".equals(s)&&!"compact".equals(s))throw new IllegalArgumentException("style");c.getSharedPreferences(PREFS,0).edit().putString("style",s).apply(); }
  public static void setMode(Context c,String s) { if(!"system".equals(s)&&!"light".equals(s)&&!"dark".equals(s))throw new IllegalArgumentException("mode");c.getSharedPreferences(PREFS,0).edit().putString("mode",s).apply(); }
  public static String signature(Context c) { Palette p=get(c);return p.style+":"+p.skin+":"+mode(c)+":"+p.dark+":"+layout(c)+":"+c.getSharedPreferences(PREFS,0).getBoolean("reduce_motion",false); }
  public static final class Palette {
    public final int bg,surface,surface2,ink,muted,accent,onAccent,border,danger,success,radius,gap,nav,strokeWidth,navAccent;
    public final boolean dark; public final String style,skin;
    Palette(String s,String skinId,boolean d) {
      style=s;skin=skinId;dark=d;
      int[] v={d?0xff1b1d21:0xffeef1f4,d?0xff272a30:0xfffcfdfe,d?0xff303d4c:0xffe5edf6,
        d?0xfff1f3f4:0xff273746,d?0xffb5bac2:0xff5b6b79,d?0xffb8cbe1:0xff3c618a,
        d?0xff1b1d21:0xffffffff,d?0xff3e4249:0xffdce2e8,d?0xffffaaa2:0xffb42324,
        d?0xffa4c9bc:0xff267455,10,10,d?0xff272a30:0xfffcfdfe,0};
      if("editorial".equals(skinId)) {
        v[0]=d?0xff0b0b0c:0xfff5f5f3;v[1]=d?0xff161617:0xffffffff;v[2]=d?0xff222224:0xffeeeeeb;
        v[3]=d?0xffffffff:0xff141414;v[4]=d?0xffb5b5b8:0xff6b6b6b;v[5]=0xffff4d2e;v[6]=0xffffffff;
        v[7]=d?0xff2a2a2c:0xffe6e6e3;v[9]=d?0xff78c6a0:0xff217650;v[10]=20;v[12]=v[1];v[13]=1;
      } else if("brutalist".equals(skinId)) {
        v[0]=d?0xff0e0e0e:0xfffff8e7;v[1]=d?0xff161616:0xffffffff;v[2]=d?0xff252525:0xffffefb4;
        v[3]=d?0xffffffff:0xff111111;v[4]=d?0xffe8e8e0:0xff5c5648;v[5]=0xffffe600;v[6]=0xff111111;
        v[7]=d?0xffffffff:0xff111111;v[9]=d?0xffa5f2c6:0xff267544;v[10]=0;v[12]=v[5];v[13]=2;
      } else if("glass".equals(skinId)) {
        v[0]=d?0xff0a1026:0xfff1f5ff;v[1]=d?0x1affffff:0x8cffffff;v[2]=d?0x24ffffff:0xbaffffff;
        v[3]=d?0xffffffff:0xff1a1a2e;v[4]=d?0xffd9def5:0xff4a4a66;v[5]=0xff6c4cf1;v[6]=0xffffffff;
        v[7]=d?0x29ffffff:0xffffffff;v[9]=d?0xff78d8b5:0xff19765e;v[10]=26;v[12]=v[1];v[13]=1;
      } else if("mono".equals(skinId)) {
        v[0]=d?0xff050705:0xfff8f8f5;v[1]=d?0xff0c1a0f:0xffffffff;v[2]=d?0xff112217:0xffeceee7;
        v[3]=d?0xffd6ffe0:0xff171717;v[4]=d?0xff86d9a3:0xff4a4a4a;v[5]=d?0xff3df07a:0xff00c853;v[6]=0xff06150b;
        v[7]=d?0xff1e3d26:0xffdfdfd5;v[9]=d?0xff3df07a:0xff008f3b;v[10]=2;v[12]=v[1];v[13]=1;
      } else if("clay".equals(skinId)) {
        v[0]=d?0xff241b16:0xfffbf3ec;v[1]=d?0xff33261f:0xfffff9f4;v[2]=d?0xff443329:0xfff3e7dc;
        v[3]=d?0xfff5e9df:0xff3b2b22;v[4]=d?0xffe4d3c4:0xff8b7565;v[5]=d?0xffe8a87c:0xffc96f4a;v[6]=d?0xff241b16:0xffffffff;
        v[7]=d?0xff3a2c24:0xffeadcd0;v[9]=d?0xff9bd2b1:0xff397b55;v[10]=24;v[12]=v[1];
      } else if("cleanblue".equals(skinId)) {
        v[0]=d?0xff0a101d:0xfff2f6fc;v[1]=d?0xff151f30:0xffffffff;v[2]=d?0xff202d43:0xfff0f4fa;
        v[3]=d?0xfff0f5ff:0xff101827;v[4]=d?0xffa9b9ce:0xff505e72;v[5]=d?0xff84b2ff:0xff0852e9;v[6]=d?0xff0a1322:0xffffffff;
        v[7]=d?0xff283449:0xffe7ecf4;v[8]=d?0xffff7875:0xffff4d4f;v[9]=d?0xff59e4b7:0xff007f59;v[10]=20;v[11]=12;v[12]=v[1];v[13]=0;
      }
      bg=v[0];surface=v[1];surface2=v[2];ink=v[3];muted=v[4];accent=v[5];onAccent=v[6];
      border=v[7];danger=v[8];success=v[9];radius=v[10];gap=v[11];nav=v[12];strokeWidth=v[13];
      navAccent=v[5];
    }
  }
  public static Palette get(Context c) { return palette(c,skin(c)); }
  public static Palette palette(Context c,String skinId) { String m=mode(c);boolean d="dark".equals(m)||("system".equals(m)&&(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);return new Palette(style(c),skinId,d); }
  public static void prepare(Activity a) {
    NasRoute.init(a);
    android.content.SharedPreferences ui=a.getSharedPreferences(PREFS,0);if(!ui.getBoolean("reference_ui38",false))ui.edit().putBoolean("reference_ui38",true).putString("skin","cleanblue").apply();
    Palette p=get(a);
    if("classic".equals(p.skin)){a.setTheme(p.dark?("poster".equals(p.style)?R.style.SuiteDarkPoster:"compact".equals(p.style)?R.style.SuiteDarkCompact:R.style.SuiteDarkClean):("poster".equals(p.style)?R.style.SuiteLightPoster:"compact".equals(p.style)?R.style.SuiteLightCompact:R.style.SuiteLightClean));return;}
    int theme;
    switch(p.skin){
      case "brutalist":theme=p.dark?R.style.SuiteSkinBrutalistDark:R.style.SuiteSkinBrutalistLight;break;
      case "cleanblue":theme=p.dark?R.style.SuiteSkinCleanBlueDark:R.style.SuiteSkinCleanBlueLight;break;
      case "glass":theme=p.dark?R.style.SuiteSkinGlassDark:R.style.SuiteSkinGlassLight;break;
      case "mono":theme=p.dark?R.style.SuiteSkinMonoDark:R.style.SuiteSkinMonoLight;break;
      case "clay":theme=p.dark?R.style.SuiteSkinClayDark:R.style.SuiteSkinClayLight;break;
      default:theme=p.dark?R.style.SuiteSkinEditorialDark:R.style.SuiteSkinEditorialLight;break;
    }
    a.setTheme(theme);
  }
  public static void applyWindow(Activity a) {
    a.getWindow().setWindowAnimations(a.getSharedPreferences(PREFS,0).getBoolean("reduce_motion",false)?0:com.nasdownload.app.R.style.SuiteMotionWindow);
    Palette p=get(a);a.getWindow().setStatusBarColor(p.bg);a.getWindow().setNavigationBarColor("classic".equals(p.skin)?p.surface:p.nav);a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(p.bg));
    View d=a.getWindow().getDecorView();int f=d.getSystemUiVisibility();int status=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR,nav=android.os.Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0;
    if("classic".equals(p.skin)){int mask=status|nav;d.setSystemUiVisibility(p.dark?f&~mask:f|mask);}else{f=colorIsLight(p.bg)?f|status:f&~status;if(nav!=0)f=colorIsLight(p.nav)?f|nav:f&~nav;d.setSystemUiVisibility(f);}
  }
  private static boolean colorIsLight(int color){double y=(0.2126*Color.red(color)+0.7152*Color.green(color)+0.0722*Color.blue(color))/255d;return y>.55;}
  private static int navigationForeground(Palette p,boolean selected){
    int background=composite(p.nav,p.bg),preferred=selected?p.navAccent:p.muted;
    return contrastRatio(preferred,background)>=4.5?preferred:(colorIsLight(background)?Color.BLACK:Color.WHITE);
  }
  private static int composite(int color,int behind){int a=Color.alpha(color);if(a==255)return color;float f=a/255f;return Color.rgb(Math.round(Color.red(color)*f+Color.red(behind)*(1-f)),Math.round(Color.green(color)*f+Color.green(behind)*(1-f)),Math.round(Color.blue(color)*f+Color.blue(behind)*(1-f)));}
  private static double contrastRatio(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
  private static double luminance(int color){double r=linear(Color.red(color)/255d),g=linear(Color.green(color)/255d),b=linear(Color.blue(color)/255d);return .2126*r+.7152*g+.0722*b;}
  private static double linear(double value){return value<=.04045?value/12.92:Math.pow((value+.055)/1.055,2.4);}
  public static int dp(Context c,int n) { return Math.round(n*c.getResources().getDisplayMetrics().density); }
  private static int themedRadius(Palette p,int radius){if("classic".equals(p.skin))return radius;if("cleanblue".equals(p.skin))return radius;if("brutalist".equals(p.skin))return 0;if("mono".equals(p.skin))return 2;if("glass".equals(p.skin))return Math.min(26,Math.max(12,radius+8));if("clay".equals(p.skin))return Math.min(24,Math.max(12,radius+6));return Math.min(20,Math.max(10,radius+4));}
  public static GradientDrawable shape(Context c,int color,int radius) { Palette p=get(c);GradientDrawable d=new GradientDrawable();d.setColor(color);SHAPE_RADII.put(d,radius);d.setCornerRadius(dp(c,themedRadius(p,radius)));if(!"classic".equals(p.skin)&&p.strokeWidth>0)d.setStroke(dp(c,p.strokeWidth),p.border);return d; }
  public static void refreshShape(Context c,GradientDrawable d,Palette p){Integer original=SHAPE_RADII.get(d);if(original==null)return;d.setCornerRadius(dp(c,themedRadius(p,original)));if("classic".equals(p.skin))d.setStroke(0,Color.TRANSPARENT);else if(p.strokeWidth>0)d.setStroke(dp(c,p.strokeWidth),p.border);else d.setStroke(0,Color.TRANSPARENT);}
  public static TextView text(Context c,String s,int sp,int color) { TextView v=new TextView(c);v.setText(s);v.setTextSize(sp);v.setTextColor(color);v.setFontFeatureSettings("kern");return v; }
  public static GradientDrawable backdrop(Context c) {
    Palette p=get(c);if("classic".equals(p.skin))return new GradientDrawable(GradientDrawable.Orientation.TL_BR,p.dark?new int[]{0xff272c32,0xff171a1f,0xff292e33}:new int[]{0xffdce5ec,0xfff3f5f7,0xffe9eef2});
    if("glass".equals(p.skin))return new GradientDrawable(GradientDrawable.Orientation.TL_BR,p.dark?new int[]{0xff0a1026,0xff141742,0xff101930}:new int[]{0xfff1f5ff,0xfffff9f5,0xffeaf2ff});
    if("cleanblue".equals(p.skin))return new GradientDrawable(GradientDrawable.Orientation.TL_BR,p.dark?new int[]{0xff16243b,p.bg,0xff0d1523}:new int[]{0xfff9fbff,p.bg,0xffecf2fc});
    return new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{p.bg,p.bg});
  }
  public static String version(Context c) { try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){return "";} }
  public static View icon(Activity a,int type,String label,Runnable action) {
    android.widget.FrameLayout box=new android.widget.FrameLayout(a);box.setContentDescription(label);box.setTag("header-"+type);
    NavIcon graphic=new NavIcon(a,type,get(a).muted);box.addView(graphic,new android.widget.FrameLayout.LayoutParams(dp(a,18),dp(a,18),Gravity.CENTER));
    android.graphics.drawable.GradientDrawable mask=shape(a,Color.WHITE,8);
    int ripple="classic".equals(get(a).skin)?0x223c618a:(get(a).accent&0x00ffffff)|0x22000000;
    box.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(ripple),null,mask));
    box.setFocusable(true);box.setOnClickListener(v->action.run());box.setLayoutParams(new LinearLayout.LayoutParams(dp(a,48),dp(a,48)));return box;
  }
  public static LinearLayout header(Activity a,TextView title,Runnable back,Runnable account) {
    LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(a,16),dp(a,8),dp(a,8),dp(a,8));row.setTag("suite-header");
    String name=title.getText().toString();boolean top=name.equals("概览")||name.equals("设置")||name.equals("PT")||name.equals("下载")||name.equals("终端")||name.equals("搜索")||name.startsWith("馒头")||name.equals("NAS 搜索");
    if(!top||(a instanceof PtActivity&&"搜索".equals(name)))row.addView(ReferenceUi.action(a,"back","返回",back),new LinearLayout.LayoutParams(dp(a,40),dp(a,48)));
    title.setTextSize(top?25:20);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER_VERTICAL);title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    row.addView(title,new LinearLayout.LayoutParams(0,dp(a,48),1));
    if(!top&&!(a instanceof SuiteActivity)){View home=ReferenceUi.action(a,"home","主页",()->SuiteNavigation.home(a));home.setTag("header-home");row.addView(home,new LinearLayout.LayoutParams(dp(a,40),dp(a,48)));}
    if(name.equals("设置"))row.addView(ReferenceUi.action(a,"shell","SSH 终端",()->SuiteNavigation.ssh(a)),new LinearLayout.LayoutParams(dp(a,48),dp(a,48)));
    if(!name.equals("设置")){View more=ReferenceUi.action(a,"more","更多操作",()->{android.widget.PopupMenu menu=new SuitePopup(a,row);menu.getMenu().add(0,1,0,"切换模块").setOnMenuItemClickListener(i->{SuiteNavigation.modules(a);return true;});if(account!=null)menu.getMenu().add(0,2,1,"账号与连接").setOnMenuItemClickListener(i->{account.run();return true;});menu.show();});more.setTag("header-more");row.addView(more,new LinearLayout.LayoutParams(dp(a,40),dp(a,48)));}return row;
  }
  public static LinearLayout navigation(Activity a,String active) {
    Palette p=get(a);LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setPadding(dp(a,4),dp(a,3),dp(a,4),dp(a,3));bar.setBackgroundColor(p.nav);bar.setElevation(dp(a,3));bar.setTag("suite-navigation");
    String[] keys={"home","mteam","search","downloads","settings"},labels={"首页","PT","搜索","下载","设置"};
    for(int i=0;i<keys.length;i++) { final String key=keys[i];boolean selected=key.equals(active);int color="cleanblue".equals(p.skin)?(selected?Studio.blue(a):p.muted):navigationForeground(p,selected);
      LinearLayout item=new LinearLayout(a);item.setOrientation(LinearLayout.VERTICAL);item.setGravity(Gravity.CENTER);item.setPadding(0,dp(a,5),0,dp(a,4));item.setContentDescription(labels[i]);item.setFocusable(true);item.setClickable(true);item.setSelected(selected);item.setTag("suite-nav-"+key);item.setBackground(Studio.ripple(a,null,15));
      item.addView(new ReferenceUi.Glyph(a,new String[]{"home","pt","search","download","settings"}[i],color),new LinearLayout.LayoutParams(dp(a,22),dp(a,22)));
      TextView label=text(a,labels[i],12,color);label.setGravity(Gravity.CENTER);if(selected)label.setTypeface(null,Typeface.BOLD);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(a,3);item.addView(label,lp);
      item.setOnClickListener(v->{if(key.equals(active)&&!"mteam".equals(key))return;switch(key){case "mteam":SuiteNavigation.mteam(a);break;case "search":SuiteNavigation.search(a);break;case "home":SuiteNavigation.home(a);break;case "downloads":SuiteNavigation.downloads(a);break;default:SuiteNavigation.settings(a);}});
      item.setMinimumHeight(dp(a,56));bar.addView(item,new LinearLayout.LayoutParams(0,-2,1));
    } return bar;
  }
  private static final class NavIcon extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);private final int icon;
    NavIcon(Context c,int i,int color){super(c);icon=i;pen.setColor(color);pen.setStrokeWidth(1.8f);pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    @Override protected void onDraw(Canvas c){super.onDraw(c);if(icon>=5)pen.setColor(get(getContext()).muted);c.save();c.scale(getWidth()/24f,getHeight()/24f);switch(icon){case 5:c.drawLine(15,5,8,12,pen);c.drawLine(8,12,15,19,pen);break;case 6:c.drawLine(3,11,12,3,pen);c.drawLine(12,3,21,11,pen);c.drawLine(5,10,5,21,pen);c.drawLine(5,21,19,21,pen);c.drawLine(19,21,19,10,pen);c.drawRect(10,14,14,21,pen);break;case 7:for(int x=4;x<=14;x+=10)for(int y=4;y<=14;y+=10)c.drawRoundRect(x,y,x+6,y+6,1,1,pen);break;case 8:c.drawCircle(12,7,4,pen);c.drawArc(4,13,20,26,180,180,false,pen);break;case 0:c.drawRoundRect(3,4,21,20,3,3,pen);c.drawLine(7,8,17,8,pen);c.drawLine(7,12,17,12,pen);c.drawLine(7,16,13,16,pen);break;case 1:c.drawCircle(10,10,6.3f,pen);c.drawLine(15,15,21,21,pen);break;case 2:c.drawRoundRect(2,4,22,20,2,2,pen);c.drawLine(6,9,9,12,pen);c.drawLine(9,12,6,15,pen);c.drawLine(12,15,18,15,pen);break;case 3:c.drawLine(12,3,12,15,pen);c.drawLine(7,10,12,15,pen);c.drawLine(17,10,12,15,pen);c.drawLine(4,17,4,21,pen);c.drawLine(4,21,20,21,pen);c.drawLine(20,21,20,17,pen);break;default:c.drawCircle(12,12,7,pen);c.drawCircle(12,12,2.6f,pen);for(int n=0;n<8;n++){double t=n*Math.PI/4;c.drawLine(12+(float)Math.cos(t)*7,12+(float)Math.sin(t)*7,12+(float)Math.cos(t)*10,12+(float)Math.sin(t)*10,pen);}}c.restore();}
  }
}
