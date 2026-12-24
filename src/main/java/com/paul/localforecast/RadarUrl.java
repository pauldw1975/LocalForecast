package com.paul.localforecast;

import java.net.URI;
import java.util.Locale;

/** URL of the live interactive radar embedded by WRAL's Map Center. */
final class RadarUrl {
    static final String HOST="icontrol.wral.com";
    static final String BASE="https://"+HOST+"/latest/index.html";
    static String forPlace(WeatherClient.Place place){
        if(place==null||!Double.isFinite(place.lat)||!Double.isFinite(place.lon)
                ||Math.abs(place.lat)>90||Math.abs(place.lon)>180)
            throw new IllegalArgumentException("Invalid radar location");
        return String.format(Locale.US,"%s?openMenuOnLoad=true&lat=%.6f&lng=%.6f",BASE,place.lat,place.lon);
    }
    static boolean isRadarPage(String url){
        try{
            URI uri=URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme())&&HOST.equalsIgnoreCase(uri.getHost())
                &&uri.getUserInfo()==null&&(uri.getPort()==-1||uri.getPort()==443);
        }catch(Exception e){return false;}
    }
}
