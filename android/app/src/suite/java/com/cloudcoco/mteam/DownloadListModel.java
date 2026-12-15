package com.cloudcoco.mteam;

import org.json.*;
import java.util.*;

/** Pure local view of the snapshot. Never changes downloader preferences or tasks. */
final class DownloadListModel {
  static String site(JSONObject item){String s=item.optString("site","");return s.isEmpty()||s.equals("null")?"来源未识别":s;}
  static boolean complete(JSONObject item){double n=item.optDouble("progress",0);return Double.isFinite(n)&&n>=1;}
  static List<JSONObject> select(JSONArray snapshot,int state,String query,String source,String sort){
    List<JSONObject> rows=new ArrayList<>();String needle=query.trim().toLowerCase(Locale.ROOT);
    if(snapshot!=null)for(int i=0;i<snapshot.length();i++){
      JSONObject item=snapshot.optJSONObject(i);if(item==null)continue;
      String taskState=item.optString("state").toLowerCase(Locale.ROOT);boolean paused=taskState.startsWith("paused")||taskState.startsWith("stopped")||taskState.equals("stoped");
      if(state==0&&(complete(item)||paused)||state==1&&(!complete(item)||paused)||state==3&&!paused)continue;
      if(!source.isEmpty()&&!source.equals(site(item)))continue;
      if(!needle.isEmpty()&&!item.optString("name").toLowerCase(Locale.ROOT).contains(needle)&&!item.optString("hash").equalsIgnoreCase(needle))continue;
      rows.add(item);
    }
    if(!"original".equals(sort))rows.sort((a,b)->{
      String key="upload".equals(sort)?"upload_speed":"size".equals(sort)?"size":"added_on";
      double x=a.optDouble(key,Double.NaN),y=b.optDouble(key,Double.NaN);
      if(!Double.isFinite(x)||x<0)return !Double.isFinite(y)||y<0?0:1;
      if(!Double.isFinite(y)||y<0)return -1;
      return Double.compare(y,x);
    });
    return rows;
  }
  static double[] summary(JSONArray items){
    double down=0,up=0,size=0;int active=0,complete=0;
    if(items!=null)for(int i=0;i<items.length();i++){JSONObject t=items.optJSONObject(i);if(t==null)continue;
      double d=Math.max(0,t.optDouble("download_speed",0)),u=Math.max(0,t.optDouble("upload_speed",0));
      if(!Double.isFinite(d))d=0;if(!Double.isFinite(u))u=0;down+=d;up+=u;if(d>0||u>0)active++;
      if(complete(t))complete++;double b=t.optDouble("completed_bytes",0);if(Double.isFinite(b)&&b>0)size+=b;
    }
    return new double[]{down,up,active,items==null?0:items.length(),complete,size};
  }
}
