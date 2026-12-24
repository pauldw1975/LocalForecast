package com.paul.localforecast;

import org.json.*;
import java.util.*;

public final class FavoriteLocationsTest {
    private static void check(boolean passed,String description){
        if(!passed)throw new AssertionError(description);
        System.out.println("PASS: "+description);
    }
    public static void main(String[] args) throws Exception{
        WeatherClient.Place dunn=WeatherClient.DEFAULT;
        WeatherClient.Place raleigh=new WeatherClient.Place("Raleigh","NC",35.78,-78.64);
        WeatherClient.Place wilmington=new WeatherClient.Place("Wilmington","NC",34.21,-77.89);
        WeatherClient.Place otherWilmington=new WeatherClient.Place("Wilmington","DE",39.74,-75.55);
        WeatherClient.Place alternateDunn=new WeatherClient.Place("Dunn","NC",35.33,-78.62);
        FavoriteLocations fresh=FavoriteLocations.restore(null,dunn);
        check(fresh.size()==1&&fresh.contains(dunn),"Fresh app begins with Dunn");
        FavoriteLocations upgraded=FavoriteLocations.restore(null,raleigh);
        check(upgraded.size()==2&&upgraded.contains(dunn)&&upgraded.contains(raleigh),"Upgrade retains previously selected city and Dunn");
        FavoriteLocations dunnUpgrade=FavoriteLocations.restore(null,alternateDunn);
        check(dunnUpgrade.size()==1&&dunnUpgrade.snapshot().get(0).key().equals(alternateDunn.key()),"Upgrade preserves exact saved city coordinates");
        check(upgraded.add(wilmington),"Add favorite");
        check(!upgraded.add(new WeatherClient.Place("wilmington","nc",34.3,-77.8)),"Duplicate city/state rejected even if coordinates differ");
        check(upgraded.add(otherWilmington),"Same city name in another state is distinct");
        List<WeatherClient.Place> before=upgraded.snapshot();
        FavoriteLocations reopened=FavoriteLocations.restore(upgraded.encode(),dunn);
        check(reopened.size()==4&&reopened.contains(wilmington)&&reopened.contains(otherWilmington),"Reopening restores all favorites");
        for(int i=0;i<before.size();i++)check(before.get(i).key().equals(reopened.snapshot().get(i).key()),"Saved order and exact coordinates preserved");
        check(reopened.remove(wilmington)&&!reopened.contains(wilmington)&&reopened.contains(otherWilmington),"Removing a favorite affects only that city/state");
        check(!FavoriteLocations.restore(reopened.encode(),wilmington).contains(wilmington),"Removed city stays removed after restart");
        for(WeatherClient.Place p:reopened.snapshot())reopened.remove(p);
        check(FavoriteLocations.restore(reopened.encode(),raleigh).size()==0,"Intentionally empty favorites list stays empty");
        check(FavoriteLocations.restore("not-json",raleigh).contains(raleigh),"Invalid favorites preference safely recovers");
        System.out.println("All favorite location tests passed.");
    }
}
