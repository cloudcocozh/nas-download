package com.nastool.mobile;

import org.json.JSONArray;
import org.json.JSONObject;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Stable ordering of the complete returned set, with unknown values last in both directions. */
final class TorrentOrder {
    static String label(String key) {
        if("promotion".equals(key))return "优惠优先";
        return "size".equals(key) ? "体积" : "created".equals(key) ? "发布时间" : "completed".equals(key) ? "完成数" : "做种数";
    }
    static JSONArray sort(JSONArray input, String key, boolean ascending) {
        List<Object> rows = new ArrayList<>();
        for (int i=0; i<input.length(); i++) rows.add(input.opt(i));
        Collections.sort(rows, (a,b) -> {
            if("promotion".equals(key)){
                Double x=a instanceof JSONObject?Promotion.of((JSONObject)a).rank:null,y=b instanceof JSONObject?Promotion.of((JSONObject)b).rank:null;
                if(x==null)return y==null?0:1;if(y==null)return -1;
                int rank=Double.compare(x,y);if(rank!=0)return rank;
                Double xs=value(a,"seeders"),ys=value(b,"seeders");
                if(xs==null)return ys==null?0:1;if(ys==null)return -1;return Double.compare(ys,xs);
            }
            Double x=value(a,key), y=value(b,key);
            if (x==null) return y==null ? 0 : 1;
            if (y==null) return -1;
            return ascending ? Double.compare(x,y) : Double.compare(y,x);
        });
        JSONArray out = new JSONArray();
        for (Object row: rows) out.put(row);
        return out;
    }
    static Double value(Object row, String key) {
        if (!(row instanceof JSONObject)) return null;
        JSONObject item=(JSONObject)row;
        String[] keys="size".equals(key) ? new String[]{"size","size_bytes","filesize","file_size"}
            : "created".equals(key) ? new String[]{"pubdate","pub_date","created_at","createdDate","created","publish_time","upload_time","date"}
            : "completed".equals(key) ? new String[]{"completed","snatched","downloads","download_count","times_completed"}
            : new String[]{"seeders","seeder","seed","seeders_count"};
        for (String field:keys) {
            Object raw=item.opt(field);
            if (raw==null || raw==JSONObject.NULL) continue;
            String text=raw.toString().trim().replace(",", "");
            try {
                double n=Double.parseDouble(text);
                if (Double.isNaN(n) || Double.isInfinite(n) || n<0) continue;
                return "created".equals(key) && n<100000000000d ? n*1000d : n;
            } catch (NumberFormatException ignored) {}
            if ("size".equals(key)) {
                Matcher m=Pattern.compile("(?i)^([0-9]+(?:\\.[0-9]+)?)\\s*([KMGTPE]?)(?:I?B)?$").matcher(text);
                if (m.matches()) {
                    int power=" KMGTPE".indexOf(m.group(2).toUpperCase(Locale.ROOT));
                    if (m.group(2).isEmpty()) power=0;
                    return Double.parseDouble(m.group(1))*Math.pow(1024,power);
                }
            } else if ("created".equals(key)) {
                for (String pattern:new String[]{"yyyy-MM-dd'T'HH:mm:ss.SSSXXX","yyyy-MM-dd'T'HH:mm:ssXXX","yyyy-MM-dd HH:mm:ss","yyyy-MM-dd"}) {
                    SimpleDateFormat format=new SimpleDateFormat(pattern,Locale.ROOT);
                    format.setLenient(false); format.setTimeZone(TimeZone.getTimeZone("UTC"));
                    ParsePosition pos=new ParsePosition(0); Date date=format.parse(text,pos);
                    if (date!=null && pos.getIndex()==text.length()) return (double)date.getTime();
                }
            }
        }
        return null;
    }
}
