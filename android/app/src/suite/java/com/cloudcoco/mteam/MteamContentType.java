package com.cloudcoco.mteam;

import java.util.*;
import org.json.*;

/** Resolve the site's taxonomy; never infer classification from a resource title. */
final class MteamContentType {
  static String filter(String value){return Arrays.asList("censored","uncensored","unknown").contains(value)?value:"all";}
  static String filterLabel(String value){return "censored".equals(value)?"有码":"uncensored".equals(value)?"无码":"unknown".equals(value)?"未标注":"全部类型";}
  static String kind(JSONArray categories,JSONObject item){
    String raw=item.optString("category");String id=raw.matches("[0-9]{1,20}")?"cat:"+raw:raw;
    JSONObject known=category(categories,id);
    if(known==null)return "unknown";
    if(!adult(categories,id))return "normal";
    String label=label(categories,id);
    return "有码".equals(label)?"censored":"无码".equals(label)?"uncensored":"unknown";
  }
  static JSONArray select(JSONArray categories,JSONArray rows,String filter){
    JSONArray result=new JSONArray();for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item!=null&&("all".equals(filter)||filter.equals(kind(categories,item))))result.put(item);}return result;
  }
  static JSONObject category(JSONArray categories,String id){
    if(categories!=null)for(int i=0;i<categories.length();i++){
      JSONObject c=categories.optJSONObject(i);
      if(c!=null&&id.equals(c.optString("id")))return c;
    }
    return null;
  }
  static boolean adult(JSONArray categories,String id){
    JSONObject c=category(categories,id);
    return c!=null&&("adult".equals(c.optString("mode"))||"adult".equals(id));
  }
  static String root(JSONArray categories,boolean censored){
    String found="";
    if(categories!=null)for(int i=0;i<categories.length();i++){
      JSONObject c=categories.optJSONObject(i);
      if(c==null||!"adult".equals(c.optString("mode"))||!c.optString("parent_id").isEmpty()||!c.optString("id").matches("cat:[0-9]{1,20}"))continue;
      String name=c.optString("name").replace('碼','码').toLowerCase(Locale.ROOT);
      boolean uncensored=name.contains("无码")||name.matches(".*\\buncensored\\b.*");
      boolean matches=censored?!uncensored&&(name.contains("有码")||name.matches(".*\\bcensored\\b.*")):uncensored;
      if(matches){if(!found.isEmpty())return "";found=c.optString("id");}
    }
    return found;
  }
  static String label(JSONArray categories,String selected){
    if("adult".equals(selected))return "全部成人";
    String censored=root(categories,true),uncensored=root(categories,false);
    Set<String> seen=new HashSet<>();String id=selected;
    while(!id.isEmpty()&&seen.add(id)){
      if(id.equals(censored))return "有码";
      if(id.equals(uncensored))return "无码";
      JSONObject c=category(categories,id);if(c==null)break;
      String parent=c.optString("parent_id");id=parent.isEmpty()?"":"cat:"+parent;
    }
    return "其他成人";
  }
}
