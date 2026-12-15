package com.cloudcoco.mteam;
import com.nasdownload.app.R;

import android.app.AlertDialog;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

/** App-owned layout and actions; AlertDialog type retained for existing listeners. */
public final class SuiteDialog extends AlertDialog {
  private final Builder spec;
  private final Map<Integer,Button> buttons=new HashMap<>();
  private TextView titleView,messageView;
  private SuiteDialog(Builder builder){super(builder.context);spec=builder;}
  private int dp(int n){return SuiteTheme.dp(getContext(),n);}
  @Override protected void onCreate(Bundle state){
    super.onCreate(state);
    Context c=getContext();SuiteTheme.Palette p=SuiteTheme.get(c);
    int surface=opaque(p.surface,p.bg);
    LinearLayout panel=new LinearLayout(c);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(24),dp(24),dp(24),dp(16));panel.setTag("suite-dialog");
    GradientDrawable background=new GradientDrawable();background.setColor(surface);background.setCornerRadius(dp(24));background.setStroke(dp(1),opaque(p.border,surface));panel.setBackground(background);
    View mark=new View(c);GradientDrawable pill=new GradientDrawable();pill.setColor(p.accent);pill.setCornerRadius(dp(2));mark.setBackground(pill);LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(dp(28),dp(4));ml.bottomMargin=dp(16);panel.addView(mark,ml);
    titleView=SuiteTheme.text(c,spec.title==null?"":spec.title.toString(),20,readable(p.ink,surface));titleView.setTypeface(null,Typeface.BOLD);if(android.os.Build.VERSION.SDK_INT>=28)titleView.setAccessibilityHeading(true);titleView.setTag("suite-dialog-title");
    if(spec.title!=null){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(16);panel.addView(titleView,lp);}
    LinearLayout body=new LinearLayout(c);body.setOrientation(LinearLayout.VERTICAL);
    messageView=SuiteTheme.text(c,spec.message==null?"":spec.message.toString(),15,readable(p.muted,surface));messageView.setLineSpacing(dp(4),1);messageView.setTextIsSelectable(true);messageView.setTag("suite-dialog-message");
    if(spec.message!=null){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(16);body.addView(messageView,lp);}
    if(spec.view!=null){if(spec.view.getParent() instanceof ViewGroup)((ViewGroup)spec.view.getParent()).removeView(spec.view);body.addView(spec.view,new LinearLayout.LayoutParams(-1,-2));}
    int choiceLines=1;if(spec.items!=null)for(CharSequence item:spec.items)if(item!=null&&(item.length()>24||item.toString().contains("\n")))choiceLines=2;
    if(spec.items!=null)for(int i=0;i<spec.items.length;i++){
      final int index=i;Button choice=action(spec.items[i].toString(),false,p,surface);choice.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);choice.setSingleLine(choiceLines==1);choice.setMaxLines(choiceLines);choice.setTooltipText(spec.items[i]);choice.setTag("suite-dialog-choice-"+i);
      choice.setOnClickListener(v->{if(spec.itemListener!=null)spec.itemListener.onClick(this,index);dismiss();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,ActionButtons.height(c,choiceLines));lp.bottomMargin=dp(ActionButtons.GAP_DP);body.addView(choice,lp);
    }
    ScrollView scroll=new ScrollView(c){@Override protected void onMeasure(int w,int h){int screen=getContext().getResources().getDisplayMetrics().heightPixels;int cap=Math.max(dp(72),screen-dp(300)-insetHeight());super.onMeasure(w,MeasureSpec.makeMeasureSpec(cap,MeasureSpec.AT_MOST));}};
    scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.addView(body);panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
    LinearLayout actions=new LinearLayout(c);actions.setOrientation(LinearLayout.VERTICAL);actions.setPadding(0,dp(8),0,0);actions.setTag("suite-dialog-actions");panel.addView(actions,new LinearLayout.LayoutParams(-1,-2));
    boolean pair=spec.labels.size()==2&&spec.labels.containsKey(BUTTON_NEGATIVE)&&spec.labels.containsKey(BUTTON_POSITIVE)
        && c.getResources().getConfiguration().fontScale<=1.2f
        && spec.labels.get(BUTTON_POSITIVE).length()<=6&&spec.labels.get(BUTTON_NEGATIVE).length()<=6
        && c.getResources().getConfiguration().screenWidthDp>=340;
    if(pair)actions.setOrientation(LinearLayout.HORIZONTAL);
    for(int which:pair?new int[]{BUTTON_NEGATIVE,BUTTON_POSITIVE}:new int[]{BUTTON_POSITIVE,BUTTON_NEUTRAL,BUTTON_NEGATIVE}){
      CharSequence label=spec.labels.get(which);if(label==null)continue;
      Button button=action(label.toString(),which==BUTTON_POSITIVE,p,surface);button.setId(which==BUTTON_POSITIVE?android.R.id.button1:which==BUTTON_NEGATIVE?android.R.id.button2:android.R.id.button3);buttons.put(which,button);
      button.setOnClickListener(v->{DialogInterface.OnClickListener listener=spec.listeners.get(which);if(listener!=null)listener.onClick(this,which);dismiss();});
      LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(pair?0:-1,ActionButtons.height(c,1),pair?1:0);
      if(pair&&which==BUTTON_POSITIVE)lp.leftMargin=dp(8);
      lp.topMargin=dp(ActionButtons.GAP_DP);actions.addView(button,lp);
    }
    ScrollView viewport=new ScrollView(c){@Override protected void onMeasure(int w,int h){int cap=Math.max(dp(120),getContext().getResources().getDisplayMetrics().heightPixels-insetHeight()-dp(32));super.onMeasure(w,MeasureSpec.makeMeasureSpec(cap,MeasureSpec.AT_MOST));}};
    viewport.setFillViewport(false);viewport.setBackground(background);viewport.setClipToOutline(true);viewport.addView(panel,new ScrollView.LayoutParams(-1,-2));
    setContentView(viewport);setCancelable(spec.cancelable);setCanceledOnTouchOutside(spec.cancelable);
    Window window=getWindow();if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams attrs=window.getAttributes();attrs.dimAmount=.58f;window.setAttributes(attrs);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);window.setWindowAnimations(c.getSharedPreferences(SuiteTheme.PREFS,0).getBoolean("reduce_motion",false)?0:R.style.SuiteMotionWindow);}
  }
  private int insetHeight(){Window w=getWindow();if(w==null||w.getDecorView().getRootWindowInsets()==null)return 0;android.view.WindowInsets i=w.getDecorView().getRootWindowInsets();return i.getSystemWindowInsetTop()+i.getSystemWindowInsetBottom();}
  @Override public void show(){super.show();if(getWindow()!=null){int screen=getContext().getResources().getDisplayMetrics().widthPixels;getWindow().setLayout(Math.min(dp(560),screen-dp(32)),WindowManager.LayoutParams.WRAP_CONTENT);}}
  @Override public Button getButton(int which){return buttons.get(which);}
  @Override public void setTitle(CharSequence title){super.setTitle(title);if(titleView!=null)titleView.setText(title);}
  @Override public void setMessage(CharSequence message){if(messageView!=null)messageView.setText(message);else super.setMessage(message);}
  private Button action(String label,boolean primary,SuiteTheme.Palette p,int surface){
    Button b=new Button(getContext());b.setText(label);boolean destructive=primary&&spec.title!=null&&spec.title.toString().contains("删除");int bg=primary?opaque(destructive?p.danger:p.accent,surface):opaque(p.surface2,surface);ActionButtons.applyColors(b,bg,readable(primary?p.onAccent:p.ink,bg));b.setFocusable(true);return b;
  }

  private static int opaque(int front,int behind){float a=Color.alpha(front)/255f;return Color.rgb(Math.round(Color.red(front)*a+Color.red(behind)*(1-a)),Math.round(Color.green(front)*a+Color.green(behind)*(1-a)),Math.round(Color.blue(front)*a+Color.blue(behind)*(1-a)));}
  private static double lum(int c){double[] v={Color.red(c)/255d,Color.green(c)/255d,Color.blue(c)/255d};for(int i=0;i<3;i++)v[i]=v[i]<=.04045?v[i]/12.92:Math.pow((v[i]+.055)/1.055,2.4);return .2126*v[0]+.7152*v[1]+.0722*v[2];}
  private static int readable(int preferred,int bg){double a=lum(preferred),b=lum(bg);if((Math.max(a,b)+.05)/(Math.min(a,b)+.05)>=4.5)return preferred;return b>.179?Color.BLACK:Color.WHITE;}
  static int foreground(int preferred,int bg){return readable(preferred,bg);}
  public static class Builder extends AlertDialog.Builder {
    final Context context;CharSequence title,message;View view;CharSequence[] items;DialogInterface.OnClickListener itemListener;boolean cancelable=true;
    final Map<Integer,CharSequence> labels=new HashMap<>();final Map<Integer,DialogInterface.OnClickListener> listeners=new HashMap<>();
    private DialogInterface.OnCancelListener onCancel;private DialogInterface.OnDismissListener onDismiss;
    public Builder(Context context){super(context);this.context=context;}
    @Override public Builder setTitle(CharSequence value){title=value;return this;}
    @Override public Builder setTitle(int value){return setTitle(context.getText(value));}
    @Override public Builder setMessage(CharSequence value){message=value;return this;}
    @Override public Builder setMessage(int value){return setMessage(context.getText(value));}
    @Override public Builder setView(View value){view=value;return this;}
    @Override public Builder setItems(CharSequence[] values,DialogInterface.OnClickListener listener){items=values;itemListener=listener;return this;}
    @Override public Builder setCancelable(boolean value){cancelable=value;return this;}
    @Override public Builder setOnCancelListener(DialogInterface.OnCancelListener listener){onCancel=listener;return this;}
    @Override public Builder setOnDismissListener(DialogInterface.OnDismissListener listener){onDismiss=listener;return this;}
    private Builder button(int which,CharSequence label,DialogInterface.OnClickListener listener){labels.put(which,label);listeners.put(which,listener);return this;}
    @Override public Builder setPositiveButton(CharSequence value,DialogInterface.OnClickListener listener){return button(BUTTON_POSITIVE,value,listener);}
    @Override public Builder setNegativeButton(CharSequence value,DialogInterface.OnClickListener listener){return button(BUTTON_NEGATIVE,value,listener);}
    @Override public Builder setNeutralButton(CharSequence value,DialogInterface.OnClickListener listener){return button(BUTTON_NEUTRAL,value,listener);}
    @Override public Builder setPositiveButton(int value,DialogInterface.OnClickListener listener){return setPositiveButton(context.getText(value),listener);}
    @Override public Builder setNegativeButton(int value,DialogInterface.OnClickListener listener){return setNegativeButton(context.getText(value),listener);}
    @Override public Builder setNeutralButton(int value,DialogInterface.OnClickListener listener){return setNeutralButton(context.getText(value),listener);}
    @Override public AlertDialog create(){SuiteDialog result=new SuiteDialog(this);if(onCancel!=null)result.setOnCancelListener(onCancel);if(onDismiss!=null)result.setOnDismissListener(onDismiss);return result;}
    @Override public AlertDialog show(){AlertDialog result=create();result.show();return result;}
  }
}
