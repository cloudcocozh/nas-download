package com.cloudcoco.mteam;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.concurrent.*;
import okhttp3.*;

/** Full-screen native viewer; no remote page, scripts, cookies or browser navigation. */
final class ImageViewerDialog extends Dialog {
  private final ZoomImageView image;
  private final Button reset;
  private final TextView status;
  private final Button retry;
  private final ProgressBar progress;
  private final OkHttpClient client;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final Handler main = new Handler(Looper.getMainLooper());
  private final String nasOrigin, url;
  private boolean closed;
  private Bitmap bitmap;

  ImageViewerDialog(Context context, String nasOrigin, String url, OkHttpClient sourceClient) {
    super(context, android.R.style.Theme_Material_NoActionBar_Fullscreen);
    this.nasOrigin = nasOrigin; this.url = url;
    // Separate dispatcher lets closing the viewer cancel only its own request.
    client = sourceClient.newBuilder().dispatcher(new Dispatcher()).build();
    LinearLayout root = new LinearLayout(context); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(SuiteTheme.get(context).bg);
    LinearLayout actions = new LinearLayout(context); actions.setGravity(Gravity.CENTER_VERTICAL);
    Button close = new Button(context); close.setText("关闭"); close.setContentDescription("关闭图片，返回详情"); close.setOnClickListener(v -> dismiss());
    reset = new Button(context); reset.setText("还原"); reset.setEnabled(false);
    actions.addView(close); actions.addView(reset);
    TextView hint = new TextView(context); hint.setText("双击或双指缩放 · 拖动查看"); hint.setTextColor(SuiteTheme.get(context).ink); hint.setTextSize(12);
    actions.addView(hint,new LinearLayout.LayoutParams(0,-2,1));root.addView(actions,new LinearLayout.LayoutParams(-1,-2));
    FrameLayout frame = new FrameLayout(context); image = new ZoomImageView(context);image.setContentDescription("详情图片，可双击或双指缩放，放大后可拖动");frame.addView(image,new FrameLayout.LayoutParams(-1,-1));
    LinearLayout message = new LinearLayout(context);message.setOrientation(LinearLayout.VERTICAL);message.setGravity(Gravity.CENTER);message.setPadding(24,24,24,24);
    progress = new ProgressBar(context); message.addView(progress);
    status = new TextView(context);status.setTextColor(SuiteTheme.get(context).ink);status.setGravity(Gravity.CENTER);message.addView(status);
    retry = new Button(context);retry.setText("重试");retry.setOnClickListener(v -> load());message.addView(retry);
    FrameLayout.LayoutParams center = new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);frame.addView(message,center);
    root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);setCanceledOnTouchOutside(false);
    for (Button control : new Button[]{close, reset, retry}) { MteamAppearance.flatButton(control); }
    reset.setOnClickListener(v -> image.reset());
  }

  @Override public void show() { super.show();getWindow().setLayout(-1,-1);load(); }

  private void load() {
    if (closed) return;
    status.setVisibility(View.VISIBLE);status.setText("正在加载图片…");progress.setVisibility(View.VISIBLE);retry.setVisibility(View.GONE);
    worker.execute(() -> {
      Bitmap decoded = null;
      String error = null;
      try {
        SecureImageLoader.ImageData data = SecureImageLoader.load(client,nasOrigin,url,ImageDiskCache.shared(getContext()));
        BitmapFactory.Options bounds = new BitmapFactory.Options();bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data.bytes,0,data.bytes.length,bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("无法解码这张图片");
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while ((long)(bounds.outWidth / options.inSampleSize) * (bounds.outHeight / options.inSampleSize) > 12_000_000
            || bounds.outWidth / options.inSampleSize > 8192 || bounds.outHeight / options.inSampleSize > 8192) options.inSampleSize *= 2;
        decoded = BitmapFactory.decodeByteArray(data.bytes,0,data.bytes.length,options);
        if (decoded == null) throw new IOException("无法解码这张图片");
      } catch (IOException | RuntimeException e) {
        error = "图片未能加载，请重试。图床不可用或图片不受支持时仍可能失败。";
      } catch (OutOfMemoryError e) {
        error = "图片过大，当前设备内存不足。请关闭后重试。";
      }
      final Bitmap result = decoded;final String failure = error;
      main.post(() -> {
        if (closed) {if(result != null)result.recycle();return;}
        progress.setVisibility(View.GONE);
        if (result == null) {status.setText(failure);retry.setVisibility(View.VISIBLE);return;}
        bitmap = result;image.setImageBitmap(result);status.setVisibility(View.GONE);reset.setEnabled(true);
      });
    });
  }

  @Override public void dismiss() {
    closed = true;client.dispatcher().cancelAll();worker.shutdownNow();
    image.setImageDrawable(null);
    // Drop ownership; let the renderer release the bitmap safely after its next frame.
    bitmap = null;
    super.dismiss();
  }
}
