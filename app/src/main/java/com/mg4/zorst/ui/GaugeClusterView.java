package com.mg4.zorst.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import com.mg4.zorst.R;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Instrument canvas, composed in a fixed 1920 x 720 design space. */
public final class GaugeClusterView extends View {
    public static final int CLASSIC = 0, DIGITAL = 1, FUTURISTIC = 2;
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
    public void setStyle(int value) {
        int next = value == DIGITAL || value == FUTURISTIC ? value : CLASSIC;
        if (next != style) face = null;
        style = next;
        invalidate();
    }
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
        if (style == FUTURISTIC && speed > 0) {
            // Six metres per stripe, easing into the faster highway perspective.
            float u = clamp((speed - 25) / 75);
            road = (road + dt * speed / 21.6f * (1 + u*u*(3 - 2*u))) % 1;
        }
        canvas.drawColor(0xff080c0f);
        float scale = Math.min(getWidth()/1920f, getHeight()/720f);
        canvas.save();
        canvas.translate((getWidth()-1920*scale)/2,(getHeight()-720*scale)/2);
        canvas.scale(scale,scale);
        if (style == FUTURISTIC && intro < .45f) {
            float half = 960 * (float)Math.sin(intro / .45 * Math.PI / 2);
            canvas.clipRect(960-half, 0, 960+half, 720);
        }
        if (face == null) {
            int id = style == CLASSIC ? R.drawable.cluster_classic :
                    style == DIGITAL ? R.drawable.cluster_digital : R.drawable.cluster_future;
            face = BitmapFactory.decodeResource(getResources(), id);
        }
        canvas.drawBitmap(face, 0, 0, null);
        if (style == CLASSIC) classic(canvas);
        else if (style == DIGITAL) digital(canvas);
        else future(canvas);
        float warning = Math.min(1, (shownRpm / maximum - .86f) / .12f);
        if (warning > 0) {
            for (int i=0; i<6; i++) {
                fill(Color.argb((int)(warning*(6-i)*6),255,48,52));
                canvas.drawRect(0,0,1920,3+i*3,paint);
            }
        }
        canvas.restore();
        if (intro < 1 || (style == FUTURISTIC && speed > 0) || Math.abs(pedal-shownPedal)>.002f
                || Math.abs(rpm-shownRpm)>1 || Math.abs(speed-shownSpeed)>0.1f
                || (showBoost && Math.abs(boost-shownBoost)>0.002f)) {
            postInvalidateOnAnimation();
        }
    }

    private Bitmap face;
    private float battery = -1, power;
    private static final int ICE = 0xff76f5ff, AZURE = 0xff298eff;
    private final LinearGradient wing = gradient(215,424,0xffafffff,0xff22dcff,0xff126bff);
    private final LinearGradient revBand = gradient(90,175,0xffcdffff,0xff4adcf9,0xff1083ab);
    private final LinearGradient cap = gradient(-32,32,0xffb4c0c8,0xff404e59,0xff111920);

    private static LinearGradient gradient(int top,int bottom,int a,int b,int d) {
        return new LinearGradient(0,top,0,bottom,new int[]{a,b,d},null,Shader.TileMode.CLAMP);
    }

    public void setEnergy(float percent, float signedPower) {
        battery = percent >= 0 && percent <= 100 ? percent / 100 : -1;
        power = clamp(Math.abs(signedPower)) * Math.signum(signedPower);
    }

    private static float clamp(float n) { return Math.min(1,finite(n)); }
    private float swept(float n) { return n + (1-n)*sweep; }
    private String unit() { return mph ? "mph" : "km/h"; }
    private String velocity() { return Integer.toString(Math.round(displaySpeed(speed))); }
    private String revs() { return Integer.toString(Math.round(shownRpm/10)*10); }
    private String percent(float v) { return v < 0 ? "--%" : Math.round(v*100)+"%"; }
    private int chargeColor() { return battery<0 ? MUTED : battery<.15f ? RED : battery<.3f ? 0xffffba45 : GREEN; }
    private String auxName() { return showBoost ? "BOOST" : power<0 ? "REGEN" : "POWER"; }
    private String auxUnit() { return showBoost ? "bar" : "%"; }
    private float aux() { return showBoost ? shownBoost : Math.abs(power); }
    private String auxValue() {
        int n = Math.round(100*aux());
        if (!showBoost) return Integer.toString(n);
        return n==100 ? "1.00" : (n<10 ? "0.0" : "0.") + n;
    }

    private void fill(int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    private void label(Canvas c,String value,float x,float y,float size,int color,float width) {
        fill(color);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        float w = paint.measureText(value);
        if (w>width) paint.setTextSize(size*width/w);
        c.drawText(value,x,y+paint.getTextSize()*.355f,paint);
    }

    private void line(Canvas c,float x,float y,float u,float v,int color,float width) {
        fill(color);
        paint.setStrokeWidth(width);
        c.drawLine(x,y,u,v,paint);
    }

    private void quad(Canvas c,float x,float y,float a,float b,float u,float v,float h,float k,int color) {
        fill(color);
        path.rewind();
        path.moveTo(x,y); path.lineTo(a,b); path.lineTo(u,v); path.lineTo(h,k); path.close();
        c.drawPath(path,paint);
    }

    private void arc(Canvas c,float radius,float start,float span,int color,float width) {
        rect.set(-radius,-radius,radius,radius);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color);
        paint.setStrokeWidth(width);
        c.drawArc(rect,start,span,false,paint);
    }

    private void hand(Canvas c,float degrees,boolean small) {
        c.save();
        c.rotate(degrees);
        int len = small ? 86 : 191, w = small ? 4 : 7;
        quad(c,-len/5,-w,len,-1,len,1,-len/5,w,0xffff3020);
        line(c,0,-w*.56f,len,0,0xffffad93,small?1:2);
        c.restore();
        int r = small ? 15 : 32;
        fill(Color.BLACK);
        c.drawCircle(0,0,r+2,paint);
        paint.setShader(cap);
        fill(WHITE);
        c.drawCircle(0,0,r,paint);
        paint.setShader(null);
        fill(0xff10151a);
        c.drawCircle(0,0,r-3,paint);
    }

    private int rpmSteps() {
        return (int)Math.ceil(maximum / (maximum>10000 ? 2000f : 1000f));
    }

    private String rpmTick(int i,int steps) {
        int n = Math.round(i*maximum/(steps*100f));
        return n%10==0 ? Integer.toString(n/10) : n/10+"."+n%10;
    }

    private void dial(Canvas c,boolean tach) {
        c.save();
        c.translate(tach ? 1555 : 365,360);
        float value = swept(clamp(tach ? shownRpm/maximum : displaySpeed(shownSpeed)/(mph?160:240)));
        arc(c,292,135,270,LINE,5);
        arc(c,292,135,270*value,0x352dbdff,14);
        arc(c,292,135,270*value,BLUE,5);
        if (tach) arc(c,289,366,39,RED,11);
        int steps = tach ? rpmSteps() : mph ? 8 : 12;
        for (int i=0;i<=steps*5;i++) {
            float t = i/(steps*5f);
            double angle = Math.toRadians(135+270*t);
            float x = (float)Math.cos(angle), y = (float)Math.sin(angle);
            boolean major = i%5==0;
            int ink = tach && t>=.855f ? RED : major ? WHITE : MUTED;
            int r = major ? 248 : 264;
            line(c,x*277,y*277,x*r,y*r,ink,major?4:2);
            if (major) label(c,tach ? rpmTick(i/5,steps) : Integer.toString(i*4),
                    x*215,y*215,tach?43:35,ink,69);
        }
        arc(c,180,135,270,0xff263139,1);
        hand(c,135+270*value,false);
        label(c,tach?revs():velocity(),0,106,68,tach && shownRpm>=maximum*.86f ? RED : WHITE,217);
        label(c,tach?"RPM":unit(),0,166,21,MUTED,125);
        label(c,tach?"x 1000":"MG4 EXHAUST",0,221,17,MUTED,149);
        c.restore();
    }

    private void mini(Canvas c,boolean soc) {
        c.save();
        c.translate(soc?823:1097,460);
        int color = soc ? chargeColor() : BLUE;
        float n = soc ? battery : aux();
        arc(c,99,180,180,LINE,4);
        if (n>=0) arc(c,99,180,180*swept(n),color,4);
        if (soc) arc(c,99,180,27,RED,5);
        for (int i=0;i<=16;i++) {
            double a = Math.PI*(1+i/16.);
            float x = (float)Math.cos(a), y = (float)Math.sin(a);
            boolean major = i%4==0;
            int r = major ? 77 : 85;
            line(c,x*92,y*92,x*r,y*r,soc && i<3 ? RED : major ? WHITE : MUTED,major?3:1.4f);
        }
        label(c,soc?"E":"0",-83,16,18,soc?RED:WHITE,34);
        label(c,soc?"F":showBoost?"1":"100",83,16,18,WHITE,34);
        label(c,soc?"1/2":showBoost?"0.5":"50",0,-60,17,MUTED,60);
        if (n>=0) hand(c,180+180*swept(n),true);
        label(c,soc?percent(n):auxValue(),0,39,28,WHITE,125);
        label(c,soc?"BATTERY":auxName()+"  "+auxUnit(),0,68,15,color,130);
        c.restore();
    }

    private void transmission(Canvas c,boolean vertical) {
        String active = "PRN".contains(gear) ? gear : "D";
        for (int i=0;i<4;i++) {
            String letter = "PRND".substring(i,i+1);
            boolean selected = letter.equals(active);
            int x = vertical?453:792+27*i, y = vertical?324+51*i:228;
            if (vertical && selected) {
                fill(GREEN);
                c.drawRoundRect(x-28,y-21,x+28,y+21,5,5,paint);
            }
            label(c,letter,x,y,vertical?27:22,selected?(vertical?0xff081916:GREEN):MUTED,27);
        }
    }

    private void classic(Canvas c) {
        dial(c,false);
        dial(c,true);
        label(c,engine,960,137,27,WHITE,369);
        label(c,"GEAR",960,188,16,MUTED,70);
        label(c,gear,960,246,87,WHITE,96);
        label(c,mode,1079,205,19,GREEN,140);
        transmission(c,false);
        for (int i=0;i<3;i++) line(c,1049+i*17,249,1062+i*17,228,GREEN,9);
        mini(c,true);
        mini(c,false);
        label(c,"THROTTLE",804,617,17,MUTED,110);
        label(c,percent(shownPedal),1143,617,18,WHITE,70);
        for (int i=0;i<40;i++) line(c,767+10*i,650,770+10*i,640,i<Math.round(shownPedal*40)?GREEN:LINE,7);
    }

    private void meter(Canvas c,int x,int y,int width,float value,int color) {
        int count = width<200 ? 20 : 40;
        float step = width/(float)count;
        for (int i=0;i<count;i++) {
            float p = x+i*step;
            quad(c,p,y+26,p+6,y,p+step+3,y,p+step-3,y+26,i<Math.round(count*value)?color:LINE);
        }
    }

    private float curve(float x) {
        float u = (x-960)/740;
        return 77+57*u*u;
    }

    private void ribbon(Canvas c,boolean curved) {
        int count = curved ? 98 : 70;
        float level = swept(clamp(shownRpm/maximum));
        for (int i=0;i<count;i++) {
            boolean hot = i>=count*6/7;
            boolean lit = i<Math.round(count*level);
            int color = hot ? (lit ? 0xffff584b : 0xffb42c37) : lit ? ICE : curved ? 0xff1e426c : LINE;
            if (curved) {
                int x = 222+15*i;
                float y = curve(x), end = curve(x+12);
                quad(c,x,y,x+12,end,x+12,end+30,x,y+30,color);
            } else {
                float x = 389+20*i, y = 137-.94f*i, dx = (173-y)*.21f;
                if (lit && !hot) paint.setShader(revBand);
                quad(c,x,173,x+17,173,x+17+dx,y,x+dx,y,color);
                paint.setShader(null);
            }
        }
        int steps = rpmSteps();
        for (int i=0;i<=steps;i++) {
            float t = i/(float)steps;
            float x = curved ? 222+1470*t : 389+1400*t;
            label(c,rpmTick(i,steps),x,curved?curve(x)+58:205,curved?24:27,t>=.855f?RED:WHITE,85);
        }
    }

    private void digital(Canvas c) {
        ribbon(c,false);
        label(c,"ENGINE RPM",232,103,24,MUTED,225);
        label(c,revs(),232,165,72,WHITE,240);
        label(c,velocity(),960,381,287,WHITE,626);
        label(c,unit(),960,521,31,MUTED,160);
        label(c,"GEAR",281,313,22,MUTED,135);
        label(c,gear,281,422,168,WHITE,167);
        transmission(c,true);
        label(c,auxName(),1558,310,23,MUTED,320);
        label(c,auxValue(),1540,395,100,WHITE,233);
        label(c,auxUnit(),1696,416,25,BLUE,65);
        meter(c,1393,465,340,aux(),BLUE);
        label(c,"BATTERY",259,609,22,MUTED,129);
        meter(c,331,596,320,battery,chargeColor());
        label(c,percent(battery),711,609,31,WHITE,102);
        label(c,engine,866,609,27,WHITE,166);
        label(c,mode,1059,609,27,GREEN,170);
        label(c,"THROTTLE",1265,609,22,MUTED,152);
        meter(c,1352,596,290,shownPedal,GREEN);
        label(c,percent(shownPedal),1700,609,31,WHITE,101);
    }

    private float roadY(float depth) { return 430+320/(1+depth*.54f); }

    private void highway(Canvas c) {
        c.save();
        // Clip the moving grid behind the sill and the two lower readouts.
        path.rewind();
        path.moveTo(48,444); path.lineTo(1872,444); path.lineTo(1872,542);
        path.lineTo(1828,587); path.lineTo(1380,587); path.lineTo(1299,673);
        path.lineTo(621,673); path.lineTo(540,587); path.lineTo(92,587); path.lineTo(48,542);
        path.close();
        c.clipPath(path);
        for (int side=-1;side<=1;side+=2) {
            for (int j=0;j<42;j++) {
                float y = roadY(j+1-road);
                float edge = side*(y-411)*1.51f;
                line(c,960+edge,y,960+960*side,y,0xff19569d,1);
                float far = roadY(j+.46f-road);
                if (far>674 || j==0) continue;
                float near = roadY(j-road);
                float u = (near-411)*1.51f*side, v = (far-411)*1.51f*side;
                for (int lane=0;lane<2;lane++) {
                    float k = lane==0 ? 1.12f : 1.85f;
                    quad(c,960+u*k,near,960+v*k,far,960+v*(k+.046f),far,960+u*(k+.046f),near,
                            lane==0?ICE:AZURE);
                }
            }
        }
        c.restore();
    }

    private void future(Canvas c) {
        highway(c);
        ribbon(c,true);
        label(c,revs()+" RPM",960,181,29,ICE,410);
        label(c,velocity(),960,300,194,WHITE,600);
        label(c,unit(),960,401,29,WHITE,170);
        for (int side=-1;side<=1;side+=2) {
            c.save();
            c.translate(960,0);
            c.scale(side,1);
            float level = swept(side<0 ? shownPedal : aux());
            for (int i=0;i<26;i++) {
                float y = 414-7.45f*i, x = 345+(414-y)*.59f;
                boolean lit = i<Math.round(26*level);
                if (lit) paint.setShader(wing);
                quad(c,x,y,x+65,y,x+68,y-5,x+3,y-5,lit?WHITE:0xff254566);
                paint.setShader(null);
            }
            c.restore();
        }
        label(c,"THROTTLE",252,265,24,ICE,220);
        label(c,Integer.toString(Math.round(shownPedal*100)),252,336,91,WHITE,214);
        label(c,"%",252,395,24,MUTED,80);
        label(c,auxName(),1668,265,24,ICE,220);
        label(c,auxValue(),1668,336,84,WHITE,218);
        label(c,auxUnit(),1668,395,24,MUTED,80);
        label(c,"BATTERY",237,632,21,WHITE,120);
        meter(c,304,620,155,battery,battery>=.3f?ICE:chargeColor());
        label(c,percent(battery),512,632,29,WHITE,92);
        label(c,engine,1448,632,27,WHITE,148);
        label(c,mode,1635,632,25,ICE,172);
        label(c,gear,960,538,99,WHITE,175);
        label(c,"GEAR",960,604,21,ICE,130);
    }
}
