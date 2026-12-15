package com.cloudcoco.mteam;

import android.annotation.SuppressLint;
import android.content.Context;
import android.webkit.*;
import java.io.*;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import okhttp3.*;

/** All WebView requests are intercepted; only independently fetched HTTPS images can render. */
final class RichContentView extends WebView {
  private final OkHttpClient imageClient = ImageRequests.client();
  private final String nasOrigin;
  private final String sourceDocument;
  private int restoreScroll;
  private java.util.function.IntConsumer scrollObserver;
  private final java.util.Set<String> deferredImages = new java.util.HashSet<>();
  void restoreReadingPosition(int y) { restoreScroll=Math.max(0,y); }
  void observeReadingPosition(java.util.function.IntConsumer observer) { scrollObserver=observer; }
  @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){super.onScrollChanged(x,y,oldX,oldY);if(scrollObserver!=null)scrollObserver.accept(y);}

  private String appearanceSignature = "";
  private ImageViewerDialog imageViewer;
  private float touchX, touchY;
  private long touchStarted;
  private boolean possibleImageTap;

  @SuppressLint("SetJavaScriptEnabled")
  RichContentView(Context context, String origin, String document) {
    this(context, origin, document, raw -> android.widget.Toast.makeText(context, "此链接不在正文中打开", android.widget.Toast.LENGTH_SHORT).show());
  }

  RichContentView(Context context, String origin, String document, java.util.function.Consumer<String> link) {
    super(context);
    nasOrigin = origin; sourceDocument = document;
    java.util.regex.Matcher deferred=java.util.regex.Pattern.compile("data-lazy-image=\"([^\"]+)\"").matcher(document);
    while(deferred.find())deferredImages.add(deferred.group(1).replace("&amp;","&").replace("&#39;","'").replace("&quot;","\""));
    WebSettings settings = getSettings();
    settings.setJavaScriptEnabled(false);
    settings.setDomStorageEnabled(false);
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    settings.setAllowFileAccessFromFileURLs(false);
    settings.setAllowUniversalAccessFromFileURLs(false);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    settings.setSupportMultipleWindows(false);
    settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false);
    setDownloadListener((url, userAgent, disposition, mime, length) -> {});
    setWebViewClient(new WebViewClient() {
      @Override public void onPageFinished(WebView view, String url) { if (restoreScroll > 0) { final int y=restoreScroll; restoreScroll=0; post(() -> scrollTo(0,y)); } }
      @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest r) { if (r.isForMainFrame() && r.hasGesture()) openLink(r.getUrl().toString(),link); return true; }
      @Override public boolean shouldOverrideUrlLoading(WebView view, String url) { openLink(url,link); return true; }
      @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest r) {
        if (r.isForMainFrame() || !"GET".equals(r.getMethod())) return blocked();
        return fetchImage(r.getUrl().toString());
      }
    });
    refreshAppearance();
  }

  private void openLink(String raw,java.util.function.Consumer<String> link){
    if(deferredImages.contains(raw)&&TransportPolicy.richImageUrl(nasOrigin,raw)){
      if(imageViewer==null){imageViewer=new ImageViewerDialog(getContext(),nasOrigin,raw,imageClient);imageViewer.setOnDismissListener(d->imageViewer=null);imageViewer.show();}
    }else link.accept(raw);
  }
  private static String css(int color) { return String.format(java.util.Locale.ROOT, "#%06x", color & 0xffffff); }
  void refreshAppearance() {
    if (appearanceSignature.equals(SuiteTheme.signature(getContext()))) return;
    appearanceSignature = SuiteTheme.signature(getContext()); restoreScroll = getScrollY();
    SuiteTheme.Palette p = SuiteTheme.get(getContext()); setBackgroundColor(p.surface);
    String style = "<style>html,body{color:" + css(p.ink) + "!important;background:" + css(p.surface)
        + "!important}a{color:" + css(p.accent) + "!important}.meta{color:" + css(p.muted)
        + "!important}pre,.warning,blockquote{background:" + css(p.surface2) + "!important;color:" + css(p.ink)
        + "!important}.forum-avatar{background:"+css(p.surface2)+"!important;color:"+css(p.accent)+"!important}td,th,.file,blockquote,.forum-post{border-color:" + css(p.border) + "!important}</style>";
    loadDataWithBaseURL("https://local-content.invalid/", sourceDocument.replace("</head>", style + "</head>"), "text/html", "UTF-8", null);
  }

  private WebResourceResponse blocked() {
    return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
  }

  private WebResourceResponse failedImage(String reason) {
    android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(900, 110, android.graphics.Bitmap.Config.ARGB_8888);
    android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
    canvas.drawColor(0xfffff2d9);
    android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    paint.setColor(0xff765522); paint.setTextSize(28);
    canvas.drawText("图片未能加载：" + reason, 22, 45, paint);
    paint.setTextSize(23); canvas.drawText("可刷新重试；原图床不可用时仍可能失败", 22, 84, paint);
    ByteArrayOutputStream data = new ByteArrayOutputStream();
    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, data); bitmap.recycle();
    return new WebResourceResponse("image/png", null, new ByteArrayInputStream(data.toByteArray()));
  }

  private WebResourceResponse fetchImage(String raw) {
    try {
      SecureImageLoader.ImageData data = SecureImageLoader.load(imageClient, nasOrigin, raw, ImageDiskCache.shared(getContext()));
      return new WebResourceResponse(data.mime, null, new ByteArrayInputStream(data.bytes));
    } catch (Exception error) {
      String reason = error.getMessage();
      return failedImage(reason != null && reason.matches("图床返回 [0-9]{3}") ? reason : "网络连接失败、图片不受支持或超过大小限制");
    }
  }

  @Override public boolean onTouchEvent(MotionEvent event) {
    int action = event.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) {
      touchX = event.getX(); touchY = event.getY(); touchStarted = event.getEventTime(); possibleImageTap = true;
    } else if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
      possibleImageTap = false;
    } else if (action == MotionEvent.ACTION_MOVE) {
      float dx = event.getX() - touchX, dy = event.getY() - touchY;
      int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
      if (dx * dx + dy * dy > slop * slop) possibleImageTap = false;
    } else if (action == MotionEvent.ACTION_UP) {
      float dx = event.getX() - touchX, dy = event.getY() - touchY;
      int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
      boolean tapped = possibleImageTap && dx * dx + dy * dy <= slop * slop
          && event.getEventTime() - touchStarted < ViewConfiguration.getLongPressTimeout();
      possibleImageTap = false;
      HitTestResult hit = getHitTestResult();
      if (tapped && hit != null && (hit.getType() == HitTestResult.IMAGE_TYPE || hit.getType() == HitTestResult.SRC_IMAGE_ANCHOR_TYPE)) {
        String raw = hit.getExtra();
        // Cancel WebView's pending click so image anchors never follow their enclosing link.
        MotionEvent cancel = MotionEvent.obtain(event); cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.onTouchEvent(cancel); cancel.recycle();
        if (raw != null && TransportPolicy.richImageUrl(nasOrigin, raw) && imageViewer == null) {
          imageViewer = new ImageViewerDialog(getContext(), nasOrigin, raw, imageClient);
          imageViewer.setOnDismissListener(dialog -> imageViewer = null);
          imageViewer.show();
        }
        return true;
      }
    }
    return super.onTouchEvent(event);
  }

  @Override public void destroy() {
    if (imageViewer != null) imageViewer.dismiss();
    imageClient.dispatcher().cancelAll();
    super.destroy();
  }
}


