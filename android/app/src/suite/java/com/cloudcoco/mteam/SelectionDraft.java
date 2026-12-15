package com.cloudcoco.mteam;
import android.content.Context;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collection;

/** Unsubmitted selection snapshots are separate from the currently visible page. */
public final class SelectionDraft {
  private SelectionDraft(){}
  private static String key(String namespace,String scope)throws Exception{
    byte[] bytes=MessageDigest.getInstance("SHA-256").digest(scope.getBytes(StandardCharsets.UTF_8));StringBuilder id=new StringBuilder(namespace+":");for(byte b:bytes)id.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return id.toString();
  }
  public static void save(Context c,String namespace,String scope,Collection<JSONObject> items,boolean choosing){
    if(scope==null||scope.isEmpty())return;
    try{JSONArray rows=new JSONArray();for(JSONObject item:items)rows.put(new JSONObject(item.toString()));c.getSharedPreferences("download_selection_drafts",0).edit().putString(key(namespace,scope),new JSONObject().put("items",rows).put("choosing",choosing).toString()).apply();}catch(Exception ignored){}
  }
  public static JSONObject load(Context c,String namespace,String scope){
    try{if(scope!=null&&!scope.isEmpty())return new JSONObject(c.getSharedPreferences("download_selection_drafts",0).getString(key(namespace,scope),"{}"));}catch(Exception ignored){}return new JSONObject();
  }
}
