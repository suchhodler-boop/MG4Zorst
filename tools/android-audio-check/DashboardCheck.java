package com.mg4.zorst.audiocheck;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;

/** Captures the real activity, including selectors and immersive window sizing. */
public final class DashboardCheck extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Activity activity = startActivitySync(new Intent().setClassName(getTargetContext(), "com.mg4.zorst.ui.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                EngineConfig.setEngineLayout(EngineConfig.ENGINE_TURBO_4);
                if (!EngineConfig.snapshot().turbo) throw new AssertionError("Turbo 4 not boosted by default");
                EngineConfig.setTurboEnabled(false); EngineConfig.save(activity); EngineConfig.load(activity);
                if (EngineConfig.snapshot().turbo) throw new AssertionError("Turbo selection not remembered");
                EngineConfig.setTurboEnabled(true); EngineConfig.save(activity);
                EngineConfig.setEngineLayout(EngineConfig.ENGINE_V6); EngineConfig.save(activity); EngineConfig.load(activity);
                if (EngineConfig.snapshot().cylinders != 6) throw new AssertionError("V6 config failed");
                EngineConfig.setEngineLayout(EngineConfig.ENGINE_TURBO_4); EngineConfig.save(activity); EngineConfig.load(activity);
                SignalState.setSignal(.68f,0,87,true,4,4,.6f);
                SignalState.setAudioDebugValues(6100,4);
                try {
                    java.lang.reflect.Method show = activity.getClass().getDeclaredMethod("showGaugePage", boolean.class);
                    show.setAccessible(true); show.invoke(activity,true);
                } catch (Exception ex) { throw new RuntimeException(ex); }
            });
            Thread.sleep(1000);
            for (String style : new String[]{"Classic", "Digital"}) {
                runOnMainSync(() -> {
                    Button button = find(activity.getWindow().getDecorView(),style);
                    if (button == null) throw new AssertionError("Missing style " + style);
                    button.performClick();
                });
                Thread.sleep(600);
                Bitmap capture = getUiAutomation().takeScreenshot();
                if(capture==null || capture.getWidth()!=1920 || capture.getHeight()<720) throw new AssertionError("Wrong dashboard dimensions");
                int light = 0, red = 0;
                for(int y=0;y<capture.getHeight();y+=4) for(int x=0;x<capture.getWidth();x+=4) {
                    int pixel = capture.getPixel(x,y);
                    if(android.graphics.Color.red(pixel)>180) light++;
                    if(android.graphics.Color.red(pixel)>150 && android.graphics.Color.green(pixel)<120) red++;
                }
                java.io.File out = new java.io.File(activity.getExternalFilesDir(null),"dashboard-"+style.toLowerCase()+"-"+capture.getHeight()+".png");
                try(java.io.FileOutputStream stream = new java.io.FileOutputStream(out)) { capture.compress(Bitmap.CompressFormat.PNG,100,stream); }
                capture.recycle();
                if(light<400 || red<20) throw new AssertionError("Blank dashboard or missing redline: "+style+" light="+light+" red="+red);
            }
            if(activity.getSharedPreferences("dashboard",0).getInt("style",-1)!=1) throw new AssertionError("Style not saved");
            sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            Thread.sleep(300);
            capture(activity,"main");
            for(String method : new String[]{"showEngineConfigDialog","showGearboxDialog","showTurboDialog",
                    "showStartupDialog","showTestDialog","showDiagnosticsDialog","showAudioOutputDialog","showAudioRouteDialog"}) {
                runOnMainSync(()->{
                    try { java.lang.reflect.Method open=activity.getClass().getDeclaredMethod(method);open.setAccessible(true);open.invoke(activity); }
                    catch(Exception ex){throw new RuntimeException(ex);}
                });
                Thread.sleep(350);capture(activity,method);
                sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);Thread.sleep(150);
            }
            result.putString("stream","PASS: engine preference persistence, dashboard style selection/persistence, full-size screenshots and pixels\n");
            finish(-1,result);
        } catch(Throwable ex) { result.putString("stream","FAIL: "+ex); finish(0,result); }
    }
    private Button find(View view,String text) {
        if(view instanceof Button && text.contentEquals(((Button)view).getText())) return (Button)view;
        if(view instanceof ViewGroup) for(int n=0;n<((ViewGroup)view).getChildCount();n++) {
            Button result=find(((ViewGroup)view).getChildAt(n),text);if(result!=null)return result;
        }
        return null;
    }
    private void capture(Activity activity,String name) throws Exception {
        Bitmap image=getUiAutomation().takeScreenshot();
        java.io.File out=new java.io.File(activity.getExternalFilesDir(null),name+"-"+image.getHeight()+".png");
        try(java.io.FileOutputStream stream=new java.io.FileOutputStream(out)){image.compress(Bitmap.CompressFormat.PNG,100,stream);}
        image.recycle();
    }
}
