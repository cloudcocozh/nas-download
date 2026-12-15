package com.cloudcoco.mteam;
import com.nasdownload.app.R;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

/** Shared native entry point. Does not connect, authenticate or send commands on launch. */
public final class SuiteActivity extends Activity {
  private int INK, BLUE, MUTED, BG;
  private SuiteTheme.Palette palette;
  private HomePullRefresh pull;
  private String appearance=""; private HomeOverview overview;private boolean foreground;
  private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
  private TextView text(String value, int size, int color) {
    TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color);
    return view;
  }
  @Override public void onCreate(Bundle saved) {
    SuiteTheme.prepare(this);
    super.onCreate(saved);
    render();
    if(saved!=null)overview.restoreTransferPage(saved.getInt("transferPage",0));
    if(saved==null && isTaskRoot() && android.content.Intent.ACTION_MAIN.equals(getIntent().getAction())
        && !getSharedPreferences("navigation",0).getBoolean("overview",true)) SuiteNavigation.mteam(this);
  }
  @Override protected void onResume(){super.onResume();if(!SuiteTheme.signature(this).equals(appearance))render();foreground=true;
    TextView log=getWindow().getDecorView().findViewWithTag("home-receipts");
    if(log!=null)BatchJournal.updateLink(this,log);
    if(overview!=null)overview.start();SuiteNotifications.schedule(this);}
  @Override protected void onPause(){foreground=false;if(pull!=null)pull.resetPull();if(overview!=null)overview.stop();super.onPause();}
  @Override protected void onDestroy(){if(overview!=null)overview.dispose();super.onDestroy();}
  @Override public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);if(!SuiteTheme.signature(this).equals(appearance))render();}
  @Override protected void onSaveInstanceState(Bundle out){
    super.onSaveInstanceState(out);
    if(overview!=null)out.putInt("transferPage",overview.transferPage());
  }
  private void render(){
    int page=overview==null?0:overview.transferPage();
    if(overview!=null)overview.dispose();
    SuiteTheme.prepare(this);SuiteTheme.applyWindow(this);palette=SuiteTheme.get(this);appearance=SuiteTheme.signature(this);
    INK=palette.ink;BLUE=palette.accent;MUTED=palette.muted;BG=palette.bg;
    LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackground(SuiteTheme.backdrop(this));
    root.setOnApplyWindowInsetsListener((v,insets)->{
      v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
      return insets;
    });
    LinearLayout header=Studio.row(this);header.setPadding(dp(17),dp(8),dp(6),dp(8));header.setTag("suite-header");
    ImageView logo=new ImageView(this);
    logo.setTag("home-brand");
    logo.setImageResource(R.drawable.ic_suite);
    logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
    header.addView(logo,new LinearLayout.LayoutParams(dp(39),dp(39)));
    TextView title=Studio.label(this,"Nas Download",21,INK,true);title.setLetterSpacing(-.035f);
    title.setPadding(dp(9),0,0,0);title.setSingleLine();title.setAutoSizeTextTypeUniformWithConfiguration(14,22,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
    header.addView(ReferenceUi.action(this,"shell","SSH 终端",()->SuiteNavigation.ssh(this)),new LinearLayout.LayoutParams(dp(48),dp(48)));
    FrameLayout history=(FrameLayout)ReferenceUi.action(this,"history","下载记录",()->BatchJournal.show(this));
    TextView log=text("",10,BLUE);log.setTag("home-receipts");log.setVisibility(android.view.View.GONE);
    FrameLayout.LayoutParams dot=new FrameLayout.LayoutParams(dp(8),dp(8),Gravity.END|Gravity.TOP);
    dot.setMargins(0,dp(8),dp(7),0);history.addView(log,dot);
    header.addView(history,new LinearLayout.LayoutParams(dp(48),dp(48)));
    root.addView(header);
    ScrollView scroll=new HomeTransferPager.ScrollHost(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
    LinearLayout cards=Studio.col(this);scroll.addView(cards);cards.setPadding(dp(14),dp(5),dp(14),dp(14));
    overview=new HomeOverview(this);overview.restoreTransferPage(page);cards.addView(overview);
    pull=new HomePullRefresh(this,scroll,overview);
    root.addView(pull,new LinearLayout.LayoutParams(-1,0,1));
    Button help=new Button(this);help.setAllCaps(false);help.setText("首次使用与连接设置");ActionButtons.apply(help,false);
    help.setBackgroundColor(android.graphics.Color.TRANSPARENT);help.setStateListAnimator(null);help.setElevation(0);help.setTextSize(13);help.setMinHeight(dp(48));
    help.setOnClickListener(v->new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("首次使用与连接")
      .setMessage("此模式需要兼容的 HTTPS 移动服务。点下载连接自己的服务端，搜索和 SSH 需分别配置。独立版请返回上一页。")
      .setPositiveButton("知道了",null).show());
    logo.setContentDescription("首次使用与连接设置");logo.setFocusable(true);logo.setOnClickListener(v->help.performClick());
    root.addView(SuiteTheme.navigation(this,"home"));
    setContentView(root);root.requestApplyInsets();if(foreground)overview.start();
  }
  @Override public void onBackPressed() { finish(); }
}
