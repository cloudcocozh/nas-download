package com.cloudcoco.mteam;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.webkit.*;
import android.widget.*;

/** Supplemental site owns its own WebView cookies, entirely separate from NAS transport. */
public final class SiteActivity extends Activity {
  private WebView web;
  private LinearLayout root, suiteNav;
  private String appearance = "";
  private SuiteTheme.Palette palette;

  static boolean allowed(Uri u) {
    return TransportPolicy.sitePageOrigin(u.toString());
  }

  @Override
  public void onCreate(Bundle saved) {
    SuiteTheme.prepare(this); super.onCreate(saved); SuiteTheme.applyWindow(this);
    palette = SuiteTheme.get(this); appearance = SuiteTheme.signature(this);
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(SuiteTheme.get(this).bg);
    root.setOnApplyWindowInsetsListener(
        (v, i) -> {
          v.setPadding(0, i.getSystemWindowInsetTop(), 0, i.getSystemWindowInsetBottom());
          return i;
        });
    root.addView(SuiteTheme.header(this,SuiteTheme.text(this,"全站栏目",19,palette.ink),this::onBackPressed,null));
    Button close=new Button(this);close.setText("返回馒头");MteamAppearance.flatButton(close);close.setOnClickListener(v->finish());root.addView(close);
    web = new WebView(this);
    root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
    suiteNav = SuiteTheme.navigation(this, "mteam"); root.addView(suiteNav);
    setContentView(root);
    root.requestApplyInsets();
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(false);
    s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    s.setSupportMultipleWindows(false);
    CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
    web.setDownloadListener(
        (url, agent, disposition, type, length) ->
            new com.cloudcoco.mteam.SuiteDialog.Builder(this)
                .setTitle("请使用 NAS 下载")
                .setMessage("返回资源详情，选择“下载到 NAS 主下载器”。原站下载链接不会发送到其他应用。")
                .setPositiveButton("知道了", null)
                .show());
    web.setWebViewClient(
        new WebViewClient() {
          @Override
          public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri u = request.getUrl();
            if (allowed(u)) return false;
            if (!request.isForMainFrame()) return true;
            if (TransportPolicy.publicExternalLink(u.toString())) {
              new com.cloudcoco.mteam.SuiteDialog.Builder(SiteActivity.this)
                  .setTitle("在浏览器打开外部网站？")
                  .setMessage(u.getHost())
                  .setNegativeButton("取消", null)
                  .setPositiveButton(
                      "打开",
                      (d, w) -> {
                        try {
                          startActivity(new Intent(Intent.ACTION_VIEW, u));
                        } catch (ActivityNotFoundException ignored) {
                        }
                      })
                  .show();
            } else {
              new com.cloudcoco.mteam.SuiteDialog.Builder(SiteActivity.this)
                  .setTitle("此链接不向外转发")
                  .setMessage("下载链接及含参数的站外链接可能携带站点令牌。请返回资源详情，使用 NAS 下载按钮。")
                  .setPositiveButton("知道了", null)
                  .show();
            }
            return true;
          }

          @Override
          public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
            h.cancel();
          }

          @Override
          public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest r) {
            Uri u = r.getUrl();
            if (!"https".equalsIgnoreCase(u.getScheme()))
              return new WebResourceResponse(
                  "text/plain", "UTF-8", new java.io.ByteArrayInputStream(new byte[0]));
            return null;
          }
        });
    String id = getIntent().getStringExtra("id");
    String url =
        "https://kp.m-team.cc/" + (id != null && id.matches("[0-9]+") ? "detail/" + id : "");
    String selected = getIntent().getStringExtra("url");
    if (selected != null && TransportPolicy.sitePageOrigin(selected)) url = selected;
    if (saved == null) web.loadUrl(url);
    else web.restoreState(saved);
  }

  @Override protected void onResume() {
    super.onResume(); refreshAppearance();
  }
  @Override public void onConfigurationChanged(android.content.res.Configuration config) {
    super.onConfigurationChanged(config);refreshAppearance();
  }
  private void refreshAppearance() {
    if (root != null && !appearance.equals(SuiteTheme.signature(this))) {
      SuiteTheme.prepare(this); SuiteTheme.applyWindow(this);
      SuiteTheme.Palette next = SuiteTheme.get(this); MteamAppearance.refresh(root, palette, next);
      palette = next; appearance = SuiteTheme.signature(this);
      root.removeView(suiteNav); suiteNav=SuiteTheme.navigation(this,"mteam");root.addView(suiteNav);
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    web.saveState(b);
    super.onSaveInstanceState(b);
  }

  @Override
  public void onBackPressed() {
    if (web.canGoBack()) web.goBack();
    else super.onBackPressed();
  }

  @Override
  protected void onDestroy() {
    web.destroy();
    super.onDestroy();
  }
}
