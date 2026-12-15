package com.nastool.mobile;

import org.json.JSONObject;
import java.util.Locale;
import java.util.regex.*;

/** Display offer and its ordering come from the same normalization; no accounting changes. */
final class Promotion {
    final Double rank;
    final String label;
    private Promotion(Double rank,String label){this.rank=rank;this.label=label;}
    static Promotion of(JSONObject item){
        JSONObject status=item.optJSONObject("status");
        boolean twice=false;Double upload=factor(item,true);if(upload!=null&&upload>=2)twice=true;
        if(item.optBoolean("free",false))return offer(0,twice);
        String code=item.optString("discount",status==null?"":status.optString("discount","")).trim().toUpperCase(Locale.ROOT);
        if(code.startsWith("_2X")||code.startsWith("2X"))twice=true;
        if(code.contains("FREE"))return offer(0,twice);
        // Preserve the existing MTeam display convention used by its resource page.
        if(code.endsWith("PERCENT_70"))return offer(.3,twice);
        if(code.endsWith("PERCENT_50"))return offer(.5,twice);
        Matcher codePercent=Pattern.compile("(?:_2X_)?PERCENT_([0-9]{1,3})").matcher(code);
        if(codePercent.matches()){double fraction=Double.parseDouble(codePercent.group(1))/100;if(fraction<=1)return offer(fraction,twice);}
        if(code.equals("NORMAL")||code.equals("_2X"))return offer(1,twice);
        for(String key:new String[]{"promotion","free_name","promotion_name","discount","free"}){
            String value=item.optString(key,"").trim().toUpperCase(Locale.ROOT);
            boolean boost=twice||value.contains("2X")||value.contains("2×")||value.contains("双倍");
            if(value.contains("FREE")||value.contains("免费"))return offer(0,boost);
            if(value.contains("半价"))return offer(.5,boost);
            Matcher match=Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*[%％]").matcher(value);
            if(match.find()){double fraction=Double.parseDouble(match.group(1))/100;if(fraction>=0&&fraction<=1)return offer(fraction,boost);}
            if(value.equals("普通")||value.equals("NORMAL"))return offer(1,boost);
            if(value.equals("2X")||value.equals("2× 上传")||value.equals("双倍上传"))return offer(1,true);
        }
        Double down=factor(item,false);
        if(down!=null){
            String site=item.optString("site",item.optString("site_name","")).toLowerCase(Locale.ROOT);
            if(Math.abs(down-.7)<.0001&&(site.contains("mteam")||site.contains("m-team")||site.contains("馒头")))down=.3;
            return offer(down,twice);
        }
        return new Promotion(null,"优惠未标注");
    }
    private static Promotion offer(double value,boolean twice){
        String label=value==0?"FREE":value==1?"普通":String.format(Locale.ROOT,"%s%%",java.math.BigDecimal.valueOf(value*100).stripTrailingZeros().toPlainString());
        if(twice)label=value==1?"2× 上传":"2× "+label;
        return new Promotion(value,label);
    }
    private static Double factor(JSONObject item,boolean upload){
        for(String key:upload?new String[]{"uploadvalue","uploadvolumefactor","upload_volume_factor","upload_factor"}:new String[]{"downloadvalue","downloadvolumefactor","download_volume_factor","download_factor"}){
            try{double value=Double.parseDouble(item.optString(key, ""));if(Double.isFinite(value)&&value>=0&&(upload||value<=1))return value;}catch(Exception ignored){}
        }return null;
    }
}
