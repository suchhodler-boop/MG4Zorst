package com.mg4.zorst.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;

import static java.lang.Math.*;

/** Vector Ice, in the original 1920 x 720 design coordinates. */
final class VectorIce {
    private static final int BLUE=0xff198aff, ICE=0xff76eaff, RED=0xffff565d, DIM=0xffa3b9cc;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path panel = new Path();
    private final Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);
    private final LinearGradient sky = gradient(100,397,0xff030913,0xff09264b);
    private final LinearGradient wing = gradient(146,370,0xff102a48,0xff040c18);
    private final LinearGradient meters = gradient(360,155,0xff187bff,0xff4affef);
    private final LinearGradient numbers = gradient(211,331,Color.WHITE,0xff9ed6ff);
    private final LinearGradient gearInk = gradient(465,535,Color.WHITE,0xff9ed6ff);
    private final LinearGradient[] colours = new LinearGradient[84];
    private final float[] heights = new float[84], angles = new float[84], bases = new float[84];
    private int lastSpeed=-1, lastRpm=-1, lastThrottle=-1, lastBoost=-1;
    private String speedText, rpmText, throttleText, boostText;

    VectorIce() {
        panel.moveTo(412,370); panel.lineTo(531,146); panel.lineTo(895,146);
        panel.lineTo(895,370); panel.close();
        for(int i=0;i<84;i++){
            double a=(i+.5)/84, wave=sin(PI*a);
            bases[i]=(float)(99-44*wave);
            heights[i]=(float)(13+17*wave);
            angles[i]=(float)toDegrees(atan(-44*PI*cos(PI*a)/1108));
            colours[i]=gradient(0,-heights[i],Color.rgb(27,100+i*2,255),ICE);
        }
    }

    private static LinearGradient gradient(float y,float end,int first,int second){
        return new LinearGradient(0,y,0,end,first,second,Shader.TileMode.MIRROR);
    }

    private void line(Canvas c,float x,float y,float x2,float y2,int colour,float width){
        p.setColor(colour); p.setStrokeWidth(width);
        c.drawLine(x,y,x2,y2,p);
    }

    private void beam(Canvas c,float x,float y,float u,float v,float width){
        line(c,x,y,u,v,0x19198aff,width+12);
        line(c,x,y,u,v,0x33198aff,width+5);
        line(c,x,y,u,v,BLUE,width);
    }

    private void text(Canvas c,String s,float x,float y,float size,int colour){
        p.setColor(colour); p.setTextSize(size); p.setTextAlign(Paint.Align.CENTER);
        c.drawText(s,x,y,p);
    }

    private void number(Canvas c,String s,float x,float y,float size){
        p.setTypeface(bold); p.setTextSkewX(-.125f);
        p.setShader(y>400?gearInk:numbers);
        text(c,s,x-size*.045f,y,size,Color.WHITE);
        p.setShader(null); p.setTextSkewX(0); p.setTypeface(null);
    }

    void draw(Canvas c,float intro,float road,int speed,boolean mph,float rpm,int maximum,
              float pedal,boolean turbo,float boost,String gear,String engine,String mode){
        if(lastSpeed!=speed) speedText=Integer.toString(lastSpeed=speed);
        int revs=round(rpm/10)*10;
        if(lastRpm!=revs) rpmText=(lastRpm=revs)+" RPM";
        int percent=round(pedal*100), tenths=round(boost*10);
        if(lastThrottle!=percent) throttleText=Integer.toString(lastThrottle=percent);
        if(lastBoost!=tenths){
            lastBoost=tenths;
            boostText=tenths/10+"."+tenths%10;
        }
        c.save();
        // The existing control strip owns the first 64 pixels of the display.
        c.scale(1,640f/720);
        p.setColor(Color.WHITE); p.setShader(sky); c.drawRect(0,0,1920,720,p); p.setShader(null);
        float reveal=min(1,intro*1.45f);
        reveal=reveal*reveal*(3-2*reveal);
        c.save();
        c.clipRect(960-960*reveal,0,960+960*reveal,720);
        for(int i=0;i<84;i++){
            c.save();
            c.translate(406+1108*(i+.5f)/84,bases[i]); c.rotate(angles[i]);
            boolean lit=(i+.5f)*maximum<=rpm*84;
            p.setColor(i>=72 ? (lit?0xffff9393:RED) : lit?Color.WHITE:0xff223b55);
            if(lit && i<72) p.setShader(colours[i]);
            c.drawRect(-5,-heights[i],5,0,p);
            p.setShader(null); c.restore();
        }
        if(tickLimit!=maximum){
            limitText=Integer.toString(tickLimit=maximum);
            for(int i=0;i<=7;i++){
                int n=round(i*maximum/7f);
                ticks[i]=n%1000==0 ? Integer.toString(n/1000) : Float.toString(round(n/100f)/10f);
            }
        }
        for(int i=0;i<=7;i++){
            text(c,ticks[i],406+i*1108f/7,128-44*(float)sin(i*PI/7),19,i>=6?RED:DIM);
        }
        text(c,rpmText,960,121,26,ICE);
        for(int d=-1;d<=1;d+=2){
            c.save(); c.translate(960,0); c.scale(d,1);
            drawRoad(c,road,intro);
            p.setColor(Color.WHITE); p.setShader(wing); c.drawPath(panel,p); p.setShader(null);
            beam(c,200,370,412,370,3); beam(c,412,370,531,146,3); beam(c,531,146,895,146,2);
            line(c,420,370,539,146,ICE,1);
            float value=d<0?pedal:turbo?boost:rpm/maximum;
            for(int j=0;j<28;j++){
                float y=363-j*8;
                c.save(); c.skew(-119f/224,0);
                p.setColor(j<round(value*28)?Color.WHITE:0xff223c52);
                if(j<round(value*28)) p.setShader(meters);
                float x=430+119*370f/224;
                c.drawRect(x,y,x+52,y+6,p);
                p.setShader(null); c.restore();
            }
            for(int j=0;j<3;j++){
                float x=226+25*j;
                line(c,x,244,x+12,262,BLUE,4); line(c,x+12,262,x,280,BLUE,4);
            }
            c.restore();
        }
        text(c,"T H R O T T L E",226,206,20,ICE);
        number(c,throttleText,226,304,106); text(c,"%",226,346,20,DIM);
        text(c,turbo?"B O O S T":"R E V   L I M I T",1694,206,20,ICE);
        number(c,turbo?boostText:limitText,1694,304,turbo?106:81);
        text(c,turbo?"BAR":"RPM",1694,346,20,DIM);
        number(c,speedText,960,324,254); text(c,mph?"mph":"km/h",960,382,30,ICE);
        number(c,gear,960,532,130); text(c,"G E A R",960,573,18,DIM);
        line(c,916,593,1004,593,BLUE,3);
        c.restore();
        line(c,80,654,1840,654,0xff29404b,1);
        text(c,engine,215,695,20,Color.WHITE); text(c,mode,960,695,20,BLUE);
        text(c,"LIVE",1805,695,19,BLUE);
        c.restore();
    }

    private final String[] ticks=new String[8];
    private int tickLimit;
    private String limitText;

    private void drawRoad(Canvas c,float motion,float intro){
        if(intro<=.32f)return;
        c.save();
        c.clipRect(0,402,960,402+245*min(1,(intro-.32f)/.68f));
        for(int i=0;i<=10;i++) line(c,88+12.5f*i,402,290+130*i,647,0xff143355,1);
        for(int j=0;j<12;j++){
            float a=(float)pow((j+motion%1)/12,2.6);
            int alpha=round(255*min(1,(1-a)*6));
            line(c,88+202*a,402+245*a,213+1377*a,402+245*a,(alpha<<24)|0x163f68,1);
        }
        for(int j=-1;j<6;j++){
            double z=j+motion*.5;
            float a=(float)pow(max(0,z/6),2.6), b=(float)pow(min(1,max(0,(z+.56)/6)),2.6);
            if(b>a) beam(c,99+305*a,402+245*a,99+305*b,402+245*b,1+4*b);
        }
        line(c,88,402,290,647,0xff286ace,2);
        c.restore();
    }
}
