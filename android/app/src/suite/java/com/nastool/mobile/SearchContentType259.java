package com.nastool.mobile;

import java.util.Arrays;
import org.json.*;

/** Only the server's verified classification is accepted; titles are never evidence. */
final class SearchContentType259 {
 static String filter(String value){return Arrays.asList("censored","uncensored","unknown").contains(value)?value:"all";}
 static String kind(JSONObject item){String value=item.optString("content_type");return Arrays.asList("normal","censored","uncensored").contains(value)?value:"unknown";}
 static String label(String value){return "censored".equals(value)?"有码":"uncensored".equals(value)?"无码":"unknown".equals(value)?"未标注":"全部类型";}
 static JSONArray select(JSONArray input,String filter){JSONArray out=new JSONArray();for(int i=0;i<input.length();i++){JSONObject row=input.optJSONObject(i);if(row!=null&&("all".equals(filter)||filter.equals(kind(row))))out.put(row);}return out;}
}
