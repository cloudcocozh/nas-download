package com.cloudcoco.mteam;

import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import org.json.*;import java.util.*;import java.util.concurrent.*;

/** Local-policy controls; all changes use authenticated, durable backend receipts. */
public final class MteamControlActivity extends Activity {
 private final ExecutorService io=Executors.newSingleThreadExecutor();private final Handler main=new Handler(Looper.getMainLooper());
 private ApiClient api;private SuiteTheme.Palette p;private LinearLayout body;private JSONObject control;private boolean disposed,busy,stateNeedsRefresh;private String pending="",owner="",notice="";private ScrollView scroll;
 private TextView feedbackTitle,feedbackDetail;private ProgressBar feedbackProgress;private Button feedbackQuery;
 private ControlFeedback.Stage phase=ControlFeedback.Stage.IDLE;private String operation="",activeAction="";private long operationStarted,pollStarted;
 private final Runnable elapsedTick=new Runnable(){public void run(){if(disposed)return;updateFeedback();if(ControlFeedback.inProgress(phase))main.postDelayed(this,1000);}};
 private int dp(int n){return SuiteTheme.dp(this,n);}private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
 @Override public void onCreate(Bundle state){SuiteTheme.prepare(this);super.onCreate(state);build();load();}
 @Override protected void onDestroy(){disposed=true;main.removeCallbacksAndMessages(null);if(api!=null)api.transport.dispatcher().cancelAll();io.shutdownNow();super.onDestroy();}
 private void build(){SuiteTheme.applyWindow(this);p=SuiteTheme.get(this);LinearLayout root=column();root.setBackground(SuiteTheme.backdrop(this));root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
  root.addView(SuiteTheme.header(this,SuiteTheme.text(this,"馒头刷流控制",18,p.ink),this::finish,null));
  LinearLayout feedback=column();feedback.setPadding(dp(14),dp(9),dp(14),dp(9));feedback.setBackground(SuiteTheme.shape(this,p.surface2,0));
  LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);feedbackProgress=new ProgressBar(this);line.addView(feedbackProgress,new LinearLayout.LayoutParams(dp(20),dp(20)));
  feedbackTitle=SuiteTheme.text(this,"操作反馈",14,p.ink);feedbackTitle.setTypeface(null,android.graphics.Typeface.BOLD);feedbackTitle.setMaxLines(2);LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,-2,1);titleParams.leftMargin=dp(8);line.addView(feedbackTitle,titleParams);
  feedbackQuery=new Button(this);feedbackQuery.setText("核对操作");feedbackQuery.setTextSize(12);feedbackQuery.setAllCaps(false);feedbackQuery.setTextColor(SuiteDialog.foreground(p.ink,p.surface2));feedbackQuery.setMinWidth(0);feedbackQuery.setMinimumWidth(0);feedbackQuery.setPadding(dp(8),0,dp(8),0);ActionButtons.apply(feedbackQuery,false);feedbackQuery.setOnClickListener(v->{tap();if(busy)blocked("正在处理请求，请等待顶部进度更新");else resumePending();});line.addView(feedbackQuery,new LinearLayout.LayoutParams(-2,ActionButtons.height(this,1)));feedback.addView(line);
  feedbackDetail=SuiteTheme.text(this,"点击按钮后，这里会显示提交、执行与结果。",12,p.muted);feedbackTitle.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);feedback.addView(feedbackDetail);root.addView(feedback);
  scroll=new ScrollView(this);body=column();body.setPadding(dp(12),0,dp(12),dp(18));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);root.requestApplyInsets();render();}
 private void text(LinearLayout parent,String value,int size,int color){TextView t=SuiteTheme.text(this,value,size,color);t.setPadding(0,dp(5),0,dp(5));parent.addView(t);}
 private LinearLayout card(String title){LinearLayout c=column();c.setPadding(dp(12),dp(8),dp(12),dp(10));c.setBackground(SuiteTheme.shape(this,p.surface,p.radius));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);body.addView(c,lp);TextView h=SuiteTheme.text(this,title,15,p.ink);h.setTypeface(null,android.graphics.Typeface.BOLD);c.addView(h);return c;}
 private android.graphics.drawable.Drawable buttonBackground(){
  android.graphics.drawable.GradientDrawable shape=SuiteTheme.shape(this,p.surface2,10);
  return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf((p.accent&0x00ffffff)|0x33000000),shape,SuiteTheme.shape(this,android.graphics.Color.WHITE,10));
 }
 private void tap(){body.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);}
 private String unavailableReason(){return ControlFeedback.blockReason(false,false,control!=null&&control.optBoolean("bridge_ready"),control!=null&&!control.optBoolean("stale"),true);}
 private Button button(LinearLayout parent,String label,Runnable action,boolean enabled){return button(parent,label,action,enabled,unavailableReason());}
 private Button button(LinearLayout parent,String label,Runnable action,boolean enabled,String why){
  Button b=new Button(this);b.setText(label);b.setTextSize(13);b.setAllCaps(false);b.setMinHeight(dp(44));b.setTextColor(SuiteDialog.foreground(p.ink,p.surface2));ActionButtons.apply(b,false);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,ActionButtons.height(this,1));lp.topMargin=dp(7);parent.addView(b,lp);
  String reason=busy?ControlFeedback.blockReason(true,false,true,true,true):!pending.isEmpty()?ControlFeedback.blockReason(false,true,true,true,true):stateNeedsRefresh?"设置已保存，但状态尚未刷新；请先点「刷新状态」核对":!enabled?(why.isEmpty()?"当前操作不可用，请刷新状态":why):"";
  b.setAlpha(reason.isEmpty()?1f:.55f);b.setContentDescription(label+(reason.isEmpty()?"":"；"+reason));
  b.setOnClickListener(v->{tap();if(!reason.isEmpty()){blocked(reason);return;}action.run();});return b;
 }
 private void blocked(String message){
  if(!ControlFeedback.inProgress(phase)&&pending.isEmpty())setFeedback(ControlFeedback.Stage.BLOCKED,"",message);
  Toast.makeText(this,message,Toast.LENGTH_SHORT).show();
 }
 private void setFeedback(ControlFeedback.Stage next,String name,String message){
  if(disposed)return;phase=next;operation=name;notice=message;updateFeedback();main.removeCallbacks(elapsedTick);if(ControlFeedback.inProgress(phase))main.postDelayed(elapsedTick,1000);
 }
 private void updateFeedback(){
  if(feedbackTitle==null)return;String title=ControlFeedback.title(phase)+(operation.isEmpty()?"":" · "+operation);if(!title.contentEquals(feedbackTitle.getText()))feedbackTitle.setText(title);
  String detail=notice.isEmpty()?"点击按钮后，这里会显示提交、执行与结果。":notice;
  if(busy&&!ControlFeedback.inProgress(phase))detail+="\n正在刷新最新状态…";
  if(operationStarted>0&&ControlFeedback.inProgress(phase))detail+="\n已等待 "+Math.max(0,(SystemClock.elapsedRealtime()-operationStarted)/1000)+" 秒";
  feedbackDetail.setText(detail);feedbackTitle.setTextColor(phase==ControlFeedback.Stage.FAILED||phase==ControlFeedback.Stage.UNCONFIRMED||phase==ControlFeedback.Stage.BLOCKED?p.danger:phase==ControlFeedback.Stage.SAVED||phase==ControlFeedback.Stage.COMPLETED?p.success:p.ink);
  feedbackProgress.setVisibility(ControlFeedback.inProgress(phase)||busy?View.VISIBLE:View.GONE);feedbackQuery.setVisibility(pending.isEmpty()?View.GONE:View.VISIBLE);feedbackQuery.setAlpha(busy?.55f:1f);
 }
 private String actionName(String action){
  if("check".equals(action))return "手动检查换血规则";if(action.endsWith("_auto"))return action.startsWith("enable_")?"开启自动选种":"暂停自动选种";
  JSONArray rules=control==null?null:control.optJSONArray("rules");if(rules!=null)for(int i=0;i<rules.length();i++){JSONObject r=rules.optJSONObject(i);if(r!=null&&action.endsWith("_"+r.optString("id")))return (action.startsWith("enable_")?"开启":"关闭")+r.optString("title");}return "刷流规则操作";
 }
 private String actionLabel(String key,String label){return key.equals(activeAction)&&!pending.isEmpty()?ControlFeedback.buttonLabel(phase,label):label;}
 private static String number(JSONObject o,String key,String unit){Object value=o.opt(key);return value==null||value==JSONObject.NULL?"待观测":String.valueOf(value)+unit;}
 private static String speed(double n){return String.format(Locale.CHINA,"%.2f MiB/s",n/1048576d);}
 private void render(){if(body==null)return;int y=scroll.getScrollY();body.removeAllViews();
  updateFeedback();
  if(control==null){text(body,busy?"正在读取控制系统…":"尚未读取控制系统",14,p.ink);button(body,"重新读取",this::load,true);return;}
  boolean ready=control.optBoolean("bridge_ready"),fresh=!control.optBoolean("stale");
  LinearLayout status=card("实时状态");text(status,control.optString("message"),13,control.optBoolean("has_error")||!fresh?p.danger:p.ink);
  text(status,"↓ "+speed(control.optDouble("download_speed"))+"   ↑ "+speed(control.optDouble("upload_speed")),14,p.ink);
  text(status,"任务 "+control.optInt("task_count")+" 个 · 下载中 "+control.optInt("downloading_count")+" 个",12,p.muted);
  long at=control.optLong("checked_at");text(status,at>0?"状态时间："+new java.text.SimpleDateFormat("MM-dd HH:mm:ss",Locale.CHINA).format(new Date(at*1000)):"状态时间未知",12,p.muted);
  JSONObject recovery=control.optJSONObject("recovery");if(recovery==null)recovery=new JSONObject();text(status,"换血模式："+("recovery".equals(recovery.optString("mode"))?"低速恢复":"normal".equals(recovery.optString("mode"))?"正常":"尚未观测")+"\n5 分钟上传均值："+number(recovery,"average_5m_mib"," MiB/s")+"\n10 分钟上传均值："+number(recovery,"average_10m_mib"," MiB/s")+"\n当前下载并发："+number(recovery,"effective_downloads"," 个"),12,p.muted);
  if(!ready)text(status,"手动控制尚未就绪，操作按钮暂不可用。",12,p.danger);
  Button refresh=button(status,busy&&phase==ControlFeedback.Stage.READING?"正在刷新…":"刷新状态",this::load,!busy,"正在处理请求，请稍后再刷新");refresh.setAlpha(busy?.55f:1f);refresh.setContentDescription("刷新控制器实时状态");refresh.setOnClickListener(v->{tap();load();});
  LinearLayout actions=card("手动检查与自动选种");text(actions,"立即检查接入已有换血机制，约 30 秒内由控制器执行一轮。继续遵守观测窗口、选种冷却和保护条件；完成检查不等于速度一定提升。",12,p.muted);
  button(actions,actionLabel("check","立即检查并执行现有换血规则"),()->confirm("check","检查并按换血规则处理？","仅按下方已开启的规则处理符合资格的任务，可能退出弱任务并补池。"),ready&&fresh);
  boolean auto=control.optBoolean("auto_add");text(actions,"自动选种："+(auto?"已开启":"已暂停")+(control.has("observed_auto_add")&&control.optBoolean("observed_auto_add")!=auto?" · 等待控制器读取新设置":""),13,p.ink);
  button(actions,actionLabel(auto?"pause_auto":"enable_auto",auto?"暂停自动选种":"启用自动选种"),()->confirm(auto?"pause_auto":"enable_auto",auto?"暂停自动选种？":"启用自动选种？",auto?"只停止自动加入新任务；现有下载、做种及各自开启的维护规则继续运行。":"按原有容量、速度和保护规则选择新任务。"),ready&&(fresh||auto));
  JSONObject limits=control.optJSONObject("limits");if(limits!=null){LinearLayout c=card("当前总限制");text(c,"任务上限："+number(limits,"max_torrents"," 个")+"\n下载并发上限："+number(limits,"max_downloads"," 个")+"\n下载上限："+number(limits,"download_mib"," MiB/s")+"\n上传上限："+number(limits,"upload_mib"," MiB/s")+"\n空间保留："+number(limits,"min_free_gib"," GiB"),12,p.muted);}
  text(body,"换血与选种规则",15,p.ink);text(body,"下面为当前规则原值。每个开关只控制对应机制，参数与固定保护保持原有设置，各机制仍需满足原有触发条件。",12,p.muted);
  JSONArray rules=control.optJSONArray("rules");if(rules!=null)for(int i=0;i<rules.length();i++){JSONObject rule=rules.optJSONObject(i);if(rule==null)continue;String id=rule.optString("id"),title=rule.optString("title"),description=rule.optString("description");boolean enabled=rule.optBoolean("enabled"),available=rule.optBoolean("available");LinearLayout c=card(title);text(c,description,12,p.muted);JSONArray fields=rule.optJSONArray("parameters");StringBuilder details=new StringBuilder();if(fields!=null)for(int n=0;n<fields.length();n++){JSONObject f=fields.optJSONObject(n);if(f!=null){if(details.length()>0)details.append('\n');details.append(f.optString("name")).append("：").append(String.valueOf(f.opt("value"))).append(' ').append(f.optString("unit"));}}if(details.length()>0)text(c,details.toString(),12,p.muted);
   button(c,actionLabel((enabled?"pause_":"enable_")+id,!available?"当前规则不可读取":enabled?"已开启 · 点此关闭":"已关闭 · 点此开启"),()->confirm((enabled?"pause_":"enable_")+id,(enabled?"关闭":"开启")+title+"？",description+"\n\n只更改此开关，下次巡检读取，不直接删除或重加任务。"),available&&ready&&(fresh||enabled),!available?"这条规则当前无法读取，暂不能修改；请刷新状态":unavailableReason());
  }
  LinearLayout protection=card("固定保护");JSONArray guards=control.optJSONArray("protections");if(guards!=null)for(int i=0;i<guards.length();i++)text(protection,"• "+guards.optString(i),12,p.muted);
  scroll.post(()->scroll.scrollTo(0,y));
 }
 private void load(){load(false);}
 private void load(boolean preserveFeedback){
  if(disposed)return;if(busy){blocked("正在处理请求，请等待顶部进度更新");return;}
  busy=true;if(!preserveFeedback){operationStarted=SystemClock.elapsedRealtime();setFeedback(ControlFeedback.Stage.READING,"实时状态","正在读取控制器状态与规则…");}render();
  io.execute(()->{try{
   if(api==null)api=SavedConnection.create(this);JSONObject data=api.call("/mteam-control",null);
   main.post(()->{if(disposed)return;api.csrf=data.optString("csrf");String nextOwner=api.origin.toString()+":"+data.optString("account_key");boolean changed=!nextOwner.equals(owner);owner=nextOwner;control=data.optJSONObject("control");stateNeedsRefresh=false;pending=getSharedPreferences("mteam_control",0).getString(owner,"");busy=false;
    if(!pending.isEmpty()){try{activeAction=new JSONObject(pending).optString("action");}catch(Exception ignored){}pollStarted=SystemClock.elapsedRealtime();setFeedback(ControlFeedback.Stage.VERIFYING,actionName(activeAction),"正在核对已保存的原请求，不会重新发起换血");render();poll();}
    else{if(!preserveFeedback||changed){String last=getSharedPreferences("mteam_control",0).getString(owner+":last","");try{if(!last.isEmpty()){JSONObject result=new JSONObject(last);activeAction=result.optString("action");setFeedback(ControlFeedback.stageFor(result.optString("status"),activeAction),actionName(activeAction),"上次操作："+result.optString("message"));}else setFeedback(ControlFeedback.Stage.IDLE,"实时状态","状态已刷新；操作进度会始终显示在这里");}catch(Exception e){setFeedback(ControlFeedback.Stage.IDLE,"实时状态","状态已刷新");}}render();}
   });
  }catch(Exception e){if(preserveFeedback)main.post(()->{if(disposed)return;busy=false;stateNeedsRefresh=true;setFeedback(ControlFeedback.afterRefreshFailure(phase),operation,notice+"\n最新状态刷新失败："+ConnectionIssue.message(e)+"。原操作结果保留，请稍后刷新状态。");Toast.makeText(this,"最新状态刷新失败，原操作结果已保留",Toast.LENGTH_LONG).show();render();});else showFailure(e);}});
 }
 private void confirm(String action,String title,String description){
  if(busy||control==null||!pending.isEmpty()){blocked(busy?"当前请求正在处理":"请先核对顶部的待确认操作");return;}
  activeAction=action;setFeedback(ControlFeedback.Stage.CONFIRMING,actionName(action),"点击已收到，请在弹窗确认；确认前不会提交操作");
  AlertDialog dialog=new SuiteDialog.Builder(this).setTitle(title).setMessage(description).setNegativeButton("取消",(d,w)->setFeedback(ControlFeedback.Stage.IDLE,actionName(action),"已取消，未提交操作"))
   .setPositiveButton("确认",(d,w)->{try{
    JSONObject payload=new JSONObject().put("action",action).put("request_id",UUID.randomUUID().toString()).put("revision",control.getString("revision"));pending=payload.toString();
    if(!getSharedPreferences("mteam_control",0).edit().putString(owner,pending).commit()){pending="";throw new java.io.IOException("操作记录无法保存");}operationStarted=SystemClock.elapsedRealtime();pollStarted=operationStarted;postPending();
   }catch(Exception e){showFailure(e);}}).create();
  dialog.setOnCancelListener(d->setFeedback(ControlFeedback.Stage.IDLE,actionName(action),"已取消，未提交操作"));dialog.show();
 }
 private void postPending(){
  if(disposed)return;if(busy||pending.isEmpty()){blocked("当前请求正在处理，请稍等");return;}
  busy=true;final String saved=pending;try{activeAction=new JSONObject(saved).optString("action");}catch(Exception ignored){}
  setFeedback(ControlFeedback.Stage.SUBMITTING,actionName(activeAction),"正在发送原请求；收到后会显示排队或执行结果");render();
  io.execute(()->{try{JSONObject data=api.call("/mteam-control",new JSONObject(saved));main.post(()->accept(data.optJSONObject("command")));}
   catch(ApiClient.Failure e){main.post(()->{if(disposed)return;busy=false;if(e.status==400||e.status==409||e.status==429||e.status==503){clearPending();setFeedback(ControlFeedback.Stage.FAILED,actionName(activeAction),e.getMessage());Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();render();load(true);}else showFailure(e);});}
   catch(Exception e){showFailure(e);}});
 }
 private void accept(JSONObject command){
  if(disposed)return;busy=false;
  if(command==null){setFeedback(ControlFeedback.Stage.UNCONFIRMED,actionName(activeAction),"操作响应未确认，请点「核对操作」查询原请求");render();return;}
  activeAction=command.optString("action",activeAction);String status=command.optString("status"),message=command.optString("message");long updated=command.optLong("updated_at");if(updated>0)message+="\n操作时间："+new java.text.SimpleDateFormat("MM-dd HH:mm:ss",Locale.CHINA).format(new Date(updated*1000));
  ControlFeedback.Stage next=ControlFeedback.stageFor(status,activeAction);setFeedback(next,actionName(activeAction),message);
  if(Arrays.asList("completed","failed","interrupted").contains(status)){
   getSharedPreferences("mteam_control",0).edit().putString(owner+":last",command.toString()).commit();clearPending();
   Toast.makeText(this,ControlFeedback.title(next)+"："+actionName(activeAction),Toast.LENGTH_LONG).show();render();main.post(()->load(true));
  }else{
   render();if(SystemClock.elapsedRealtime()-pollStarted>120000){setFeedback(ControlFeedback.Stage.UNCONFIRMED,actionName(activeAction),"等待超过两分钟，已停止自动查询。后台请求保留，请点「核对操作」继续查看；不会重复提交。");render();}
   else main.postDelayed(this::poll,2000);
  }
 }
 private void clearPending(){pending="";getSharedPreferences("mteam_control",0).edit().remove(owner).commit();updateFeedback();}
 private void poll(){
  if(disposed||busy||pending.isEmpty())return;busy=true;updateFeedback();
  try{String id=new JSONObject(pending).getString("request_id");io.execute(()->{try{JSONObject data=api.call("/mteam-control/commands/"+id,null);main.post(()->accept(data.optJSONObject("command")));}catch(Exception e){showFailure(e);}});}catch(Exception e){showFailure(e);}
 }
 private void resumePending(){
  if(busy||pending.isEmpty()){blocked("当前没有需要核对的待处理操作");return;}pollStarted=SystemClock.elapsedRealtime();
  setFeedback(ControlFeedback.Stage.VERIFYING,actionName(activeAction),"正在查询原请求是否已经送达或执行");
  busy=true;updateFeedback();try{String id=new JSONObject(pending).getString("request_id");io.execute(()->{try{JSONObject data=api.call("/mteam-control/commands/"+id,null);main.post(()->accept(data.optJSONObject("command")));}
   catch(ApiClient.Failure e){if(e.status==404)main.post(()->{if(disposed)return;busy=false;setFeedback(ControlFeedback.Stage.UNCONFIRMED,actionName(activeAction),"后端尚未收到此请求，可选择重试原请求编号");render();new SuiteDialog.Builder(this).setTitle("尚未收到这次操作").setMessage("是否使用已保存的原编号重试？后端会去重，不会重复执行。").setNegativeButton("稍后",null).setPositiveButton("重试原请求",(d,w)->postPending()).show();});else showFailure(e);}
   catch(Exception e){showFailure(e);}});}catch(Exception e){showFailure(e);}
 }
 private void showFailure(Exception e){main.post(()->{if(disposed)return;busy=false;String message=ConnectionIssue.message(e);
  setFeedback(pending.isEmpty()?ControlFeedback.Stage.FAILED:ControlFeedback.Stage.UNCONFIRMED,operation,pending.isEmpty()?message:message+"\n结果尚未确认，请点「核对操作」查询原请求；不会自动重发。");Toast.makeText(this,message,Toast.LENGTH_LONG).show();render();});}
}
