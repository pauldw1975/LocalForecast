package com.paul.localforecast;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Locale;

/** Small, independent original vector-like weather pictograms rendered using Canvas. */
final class WeatherIcon extends View {
    private final String condition;
    private final boolean light;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    WeatherIcon(Context c,String condition,boolean light) {
        super(c);this.condition=condition.toLowerCase(Locale.US);this.light=light;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private void fill(Canvas c,int color,float x,float y,float r){p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawCircle(x,y,r,p);}
    private void stroke(Canvas c,int color,float x,float y,float xx,float yy,float w){p.setColor(color);p.setStrokeWidth(w);p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);c.drawLine(x,y,xx,yy,p);p.setStyle(Paint.Style.FILL);}
    private void sun(Canvas c,float x,float y,float r) {
        int gold=Color.rgb(242,175,53); fill(c,gold,x,y,r);
        for(int i=0;i<8;i++){double a=i*Math.PI/4;stroke(c,gold,x+(float)Math.cos(a)*(r+3),y+(float)Math.sin(a)*(r+3),x+(float)Math.cos(a)*(r+7),y+(float)Math.sin(a)*(r+7),2.6f);}
    }
    private void moon(Canvas c,float x,float y,float r){
        p.setColor(0xFFEDC878);p.setStyle(Paint.Style.FILL);
        Path path=new Path();path.addCircle(x,y,r,Path.Direction.CW);
        Path bite=new Path();bite.addCircle(x+r*.52f,y-r*.35f,r*.86f,Path.Direction.CW);
        path.op(bite,Path.Op.DIFFERENCE);c.drawPath(path,p);
    }
    private void cloud(Canvas c,float y,boolean dark){
        int sh=light?(dark?0xFF94B8C9:0xFFD9EEF7):(dark?0xFF7E9EAE:0xFFA7C0CD);
        p.setColor(sh);p.setStyle(Paint.Style.FILL);
        c.drawRoundRect(9,y+9,56,y+26,9,9,p);
        c.drawCircle(22,y+7,11,p);c.drawCircle(37,y+4,14,p);c.drawCircle(49,y+12,9,p);
    }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float size=Math.min(getWidth(),getHeight());c.save();c.translate((getWidth()-size)/2,(getHeight()-size)/2);c.scale(size/64,size/64);
        String x=condition;
        boolean night=x.contains("night")||x.contains("moon");
        boolean partly=x.contains("partly")||x.contains("mostly-clear")||x.contains("mostly-sunny")||x.contains("fair");
        boolean rain=x.contains("rain")||x.contains("shower")||x.contains("drizzle")||x.contains("storm")||x.contains("thunder");
        boolean snow=x.contains("snow")||x.contains("ice")||x.contains("sleet")||x.contains("flurr")||x.contains("freez");
        boolean fog=x.contains("fog")||x.contains("mist")||x.contains("haze")||x.contains("smoke");
        if(x.isEmpty()||x.equals("unknown")) {
            p.setColor(light?0xFFDAE7EE:0xFF75919F);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);c.drawCircle(32,32,18,p);p.setStyle(Paint.Style.FILL);p.setTextSize(25);p.setTextAlign(Paint.Align.CENTER);c.drawText("?",32,41,p);
        } else if(rain||snow){
            cloud(c,10,true);
            if(x.contains("thunder")||x.contains("storm")){p.setColor(0xFFFFBF58);Path bolt=new Path();bolt.moveTo(31,32);bolt.lineTo(22,49);bolt.lineTo(32,49);bolt.lineTo(28,62);bolt.lineTo(45,43);bolt.lineTo(35,43);bolt.lineTo(42,32);bolt.close();c.drawPath(bolt,p);}
            else if(snow){for(int i=0;i<3;i++){float cx=20+i*13;float cy=47+(i%2)*6;int color=light?0xFFBCEAFB:0xFF448CA9;stroke(c,color,cx-4,cy,cx+4,cy,2);stroke(c,color,cx,cy-4,cx,cy+4,2);}}
            else for(int i=0;i<3;i++)stroke(c,light?0xFF82D8F4:0xFF268DBA,21+i*13,41,16+i*13,51,3.5f);
        } else if(fog){cloud(c,8,false);for(int i=0;i<3;i++)stroke(c,light?0xFFAAE0EC:0xFF7099AC,12+i*4,40+i*7,56-i*4,40+i*7,3);}
        else if(partly){if(night)moon(c,42,21,13);else sun(c,43,21,12);cloud(c,23,false);}
        else if(x.contains("cloud")||x.contains("overcast"))cloud(c,20,x.contains("overcast"));
        else if(night)moon(c,32,32,21);
        else if(x.contains("clear")||x.contains("sun")||x.contains("fair"))sun(c,32,32,17);
        else cloud(c,20,false);
        c.restore();
    }
}
