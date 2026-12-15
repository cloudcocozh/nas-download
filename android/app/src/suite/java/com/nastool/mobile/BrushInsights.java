package com.nastool.mobile;

import org.json.JSONObject;
import java.util.Locale;

/** Missing measurements remain unknown; zero is a measured value. */
final class BrushInsights {
    private BrushInsights() {}
    static String metric(JSONObject site, String key, boolean bytes, boolean rate) {
        Object value=site.opt(key);
        if(!(value instanceof Number) || ((Number)value).doubleValue()<0 || !Double.isFinite(((Number)value).doubleValue()))return "未知";
        double number=((Number)value).doubleValue();
        if(!bytes)return String.valueOf(((Number)value).longValue());
        String[] units={"B","KiB","MiB","GiB","TiB"};int unit=0;
        while(number>=1024 && unit<units.length-1){number/=1024;unit++;}
        return String.format(Locale.ROOT,unit==0?"%.0f %s":"%.1f %s",number,units[unit])+(rate?"/s":"");
    }
    static String reason(JSONObject site,String key) {
        return site.isNull(key)||site.optString(key).trim().isEmpty()?"未知（服务端未提供）":site.optString(key);
    }
    static String freshness(JSONObject site) {
        Object checked=site.opt("checked_at");String time="未知";
        if(checked instanceof Number&&((Number)checked).doubleValue()>0&&Double.isFinite(((Number)checked).doubleValue())){
            long seconds=((Number)checked).longValue();
            if(seconds<Long.MAX_VALUE/1000)time=new java.text.SimpleDateFormat("MM-dd HH:mm:ss",Locale.CHINA).format(new java.util.Date(seconds*1000));
        }
        String state=site.isNull("stale")?"时效未知":site.optBoolean("stale")?"已过期":"未标记过期";
        String source=site.isNull("cached")?"来源未知":site.optBoolean("cached")?"缓存":"本次读取";
        String age=metric(site,"age_seconds",false,false);
        return "观察统计检查  "+time+" · "+state+"\n下载快照  "+source+" · 缓存年龄 "+age+("未知".equals(age)?"":" 秒");
    }
    static String compact(JSONObject site) {
        return (site.has("upload_coverage")?"今日观察上传  ":"今日上传（站点统计）  ")+metric(site,"today_uploaded_bytes",true,false)
                +(site.has("upload_coverage")?"\n近 7 日观察上传  "+metric(site,"seven_day_uploaded_bytes",true,false)+" · "+coverage(site):"")
                +"\n上传  "+metric(site,"upload_speed",true,true)+"    已下载  "+metric(site,"storage_bytes",true,false)
                +"\n观察中  "+metric(site,"testing_count",false,false)+"    已完成观察  "+metric(site,"retained_count",false,false)
                +"\n\n新增："+reason(site,"admission_reason")+"\n淘汰："+reason(site,"deletion_reason");
    }
    static String summary(JSONObject site) {
        return (site.has("upload_coverage")?"今日观察上传  ":"今日上传（站点快照）  ")+metric(site,"today_uploaded_bytes",true,false)
                +"\n上传速度（快照）  "+metric(site,"upload_speed",true,true)
                +"\n已下载逻辑大小  "+metric(site,"storage_bytes",true,false)
                +"\n观察中  "+metric(site,"testing_count",false,false)+" 个    已完成观察  "+metric(site,"retained_count",false,false)+" 个"
                +"\n\n"+freshness(site)
                +"\n今日上传口径  "+reason(site,"today_upload_source")
                +"\n大小口径  "+reason(site,"storage_source")
                +"\n已完成观察说明  "+reason(site,"retained_definition")
                +"\n\n新增说明  "+reason(site,"admission_reason")
                +"\n删除说明  "+reason(site,"deletion_reason")
                +observations(site);
    }
    static String state(JSONObject site){
        String status=site.optString("status");String label="error".equals(status)?"读取失败 · 部分数据未知":"partial".equals(status)?"部分数据未知":"ok".equals(status)?"已读取站点统计":"状态未知";
        return label+(site.optBoolean("stale",true)?" · 历史快照，待更新":"");
    }
    static String coverage(JSONObject site){JSONObject c=site.optJSONObject("upload_coverage");if(c==null)return "无观察记录";String status=c.optString("status");return ("observed".equals(status)?"已记录观察时段":"partial".equals(status)?"仅部分时段":"样本不足")+(c.optBoolean("stale",false)?" · 历史记录，待采样":"");}
    static String observations(JSONObject site){
        if(!site.has("upload_coverage"))return "";
        JSONObject c=site.optJSONObject("upload_coverage");StringBuilder out=new StringBuilder("\n\n近 7 日观察上传  ").append(metric(site,"seven_day_uploaded_bytes",true,false)).append("\n覆盖情况  ").append(coverage(site)).append("\n仅统计已采集的计数器增量，安装前及缺失时段不补算。");
        if(c!=null)out.append("\n缺失间隔  ").append(metric(c,"missing_intervals",false,false)).append("    计数器重置  ").append(metric(c,"counter_resets",false,false));
        org.json.JSONArray rows=site.optJSONArray("contributions");out.append("\n\n任务上传贡献（观察时段）");int shown=0;
        if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row==null||!row.optString("hash").matches("(?i)([a-f0-9]{40}|[a-f0-9]{64})"))continue;shown++;out.append("\n").append(row.optString("name","未命名任务")).append("  ").append(metric(row,"uploaded_bytes",true,false)).append("\n").append(row.optString("hash"));}
        if(shown==0)out.append("\n暂无足够样本");return out.toString();
    }
}
