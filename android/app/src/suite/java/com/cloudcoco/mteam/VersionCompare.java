package com.cloudcoco.mteam;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Shared PT / NAS result comparison. Every choice keeps the original site-specific object. */
public final class VersionCompare {
  private VersionCompare(){}
  private static final Pattern RES=Pattern.compile("(?i)(?<![a-z0-9])(4320p|2160p|1080[pi]|720p|4k|8k)(?![a-z0-9])");
  private static final Pattern SOURCE=Pattern.compile("(?i)(UHD[ .-]?Blu[ .-]?ray|remux|Blu[ .-]?ray|WEB[ .-]?DL|WEBRIP|HDRip|HDTV|DVD)");
  private static final Pattern HDR=Pattern.compile("(?i)\\b(Dolby[ .-]?Vision|DoVi|DV|HDR10\\+?|HDR|SDR)\\b");
  private static final Pattern AUDIO=Pattern.compile("(?i)(?:\\b(?:Atmos|TrueHD|DTS(?:-HD)?|AC3|EAC3|FLAC|AAC|DDP|DD\\+)(?:[ .-]?\\d\\.\\d)?)|国语|粤语|双语");
  private static final Pattern SUB=Pattern.compile("简繁英|简繁|中字|简中|繁中|双语字幕|中文字幕|内封字幕|外挂字幕");
  private static String find(Pattern p,String s){Matcher m=p.matcher(s);return m.find()?m.group():"";}
  private static String val(JSONObject o,String...keys){
    for(String k:keys)if(!o.isNull(k)&&!o.optString(k).trim().isEmpty())return o.optString(k).trim();
    return "";
  }
  static String quality(JSONObject o){
    String q=find(RES,val(o,"title","name","resolution"));
    return q.equalsIgnoreCase("2160p")?"4K":q;
  }
  static String size(Context c,JSONObject o){
    long bytes=o.optLong("size_bytes",o.optLong("size",-1));
    return bytes>0?android.text.format.Formatter.formatFileSize(c,bytes):o.optString("size","—");
  }
  public static String site(JSONObject o){
    String s=val(o,"site","site_name","indexer");
    String key=s.toLowerCase(Locale.ROOT);
    if(key.contains("mteam")||key.contains("m-team")||key.contains("馒头"))return "馒头";
    if(key.contains("hdfans"))return "HDFans";
    if(key.contains("ourbits"))return "OurBits";
    return s.isEmpty()?"来源未标明":s;
  }
  static String line(JSONObject o){
    String name=val(o,"title","name"), desc=name+" "+val(o,"subtitle","description");
    String sub=val(o,"subtitles","subtitle_language"), track=val(o,"audio","audio_track");
    if(sub.isEmpty())sub=find(SUB,desc);
    if(track.isEmpty())track=find(AUDIO,desc);
    List<String> info=new ArrayList<>();
    for(String x:new String[]{quality(o),find(SOURCE,name),find(HDR,name)})if(!x.isEmpty())info.add(x);
    return (info.isEmpty()?"版本未标明":android.text.TextUtils.join(" · ",info))+
      "\n字幕 "+(sub.isEmpty()?"未标明":sub)+"    音轨 "+(track.isEmpty()?"未标明":track);
  }
  private static String group(JSONObject o){
    String title=val(o,"title","name").toLowerCase(Locale.ROOT);
    Matcher m=RES.matcher(title);
    String base=(m.find()?title.substring(0,m.start()):title).replaceAll("[ ._\\-\\[\\]()]+"," ").trim();
    // Require a year or season, and keep episodes and editions separate.
    if(!base.matches(".*\\b(?:19\\d\\d|20\\d\\d|s\\d{1,2}(?:e\\d{1,3})?)\\b.*"))return "";
    String episode=find(Pattern.compile("\\bs\\d{1,2}(?:e\\d{1,3})?\\b"),title);
    String cut=find(Pattern.compile("extended|director.?s.cut|theatrical|unrated|加长版|导演剪辑"),title);
    return base+"|"+episode+"|"+cut;
  }
  public static void add(Activity a,LinearLayout parent,JSONArray items,java.util.function.Consumer<JSONObject> open){
    if(items.length()<2)return;
    Map<String,List<JSONObject>> byTitle=new LinkedHashMap<>();
    List<JSONObject> all=new ArrayList<>();
    for(int i=0;i<items.length();i++){
      JSONObject o=items.optJSONObject(i);if(o==null)continue;all.add(o);
      String key=group(o);
      if(!key.isEmpty())byTitle.computeIfAbsent(key,k->new ArrayList<>()).add(o);
    }
    List<List<JSONObject>> groups=new ArrayList<>();List<String> labels=new ArrayList<>();
    for(Map.Entry<String,List<JSONObject>> e:byTitle.entrySet())if(e.getValue().size()>1){
      labels.add(e.getKey().split("\\|")[0]+" · "+e.getValue().size()+" 个版本");groups.add(e.getValue());
    }
    Button b=new Button(a);b.setTag("compare-versions");ActionButtons.apply(b,false);
    b.setText(groups.isEmpty()?"对比版本 · "+all.size()+" 项":"对比版本 · "+groups.size()+" 组同名资源");
    b.setOnClickListener(v->{
      if(groups.isEmpty()){compare(a,all,open);return;}
      List<String> options=new ArrayList<>(labels);options.add("对比全部结果");
      new SuiteDialog.Builder(a).setTitle("选择同名资源").setItems(options.toArray(new String[0]),
        (d,n)->compare(a,n==groups.size()?all:groups.get(n),open)).setNegativeButton("取消",null).show();
    });
    parent.addView(b,new LinearLayout.LayoutParams(-1,-2));
  }
  private static void compare(Activity a,List<JSONObject> items,java.util.function.Consumer<JSONObject> open){
    String[] labels=new String[items.size()];
    for(int i=0;i<items.size();i++){
      JSONObject o=items.get(i);
      boolean free=o.optBoolean("free")||o.optDouble("downloadvolumefactor",1)==0;
      labels[i]=site(o)+"   "+size(a,o)+"   "+o.optString("seeders","—")+" 做种"+(free?"   免费":"")+
         "\n"+line(o)+"\n"+val(o,"title","name");
    }
    LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);
    android.app.AlertDialog dialog=new SuiteDialog.Builder(a).setTitle("版本对比 · 点击看详情")
        .setView(list).setNegativeButton("关闭",null).create();
    for(int i=0;i<items.size();i++){
      final JSONObject item=items.get(i);
      TextView choice=SuiteTheme.text(a,labels[i],13,SuiteTheme.get(a).ink);
      choice.setTag("compare-item-"+i);choice.setPadding(16,22,16,22);
      choice.setLineSpacing(SuiteTheme.dp(a,3),1f);choice.setBackgroundResource(android.R.drawable.list_selector_background);
      choice.setOnClickListener(v->{dialog.dismiss();open.accept(item);});list.addView(choice);
      View divider=new View(a);divider.setBackgroundColor(SuiteTheme.get(a).border);
      list.addView(divider,new LinearLayout.LayoutParams(-1,1));
    }
    dialog.show();
  }
}
