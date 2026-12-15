package com.cloudcoco.mteam;
import android.content.*;
import org.json.*;
final class MteamViewPreferences250 {
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("nas_mteam_view_250",0);}
 static String layout(Context c){return prefs(c).getString("layout",SuiteTheme.layout(c));}
 static String label(Context c){String s=layout(c);return "xl".equals(s)?"超大图":"grid".equals(s)?"大图":"列表";}
 static void layout(Context c,String s){prefs(c).edit().putString("layout",s).apply();}
 static JSONObject read(Context c,String key){try{return new JSONObject(prefs(c).getString(key,"{}"));}catch(Exception e){return new JSONObject();}}
 static void write(Context c,String key,JSONObject value){prefs(c).edit().putString(key,value.toString()).apply();}
}
