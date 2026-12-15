package com.cloudcoco.mteam;
import com.nasdownload.app.R;

import android.app.Activity;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import org.json.*;
import static com.cloudcoco.mteam.Studio.*;

/** The second home page shares the same /overview snapshot as the device totals. */
final class HomeDownloaders extends LinearLayout {
  private final Activity owner;
  private final SuiteTheme.Palette palette;
  private final TextView status;
  private final Entry[] entries=new Entry[4];
  private final String[] ids={"1","3","2","4"};
  private boolean populated;

  HomeDownloaders(Activity a,int height,Runnable details){
    super(a);
    owner=a;
    palette=SuiteTheme.get(a);
    setOrientation(VERTICAL);
    setTag("home-downloaders");
    LinearLayout heading=section(a,"下载器概览","汇总",details);
    status=label(a,"",12,dim(a),true);
    status.setTag("home-downloader-state");
    status.setGravity(Gravity.CENTER);
    status.setSingleLine();
    status.setBackground(ReferenceUi.shape(a,soft(a),13));
    status.setPadding(dp(7),dp(2),dp(7),dp(2));
    LayoutParams info=new LayoutParams(-2,-2);
    info.leftMargin=dp(8);
    heading.addView(status,1,info);
    addView(heading);
    LinearLayout card=col(a);
    card.setTag("home-downloaders-card");
    card.setGravity(Gravity.CENTER_VERTICAL);
    panel(card,21);
    addView(card,new LayoutParams(-1,height));
    for(int i=0;i<4;i++){
      if(i>0)divider(card,50);
      entries[i]=new Entry(i);
      card.addView(entries[i].line,new LayoutParams(-1,0,1));
    }
    clear("读取中");
  }
  private int dp(int value){return d(owner,value);}
  private void state(String value,boolean alert){
    status.setText(value);
    status.setTextColor(alert?palette.danger:dim(owner));
  }
  void clear(String message){
    populated=false;
    state(message,false);
    for(Entry entry:entries)entry.unavailable(message);
  }
  void failed(){
    if(!populated)clear("读取失败");
    state(populated?"上次数据":"读取失败",true);
  }
  void bind(JSONObject data){
    int online=0;
    for(Entry entry:entries){
      JSONObject source=find(data,entry.id);
      if(source==null){entry.unavailable("暂无数据");continue;}
      if(!"ok".equals(source.optString("status"))){entry.unavailable("暂不可用");continue;}
      JSONObject summary=source.optJSONObject("summary");
      if(summary==null){entry.unavailable("暂无数据");continue;}
      online++;
      entry.bind(summary,source.optJSONObject("upload"));
    }
    populated=true;
    boolean cached=data.optBoolean("cached");
    state(cached?"缓存 "+online+"/4":online+"/4 在线",!cached&&online!=4);
  }
  static JSONObject find(JSONObject data,String id){
    JSONArray list=data==null?null:data.optJSONArray("downloaders");
    if(list!=null)for(int i=0;i<list.length();i++){
      JSONObject source=list.optJSONObject(i);
      if(source!=null&&id.equals(source.optString("id")))return source;
    }
    return null;
  }

  private final class Entry {
    final String id;
    final LinearLayout line=row(owner);
    final TextView down=label(owner,"",14,palette.ink,false);
    final TextView up=label(owner,"",14,palette.ink,false);
    final TextView caption=label(owner,"",11,dim(owner),false);
    Entry(int index){
      id=ids[index];
      line.setTag("home-downloader-"+id);
      line.setPadding(dp(12),0,dp(12),0);
      line.setFocusable(true);
      line.setBackground(ripple(owner,null,10));
      line.setOnClickListener(v->SuiteNavigation.downloads(owner,id));
      View icon;
      if(index==0){
        ImageView device=new ImageView(owner);
        device.setImageResource(R.drawable.ic_suite);
        icon=device;
      }else icon=siteMark(owner,index-1);
      line.addView(icon,new LayoutParams(dp(29),dp(29)));
      LinearLayout words=col(owner);
      words.setPadding(dp(9),0,0,0);
      line.addView(words,new LayoutParams(0,-2,1));
      LinearLayout rates=row(owner);
      words.addView(rates,new LayoutParams(-1,dp(21)));
      TextView name=label(owner,SuiteNotifications.name(id),14,palette.ink,true);
      name.setSingleLine();name.setHorizontallyScrolling(false);
      name.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,TypedValue.COMPLEX_UNIT_SP);
      name.setGravity(Gravity.CENTER_VERTICAL);
      rates.addView(name,new LayoutParams(0,-1,1));
      addRate(rates,down,"rx",blue(owner));
      addRate(rates,up,"tx",palette.success);
      caption.setTag("home-transfer-meta-"+id);
      caption.setSingleLine();caption.setHorizontallyScrolling(false);
      caption.setAutoSizeTextTypeUniformWithConfiguration(10,12,1,TypedValue.COMPLEX_UNIT_SP);
      caption.setGravity(Gravity.CENTER_VERTICAL);
      words.addView(caption,new LayoutParams(-1,dp(18)));
    }
    private void addRate(LinearLayout rates,TextView speed,String kind,int color){
      speed.setTag("home-"+kind+"-"+id);
      LinearLayout group=row(owner);
      group.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
      group.addView(new ReferenceUi.Glyph(owner,kind,color),new LayoutParams(dp(14),dp(14)));
      speed.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
      speed.setPadding(dp(2),0,0,0);
      group.addView(speed,new LayoutParams(-2,-1));
      rates.addView(group,new LayoutParams(0,-1,1.08f));
    }
    private void values(double rx,double tx,String detail){
      speedLabel(down,rx,14,11);speedLabel(up,tx,14,11);
      caption.setText(detail);
      line.setContentDescription(SuiteNotifications.name(id)+"，下载 "+down.getText()+"，上传 "+up.getText()+"，"+detail);
    }
    void unavailable(String message){values(-1,-1,message);}
    void bind(JSONObject summary,JSONObject upload){
      long total=summary.optLong("total_count",-1),done=summary.optLong("completed_count",-1);
      long today=upload==null?-1:upload.optLong("today_uploaded_bytes",-1);
      String size=today<0?"—":android.text.format.Formatter.formatShortFileSize(owner,today);
      String detail="已完成 "+(done<0?"—":done)+" / "+(total<0?"—":total)+"   ·   今日上传 "+size;
      values(summary.optDouble("download_speed",-1),summary.optDouble("upload_speed",-1),detail);
    }
  }
}
