package com.nastool.mobile;
import org.json.*;
import java.util.*;
/** Display grouping only. Every original row and download identity is retained. */
final class SearchVersionGroups250 {
 static String key(JSONObject row){
  String id=row.optString("tmdb_id",row.optString("tmdbid","")).trim();
  String type=row.optString("media_type",row.optString("type","")).trim().toLowerCase(Locale.ROOT);
  if(type.equals("电影"))type="movie";if(type.equals("电视剧")||type.equals("剧集"))type="tv";
  if(!id.matches("[1-9][0-9]*")||!(type.equals("movie")||type.equals("tv")))return "";
  if(type.equals("tv")){
   String season=range(row,"season","season_list"),episode=range(row,"episode","episode_list");
   // A show ID alone says nothing about which season/episodes this torrent contains.
   if(season.isEmpty()||episode.isEmpty())return "";
   return "tmdb:tv:"+id+":season="+season+":episode="+episode;
  }
  return "tmdb:movie:"+id;
 }
 static String range(JSONObject row,String field,String fallback){
  String value=row.optString(field,row.optString(fallback,"")).trim();
  return value.matches("[0-9]+(?:\\s*[-,]\\s*[0-9]+)*|\\[\\s*[0-9]+(?:\\s*,\\s*[0-9]+)*\\s*\\]")?value:"";
 }
 static LinkedHashMap<String,JSONArray> groups(JSONArray rows){LinkedHashMap<String,JSONArray> out=new LinkedHashMap<>();for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r==null)continue;String k=key(r);if(k.isEmpty())k="row:"+i;JSONArray g=out.get(k);if(g==null){g=new JSONArray();out.put(k,g);}g.put(r);}return out;}
 static JSONArray filter(JSONArray rows,String site,boolean free){JSONArray out=new JSONArray();for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r==null)continue;String source=r.optString("site",r.optString("site_name",""));if(!site.isEmpty()&&!site.equals(source))continue;if(free&&!Promotion.of(r).label.contains("FREE"))continue;out.put(r);}return out;}
}
