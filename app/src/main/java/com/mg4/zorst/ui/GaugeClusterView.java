package com.mg4.zorst.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Instrument canvas, composed in a fixed 1920 x 640 design space. */
public final class GaugeClusterView extends View {
    public static final int CLASSIC = 0, DIGITAL = 1, FUTURISTIC = 2;
    private final VectorIce ice = new VectorIce();
    private long introStart;
    private float intro = 1, sweep, road, shownPedal;

    public void startSequence() {
        lastFrame = 0;
        introStart = speed == 0 && android.animation.ValueAnimator.areAnimatorsEnabled()
                ? System.nanoTime() : 0;
        invalidate();
    }
    private static final int WHITE = Color.rgb(237,243,245), MUTED = Color.rgb(143,158,166);
    private static final int LINE = Color.rgb(52,64,71), BLUE = Color.rgb(95,207,237);
    private static final int GREEN = Color.rgb(86,220,170), RED = Color.rgb(255,91,88);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final Typeface normal = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Typeface digits = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private int style, maximum = 8000;
    private float rpm, speed, shownRpm, shownSpeed, pedal, boost, shownBoost;
    private boolean showBoost;
    private boolean mph;

    public void setMph(boolean value) {
        mph = value;
        invalidate();
    }

    private float displaySpeed(float kmh) { return mph ? kmh / 1.609344f : kmh; }
    private String gear = "P", engine = "Inline 4 Hot Hatch", mode = "NORMAL";
    private long lastFrame;

    public GaugeClusterView(Context context) { super(context); setLayerType(View.LAYER_TYPE_HARDWARE, null); }
    public void setStyle(int value) { style = value == DIGITAL || value == FUTURISTIC ? value : CLASSIC; invalidate(); }
    public int getStyle() { return style; }

    public void setValues(float rpm, int maximum, float speed, float pedal, String gear, String engine, String mode) {
        setValues(rpm, maximum, speed, pedal, gear, engine, mode, false, 0f);
    }

    public void setValues(float rpm, int maximum, float speed, float pedal, String gear, String engine, String mode,
                          boolean showBoost, float boostBar) {
        this.rpm = finite(rpm); this.maximum = Math.max(3000, maximum);
        this.speed = finite(speed); this.pedal = Math.min(1, finite(pedal));
        this.gear = gear; this.engine = engine; this.mode = mode.toUpperCase(java.util.Locale.US);
        this.showBoost = showBoost;
        this.boost = Math.min(1f, finite(boostBar));
        String desc = "Speed " + Math.round(displaySpeed(this.speed))
                + (mph ? " miles per hour, " : " kilometres per hour, ")
                + Math.round(this.rpm) + " RPM, gear " + gear;
        if (showBoost) desc += ", boost " + String.format(java.util.Locale.US, "%.2f", this.boost) + " bar";
        setContentDescription(desc);
        if (isShown()) postInvalidateOnAnimation();
    }
    private static float finite(float value) { return Float.isNaN(value) || Float.isInfinite(value) ? 0 : Math.max(0,value); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = System.nanoTime();
        boolean reset = lastFrame == 0 || now-lastFrame > 300000000L;
        float dt = reset ? 0 : Math.min(0.1f,(now-lastFrame)/1e9f);
        lastFrame = now;
        if (speed > 0 && introStart != 0) {
            introStart = 0;
            reset = true;
        }
        intro = introStart == 0 ? 1 : Math.min(1,(now-introStart)/1.2e9f);
        if (intro == 1) introStart = 0;
        sweep = intro == 1 ? 0 : .5f - .5f*(float)Math.cos(2*Math.PI*intro);
        float k = reset ? 1 : 1 - (float)Math.exp(-dt/.085f);
        shownRpm += (rpm-shownRpm)*k; shownSpeed += (speed-shownSpeed)*k;
        shownBoost += (boost-shownBoost)*k;
        shownPedal += (pedal-shownPedal)*k;
        if (style == FUTURISTIC && speed > 0) road = (road + dt*Math.min(5,speed/48)) % 2;
        canvas.drawColor(Color.rgb(8,12,15));
        float scale = Math.min(getWidth()/1920f, getHeight()/640f);
        canvas.save();
        canvas.translate((getWidth()-1920*scale)/2,(getHeight()-640*scale)/2);
        canvas.scale(scale,scale);
        if (style == FUTURISTIC) {
            ice.draw(canvas, intro, road, Math.round(displaySpeed(speed)), mph, shownRpm, maximum,
                    shownPedal, showBoost, shownBoost, gear, engine, mode);
        } else if (style == CLASSIC) classic(canvas); else digital(canvas);
        float warning = Math.min(1, (shownRpm / maximum - .86f) / .12f);
        if (warning > 0) {
            for (int i=0; i<6; i++) {
                fill(Color.argb((int)(warning*(6-i)*6),255,48,52));
                canvas.drawRect(0,0,1920,3+i*3,paint);
            }
        }
        canvas.restore();
        if (intro < 1 || (style == FUTURISTIC && (speed > 0 || Math.abs(pedal-shownPedal)>.002f))
                || Math.abs(rpm-shownRpm)>1 || Math.abs(speed-shownSpeed)>0.1f
                || (showBoost && Math.abs(boost-shownBoost)>0.002f)) {
            postInvalidateOnAnimation();
        }
    }

    private void classic(Canvas c) {
        float limit = mph ? 160 : 240;
        dial(c,450,310,280,displaySpeed(shownSpeed)+sweep*limit,limit,false);
        dial(c,1470,310,280,shownRpm+(maximum-shownRpm)*sweep,maximum,true);
        text(c,"SPEED",450,213,19,MUTED,normal);
        text(c,"ENGINE SPEED",1470,213,19,MUTED,normal);
        text(c,Integer.toString(Math.round(displaySpeed(speed))),450,446,62,WHITE,digits);
        text(c,mph ? "mph" : "km/h",450,477,20,MUTED,normal);
        text(c,Integer.toString(Math.round(shownRpm/10)*10),1470,446,62,WHITE,digits);
        text(c,"RPM",1470,477,20,MUTED,normal);
        text(c,engine.toUpperCase(java.util.Locale.US),960,142,25,WHITE,medium);
        line(c,834,165,1086,165,LINE,1);
        text(c,"GEAR",960,219,20,MUTED,normal);
        if (showBoost) {
            text(c,gear,960,318,110,rpm>=maximum*.86f?RED:WHITE,digits);
            text(c,mode,960,360,20,GREEN,medium);
            boostDial(c,960,455,92,shownBoost);
            text(c,"THROTTLE  " + Math.round(pedal*100) + "%",960,568,16,MUTED,normal);
            bar(c,830,582,260,6,pedal,GREEN);
        } else {
            text(c,gear,960,351,134,rpm>=maximum*.86f?RED:WHITE,digits);
            text(c,mode,960,400,22,GREEN,medium);
            text(c,"THROTTLE",960,476,18,MUTED,normal);
            bar(c,810,496,300,7,pedal,GREEN);
            text(c,Math.round(pedal*100)+" %",960,540,25,WHITE,medium);
        }
        footer(c);
    }

    private void boostDial(Canvas c, float x, float y, float r, float barValue) {
        fill(Color.rgb(15,21,25)); c.drawCircle(x,y,r,paint);
        stroke(Color.rgb(34,44,51),2); c.drawCircle(x,y,r,paint);
        stroke(Color.rgb(83,96,105),1); c.drawCircle(x,y,r-5,paint);
        arc(c,x,y,r-14,135,270,LINE,7);
        float fraction = Math.min(1f, Math.max(0f, barValue));
        arc(c,x,y,r-14,135,270*fraction,BLUE,7);
        // Major ticks at 0, 0.5, 1.0 bar.
        for (int i = 0; i <= 10; i++) {
            float f = i / 10f;
            boolean major = i % 5 == 0;
            float a = (float) Math.toRadians(135 + f * 270);
            float outer = r - 24, inner = outer - (major ? 16 : 8);
            int color = major ? WHITE : MUTED;
            line(c, x + (float) Math.cos(a) * inner, y + (float) Math.sin(a) * inner,
                    x + (float) Math.cos(a) * outer, y + (float) Math.sin(a) * outer, color, major ? 2.5f : 1.2f);
            if (major) {
                String label = i == 0 ? "0" : (i == 5 ? ".5" : "1");
                float tr = r - 52;
                text(c, label, x + (float) Math.cos(a) * tr, y + (float) Math.sin(a) * tr + 8, 18, color, medium);
            }
        }
        text(c,"BOOST",x,y+62,16,MUTED,medium);
        float a = (float) Math.toRadians(135 + 270 * fraction);
        float nx = (float) Math.cos(a), ny = (float) Math.sin(a);
        path.reset();
        path.moveTo(x + nx * (r - 40), y + ny * (r - 40));
        path.lineTo(x - nx * 18 - ny * 4, y - ny * 18 + nx * 4);
        path.lineTo(x - nx * 18 + ny * 4, y - ny * 18 - nx * 4);
        path.close();
        fill(RED); c.drawPath(path, paint);
        fill(Color.rgb(22,30,35)); c.drawCircle(x,y,12,paint);
        stroke(Color.rgb(90,105,113),1.5f); c.drawCircle(x,y,12,paint);
        fill(WHITE); c.drawCircle(x,y,3,paint);
    }

    private void dial(Canvas c,float x,float y,float r,float value,float limit,boolean tach) {
        fill(Color.rgb(15,21,25)); c.drawCircle(x,y,r,paint);
        stroke(Color.rgb(34,44,51),2); c.drawCircle(x,y,r,paint);
        stroke(Color.rgb(83,96,105),1); c.drawCircle(x,y,r-7,paint);
        arc(c,x,y,r-20,135,270,LINE,9);
        if(tach) arc(c,x,y,r-20,135+270*.86f,270*.14f,RED,9);
        float fraction=Math.min(1,value/limit);
        arc(c,x,y,r-20,135,270*fraction,tach&&fraction>=.86f?RED:BLUE,9);
        int steps=tach?Math.round(limit/250):Math.round(limit/5);
        for(int i=0;i<=steps;i++) {
            float f=i/(float)steps;
            boolean major=i%(tach?4:4)==0;
            float a=(float)Math.toRadians(135+f*270);
            float outer=r-36,inner=outer-(major?24:11);
            int color=tach&&f>=.86f?RED:major?WHITE:MUTED;
            line(c,x+(float)Math.cos(a)*inner,y+(float)Math.sin(a)*inner,
                    x+(float)Math.cos(a)*outer,y+(float)Math.sin(a)*outer,color,major?3:1.5f);
            if(major) {
                String label=tach?Integer.toString(i/4):Integer.toString(i*5);
                float tr=r-88;
                text(c,label,x+(float)Math.cos(a)*tr,y+(float)Math.sin(a)*tr+12,34,color,medium);
            }
        }
        // A fixed-position redline label keeps non-integer limits (e.g. 6500) explicit.
        if(tach) text(c,"x1000  /  LIMIT "+Math.round(limit),x,y+220,17,MUTED,normal);
        float a=(float)Math.toRadians(135+270*fraction),nx=(float)Math.cos(a),ny=(float)Math.sin(a);
        path.reset(); path.moveTo(x+nx*(r-65),y+ny*(r-65));
        path.lineTo(x-nx*32-ny*6,y-ny*32+nx*6);
        path.lineTo(x-nx*32+ny*6,y-ny*32-nx*6);path.close();fill(RED);c.drawPath(path,paint);
        fill(Color.rgb(22,30,35));c.drawCircle(x,y,20,paint);
        stroke(Color.rgb(90,105,113),2);c.drawCircle(x,y,20,paint);
        fill(WHITE);c.drawCircle(x,y,4,paint);
    }

    private void digital(Canvas c) {
        textLeft(c,"ENGINE RPM",132,58,20,MUTED,normal);
        textLeft(c,Integer.toString(Math.round(shownRpm/10)*10),132,111,46,WHITE,digits);
        text(c,"GEAR",1740,57,20,MUTED,normal);
        text(c,gear,1740,151,92,WHITE,digits);
        line(c,1634,35,1634,167,LINE,2);
        float left=350,width=1215,part=width/48f;
        for(int i=0;i<48;i++) {
            float f=(i+1)/48f;
            int color=f>=.86f?RED:f>.70f?Color.rgb(239,196,104):BLUE;
            if(f>Math.max(sweep,shownRpm/maximum))color=f>=.86f?Color.rgb(79,35,36):Color.rgb(29,43,50);
            float x=left+i*part,h=40+i*.75f;
            fill(color);path.reset();path.moveTo(x,139);path.lineTo(x+part-5,139);
            path.lineTo(x+part+6,139-h);path.lineTo(x+11,139-h);path.close();c.drawPath(path,paint);
        }
        for(int i=0;i<=maximum/1000;i++)text(c,Integer.toString(i),left+width*i*1000/maximum,177,21,MUTED,medium);
        line(c,132,207,1788,207,LINE,1);
        float speedY = 443;
        float engineY = 292;
        float modeY = 331;
        float throttleLabelY = 292;
        float throttleValueY = 350;
        float throttleBarY = 374;
        if (showBoost) {
            // Slim boost line under the RPM strip — only when turbo is on.
            textLeft(c,"BOOST",132,236,18,MUTED,normal);
            float barLeft = 280, barWidth = 1200;
            bar(c, barLeft, 228, barWidth, 7, shownBoost, BLUE);
            text(c,"0", barLeft, 258, 16, MUTED, medium);
            text(c,".5", barLeft + barWidth * 0.5f, 258, 16, MUTED, medium);
            text(c,"1.0", barLeft + barWidth, 258, 16, MUTED, medium);
            paint.setTextAlign(Paint.Align.RIGHT);
            label(c, String.format(java.util.Locale.US, "%.2f BAR", shownBoost), 1788, 236, 22, WHITE, digits);
            engineY = 312;
            modeY = 350;
            throttleLabelY = 312;
            throttleValueY = 368;
            throttleBarY = 392;
            speedY = 460;
        }
        text(c,Integer.toString(Math.round(displaySpeed(speed))),960,speedY,236,WHITE,digits);
        text(c,mph ? "mph" : "km/h",960,speedY+47,30,MUTED,normal);
        textLeft(c,engine.toUpperCase(java.util.Locale.US),132,engineY,25,WHITE,medium);
        textLeft(c,mode,132,modeY,21,GREEN,medium);
        textLeft(c,"THROTTLE",1500,throttleLabelY,19,MUTED,normal);
        textLeft(c,Math.round(pedal*100)+" %",1500,throttleValueY,44,WHITE,digits);
        bar(c,1500,throttleBarY,288,8,pedal,GREEN);
        text(c,Math.round(maximum)+" RPM LIMIT",960,554,19,rpm>=maximum*.86f?RED:MUTED,normal);
        footer(c);
    }
    private void footer(Canvas c) {
        line(c,132,597,1788,597,LINE,1);
        textLeft(c,"MG4 EXHAUST",132,627,18,MUTED,medium);
        text(c,style==CLASSIC?"CLASSIC INSTRUMENTS":"DIGITAL INSTRUMENTS",960,627,16,MUTED,normal);
        paint.setTextAlign(Paint.Align.RIGHT); label(c,"LIVE",1788,627,18,GREEN,medium);
    }
    private void bar(Canvas c,float x,float y,float w,float h,float amount,int color) {
        fill(LINE);c.drawRect(x,y,x+w,y+h,paint);fill(color);c.drawRect(x,y,x+w*Math.max(0,Math.min(1,amount)),y+h,paint);
    }
    private void fill(int color){paint.setStyle(Paint.Style.FILL);paint.setColor(color);paint.setShader(null);}
    private void stroke(int color,float width){paint.setStyle(Paint.Style.STROKE);paint.setColor(color);paint.setStrokeWidth(width);paint.setStrokeCap(Paint.Cap.BUTT);}
    private void line(Canvas c,float x,float y,float x2,float y2,int color,float width){stroke(color,width);c.drawLine(x,y,x2,y2,paint);}
    private void arc(Canvas c,float x,float y,float r,float start,float sweep,int color,float width){stroke(color,width);rect.set(x-r,y-r,x+r,y+r);c.drawArc(rect,start,sweep,false,paint);}
    private void text(Canvas c,String value,float x,float y,float size,int color,Typeface face){paint.setTextAlign(Paint.Align.CENTER);label(c,value,x,y,size,color,face);}
    private void textLeft(Canvas c,String value,float x,float y,float size,int color,Typeface face){paint.setTextAlign(Paint.Align.LEFT);label(c,value,x,y,size,color,face);}
    private void label(Canvas c,String value,float x,float y,float size,int color,Typeface face){fill(color);paint.setTextSize(size);paint.setTypeface(face);c.drawText(value,x,y,paint);}
}
