package com.paul.localforecast;

import org.json.*;
import java.util.*;

/** Ordered, persistent city list. Independent of Android views and network access. */
final class FavoriteLocations {
    private final ArrayList<WeatherClient.Place> places=new ArrayList<>();

    static boolean sameCity(WeatherClient.Place a,WeatherClient.Place b){
        return a.name.trim().equalsIgnoreCase(b.name.trim())
            && a.state.trim().equalsIgnoreCase(b.state.trim());
    }
    // A missing preference indicates a fresh install or upgrade from v1.0.
    // An existing empty array means the owner deliberately removed every favorite.
    static FavoriteLocations restore(String saved, WeatherClient.Place current) {
        FavoriteLocations result=new FavoriteLocations();
        if(saved!=null){
            try{
                JSONArray values=new JSONArray(saved);
                for(int i=0;i<values.length();i++){
                    JSONObject item=values.optJSONObject(i);
                    if(item==null)continue;
                    try{
                        WeatherClient.Place p=WeatherClient.Place.from(item);
                        if(!p.name.trim().isEmpty()&&Double.isFinite(p.lat)&&Double.isFinite(p.lon)
                           && Math.abs(p.lat)<=90&&Math.abs(p.lon)<=180)result.add(p);
                    }catch(Exception ignored){}
                }
                return result;
            }catch(JSONException ignored){}
        }
        if(current!=null&&sameCity(WeatherClient.DEFAULT,current))result.add(current);
        else {result.add(WeatherClient.DEFAULT);result.add(current);}
        return result;
    }
    int size(){return places.size();}
    List<WeatherClient.Place> snapshot(){return new ArrayList<>(places);}
    boolean contains(WeatherClient.Place p){
        for(WeatherClient.Place a:places)if(sameCity(a,p))return true;
        return false;
    }
    boolean add(WeatherClient.Place p){
        if(p==null||contains(p))return false;
        places.add(p);return true;
    }
    boolean remove(WeatherClient.Place p){
        for(int i=0;i<places.size();i++){
            if(sameCity(places.get(i),p)){places.remove(i);return true;}
        }
        return false;
    }
    String encode() throws JSONException{
        JSONArray json=new JSONArray();
        for(WeatherClient.Place p:places)json.put(p.json());
        return json.toString();
    }
}
