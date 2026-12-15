package com.cloudcoco.mteam;

import java.util.*;
import org.json.*;

/** Pure transition logic. Initial completed tasks never count as new completions. */
final class NotificationRules {
  static boolean validId(String id){return "1".equals(id)||"2".equals(id)||"3".equals(id)||"4".equals(id);}
  static boolean validHash(String hash){return hash!=null&&hash.matches("(?i)(?:[a-f0-9]{40}|[a-f0-9]{64})");}
  static boolean complete(JSONObject row){return row.has("complete")&&!row.isNull("complete")?row.optBoolean("complete"):row.has("progress")&&row.optDouble("progress",0)>=1;}
  static Set<String> pending(JSONArray rows){
    Set<String> out=new LinkedHashSet<>();if(rows==null)return out;
    for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row==null)continue;boolean known=(row.has("complete")&&!row.isNull("complete"))||(row.has("progress")&&!row.isNull("progress"));String hash=row.optString("hash").toLowerCase(Locale.ROOT);if(validHash(hash)&&known&&!complete(row))out.add(hash);}
    return out;
  }
  static List<JSONObject> completed(Set<String> before,JSONArray rows){
    List<JSONObject> out=new ArrayList<>();Set<String> seen=new HashSet<>();if(rows==null)return out;
    for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row==null)continue;String hash=row.optString("hash").toLowerCase(Locale.ROOT);if(validHash(hash)&&before.contains(hash)&&complete(row)&&seen.add(hash))out.add(row);}
    return out;
  }
}
