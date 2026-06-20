package com.mg4.zorst.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.mg4.zorst.service.ZorstService;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;

import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int BG = Color.rgb(10, 12, 15);
    private static final int PANEL = Color.rgb(22, 25, 31);
    private static final int PANEL_2 = Color.rgb(30, 34, 42);
    private static final int TEXT = Color.rgb(240, 244, 246);
    private static final int MUTED = Color.rgb(148, 158, 168);
    private static final int ACCENT = Color.rgb(69, 213, 166);

    private TextView mStatus;
    private TextView mTelemetry;
    private SeekBar mThrottle;
    private SeekBar mSpeed;
    private SeekBar mMaster;
    private boolean mRunning;
    private boolean mManualMode;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mStatusTick = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            mHandler.postDelayed(this, 250);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EngineConfig.load(this);
        setContentView(buildLayout());
    }

    @Override
    protected void onResume() {
        super.onResume();
        EngineConfig.load(this);
        mHandler.removeCallbacks(mStatusTick);
        mHandler.post(mStatusTick);
    }

    @Override
    protected void onPause() {
        mHandler.removeCallbacks(mStatusTick);
        super.onPause();
    }

    private LinearLayout buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(34, 28, 34, 28);
        root.setBackgroundColor(BG);

        TextView title = label("MG4Zorst", 34, TEXT);
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        mStatus = label("Stopped", 17, MUTED);
        mStatus.setGravity(Gravity.CENTER);
        root.addView(mStatus, matchWrap());

        mTelemetry = label("Telemetry: waiting", 14, ACCENT);
        mTelemetry.setGravity(Gravity.CENTER);
        root.addView(mTelemetry, matchWrap());

        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.HORIZONTAL);
        menu.setGravity(Gravity.CENTER);
        menu.setPadding(0, 34, 0, 0);
        root.addView(menu, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        Button startup = menuButton("Start up options");
        startup.setOnClickListener(v -> showStartupDialog());
        menu.addView(startup, menuParams());

        Button test = menuButton("Test");
        test.setOnClickListener(v -> showTestDialog());
        menu.addView(test, menuParams());

        Button config = menuButton("Configuration");
        config.setOnClickListener(v -> showConfigDialog());
        menu.addView(config, menuParams());

        TextView hint = label("Car mode uses live MG4 pedal and speed. Test mode uses manual sliders.", 14, MUTED);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = matchWrap();
        hintParams.topMargin = 28;
        root.addView(hint, hintParams);
        return root;
    }

    private void showStartupDialog() {
        EngineConfig.load(this);
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("START UP OPTIONS", "Control when MG4Zorst starts listening");

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        panel.addView(actions, matchWrap());

        Button start = actionButton("Start");
        start.setOnClickListener(v -> {
            mRunning = true;
            mManualMode = false;
            startServiceAction(ZorstService.ACTION_START, false);
            updateStatus();
        });
        actions.addView(start, equalButtonParams());

        Button stop = actionButton("Stop");
        stop.setOnClickListener(v -> {
            mRunning = false;
            mManualMode = false;
            Intent intent = new Intent(this, ZorstService.class);
            intent.setAction(ZorstService.ACTION_STOP);
            startService(intent);
            updateStatus();
        });
        actions.addView(stop, equalButtonParams());

        EngineConfig.Snapshot config = EngineConfig.snapshot();
        SeekBar carVolume = addSlider(panel, "Car mode volume", Math.round(config.carVolume * 100f), 0, 100);
        CheckBox autoOn = check("Auto start on", config.autoStartOn);
        CheckBox autoDrive = check("Auto start drive", config.autoStartDrive);
        panel.addView(label("", 1, MUTED), matchWrap());
        panel.addView(autoOn, matchWrap());
        panel.addView(autoDrive, matchWrap());

        CompoundButton.OnCheckedChangeListener listener = (buttonView, isChecked) -> {
            EngineConfig.setAutoStart(autoOn.isChecked(), autoDrive.isChecked());
            EngineConfig.save(this);
            startServiceAction(ZorstService.ACTION_MONITOR, false);
        };
        autoOn.setOnCheckedChangeListener(listener);
        autoDrive.setOnCheckedChangeListener(listener);

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 720);
    }

    private void showTestDialog() {
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("TEST", "Manual signal generator");

        mThrottle = addSlider(panel, "Throttle", 0, 0, 100);
        mSpeed = addSlider(panel, "Speed", 0, 0, 220);
        mMaster = addSlider(panel, "Volume", Math.round(SignalState.getMasterVolume() * 100f), 0, 100);

        EngineConfig.Snapshot config = EngineConfig.snapshot();
        CheckBox turbo = check("Turbo", config.turbo);
        panel.addView(turbo, matchWrap());
        LinearLayout gears = new LinearLayout(this);
        gears.setOrientation(LinearLayout.HORIZONTAL);
        gears.setGravity(Gravity.CENTER);
        panel.addView(gears, matchWrap());
        int[] gearModes = {0, 4, 5};
        String[] gearLabels = {"No gears", "4 gears", "5 gears"};
        for (int i = 0; i < gearModes.length; i++) {
            final int mode = gearModes[i];
            Button gear = optionButton(gearLabels[i], config.gearMode == mode);
            gear.setOnClickListener(v -> {
                EngineConfig.setGears(mode);
                EngineConfig.save(this);
                dialog.dismiss();
                showTestDialog();
            });
            gears.addView(gear, equalButtonParams());
        }
        turbo.setOnCheckedChangeListener((buttonView, isChecked) -> {
            EngineConfig.Snapshot now = EngineConfig.snapshot();
            EngineConfig.setEngineType(now.smooth, now.lumpyCam, now.lumpyIdle, isChecked);
            EngineConfig.save(this);
        });

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        panel.addView(buttons, matchWrap());

        Button run = actionButton("Run Test");
        run.setOnClickListener(v -> {
            mRunning = true;
            mManualMode = true;
            pushTestSignal(true);
            updateStatus();
        });
        buttons.addView(run, equalButtonParams());

        Button turboTest = actionButton("Turbo Test");
        turboTest.setOnClickListener(v -> runTurboTest());
        buttons.addView(turboTest, equalButtonParams());

        Button stop = actionButton("Stop");
        stop.setOnClickListener(v -> {
            mRunning = false;
            mManualMode = false;
            Intent intent = new Intent(this, ZorstService.class);
            intent.setAction(ZorstService.ACTION_STOP);
            startService(intent);
            updateStatus();
        });
        buttons.addView(stop, equalButtonParams());

        LinearLayout routeRow = new LinearLayout(this);
        routeRow.setOrientation(LinearLayout.HORIZONTAL);
        routeRow.setGravity(Gravity.CENTER);
        panel.addView(routeRow, matchWrap());

        Button audioRoute = actionButton("Audio Route: " + SignalState.getAudioRouteName());
        audioRoute.setOnClickListener(v -> showAudioRouteDialog());
        routeRow.addView(audioRoute, centeredButtonParams());

        showDialog(dialog, panel, 820);
    }

    private void showAudioRouteDialog() {
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("AUDIO ROUTE", "Route test uses fixed 100% volume");

        int current = SignalState.getAudioRoute();
        int[] routes = {
                SignalState.AUDIO_ROUTE_NOTIFICATION,
                SignalState.AUDIO_ROUTE_ALARM,
                SignalState.AUDIO_ROUTE_ASSISTANCE,
                SignalState.AUDIO_ROUTE_MEDIA
        };
        String[] labels = {"Notification", "Alarm", "Assistance", "Media"};
        for (int i = 0; i < routes.length; i++) {
            final int route = routes[i];
            Button b = optionButton(labels[i], current == route);
            b.setOnClickListener(v -> {
                dialog.dismiss();
                runAudioRouteTest(route);
            });
            panel.addView(b, matchButtonParams());
        }

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 620);
    }

    private void runAudioRouteTest(int route) {
        SignalState.setAudioRoute(route);
        SignalState.setMasterVolume(1f);
        if (mMaster != null) {
            mMaster.setProgress(100);
        }

        Intent stop = new Intent(this, ZorstService.class);
        stop.setAction(ZorstService.ACTION_STOP);
        startService(stop);

        mRunning = true;
        mManualMode = true;
        mHandler.postDelayed(() -> sendTestSignal(0.36f, 0f, 32f, 1f, true), 350);
        mHandler.postDelayed(() -> sendTestSignal(0.58f, 0f, 48f, 1f, false), 1850);
        updateStatus();
    }

    private void showConfigDialog() {
        EngineConfig.load(this);
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("CONFIGURATION", "Engine sound model");

        ScrollView scroll = new ScrollView(this);
        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        columns.setPadding(0, 6, 0, 8);

        EngineConfig.Snapshot snapshot = EngineConfig.snapshot();
        LinearLayout left = configColumn("Engine");
        int[] engineOptions = {
                EngineConfig.ENGINE_3_CYL,
                EngineConfig.ENGINE_STRAIGHT_4,
                EngineConfig.ENGINE_FLAT_4,
                EngineConfig.ENGINE_STRAIGHT_6,
                EngineConfig.ENGINE_V6,
                EngineConfig.ENGINE_V8,
                EngineConfig.ENGINE_V10,
                EngineConfig.ENGINE_V12
        };
        String[] engineLabels = {"3 cyl", "Straight 4", "Flat 4", "Straight 6", "V6", "V8", "V10", "V12"};
        for (int i = 0; i < engineOptions.length; i++) {
            final int engine = engineOptions[i];
            Button b = optionButton(engineLabels[i], snapshot.engineLayout == engine);
            b.setOnClickListener(v -> {
                EngineConfig.setEngineLayout(engine);
                EngineConfig.save(this);
                dialog.dismiss();
                showConfigDialog();
            });
            left.addView(b, matchButtonParams());
        }
        columns.addView(left, columnParams());

        LinearLayout center = configColumn("Engine Type");
        CheckBox smooth = check("Smooth", snapshot.smooth);
        CheckBox lumpyCam = check("Lumpy Cam", snapshot.lumpyCam);
        CheckBox lumpyIdle = check("Lumpy Idle", snapshot.lumpyIdle);
        CheckBox turbo = check("Turbo", snapshot.turbo);
        center.addView(smooth, matchWrap());
        center.addView(lumpyCam, matchWrap());
        center.addView(lumpyIdle, matchWrap());
        center.addView(turbo, matchWrap());
        center.addView(stepperRow("Pitch", snapshot.pitchAdjust,
                value -> {
                    EngineConfig.setPitchAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        center.addView(stepperRow("Firing Speed", snapshot.firingSpeedAdjust,
                value -> {
                    EngineConfig.setFiringSpeedAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        CompoundButton.OnCheckedChangeListener typeListener = (buttonView, checked) -> {
            if (buttonView == smooth && checked) {
                lumpyCam.setChecked(false);
                lumpyIdle.setChecked(false);
            } else if ((buttonView == lumpyCam || buttonView == lumpyIdle) && checked) {
                smooth.setChecked(false);
            }
            EngineConfig.setEngineType(smooth.isChecked(), lumpyCam.isChecked(), lumpyIdle.isChecked(), turbo.isChecked());
            EngineConfig.save(this);
        };
        smooth.setOnCheckedChangeListener(typeListener);
        lumpyCam.setOnCheckedChangeListener(typeListener);
        lumpyIdle.setOnCheckedChangeListener(typeListener);
        turbo.setOnCheckedChangeListener(typeListener);
        columns.addView(center, columnParams());

        LinearLayout right = configColumn("Gears");
        int[] gearModes = {0, 4, 5};
        String[] gearLabels = {"None", "4", "5"};
        for (int i = 0; i < gearModes.length; i++) {
            final int mode = gearModes[i];
            Button b = optionButton(gearLabels[i], snapshot.gearMode == mode);
            b.setOnClickListener(v -> {
                EngineConfig.setGears(mode);
                EngineConfig.save(this);
                dialog.dismiss();
                showConfigDialog();
            });
            right.addView(b, matchButtonParams());
        }
        right.addView(label("Advanced options", 15, TEXT), matchWrap());
        EditText[] shifts = new EditText[4];
        for (int i = 0; i < shifts.length; i++) {
            shifts[i] = edit(String.format(Locale.US, "%.0f", snapshot.shiftSpeeds[i]));
            TextView rowLabel = label("Shift " + (i + 1) + " km/h", 13, MUTED);
            right.addView(rowLabel, matchWrap());
            right.addView(shifts[i], matchWrap());
        }
        columns.addView(right, columnParams());

        scroll.addView(columns);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                390));

        Button save = actionButton("Save");
        save.setOnClickListener(v -> {
            for (int i = 0; i < shifts.length; i++) {
                try {
                    EngineConfig.setShiftSpeed(i, Float.parseFloat(shifts[i].getText().toString()));
                } catch (NumberFormatException ignored) {
                }
            }
            EngineConfig.save(this);
            dialog.dismiss();
        });
        panel.addView(save, centeredButtonParams());
        showDialog(dialog, panel, 1040);
    }

    private SeekBar addSlider(LinearLayout root, String name, int progress, int min, int max) {
        TextView value = label("", 14, TEXT);
        root.addView(value, matchWrap());

        SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(progress - min);
        seek.setPadding(0, 4, 0, 18);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int valueProgress, boolean fromUser) {
                int actual = min + valueProgress;
                value.setText(String.format(Locale.US, "%s: %d", name, actual));
                if ("Car mode volume".equals(name)) {
                    EngineConfig.setCarVolume(actual / 100f);
                    EngineConfig.save(MainActivity.this);
                    if (!mManualMode) {
                        SignalState.setMasterVolume(actual / 100f);
                    }
                }
                if (mManualMode) pushTestSignal(false);
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        root.addView(seek, matchWrap());
        value.setText(String.format(Locale.US, "%s: %d", name, progress));
        return seek;
    }

    private void pushTestSignal(boolean start) {
        if (mThrottle == null || mSpeed == null || mMaster == null) return;
        float throttle = mThrottle.getProgress() / 100f;
        float speed = mSpeed.getProgress();
        float master = mMaster.getProgress() / 100f;
        sendTestSignal(throttle, 0f, speed, master, start);
    }

    private void sendTestSignal(float throttle, float regen, float speed, float master, boolean start) {
        SignalState.setMasterVolume(master);
        SignalState.setSignal(throttle, regen, speed, true);
        Intent intent = new Intent(this, ZorstService.class);
        intent.setAction(start ? ZorstService.ACTION_START : ZorstService.ACTION_SIGNAL);
        intent.putExtra(ZorstService.EXTRA_THROTTLE, throttle);
        intent.putExtra(ZorstService.EXTRA_REGEN, regen);
        intent.putExtra(ZorstService.EXTRA_SPEED, speed);
        intent.putExtra(ZorstService.EXTRA_READY, true);
        intent.putExtra(ZorstService.EXTRA_MASTER, master);
        intent.putExtra(ZorstService.EXTRA_MANUAL, true);
        startForegroundServiceCompat(intent);
    }

    private void runTurboTest() {
        EngineConfig.Snapshot now = EngineConfig.snapshot();
        EngineConfig.setEngineType(now.smooth, now.lumpyCam, now.lumpyIdle, true);
        EngineConfig.save(this);

        mRunning = true;
        mManualMode = true;
        float master = mMaster == null ? SignalState.getMasterVolume() : mMaster.getProgress() / 100f;
        sendTestSignal(0.25f, 0f, 18f, master, true);
        mHandler.postDelayed(() -> sendTestSignal(0.48f, 0f, 34f, master, false), 900);
        mHandler.postDelayed(() -> sendTestSignal(0.72f, 0f, 58f, master, false), 2200);
        mHandler.postDelayed(() -> sendTestSignal(0.90f, 0f, 86f, master, false), 3900);
        mHandler.postDelayed(() -> sendTestSignal(1.00f, 0f, 112f, master, false), 5700);
        mHandler.postDelayed(() -> sendTestSignal(1.00f, 0f, 128f, master, false), 7600);
        mHandler.postDelayed(() -> sendTestSignal(0.35f, 0f, 92f, master, false), 9800);
        mHandler.postDelayed(() -> sendTestSignal(0.00f, 0f, 42f, master, false), 11200);
        updateStatus();
    }

    private void startServiceAction(String action, boolean manual) {
        EngineConfig.save(this);
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        Intent intent = new Intent(this, ZorstService.class);
        intent.setAction(action);
        intent.putExtra(ZorstService.EXTRA_MASTER, manual ? SignalState.getMasterVolume() : config.carVolume);
        intent.putExtra(ZorstService.EXTRA_MANUAL, manual);
        startForegroundServiceCompat(intent);
    }

    private void startForegroundServiceCompat(Intent intent) {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    private void updateStatus() {
        if (mStatus == null) return;
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        String mode = mRunning ? (mManualMode ? "Running - test" : "Running - car") : "Stopped";
        if (config.autoStartDrive) mode += " / auto drive";
        else if (config.autoStartOn) mode += " / auto on";
        mStatus.setText(mode);
        if (mTelemetry != null) {
            mTelemetry.setText(SignalState.getTelemetryStatus());
        }
    }

    private LinearLayout dialogPanel(String titleText, String subtitle) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(26, 22, 26, 22);
        panel.setBackground(round(PANEL, 18, Color.rgb(58, 66, 76)));

        TextView title = label(titleText, 21, TEXT);
        title.setGravity(Gravity.CENTER);
        panel.addView(title, matchWrap());
        TextView sub = label(subtitle, 13, MUTED);
        sub.setGravity(Gravity.CENTER);
        panel.addView(sub, matchWrap());
        return panel;
    }

    private LinearLayout configColumn(String title) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(12, 10, 12, 10);
        col.setBackground(round(Color.rgb(18, 21, 27), 12, Color.rgb(42, 48, 56)));
        TextView label = label(title, 16, TEXT);
        label.setGravity(Gravity.CENTER);
        col.addView(label, matchWrap());
        return col;
    }

    private Button menuButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(16);
        b.setTextColor(TEXT);
        b.setAllCaps(false);
        b.setBackground(round(PANEL_2, 16, Color.rgb(68, 78, 90)));
        return b;
    }

    private Button actionButton(String text) {
        Button b = menuButton(text);
        b.setTextSize(15);
        return b;
    }

    private Button optionButton(String text, boolean selected) {
        Button b = actionButton(text);
        b.setTextColor(selected ? Color.rgb(8, 16, 14) : TEXT);
        b.setBackground(round(selected ? ACCENT : PANEL_2, 12, selected ? ACCENT : Color.rgb(62, 70, 82)));
        return b;
    }

    private CheckBox check(String text, boolean checked) {
        CheckBox c = new CheckBox(this);
        c.setText(text);
        c.setTextSize(15);
        c.setTextColor(TEXT);
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        c.setChecked(checked);
        c.setPadding(4, 8, 4, 8);
        return c;
    }

    private EditText edit(String text) {
        EditText e = new EditText(this);
        e.setText(text);
        e.setSingleLine(true);
        e.setTextColor(TEXT);
        e.setTextSize(14);
        e.setSelectAllOnFocus(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setBackground(round(Color.rgb(12, 14, 18), 10, Color.rgb(54, 62, 72)));
        e.setPadding(12, 4, 12, 4);
        return e;
    }

    private LinearLayout stepperRow(String title, int initial, IntValueListener listener) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, 8, 0, 2);

        TextView titleView = label(title, 13, MUTED);
        titleView.setGravity(Gravity.CENTER);
        wrap.addView(titleView, matchWrap());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        TextView value = label(String.format(Locale.US, "%+d", initial), 15, TEXT);
        value.setGravity(Gravity.CENTER);
        value.setBackground(round(Color.rgb(12, 14, 18), 10, Color.rgb(54, 62, 72)));

        final int[] current = {initial};
        Button minus = actionButton("-");
        Button plus = actionButton("+");
        minus.setOnClickListener(v -> {
            current[0] = Math.max(-10, current[0] - 1);
            value.setText(String.format(Locale.US, "%+d", current[0]));
            listener.onValue(current[0]);
        });
        plus.setOnClickListener(v -> {
            current[0] = Math.min(10, current[0] + 1);
            value.setText(String.format(Locale.US, "%+d", current[0]));
            listener.onValue(current[0]);
        });

        row.addView(minus, smallStepperButtonParams());
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(78, 52);
        valueParams.setMargins(6, 4, 6, 4);
        row.addView(value, valueParams);
        row.addView(plus, smallStepperButtonParams());
        wrap.addView(row, matchWrap());
        return wrap;
    }

    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setPadding(0, 6, 0, 6);
        return view;
    }

    private GradientDrawable round(int color, int radius, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        d.setStroke(1, strokeColor);
        return d;
    }

    private void showDialog(Dialog dialog, View content, int width) {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(content);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
        Window shown = dialog.getWindow();
        if (shown != null) {
            shown.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            shown.setBackgroundDrawableResource(android.R.color.transparent);
        }
    }

    private LinearLayout.LayoutParams menuParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 86, 1f);
        p.setMargins(10, 0, 10, 0);
        return p;
    }

    private LinearLayout.LayoutParams equalButtonParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 68, 1f);
        p.setMargins(8, 14, 8, 10);
        return p;
    }

    private LinearLayout.LayoutParams centeredButtonParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(220, 66);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.setMargins(0, 16, 0, 0);
        return p;
    }

    private LinearLayout.LayoutParams smallStepperButtonParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(58, 52);
        p.setMargins(4, 4, 4, 4);
        return p;
    }

    private LinearLayout.LayoutParams matchButtonParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 58);
        p.setMargins(0, 6, 0, 6);
        return p;
    }

    private LinearLayout.LayoutParams columnParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setMargins(8, 0, 8, 0);
        return p;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private interface IntValueListener {
        void onValue(int value);
    }
}
