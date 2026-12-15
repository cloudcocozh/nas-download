package com.cloudcoco.mteam;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import org.json.*;
import static com.cloudcoco.mteam.Studio.*;

/** Search landing page. Read-only, normal-category ranking from the existing PT endpoint. */
public final class StudioShelf extends LinearLayout {
  private final Activity host;
  private final LinearLayout posters;
  private final okhttp3.OkHttpClient pictures=ImageRequests.client();
  private final SuiteTheme.Palette colors;
  private ExecutorService work;
  private volatile ApiClient session;
  private int generation;

  public StudioShelf(Activity a,EditText draft){
    super(a);host=a;colors=SuiteTheme.get(a);setOrientation(VERTICAL);
    setTag("search-shelf");
    addView(section(a,"热门资源","浏览 PT",()->a.startActivity(new Intent(a,PtActivity.class))));
    posters=row(a);posters.setGravity(Gravity.TOP);posters.setTag("hot-titles");addView(posters);
    addView(section(a,"按站点查找","",()->{}));
    LinearLayout caption=(LinearLayout)getChildAt(2);caption.getChildAt(2).setVisibility(GONE);caption.setMinimumHeight(d(a,55));
    LinearLayout choices=row(a);addView(choices);
    String[] labels={"馒头","HDFans","OurBits"},keys={"mteam","hdfans","ourbits"};
    for(int i=0;i<3;i++){
      final String id=keys[i];
      LinearLayout option=col(a);option.setGravity(Gravity.CENTER);panel(option,16);
      option.setTag("search-only-"+id);option.setContentDescription("单独搜索 "+labels[i]);
      option.setForeground(ripple(a,null,16));option.setFocusable(true);
      option.addView(siteMark(a,i),new LayoutParams(d(a,30),d(a,30)));
      TextView t=label(a,labels[i],13,colors.ink,true);t.setGravity(Gravity.CENTER);t.setPadding(0,d(a,5),0,0);option.addView(t);
      option.setOnClickListener(v->a.startActivity(new Intent(a,PtActivity.class)
        .putExtra("site",id).putExtra("mode","search").putExtra("studio_keyword",draft.getText().toString().trim())));
      LayoutParams p=new LayoutParams(0,d(a,74),1);if(i>0)p.leftMargin=d(a,8);choices.addView(option,p);
    }
    message("正在读取热门资源…",false);
  }
  private void message(String msg,boolean retry){
    posters.removeAllViews();
    TextView t=label(host,msg,13,colors.muted,false);panel(t,16);
    t.setGravity(Gravity.CENTER);t.setPadding(d(host,10),0,d(host,10),0);
    if(retry)t.setOnClickListener(v->load());
    posters.addView(t,new LayoutParams(-1,d(host,70)));
  }
  @Override protected void onAttachedToWindow(){super.onAttachedToWindow();load();}
  @Override protected void onDetachedFromWindow(){
    generation++;
    if(work!=null)work.shutdownNow();
    ApiClient api=session;if(api!=null)api.transport.dispatcher().cancelAll();
    super.onDetachedFromWindow();
  }
  private void load(){
    int token=++generation;
    if(work!=null)work.shutdownNow();
    ExecutorService pool=Executors.newFixedThreadPool(3);work=pool;
    message("正在读取热门资源…",false);
    pool.execute(()->{
      try{
        ApiClient api=SavedConnection.create(host);session=api;
        if(Thread.currentThread().isInterrupted())return;
        JSONArray data=api.call("/pt/mteam/search?q=&page=1&category=normal&sort=seeders&direction=desc&free=0",null).getJSONArray("items");
        host.runOnUiThread(()->{if(generation==token&&isAttachedToWindow())bind(data,api,pool,token);});
      }catch(Exception e){
        host.runOnUiThread(()->{if(generation==token&&isAttachedToWindow())message("热门资源暂不可用，点此重试",true);});
      }
    });
  }
  private void bind(JSONArray data,ApiClient api,ExecutorService pool,int token){
    posters.removeAllViews();
    for(int i=0;i<data.length()&&posters.getChildCount()<3;i++){
      JSONObject item=data.optJSONObject(i);if(item==null||item.optBoolean("is_adult"))continue;
      String id=item.optString("id"),url=item.optString("poster"),title=item.optString("title");
      if(!id.matches("[0-9]{1,20}")||title.isEmpty()||url.isEmpty())continue;
      LinearLayout card=col(host);card.setContentDescription(title);card.setFocusable(true);
      card.setOnClickListener(v->host.startActivity(new Intent(host,MainActivity.class).putExtra("search_resource_id",id)));
      ImageView cover=new ImageView(host){
        @Override protected void onMeasure(int ws,int hs){super.onMeasure(ws,MeasureSpec.makeMeasureSpec(Math.round(1.16f*MeasureSpec.getSize(ws)),MeasureSpec.EXACTLY));}
      };
      cover.setBackground(ReferenceUi.shape(host,colors.surface2,13));cover.setClipToOutline(true);
      cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setImageDrawable(ReferenceUi.placeholder(host));
      card.addView(cover,new LayoutParams(-1,-2));
      TextView t=label(host,shortName(title),13,colors.ink,true);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
      t.setPadding(d(host,2),d(host,7),0,0);card.addView(t,new LayoutParams(-1,-2));
      LayoutParams lp=new LayoutParams(0,-2,1);if(posters.getChildCount()>0)lp.leftMargin=d(host,10);posters.addView(card,lp);
      pool.execute(()->{
        try{
          byte[] bytes=SecureImageLoader.load(pictures,api.origin.toString(),url,ImageDiskCache.shared(host)).bytes;
          BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
          BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
          while(Math.max(opts.outWidth,opts.outHeight)/Math.max(1,opts.inSampleSize)>840)opts.inSampleSize=Math.max(1,opts.inSampleSize)*2;
          opts.inJustDecodeBounds=false;
          Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
          host.runOnUiThread(()->{if(token==generation&&b!=null&&cover.isAttachedToWindow())cover.setImageBitmap(b);});
        }catch(Exception ignored){}
      });
    }
    if(posters.getChildCount()==0)message("暂无可展示的热门资源，点此重试",true);
    else while(posters.getChildCount()<3)posters.addView(new View(host),new LayoutParams(0,1,1));
  }
}
