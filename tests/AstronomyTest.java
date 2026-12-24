package com.paul.localforecast;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import org.json.*;

public final class AstronomyTest {
    private static void check(boolean ok,String desc){
        if(!ok)throw new AssertionError(desc);
        System.out.println("PASS: "+desc);
    }
    private static JSONObject read(String filename)throws Exception {
        return new JSONObject(new String(Files.readAllBytes(Paths.get(filename)),StandardCharsets.UTF_8)).getJSONObject("data");
    }
    public static void main(String[] args)throws Exception {
        ZoneId east=ZoneId.of("America/New_York"),west=ZoneId.of("America/Los_Angeles");
        JSONObject data=new JSONObject().put("timezone",east.getId()).put("date","2025-12-22");
        JSONObject sun=new JSONObject().put("sunrise","2026-12-22T12:21:09.804Z").put("sunset","2026-12-22T22:07:24.528Z");
        JSONObject moon=new JSONObject().put("moonrise","2026-12-23T00:36:47.897Z").put("moonset","2026-12-23T12:08:34.958Z").put("phase","waxing_gibbous").put("illumination_pct",99);
        data.put("sun",sun).put("moon",moon);
        check(Astronomy.zone(data,west).equals(east),"Almanac location timezone overrides device fallback");
        check(Astronomy.event(sun,"sunrise",east).equals("Dec 22, 7:21 AM"),"Sunrise actual timestamp, not historical almanac date");
        check(Astronomy.event(sun,"sunset",east).equals("Dec 22, 5:07 PM"),"Sunset converts to EST");
        check(Astronomy.event(sun,"sunrise",west).equals("Dec 22, 4:21 AM"),"Alternate location time zone");
        check(Astronomy.event(moon,"moonrise",east).equals("Dec 22, 7:36 PM"),"Moonrise UTC converted across date boundary");
        check(Astronomy.event(moon,"moonset",east).equals("Dec 23, 7:08 AM"),"Moonset date shown separately");
        check(Astronomy.daylight(sun,east).equals("9 h 46 min"),"Daylight duration calculated from event times");
        check(Astronomy.phase(moon).equals("Waxing Gibbous")&&Astronomy.illumination(moon).equals("99%"),"Moon phase and illumination");
        check(Astronomy.event(moon,"missing",east).equals("—")&&Astronomy.event(new JSONObject().put("x","bad"),"x",east).equals("—"),"Missing and invalid timestamps");
        check(Astronomy.phase(new JSONObject().put("phase",JSONObject.NULL)).equals("—"),"Missing moon phase");
        check(Astronomy.illumination(new JSONObject().put("illumination_pct",0)).equals("0%")&&Astronomy.illumination(new JSONObject().put("illumination_pct",JSONObject.NULL)).equals("—"),"Zero illumination distinct from missing");
        check(Astronomy.illumination(new JSONObject().put("illumination_pct",120)).equals("—"),"Out-of-range illumination not shown");
        check(Astronomy.daylight(new JSONObject(),east).equals("—"),"Missing daylight times");
        if(args.length==4){
            JSONObject obs=read(args[0]).getJSONObject("observation");
            JSONObject hourly=read(args[1]).getJSONArray("periods").getJSONObject(0);
            JSONObject day=read(args[2]).getJSONArray("periods").getJSONObject(0);
            JSONObject almanac=read(args[3]);
            check(obs.has("feels_like")&&obs.has("humidity_pct")&&obs.getJSONObject("wind").has("gust"),"WRAL current fields");
            check(hourly.has("feels_like")&&hourly.has("humidity_pct")&&hourly.getJSONObject("wind").has("gust"),"WRAL hourly fields");
            for(String part:new String[]{"day","night"}){
                JSONObject period=day.getJSONObject(part);
                check(period.has("humidity_pct")&&period.getJSONObject("wind").has("gust"),"WRAL "+part+" humidity and gust");
            }
            check(!WeatherClient.number(hourly,"feels_like","°").equals("—"),"Hourly feels-like formats correctly");
            check(!WeatherClient.number(hourly,"humidity_pct","%").equals("—"),"Hourly humidity formats correctly");
            check(!WeatherClient.number(hourly.getJSONObject("wind"),"gust"," mph").equals("—"),"Hourly gust formats correctly");
            check(WeatherClient.number(new JSONObject().put("gust",JSONObject.NULL),"gust"," mph").equals("—"),"Missing gust is not zero");
            check(WeatherClient.number(new JSONObject().put("gust",0),"gust"," mph").equals("0 mph"),"Actual calm gust is zero");
            ZoneId local=Astronomy.zone(almanac,east);
            for(String field:new String[]{"sunrise","sunset","solar_noon","civil_dawn","civil_dusk"})
                check(!Astronomy.event(almanac.getJSONObject("sun"),field,local).equals("—"),"WRAL sun "+field);
            for(String field:new String[]{"moonrise","moonset"})
                check(!Astronomy.event(almanac.getJSONObject("moon"),field,local).equals("—"),"WRAL moon "+field);
            check(!Astronomy.phase(almanac.getJSONObject("moon")).equals("—")&&!Astronomy.illumination(almanac.getJSONObject("moon")).equals("—"),"WRAL moon phase and illumination");
        }
    }
}
