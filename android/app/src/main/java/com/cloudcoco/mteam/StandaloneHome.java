package com.cloudcoco.mteam;

import android.app.Activity;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;
import org.json.*;
import static com.cloudcoco.mteam.Studio.*;

/** Share the suite artwork, pull gesture and pager, but use the owner's actual standalone IDs. */
public final class StandaloneHome extends LinearLayout {
  public interface Actions {
    void tasks(String id);
    void detail(JSONObject task);
    void pause(JSONObject task);
    void sites();
    void refresh(Consumer<Boolean> result);
    void history();
    void terminal();
    void manage();
  }
  final Actions actions;
  final LinearLayout sites;
  private final Activity owner;
  private final HomeOverview overview;
  private final HomePullRefresh pull;
  private final LinearLayout engines;
  private final SuiteTheme.Palette colors;
  private final TextView online;
  private String info="正在读取…";

  public StandaloneHome(Activity a,Actions callbacks,int page){
    super(a);owner=a;actions=callbacks;
    SuiteTheme.prepare(a);SuiteTheme.applyWindow(a);colors=SuiteTheme.get(a);
    setOrientation(VERTICAL);setBackground(SuiteTheme.backdrop(a));
    setOnApplyWindowInsetsListener((v,i)->{
      v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
    });
    LinearLayout header=row(a);header.setPadding(dp(17),dp(8),dp(6),dp(8));
    ImageView logo=new ImageView(a);logo.setImageResource(com.nasdownload.app.R.drawable.ic_suite);
    header.addView(logo,new LayoutParams(dp(39),dp(39)));
    TextView title=label(a,"Nas Download",21,colors.ink,true);title.setLetterSpacing(-.035f);
    title.setPadding(dp(9),0,0,0);title.setSingleLine();title.setAutoSizeTextTypeUniformWithConfiguration(14,22,1,2);
    header.addView(title,new LayoutParams(0,-2,1));
    header.addView(ReferenceUi.action(a,"shell","SSH 终端",actions::terminal),new LayoutParams(dp(48),dp(48)));
    header.addView(ReferenceUi.action(a,"history","操作记录",actions::history),new LayoutParams(dp(48),dp(48)));
    addView(header);
    sites=col(a);panel(sites,21);engines=col(a);engines.setTag("standalone-engines");panel(engines,21);
    online=label(a,"",12,dim(a),true);online.setPadding(dp(8),dp(2),dp(8),dp(2));
    online.setBackground(ReferenceUi.shape(a,soft(a),13));
    ScrollView scroll=new HomeTransferPager.ScrollHost(a);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
    LinearLayout cards=col(a);cards.setPadding(dp(14),dp(5),dp(14),dp(14));scroll.addView(cards);
    overview=new HomeOverview(a,this);overview.restoreTransferPage(page);cards.addView(overview);
    pull=new HomePullRefresh(a,scroll,overview);addView(pull,new LayoutParams(-1,0,1));
    status(engines,"正在读取下载器…",actions::manage);
    status(sites,"正在读取站点…",actions::sites);
  }

  private int dp(int n){return d(owner,n);}
  public int page(){return overview.transferPage();}
  public void close(){pull.resetPull();overview.dispose();}
  private void status(LinearLayout list,String s,Runnable action){
    list.removeAllViews();
    TextView t=label(owner,s,14,colors.muted,false);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),0,dp(12),0);
    t.setOnClickListener(v->action.run());list.addView(t,new LayoutParams(-1,dp(66)));
  }
  LinearLayout ratesPage(int height){
    LinearLayout page=col(owner);
    LinearLayout header=section(owner,"下载器概览","汇总",this::summary);
    header.addView(online,1,new LayoutParams(-2,-2));page.addView(header);
    FrameLayout clip=new FrameLayout(owner);clip.setBackground(ReferenceUi.shape(owner,colors.surface,21));clip.setClipToOutline(true);
    clip.addView(engines,new FrameLayout.LayoutParams(-1,-1));page.addView(clip,new LayoutParams(-1,height));return page;
  }
  void summary(){
    new SuiteDialog.Builder(owner).setTitle("下载器概览").setMessage(info)
      .setPositiveButton("立即刷新",(d,n)->actions.refresh(ok->{}))
      .setNeutralButton("下载器管理",(d,n)->actions.manage()).setNegativeButton("关闭",null).show();
  }
  public void failure(){
    info="本次读取失败，请检查连接后下拉重试。";
    overview.standaloneSnapshot(new JSONArray(),-1,-1,-1,"连接失败");
    online.setText("读取失败");
    status(engines,"读取失败 · 点击重试",()->actions.refresh(ok->{}));status(sites,"站点状态未知",actions::sites);
  }
  public void snapshot(JSONObject tasks,JSONArray instances,JSONArray records){
    JSONObject totals=tasks.optJSONObject("summary");if(totals==null)totals=new JSONObject();
    JSONArray active=tasks.optJSONArray("items");if(active==null)active=new JSONArray();
    int ok=0;
    for(int i=0;i<instances.length();i++)if(instances.optJSONObject(i).has("summary"))ok++;
    int n=instances.length();
    String state=n==0?"尚未配置下载器":ok==n?"已连接":ok+" / "+n+" 在线";
    overview.standaloneSnapshot(active,ok==0&&n>0?-1:tasks.optInt("total",active.length()),
      ok==0?-1:totals.optDouble("download_speed",-1),ok==0?-1:totals.optDouble("upload_speed",-1),state);
    online.setText(ok+"/"+n+" 在线");
    engines.removeAllViews();
    StringBuilder all=new StringBuilder("已连接 "+ok+" / "+n+" 个下载器");
    for(int i=0;i<n;i++){
      JSONObject source=instances.optJSONObject(i),sum=source.optJSONObject("summary");
      String name=source.optString("name","下载器"),id=source.optString("id");
      String detail=sum==null?"暂不可用":"已完成 "+sum.optInt("completed")+" / "+sum.optInt("total")+"   ·   下载中 "+sum.optInt("downloading");
      all.append("\n\n").append(name).append("  ").append(detail);
      if(sum!=null)all.append("\n↓ ").append(rate(sum.optDouble("download_speed"))).append("    ↑ ").append(rate(sum.optDouble("upload_speed")));
      if(i>=4)continue;
      if(i>0)divider(engines,14);
      LinearLayout item=col(owner);item.setPadding(dp(14),0,dp(14),0);item.setGravity(Gravity.CENTER_VERTICAL);
      item.setBackground(ripple(owner,null,12));item.setOnClickListener(v->actions.tasks(id));
      LinearLayout top=row(owner);
      TextView title=label(owner,name,14,colors.ink,true);title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);
      top.addView(title,new LayoutParams(0,-2,1.3f));
      for(boolean down:new boolean[]{true,false}){
        LinearLayout group=row(owner);group.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        group.addView(new ReferenceUi.Glyph(owner,down?"rx":"tx",down?blue(owner):colors.success),new LayoutParams(dp(14),dp(14)));
        TextView v=label(owner,"",14,colors.ink,false);v.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        speedLabel(v,sum==null?-1:sum.optDouble(down?"download_speed":"upload_speed",-1),14,11);
        group.addView(v,new LayoutParams(-2,dp(21)));top.addView(group,new LayoutParams(0,-2,1));
      }
      item.addView(top);item.addView(label(owner,detail,12,colors.muted,false));
      engines.addView(item,new LayoutParams(-1,0,1));
    }
    info=all.toString();
    if(n==0)status(engines,"添加下载器   ›",actions::manage);
    sites.removeAllViews();
    if(records==null||records.length()==0){
      status(sites,records==null?"站点暂不可用 · 查看配置":"配置站点   ›",actions::sites);return;
    }
    LinearLayout strip=row(owner);strip.setPadding(dp(4),dp(9),dp(4),dp(9));
    for(int i=0;i<Math.min(3,records.length());i++){
      JSONObject site=records.optJSONObject(i);String title=site.optString("name","PT");
      if(i>0){View line=new View(owner);line.setBackgroundColor(colors.border);strip.addView(line,new LayoutParams(1,dp(32)));}
      LinearLayout item=col(owner);item.setGravity(Gravity.CENTER);
      TextView mark=label(owner,title.isEmpty()?"P":title.substring(0,title.offsetByCodePoints(0,1)),15,Color.WHITE,true);
      mark.setGravity(Gravity.CENTER);mark.setBackground(ReferenceUi.shape(owner,new int[]{0xff805cdf,0xff427dec,0xffdd792c}[i],10));
      item.addView(mark,new LayoutParams(dp(28),dp(28)));TextView t=label(owner,title,13,colors.ink,true);
      t.setSingleLine();t.setEllipsize(android.text.TextUtils.TruncateAt.END);t.setGravity(Gravity.CENTER);item.addView(t);
      boolean on=site.optBoolean("enabled");
      TextView enabled=label(owner,on?"已启用":"已停用",11,on?colors.success:colors.muted,false);
      enabled.setGravity(Gravity.CENTER);item.addView(enabled);
      item.setOnClickListener(v->actions.sites());strip.addView(item,new LayoutParams(0,-2,1));
    }
    sites.addView(strip);
  }
  private String rate(double v){return android.text.format.Formatter.formatShortFileSize(owner,(long)v)+"/s";}
}
