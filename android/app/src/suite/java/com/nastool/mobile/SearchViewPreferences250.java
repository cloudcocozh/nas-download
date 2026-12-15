package com.nastool.mobile;
import android.content.*;
import org.json.*;
/** Search-only preferences: never writes the MTeam/global presentation state. */
final class SearchViewPreferences250 {
 final SharedPreferences prefs; final Context context;
 SearchViewPreferences250(Context c){context=c;prefs=c.getSharedPreferences("nas_search_view_250",0);if(!prefs.contains("layout"))prefs.edit().putString("layout",com.cloudcoco.mteam.SuiteTheme.layout(c)).apply();}
 String layout(){return prefs.getString("layout",com.cloudcoco.mteam.SuiteTheme.layout(context));}
 String layoutLabel(){String l=layout();return "xl".equals(l)?"超大图":"grid".equals(l)?"大图":"列表";}
 void layout(String v){prefs.edit().putString("layout",v).apply();}
 String contentType(){return SearchContentType259.filter(prefs.getString("content_type","all"));}
 void contentType(String value){prefs.edit().putString("content_type",SearchContentType259.filter(value)).apply();}
 String site(){return prefs.getString("site","");}
 boolean free(){return prefs.getBoolean("free",false);}
 boolean fold(){return prefs.getBoolean("fold",false);}
 JSONArray presets(){try{return new JSONArray(prefs.getString("presets","[]"));}catch(Exception e){return new JSONArray();}}
 void save(String name,String sort,boolean asc){try{JSONArray a=presets(),out=new JSONArray();String n=name.trim();if(n.isEmpty())return;for(int i=0;i<a.length();i++)if(!n.equals(a.getJSONObject(i).optString("name")))out.put(a.get(i));if(out.length()>=20)out.remove(0);out.put(new JSONObject().put("name",n).put("site",site()).put("free",free()).put("fold",fold()).put("layout",layout()).put("sort",sort).put("ascending",asc));prefs.edit().putString("presets",out.toString()).apply();}catch(Exception ignored){}}
 void apply(JSONObject v){prefs.edit().putString("site",v.optString("site")).putBoolean("free",v.optBoolean("free")).putBoolean("fold",v.optBoolean("fold")).putString("layout",v.optString("layout","list")).apply();}
 void remove(int i){JSONArray a=presets();a.remove(i);prefs.edit().putString("presets",a.toString()).apply();}
}
