package com.paul.localforecast;

import java.net.URI;
import java.util.Locale;

public final class RadarUrlTest {
    private static void check(boolean passed,String description){
        if(!passed)throw new AssertionError(description);
        System.out.println("PASS: "+description);
    }
    public static void main(String[] args) {
        String dunn=RadarUrl.forPlace(WeatherClient.DEFAULT);
        check(dunn.equals("https://icontrol.wral.com/latest/index.html?openMenuOnLoad=true&lat=35.311635&lng=-78.612962"),"Dunn URL matches WRAL Map Center's radar source");
        WeatherClient.Place wilmington=new WeatherClient.Place("Wilmington","NC",34.21,-77.89);
        String second=RadarUrl.forPlace(wilmington);
        check(second.contains("lat=34.210000&lng=-77.890000"),"A different favorite centers its own map");
        check(!dunn.equals(second),"Favorite switching changes radar URL");
        Locale previous=Locale.getDefault();
        try{Locale.setDefault(Locale.FRANCE);check(second.equals(RadarUrl.forPlace(wilmington)),"Decimal coordinates remain locale independent");}
        finally {Locale.setDefault(previous);}
        check(RadarUrl.isRadarPage(dunn)&&RadarUrl.isRadarPage(second),"Allow actual radar navigation");
        check(!RadarUrl.isRadarPage("http://icontrol.wral.com/latest/index.html"),"Reject cleartext navigation");
        check(!RadarUrl.isRadarPage("https://icontrol.wral.com.example.com/latest/index.html"),"Reject lookalike host");
        check(!RadarUrl.isRadarPage("https://icontrol.wral.com@evil.example/"),"Reject userinfo attack");
        check(!RadarUrl.isRadarPage("file:///etc/passwd"),"Reject local file URL");
        check(!RadarUrl.isRadarPage("https://icontrol.wral.com:8080/"),"Reject unexpected port");
        try{
            RadarUrl.forPlace(new WeatherClient.Place("Invalid","NC",91,0));
            throw new AssertionError("Invalid coordinate accepted");
        }catch(IllegalArgumentException expected){System.out.println("PASS: Invalid coordinate rejected");}
        System.out.println("All radar URL tests passed.");
    }
}
