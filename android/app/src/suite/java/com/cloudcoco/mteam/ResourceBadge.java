package com.cloudcoco.mteam;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.widget.TextView;
import java.util.Locale;

/** Compact, labelled color cues: readable without relying on color alone. */
public final class ResourceBadge extends TextView {
  private final boolean site;
  public ResourceBadge(Context context,String label,boolean site,float size){
    super(context);this.site=site;setText(label);setTextSize(size);setSingleLine();setEllipsize(TextUtils.TruncateAt.END);setIncludeFontPadding(false);setTypeface(null,Typeface.BOLD);setGravity(android.view.Gravity.CENTER_VERTICAL);setPadding(dp(6),dp(4),dp(6),dp(4));setContentDescription((site?"站点：":"优惠：")+label);refresh();
  }
  private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
  public void refresh(){
    boolean dark=SuiteTheme.get(getContext()).dark;String label=getText().toString().toLowerCase(Locale.ROOT);int ink,fill;
    if(site&&(label.contains("mteam")||label.contains("m-team")||label.contains("馒头"))){ink=dark?0xffcec1ff:0xff5741a6;fill=dark?0xff3a3252:0xffede7fb;}
    else if(site){ink=dark?0xffabcfff:0xff235ea5;fill=dark?0xff263b53:0xffe3effc;}
    else if(label.equals("无码")){ink=dark?0xffd5c4ff:0xff64409a;fill=dark?0xff3d3055:0xffeee5fa;}
    else if(label.equals("有码")){ink=dark?0xffa9d4f3:0xff286185;fill=dark?0xff263e4f:0xffe0eff8;}
    else if(label.contains("free")||label.contains("免费")){ink=dark?0xff91e3b5:0xff0f6b44;fill=dark?0xff203e31:0xffdef2e7;}
    else if(label.contains("%")||label.contains("半价")){ink=dark?0xffffd38a:0xff895409;fill=dark?0xff493921:0xfffff0d4;}
    else {ink=dark?0xffbdc5ce:0xff5b6b79;fill=dark?0xff343941:0xffe8edf1;}
    setTextColor(ink);setBackground(SuiteTheme.shape(getContext(),fill,5));
  }
}
