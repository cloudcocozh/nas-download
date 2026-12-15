package com.cloudcoco.mteam;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Independent style and light/dark controls; changes never touch credentials. */
public final class SettingsActivity extends Activity {
  private final java.util.concurrent.ExecutorService io=java.util.concurrent.Executors.newSingleThreadExecutor(); private org.json.JSONObject capabilities,overview; private String diagnostic=""; private boolean disposed,checking;
  private String page="",selectedSite="mteam";
  private String appearance="";private SuiteTheme.Palette p;private ScrollView scroll;
  @Override public void onCreate(Bundle saved){SuiteTheme.prepare(this);super.onCreate(saved);render();}
  @Override protected void onResume(){super.onResume();if(!SuiteTheme.signature(this).equals(appearance))render();}
  @Override protected void onDestroy(){disposed=true;io.shutdownNow();super.onDestroy();}
  @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);render();}
  private int dp(int n){return SuiteTheme.dp(this,n);}
  private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
  private TextView text(String s,int size,int color){return SuiteTheme.text(this,s,size,color);}
  private void render(){
    int y=scroll==null?0:scroll.getScrollY();SuiteTheme.prepare(this);SuiteTheme.applyWindow(this);p=SuiteTheme.get(this);appearance=SuiteTheme.signature(this);
    LinearLayout root=column();root.setBackground(SuiteTheme.backdrop(this));root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
    String title=page.isEmpty()?"设置":page;
    root.addView(SuiteTheme.header(this,text(title,25,p.ink),this::onBackPressed,null));
    scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout body=column();body.setPadding(dp(14),dp(3),dp(14),dp(20));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    if(page.isEmpty()){
      deviceCard(body);
      groupLabel(body,"站点与任务");LinearLayout g=group(body);
      entry(g,"globe","站点管理","馒头、HDFans、OurBits",()->open("站点管理"));
      entry(g,"download","下载器管理","主下载器与三个刷流下载器",()->open("下载器管理"));
      entry(g,"calendar","签到与刷流","按站点分别管理",()->open("签到与刷流"));
      groupLabel(body,"使用偏好");g=group(body);
      entry(g,"moon","外观与显示","",()->open("外观与显示"));
      LinearLayout appearanceRow=(LinearLayout)g.getChildAt(0);
      appearanceRow.addView(text("system".equals(SuiteTheme.mode(this))?"跟随系统":"dark".equals(SuiteTheme.mode(this))?"深色":"浅色",12,p.muted),2);
      entry(g,"bell","下载完成提醒","",()->open("通知与提醒"));
      LinearLayout reminders=(LinearLayout)g.getChildAt(g.getChildCount()-1);
      reminders.setTag("settings-通知与提醒");reminders.setContentDescription("下载完成提醒，打开通知与提醒设置");
      reminders.removeViewAt(reminders.getChildCount()-1);
      Switch master=new Switch(this);
      android.content.res.ColorStateList activeColors=new android.content.res.ColorStateList(
        new int[][]{new int[]{android.R.attr.state_checked},new int[0]},
        new int[]{Studio.blue(this),p.dark?0xff52647d:0xffa5b0c1});
      android.graphics.drawable.GradientDrawable track=ReferenceUi.shape(this,0xffa5b0c1,14);
      track.setSize(dp(42),dp(25));master.setTrackDrawable(track);master.setTrackTintList(activeColors);
      android.graphics.drawable.GradientDrawable knob=ReferenceUi.shape(this,android.graphics.Color.WHITE,12);
      knob.setSize(dp(19),dp(19));master.setThumbDrawable(new android.graphics.drawable.InsetDrawable(knob,dp(3)));
      master.setThumbTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE));
      master.setSplitTrack(false);master.setSwitchMinWidth(dp(43));master.setContentDescription("下载完成提醒");
      master.setChecked(SuiteNotifications.anyEnabled(this)&&SuiteNotifications.allowed(this)&&SuiteNotifications.prefs(this).getBoolean("event_completed",true));
      master.setOnCheckedChangeListener((control,value)->{
        if(value&&(!SuiteNotifications.anyEnabled(this)||!SuiteNotifications.allowed(this))){
          open("通知与提醒");return;
        }
        SuiteNotifications.prefs(this).edit().putBoolean("event_completed",value).apply();
      });
      reminders.addView(master,new LinearLayout.LayoutParams(-2,dp(44)));
      groupLabel(body,"连接与维护");g=group(body);
      entry(g,"shell","SSH 终端","",()->SuiteNavigation.ssh(this));
      entry(g,"pulse","存储与诊断","",()->open("存储与诊断"));
    }else if(page.equals("站点管理")||page.equals("签到与刷流")){
      LinearLayout g=group(body);String[] ids={"mteam","hdfans","ourbits"},names={"馒头","HDFans","OurBits"};for(int i=0;i<ids.length;i++){final String id=ids[i],name=names[i];entry(g,"globe",name,"刷流控制、签到与保活",()->{selectedSite=id;open(name+"管理");});}
    }else if(page.endsWith("管理")&&!page.equals("下载器管理")){
      LinearLayout g=group(body);entry(g,"terminal","刷流控制","状态、规则与手动检查",()->{if(selectedSite.equals("mteam"))startActivity(new android.content.Intent(this,MteamControlActivity.class));else startActivity(new android.content.Intent(this,PtActivity.class).putExtra("site",selectedSite).putExtra("mode","brush"));});entry(g,"bell","签到与保活","计划、最近结果与手动执行",()->startActivity(new android.content.Intent(this,PtActivity.class).putExtra("site",selectedSite).putExtra("mode","signin")));if(selectedSite.equals("mteam"))entry(g,"link","网页登录与每日保活","管理已保存的网页会话",()->SuiteNavigation.nasBrowser(this));
    }else if(page.equals("下载器管理")){
      LinearLayout g=group(body);for(String id:new String[]{"1","2","3","4"})entry(g,"download",DownloadScope250.name(id),"查看任务与传输状态",()->SuiteNavigation.downloads(this,id));
    }else if(page.equals("账号与连接")){
      LinearLayout g=group(body);entry(g,"link","NAS / PT 服务连接","账号与下载目录",()->startActivity(new android.content.Intent(this,MainActivity.class).putExtra("suite_destination","account")));entry(g,"search","NAS 搜索账号","连接与登录设置",()->startActivity(new android.content.Intent(this,com.nastool.mobile.MainActivity.class).putExtra("reference_settings",true)));entry(g,"terminal","SSH 主机与安全设置","已保存主机与认证方式",()->SuiteNavigation.ssh(this));
    }else if(page.equals("外观与显示")){
      android.content.SharedPreferences launch=getSharedPreferences("navigation",0);
      entry(group(body),"display","启动页面",launch.getBoolean("overview",true)?"首页":"PT 海报浏览",
        ()->new SuiteDialog.Builder(this).setTitle("启动页面").setItems(new String[]{"PT 海报浏览","首页"},(d,i)->{
          launch.edit().putBoolean("overview",i==1).apply();render();
        }).setNegativeButton("取消",null).show());
    section(body,"资源展示","默认展示方式；馒头与全站搜索可各自保存展示和筛选方案。");
    styleCard(body,"xl","超大图","宽幅封面 · 沉浸浏览",p.accent);
    styleCard(body,"grid","大图","双列海报 · 内容优先",p.accent);
    styleCard(body,"list","列表","紧凑列表 · 快速查找",p.accent);
    section(body,"外观","应用于全部页面、弹窗和 SSH 终端。");
    section(body,"界面皮肤","只更换外观；原有经典皮肤仍是默认选项。浅色 / 深色模式对所有皮肤生效。");
    for(String key:SuiteTheme.SKINS)skinCard(body,key);
    RadioGroup modes=new RadioGroup(this);modes.setOrientation(LinearLayout.VERTICAL);modes.setPadding(dp(12),dp(4),dp(12),dp(4));modes.setBackground(SuiteTheme.shape(this,p.surface,p.radius));
    String[] keys={"system","light","dark"},labels={"跟随系统","浅色","炭黑"};
    for(int n=0;n<keys.length;n++){final String key=keys[n];RadioButton r=new RadioButton(this);r.setId(View.generateViewId());r.setText(labels[n]);r.setTextSize(14);r.setTextColor(p.ink);r.setButtonTintList(android.content.res.ColorStateList.valueOf(p.accent));r.setTag("mode-"+key);r.setMinHeight(dp(48));modes.addView(r);r.setChecked(key.equals(SuiteTheme.mode(this)));r.setOnClickListener(v->{SuiteTheme.setMode(this,key);render();});}body.addView(modes);
    section(body,"动效与触控","保留滑动切换；减少动效时直接切换。也遵循系统动画设置。");
    toggle(body,"减少过渡动画",getSharedPreferences(SuiteTheme.PREFS,0).getBoolean("reduce_motion",false),value->{getSharedPreferences(SuiteTheme.PREFS,0).edit().putBoolean("reduce_motion",value).apply();render();});
    }else if(page.equals("通知与提醒")){
    section(body,"下载提醒","按下载器开启。首次读取不提醒历史完成任务；后台定期检查由系统调度，可能延迟。");
    for(String id:new String[]{"1","2","3","4"})toggle(body,SuiteNotifications.name(id),SuiteNotifications.enabled(this,id),value->{SuiteNotifications.setEnabled(this,id,value);if(value&&!SuiteNotifications.allowed(this)){if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},250);else startActivity(new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}});
    toggle(body,"下载完成",SuiteNotifications.prefs(this).getBoolean("event_completed",true),v->SuiteNotifications.prefs(this).edit().putBoolean("event_completed",v).apply());
    toggle(body,"剩余空间低于 10 GiB",SuiteNotifications.prefs(this).getBoolean("event_space",true),v->SuiteNotifications.prefs(this).edit().putBoolean("event_space",v).apply());
    toggle(body,"持续读取失败",SuiteNotifications.prefs(this).getBoolean("event_error",true),v->SuiteNotifications.prefs(this).edit().putBoolean("event_error",v).apply());
    TextView permission=text(SuiteNotifications.allowed(this)?"系统通知权限已允许":"系统通知尚未允许，开启提醒时可授权",12,p.muted);body.addView(permission);
    }else if(page.equals("存储与诊断")){
    section(body,"图片缓存","仅清理可重新加载的图片，不影响登录、下载任务和搜索记录。");
    TextView cache=text("正在计算缓存…",12,p.muted);body.addView(cache);io.execute(()->{long bytes=ImageCacheTools.size(this);runOnUiThread(()->{if(!disposed)cache.setText(String.format(java.util.Locale.CHINA,"图片缓存 %.1f MiB",bytes/1048576d));});});
    link(body,"清理图片缓存",()->new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("清理图片缓存？").setMessage("图片会在下次查看时重新加载，账号和任务保持不变。").setNegativeButton("取消",null).setPositiveButton("清理",(d,w)->{cache.setText("正在清理…");io.execute(()->{ImageCacheTools.clear(this);long bytes=ImageCacheTools.size(this);runOnUiThread(()->{if(!disposed)cache.setText(String.format(java.util.Locale.CHINA,"已清理 · 当前 %.1f MiB",bytes/1048576d));});});}).show());
    section(body,"版本与诊断","当前版本："+SuiteTheme.version(this));
    link(body,"本版更新内容",()->new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("Nas Download "+SuiteTheme.version(this)).setMessage(ServiceDiagnostics.changes()).setPositiveButton("知道了",null).show());
    link(body,"连接线路与耗时",()->NasRoute.show(this));
    link(body,"检查后端兼容与连接",this::checkServices);
    link(body,"查看并复制诊断信息",()->{String report=ServiceDiagnostics.report(this,capabilities,overview)+diagnostic;new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("诊断信息").setMessage(report).setNegativeButton("关闭",null).setPositiveButton("复制",(d,w)->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Nas Download 诊断",report));Toast.makeText(this,"已复制已脱敏的诊断信息",Toast.LENGTH_SHORT).show();}).show();});    }
    if(page.isEmpty()){TextView version=text("Nas Download · "+SuiteTheme.version(this),12,p.muted);version.setTag("settings-version");version.setGravity(Gravity.CENTER);version.setPadding(0,dp(20),0,dp(8));body.addView(version);}
    root.addView(SuiteTheme.navigation(this,"settings"));setContentView(root);root.requestApplyInsets();scroll.post(()->scroll.scrollTo(0,y));
  }
  private void deviceCard(LinearLayout body){
    LinearLayout card=group(body);
    entry(card,"terminal","账号与连接","NAS 与搜索服务",()->open("账号与连接"));
    LinearLayout row=(LinearLayout)card.getChildAt(0);
    LinearLayout words=(LinearLayout)row.getChildAt(1);
    TextView title=(TextView)words.getChildAt(0),subtitle=(TextView)words.getChildAt(1);
    TextView state=text("连接中",12,p.muted);state.setPadding(0,0,dp(8),0);row.addView(state,2);
    io.execute(()->{
      ApiClient api=null;
      try{
        api=SavedConnection.create(this);
        String device=api.origin.host();
        org.json.JSONArray list=api.call("/overview",null).getJSONArray("downloaders");
        String path=NasRoute.pathLabel(api.origin)+" · "+list.length()+" 个下载器";
        runOnUiThread(()->{
          if(disposed)return;
          title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setText(device);
          subtitle.setText(path);state.setText("已连接");state.setTextColor(p.success);
        });
      }catch(Exception e){runOnUiThread(()->{if(!disposed)state.setText("检查连接");});}
      finally{if(api!=null)api.transport.dispatcher().cancelAll();}
    });
  }
  private void open(String next){page=next;scroll=null;render();}
  private void groupLabel(LinearLayout body,String label){TextView t=text(label,13,p.muted);t.setTypeface(null,Typeface.BOLD);t.setPadding(dp(4),dp(13),0,dp(6));body.addView(t);}
  private LinearLayout group(LinearLayout body){LinearLayout g=column();Studio.panel(g,20);body.addView(g,new LinearLayout.LayoutParams(-1,-2));return g;}
  private void entry(LinearLayout group,String icon,String title,String sub,Runnable action){
    if(group.getChildCount()>0)Studio.divider(group,58);
    LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(6),dp(12),dp(6));row.setMinimumHeight(dp(58));row.setContentDescription(title);row.setTag("settings-"+title);row.addView(Studio.tile(this,icon),new LinearLayout.LayoutParams(dp(34),dp(34)));
    LinearLayout words=column();words.setPadding(dp(11),0,dp(8),0);TextView name=text(title,14,p.ink);name.setTypeface(null,Typeface.BOLD);words.addView(name);TextView hint=text(sub,12,p.muted);hint.setPadding(0,dp(3),0,0);if(!sub.isEmpty())words.addView(hint);row.addView(words,new LinearLayout.LayoutParams(0,-2,1));row.addView(new ReferenceUi.Glyph(this,"chevron",p.muted),new LinearLayout.LayoutParams(dp(16),dp(20)));row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x222563eb),null,ReferenceUi.shape(this,-1,0)));row.setFocusable(true);row.setOnClickListener(v->action.run());group.addView(row);
  }
  private void section(LinearLayout body,String title,String sub){TextView h=text(title,14,p.ink);h.setTypeface(null,Typeface.BOLD);h.setPadding(0,dp(16),0,dp(6));body.addView(h);TextView t=text(sub,12,p.muted);t.setPadding(0,0,0,dp(12));body.addView(t);}
  private void styleCard(LinearLayout body,String key,String title,String description,int accent){
    boolean selected=key.equals(SuiteTheme.layout(this));LinearLayout card=new LinearLayout(this);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(10),dp(8),dp(10),dp(8));android.graphics.drawable.GradientDrawable bg=SuiteTheme.shape(this,p.surface,p.radius);bg.setStroke(dp(selected?2:1),selected?p.accent:p.border);card.setBackground(bg);card.setTag("layout-"+key);card.setContentDescription(title);card.setSelected(selected);card.setFocusable(true);card.setClickable(true);
    LinearLayout preview=column();preview.setPadding(dp(7),dp(7),dp(7),dp(7));preview.setBackground(SuiteTheme.shape(this,p.surface2,6));
    for(int n=0;n<3;n++){LinearLayout row=new LinearLayout(this);for(int c=0;c<("grid".equals(key)?2:1);c++){View v=new View(this);v.setBackground(SuiteTheme.shape(this,n==0?accent:p.border,3));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp("list".equals(key)?5:9),1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(v,lp);}preview.addView(row);}card.addView(preview,new LinearLayout.LayoutParams(dp(50),dp(44)));
    LinearLayout words=column();words.setPadding(dp(14),0,dp(4),0);TextView label=text(title,14,p.ink);label.setTypeface(null,Typeface.BOLD);words.addView(label);TextView sub=text(description,12,p.muted);sub.setPadding(0,dp(5),0,0);words.addView(sub);card.addView(words,new LinearLayout.LayoutParams(0,-2,1));TextView mark=text(selected?"✓":"○",22,selected?p.accent:p.muted);card.addView(mark);card.setOnClickListener(v->{SuiteTheme.setLayout(this,key);render();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);body.addView(card,lp);
  }
  private void skinCard(LinearLayout body,String key){
    boolean selected=key.equals(SuiteTheme.skin(this));SuiteTheme.Palette sample=SuiteTheme.palette(this,key);
    LinearLayout card=new LinearLayout(this);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(12),dp(10),dp(12),dp(10));
    android.graphics.drawable.GradientDrawable background=SuiteTheme.shape(this,p.surface,p.radius);background.setStroke(dp(selected?2:1),selected?p.accent:p.border);card.setBackground(background);
    card.setTag("skin-"+key);card.setContentDescription(SuiteTheme.skinLabel(key));card.setSelected(selected);card.setFocusable(true);card.setClickable(true);
    LinearLayout swatches=new LinearLayout(this);swatches.setOrientation(LinearLayout.VERTICAL);swatches.setGravity(Gravity.CENTER);swatches.setPadding(dp(5),dp(5),dp(5),dp(5));
    swatches.setBackground(SuiteTheme.shape(this,sample.bg,8));
    int[] colors={sample.accent,sample.surface,sample.border};
    for(int color:colors){View dot=new View(this);android.graphics.drawable.GradientDrawable chip=SuiteTheme.shape(this,color,5);chip.setStroke(dp(1),sample.border);dot.setBackground(chip);LinearLayout.LayoutParams dotLp=new LinearLayout.LayoutParams(dp(22),dp(7));dotLp.bottomMargin=dp(3);swatches.addView(dot,dotLp);}
    card.addView(swatches,new LinearLayout.LayoutParams(dp(42),dp(42)));
    LinearLayout words=column();words.setPadding(dp(12),0,dp(6),0);TextView label=text(SuiteTheme.skinLabel(key),14,p.ink);label.setTypeface(null,Typeface.BOLD);words.addView(label);
    TextView description=text(SuiteTheme.skinDescription(key),12,p.muted);description.setPadding(0,dp(4),0,0);words.addView(description);
    card.addView(words,new LinearLayout.LayoutParams(0,-2,1));TextView mark=text(selected?"✓":"○",20,selected?p.accent:p.muted);card.addView(mark);
    card.setOnClickListener(v->{SuiteTheme.setSkin(this,key);render();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(card,lp);
  }
  private void link(LinearLayout body,String label,Runnable action){TextView t=text(label+"  ›",15,p.ink);t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(16),0,dp(16),0);t.setBackground(SuiteTheme.shape(this,p.surface,p.radius));t.setMinHeight(dp(48));t.setOnClickListener(v->action.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(t,lp);}
  private void toggle(LinearLayout body,String label,boolean value,java.util.function.Consumer<Boolean> change){
    Switch s=new Switch(this);s.setText(label);s.setTextColor(p.ink);s.setTextSize(14);s.setPadding(dp(12),dp(4),dp(12),dp(4));s.setMinHeight(dp(48));s.setChecked(value);s.setOnCheckedChangeListener((button,checked)->change.accept(checked));body.addView(s);
  }
  private void extras(LinearLayout body){
    section(body,"动效与触控","保留滑动切换；减少动效时直接切换。也遵循系统动画设置。");
    toggle(body,"减少过渡动画",getSharedPreferences(SuiteTheme.PREFS,0).getBoolean("reduce_motion",false),value->{getSharedPreferences(SuiteTheme.PREFS,0).edit().putBoolean("reduce_motion",value).apply();render();});
    section(body,"图片缓存","仅清理可重新加载的图片，不影响登录、下载任务和搜索记录。");
    TextView cache=text("正在计算缓存…",12,p.muted);body.addView(cache);io.execute(()->{long bytes=ImageCacheTools.size(this);runOnUiThread(()->{if(!disposed)cache.setText(String.format(java.util.Locale.CHINA,"图片缓存 %.1f MiB",bytes/1048576d));});});
    link(body,"清理图片缓存",()->new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("清理图片缓存？").setMessage("图片会在下次查看时重新加载，账号和任务保持不变。").setNegativeButton("取消",null).setPositiveButton("清理",(d,w)->{cache.setText("正在清理…");io.execute(()->{ImageCacheTools.clear(this);long bytes=ImageCacheTools.size(this);runOnUiThread(()->{if(!disposed)cache.setText(String.format(java.util.Locale.CHINA,"已清理 · 当前 %.1f MiB",bytes/1048576d));});});}).show());
    section(body,"下载提醒","按下载器开启。首次读取不提醒历史完成任务；后台定期检查由系统调度，可能延迟。");
    for(String id:new String[]{"1","2","3","4"})toggle(body,SuiteNotifications.name(id),SuiteNotifications.enabled(this,id),value->{SuiteNotifications.setEnabled(this,id,value);if(value&&!SuiteNotifications.allowed(this)){if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},250);else startActivity(new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}});
    toggle(body,"下载完成",SuiteNotifications.prefs(this).getBoolean("event_completed",true),v->SuiteNotifications.prefs(this).edit().putBoolean("event_completed",v).apply());
    toggle(body,"剩余空间低于 10 GiB",SuiteNotifications.prefs(this).getBoolean("event_space",true),v->SuiteNotifications.prefs(this).edit().putBoolean("event_space",v).apply());
    toggle(body,"持续读取失败",SuiteNotifications.prefs(this).getBoolean("event_error",true),v->SuiteNotifications.prefs(this).edit().putBoolean("event_error",v).apply());
    TextView permission=text(SuiteNotifications.allowed(this)?"系统通知权限已允许":"系统通知尚未允许，开启提醒时可授权",12,p.muted);body.addView(permission);
    section(body,"版本与诊断","当前版本："+SuiteTheme.version(this));
    link(body,"本版更新内容",()->new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("Nas Download "+SuiteTheme.version(this)).setMessage(ServiceDiagnostics.changes()).setPositiveButton("知道了",null).show());
    link(body,"连接线路与耗时",()->NasRoute.show(this));
    link(body,"检查后端兼容与连接",this::checkServices);
    link(body,"查看并复制诊断信息",()->{String report=ServiceDiagnostics.report(this,capabilities,overview)+diagnostic;new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("诊断信息").setMessage(report).setNegativeButton("关闭",null).setPositiveButton("复制",(d,w)->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Nas Download 诊断",report));Toast.makeText(this,"已复制已脱敏的诊断信息",Toast.LENGTH_SHORT).show();}).show();});
  }
  private void checkServices(){
    if(checking)return;checking=true;Toast.makeText(this,"正在检查后端版本与连接",Toast.LENGTH_SHORT).show();
    io.execute(()->{ApiClient api=null;org.json.JSONObject cap=null,snapshot=null;String error=null,reason="";
      try{api=SavedConnection.create(this);cap=api.call("/capabilities",null);snapshot=api.call("/overview",null);}catch(Exception e){error=ConnectionIssue.message(e);reason=ConnectionIssue.diagnostic(e);}finally{if(api!=null)api.transport.dispatcher().cancelAll();}
      final org.json.JSONObject result=cap,stats=snapshot;final String failure=error,category=reason;
      runOnUiThread(()->{checking=false;if(disposed)return;capabilities=result;overview=stats;diagnostic=category.isEmpty()?"":"\n最近连接错误: "+category;String connection=result==null&&failure!=null?"尚未连接到后端":ServiceDiagnostics.compatibility(SuiteTheme.version(this),result);new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("连接检查").setMessage(connection+(failure==null?"\n\n"+ServiceDiagnostics.report(this,result,stats):"\n\n"+failure)).setPositiveButton("知道了",null).show();});
    });
  }
  @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==250){SuiteNotifications.schedule(this);render();}}
  @Override public void onBackPressed(){if(page.isEmpty()){SuiteNavigation.home(this);return;}if(page.endsWith("管理")&&!page.equals("站点管理")&&!page.equals("下载器管理"))open("站点管理");else open("");}
}
