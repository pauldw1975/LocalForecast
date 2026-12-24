package com.paul.localforecast;

import org.json.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

// Run with the org.json Java library against captured live WRAL response files.
public final class ForecastDataTest {
    private static JSONObject read(String path) throws Exception {
        return new JSONObject(new String(Files.readAllBytes(Paths.get(path)),StandardCharsets.UTF_8));
    }
    private static void check(boolean passed,String description){
        if(!passed)throw new AssertionError(description);
        System.out.println("PASS: "+description);
    }
    public static void main(String[] args) throws Exception {
        List<WeatherClient.Place> results=WeatherClient.parseSearch(read(args[0]));
        check(!results.isEmpty(),"Dunn search returned a city");
        check("Dunn, NC".equals(results.get(0).label()),"Dunn resolved to North Carolina");
        check(Math.abs(results.get(0).lat-WeatherClient.DEFAULT.lat)<0.01,"Default point matches WRAL");
        List<WeatherClient.Place> zip=WeatherClient.parseZip(read(args[1]),"28334");
        check(!zip.isEmpty()&&zip.get(0).label().equals("Dunn, NC"),"ZIP code resolves to Dunn");
        JSONObject day=read(args[2]).getJSONObject("data");
        JSONObject hour=read(args[3]).getJSONObject("data");
        JSONArray days=WeatherClient.array(day,"periods"),hours=WeatherClient.array(hour,"periods");
        check(days.length()==7,"Seven live daily entries");
        check(hours.length()>=24,"Live hourly entries available ("+hours.length()+")");
        check("America/New_York".equals(hour.optString("timezone")),"Dunn timezone is Eastern");
        ZoneId zone=ZoneId.of(hour.getString("timezone"));
        String previous="";
        for(int i=0;i<days.length();i++) {
            JSONObject d=days.getJSONObject(i);
            String date=d.getString("date");
            if(!previous.isEmpty())check(date.compareTo(previous)>0,"Daily entry date ordered: "+date);
            previous=date;
            check(!WeatherClient.number(d,"high","°").equals("—"),"Day has a temperature");
            check(!WeatherClient.str(WeatherClient.object(d,"day"),"condition").isEmpty(),"Day condition field exists");
        }
        Set<LocalDate> grouped=new LinkedHashSet<>();
        Instant instant=null;
        for(int i=0;i<hours.length();i++){
            JSONObject h=hours.getJSONObject(i);
            Instant t=Instant.parse(WeatherClient.str(h,"time"));
            if(instant!=null&&t.compareTo(instant)<=0)throw new AssertionError("Hours not ordered");
            instant=t;grouped.add(t.atZone(zone).toLocalDate());
        }
        check(grouped.size()>=2,"Hourly forecast groups into local dates");
        check("—".equals(WeatherClient.number(new JSONObject().put("value",JSONObject.NULL),"value","°")),"Missing temperatures are not reported as zero");
        check("0%".equals(WeatherClient.number(new JSONObject().put("value",0),"value","%")),"Actual zero precipitation preserved");
        System.out.println("All tests passed.");
    }
}
