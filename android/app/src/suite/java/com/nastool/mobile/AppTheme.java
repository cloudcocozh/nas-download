package com.nastool.mobile;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

final class AppTheme {
    static int BG, BG_DEEP, SURFACE, SURFACE_2, STROKE, PRIMARY, PRIMARY_DARK,
            CYAN, TEXT, MUTED, SUCCESS, WARNING, DANGER;
    static void bind(Context c) {
        com.cloudcoco.mteam.SuiteTheme.Palette p = com.cloudcoco.mteam.SuiteTheme.get(c);
        BG=p.bg; BG_DEEP=p.surface; SURFACE=p.surface; SURFACE_2=p.surface2;
        STROKE=p.border; PRIMARY=p.accent; PRIMARY_DARK=p.accent; CYAN=p.accent;
        TEXT=p.ink; MUTED=p.muted; SUCCESS=p.success; WARNING=p.accent; DANGER=p.danger;
    }
    static boolean compact(Context c) { return "compact".equals(com.cloudcoco.mteam.SuiteTheme.style(c)); }
    static boolean poster(Context c) { return "poster".equals(com.cloudcoco.mteam.SuiteTheme.style(c)); }
    static int radius(Context c) { if ("cleanblue".equals(com.cloudcoco.mteam.SuiteTheme.skin(c))) return 4; return compact(c) ? 8 : poster(c) ? 16 : 12; }

    private AppTheme() {}

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable shape(int color, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, Math.min(radiusDp, radius(c))));
        return d;
    }

    static GradientDrawable outline(int color, int strokeColor, float radiusDp, Context c) {
        GradientDrawable d = shape(color, radiusDp, c);
        d.setStroke(dp(c, 1), strokeColor);
        return d;
    }

    static GradientDrawable gradient(int startColor, int endColor, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        d.setCornerRadius(dp(c, Math.min(radiusDp, radius(c))));
        return d;
    }

    static View ripple(Context c, View v, int color, float radiusDp) {
        GradientDrawable content = shape(color, radiusDp, c);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x3374C8FF), content, null));
        return v;
    }

    static TextView text(Context c, String value, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(false);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }

    static Button button(Context c, String value, boolean primary) {
        Button b=new Button(c);b.setText(value);com.cloudcoco.mteam.ActionButtons.apply(b,primary);return b;
    }

    static EditText input(Context c, String hint, boolean password) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(TEXT);
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        e.setBackground(shape(SURFACE_2, 14, c));
        if (password) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
        if (!password && hint.contains("搜索")) com.cloudcoco.mteam.ClearableSearch.attach(e);
        return e;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        int pad = compact(c) ? 8 : 12;
        l.setPadding(dp(c, pad), dp(c, pad), dp(c, pad), dp(c, pad));
        l.setBackground(shape(SURFACE, 20, c));
        l.setElevation(0);
        return l;
    }

    static TextView chip(Context c, String value, int color) {
        TextView t = text(c, value, 12, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 10), dp(c, 5), dp(c, 10), dp(c, 5));
        int fill = Color.argb(34, Color.red(color), Color.green(color), Color.blue(color));
        t.setBackground(shape(fill, 20, c));
        return t;
    }

    static Space spacer(Context c, int dp) {
        Space s = new Space(c);
        s.setLayoutParams(new LinearLayout.LayoutParams(1, AppTheme.dp(c, dp)));
        return s;
    }

    static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    static LinearLayout.LayoutParams weighted(float weight, int height) {
        return new LinearLayout.LayoutParams(0, height, weight);
    }

    static void margin(View v, int left, int top, int right, int bottom, Context c) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) raw).setMargins(dp(c, left), dp(c, top), dp(c, right), dp(c, bottom));
            v.setLayoutParams(raw);
        }
    }
}
