package com.paul.localforecast;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.json.JSONObject;

/** Format WRAL's actual astronomical event timestamps, not its historical almanac date. */
final class Astronomy {
    private static final DateTimeFormatter EVENT=DateTimeFormatter.ofPattern("MMM d, h:mm a",Locale.US);
    static ZoneId zone(JSONObject almanac,ZoneId fallback){
        try{return ZoneId.of(WeatherClient.str(almanac,"timezone"));}
        catch(Exception ignored){return fallback;}
    }
    static ZonedDateTime at(JSONObject object,String key,ZoneId zone){
        try{return Instant.parse(WeatherClient.str(object,key)).atZone(zone);}
        catch(Exception ignored){return null;}
    }
    static String event(JSONObject object,String key,ZoneId zone){
        ZonedDateTime at=at(object,key,zone);
        return at==null?"—":EVENT.format(at);
    }
    static String phase(JSONObject moon){
        String raw=WeatherClient.str(moon,"phase").trim();
        if(raw.isEmpty())return "—";
        StringBuilder s=new StringBuilder();
        for(String word:raw.toLowerCase(Locale.US).split("[_\\s-]+")){
            if(word.isEmpty())continue;
            if(s.length()>0)s.append(' ');
            s.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return s.length()==0?"—":s.toString();
    }
    static String illumination(JSONObject moon){
        double n=moon==null?Double.NaN:moon.optDouble("illumination_pct",Double.NaN);
        return Double.isFinite(n)&&n>=0&&n<=100?Math.round(n)+"%":"—";
    }
    static String daylight(JSONObject sun,ZoneId zone){
        ZonedDateTime rise=at(sun,"sunrise",zone),set=at(sun,"sunset",zone);
        if(rise==null||set==null||!rise.toLocalDate().equals(set.toLocalDate())||!set.isAfter(rise))return "—";
        long minutes=Duration.between(rise,set).toMinutes();
        return minutes/60+" h "+minutes%60+" min";
    }
}
