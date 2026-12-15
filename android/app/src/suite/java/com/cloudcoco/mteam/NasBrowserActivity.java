package com.cloudcoco.mteam;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.net.http.SslError;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.ByteArrayInputStream;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Direct HTTPS entry. Independent of SSH sessions, keys and terminal lifecycle. */
public final class NasBrowserActivity extends Activity {
 private WebView web;
 private TextView state;
 private ProgressBar progress;
 private ApiClient api;
 private String origin,url;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private int generation;
 private boolean failed;
 @Override public void onCreate(Bundle saved){
  SuiteTheme.prepare(this);super.onCreate(saved);SuiteTheme.applyWindow(this);
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  SessionStore store=new SessionStore(this);
  String base=getSharedPreferences("MainActivity",0).getString("origin",ApiClient.DEFAULT_ORIGIN);
  try{String stored=new JSONObject(store.load()).optString("origin");if(!stored.isEmpty())base=stored;}catch(Exception ignored){}
  try{api=new ApiClient(store,base);}catch(Exception e){api=new ApiClient(store,ApiClient.DEFAULT_ORIGIN);}
  origin=api.origin.toString().replaceAll("/$","");url=origin+"/mteam-browser/";
  SuiteTheme.Palette p=SuiteTheme.get(this);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(p.bg);
  root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});setContentView(root);
  root.addView(SuiteTheme.header(this,SuiteTheme.text(this,"网页登录",19,p.ink),this::finish,null));
  LinearLayout actions=new LinearLayout(this);actions.setPadding(SuiteTheme.dp(this,12),0,SuiteTheme.dp(this,12),SuiteTheme.dp(this,8));root.addView(actions);
  Button retry=button("重新加载",p);retry.setOnClickListener(v->open());actions.addView(retry,new LinearLayout.LayoutParams(0,ActionButtons.height(this,1),1));
  Button external=button("用系统浏览器打开",p);external.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(ActivityNotFoundException e){error("未找到系统浏览器，请点重新加载");}});LinearLayout.LayoutParams externalLayout=new LinearLayout.LayoutParams(0,ActionButtons.height(this,1),1);externalLayout.leftMargin=SuiteTheme.dp(this,8);actions.addView(external,externalLayout);
  TextView server=SuiteTheme.text(this,origin,12,p.muted);server.setTextIsSelectable(true);server.setPadding(SuiteTheme.dp(this,16),0,SuiteTheme.dp(this,16),SuiteTheme.dp(this,4));root.addView(server);
  state=SuiteTheme.text(this,"网页登录",14,p.ink);state.setTextIsSelectable(true);state.setPadding(SuiteTheme.dp(this,16),0,SuiteTheme.dp(this,16),SuiteTheme.dp(this,8));root.addView(state,new LinearLayout.LayoutParams(-1,-2));
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);root.addView(progress,new LinearLayout.LayoutParams(-1,SuiteTheme.dp(this,3)));
  web=new WebView(this);web.setTag("nas-browser-web");web.setBackgroundColor(p.bg);
  WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSupportMultipleWindows(false);s.setJavaScriptCanOpenWindowsAutomatically(false);
  CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !BrowserWebPolicy.allowed(origin,r.getUrl().toString());}
   @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return BrowserWebPolicy.allowed(origin,r.getUrl().toString())?null:new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}
   @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap icon){failed=false;state.setText("正在打开网页登录…");progress.setVisibility(View.VISIBLE);}
   @Override public void onPageFinished(WebView v,String u){if(!failed){state.setText("网页登录");progress.setVisibility(View.GONE);}}
   @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame())error("连接失败（"+e.getErrorCode()+"）："+e.getDescription()+"\n可截图反馈，或用系统浏览器打开。");}
   @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse response){if(r.isForMainFrame())error("网页暂不可用（"+response.getStatusCode()+"），请重试");}
   @Override public void onReceivedSslError(WebView v,SslErrorHandler h,SslError e){h.cancel();error("HTTPS 证书验证失败（"+e.getPrimaryError()+"）。请检查手机时间，可截图反馈。");}
  });
  web.setDownloadListener((a,b,c,d,e)->Toast.makeText(this,"请返回资源详情使用 NAS 下载",Toast.LENGTH_SHORT).show());
  root.addView(web,new LinearLayout.LayoutParams(-1,0,1));open();
 }
 private Button button(String label,SuiteTheme.Palette p){Button b=new Button(this);b.setText(label);ActionButtons.apply(b,false);return b;}
 private void error(String text){failed=true;state.setText(text);progress.setVisibility(View.GONE);}
 private void open(){
  int requested=++generation;web.stopLoading();failed=false;state.setText("正在连接 NAS 网页…");progress.setVisibility(View.VISIBLE);
  worker.execute(()->{String cookie=null;try{cookie=api.browserSessionCookie();}catch(Exception ignored){}
   final String granted=cookie;runOnUiThread(()->{if(isFinishing()||isDestroyed()||generation!=requested)return;
    if(granted!=null)CookieManager.getInstance().setCookie(url,granted,ok->{if(!isDestroyed()&&generation==requested)web.loadUrl(url);});
    else web.loadUrl(url);
   });
  });
  state.postDelayed(()->{if(!isDestroyed()&&generation==requested&&progress.getVisibility()==View.VISIBLE)error("连接超时。请点「用系统浏览器打开」，或将此页截图反馈。");},25000);
 }
 @Override protected void onDestroy(){generation++;worker.shutdownNow();api.transport.dispatcher().cancelAll();web.stopLoading();web.destroy();super.onDestroy();}
}
