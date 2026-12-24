package com.paul.localforecast;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.webkit.*;
import android.widget.*;

/**
 * Shows WRAL's own live interactive map. The WebView owns gestures, animation,
 * map controls, and site storage. No synthetic radar or JavaScript-to-native bridge.
 */
final class RadarPane extends LinearLayout {
    private static final int NAVY=0xFF14273B, BLUE=0xFF2A475C, WHITE=0xFFFFFFFF, AMBER=0xFFFFD180;
    private final Activity activity;
    private final Runnable expandAction;
    private final FrameLayout mapFrame;
    private final LinearLayout errorBox;
    private final TextView errorMessage, fullCity;
    private final ProgressBar progress;
    private final Button expand, center, external;
    private WeatherClient.Place place;
    private WebView web;
    private boolean pageFailed, active;

    RadarPane(Activity activity,Runnable expandAction){
        super(activity);
        this.activity=activity;this.expandAction=expandAction;
        setOrientation(VERTICAL);
        setBackgroundColor(NAVY);

        LinearLayout toolbar=new LinearLayout(activity);toolbar.setOrientation(HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);toolbar.setPadding(dp(7),dp(4),dp(7),dp(4));
        center=control("Center city");center.setOnClickListener(v->reloadCentered());
        expand=control("Full screen");expand.setOnClickListener(v->expandAction.run());
        external=control("Browser");external.setContentDescription("Open interactive radar in your browser");
        external.setOnClickListener(v->openInBrowser());
        addControl(toolbar,center,true);addControl(toolbar,expand,true);addControl(toolbar,external,false);
        addView(toolbar,new LayoutParams(-1,-2));

        fullCity=new TextView(activity);fullCity.setTextSize(12);fullCity.setTextColor(0xFFBBD4E3);
        fullCity.setGravity(Gravity.CENTER);fullCity.setPadding(dp(8),0,dp(8),dp(3));fullCity.setVisibility(GONE);
        addView(fullCity,new LayoutParams(-1,-2));

        mapFrame=new FrameLayout(activity);mapFrame.setBackgroundColor(0xFF161616);
        addView(mapFrame,new LayoutParams(-1,0,1));
        progress=new ProgressBar(activity);progress.setIndeterminate(true);
        progress.setIndeterminateTintList(ColorStateList.valueOf(AMBER));
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(36),dp(36),Gravity.CENTER);
        mapFrame.addView(progress,p);progress.setVisibility(GONE);

        errorBox=new LinearLayout(activity);errorBox.setOrientation(VERTICAL);
        errorBox.setGravity(Gravity.CENTER);errorBox.setPadding(dp(18),dp(18),dp(18),dp(18));errorBox.setBackgroundColor(NAVY);
        TextView title=new TextView(activity);title.setText("WRAL radar unavailable");title.setTextSize(19);
        title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        title.setTextColor(WHITE);title.setGravity(Gravity.CENTER);errorBox.addView(title,new LayoutParams(-1,-2));
        errorMessage=new TextView(activity);errorMessage.setTextSize(15);errorMessage.setTextColor(0xFFD4E7F1);
        errorMessage.setGravity(Gravity.CENTER);errorMessage.setPadding(0,dp(8),0,dp(14));
        errorBox.addView(errorMessage,new LayoutParams(-1,-2));
        Button retry=control("Retry radar");retry.setOnClickListener(v->reloadCentered());
        errorBox.addView(retry,new LayoutParams(-2,dp(48)));
        Button browser=control("Open in browser");browser.setOnClickListener(v->openInBrowser());
        LayoutParams bp=new LayoutParams(-2,dp(48));bp.topMargin=dp(8);errorBox.addView(browser,bp);
        mapFrame.addView(errorBox,new FrameLayout.LayoutParams(-1,-1));errorBox.setVisibility(GONE);
    }
    private int dp(float value){return (int)(getResources().getDisplayMetrics().density*value+.5f);}
    private Button control(String text){
        Button b=new Button(activity);b.setAllCaps(false);b.setText(text);b.setTextSize(14);
        b.setTextColor(WHITE);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setMinHeight(0);b.setMinimumHeight(dp(44));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(7),0,dp(7),0);b.setStateListAnimator(null);
        GradientDrawable bg=new GradientDrawable();bg.setColor(BLUE);bg.setCornerRadius(dp(10));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),bg,null));return b;
    }
    private void addControl(LinearLayout toolbar,Button b,boolean margin){
        LayoutParams p=new LayoutParams(0,-2,1);if(margin)p.rightMargin=dp(6);toolbar.addView(b,p);
    }
    void setPlace(WeatherClient.Place next){
        boolean changed=place==null||!place.key().equals(next.key());
        place=next;
        center.setContentDescription("Center map on "+place.label());
        fullCity.setText(place.label()+"  ·  WRAL Radar");
        if(changed||web==null)reloadCentered();
    }
    void setExpanded(boolean expanded){
        expand.setText(expanded?"Exit full screen":"Full screen");
        expand.setContentDescription(expanded?"Exit full-screen radar":"Show radar full screen");
        fullCity.setVisibility(expanded?VISIBLE:GONE);
    }
    private void loading(){
        pageFailed=false;errorBox.setVisibility(GONE);progress.setVisibility(VISIBLE);
    }
    private void error(String message){
        pageFailed=true;progress.setVisibility(GONE);
        errorMessage.setText(message);errorBox.setVisibility(VISIBLE);
    }
    private void openInBrowser(){
        if(place==null)return;
        launchExternal(RadarUrl.forPlace(place));
    }
    private void launchExternal(String url){
        try{
            Uri uri=Uri.parse(url);
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null)return;
            activity.startActivity(new Intent(Intent.ACTION_VIEW,uri));
        }catch(Exception e){Toast.makeText(activity,"No web browser available.",Toast.LENGTH_SHORT).show();}
    }
    private void createWeb(){
        final WebView w=new WebView(activity);
        web=w;
        w.setBackgroundColor(Color.rgb(22,22,22));
        w.setVerticalScrollBarEnabled(false);w.setHorizontalScrollBarEnabled(false);
        w.setOverScrollMode(View.OVER_SCROLL_NEVER);
        w.setContentDescription("WRAL interactive weather radar");
        WebSettings s=w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true); // WRAL may retain map settings in local storage.
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);s.setLoadWithOverviewMode(false);
        // The map itself handles pinch-to-zoom; don't scale the whole webpage.
        s.setSupportZoom(false);s.setBuiltInZoomControls(false);s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false); // Use the user's selected city; no GPS permission.
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
        });
        w.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                if(!request.isForMainFrame())return false;
                String url=request.getUrl().toString();
                if(RadarUrl.isRadarPage(url))return false;
                // External links are opened only following an actual tap, never unsolicited redirects.
                if(request.hasGesture())launchExternal(url);
                return true;
            }
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap favicon){
                if(view==web)loading();
            }
            @Override public void onPageFinished(WebView view,String url){
                if(view==web&&!pageFailed)progress.setVisibility(GONE);
            }
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError e){
                if(view==web&&request.isForMainFrame())
                    error("Could not connect to WRAL. Check your internet connection and try again.");
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse response){
                if(view==web&&request.isForMainFrame())
                    error("WRAL returned HTTP "+response.getStatusCode()+". Try again, or open the radar in your browser.");
            }
            @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){
                if(view==web){
                    mapFrame.removeView(view);view.destroy();web=null;
                    error("The map renderer stopped. Retry or use your browser.");
                }
                return true;
            }
        });
        mapFrame.addView(w,0,new FrameLayout.LayoutParams(-1,-1));
        if(!active)w.onPause();
    }
    void reloadCentered(){
        if(place==null)return;
        loading();
        try{
            if(web==null)createWeb();
            web.stopLoading();
            web.loadUrl(RadarUrl.forPlace(place));
        }catch(Exception e){
            error("Could not initialize the map. Check that Android System WebView or Chrome is up to date.");
        }
    }
    void resumeMap(){active=true;if(web!=null)web.onResume();}
    void pauseMap(){active=false;if(web!=null)web.onPause();}
    void dispose(){
        if(web!=null){
            WebView old=web;web=null;
            old.stopLoading();mapFrame.removeView(old);old.destroy();
        }
        try{CookieManager.getInstance().flush();}catch(Exception ignored){}
    }
}
