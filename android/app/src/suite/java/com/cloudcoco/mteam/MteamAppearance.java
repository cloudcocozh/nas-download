package com.cloudcoco.mteam;

import android.view.*;
import android.widget.*;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;

/** Retint retained pages without touching requests, form values, history or scroll position. */
final class MteamAppearance {
  static View searchIcon(android.content.Context context) {
    return new View(context) { final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
      {setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
      @Override protected void onDraw(android.graphics.Canvas c) {super.onDraw(c);c.save();c.scale(getWidth()/24f,getHeight()/24f);
        pen.setColor(SuiteTheme.get(getContext()).muted);pen.setStyle(android.graphics.Paint.Style.STROKE);pen.setStrokeWidth(1.8f);pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        c.drawCircle(10,10,6.2f,pen);c.drawLine(15,15,21,21,pen);c.restore();}
    };
  }
  static void flatButton(Button b) {
    ActionButtons.flat(b);
  }

  static void tabButton(Button b,boolean selected) {
    flatButton(b);SuiteTheme.Palette p=SuiteTheme.get(b.getContext());b.setSelected(selected);b.setTag("module-tab");
    b.setTextColor(selected?p.accent:p.muted);b.setTypeface(null,selected?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
    GradientDrawable line=new GradientDrawable();line.setColor(selected?p.accent:p.border);
    GradientDrawable clear=new GradientDrawable();clear.setColor(android.graphics.Color.TRANSPARENT);
    LayerDrawable underline=new LayerDrawable(new Drawable[]{clear,line});underline.setLayerHeight(1,SuiteTheme.dp(b.getContext(),selected?2:1));underline.setLayerGravity(1,Gravity.BOTTOM);b.setBackground(underline);
  }
  static int map(int color, SuiteTheme.Palette old, SuiteTheme.Palette p) {
    if (color == old.ink || color == 0xff172b3a) return p.ink;
    if (color == old.muted || color == 0xff607787) return p.muted;
    if (color == old.accent || color == 0xff146b91) return p.accent;
    if (color == old.bg || color == 0xfff4f7fa) return p.bg;
    if (color == old.surface || color == 0xffffffff) return p.surface;
    if (color == old.surface2 || color == 0xffe6eef3 || color == 0xffdfedf4) return p.surface2;
    if (color == old.border) return p.border;
    if (color == old.success || color == 0xff267e64) return p.success;
    return color;
  }
  static void refresh(View view, SuiteTheme.Palette old, SuiteTheme.Palette p) {
    if (view == null || old == null) return;
    if(view instanceof ResourceBadge){((ResourceBadge)view).refresh();return;}
    if (view.getTag()!=null && view.getTag().toString().startsWith("header-")) { view.invalidate(); if(view instanceof ViewGroup)((ViewGroup)view).getChildAt(0).invalidate(); }
    if (view instanceof RichContentView) { ((RichContentView)view).refreshAppearance(); return; }
    if (view instanceof android.webkit.WebView) return;
    if ("module-tab".equals(view.getTag())) {tabButton((Button)view,view.isSelected());return;}
    if ("primary-action".equals(view.getTag())) {
      if(view instanceof Button)ActionButtons.apply((Button)view,true);return;
    }
    if (view instanceof TextView) {
      TextView t = (TextView)view;
      t.setTextColor(view instanceof Button ? p.accent : map(t.getCurrentTextColor(), old, p));
      if (view instanceof EditText) t.setHintTextColor(p.muted);
    }
    if (view instanceof CompoundButton) {
      CompoundButton c=(CompoundButton)view; c.setTextColor(p.ink);
      c.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{p.accent,p.muted}));
    }
    if (view instanceof Button && !(view instanceof CompoundButton)) flatButton((Button)view);
    Drawable d = view.getBackground();
    if (d instanceof ColorDrawable) view.setBackgroundColor(map(((ColorDrawable)d).getColor(), old, p));
    else if (d instanceof GradientDrawable) {
      GradientDrawable g = (GradientDrawable)d.mutate();
      if (g.getColor() != null) g.setColor(map(g.getColor().getDefaultColor(), old, p));
      if(!"classic".equals(p.skin)||!p.skin.equals(old.skin))SuiteTheme.refreshShape(view.getContext(),g,p);
    }
    if (view instanceof ViewGroup) { ViewGroup g=(ViewGroup)view; for(int i=0;i<g.getChildCount();i++) refresh(g.getChildAt(i), old, p); }
  }
}
