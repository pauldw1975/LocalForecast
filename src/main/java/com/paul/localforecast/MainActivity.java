package com.paul.localforecast;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.location.Address;
import android.location.Geocoder;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.text.InputType;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int NAVY=0xFF14273B, INK=0xFF173044, MUTED=0xFF536A7B,
        BG=0xFFF0F4F8, WHITE=0xFFFFFFFF, TEAL=0xFF176C83,
        LINE=0xFFE2EAF0, COOL=0xFF1F5770, RED=0xFF9B402B;
    private final ExecutorService io=Executors.newFixedThreadPool(6);
    private android.content.SharedPreferences prefs;
    private WeatherClient.Place place=WeatherClient.DEFAULT;
    private FavoriteLocations favorites;
    private final List<Future<?>> pendingRequests=new ArrayList<>();
    private JSONObject current,daily,hourly,almanac;
    private Future<?> almanacRequest;
    private boolean almanacLoading=false,almanacCached=false;
    private long almanacFetched=0;
    private long lastFetched=0;
    private boolean fetching=false,cached=false;
    private String status="";
    private int generation=0;
    private boolean hourlyTab=false, mapTab=false, mapExpanded=false, astronomyTab=false;
    private LinearLayout header, mapBody, mapTabbar;
    private RadarPane radarPane;
    private int normalSystemUiVisibility;
    private String selectedDay="";
    private LinearLayout appColumn, currentBox, tabbar, contentBox;
    private TextView cityText, statusText;
    private Button refreshButton, favoriteButton, favoritesButton;
    private ScrollView scroll;
    private static final DateTimeFormatter DAY_DATE=DateTimeFormatter.ofPattern("EEE, MMM d",Locale.US);
    private static final DateTimeFormatter SHORT_DATE=DateTimeFormatter.ofPattern("MMM d",Locale.US);
    private static final DateTimeFormatter HOUR=DateTimeFormatter.ofPattern("h:mm a",Locale.US);
    private static final DateTimeFormatter UPDATED=DateTimeFormatter.ofPattern("MMM d, h:mm a",Locale.US);
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("forecast",MODE_PRIVATE);
        try { String p=prefs.getString("place",""); if(!p.isEmpty())place=WeatherClient.Place.from(new JSONObject(p)); } catch(Exception ignored){}
        favorites=FavoriteLocations.restore(prefs.getString("favorites",null),place);
        persistFavorites();
        if(state!=null){
            hourlyTab=state.getBoolean("hourly");selectedDay=state.getString("day","");
            mapTab=state.getBoolean("map");mapExpanded=mapTab&&state.getBoolean("mapExpanded");
            astronomyTab=!mapTab&&state.getBoolean("astronomy");
        }
        restoreCache();
        buildUi();
        load(false);
    }
    @Override public void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);out.putBoolean("hourly",hourlyTab);out.putString("day",selectedDay);
        out.putBoolean("map",mapTab);out.putBoolean("mapExpanded",mapExpanded);out.putBoolean("astronomy",astronomyTab);
    }
    @Override protected void onResume(){
        super.onResume();
        if(mapTab&&radarPane!=null){radarPane.resumeMap();applyMapExpansion();}
    }
    @Override protected void onPause(){if(radarPane!=null)radarPane.pauseMap();super.onPause();}
    @Override protected void onDestroy(){
        generation++;cancelRequests();io.shutdownNow();
        if(radarPane!=null)radarPane.dispose();
        super.onDestroy();
    }
    @Override public void onBackPressed(){
        if(mapTab&&mapExpanded){mapExpanded=false;applyMapExpansion();return;}
        if(mapTab||astronomyTab){showForecastTab(hourlyTab);return;}
        super.onBackPressed();
    }
    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private GradientDrawable bg(int color,float radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private GradientDrawable gradient(int a,int b,float radius){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});g.setCornerRadius(dp(radius));return g;}
    private void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    private TextView label(String s,float size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setFontFeatureSettings("tnum");v.setIncludeFontPadding(true);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private Button button(String s,int color,int fill){
        Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(14);b.setTextColor(color);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setMinWidth(0);b.setMinHeight(0);b.setMinimumWidth(0);b.setMinimumHeight(0);
        b.setPadding(dp(12),0,dp(12),0);b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x227596AA),bg(fill,12),null));return b;
    }
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private void divider(LinearLayout parent){View v=new View(this);v.setBackgroundColor(LINE);LinearLayout.LayoutParams p=lp(-1,1);p.setMargins(dp(14),0,dp(14),0);parent.addView(v,p);}
    private void clickable(View v,int color,int radius,Runnable action){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x227596AA),bg(color,radius),null));
        v.setOnClickListener(w->action.run());v.setFocusable(true);
    }
    private void buildUi(){
        LinearLayout root=vertical();root.setBackgroundColor(BG);
        setContentView(root);
        normalSystemUiVisibility=getWindow().getDecorView().getSystemUiVisibility();
        header=vertical();header.setBackgroundColor(NAVY);pad(header,18,11,18,15);root.addView(header,lp(-1,-2));
        LinearLayout titleRow=row();LinearLayout titleBox=vertical();
        titleBox.addView(label("Local Forecast",23,WHITE,true));
        titleBox.addView(label("Weather data from WRAL.com",12,0xFFBBD4E3,false));
        titleRow.addView(titleBox,weight());
        refreshButton=button("Refresh",WHITE,0xFF2A475C);
        refreshButton.setContentDescription("Refresh weather forecast");
        refreshButton.setOnClickListener(v->{if(mapTab&&radarPane!=null)radarPane.reloadCentered();else load(true);});titleRow.addView(refreshButton,lp(-2,42));header.addView(titleRow);
        gap(header,12);
        LinearLayout city=vertical();pad(city,12,8,10,8);city.setBackground(bg(0xFF213C50,14));
        LinearLayout cityRow=row();
        LinearLayout cityLabel=vertical();cityLabel.addView(label("CITY / ZIP CODE",10,0xFFBBD4E3,true));
        cityText=label(place.label(),19,WHITE,true);cityLabel.addView(cityText);cityRow.addView(cityLabel,weight());
        favoriteButton=button("☆",0xFFFFD180,0xFF33596B);
        favoriteButton.setTextSize(24);favoriteButton.setPadding(0,0,0,0);
        favoriteButton.setOnClickListener(v->toggleFavorite());
        LinearLayout.LayoutParams starParams=lp(48,48);starParams.setMargins(dp(5),0,0,0);
        cityRow.addView(favoriteButton,starParams);
        cityLabel.setOnClickListener(v->searchDialog(false));cityLabel.setFocusable(true);
        LinearLayout tempActions=row();
        Button change=button("Change city",WHITE,0xFF33596B);change.setOnClickListener(v->searchDialog(false));
        favoritesButton=button("Favorites",WHITE,0xFF33596B);favoritesButton.setOnClickListener(v->showFavoritesDialog());
        if(getResources().getConfiguration().screenWidthDp>=520){
            LinearLayout.LayoutParams changeParams=lp(-2,48);changeParams.setMargins(dp(7),0,0,0);
            LinearLayout.LayoutParams favoritesParams=lp(-2,48);favoritesParams.setMargins(dp(7),0,0,0);
            tempActions.addView(change,changeParams);
            tempActions.addView(favoritesButton,favoritesParams);
            cityRow.addView(tempActions,lp(-2,-2));city.addView(cityRow,lp(-1,-2));
        }else{
            city.addView(cityRow,lp(-1,-2));gap(city,7);
            LinearLayout.LayoutParams changeParams=new LinearLayout.LayoutParams(0,dp(44),1);
            changeParams.setMargins(0,0,dp(7),0);
            tempActions.addView(change,changeParams);
            tempActions.addView(favoritesButton,new LinearLayout.LayoutParams(0,dp(44),1));
            city.addView(tempActions,lp(-1,-2));
        }
        header.addView(city,lp(-1,-2));
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        FrameLayout center=new FrameLayout(this);
        appColumn=vertical();pad(appColumn,14,14,14,24);int width=getResources().getDisplayMetrics().widthPixels;
        FrameLayout.LayoutParams pane=new FrameLayout.LayoutParams(Math.min(width,dp(880)),-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        center.addView(appColumn,pane);scroll.addView(center,new ScrollView.LayoutParams(-1,-2));
        currentBox=vertical();appColumn.addView(currentBox,lp(-1,-2));
        gap(appColumn,10);
        statusText=label("",12,MUTED,false);pad(statusText,3,0,3,0);appColumn.addView(statusText,lp(-1,-2));
        gap(appColumn,14);
        tabbar=row();tabbar.setBackground(bg(0xFFE0E8ED,14));pad(tabbar,4,4,4,4);appColumn.addView(tabbar,lp(-1,-2));
        gap(appColumn,12);
        contentBox=vertical();appColumn.addView(contentBox,lp(-1,-2));
        gap(appColumn,13);
        TextView source=label("Forecast source: WRAL.com  ↗",13,TEAL,true);pad(source,4,10,4,10);
        source.setOnClickListener(v->openWral());source.setFocusable(true);appColumn.addView(source);

        // A sibling of the scroll view, not a child of it: native radar gestures are unobstructed.
        mapBody=vertical();mapBody.setBackgroundColor(BG);
        mapTabbar=row();mapTabbar.setBackground(bg(0xFFE0E8ED,14));pad(mapTabbar,4,4,4,4);
        LinearLayout.LayoutParams mt=lp(-1,-2);mt.setMargins(dp(12),dp(8),dp(12),dp(8));
        mapBody.addView(mapTabbar,mt);
        root.addView(mapBody,new LinearLayout.LayoutParams(-1,0,1));
        mapBody.setVisibility(View.GONE);
        syncScreen();
        render();
    }
    private void openWral(){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.wral.com/weather/")));}catch(Exception e){Toast.makeText(this,"No web browser available.",Toast.LENGTH_SHORT).show();}
    }
    private void restoreCache(){
        try{
            JSONObject saved=new JSONObject(prefs.getString("data",""));
            if(place.key().equals(saved.getString("key"))){
                current=saved.optJSONObject("current");daily=saved.optJSONObject("daily");hourly=saved.optJSONObject("hourly");lastFetched=saved.optLong("fetched");
                cached=true;status="Showing saved forecast until refreshed.";
            }
        }catch(Exception ignored){}
        try{
            JSONObject saved=new JSONObject(prefs.getString("astronomyData",""));
            if(place.key().equals(saved.getString("key"))){
                almanac=saved.optJSONObject("almanac");almanacFetched=saved.optLong("fetched");almanacCached=almanac!=null;
            }
        }catch(Exception ignored){}
    }
    private void saveCache(){
        try{
            JSONObject j=new JSONObject().put("key",place.key()).put("fetched",lastFetched);
            if(current!=null)j.put("current",current);
            if(daily!=null)j.put("daily",daily);
            if(hourly!=null)j.put("hourly",hourly);
            prefs.edit().putString("data",j.toString()).apply();
        }catch(Exception ignored){}
    }
    private void cancelRequests(){
        for(Future<?> f:pendingRequests)f.cancel(true);
        pendingRequests.clear();
        if(almanacRequest!=null){almanacRequest.cancel(true);almanacRequest=null;}
        almanacLoading=false;
    }
    private static final class LoadBatch{
        final int generation;
        final JSONObject[] results=new JSONObject[3];
        int remaining=3;
        LoadBatch(int generation){this.generation=generation;}
    }
    private void load(boolean manual){
        if(fetching)return;
        cancelRequests();
        final LoadBatch batch=new LoadBatch(++generation);
        final WeatherClient.Place p=place;
        fetching=true;almanacLoading=true;status=(daily!=null||hourly!=null)?"Refreshing WRAL forecast…":"Connecting to WRAL…";render();
        final String[] types={"current","daily","hourly"};
        for(int i=0;i<types.length;i++){
            final int index=i;
            pendingRequests.add(io.submit(()->{
                JSONObject result=null;
                try{result=WeatherClient.forecast(p,types[index]);}catch(Exception ignored){}
                final JSONObject output=result;
                if(!Thread.currentThread().isInterrupted())runOnUiThread(()->receive(batch,index,output));
            }));
        }
        // Sun/moon is independent: a failed almanac request must not block the forecast.
        almanacRequest=io.submit(()->{
            JSONObject result=null;
            try{result=WeatherClient.almanac(p);}catch(Exception ignored){}
            final JSONObject output=result;
            if(!Thread.currentThread().isInterrupted())runOnUiThread(()->receiveAlmanac(batch.generation,output));
        });
    }
    private void receiveAlmanac(int batchGeneration,JSONObject result){
        if(isFinishing()||isDestroyed()||batchGeneration!=generation)return;
        almanacRequest=null;almanacLoading=false;
        if(result!=null){
            almanac=result;almanacCached=false;almanacFetched=System.currentTimeMillis();
            try{
                JSONObject saved=new JSONObject().put("key",place.key()).put("almanac",almanac).put("fetched",almanacFetched);
                prefs.edit().putString("astronomyData",saved.toString()).apply();
            }catch(Exception ignored){}
        }else almanacCached=almanac!=null;
        if(astronomyTab&&!mapTab)render();
    }
    private void receive(LoadBatch batch,int index,JSONObject result){
        if(isFinishing()||isDestroyed()||batch.generation!=generation)return;
        batch.results[index]=result;
        if(--batch.remaining!=0)return;
        pendingRequests.clear();
        fetching=false;
        JSONObject cResult=batch.results[0],dResult=batch.results[1],hResult=batch.results[2];
        boolean complete=cResult!=null&&dResult!=null&&hResult!=null;
        if(cResult!=null)current=cResult;
        if(dResult!=null)daily=dResult;
        if(hResult!=null)hourly=hResult;
        if(cResult!=null||dResult!=null||hResult!=null){
            // Do not cache mixed-age snapshots as a fresh update; source timestamps remain visible.
            if(complete){lastFetched=System.currentTimeMillis();cached=false;status="";saveCache();}
            else {cached=true;status="Some data could not refresh. Forecast sections may be outdated.";}
        }else{
            cached=true;
            status=(current!=null||daily!=null||hourly!=null)?"Could not reach WRAL. Showing saved data.":"Could not load WRAL weather. Check your connection and tap Refresh.";
        }
        render();
    }
    private void choose(WeatherClient.Place p){
        if(p.key().equals(place.key())){
            if(mapTab&&radarPane!=null)radarPane.reloadCentered();else load(true);
            return;
        }
        generation++;cancelRequests();fetching=false;current=null;daily=null;hourly=null;almanac=null;almanacFetched=0;almanacCached=false;lastFetched=0;cached=false;
        selectedDay="";hourlyTab=false;place=p;
        try{prefs.edit().putString("place",place.json().toString()).apply();}catch(Exception ignored){}
        restoreCache();
        if(mapTab&&radarPane!=null)radarPane.setPlace(place);
        scroll.smoothScrollTo(0,0);load(false);
    }
    private void persistFavorites(){
        try{prefs.edit().putString("favorites",favorites.encode()).apply();}
        catch(JSONException ignored){}
    }
    private void updateFavoriteControls(){
        if(favoriteButton==null||favoritesButton==null)return;
        boolean saved=favorites.contains(place);
        favoriteButton.setText(saved?"★":"☆");
        favoriteButton.setContentDescription((saved?"Remove ":"Save ")+place.label()+(saved?" from favorites":" to favorites"));
        favoriteButton.setTooltipText(saved?"Remove from favorites":"Add to favorites");
        favoriteButton.setSelected(saved);
        favoritesButton.setText("Favorites ("+favorites.size()+")");
    }
    private void addFavorite(WeatherClient.Place p){
        if(favorites.add(p)){
            persistFavorites();updateFavoriteControls();
            Toast.makeText(this,"Saved "+p.label()+" to favorites",Toast.LENGTH_SHORT).show();
        }
    }
    private void removeFavorite(WeatherClient.Place p){
        if(favorites.remove(p)){
            persistFavorites();updateFavoriteControls();
            Toast.makeText(this,"Removed "+p.label()+" from favorites",Toast.LENGTH_SHORT).show();
        }
    }
    private void toggleFavorite(){
        if(favorites.contains(place))removeFavorite(place);else addFavorite(place);
    }
    private void showFavoritesDialog(){
        ScrollView sc=new ScrollView(this);
        sc.setFillViewport(false);
        LinearLayout list=vertical();pad(list,16,10,16,10);sc.addView(list,new ScrollView.LayoutParams(-1,-2));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Favorite locations")
                .setView(sc).setNegativeButton("Close",null)
                .setNeutralButton("Save current",null)
                .setPositiveButton("Add city",(d,w)->searchDialog(true)).create();
        dialog.setOnShowListener(v->{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(w->{
                addFavorite(place);populateFavorites(list,dialog);
            });
            populateFavorites(list,dialog);
        });
        dialog.show();
    }
    private void populateFavorites(LinearLayout list,AlertDialog dialog){
        list.removeAllViews();
        List<WeatherClient.Place> saved=favorites.snapshot();
        if(saved.isEmpty()){
            TextView empty=label("No favorite locations yet. Save the current city or add another city.",14,MUTED,false);
            pad(empty,4,10,4,10);
            list.addView(empty,lp(-1,-2));
        }
        for(WeatherClient.Place p:saved){
            boolean active=FavoriteLocations.sameCity(p,place);
            LinearLayout r=row();pad(r,0,4,0,4);
            Button select=button(p.label()+(active?"  ·  Current":""),active?WHITE:INK,active?TEAL:BG);
            select.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            select.setMinimumHeight(dp(48));select.setSelected(active);
            select.setContentDescription(p.label()+(active?", current city":", select city"));
            select.setOnClickListener(v->{dialog.dismiss();choose(p);});
            r.addView(select,new LinearLayout.LayoutParams(0,-2,1));
            Button remove=button("Remove",RED,0xFFF7E7E4);
            remove.setContentDescription("Remove "+p.label()+" from favorites");
            remove.setOnClickListener(v->{removeFavorite(p);populateFavorites(list,dialog);});
            LinearLayout.LayoutParams rm=lp(-2,48);rm.setMargins(dp(8),0,0,0);r.addView(remove,rm);
            list.addView(r,lp(-1,-2));
        }
        Button save=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if(save!=null)save.setEnabled(!favorites.contains(place));
    }
    private void searchDialog(boolean addToFavorites){
        LinearLayout form=vertical();pad(form,20,8,20,8);
        TextView prompt=label("Enter a city and state, or a five-digit ZIP code.",14,MUTED,false);
        form.addView(prompt);
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(addToFavorites?"":place.label());input.selectAll();
        input.setHint("Dunn, NC");input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);form.addView(input,lp(-1,-2));
        TextView message=label("",13,TEAL,false);form.addView(message);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(addToFavorites?"Add favorite city":"Choose your city").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Search",null).create();
        dialog.setOnShowListener(v->{
            Button go=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Runnable search=()->{
                String q=input.getText().toString().trim();
                if(q.isEmpty()){input.setError("Enter a city or ZIP code");return;}
                if(q.length()>100){input.setError("Enter a shorter city name");return;}
                go.setEnabled(false);input.setEnabled(false);message.setText("Searching WRAL…");
                ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);
                io.execute(()->{
                    List<WeatherClient.Place> matches=null;String failure=null;
                    try{
                        matches=WeatherClient.search(q);
                        if(matches.isEmpty()&&!q.matches("[0-9]{5}")&&!q.contains(","))matches=WeatherClient.search(q+", NC");
                        if(matches.isEmpty()&&!q.matches("[0-9]{5}")) matches=androidCityLookup(q);
                        if(matches.isEmpty())failure="No city found. Try City, ST (for example Dunn, NC), or a ZIP code.";
                    }catch(Exception e){failure="Could not look up that city. Check the connection and try again.";}
                    final List<WeatherClient.Place> results=matches;final String err=failure;
                    runOnUiThread(()->{
                        if(!dialog.isShowing()||isFinishing()||isDestroyed())return;
                        go.setEnabled(true);input.setEnabled(true);
                        if(err!=null){message.setText(err);return;}
                        String[] names=new String[results.size()];
                        for(int i=0;i<results.size();i++)names[i]=results.get(i).label();
                        dialog.dismiss();
                        new AlertDialog.Builder(this).setTitle("Select a location")
                            .setItems(names,(a,index)->{WeatherClient.Place chosen=results.get(index);if(addToFavorites)addFavorite(chosen);choose(chosen);}).setNegativeButton("Cancel",null).show();
                    });
                });
            };
            go.setOnClickListener(w->search.run());
            input.setOnEditorActionListener((t,action,event)->{if(action==EditorInfo.IME_ACTION_SEARCH){if(go.isEnabled())search.run();return true;}return false;});
            input.requestFocus();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        });dialog.show();
    }
    // Optional typed-city geocoder for US places absent from WRAL's city index.
    // Forecast requests always go to WRAL. No device location permission is used.
    private List<WeatherClient.Place> androidCityLookup(String query){
        ArrayList<WeatherClient.Place> results=new ArrayList<>();
        if(!Geocoder.isPresent())return results;
        try {
            List<Address> addresses=new Geocoder(this,Locale.US).getFromLocationName(query,12);
            if(addresses==null)return results;
            for(Address a:addresses){
                if(!"US".equals(a.getCountryCode())||!a.hasLatitude()||!a.hasLongitude())continue;
                String city=a.getLocality(),state=a.getAdminArea();
                if(city==null||city.trim().isEmpty())continue;
                WeatherClient.Place p=new WeatherClient.Place(city,state==null?"":state,a.getLatitude(),a.getLongitude());
                boolean already=false;
                for(WeatherClient.Place r:results)if(r.label().equalsIgnoreCase(p.label())){already=true;break;}
                if(!already)results.add(p);
            }
        }catch(Exception ignored){}
        return results;
    }
    private ZoneId zone(){
        String z=WeatherClient.str(hourly,"timezone");if(z.isEmpty())z=WeatherClient.str(daily,"timezone");
        if(z.isEmpty())z=WeatherClient.str(current,"timezone");
        try{return ZoneId.of(z);}catch(Exception e){return ZoneId.systemDefault();}
    }
    private String stamp(String s){
        try{return UPDATED.format(Instant.parse(s).atZone(zone()));}catch(Exception e){return "";}
    }
    private String fmtDate(String date,DateTimeFormatter f){
        try{return f.format(LocalDate.parse(date));}catch(Exception e){return date;}
    }
    private String today(){return LocalDate.now(zone()).toString();}
    private String cond(JSONObject obj){String s=WeatherClient.str(WeatherClient.object(obj,"condition"),"label");return s.isEmpty()?"Unavailable":s;}
    private String code(JSONObject obj){return WeatherClient.str(WeatherClient.object(obj,"condition"),"code");}
    private String precip(JSONObject obj){return WeatherClient.number(WeatherClient.object(obj,"precipitation"),"chance_pct","%");}
    private String wind(JSONObject obj){
        JSONObject w=WeatherClient.object(obj,"wind");String speed=WeatherClient.number(w,"speed"," mph");
        String dir=WeatherClient.str(w,"direction_cardinal");return speed.equals("—")?speed:(dir.isEmpty()?speed:dir+" "+speed);
    }
    private String gust(JSONObject obj){return WeatherClient.number(WeatherClient.object(obj,"wind"),"gust"," mph");}
    private String humidity(JSONObject obj){return WeatherClient.number(obj,"humidity_pct","%");}
    private String temp(JSONObject obj,String key){return WeatherClient.number(obj,key,"°");}
    private void render(){
        if(cityText==null)return;
        cityText.setText(place.label());
        updateFavoriteControls();
        boolean refreshingForecast=fetching&&!mapTab;
        refreshButton.setText(refreshingForecast?"Refreshing…":"Refresh");refreshButton.setEnabled(!refreshingForecast);
        refreshButton.setAlpha(refreshingForecast?.7f:1f);
        refreshButton.setContentDescription(mapTab?"Refresh WRAL radar":"Refresh weather forecast");
        if(status.isEmpty()&&lastFetched>0){
            statusText.setText("Updated "+UPDATED.format(Instant.ofEpochMilli(lastFetched).atZone(zone()))+"  •  °F");
        }else if(cached&&lastFetched>0&&!fetching){
            statusText.setText(status+"\nLast full update: "+UPDATED.format(Instant.ofEpochMilli(lastFetched).atZone(zone())));
        }else statusText.setText(status);
        statusText.setTextColor(cached&&!fetching?RED:MUTED);
        drawCurrent();drawTabs();drawForecast();
    }
    private void drawCurrent(){
        currentBox.removeAllViews();
        if(current==null)return;
        JSONObject obs=WeatherClient.object(current,"observation");
        LinearLayout card=vertical();pad(card,18,14,18,16);card.setBackground(gradient(0xFF254C64,0xFF173649,20));currentBox.addView(card,lp(-1,-2));
        LinearLayout top=row();top.addView(label("CURRENT CONDITIONS",11,0xFFB5D5E0,true),weight());
        String seen=stamp(WeatherClient.str(obs,"recorded_at"));
        if(!seen.isEmpty())top.addView(label(seen,11,0xFFB5D5E0,false));card.addView(top);
        LinearLayout r=row();LinearLayout temperatures=vertical();
        TextView t=label(temp(obs,"temperature")+(temp(obs,"temperature").equals("—")?"":"F"),48,WHITE,true);
        t.setIncludeFontPadding(false);temperatures.addView(t);
        temperatures.addView(label(cond(obs),16,WHITE,true));r.addView(temperatures,weight());
        WeatherIcon icon=new WeatherIcon(this,code(obs),true);r.addView(icon,lp(78,78));card.addView(r);
        gap(card,7);
        LinearLayout stats=row();
        stats.addView(stat("Feels like",temp(obs,"feels_like")),weight());
        stats.addView(stat("Humidity",humidity(obs)),weight());
        if(compactForecastRows()){
            card.addView(stats,lp(-1,-2));gap(card,7);stats=row();
        }
        stats.addView(stat("Wind",wind(obs)),weight());
        stats.addView(stat("Gusts",gust(obs)),weight());
        card.addView(stats,lp(-1,-2));
    }
    private LinearLayout stat(String key,String val){
        LinearLayout v=vertical();v.addView(label(key,13,0xFFDAEDF4,false));v.addView(label(val,16,WHITE,true));return v;
    }
    private void showForecastTab(boolean hourly){
        mapTab=false;mapExpanded=false;astronomyTab=false;hourlyTab=hourly;
        syncScreen();render();
    }
    private void showMapTab(){
        mapTab=true;astronomyTab=false;syncScreen();render();
    }
    private void showAstronomyTab(){
        mapTab=false;mapExpanded=false;astronomyTab=true;
        syncScreen();render();scroll.smoothScrollTo(0,0);
    }
    private void syncScreen(){
        if(mapTab){
            scroll.setVisibility(View.GONE);mapBody.setVisibility(View.VISIBLE);
            if(radarPane==null){
                radarPane=new RadarPane(this,()->{
                    mapExpanded=!mapExpanded;applyMapExpansion();
                });
                mapBody.addView(radarPane,new LinearLayout.LayoutParams(-1,0,1));
            }
            radarPane.resumeMap();radarPane.setPlace(place);
        }else{
            if(radarPane!=null)radarPane.pauseMap();
            mapBody.setVisibility(View.GONE);scroll.setVisibility(View.VISIBLE);
            mapExpanded=false;
        }
        applyMapExpansion();
    }
    @SuppressWarnings("deprecation")
    private void applyMapExpansion(){
        boolean full=mapTab&&mapExpanded;
        if(header!=null)header.setVisibility(full?View.GONE:View.VISIBLE);
        if(mapTabbar!=null)mapTabbar.setVisibility(full?View.GONE:View.VISIBLE);
        if(radarPane!=null)radarPane.setExpanded(full);
        getWindow().getDecorView().setSystemUiVisibility(full
                ?normalSystemUiVisibility|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                :normalSystemUiVisibility);
    }
    private void drawTabs(){
        populateTabs(tabbar);
        if(mapTabbar!=null)populateTabs(mapTabbar);
    }
    private void populateTabs(LinearLayout target){
        target.removeAllViews();
        boolean compact=getResources().getConfiguration().screenWidthDp<650||getResources().getConfiguration().fontScale>1.2f;
        String[] labels={compact?"7-day":"7-day forecast",compact?"Hourly":"Hourly forecast","Map",compact?"Sun/Moon":"Sun & Moon"};
        int selected=mapTab?2:(astronomyTab?3:(hourlyTab?1:0));
        for(int i=0;i<labels.length;i++){
            int index=i;boolean active=i==selected;
            Button b=button(labels[i],active?WHITE:MUTED,active?TEAL:0x00FFFFFF);
            b.setSelected(active);
            if(i==2)b.setContentDescription("WRAL interactive weather map");
            if(i==3)b.setContentDescription("Sun and moon information");
            if(compact)b.setPadding(dp(3),dp(4),dp(3),dp(4));
            b.setMinimumHeight(dp(44));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);
            if(i<labels.length-1)p.setMargins(0,0,dp(4),0);
            target.addView(b,p);
            b.setOnClickListener(v->{if(index==2)showMapTab();else if(index==3)showAstronomyTab();else showForecastTab(index==1);});
        }
    }
    private void drawForecast(){contentBox.removeAllViews();if(astronomyTab)drawAstronomy();else if(hourlyTab)drawHourly();else drawDaily();}
    private LinearLayout sectionCard(){LinearLayout c=vertical();c.setBackground(bg(WHITE,16));return c;}
    private void empty(String title,String description){
        LinearLayout v=sectionCard();pad(v,20,26,20,26);
        if(fetching){ProgressBar p=new ProgressBar(this);v.addView(p,lp(28,28));gap(v,10);}
        v.addView(label(title,17,INK,true));gap(v,6);v.addView(label(description,14,MUTED,false));contentBox.addView(v,lp(-1,-2));
    }
    private boolean compactForecastRows(){
        android.content.res.Configuration c=getResources().getConfiguration();
        return (Math.min(c.screenWidthDp,880)-28)/Math.max(1f,c.fontScale)<410;
    }
    private LinearLayout detailValue(String name,String value){
        LinearLayout col=vertical();pad(col,0,0,5,0);
        col.addView(label(name,13,MUTED,true));col.addView(label(value,16,INK,true));
        return col;
    }
    private void drawAstronomy(){
        if(almanac==null){
            empty(almanacLoading?"Loading sun & moon…":"Sun & moon unavailable",
                    almanacLoading?"Retrieving astronomical data from WRAL.":"Tap Refresh to try again.");return;
        }
        ZoneId z=Astronomy.zone(almanac,zone());
        JSONObject sun=WeatherClient.object(almanac,"sun"),moon=WeatherClient.object(almanac,"moon");
        LinearLayout sunCard=sectionCard();pad(sunCard,16,14,16,16);
        sunCard.addView(label("Sun",21,INK,true));gap(sunCard,10);
        astroLine(sunCard,"Sunrise",Astronomy.event(sun,"sunrise",z));
        astroLine(sunCard,"Sunset",Astronomy.event(sun,"sunset",z));
        astroLine(sunCard,"Daylight length",Astronomy.daylight(sun,z));
        astroLine(sunCard,"Solar noon",Astronomy.event(sun,"solar_noon",z));
        astroLine(sunCard,"Civil dawn",Astronomy.event(sun,"civil_dawn",z));
        astroLine(sunCard,"Civil dusk",Astronomy.event(sun,"civil_dusk",z));
        LinearLayout moonCard=sectionCard();pad(moonCard,16,14,16,16);
        moonCard.addView(label("Moon",21,INK,true));gap(moonCard,10);
        astroLine(moonCard,"Phase",Astronomy.phase(moon));
        astroLine(moonCard,"Illumination",Astronomy.illumination(moon));
        astroLine(moonCard,"Moonrise",Astronomy.event(moon,"moonrise",z));
        astroLine(moonCard,"Moonset",Astronomy.event(moon,"moonset",z));
        TextView heading=label("Sun & Moon  ·  "+place.label(),17,INK,true);pad(heading,3,0,3,0);
        contentBox.addView(heading);gap(contentBox,8);
        if((Math.min(getResources().getConfiguration().screenWidthDp,880)-28)/Math.max(1f,getResources().getConfiguration().fontScale)>=700){
            LinearLayout cards=row();cards.setGravity(Gravity.TOP);
            LinearLayout.LayoutParams p=weight();p.setMargins(0,0,dp(10),0);
            cards.addView(sunCard,p);cards.addView(moonCard,weight());contentBox.addView(cards,lp(-1,-2));
        }else{
            contentBox.addView(sunCard,lp(-1,-2));gap(contentBox,10);contentBox.addView(moonCard,lp(-1,-2));
        }
        gap(contentBox,8);
        contentBox.addView(label("Times shown in the selected location’s time zone ("+z.getId()+"). Dates are the actual dates supplied by WRAL.",13,MUTED,false));
        ZonedDateTime rise=Astronomy.at(sun,"sunrise",z);
        ZonedDateTime set=Astronomy.at(sun,"sunset",z);
        if((rise!=null&&!rise.toLocalDate().equals(LocalDate.now(z)))||(set!=null&&!set.toLocalDate().equals(LocalDate.now(z)))){
            gap(contentBox,4);
            contentBox.addView(label("WRAL’s sunrise/sunset dates differ from today. Check the event dates above.",13,RED,true));
        }
        if(almanacLoading||almanacCached){
            gap(contentBox,4);String status=almanacLoading?"Refreshing sun & moon…":"Could not refresh sun & moon. Showing saved data.";
            if(almanacCached&&almanacFetched>0)status+=" Last retrieved "+UPDATED.format(Instant.ofEpochMilli(almanacFetched).atZone(z))+".";
            contentBox.addView(label(status,13,almanacCached?RED:MUTED,true));
        }
        String generated=Astronomy.event(almanac,"generated_at",z);
        if(!generated.equals("—")){gap(contentBox,5);contentBox.addView(label("WRAL almanac generated "+generated,12,MUTED,false));}
    }
    private void astroLine(LinearLayout parent,String name,String value){
        LinearLayout pair=row();pad(pair,0,5,0,5);
        pair.addView(label(name,15,MUTED,true),new LinearLayout.LayoutParams(0,-2,0.9f));
        TextView v=label(value,17,INK,true);v.setGravity(Gravity.END);
        pair.addView(v,new LinearLayout.LayoutParams(0,-2,1.1f));parent.addView(pair,lp(-1,-2));
    }
    private void drawDaily(){
        JSONArray periods=WeatherClient.array(daily,"periods");
        if(periods.length()==0){
            empty(fetching?"Loading seven-day forecast…":"Seven-day forecast unavailable",
                    fetching?"Retrieving weather directly from WRAL.":"Tap Refresh to try again.");return;
        }
        TextView summary=label("Tap any day for details",13,MUTED,false);pad(summary,3,0,3,0);contentBox.addView(summary);
        gap(contentBox,8);
        LinearLayout card=sectionCard();
        for(int i=0;i<Math.min(7,periods.length());i++){
            JSONObject day=periods.optJSONObject(i);if(day==null)continue;
            if(i>0)divider(card);
            JSONObject daytime=WeatherClient.object(day,"day"),night=WeatherClient.object(day,"night");
            JSONObject descriptor=WeatherClient.object(daytime,"condition").length()>0?daytime:night;
            String date=WeatherClient.str(day,"date");
            boolean compact=compactForecastRows();
            LinearLayout line=vertical();pad(line,13,12,11,12);line.setMinimumHeight(dp(76));
            LinearLayout primary=row();line.addView(primary,lp(-1,-2));
            LinearLayout dateInfo=vertical();dateInfo.setMinimumWidth(dp(55));
            boolean isToday=date.equals(today());
            dateInfo.addView(label(isToday?"Today":fmtDate(date,DateTimeFormatter.ofPattern("EEE",Locale.US)),15,INK,true));
            dateInfo.addView(label(fmtDate(date,SHORT_DATE),11,MUTED,false));
            primary.addView(dateInfo,lp(-2,-2));
            WeatherIcon icon=new WeatherIcon(this,code(descriptor),false);primary.addView(icon,lp(42,42));
            LinearLayout description=vertical();pad(description,7,0,4,0);
            TextView conditions=label(cond(descriptor),14,INK,true);description.addView(conditions);
            TextView rain=label("Precip "+precip(daytime),16,COOL,true);
            if(!compact)description.addView(rain);
            primary.addView(description,weight());
            LinearLayout values=vertical();values.setGravity(Gravity.END);values.setMinimumWidth(dp(78));
            TextView high=label("H "+temp(day,"high"),20,INK,true);values.addView(high);
            values.addView(label("L "+temp(day,"low"),20,COOL,true));primary.addView(values,lp(-2,-2));
            TextView arrow=label("›",22,0xFF9CB4C1,false);arrow.setGravity(Gravity.END);primary.addView(arrow,lp(18,-2));
            if(compact){gap(line,4);line.addView(rain,lp(-1,-2));}
            gap(line,6);
            LinearLayout info=row();
            info.addView(detailValue("Day humidity",humidity(daytime)),weight());
            info.addView(detailValue("Day gusts",gust(daytime)),weight());
            line.addView(info,lp(-1,-2));
            clickable(line,WHITE,10,()->dayDetail(day));line.setContentDescription((isToday?"Today":fmtDate(date,DAY_DATE))+", "+cond(descriptor)+", high "+temp(day,"high")+", low "+temp(day,"low")+", "+precip(daytime)+" precipitation chance, daytime humidity "+humidity(daytime)+", daytime gusts "+gust(daytime)+". View details.");
            card.addView(line,lp(-1,-2));
        }
        contentBox.addView(card,lp(-1,-2));
        if(periods.length()<7){gap(contentBox,8);contentBox.addView(label("WRAL is providing "+periods.length()+" days at the moment.",12,MUTED,false));}
        sourceStamp(daily);
    }
    private LinkedHashMap<String,List<JSONObject>> hourGroups(){
        LinkedHashMap<String,List<JSONObject>> groups=new LinkedHashMap<>();
        JSONArray a=WeatherClient.array(hourly,"periods");
        for(int i=0;i<a.length();i++){JSONObject h=a.optJSONObject(i);if(h==null)continue;
            try{
                ZonedDateTime at=Instant.parse(WeatherClient.str(h,"time")).atZone(zone());
                String d=at.toLocalDate().toString();
                if(!groups.containsKey(d))groups.put(d,new ArrayList<>());
                groups.get(d).add(h);
            }catch(Exception ignored){}
        }
        return groups;
    }
    private void drawHourly(){
        LinkedHashMap<String,List<JSONObject>> groups=hourGroups();
        if(groups.isEmpty()){
            empty(fetching?"Loading hourly forecast…":"Hourly forecast unavailable",
                    fetching?"Retrieving weather directly from WRAL.":"Tap Refresh to try again.");return;
        }
        if(!groups.containsKey(selectedDay))selectedDay=groups.keySet().iterator().next();
        TextView heading=label("Choose a day",14,INK,true);pad(heading,3,0,3,0);contentBox.addView(heading);
        gap(contentBox,8);HorizontalScrollView dates=new HorizontalScrollView(this);dates.setHorizontalScrollBarEnabled(false);
        LinearLayout choices=row();dates.addView(choices,new HorizontalScrollView.LayoutParams(-2,-2));
        for(String date:groups.keySet()){
            boolean active=date.equals(selectedDay);
            Button d=button((date.equals(today())?"Today":fmtDate(date,DateTimeFormatter.ofPattern("EEE",Locale.US)))+"  "+fmtDate(date,SHORT_DATE),active?WHITE:TEAL,active?TEAL:WHITE);
            LinearLayout.LayoutParams pp=lp(-2,40);pp.setMargins(0,0,dp(6),0);choices.addView(d,pp);
            d.setSelected(active);d.setOnClickListener(v->{selectedDay=date;drawForecast();});
        }
        contentBox.addView(dates,lp(-1,-2));gap(contentBox,10);
        TextView hoursHeading=label(fmtDate(selectedDay,DAY_DATE)+" · local time",13,MUTED,true);pad(hoursHeading,3,0,3,0);contentBox.addView(hoursHeading);gap(contentBox,8);
        LinearLayout card=sectionCard();
        List<JSONObject> hours=groups.get(selectedDay);
        for(int i=0;i<hours.size();i++){
            JSONObject h=hours.get(i);if(i>0)divider(card);
            boolean compact=compactForecastRows();
            LinearLayout line=vertical();pad(line,12,12,11,12);line.setMinimumHeight(dp(74));
            LinearLayout primary=row();line.addView(primary,lp(-1,-2));
            String time;
            try{time=HOUR.format(Instant.parse(WeatherClient.str(h,"time")).atZone(zone()));}catch(Exception e){time="—";}
            TextView timeText=label(time,13,INK,true);timeText.setMinimumWidth(dp(73));primary.addView(timeText,lp(-2,-2));
            WeatherIcon icon=new WeatherIcon(this,code(h),false);primary.addView(icon,lp(38,38));
            LinearLayout desc=vertical();pad(desc,5,0,4,0);desc.addView(label(cond(h),13,INK,true));
            TextView windText=label("Wind "+wind(h),16,INK,true);
            TextView rain=label("Precip "+precip(h),16,COOL,true);
            if(!compact)desc.addView(windText);
            primary.addView(desc,weight());
            LinearLayout vals=vertical();vals.setGravity(Gravity.END);
            if(!compact)vals.setMinimumWidth(dp(108));
            vals.addView(label(temp(h,"temperature"),22,INK,true));
            if(!compact)vals.addView(rain);
            primary.addView(vals,lp(-2,-2));
            if(compact){
                gap(line,4);
                LinearLayout details=row();
                LinearLayout.LayoutParams wp=weight();wp.setMargins(0,0,dp(8),0);
                details.addView(windText,wp);
                rain.setGravity(Gravity.END);details.addView(rain,weight());
                line.addView(details,lp(-1,-2));
            }
            gap(line,6);
            LinearLayout extra=row();
            extra.addView(detailValue("Feels like",temp(h,"feels_like")),weight());
            extra.addView(detailValue("Humidity",humidity(h)),weight());
            extra.addView(detailValue("Gusts",gust(h)),weight());
            line.addView(extra,lp(-1,-2));
            card.addView(line,lp(-1,-2));
        }
        contentBox.addView(card,lp(-1,-2));
        gap(contentBox,9);contentBox.addView(label("Hourly coverage is limited to the periods provided by WRAL (typically about 72 hours).",12,MUTED,false));
        sourceStamp(hourly);
    }
    private void sourceStamp(JSONObject data){
        String time=stamp(WeatherClient.str(data,"generated_at"));
        if(!time.isEmpty()){gap(contentBox,5);contentBox.addView(label("WRAL forecast generated "+time+" (local time)",11,MUTED,false));}
    }
    private void dayDetail(JSONObject day){
        String date=WeatherClient.str(day,"date");
        ScrollView sc=new ScrollView(this);LinearLayout v=vertical();pad(v,20,8,20,16);sc.addView(v);
        LinearLayout tempRow=row();tempRow.addView(label("High "+temp(day,"high"),22,INK,true),weight());tempRow.addView(label("Low "+temp(day,"low"),22,COOL,true));v.addView(tempRow);gap(v,12);
        for(String part:new String[]{"day","night"}){
            JSONObject data=WeatherClient.object(day,part);
            if(data.length()==0)continue;
            String name=part.equals("day")?"Daytime":"Night";
            LinearLayout r=row();WeatherIcon icon=new WeatherIcon(this,code(data),false);r.addView(icon,lp(48,48));LinearLayout c=vertical();pad(c,8,0,0,0);
            c.addView(label(name+" · "+cond(data),16,INK,true));
            c.addView(label("Precip "+precip(data),16,COOL,true));
            c.addView(label("Wind "+wind(data),16,INK,true));
            c.addView(label("Gusts "+gust(data),16,INK,true));
            c.addView(label("Humidity "+humidity(data),16,INK,true));
            if(!temp(data,"feels_like").equals("—"))c.addView(label("Feels like "+temp(data,"feels_like"),16,INK,true));
            r.addView(c,weight());v.addView(r);
            String narrative=WeatherClient.str(data,"narrative");
            if(!narrative.isEmpty()){gap(v,5);v.addView(label(narrative,14,INK,false));}
            gap(v,12);
        }
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(fmtDate(date,DAY_DATE)).setView(sc).setNegativeButton("Close",null);
        if(hourGroups().containsKey(date))b.setPositiveButton("View hourly",(d,i)->{selectedDay=date;showForecastTab(true);});
        else v.addView(label("Hourly data is not available for this day.",12,MUTED,false));
        b.show();
    }
}
