package com.cloudcoco.mteam;
import com.nasdownload.app.R;
import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** Shared native home/account presentation; no authentication or network side effects. */
final class DashboardUi {
 static int dp(Activity a,int n){return SuiteTheme.dp(a,n);}
 static LinearLayout col(Activity a){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);return v;}
 static TextView text(Activity a,String s,int size,int color){TextView v=SuiteTheme.text(a,s,size,color);v.setIncludeFontPadding(false);return v;}
 static LinearLayout card(Activity a){LinearLayout v=col(a);v.setPadding(dp(a,18),dp(a,18),dp(a,18),dp(a,18));v.setBackground(SuiteTheme.shape(a,SuiteTheme.get(a).surface,18));return v;}
 static void add(LinearLayout parent,View child,int bottom){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=SuiteTheme.dp(parent.getContext(),bottom);parent.addView(child,lp);}
 static TextView section(Activity a,String title){TextView v=text(a,title,12,SuiteTheme.get(a).muted);v.setPadding(dp(a,3),dp(a,17),0,dp(a,10));return v;}
 static View action(Activity a,String title,String subtitle,int icon,boolean danger,Runnable click){
  SuiteTheme.Palette p=SuiteTheme.get(a);LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(a,4),dp(a,8),dp(a,4),dp(a,8));row.setMinimumHeight(dp(a,58));
  View symbol=SuiteTheme.icon(a,icon,title,click);symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);symbol.setClickable(false);symbol.setFocusable(false);row.addView(symbol);
  LinearLayout words=col(a);TextView name=text(a,title,14,danger?p.danger:p.ink);name.setTypeface(null,Typeface.NORMAL);words.addView(name);
  if(subtitle!=null&&!subtitle.isEmpty()){TextView note=text(a,subtitle,11,p.muted);note.setPadding(0,dp(a,5),0,0);words.addView(note);}
  row.addView(words,new LinearLayout.LayoutParams(0,-2,1));TextView arrow=text(a,"›",22,p.muted);row.addView(arrow,new LinearLayout.LayoutParams(dp(a,22),-2));
  row.setFocusable(true);row.setContentDescription(title);row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x143c618a),null,SuiteTheme.shape(a,0xffffffff,10)));row.setOnClickListener(v->click.run());return row;
 }
 static View metric(Activity a,String label,String value,int color){
  LinearLayout c=col(a);c.setPadding(dp(a,12),dp(a,13),dp(a,12),dp(a,13));TextView n=text(a,value,23,color);n.setTypeface(null,Typeface.BOLD);n.setSingleLine();n.setAutoSizeTextTypeUniformWithConfiguration(13,23,1,android.util.TypedValue.COMPLEX_UNIT_SP);c.addView(n);
  TextView l=text(a,label,11,SuiteTheme.get(a).muted);l.setPadding(0,dp(a,8),0,0);c.addView(l);return c;
 }
 static View tile(Activity a,String title,String subtitle,int icon,Runnable click){
  SuiteTheme.Palette p=SuiteTheme.get(a);LinearLayout tile=card(a);tile.setMinimumHeight(dp(a,112));tile.setPadding(dp(a,12),dp(a,10),dp(a,12),dp(a,10));View symbol=SuiteTheme.icon(a,icon,title,click);symbol.setClickable(false);symbol.setFocusable(false);symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);tile.addView(symbol);
  TextView name=text(a,title,16,p.ink);name.setTypeface(null,Typeface.BOLD);name.setPadding(0,dp(a,9),0,dp(a,7));tile.addView(name);tile.addView(text(a,subtitle,11,p.muted));tile.setContentDescription(title);tile.setFocusable(true);tile.setOnClickListener(v->click.run());return tile;
 }
 static View homeHero(Activity a){
  LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(a,16),dp(a,12),dp(a,12),dp(a,12));GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff1b6269,0xff153844});bg.setCornerRadius(dp(a,22));row.setBackground(bg);
  LinearLayout words=col(a);TextView title=text(a,"资源与下载",20,0xfff5fbfa);title.setTypeface(null,Typeface.BOLD);words.addView(title);TextView subtitle=text(a,"搜索资源，管理家里的 NAS",12,0xffc1dedf);subtitle.setPadding(0,dp(a,12),0,0);words.addView(subtitle);row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  ImageView icon=new ImageView(a);icon.setImageResource(R.drawable.ic_suite);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(icon,new LinearLayout.LayoutParams(dp(a,52),dp(a,52)));return row;
 }
 static View identity(Activity a,String username){
  SuiteTheme.Palette p=SuiteTheme.get(a);LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
  TextView avatar=text(a,username.isEmpty()?"N":username.substring(0,username.offsetByCodePoints(0,1)).toUpperCase(java.util.Locale.ROOT),25,p.dark?0xffb6e2d7:0xff216a61);avatar.setGravity(Gravity.CENTER);avatar.setTypeface(null,Typeface.BOLD);avatar.setBackground(SuiteTheme.shape(a,p.dark?0xff24453f:0xffe0efe9,20));row.addView(avatar,new LinearLayout.LayoutParams(dp(a,62),dp(a,62)));
  LinearLayout words=col(a);words.setPadding(dp(a,15),0,0,0);TextView title=text(a,username.isEmpty()?"NAS 用户":username,21,p.ink);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);words.addView(title);TextView sub=text(a,"馒头账户",12,p.muted);sub.setPadding(0,dp(a,8),0,0);words.addView(sub);row.addView(words,new LinearLayout.LayoutParams(0,-2,1));return row;
 }
}
