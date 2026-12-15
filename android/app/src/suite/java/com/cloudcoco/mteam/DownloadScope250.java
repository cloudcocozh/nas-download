package com.cloudcoco.mteam;
import java.util.*;
import org.json.*;
/** Immutable action identities: selection never follows a refreshed or filtered list. */
final class DownloadScope250 {
  static String valid(String id) { return "2".equals(id)||"3".equals(id)||"4".equals(id)?id:"1"; }
  static String name(String id) { return "2".equals(id)?"HDFans 下载器":"3".equals(id)?"MTeam 下载器":"4".equals(id)?"OurBits 下载器":"主下载器"; }
  static List<JSONObject> select(JSONArray rows,int filter,String query,String source,String sort){
    String needle=query.trim();if(!needle.matches("(?i)(?:[a-f0-9]{40}|[a-f0-9]{64})"))return DownloadListModel.select(rows,filter,query,source,sort);
    List<JSONObject> exact=new ArrayList<>();for(JSONObject row:DownloadListModel.select(rows,filter,"",source,sort))if(needle.equalsIgnoreCase(row.optString("hash")))exact.add(row);return exact;
  }
  static JSONObject freeze(String downloader, Collection<String> hashes,String action,boolean files)throws JSONException {
    if(!Arrays.asList("1","2","3","4").contains(downloader))throw new IllegalArgumentException("无效下载器");
    if(!Arrays.asList("pause","resume","delete").contains(action))throw new IllegalArgumentException("无效操作");
    if(files&&!"delete".equals(action))throw new IllegalArgumentException("暂停或继续不能删除文件");
    LinkedHashSet<String> exact=new LinkedHashSet<>();
    for(String hash:hashes){if(hash==null||!hash.matches("(?:[a-fA-F0-9]{40}|[a-fA-F0-9]{64})"))throw new IllegalArgumentException("任务标识无效");exact.add(hash.toLowerCase(Locale.ROOT));}
    if(exact.isEmpty()||exact.size()>100)throw new IllegalArgumentException("一次请选择 1 至 100 个任务");
    return new JSONObject().put("downloader_id",downloader).put("hashes",new JSONArray(exact)).put("action",action).put("delete_files",files).put("confirm_delete_files",files&&"delete".equals(action)).put("request_id",UUID.randomUUID().toString());
  }
  static String result(JSONObject value){String status=value.optString("status");if("accepted".equals(status))return "下载器已接收操作；刷新列表核实最新状态";if("rejected".equals(status))return "操作未执行："+value.optString("error_code","请查看任务状态");return "操作结果尚未确认；保留原回执，不会自动重试";}
}
