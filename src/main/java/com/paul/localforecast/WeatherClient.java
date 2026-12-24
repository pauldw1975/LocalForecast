package com.paul.localforecast;

import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** WRAL public web data. No login, API key, advertising or other data source. */
final class WeatherClient {
    static final String BASE = "https://api.wral.com/";
    static final class Place {
        final String name, state;
        final double lat, lon;
        Place(String name, String state, double lat, double lon) {
            this.name=name; this.state=state; this.lat=lat; this.lon=lon;
        }
        String label() { return state.isEmpty()?name:name+", "+state; }
        String key() { return name+"|"+state+"|"+lat+"|"+lon; }
        JSONObject json() throws JSONException {
            return new JSONObject().put("name",name).put("state",state).put("lat",lat).put("lon",lon);
        }
        static Place from(JSONObject j) throws JSONException {
            return new Place(j.getString("name"),j.optString("state",""),j.getDouble("lat"),j.getDouble("lon"));
        }
    }
    // City centroid returned by WRAL Geo search for Dunn, NC.
    static final Place DEFAULT = new Place("Dunn","NC",35.311635,-78.612962);
    static JSONObject object(JSONObject j,String key) {
        JSONObject a=j==null?null:j.optJSONObject(key); return a==null?new JSONObject():a;
    }
    static JSONArray array(JSONObject j,String key) {
        JSONArray a=j==null?null:j.optJSONArray(key); return a==null?new JSONArray():a;
    }
    static String str(JSONObject j,String key) {
        if(j==null||j.isNull(key))return "";
        return j.optString(key,"");
    }
    static String number(JSONObject j,String key,String suffix) {
        double n=j==null?Double.NaN:j.optDouble(key,Double.NaN);
        return Double.isFinite(n)?Math.round(n)+suffix:"—";
    }
    static JSONObject get(String path) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(BASE+path).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(15000);
        c.setRequestProperty("Accept","application/json");
        c.setRequestProperty("User-Agent","LocalForecast/1.4 (Android; personal forecast viewer)");
        try {
            int code=c.getResponseCode();
            if(code!=200)throw new IOException("WRAL returned HTTP "+code);
            try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buf=new byte[8192];
                int n;
                while((n=in.read(buf))!=-1) {
                    if(out.size()+n>4*1024*1024)throw new IOException("Response is too large");
                    out.write(buf,0,n);
                }
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        } finally { c.disconnect(); }
    }
    static List<Place> search(String q) throws Exception {
        if(q.matches("[0-9]{5}")) {
            JSONObject result=get("geo/v1/zips/"+q+"/cities");
            return parseZip(result,q);
        }
        JSONObject result=get("geo/v1/search?q="+URLEncoder.encode(q,"UTF-8")+"&limit=12");
        return parseSearch(result);
    }
    static List<Place> parseSearch(JSONObject result) throws JSONException {
        ArrayList<Place> places=new ArrayList<>();
        JSONArray a=array(result,"matches");
        for(int i=0;i<a.length();i++) {
            JSONObject city=a.optJSONObject(i); if(city==null)continue;
            JSONObject center=object(city,"centroid");
            String name=str(city,"cityName"), state=str(city,"state");
            double lat=center.optDouble("lat"),lon=center.optDouble("lon");
            if(!name.isEmpty()&&Double.isFinite(lat)&&Double.isFinite(lon))places.add(new Place(name,state,lat,lon));
        }
        return places;
    }
    static List<Place> parseZip(JSONObject result,String zip) throws JSONException {
        ArrayList<Place> places=new ArrayList<>();
        JSONArray cities=array(result,"cities");
        for(int i=0;i<cities.length();i++) {
            JSONObject city=cities.optJSONObject(i);if(city==null)continue;
            JSONObject center=city.optJSONObject("centroid");
            if(center==null)center=object(result,"centroid");
            double lat=center.optDouble("lat"),lon=center.optDouble("lon");
            String name=str(city,"cityName"),state=str(city,"stateCode");
            if(!name.isEmpty()&&Double.isFinite(lat)&&Double.isFinite(lon))places.add(new Place(name,state,lat,lon));
        }
        if(places.isEmpty()){
            JSONObject center=object(result,"centroid");
            double lat=center.optDouble("lat"),lon=center.optDouble("lon");
            if(Double.isFinite(lat)&&Double.isFinite(lon))places.add(new Place("ZIP "+zip,"",lat,lon));
        }
        return places;
    }
    static JSONObject almanac(Place p) throws Exception {
        JSONObject data=get("wxdata/v2/almanac/point?lat="+p.lat+"&lon="+p.lon).getJSONObject("data");
        if(object(data,"sun").length()==0&&object(data,"moon").length()==0)
            throw new IOException("No sun or moon data.");
        return data;
    }
    static JSONObject forecast(Place p,String type) throws Exception {
        String path=type.equals("current")?"wxdata/v2/conditions/":"wxdata/v2/forecast/"+type+"/";
        JSONObject reply=get(path+"point?lat="+p.lat+"&lon="+p.lon+"&units=imperial");
        JSONObject data=reply.getJSONObject("data");
        if(type.equals("current")){
            if(!data.has("observation")||data.isNull("observation"))throw new IOException("No current observations.");
        } else if(data.getJSONArray("periods").length()==0)throw new IOException("No forecast periods.");
        return data;
    }
}
