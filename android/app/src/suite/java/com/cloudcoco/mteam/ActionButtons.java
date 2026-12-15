package com.cloudcoco.mteam;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.Gravity;
import android.widget.Button;

/** Text action geometry shared by pages, dialogs and choice sheets. Chips/icons retain their own roles. */
public final class ActionButtons {
  public static final int TEXT_SP=13,RADIUS_DP=10,HEIGHT_DP=48,GAP_DP=8;
  private ActionButtons(){}
  public static int height(Context c,int lines){return SuiteTheme.dp(c,Math.max(HEIGHT_DP,(int)Math.ceil(TEXT_SP*c.getResources().getConfiguration().fontScale*1.4f*lines+12)));}
  public static void apply(Button b,boolean primary){SuiteTheme.Palette p=SuiteTheme.get(b.getContext());applyColors(b,primary?p.accent:p.surface2,primary?p.onAccent:p.ink);}
  public static void flat(Button b){SuiteTheme.Palette p=SuiteTheme.get(b.getContext());applyColors(b,Color.TRANSPARENT,p.accent);}
  public static void applyColors(Button b,int background,int foreground){
    Context c=b.getContext();int gap=SuiteTheme.dp(c,12);b.setAllCaps(false);b.setTextSize(TEXT_SP);b.setTypeface(null,Typeface.NORMAL);b.setGravity(Gravity.CENTER);b.setIncludeFontPadding(false);b.setLetterSpacing(0);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(height(c,1));b.setMinimumHeight(height(c,1));b.setPadding(gap,0,gap,0);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);b.setElevation(0);b.setTranslationZ(0);b.setStateListAnimator(null);b.setBackgroundTintList(null);
    int fg=Color.alpha(background)==0?foreground:SuiteDialog.foreground(foreground,background);SuiteTheme.Palette p=SuiteTheme.get(c);b.setTextColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_enabled},new int[]{}},new int[]{fg,p.muted}));GradientDrawable fill=ReferenceUi.shape(c,background,RADIUS_DP),mask=ReferenceUi.shape(c,Color.WHITE,RADIUS_DP);b.setBackground(new RippleDrawable(ColorStateList.valueOf((fg&0xffffff)|0x22000000),fill,mask));
  }
}
