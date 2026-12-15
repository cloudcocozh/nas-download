package com.nasdownload.app;

import android.content.Intent;
import android.widget.*;
import com.cloudcoco.mteam.StandaloneHome;
import com.cloudcoco.mteam.SuiteTheme;
import com.cloudcoco.mteam.SuiteActivity;
import java.util.function.Consumer;
import org.json.*;

/** Read-only snapshots from the standalone API. No sign-in checks or task writes on refresh. */
final class Dashboard implements StandaloneHome.Actions {
    private final MainActivity a;
    private StandaloneHome home;
    private int page;
    Dashboard(MainActivity owner){a=owner;}
    void close(){
        if(home!=null){page=home.page();home.close();home=null;}
    }
    void open(){
        a.cancelSiteSearch();
        close();
        a.viewEpoch++;
        a.search=null;
        a.status=new TextView(a);
        home=new StandaloneHome(a,this,page);
        home.addView(navigation("home"));
        a.setContentView(home);
        home.requestApplyInsets();
        refresh(ok->{});
    }
    LinearLayout navigation(String key){
        LinearLayout bar=SuiteTheme.navigation(a,key);
        Runnable[] actions={this::open,this::sites,a::siteSearch,()->tasks("all"),this::settings};
        for(int i=0;i<actions.length;i++){
            final Runnable action=actions[i];
            bar.getChildAt(i).setOnClickListener(v->{
                if(a.busy){Toast.makeText(a,"正在读取，请稍候",Toast.LENGTH_SHORT).show();return;}
                a.cancelSiteSearch();action.run();
            });
        }
        return bar;
    }
    void settings(){
        a.screen("设置");
        a.body.addView(a.button("下载器管理",this::manage));
        a.body.addView(a.button("站点配置",this::sites));
        a.body.addView(a.button("签到与刷流",()->new AutomationUi(a).list()));
        a.body.addView(a.button("SSH 终端",this::terminal));
        a.body.addView(a.button("高级连接 · 移动服务",this::advanced));
        a.body.addView(a.button("设备、配对与退出登录",a::menu));
        a.body.addView(a.text("Nas Download "+SuiteTheme.version(a),13,a.muted));
    }
    void advanced(){
        a.startActivity(new Intent(a,SuiteActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }
    void welcomeAdvanced(){
        new com.cloudcoco.mteam.SuiteDialog.Builder(a).setTitle("连接移动服务")
            .setMessage("已有兼容的 HTTPS 移动服务时，可使用多站点 PT、批量任务、四下载器和刷流管理。独立版服务请使用「连接已有 NAS」。两种连接分别登录。")
            .setPositiveButton("进入",(d,i)->advanced()).setNegativeButton("取消",null).show();
    }
    public void tasks(String id){a.chosen=id;a.state="all";a.home();}
    public void detail(JSONObject item){a.detail(item);}
    public void pause(JSONObject item){a.action(item,"pause",false);}
    public void history(){a.history();}
    public void sites(){a.siteManage();}
    public void manage(){a.manage();}
    public void terminal(){a.startActivity(new Intent(a,com.cloudcoco.nasssh.MainActivity.class));}
    boolean visible(){return home!=null;}
    private JSONObject readSnapshot() throws Exception {
        JSONArray clients=a.api.request("GET","/downloaders",null).getJSONArray("items");
        JSONObject tasks=a.api.request("GET","/tasks?state=downloading&limit=2",null);
        JSONArray errors=tasks.optJSONArray("errors");
        boolean partial=false;
        for(int i=0;i<clients.length();i++){
            JSONObject row=clients.getJSONObject(i);
            String id=row.getString("id");
            try{
                if(errors!=null)for(int j=0;j<errors.length();j++)
                    if(id.equals(errors.getJSONObject(j).optString("downloader_id")))throw new java.io.IOException();
                JSONObject source=clients.length()==1?tasks:a.api.request("GET","/tasks?downloader_id="+Api.segment(id)+"&limit=1",null);
                row.put("summary",source.getJSONObject("summary"));
            }catch(Exception e){if(e instanceof Api.Failure && ((Api.Failure)e).status==401)throw e;partial=true;}
        }
        JSONArray sites=null;
        try{sites=a.api.request("GET","/sites",null).getJSONArray("items");}
        catch(Exception e){if(e instanceof Api.Failure && ((Api.Failure)e).status==401)throw e;partial=true;}
        return a.json("clients",clients,"tasks",tasks,"sites",sites,"partial",partial);
    }
    private boolean reading;
    public void refresh(Consumer<Boolean> result){
        if(home==null||reading||a.busy){result.accept(false);return;}
        reading=true;
        final long epoch=a.viewEpoch;
        a.worker.execute(()->{
            try{
                JSONObject snapshot=readSnapshot();
                a.runOnUiThread(()->{
                    reading=false;
                    if(home==null||epoch!=a.viewEpoch){if(home!=null)refresh(ok->{});return;}
                    a.downloaders=snapshot.optJSONArray("clients");
                    home.snapshot(snapshot.optJSONObject("tasks"),a.downloaders,snapshot.optJSONArray("sites"));
                    result.accept(!snapshot.optBoolean("partial"));
                });
            }catch(Exception e){
                a.runOnUiThread(()->{
                    reading=false;
                    if(home==null||epoch!=a.viewEpoch){if(home!=null)refresh(ok->{});return;}
                    result.accept(false);
                    if(e instanceof Api.Failure && ((Api.Failure)e).status==401){
                        a.store.clear();a.api.token="";a.welcome();a.error("登录已失效，请重新连接。");
                    }else home.failure();
                });
            }
        });
    }
}
