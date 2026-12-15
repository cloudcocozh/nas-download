package com.cloudcoco.mteam;

import android.app.*;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** A single scrolling document with compact, app-owned navigation. */
final class TaskDetailsDialog extends Dialog {
  private final Button refresh;
  TaskDetailsDialog(Activity host,View content,String copyLabel,Runnable copy){
    super(host);requestWindowFeature(Window.FEATURE_NO_TITLE);
    SuiteTheme.Palette p=SuiteTheme.get(host);LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(12),dp(8),dp(12),dp(8));
    GradientDrawable bg=new GradientDrawable();bg.setColor(p.surface);bg.setCornerRadius(dp(18));panel.setBackground(bg);
    LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);
    TextView title=SuiteTheme.text(host,"任务详情",17,p.ink);title.setTypeface(null,android.graphics.Typeface.BOLD);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
    header.setPadding(0,dp(6),0,dp(12));panel.addView(header);
    panel.addView(content,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout actions=new LinearLayout(host);actions.setTag("task-detail-actions");actions.setPadding(0,dp(8),0,0);refresh=action("刷新资料",p);refresh.setTag("task-detail-refresh");Button path=action("复制路径",p);path.setTag("task-detail-copy");path.setContentDescription(copyLabel);path.setTooltipText(copyLabel);path.setOnClickListener(v->copy.run());Button close=action("关闭",p);close.setTag("task-detail-close");close.setOnClickListener(v->dismiss());
    for(Button button:new Button[]{refresh,path,close}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,ActionButtons.height(host,1),1);if(actions.getChildCount()>0)lp.leftMargin=dp(ActionButtons.GAP_DP);actions.addView(button,lp);}panel.addView(actions);
    setContentView(panel);setCanceledOnTouchOutside(true);
  }
  private int dp(int value){return SuiteTheme.dp(getContext(),value);}
  private Button action(String label,SuiteTheme.Palette p){
    Button b=new Button(getContext());b.setText(label);ActionButtons.apply(b,false);return b;
  }
  Button getButton(int which){return refresh;}
  @Override public void show(){super.show();Window w=getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.45f);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);android.util.DisplayMetrics m=getContext().getResources().getDisplayMetrics();w.setLayout(Math.min(m.widthPixels-dp(24),dp(680)),m.heightPixels-dp(112));w.setGravity(Gravity.CENTER);}}
}
