package com.cloudcoco.mteam;
import com.nasdownload.app.R;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import static com.cloudcoco.mteam.Studio.*;

/** Account-bound home snapshots. All view changes stay on the main thread. */
final class HomeOverview extends LinearLayout {
  private final Activity owner;
  private final SuiteTheme.Palette p;
  private final Handler ui=new Handler(Looper.getMainLooper());
  private final ExecutorService reads=Executors.newFixedThreadPool(5);
  private final ExecutorService writes=Executors.newSingleThreadExecutor();
  private final TextView connection,model,count,down,up;
  private final TextView[] badges=new TextView[3];
  private final String[] sites={"mteam","hdfans","ourbits"},ids={"3","2","4"};
  private final LinearLayout jobs;
  private final HomeDownloaders downloaders;
  private final HomeTransferPager transfers;
  int transferPage(){return transfers.page();}
  void restoreTransferPage(int page){transfers.select(page,false);}
  private final JobRow[] jobRows=new JobRow[2];
  private long ownerGeneration=-1;
  private boolean haveJobs;
  enum ReadResult {
    OK("已刷新"), PARTIAL("部分内容刷新失败"), FAILED("刷新失败"), SIGN_IN("请先登录 NAS");
    final String text;
    ReadResult(String text){this.text=text;}
  }
  interface ConnectionSource { ApiClient open(Activity owner) throws Exception; }
  private ConnectionSource connections=SavedConnection::create;
  private java.util.function.Consumer<ReadResult> pullDone;
  private int pending,totalReads,failedReads;
  private boolean refreshAfterAction;
  private final TextView taskNotice;
  private int generation;
  private boolean resumed,disposed,sending;
  private long checked,siteCheck;
  private String failure="";
  private ApiClient session;
  private JSONObject last;
  private final Map<String,Bitmap> images=new LinkedHashMap<>();
  private final Set<String> loading=new HashSet<>();
  private final Map<String,Long> retry=new HashMap<>();
  private final okhttp3.OkHttpClient pictures=ImageRequests.client();
  private final StandaloneHome standalone;
  HomeOverview(Activity a){this(a,null);}
  HomeOverview(Activity a, StandaloneHome bridge){
    super(a);standalone=bridge;owner=a;p=SuiteTheme.get(a);setOrientation(VERTICAL);setTag("home-overview");
    FrameLayout hero=new FrameLayout(a){
      protected void onMeasure(int w,int h){
        int width=MeasureSpec.getSize(w);
        super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.max(dp(180),Math.min(dp(245),Math.round(width/1.82f))),MeasureSpec.EXACTLY));
      }
    };
    hero.setTag("home-transfer-totals");hero.setBackground(ReferenceUi.shape(a,0xff0954dc,23));hero.setClipToOutline(true);
    ImageView art=new ImageView(a);art.setScaleType(ImageView.ScaleType.FIT_XY);art.setImageResource(R.drawable.studio_nas);
    // The exported illustration has a light matte along its outer pixels. Bleed just
    // the artwork under the card's rounded clip, leaving all text at native scale.
    art.setScaleX(1.03f);art.setScaleY(1.05f);
    hero.addView(art,new FrameLayout.LayoutParams(-1,-1));
    LinearLayout copy=col(a);copy.setPadding(dp(16),dp(20),0,dp(17));
    model=label(a,"NAS",31,Color.WHITE,true);model.setLetterSpacing(-.03f);model.setSingleLine();
    model.setAutoSizeTextTypeUniformWithConfiguration(17,31,1,2);copy.addView(model,new LayoutParams(-1,dp(38)));
    connection=label(a,"正在连接…",12,0xffe6f4ff,false);connection.setPadding(0,dp(3),0,0);
    connection.setMaxLines(2);copy.addView(connection);
    copy.addView(new View(a),new LayoutParams(-1,0,1));
    LinearLayout rates=row(a);
    down=rateColumn(rates,"↓ 下载");View sep=new View(a);sep.setBackgroundColor(0x55ffffff);rates.addView(sep,new LayoutParams(1,dp(33)));
    up=rateColumn(rates,"↑ 上传");copy.addView(rates);
    hero.addView(copy,new FrameLayout.LayoutParams(-1,-1));
    hero.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,orr,ob)->{
      int inset=Math.round((r-l)*.484f);if(copy.getPaddingRight()!=inset)copy.setPadding(dp(16),dp(20),inset,dp(17));
    });
    hero.setForeground(ripple(a,null,23));hero.setFocusable(true);hero.setOnClickListener(v->device());hero.setElevation(dp(2));
    addView(hero,new LayoutParams(-1,-2));
    // Reserve the original two rows even when there are zero or one tasks.
    int cardHeight=2*(dp(77)+2*dp(13))+1;
    LinearLayout current=col(a);
    LinearLayout head=section(a,"正在下载","全部",()->openMain(null));
    count=label(a,"—",12,dim(a),true);count.setBackground(ReferenceUi.shape(a,soft(a),13));
    count.setGravity(Gravity.CENTER);count.setMinWidth(dp(23));count.setPadding(dp(5),dp(2),dp(5),dp(2));
    LayoutParams cp=new LayoutParams(-2,-2);cp.leftMargin=dp(8);head.addView(count,1,cp);
    taskNotice=label(a,"",11,p.danger,false);
    taskNotice.setSingleLine();taskNotice.setMaxWidth(dp(90));
    taskNotice.setPadding(dp(7),dp(8),0,dp(8));
    taskNotice.setVisibility(GONE);taskNotice.setOnClickListener(v->refresh(true));
    head.addView(taskNotice,2,new LayoutParams(-2,-2));
    current.addView(head);
    jobs=col(a);jobs.setTag("home-jobs-card");panel(jobs,21);jobs.setGravity(Gravity.CENTER_VERTICAL);
    current.addView(jobs,new LayoutParams(-1,cardHeight));
    empty("正在读取主下载器…",()->openMain(null));
    downloaders=new HomeDownloaders(a,cardHeight,this::device);
    transfers=new HomeTransferPager(a,current,standalone==null?downloaders:standalone.ratesPage(cardHeight));
    addView(transfers,new LayoutParams(-1,-2));
    // Center the dots in the existing gap. The site section stays at its original Y.
    FrameLayout footer=new FrameLayout(a);
    if(standalone!=null){
      footer.addView(section(a,"站点动态","管理",standalone.actions::sites),new FrameLayout.LayoutParams(-1,-2));
      footer.addView(transfers.controls(),new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
      addView(footer);addView(standalone.sites);return;
    }
    footer.addView(section(a,"站点动态","统计",()->UploadReportDialog.choose(a)),new FrameLayout.LayoutParams(-1,-2));
    footer.addView(transfers.controls(),new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
    addView(footer);
    LinearLayout strip=row(a);panel(strip,21);strip.setPadding(dp(2),dp(9),dp(2),dp(9));
    boolean small=a.getResources().getConfiguration().screenWidthDp<368||a.getResources().getConfiguration().fontScale>1.16f;
    if(small)strip.setPadding(dp(2),dp(6),dp(2),dp(6));
    for(int i=0;i<3;i++){
      final int ix=i;
      if(i!=0){View bar=new View(a);bar.setBackgroundColor(p.border);strip.addView(bar,new LayoutParams(1,dp(34)));}
      LinearLayout unit=row(a);unit.setGravity(Gravity.CENTER);unit.setMinimumHeight(dp(54));
      if(small)unit.setOrientation(VERTICAL);
      unit.addView(siteMark(a,i),new LayoutParams(dp(small?28:34),dp(small?28:34)));
      LinearLayout words=col(a);words.setPadding(dp(small?0:6),small?dp(3):0,0,0);if(small)words.setGravity(Gravity.CENTER);
      TextView name=label(a,BatchJournal.siteLabel(sites[i]),13,p.ink,true);if(small)name.setGravity(Gravity.CENTER);words.addView(name);
      badges[i]=label(a,"读取中",11,p.muted,false);badges[i].setTag("home-site-"+sites[i]);if(small)badges[i].setGravity(Gravity.CENTER);badges[i].setPadding(0,dp(2),0,0);words.addView(badges[i]);unit.addView(words);
      unit.setOnClickListener(v->site(ix));unit.setFocusable(true);unit.setBackground(ripple(a,null,12));strip.addView(unit,new LayoutParams(0,-2,1));
    }
    addView(strip);
  }
  private int dp(int n){return Studio.d(owner,n);}
  private TextView rateColumn(LinearLayout rates,String title){
    LinearLayout c=col(owner);if(rates.getChildCount()>0)c.setPadding(dp(8),0,0,0);
    c.addView(label(owner,title,12,0xffe6f4ff,false));
    TextView n=label(owner,"—",21,Color.WHITE,false);n.setGravity(Gravity.CENTER_VERTICAL);n.setLetterSpacing(-.02f);
    c.addView(n,new LayoutParams(-1,dp(28)));rates.addView(c,new LayoutParams(0,-2,1));return n;
  }
  private void site(int i){
    String key=sites[i];
    new SuiteDialog.Builder(owner).setTitle(BatchJournal.siteLabel(key)).setItems(new String[]{"浏览站点","刷流任务",i==0?"签到与保活":"签到设置","刷流控制与手动换血"},(d,n)->{
      if(n==0)SuiteNavigation.ptSite(owner,key);
      else if(n==1)SuiteNavigation.downloads(owner,ids[i]);
      else if(n==3&&i==0)owner.startActivity(new Intent(owner,MteamControlActivity.class));
      else owner.startActivity(new Intent(owner,PtActivity.class).putExtra("site",key).putExtra("mode",n==3?"brush":"signin"));
    }).setNegativeButton("关闭",null).show();
  }
  private void openMain(String hash){
    if(standalone!=null){standalone.actions.tasks("all");return;}
    Intent i=new Intent(owner,MainActivity.class).putExtra("existing_downloader_id","1").putExtra("existing_download_filter",hash==null?0:2)
      .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    if(hash!=null)i.putExtra("studio_task_detail",hash);
    owner.startActivity(i);
  }
  private String coverage(int count){return count==4?"":"（"+count+" 个下载器）";}
  private void device(){
    if(standalone!=null){standalone.summary();return;}
    long today=0,week=0,total=0;
    int online=0,days=0,weeks=0,counts=0;
    JSONArray arr=last==null?null:last.optJSONArray("downloaders");
    if(arr!=null)for(int i=0;i<arr.length();i++){
      JSONObject source=arr.optJSONObject(i);if(source==null||!"ok".equals(source.optString("status")))continue;
      JSONObject sum=source.optJSONObject("summary");
      if(sum==null)continue;
      online++;
      long tasks=sum.optLong("total_count",-1);
      if(tasks>=0){total+=tasks;counts++;}
      JSONObject u=source.optJSONObject("upload");
      if(u!=null){
        long day=u.optLong("today_uploaded_bytes",-1),seven=u.optLong("seven_day_uploaded_bytes",-1);
        if(day>=0){days++;today+=day;}
        if(seven>=0){weeks++;week+=seven;}
      }
    }
    String info=online+" / 4 个下载器可读取"
      +"\n任务总数  "+(counts==0?"—":total+coverage(counts))
      +"\n今日上传  "+(days==0?"—":android.text.format.Formatter.formatFileSize(owner,today)+coverage(days))
      +"\n近七日上传  "+(weeks==0?"—":android.text.format.Formatter.formatFileSize(owner,week)+coverage(weeks))
      +(checked==0?"":"\n更新于  "+new java.text.SimpleDateFormat("HH:mm:ss",Locale.CHINA).format(new Date(checked)));
    new SuiteDialog.Builder(owner).setTitle(model.getText()).setMessage(failure.isEmpty()?info:failure+"\n"+info)
      .setPositiveButton("立即刷新",(d,n)->refresh(true)).setNeutralButton("连接诊断",(d,n)->NasRoute.show(owner)).setNegativeButton("关闭",null).show();
  }
  private void empty(String s,Runnable action){
    jobs.removeAllViews();TextView t=label(owner,s,14,p.muted,false);t.setMinimumHeight(dp(100));t.setGravity(Gravity.CENTER);t.setPadding(dp(16),dp(12),dp(16),dp(12));
    t.setBackground(ripple(owner,null,18));t.setOnClickListener(v->action.run());jobs.addView(t);
  }
  void start(){
    if(disposed||resumed)return;
    resumed=true;
    refresh(false);
  }
  void stop(){
    resumed=false;generation++;pending=0;pullDone=null;refreshAfterAction=false;
    // A check-in may have completed while another screen was open.
    siteCheck=0;
    if(session!=null)session.transport.dispatcher().cancelAll();
  }
  void dispose(){stop();disposed=true;reads.shutdownNow();writes.shutdown();pictures.dispatcher().cancelAll();}
  private void signedOut(){
    generation++;pending=0;refreshAfterAction=false;
    if(session!=null)session.transport.dispatcher().cancelAll();
    session=null;reset();connection.setText("尚未连接");
    downloaders.clear("未连接");
    for(TextView b:badges)b.setText("未连接");
    finishPull(ReadResult.SIGN_IN);
    empty("登录 NAS 后查看任务   ›",()->openMain(null));
  }
  private boolean current(int token){
    if(disposed||!resumed||generation!=token)return false;
    if(ownerGeneration!=SessionStore.loginGeneration()){signedOut();return false;}
    return true;
  }
  private void delivered(int token,Runnable update){
    ui.post(()->{
      if(!current(token))return;
      update.run();
      if(--pending==0){
        finishPull(failedReads==0?ReadResult.OK:failedReads==totalReads?ReadResult.FAILED:ReadResult.PARTIAL);
        if(refreshAfterAction){refreshAfterAction=false;refresh(false);}
      }
    });
  }
  void pullRefresh(java.util.function.Consumer<ReadResult> done){
    if(standalone!=null){standalone.actions.refresh(ok->done.accept(ok?ReadResult.OK:ReadResult.FAILED));return;}
    if(!resumed||disposed||pullDone!=null){done.accept(ReadResult.FAILED);return;}
    pullDone=done;
    // Join the current snapshot when the user pulls during the initial load.
    if(pending==0)refresh(true);
  }
  private void finishPull(ReadResult result){
    java.util.function.Consumer<ReadResult> callback=pullDone;
    pullDone=null;
    if(callback!=null)callback.accept(result);
  }
  private void refresh(boolean forced){
    if(!resumed||disposed)return;
    if(pending>0){
      if(forced&&pullDone==null)Toast.makeText(owner,"正在更新首页",Toast.LENGTH_SHORT).show();
      return;
    }
    long epoch=SessionStore.loginGeneration();
    ApiClient api;
    try{api=connections.open(owner);}catch(Exception e){signedOut();return;}
    loadSnapshot(api,epoch,forced);
  }
  private void loadSnapshot(ApiClient api,long epoch,boolean forced){
    if(!resumed||disposed||pending!=0)return;
    if(epoch!=SessionStore.loginGeneration()||api.scope().isEmpty()){signedOut();return;}
    if(session==null||ownerGeneration!=epoch||!api.origin.equals(session.origin)){
      reset();connection.setText("正在连接…");ownerGeneration=epoch;
    }
    session=api;
    final int ticket=++generation;
    final boolean sitesDue=forced||siteCheck==0||SystemClock.elapsedRealtime()-siteCheck>180000;
    failedReads=0;
    totalReads=pending=sitesDue?5:2;
    if(forced&&pullDone==null)Toast.makeText(owner,"正在更新首页",Toast.LENGTH_SHORT).show();
    model.setText("NAS");
    reads.execute(()->{
      try{
        JSONObject main=api.call("/downloads?downloader_id=1",null);
        if(!"1".equals(main.getJSONObject("downloader").optString("id","1")))throw new IllegalStateException();
        JSONArray rows=main.getJSONArray("items");
        delivered(ticket,()->renderJobs(rows));
      }catch(Exception e){
        delivered(ticket,()->{
          failedReads++;
          if(haveJobs){
            taskNotice.setText("旧数据 · 重试");taskNotice.setContentDescription("任务更新失败，已保留上次结果，点此重试");taskNotice.setVisibility(VISIBLE);
          }else{
            count.setText("—");empty(ConnectionIssue.message(e)+" · 点此重试",()->refresh(true));
          }
        });
      }
    });
    reads.execute(()->{
      try{
        JSONObject result=api.call("/overview",null);
        if(!result.has("downloaders")||result.optJSONArray("downloaders")==null)throw new IllegalStateException();
        delivered(ticket,()->{checked=System.currentTimeMillis();failure="";show(result);});
      }catch(Exception e){
        delivered(ticket,()->{failedReads++;downloaders.failed();failure=ConnectionIssue.message(e);connection.setCompoundDrawables(null,null,null,null);
          connection.setText(last==null?"连接失败 · 点此查看":"更新失败 · 旧数据");});
      }
    });
    if(sitesDue){
      siteCheck=SystemClock.elapsedRealtime();
      for(int i=0;i<3;i++){
        final int index=i;
        reads.execute(()->{
          try{
            JSONObject data=api.call("/pt/"+sites[index]+"/status",null).getJSONObject("data");
            SiteAttendance result=SiteAttendance.read(sites[index],data);
            delivered(ticket,()->showSite(index,result));
          }catch(Exception e){
            delivered(ticket,()->{
              failedReads++;siteCheck=0;
              TextView badge=badges[index];
              badge.setText("读取失败");badge.setTextColor(p.danger);
              badge.setContentDescription(BatchJournal.siteLabel(sites[index])+"状态读取失败，点设备卡片可刷新");
            });
          }
        });
      }
    }
  }
  private void showSite(int index,SiteAttendance result){
    TextView badge=badges[index];
    badge.setText(result.badge());
    badge.setTextColor(result.confirmed?p.success:p.muted);
    badge.setContentDescription(BatchJournal.siteLabel(sites[index])+"，"+result.detail);
  }
  private void reset(){
    downloaders.clear("读取中");
    last=null;checked=siteCheck=0;failure="";ownerGeneration=-1;haveJobs=false;Arrays.fill(jobRows,null);taskNotice.setVisibility(GONE);model.setText("NAS");images.clear();retry.clear();loading.clear();connection.setCompoundDrawables(null,null,null,null);count.setText("—");up.setText("—");down.setText("—");
    for(TextView b:badges){b.setText("读取中");b.setContentDescription(null);b.setTextColor(p.muted);}
    empty("正在读取主下载器…",()->openMain(null));
  }
  void show(JSONObject data){
    last=data;downloaders.bind(data);
    JSONArray list=data.optJSONArray("downloaders");if(list==null)return;
    double rx=0,tx=0;int n=0;boolean hasRx=false,hasTx=false;
    for(int i=0;i<list.length();i++){
      JSONObject src=list.optJSONObject(i);if(src==null||!"ok".equals(src.optString("status")))continue;
      JSONObject sum=src.optJSONObject("summary");if(sum==null)continue;
      JSONObject disk=src.optJSONObject("disk");if(disk!=null&&disk.has("free_bytes"))try{sum.put("free_space",disk.opt("free_bytes"));}catch(Exception ignored){}
      double received=sum.optDouble("download_speed",-1),sent=sum.optDouble("upload_speed",-1);
      if(received>=0&&Double.isFinite(received)){rx+=received;hasRx=true;}
      if(sent>=0&&Double.isFinite(sent)){tx+=sent;hasTx=true;}
      n++;
      SuiteNotifications.observe(owner,src.optString("id"),src.optJSONArray("tasks"),sum,checked);
    }
    
    speedLabel(down,hasRx?rx:-1,21,11);speedLabel(up,hasTx?tx:-1,21,11);
    connection.setText(n==0?"下载器不可用":data.optBoolean("cached")?"缓存 · "+data.optLong("age_seconds")+" 秒":n<4?n+" / 4 在线":session==null?"已连接":NasRoute.pathLabel(session.origin));
    if(n>0&&checked>0&&!data.optBoolean("cached"))
      connection.append(" · "+new java.text.SimpleDateFormat("HH:mm:ss",Locale.CHINA).format(new Date(checked)));
    GradientDrawable dot=ReferenceUi.shape(owner,n==4&&!data.optBoolean("cached")?0xff77ffd4:0xffffcf68,6);dot.setBounds(0,0,dp(7),dp(7));
    connection.setCompoundDrawables(dot,null,null,null);connection.setCompoundDrawablePadding(dp(6));
  }
  void standaloneSnapshot(JSONArray rows,int total,double rx,double tx,String label){
    renderJobs(rows);count.setText(total<0?"—":String.valueOf(total));
    speedLabel(down,rx,21,11);speedLabel(up,tx,21,11);connection.setText(label);
    if(total<0)empty("无法读取任务 · 点击重试",()->standalone.actions.refresh(ok->{}));
  }
  private void renderJobs(JSONArray rows){
    List<JSONObject> running=DownloadListModel.select(rows,0,"","","original");
    running.sort((a,b)->Double.compare(b.optDouble("download_speed",0),a.optDouble("download_speed",0)));
    haveJobs=true;taskNotice.setVisibility(GONE);
    count.setText(""+running.size());
    if(running.isEmpty()){
      if(jobRows[0]!=null||jobs.getChildCount()==0||!"home-no-tasks".equals(jobs.getChildAt(0).getTag())){
        Arrays.fill(jobRows,null);
        empty("暂无下载中的任务 · 查看全部   ›",()->openMain(null));
        jobs.getChildAt(0).setTag("home-no-tasks");
      }
      return;
    }
    int visible=Math.min(2,running.size());
    if(jobRows[0]==null)jobs.removeAllViews();
    for(int i=0;i<visible;i++){
      if(jobRows[i]==null){
        if(i>0)divider(jobs,14);
        jobRows[i]=new JobRow(i);
        jobs.addView(jobRows[i].row);
      }
      jobRows[i].bind(running.get(i));
    }
    if(visible==1&&jobRows[1]!=null){
      jobs.removeViews(1,jobs.getChildCount()-1);jobRows[1]=null;
    }
  }
  private final class JobRow {
    final LinearLayout row=Studio.row(owner);
    final ImageView cover=new ImageView(owner);
    final TextView name=label(owner,"",16,p.ink,true), pct=label(owner,"",12,p.muted,false),
        details=label(owner,"",12,p.muted,false);
    final ProgressBar bar=new ProgressBar(owner,null,android.R.attr.progressBarStyleHorizontal);
    final View pauseButton;
    JSONObject item;
    JobRow(int index){
      row.setPadding(dp(13),dp(13),dp(2),dp(13));
      LinearLayout content=Studio.row(owner);
      content.setOnClickListener(v->{if(standalone==null)openMain(item.optString("hash"));else standalone.actions.detail(item);});content.setFocusable(true);
      content.setBackground(ripple(owner,null,12));
      cover.setTag("home-cover-"+index);cover.setBackground(ReferenceUi.shape(owner,p.surface2,11));cover.setClipToOutline(true);
      cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setImageDrawable(ReferenceUi.placeholder(owner));
      content.addView(cover,new LayoutParams(dp(64),dp(77)));
      LinearLayout words=col(owner);words.setPadding(dp(11),0,0,0);
      name.setSingleLine();name.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(name);
      LinearLayout line=Studio.row(owner);
      ClipDrawable fill=new ClipDrawable(ReferenceUi.shape(owner,0xff1465ff,5),Gravity.LEFT,ClipDrawable.HORIZONTAL);
      LayerDrawable layers=new LayerDrawable(new Drawable[]{ReferenceUi.shape(owner,p.dark?0xff34445c:0xffe1e8f4,5),fill});layers.setId(0,android.R.id.background);layers.setId(1,android.R.id.progress);
      bar.setProgressDrawable(layers);bar.setMax(100);line.addView(bar,new LayoutParams(0,dp(6),1));
      pct.setPadding(dp(8),0,0,0);line.addView(pct);words.addView(line,new LayoutParams(-1,dp(27)));
      details.setSingleLine();details.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(details);
      content.addView(words,new LayoutParams(0,-2,1));row.addView(content,new LayoutParams(0,-2,1));
      pauseButton=ReferenceUi.action(owner,"circlepause","暂停",()->pause(item));
      row.addView(pauseButton,new LayoutParams(dp(46),dp(48)));
    }
    void bind(JSONObject next){
      boolean same=item!=null&&next.optString("hash").equals(item.optString("hash"));
      if(!same)cover.setImageDrawable(ReferenceUi.placeholder(owner));
      if(!same||!next.optString("name").equals(item.optString("name"))){
        name.setText(shortName(next.optString("name")));
        pauseButton.setContentDescription("暂停 "+next.optString("name"));
      }
      item=next;
      int pc=(int)Math.round(100*Math.max(0,Math.min(1,item.optDouble("progress"))));
      if(!same||pc!=bar.getProgress()){bar.setProgress(pc);pct.setText(pc+"%");}
      String nextDetails=meta(item);
      if(!nextDetails.contentEquals(details.getText()))details.setText(nextDetails);
      thumbnail(cover,item);
    }
  }
  private void thumbnail(ImageView view,JSONObject task){
    ApiClient api=session;String hash=task.optString("hash");if(api==null||!hash.matches("[a-fA-F0-9]{40}|[a-fA-F0-9]{64}"))return;
    Bitmap hit=images.get(hash);if(hit!=null){
      if(!(view.getDrawable() instanceof BitmapDrawable)||((BitmapDrawable)view.getDrawable()).getBitmap()!=hit)view.setImageBitmap(hit);
      return;
    }
    if(retry.getOrDefault(hash,0L)>SystemClock.elapsedRealtime()||!loading.add(hash))return;
    final long epoch=ownerGeneration;
    reads.execute(()->{
      Bitmap bmp=null;
      try{
        String url=task.optString("poster","");if(url.isEmpty())url=api.call("/download-cover/"+hash+"?downloader_id=1",null).optString("poster","");
        if(!url.isEmpty()){
          byte[] bytes=SecureImageLoader.load(pictures,api.origin.toString(),url,ImageDiskCache.shared(owner)).bytes;
          BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
          opts.inSampleSize=1;while(opts.outWidth/opts.inSampleSize>512||opts.outHeight/opts.inSampleSize>640)opts.inSampleSize*=2;
          opts.inJustDecodeBounds=false;bmp=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        }
      }catch(Exception ignored){}
      Bitmap ready=bmp;ui.post(()->{
        if(disposed||ownerGeneration!=epoch||epoch!=SessionStore.loginGeneration()||session==null||!api.origin.equals(session.origin))return;
        loading.remove(hash);
        if(ready==null){retry.put(hash,SystemClock.elapsedRealtime()+120000);return;}
        if(images.size()>=6)images.remove(images.keySet().iterator().next());
        images.put(hash,ready);
        for(JobRow target:jobRows)if(target!=null&&hash.equals(target.item.optString("hash")))target.cover.setImageBitmap(ready);
      });
    });
  }
  private void pause(JSONObject task){
    if(standalone!=null){standalone.actions.pause(task);return;}
    if(sending||session==null)return;
    final String account=session.scope();final long epoch=ownerGeneration;
    if(account.isEmpty()||epoch!=SessionStore.loginGeneration()){signedOut();return;}
    sending=true;Toast.makeText(owner,"正在暂停…",Toast.LENGTH_SHORT).show();
    writes.execute(()->{
      String message;
      try{
        ApiClient api=SavedConnection.create(owner);
        if(epoch!=SessionStore.loginGeneration()||!api.scope().equals(account))throw new IllegalStateException();
        JSONObject boot=api.call("/bootstrap",null);api.csrf=boot.getString("csrf");
        String ownerId=MainActivity.accountKey250(boot);if(ownerId.isEmpty())throw new IllegalStateException();
        String key=MainActivity.receiptScope250(api.origin.toString(),ownerId);
        SharedPreferences prefs=owner.getSharedPreferences("MainActivity",0);
        if(epoch!=SessionStore.loginGeneration()||!key.equals(prefs.getString("verified_account_scope250",key)))throw new IllegalStateException();
        String pending="pending_batch:"+key;
        JSONObject frozen=DownloadScope250.freeze("1",Collections.singletonList(task.getString("hash")),"pause",false);
        if(prefs.contains(pending))message="上次操作仍待核对，请查看下载页的回执";
        else if(!prefs.edit().putString(pending,frozen.toString()).putString("pending_batch_origin:"+key,api.origin.toString()).commit())message="保存回执失败，未发送";
        else{
          JSONObject result=api.call("/task-batch",frozen);
          String status=result.optString("status");
          if(("accepted".equals(status)||"rejected".equals(status))&&frozen.toString().equals(prefs.getString(pending,"")))
            prefs.edit().remove(pending).remove("pending_batch_origin:"+key).apply();
          message=DownloadScope250.result(result);
        }
      }catch(Exception e){message="操作未确认，请在下载页核对原任务";}
      String output=message;ui.post(()->{sending=false;if(!disposed&&resumed){Toast.makeText(owner,output,Toast.LENGTH_LONG).show();if(pending>0)refreshAfterAction=true;else refresh(false);}});
    });
  }
}
