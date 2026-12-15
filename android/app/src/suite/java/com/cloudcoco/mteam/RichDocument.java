package com.cloudcoco.mteam;

import org.json.*;

/** Local document only. Remote descriptions have already been sanitized by the NAS. */
final class RichDocument {
  static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;");
  }

  static String wrap(String body) {
    return "<!doctype html><html lang='zh-CN'><head><meta charset='utf-8'>"
        + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
        + "<meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; img-src https:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-src 'none'\">"
        + "<style>body{margin:0;padding:16px;color:#172b3a;background:#fff;font:16px/1.65 sans-serif;overflow-wrap:anywhere}"
        + "h1{font-size:22px;line-height:1.4}h2{font-size:18px;margin:24px 0 10px}p{margin:10px 0}"
        + "img{max-width:100%!important;height:auto!important;object-fit:contain}table{display:block;max-width:100%;overflow-x:auto;border-collapse:collapse}"
        + ".rich{white-space:pre-wrap}.rich table{white-space:normal}td,th{padding:7px;border:1px solid #dce6eb;min-width:70px}pre{white-space:pre-wrap;overflow-wrap:anywhere;background:#f4f7fa;padding:12px}"
        + "blockquote{margin:12px 0;padding-left:12px;border-left:3px solid #abc8d8}a{color:#146b91}.meta{color:#607787;font-size:14px}"
        + ".warning{background:#fff2d9;padding:12px;border-radius:8px}.file{padding:8px 0;border-bottom:1px solid #e6edf1}</style></head><body>"
        + body + "</body></html>";
  }

  static String detail(JSONObject item) {
    StringBuilder b = new StringBuilder();
    b.append("<h1>").append(escape(item.optString("title"))).append("</h1>");
    b.append("<p class='meta'>").append(escape(item.optString("subtitle"))).append("</p>");
    JSONArray metadata = item.optJSONArray("metadata");
    if (metadata != null) {
      b.append("<table>");
      for (int i = 0; i < metadata.length(); i++) {
        JSONObject m = metadata.optJSONObject(i);
        if (m != null) b.append("<tr><th>").append(escape(m.optString("name")))
            .append("</th><td>").append(escape(m.optString("value"))).append("</td></tr>");
      }
      b.append("</table>");
    }
    appendErrors(b, item.optJSONArray("section_errors"));
    b.append("<h2>完整介绍</h2>");
    String html = item.optString("description_html");
    b.append("<div class='rich'>").append(html.isEmpty() ? "<pre>" + escape(item.optString("description", "暂无介绍")) + "</pre>" : html).append("</div>");
    String media = item.optString("media_info");
    if (!media.isEmpty()) b.append("<h2>媒体信息</h2><pre>").append(escape(media)).append("</pre>");
    JSONArray files = item.optJSONArray("files");
    if (files != null) {
      b.append("<h2>文件清单 · ").append(files.length()).append("</h2>");
      for (int i = 0; i < files.length(); i++) {
        JSONObject f = files.optJSONObject(i);
        if (f != null) b.append("<div class='file'>").append(escape(f.optString("name")))
            .append("<br><span class='meta'>").append(escape(MainActivity.size(f.optDouble("size"))))
            .append("</span></div>");
      }
      if (files.length() == 0) b.append("<p class='meta'>站点未提供文件条目。</p>");
    }
    return wrap(b.toString());
  }

  static String task(JSONObject task,JSONObject resource,String explanation,String diagnosis) {
    StringBuilder b=new StringBuilder();
    b.append("<h1>").append(escape(task.optString("name"))).append("</h1><p class='meta'>")
      .append(escape(MainActivity.downloadVolume(task))).append("</p><p>").append(escape(explanation)).append("</p>");
    b.append("<h2>原网页资料</h2>");
    JSONObject item=resource==null?null:resource.optJSONObject("item");
    if(item==null){b.append("<p class='warning'>").append(escape(resource==null?"正在读取对应资源的图片、版本、字幕与音轨…":resource.optString("message","网页资料暂不可用"))).append("</p><table>");taskField(b,"版本",task.optString("name"));taskField(b,"任务大小",MainActivity.size(task.optDouble("size",0)));taskField(b,"字幕","网页资料尚未获取");taskField(b,"音轨","网页资料尚未获取");b.append("</table>");}
    else {
      b.append("<p class='meta'>来源：").append(escape(item.optString("source_site"))).append(" · #").append(escape(item.optString("source_id"))).append(" · 已核对任务来源</p>");
      long fetched=resource.optLong("fetched_at");if(fetched>0)b.append("<p class='meta'>资料读取于 ").append(escape(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.CHINA).format(new java.util.Date(fetched*1000)))).append(resource.optBoolean("cached")?" · 已缓存":"").append("</p>");
      String notice=item.optString("source_notice");if(!notice.isEmpty())b.append("<p class='warning'>").append(escape(notice)).append("</p>");
      b.append("<table>");taskField(b,"版本",item.optString("title",task.optString("name")));
      taskField(b,"副标题",item.optString("subtitle","站点未提供"));
      double bytes=item.optDouble("size",0);taskField(b,"资源大小",bytes>0?MainActivity.size(bytes):MainActivity.size(task.optDouble("size",0))+"（任务大小）");
      taskField(b,"字幕",item.optString("subtitles","站点未提供"));taskField(b,"音轨",item.optString("audio_tracks","站点未提供"));
      JSONArray metadata=item.optJSONArray("metadata");if(metadata!=null)for(int i=0;i<metadata.length();i++){JSONObject m=metadata.optJSONObject(i);if(m!=null)taskField(b,m.optString("name"),m.optString("value"));}
      b.append("</table>");
      String url=item.optString("url");if(!url.isEmpty())b.append("<p><a href='").append(escape(url)).append("'>查看对应网页</a></p>");
      java.util.LinkedHashSet<String> images=new java.util.LinkedHashSet<>();String poster=item.optString("poster");if(!poster.isEmpty())images.add(poster);
      JSONArray pics=item.optJSONArray("images");if(pics!=null)for(int i=0;i<pics.length();i++)if(!pics.optString(i).isEmpty())images.add(pics.optString(i));
      for(String image:images)b.append("<p><img src='").append(escape(image)).append("' alt='资源图片'></p>");
      appendErrors(b,item.optJSONArray("section_errors"));
      b.append("<h2>网页介绍</h2><div class='rich'>");String prose=item.optString("description_html");
      b.append(prose.isEmpty()?"<pre>"+escape(item.optString("description","站点未提供"))+"</pre>":prose).append("</div>");
      String media=item.optString("media_info");if(!media.isEmpty())b.append("<h2>完整媒体信息</h2><pre>").append(escape(media)).append("</pre>");
    }
    b.append("<h2>下载任务</h2><table>");taskField(b,"下载器",DownloadScope250.name(task.optString("downloader_id","1")));
    taskField(b,"完成时间",MainActivity.downloadCompletionTime(task));taskField(b,"下载器内目录",task.optString("save_path"));
    String host=task.optString("host_save_path");taskField(b,"NAS 实际目录",host.isEmpty()||host.equals("null")?"暂无已验证的目录映射":host);
    taskField(b,"原始状态",task.optString("state"));b.append("</table><h2>连接与磁盘诊断</h2><pre>").append(escape(diagnosis)).append("</pre>");
    String compact="<style>body.task-document{padding:8px 2px;font-size:13px;line-height:1.5}"
      +".task-document h1{font-size:15px;line-height:1.4;margin:6px 0 8px}.task-document h2{font-size:14px;margin:18px 0 7px}"
      +".task-document p{margin:7px 0}.task-document .meta{font-size:11px}.task-document .warning{font-size:12px;padding:9px}"
      +".task-document table{display:table;table-layout:fixed;width:100%;overflow:visible}.task-document th,.task-document td{min-width:0;padding:7px 6px;text-align:left;vertical-align:top;font-size:13px}"
      +".task-document th{width:64px;font-weight:500;color:#607787}.task-document td{word-break:break-word;overflow-wrap:anywhere}"
      +".task-document pre{font-size:12px;padding:9px}.task-document .rich *{font-size:inherit!important;line-height:1.5!important}"
      +".task-document .rich img{max-width:100%!important;height:auto!important}.task-document table{border:0}.task-document td,.task-document th{border-width:0 0 1px}"
      +"</style>";
    return wrap(b.toString()).replace("</head>",compact+"</head>").replace("<body>","<body class='task-document'>");
  }
  private static void taskField(StringBuilder b,String name,String value){b.append("<tr><th>").append(escape(name)).append("</th><td style='white-space:pre-wrap'>").append(escape(value.isEmpty()?"站点未提供":value)).append("</td></tr>");}

  static void appendErrors(StringBuilder b, JSONArray errors) {
    if (errors == null) return;
    for (int i = 0; i < errors.length(); i++) {
      JSONObject e = errors.optJSONObject(i);
      if (e != null) b.append("<p class='warning'>").append(escape(e.optString("section")))
          .append("：").append(escape(e.optString("message"))).append("。可使用上方刷新重试。</p>");
    }
  }
}
