package com.cloudcoco.mteam;

import org.json.JSONObject;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/** Converts the three signer responses into the same result for the home and PT screens. */
final class SiteAttendance {
  static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
  private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm",Locale.CHINA).withZone(ZONE);
  final String label, detail;
  final boolean confirmed;

  private SiteAttendance(String label,String detail,boolean confirmed){
    this.label=label;this.detail=detail;this.confirmed=confirmed;
  }
  String badge(){return confirmed?"✓ "+label:label;}

  static SiteAttendance read(String site,JSONObject data){return read(site,data,Instant.now());}
  static SiteAttendance read(String site,JSONObject data,Instant now){
    boolean mt="mteam".equals(site),our="ourbits".equals(site);
    JSONObject r=data==null?null:data.optJSONObject(our?"attendance":"result");
    if(r==null||r.length()==0)return other("暂无记录",mt?"暂无保活检查记录":"暂无签到记录");
    String status=r.optString("status","").toLowerCase(Locale.ROOT);
    Instant at=timestamp(r,our?"at":"attempted_at");
    LocalDate day=our?date(r.optString("date","")):dayOf(at);
    if(day==null)day=our?dayOf(at):date(r.optString("date",""));
    LocalDate today=dayOf(now);
    String time=at!=null&&dayOf(at).equals(day)?STAMP.format(at):day==null?"":day.toString();
    String when=time.isEmpty()?"":"\n"+(mt?"最近检查  ":"最近记录  ")+time;
    if(mt&&("needs_web_login".equals(status)||(!"activity_unknown".equals(status)&&!"failed".equals(status)&&r.optBoolean("web_login_required"))))
      return other("需登录","请登录馒头网页完成保活"+when);
    if(day==null||day.isAfter(today))return other("时间异常","无法核实站点记录日期");
    if(!day.equals(today))return other(mt?"今日未查":"今日无记录",mt?"今天还没有保活检查结果"+when:"今天还没有签到结果"+when);
    if(mt){
      if("failed".equals(status))return other("检查失败","今天的保活检查未成功"+when);
      if(!"api_ok".equals(status))return other("未确认","未能确认最近的网页登录"+when);
      Instant web=timestamp(r,"last_web_activity_at");
      if(web==null||dayOf(web).isAfter(today)||!Boolean.FALSE.equals(r.opt("web_login_required")))
        return other("未确认","接口可用，网页保活尚未确认"+when);
      // The M-Team signer sets needs_web_login after seven days of web inactivity.
      if(!web.plus(Duration.ofDays(7)).isAfter(now))return other("需登录","请登录馒头网页完成保活\n最近网页访问  "+STAMP.format(web));
      return new SiteAttendance("已保活","网页保活正常\n最近网页访问  "+STAMP.format(web)+when,true);
    }
    boolean ok=our?Boolean.TRUE.equals(r.opt("ok")):
      "hdfans".equals(site)&&("success".equals(status)||"already_signed".equals(status));
    if(ok){
      String info="今日已签到";
      if(!our){
        if(r.optInt("points",-1)>0)info+=" · "+r.optInt("points")+" 积分";
        if(r.optInt("streak_days",-1)>0)info+=" · 连续 "+r.optInt("streak_days")+" 天";
      }
      return new SiteAttendance("已签到",info+when,true);
    }
    if("failed".equals(status)||"error".equals(status)||our&&Boolean.FALSE.equals(r.opt("ok")))
      return other("签到失败","今天的签到未成功"+when);
    return other("未确认","未能确认今天的签到结果"+when);
  }
  private static SiteAttendance other(String label,String detail){return new SiteAttendance(label,detail,false);}
  private static LocalDate dayOf(Instant value){return value==null?null:value.atZone(ZONE).toLocalDate();}
  private static LocalDate date(String raw){
    try{return LocalDate.parse(raw);}catch(DateTimeParseException ignored){return null;}
  }
  private static Instant timestamp(JSONObject obj,String key){
    String value=obj.optString(key,"").trim();
    if(value.isEmpty())return null;
    if("at".equals(key)){
      double n=obj.optDouble(key,0);
      if(n>0&&n<1e14)return Instant.ofEpochMilli((long)(n>=1e12?n:n*1000));
    }
    try{return OffsetDateTime.parse(value).toInstant();}catch(DateTimeParseException ignored){}
    try{return LocalDateTime.parse(value).atZone(ZONE).toInstant();}catch(DateTimeParseException ignored){}
    LocalDate day=date(value);
    return day==null?null:day.atStartOfDay(ZONE).toInstant();
  }
}
