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
    public static final int CLASSIC = 0, DIGITAL = 1, FUTURISTIC = 2, CLASSIC_WHITE = 3;
    private long introStart;
    private float intro = 1, sweep, road, shownPedal;
    private float frameSeconds = 1f / 60, speedScale = 1;

    public void startSequence() {
        lastFrame = 0;
        introStart = speed == 0 && android.animation.ValueAnimator.areAnimatorsEnabled()
                ? android.os.SystemClock.uptimeMillis() : 0;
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

    public void setSpeedCorrection(int halfPercent) {
        speedScale = 1 + Math.max(0, Math.min(10, halfPercent)) * .005f;
        invalidate();
    }

    private float displaySpeed(float kmh) {
        return kmh * speedScale / (mph ? 1.609344f : 1);
    }
    private String gear = "P", engine = "Inline 4", mode = "NORMAL";
    private long lastFrame;

    public GaugeClusterView(Context context) { super(context); }
    public void setStyle(int value) {
        int next = value == DIGITAL || value == FUTURISTIC || value == CLASSIC_WHITE ? value : CLASSIC;
        if (next != style) face = revLit = wingLit = null;
        style = next;
        boolean white = style == CLASSIC_WHITE;
        ink = white ? 0xff14181c : WHITE;
        soft = white ? 0xff39424a : SOFT;
        faint = white ? 0xff4d5760 : MUTED;
        rail = white ? 0xffb9bdbf : LINE;
        blue = white ? 0xff0a6496 : BLUE;
        green = white ? 0xff08714c : GREEN;
        red = white ? 0xffc81a16 : RED;
        invalidate();
    }
    public int getStyle() { return style; }
    private boolean classic() { return style == CLASSIC || style == CLASSIC_WHITE; }
    // Marks and text that sit on the dial faces. White dials need dark ink.
    private int ink = WHITE, soft = 0xffa9b6bf, faint = MUTED, rail = LINE, blue = BLUE, green = GREEN, red = RED;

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
        if (showBoost) desc += ", boost " + decimalBar(Math.round(100*this.boost)) + " bar";
        setContentDescription(desc);
        if (isShown()) postInvalidateOnAnimation();
    }
    private static float finite(float value) { return Float.isNaN(value) || Float.isInfinite(value) ? 0 : Math.max(0,value); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // Use the display frame timestamp, not when a busy UI thread reached onDraw.
        long now = getDrawingTime();
        boolean reset = lastFrame == 0 || now-lastFrame > 1000;
        float dt = reset ? 0 : Math.max(0, now-lastFrame) * .001f;
        lastFrame = now;
        if (speed > 0 && introStart != 0) {
            introStart = 0;
            reset = true;
        }
        intro = introStart == 0 ? 1 : clamp((now-introStart)/1200f);
        if (intro == 1) introStart = 0;
        sweep = intro == 1 ? 0 : .5f - .5f*(float)Math.cos(2*Math.PI*intro);
        float k = reset ? 1 : 1 - (float)Math.exp(-dt/.085f);
        shownRpm += (rpm-shownRpm)*k; shownSpeed += (speed-shownSpeed)*k;
        shownBoost += (boost-shownBoost)*k;
        shownPedal += (pedal-shownPedal)*k;
        shownPower += (power-shownPower)*k;
        holdPeaks(dt, reset);
        if (style == FUTURISTIC && speed > 0) {
            // Six metres per stripe, easing into the faster highway perspective.
            float u = clamp((shownSpeed - 25) / 75);
            float rate = shownSpeed / 21.6f * (1 + u*u*(3 - 2*u));
            // Avoid wagon-wheel reversal: keep at least four frames per stripe
            // on slower hardware and never skip half a stripe after a stall.
            if (dt > 0) {
                frameSeconds += .15f * (Math.min(.5f,dt) - frameSeconds);
                float step = dt * Math.min(rate, .25f / frameSeconds);
                road = (road + Math.min(.30f,step)) % 1;
            }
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
        prepareFace();
        canvas.drawBitmap(face, 0, 0, null);
        if (classic()) classic(canvas);
        else if (style == DIGITAL) digital(canvas);
        else future(canvas);
        if (launchReady) {
            fill(0xff0b2821);
            canvas.drawRoundRect(779, 12, 1141, 66, 12, 12, paint);
            label(canvas, "LAUNCH READY", 960, 40, 29, GREEN, 340);
        }
        if (traceSample != loggedSample && com.mg4.zorst.diagnostics.DiagnosticLogger.isVerbose()) {
            loggedSample = traceSample;
            com.mg4.zorst.diagnostics.DiagnosticLogger.lastGauge = auxName() + ":" + auxValue()
                    + auxUnit() + " frameInputPct=" + Math.round(power * 100)
                    + " frameSampleMs=" + traceSample + " drawnMs=" + android.os.SystemClock.elapsedRealtime();
        }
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
                || (showBoost ? Math.abs(boost-shownBoost) : Math.abs(power-shownPower))>0.002f
                || peakUp > Math.max(0, live())+.002f || peakDown < Math.min(0, live())-.002f) {
            postInvalidateOnAnimation();
        }
    }

    private Bitmap face;
    private int faceMaximum;
    private boolean faceMph, faceBoost;

    /** Marks that only change with a setting are drawn into the artwork once, not on every frame. */
    private void prepareFace() {
        if (face != null && faceMaximum == maximum && faceMph == mph && faceBoost == showBoost) return;
        faceMaximum = maximum;
        faceMph = mph;
        faceBoost = showBoost;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inMutable = true;
        options.inScaled = false;
        face = style == CLASSIC_WHITE ? TouchPanel.load("classic_white.webp", true) : BitmapFactory.decodeResource(getResources(), style == CLASSIC ? R.drawable.cluster_classic :
                style == DIGITAL ? R.drawable.cluster_digital : R.drawable.cluster_future, options);
        Canvas c = new Canvas(face);
        if (classic()) classicMarks(c);
        else if (style == DIGITAL) digitalMarks(c);
        else futureMarks(c);
    }

    private float battery = -1, power;
    private long traceSample, loggedSample;
    private boolean launchReady;
    public void setLaunchReady(boolean ready) { launchReady = ready; }
    public void setSampleTime(long sample) { traceSample = sample; }
    private boolean regenerating() { return !showBoost && Math.round(100*shownPower) < 0; }

    // Signed power, or boost. The white trace holds each side's peak, then falls back.
    private static final int AMBER = 0xffffb84d;
    private float shownPower, peakUp, peakDown, heldUp, heldDown;
    private boolean peakBoost;
    private float live() { return showBoost ? shownBoost : shownPower; }

    private void holdPeaks(float dt, boolean reset) {
        if (reset || peakBoost != showBoost) {
            peakBoost = showBoost;
            peakUp = peakDown = 0;
        }
        float now = live();
        heldUp += dt;
        heldDown += dt;
        if (now >= peakUp) { peakUp = now; heldUp = 0; }
        else if (heldUp > 1.6f) peakUp = Math.max(Math.max(0, now), peakUp - .7f*dt);
        if (now <= peakDown) { peakDown = now; heldDown = 0; }
        else if (heldDown > 1.6f) peakDown = Math.min(Math.min(0, now), peakDown + .7f*dt);
    }
    private final Paint barPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint greenBars = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint amberBars = new Paint(Paint.FILTER_BITMAP_FLAG);
    {
        amberBars.setColorFilter(new android.graphics.PorterDuffColorFilter(AMBER,
                android.graphics.PorterDuff.Mode.SRC_IN));
        greenBars.setColorFilter(new android.graphics.PorterDuffColorFilter(GREEN,
                android.graphics.PorterDuff.Mode.SRC_IN));
    }
    private static final int ICE = 0xff76f5ff, AZURE = 0xff298eff;
    private static final int SOFT = 0xffa9b6bf, REV_RED = 0xffff584b;
    private final LinearGradient wing = gradient(224,414,0xffafffff,0xff22dcff,0xff126bff);
    private final LinearGradient revBand = new LinearGradient(104,0,1600,0,
            new int[]{0xff1f8fc4,0xff5fcfed,0xffe9faff},null,Shader.TileMode.CLAMP);
    private final LinearGradient cap = gradient(-33,33,0xffdbe3e8,0xff4b5963,0xff1a242c);
    private final LinearGradient hub = gradient(-29,29,0xff262e35,0xff1a2127,0xff0b0f13);

    private static LinearGradient gradient(int top,int bottom,int a,int b,int d) {
        return new LinearGradient(0,top,0,bottom,new int[]{a,b,d},null,Shader.TileMode.CLAMP);
    }

    public void setEnergy(float percent, float signedPower) {
        battery = percent >= 0 && percent <= 100 ? percent / 100 : -1;
        power = signedPower < 0 ? -clamp(-signedPower) : clamp(signedPower);
    }

    private static float clamp(float n) { return Math.min(1,finite(n)); }
    private float swept(float n) { return n + (1-n)*sweep; }
    private String unit() { return mph ? "mph" : "km/h"; }
    private String velocity() { return Integer.toString(Math.round(displaySpeed(speed))); }
    private String revs() { return Integer.toString(Math.round(shownRpm/10)*10); }
    private String percent(float v) { return v < 0 ? "--%" : Math.round(v*100)+"%"; }
    private int chargeColor() { return battery<0 ? MUTED : battery<.15f ? RED : battery<.3f ? 0xffffba45 : GREEN; }
    private String auxName() { return showBoost ? "BOOST" : regenerating() ? "REGEN" : "POWER"; }
    private String auxUnit() { return showBoost ? "bar" : "%"; }
    private float aux() { return Math.abs(live()); }
    private String auxValue() {
        int n = Math.round(100*aux());
        return showBoost ? decimalBar(n) : Integer.toString(n);
    }
    private String decimalBar(int n) {
        return n==100 ? "1.00" : (n<10 ? "0.0" : "0.") + n;
    }

    private void fill(int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    private void label(Canvas c,String value,float x,float y,float size,int color,float width) {
        label(c,value,x,y,size,color,width,Paint.Align.CENTER);
    }

    private void label(Canvas c,String value,float x,float y,float size,int color,float width,Paint.Align align) {
        fill(color);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(align);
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

    /** Scale about a gauge's own centre, or about the middle of the screen. */
    private static void place(Canvas c,float x,float y,float scale) {
        c.save();
        c.translate(x,y);
        c.scale(scale,scale);
    }

    private static void screen(Canvas c,float centre,float scale) {
        place(c,960*(1-scale),centre-360*scale,scale);
    }

    /** A row of slanted segments. Lean is the sideways shift per pixel of height. */
    private void slats(Canvas c,float x,float step,int from,int to,float bottom,float height,float width,
                       float lean,int color) {
        for (int i=from;i<to;i++) {
            float left = x+i*step, h = height > 0 ? height : revHeight(i), shift = h*lean;
            quad(c,left,bottom,left+shift,bottom-h,left+shift+width,bottom-h,left+width,bottom,color);
        }
    }

    private static float revHeight(int i) { return 36+58*(float)Math.pow(i/83f,1.6); }

    private int rpmSteps() {
        return (int)Math.ceil(maximum / (maximum>10000 ? 2000f : 1000f));
    }

    private String rpmTick(int i,int steps) {
        int n = Math.round(i*maximum/(steps*100f));
        return n%10==0 ? Integer.toString(n/10) : n/10+"."+n%10;
    }

    // Classic: gauges keep their places at 365, 823, 1097 and 1555.
    private static final float BIG = .90f, SMALL = .86f;

    private void hand(Canvas c,float degrees,boolean small) {
        int len = small ? 87 : 193, tail = small ? 0 : 62;
        float w = small ? 4.4f : 8.5f;
        if (!small) {
            c.save();
            c.translate(5,9);
            c.rotate(degrees);
            quad(c,-tail,-w,len,-1.5f,len,1.5f,-tail,w,style == CLASSIC_WHITE ? 0x38000000 : 0x73000000);
            c.restore();
        }
        c.save();
        c.rotate(degrees);
        quad(c,-tail,-w,len,-1,len,1,-tail,w,0xffff3020);
        line(c,0,-w*.5f,len,-.5f,0xffffad93,small?1.1f:2);
        c.restore();
        c.save();
        if (small) c.scale(.45f,.45f);
        fill(Color.BLACK);
        c.drawCircle(0,0,36,paint);
        paint.setShader(cap);
        fill(WHITE);
        c.drawCircle(0,0,33,paint);
        paint.setShader(hub);
        c.drawCircle(0,0,29,paint);
        paint.setShader(null);
        c.restore();
    }

    private void dialMarks(Canvas c,boolean tach) {
        place(c,tach ? 1555 : 365,360,BIG);
        arc(c,292,135,270,rail,5);
        if (tach) arc(c,289,366.4f,38.6f,red,11);
        int steps = tach ? rpmSteps() : mph ? 8 : 12;
        for (int i=0;i<=steps*5;i++) {
            float t = i/(steps*5f);
            double angle = Math.toRadians(135+270*t);
            float x = (float)Math.cos(angle), y = (float)Math.sin(angle);
            boolean major = i%5==0;
            int color = tach && t>=.855f ? red : major ? ink : faint;
            int r = major ? 246 : 263;
            line(c,x*277,y*277,x*r,y*r,color,major?5:2.4f);
            if (major) label(c,tach ? rpmTick(i/5,steps) : Integer.toString(i*4),
                    x*212,y*212,tach?50:38,color,72);
        }
        arc(c,176,135,270,style == CLASSIC_WHITE ? 0xffc3c6c6 : 0xff263139,1.5f);
        label(c,tach?"RPM":unit(),0,168,27,soft,125);
        label(c,tach?"x 1000":"MG4 EXHAUST",0,221,20,faint,149);
        c.restore();
    }

    private void smallMarks(Canvas c,boolean aux) {
        place(c,aux ? 1097 : 823,460,SMALL);
        arc(c,99,180,180,rail,5);
        if (!aux) arc(c,99,180,27,red,6);
        for (int i=0;i<=16;i++) {
            double a = Math.PI*(1+i/16.);
            float x = (float)Math.cos(a), y = (float)Math.sin(a);
            boolean major = i%4==0;
            int r = major ? 76 : 84;
            line(c,x*92,y*92,x*r,y*r,major ? ink : faint,major?3.4f:1.6f);
        }
        label(c,!aux?"E":showBoost?"0":"100",-80,19,21,aux?ink:red,40);
        label(c,!aux?"F":showBoost?"1":"100",80,19,21,ink,40);
        label(c,!aux?"1/2":showBoost?"0.5":"0",0,-58,20,aux && !showBoost?ink:faint,60);
        c.restore();
    }

    private void classicMarks(Canvas c) {
        dialMarks(c,false);
        dialMarks(c,true);
        smallMarks(c,false);
        smallMarks(c,true);
        label(c,"THROTTLE",762,619,26,SOFT,200,Paint.Align.LEFT);
        slats(c,762,10,0,39,658,17,6.4f,.18f,LINE);
    }

    private void dial(Canvas c,boolean tach) {
        place(c,tach ? 1555 : 365,360,BIG);
        float value = swept(clamp(tach ? shownRpm/maximum : displaySpeed(shownSpeed)/(mph?160:240)));
        // The red band already marks the top of the rev counter.
        float lit = 270*(tach ? Math.min(.857f,value) : value);
        arc(c,292,135,lit,blue & 0xffffff | 0x29000000,20);
        arc(c,292,135,lit,blue,7);
        if (lit > 7 && lit == 270*value) arc(c,292,128+lit,7,style == CLASSIC_WHITE ? blue : 0xffd8f6ff,7);
        label(c,tach?revs():velocity(),0,104,78,tach && shownRpm>=maximum*.86f ? red : ink,184);
        hand(c,135+270*value,false);
        c.restore();
    }

    private int faceCharge() {
        return battery<0 ? faint : battery<.15f ? red : battery<.3f ? style == CLASSIC_WHITE ? 0xff925000 : 0xffffba45 : green;
    }

    private void batteryDial(Canvas c) {
        place(c,823,460,SMALL);
        float sweepTo = battery < 0 ? 0 : 180*swept(battery);
        if (sweepTo > 27) arc(c,99,207,sweepTo-27,faceCharge(),5);
        if (battery >= 0) hand(c,180+sweepTo,true);
        label(c,percent(battery),0,42,37,ink,125);
        label(c,"BATTERY",0,76,20,faceCharge(),130);
        c.restore();
    }

    /** Power runs right from twelve o'clock and regen left. Boost keeps its full left-to-right scale. */
    private void powerDial(Canvas c) {
        place(c,1097,460,SMALL);
        float home = showBoost ? 180 : 270, span = showBoost ? 180 : 90;
        float value = swept(live()), effort = Math.abs(value);
        int color = value < 0 && regenerating() ? green : blue;
        arc(c,99,home,span*value,(color & 0xffffff) | 0x33000000,11+10*effort);
        arc(c,99,home,span*value,color,5+7*effort);
        if (sweep == 0) {
            trace(c,home,span,peakUp);
            trace(c,home,span,peakDown);
        }
        hand(c,home+span*value,true);
        label(c,auxValue(),0,42,37,ink,125);
        label(c,auxName()+" "+auxUnit(),0,76,20,color,130);
        c.restore();
    }

    private void trace(Canvas c,float home,float span,float peak) {
        if (Math.abs(peak) < .03f) return;
        float from = peak > 0 ? Math.max(0,live()) : Math.min(0,live());
        arc(c,99,home+span*from,span*(peak-from),ink & 0xffffff | 0x8c000000,2.5f);
        arc(c,99,home+span*peak-1.1f,2.2f,ink,14);
    }

    private void transmission(Canvas c,boolean vertical) {
        String active = "PRN".contains(gear) ? gear : "D";
        for (int i=0;i<4;i++) {
            String letter = "PRND".substring(i,i+1);
            boolean selected = letter.equals(active);
            int x = vertical?472:784+31*i, y = vertical?306+62*i:240;
            if (vertical && selected) {
                fill(GREEN);
                c.drawRoundRect(x-36,y-27,x+36,y+27,7,7,paint);
            }
            label(c,letter,x,y,vertical?38:29,selected?(vertical?0xff07130e:GREEN):0xff8a98a2,40);
        }
    }

    private void classic(Canvas c) {
        dial(c,false);
        dial(c,true);
        label(c,engine,960,133,36,WHITE,369);
        label(c,gear,960,240,112,WHITE,112);
        label(c,mode,1086,216,25,GREEN,140);
        transmission(c,false);
        slats(c,1051,22,0,3,266,26,13,.577f,GREEN);
        batteryDial(c);
        powerDial(c);
        label(c,percent(shownPedal),1158,619,28,WHITE,90,Paint.Align.RIGHT);
        slats(c,762,10,0,Math.round(shownPedal*39),658,17,6.4f,.18f,GREEN);
    }

    // Digital: carbon and brushed metal, drawn inside the frame at 92 per cent.
    private void digitalMarks(Canvas c) {
        screen(c,361,.92f);
        slats(c,104,20.4f,0,72,156,0,14,.2f,0xff2b363f);
        slats(c,104,20.4f,72,84,156,0,14,.2f,0xff7a222b);
        int steps = rpmSteps();
        for (int i=0;i<=steps;i++) {
            float t = i/(float)steps;
            label(c,rpmTick(i,steps),112+1696*t,198,40,t>=.855f?RED:WHITE,100);
        }
        label(c,unit(),960,520,42,SOFT,200);
        label(c,"BATTERY",186,612,32,SOFT,160,Paint.Align.LEFT);
        slats(c,352,10.5f,0,20,626,30,6.8f,.2f,LINE);
        label(c,"THROTTLE",1216,612,32,SOFT,185,Paint.Align.LEFT);
        slats(c,1412,10.5f,0,20,626,30,6.8f,.2f,LINE);
        slats(c,1377,10,0,showBoost?38:18,490,30,7,.2f,LINE);
        if (!showBoost) slats(c,1566,10,0,18,490,30,7,.2f,LINE);
        label(c,showBoost?"0":"REGEN",1374,515,25,showBoost?MUTED:GREEN,120,Paint.Align.LEFT);
        label(c,showBoost?"1 bar":"POWER",1754,515,25,showBoost?MUTED:BLUE,120,Paint.Align.RIGHT);
        c.restore();
    }

    private void prepareRevs() {
        if (revLit != null) return;
        revLit = Bitmap.createBitmap(1724,100,Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(revLit);
        c.translate(-100,-58);
        paint.setShader(revBand);
        slats(c,104,20.4f,0,72,156,0,14,0,WHITE);
        paint.setShader(null);
        slats(c,104,20.4f,72,84,156,0,14,0,RED);
    }

    private void digital(Canvas c) {
        prepareRevs();
        screen(c,361,.92f);
        int lit = Math.round(84*swept(clamp(shownRpm/maximum)));
        // The cached bar is upright, so a straight crop always falls between two segments.
        c.save();
        c.translate(0,156);
        c.skew(-.2f,0);
        bars(c,revLit,0,0,Math.round(1+20.4f*lit),100,100,-98,barPaint);
        c.restore();
        label(c,gear,262,382,206,WHITE,190);
        label(c,revs()+" rpm",262,504,35,SOFT,210);
        transmission(c,true);
        label(c,velocity(),960,372,300,WHITE,640);
        label(c,auxName()+" "+auxUnit(),1564,302,34,regenerating() ? GREEN : BLUE,300);
        label(c,auxValue(),1564,382,126,WHITE,300);
        centreMeter(c);
        slats(c,352,10.5f,0,Math.round(20*Math.max(0,battery)),626,30,6.8f,.2f,chargeColor());
        label(c,percent(battery),676,612,40,WHITE,110,Paint.Align.RIGHT);
        label(c,engine,930,612,40,WHITE,212,Paint.Align.RIGHT);
        label(c,mode,990,612,38,GREEN,200,Paint.Align.LEFT);
        slats(c,1412,10.5f,0,Math.round(20*shownPedal),626,30,6.8f,.2f,GREEN);
        label(c,percent(shownPedal),1736,612,40,WHITE,110,Paint.Align.RIGHT);
        c.restore();
    }

    /** Power grows right from the middle and regen grows left. Boost fills the whole bar from the left. */
    private void centreMeter(Canvas c) {
        float value = swept(live());
        if (showBoost) {
            slats(c,1377,10,0,Math.round(38*value),490,30,7,.2f,BLUE);
            if (sweep == 0) meterPeak(c,1377+380*peakUp,peakUp);
            return;
        }
        int lit = Math.round(18*Math.abs(value));
        if (value < 0) {
            slats(c,1377,10,18-lit,18,490,30,7,.2f,GREEN);
        } else {
            slats(c,1566,10,0,Math.min(15,lit),490,30,7,.2f,BLUE);
            slats(c,1566,10,15,lit,490,30,7,.2f,AMBER);
        }
        if (sweep == 0) {
            meterPeak(c,1560+184*peakUp,peakUp);
            meterPeak(c,1560+184*peakDown,peakDown);
        }
        slats(c,1557,1,0,1,499,48,5,.2f,WHITE);
    }

    private void meterPeak(Canvas c,float x,float peak) {
        if (Math.abs(peak) >= .03f) slats(c,x-1,1,0,1,495,40,4,.2f,WHITE);
    }

    // Futuristic: the road moves, everything else sits in the artwork.
    private float curve(float x) {
        float u = (x-960)/740;
        return 77+57*u*u;
    }

    private void revBars(Canvas c,int from,int to,int color,int grow) {
        for (int i=from;i<to;i++) {
            int x = 222+15*i;
            float y = curve(x), end = curve(x+12);
            quad(c,x-grow,y-grow,x+12+grow,end-grow,x+12+grow,end+32+grow,x-grow,y+32+grow,color);
        }
    }

    // Numbered from the bottom, on the right-hand panel.
    private void wingBar(Canvas c,int i,int color) {
        float y = 414-7.45f*i, x = 1305+(414-y)*.59f;
        quad(c,x,y,x+65,y,x+68,y-5,x+3,y-5,color);
    }

    private void futureMarks(Canvas c) {
        screen(c,360,.95f);
        revBars(c,0,84,0xff1e426c,0);
        revBars(c,84,98,0xff8a2933,0);
        int steps = rpmSteps();
        for (int i=0;i<=steps;i++) {
            float t = i/(float)steps, x = 222+1470*t;
            label(c,rpmTick(i,steps),x,curve(x)+60,36,t>=.855f?REV_RED:WHITE,95);
        }
        for (int side=-1;side<=1;side+=2) {
            place(c,960,0,1);
            c.scale(side,1);
            c.translate(-960,0);
            for (int i=0;i<26;i++) wingBar(c,i,0xff254566);
            c.restore();
        }
        label(c,unit(),960,402,34,WHITE,170);
        label(c,"THROTTLE",252,262,34,ICE,240);
        label(c,"%",252,403,30,0xffa9c3d6,80);
        label(c,auxUnit(),1668,403,30,0xffa9c3d6,80);
        label(c,"GEAR",960,620,27,ICE,130);
        label(c,"BATTERY",150,634,29,WHITE,140,Paint.Align.LEFT);
        slats(c,306,7.9f,0,20,647,28,5,.18f,0xff22405e);
        c.restore();
    }

    // Lit bars are cached once. Splits fall in the gaps, so a changing level needs no paths.
    private Bitmap revLit, wingLit;
    private final android.graphics.Rect crop = new android.graphics.Rect();

    private void prepareBars() {
        if (revLit != null) return;
        revLit = Bitmap.createBitmap(1500,120,Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(revLit);
        c.translate(-207,-64);
        revBars(c,0,84,0x24298eff,6);
        revBars(c,0,84,ICE,0);
        revBars(c,84,98,REV_RED,0);
        wingLit = Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888);
        c = new Canvas(wingLit);
        c.translate(-1300,-219);
        paint.setShader(wing);
        for (int i=0;i<26;i++) wingBar(c,i,WHITE);
        paint.setShader(null);
    }

    private void bars(Canvas c,Bitmap bitmap,int l,int t,int r,int b,int dx,int dy,Paint tint) {
        if (l>=r || t>=b) return;
        crop.set(l,t,r,b);
        rect.set(l+dx,t+dy,r+dx,b+dy);
        c.drawBitmap(bitmap,crop,rect,tint);
    }

    private void wingBars(Canvas c,int from,int to,Paint tint) {
        bars(c,wingLit,0,Math.round(196-7.45f*to),200,Math.round(196-7.45f*from),1300,219,tint);
    }

    private void wingMark(Canvas c,float bar,float peak,float width) {
        if (Math.abs(peak) < .03f) return;
        float y = 415.2f-7.45f*bar, x = 1305+(414-y)*.59f;
        line(c,x-8,y,x+76,y,WHITE,width);
    }

    /** Power climbs from the middle of the panel and regen drops from it. Boost fills it from the bottom. */
    private void auxWing(Canvas c) {
        float value = swept(live());
        if (showBoost) {
            wingBars(c,0,Math.round(26*value),barPaint);
            if (sweep == 0) wingMark(c,26*peakUp,peakUp,4);
            return;
        }
        int lit = Math.round(13*Math.abs(value));
        if (value > 0) {
            wingBars(c,13,Math.min(23,13+lit),barPaint);
            wingBars(c,23,13+lit,amberBars);
        } else {
            wingBars(c,13-lit,13,greenBars);
        }
        if (sweep == 0) {
            wingMark(c,13+13*peakUp,peakUp,4);
            wingMark(c,13+13*peakDown,peakDown,4);
        }
        wingMark(c,13,1,4);
    }

    private static final float HORIZON = 440;
    private float roadY(float depth) { return HORIZON-36+300/(.2f+.55f*depth); }

    private final float[] grid = new float[16*8];
    private final Path roadWindow = new Path();

    private void highway(Canvas c) {
        if (roadWindow.isEmpty()) {
            roadWindow.moveTo(38,440); roadWindow.lineTo(1882,440); roadWindow.lineTo(1882,548);
            roadWindow.lineTo(1842,585); roadWindow.lineTo(1386,585); roadWindow.lineTo(1297,681);
            roadWindow.lineTo(623,681); roadWindow.lineTo(534,585); roadWindow.lineTo(78,585);
            roadWindow.lineTo(38,548);
            roadWindow.close();
        }
        // The road shows effort: green while regenerating, amber near full power.
        int color = regenerating() ? GREEN : !showBoost && shownPower > .85f ? AMBER : 0xff8ff4ff;
        c.save();
        c.clipPath(roadWindow);
        int n = 0;
        // Batch the horizontal grid lines, left and right of the road surface.
        for (int j=1;j<=16;j++) {
            float near = roadY(j-road);
            if (near <= 684 && near > HORIZON+3) {
                float edge = 30+2.08f*(near-HORIZON);
                grid[n++]=0; grid[n++]=near; grid[n++]=960-edge; grid[n++]=near;
                grid[n++]=960+edge; grid[n++]=near; grid[n++]=1920; grid[n++]=near;
            }
        }
        fill(0x66298eff);
        paint.setStrokeWidth(1.5f);
        c.drawLines(grid,0,n,paint);
        for (int side=-1;side<=1;side+=2) {
            line(c,960+side*30,HORIZON,960+side*550,690,(color & 0xffffff) | 0x38000000,15);
            line(c,960+side*30,HORIZON,960+side*550,690,color,4.5f);
        }
        for (int j=1;j<=16;j++) {
            float far = roadY(j+.42f-road);
            if (far > 690) continue;
            // Fade the marks near the horizon before they fall below two pixels.
            int alpha = Math.round(255*clamp((far-HORIZON-8)/22));
            if (alpha == 0) continue;
            float near = roadY(j-road), u = (near-HORIZON+14)/264, v = (far-HORIZON+14)/264;
            float across = 205*(u-v), along = near-far;
            float width = 8*(u+v)*along/(float)Math.sqrt(across*across+along*along);
            for (int side=-1;side<=1;side+=2) {
                line(c,960+side*205*u,near,960+side*205*v,far,(color & 0xffffff) | (alpha << 24),width);
            }
        }
        c.restore();
    }

    private void future(Canvas c) {
        prepareBars();
        screen(c,360,.95f);
        highway(c);
        bars(c,revLit,0,0,14+15*Math.round(98*swept(clamp(shownRpm/maximum))),120,207,64,barPaint);
        label(c,revs()+" RPM",960,190,36,ICE,410);
        label(c,velocity(),960,300,196,WHITE,440);
        place(c,960,0,1);
        c.scale(-1,1);
        c.translate(-960,0);
        wingBars(c,0,Math.round(26*swept(shownPedal)),barPaint);
        c.restore();
        auxWing(c);
        label(c,Integer.toString(Math.round(shownPedal*100)),252,336,112,WHITE,214);
        label(c,auxName(),1668,262,34,regenerating() ? GREEN : ICE,220);
        label(c,auxValue(),1668,336,112,WHITE,230);
        label(c,gear,960,546,132,WHITE,175);
        slats(c,306,7.9f,0,Math.round(20*Math.max(0,battery)),647,28,5,.18f,battery>=.3f?ICE:chargeColor());
        label(c,percent(battery),548,634,33,WHITE,88,Paint.Align.RIGHT);
        label(c,engine,1511,634,29,WHITE,136,Paint.Align.RIGHT);
        label(c,mode,1552,634,30,ICE,180,Paint.Align.LEFT);
        c.restore();
    }
}
