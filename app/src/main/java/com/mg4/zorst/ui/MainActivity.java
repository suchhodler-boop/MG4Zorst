package com.mg4.zorst.ui;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.mg4.zorst.diagnostics.DiagnosticLogger;
import com.mg4.zorst.service.ZorstService;
import com.mg4.zorst.telemetry.DriveSignal;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int REQUEST_WRITE_STORAGE_FOR_UPDATE = 41;
    private static final int REQUEST_WRITE_STORAGE_FOR_LOG = 42;
    private static final String FALLBACK_VERSION = "0.1.66";
    private static final String PUBLISHED_VERSION_PREFIX = "Published version: ";
    private static final String RELEASES_LATEST_URL = "https://api.github.com/repos/suchhodler-boop/MG4Zorst/releases/latest";
    private static final int BG = Color.rgb(10, 12, 15);
    private static final int PANEL = Color.rgb(22, 25, 31);
    private static final int PANEL_2 = Color.rgb(30, 34, 42);
    private static final int TEXT = Color.rgb(240, 244, 246);
    private static final int MUTED = Color.rgb(148, 158, 168);
    private static final int ACCENT = Color.rgb(69, 213, 166);

    private TextView mStatus;
    private TextView mTelemetry;
    private View mMainPage;
    private View mGaugePage;
    private RpmGaugeView mRpmGauge;
    private TextView mDigitalGear;
    private TextView mDigitalRpm;
    private SeekBar mThrottle;
    private SeekBar mSpeed;
    private SeekBar mMaster;
    private boolean mRunning;
    private boolean mManualMode;
    private UpdateInfo mPendingUpdate;
    private boolean mUpdatePromptShowing;
    private boolean mShowingGaugePage;
    private float mTouchDownX;
    private float mTouchDownY;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mStatusTick = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            mHandler.postDelayed(this, mShowingGaugePage ? 33 : 160);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EngineConfig.load(this);
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        DiagnosticLogger.configure(this, config.loggingEnabled, config.verboseLogging);
        DiagnosticLogger.log("ui", "main created version=" + currentVersion());
        setContentView(buildShell());
        mHandler.postDelayed(() -> checkForUpdates(false), 900);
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

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            mTouchDownX = event.getX();
            mTouchDownY = event.getY();
        } else if (event.getAction() == MotionEvent.ACTION_UP) {
            float deltaX = event.getX() - mTouchDownX;
            float deltaY = event.getY() - mTouchDownY;
            if (Math.abs(deltaX) > 140f && Math.abs(deltaY) < 90f) {
                if (deltaX > 0f && !mShowingGaugePage) {
                    showGaugePage(true);
                    return true;
                } else if (deltaX < 0f && mShowingGaugePage) {
                    showGaugePage(false);
                    return true;
                }
            }
        }
        return super.dispatchTouchEvent(event);
    }

    private FrameLayout buildShell() {
        FrameLayout shell = new FrameLayout(this);
        mMainPage = buildLayout();
        mGaugePage = buildGaugeLayout();
        mGaugePage.setVisibility(View.GONE);
        shell.addView(mMainPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(mGaugePage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        View.OnTouchListener swipe = (view, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                mTouchDownX = event.getX();
                return false;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                float delta = event.getX() - mTouchDownX;
                if (delta > 120f && !mShowingGaugePage) {
                    showGaugePage(true);
                } else if (delta < -120f && mShowingGaugePage) {
                    showGaugePage(false);
                }
                return false;
            }
            return false;
        };
        mMainPage.setOnTouchListener(swipe);
        mGaugePage.setOnTouchListener(swipe);

        Button update = actionButton("Check for Update");
        update.setOnClickListener(v -> checkForUpdates(true));
        FrameLayout.LayoutParams updateParams = new FrameLayout.LayoutParams(250, 64, Gravity.BOTTOM | Gravity.LEFT);
        updateParams.setMargins(32, 0, 0, 26);
        shell.addView(update, updateParams);

        TextView version = label(PUBLISHED_VERSION_PREFIX + currentVersion(), 16, TEXT);
        version.setGravity(Gravity.RIGHT);
        version.setShadowLayer(8f, 0f, 0f, 0xaa000000);
        FrameLayout.LayoutParams versionParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.RIGHT);
        versionParams.setMargins(0, 0, 32, 30);
        shell.addView(version, versionParams);
        return shell;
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
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setGravity(Gravity.CENTER);
        menu.setPadding(0, 34, 0, 0);
        root.addView(menu, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER);
        menu.addView(topRow, matchWrap());

        Button startup = menuButton("Start up options");
        startup.setOnClickListener(v -> showStartupDialog());
        topRow.addView(startup, menuParams());

        Button test = menuButton("Test");
        test.setOnClickListener(v -> showTestDialog());
        topRow.addView(test, menuParams());

        Button engine = menuButton("Engine Configuration");
        engine.setOnClickListener(v -> showEngineConfigDialog());
        topRow.addView(engine, menuParams());

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bottomParams = matchWrap();
        bottomParams.topMargin = 14;
        menu.addView(bottomRow, bottomParams);

        Button gearbox = menuButton("Gearbox");
        gearbox.setOnClickListener(v -> showGearboxDialog());
        bottomRow.addView(gearbox, menuParams());

        Button turbo = menuButton("Turbo");
        turbo.setOnClickListener(v -> showTurboDialog());
        bottomRow.addView(turbo, menuParams());

        Button diagnostics = menuButton("Diagnostics + Logs");
        diagnostics.setOnClickListener(v -> showDiagnosticsDialog());
        bottomRow.addView(diagnostics, menuParams());

        Button dials = menuButton("Dials");
        dials.setOnClickListener(v -> showGaugePage(true));
        bottomRow.addView(dials, menuParams());

        TextView hint = label("Car mode uses live MG4 pedal and speed. Test mode uses manual sliders.", 14, MUTED);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = matchWrap();
        hintParams.topMargin = 28;
        root.addView(hint, hintParams);
        return root;
    }

    private LinearLayout buildGaugeLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 20, 24, 20);
        root.setBackgroundColor(BG);

        // v0.1.63: back button top-left (no longer a centred stack).
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        Button back = actionButton("Back");
        back.setOnClickListener(v -> showGaugePage(false));
        topBar.addView(back, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView title = label("MG4Zorst", 26, TEXT);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(24, 0, 0, 0);
        topBar.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // v0.1.63: the gauge fills the page and draws itself centred at the
        // largest square that fits (onDraw already squares to min(w,h)), so it
        // can't clip or sit off-centre on any screen. Digital RPM + gear digit
        // live in a right-hand column.
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);

        mRpmGauge = new RpmGaugeView(this);
        content.addView(mRpmGauge, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 3f));

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setGravity(Gravity.CENTER);

        mDigitalRpm = label("0 RPM", 28, TEXT);
        mDigitalRpm.setGravity(Gravity.CENTER);
        rightCol.addView(mDigitalRpm, matchWrap());

        TextView gearLabel = label("GEAR", 16, MUTED);
        gearLabel.setGravity(Gravity.CENTER);
        gearLabel.setPadding(0, 44, 0, 0);
        rightCol.addView(gearLabel, matchWrap());

        mDigitalGear = label("D", 76, ACCENT);
        mDigitalGear.setGravity(Gravity.CENTER);
        rightCol.addView(mDigitalGear, matchWrap());

        content.addView(rightCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        root.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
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
        SeekBar turboVolume = addSlider(panel, "Turbo volume", config.turboVolume, 0, 100);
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
        int[] gearModes = {0, 4, 5, 6};
        String[] gearLabels = {"No gears", "4 gears", "5 gears", "6 gears"};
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
            EngineConfig.setTurboEnabled(isChecked);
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

        Button synthMode = actionButton("Synth Mode: " + synthModeName(config.synthMode));
        synthMode.setOnClickListener(v -> showSynthModeDialog());
        routeRow.addView(synthMode, centeredButtonParams());

        showDialog(dialog, panel, 820);
    }

    private void showSynthModeDialog() {
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("SYNTH MODES", "Use these to isolate the crackle source");

        EngineConfig.Snapshot config = EngineConfig.snapshot();
        int[] modes = {
                EngineConfig.SYNTH_ENGINE,
                EngineConfig.SYNTH_CLEAN_TONE,
                EngineConfig.SYNTH_NO_NOISE,
                EngineConfig.SYNTH_PULSE_ONLY,
                EngineConfig.SYNTH_RUMBLE_ONLY,
                EngineConfig.SYNTH_SAMPLED_V6
        };
        for (int mode : modes) {
            Button b = optionButton(synthModeName(mode), config.synthMode == mode);
            b.setOnClickListener(v -> {
                EngineConfig.setSynthMode(mode);
                EngineConfig.save(this);
                dialog.dismiss();
                showTestDialog();
            });
            panel.addView(b, matchButtonParams());
        }

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 640);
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

    private void showEngineConfigDialog() {
        EngineConfig.load(this);
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("ENGINE CONFIGURATION", "Per-engine sound tuning");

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
                EngineConfig.ENGINE_V12,
                EngineConfig.ENGINE_ROTARY
        };
        String[] engineLabels = {"3 cyl", "Straight 4", "Flat 4", "Straight 6", "V6", "V8", "V10", "V12", "Rotary 13B"};
        for (int i = 0; i < engineOptions.length; i++) {
            final int engine = engineOptions[i];
            Button b = optionButton(engineLabels[i], snapshot.engineLayout == engine);
            b.setOnClickListener(v -> {
                EngineConfig.setEngineLayout(engine);
                EngineConfig.save(this);
                dialog.dismiss();
                showEngineConfigDialog();
            });
            left.addView(b, matchButtonParams());
        }
        columns.addView(left, columnParams());

        LinearLayout center = configColumn("Engine Type");
        CheckBox smooth = check("Smooth", snapshot.smooth);
        CheckBox lumpyCam = check("Lumpy Cam", snapshot.lumpyCam);
        CheckBox lumpyIdle = check("Lumpy Idle", snapshot.lumpyIdle);
        center.addView(smooth, matchWrap());
        center.addView(lumpyCam, matchWrap());
        center.addView(lumpyIdle, matchWrap());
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
        center.addView(stepperRow("Inertia", snapshot.inertiaAdjust,
                value -> {
                    EngineConfig.setInertiaAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        center.addView(rpmStepperRow("Max RPM", snapshot.maxRpm,
                value -> {
                    EngineConfig.setMaxRpm(value);
                    EngineConfig.save(this);
                }), matchWrap());
        CompoundButton.OnCheckedChangeListener typeListener = (buttonView, checked) -> {
            if (buttonView == smooth && checked) {
                lumpyCam.setChecked(false);
                lumpyIdle.setChecked(false);
            } else if ((buttonView == lumpyCam || buttonView == lumpyIdle) && checked) {
                smooth.setChecked(false);
            }
            EngineConfig.setEngineType(smooth.isChecked(), lumpyCam.isChecked(), lumpyIdle.isChecked());
            EngineConfig.save(this);
        };
        smooth.setOnCheckedChangeListener(typeListener);
        lumpyCam.setOnCheckedChangeListener(typeListener);
        lumpyIdle.setOnCheckedChangeListener(typeListener);
        columns.addView(center, columnParams());

        LinearLayout right = configColumn("Sound Shape");
        right.addView(stepperRow("Rumble", snapshot.rumbleAdjust,
                value -> {
                    EngineConfig.setRumbleAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        right.addView(stepperRow("Exhaust Tone", snapshot.exhaustToneAdjust,
                value -> {
                    EngineConfig.setExhaustToneAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        right.addView(stepperRow("Pulse Sharpness", snapshot.pulseSharpnessAdjust,
                value -> {
                    EngineConfig.setPulseSharpnessAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        right.addView(stepperRow("Idle Lope", snapshot.idleLopeAdjust,
                value -> {
                    EngineConfig.setIdleLopeAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        right.addView(stepperRow("Rasp", snapshot.raspAdjust,
                value -> {
                    EngineConfig.setRaspAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        Button advanced = actionButton("Advanced / Warning");
        advanced.setOnClickListener(v -> showAdvancedAudioDialog());
        right.addView(advanced, matchButtonParams());
        columns.addView(right, columnParams());

        scroll.addView(columns);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                390));

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 1040);
    }

    private void showGearboxDialog() {
        EngineConfig.load(this);
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("GEARBOX", "Virtual shift settings");

        EngineConfig.Snapshot snapshot = EngineConfig.snapshot();
        ScrollView scroll = new ScrollView(this);
        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        columns.setPadding(0, 6, 0, 8);

        LinearLayout left = configColumn("Mode");

        int[] gearModes = {0, 4, 5, 6};
        String[] gearLabels = {"None", "4 speed", "5 speed", "6 speed"};
        for (int i = 0; i < gearModes.length; i++) {
            final int mode = gearModes[i];
            Button b = optionButton(gearLabels[i], snapshot.gearMode == mode);
            b.setOnClickListener(v -> {
                EngineConfig.setGears(mode);
                EngineConfig.save(this);
                dialog.dismiss();
                showGearboxDialog();
            });
            left.addView(b, matchButtonParams());
        }
        columns.addView(left, columnParams());

        LinearLayout center = configColumn("Shift Logic");
        int[] shiftStyles = {
                EngineConfig.SHIFT_STYLE_ECO,
                EngineConfig.SHIFT_STYLE_NORMAL,
                EngineConfig.SHIFT_STYLE_SPORTS
        };
        String[] shiftStyleLabels = {"Eco", "Normal", "Sports"};
        for (int i = 0; i < shiftStyles.length; i++) {
            final int style = shiftStyles[i];
            Button b = optionButton(shiftStyleLabels[i], snapshot.shiftStyle == style);
            b.setOnClickListener(v -> {
                EngineConfig.setShiftStyle(style);
                EngineConfig.save(this);
                dialog.dismiss();
                showGearboxDialog();
            });
            center.addView(b, matchButtonParams());
        }
        center.addView(percentStepperRow("Shift RPM %", snapshot.shiftRpmPercent, 45, 100,
                value -> {
                    EngineConfig.setShiftRpmPercent(value);
                    EngineConfig.save(this);
                }), matchWrap());
        CheckBox autoSpeeds = check("Automatic shift speeds", snapshot.autoShiftSpeeds);
        autoSpeeds.setOnCheckedChangeListener((buttonView, isChecked) -> {
            EngineConfig.setAutoShiftSpeeds(isChecked);
            EngineConfig.save(this);
            dialog.dismiss();
            showGearboxDialog();
        });
        center.addView(autoSpeeds, matchWrap());
        columns.addView(center, columnParams());

        LinearLayout right = configColumn("Shift Speeds");
        int shiftCount = snapshot.gearMode == 0 ? 0 : snapshot.gearMode;
        EditText[] shifts = new EditText[shiftCount];
        for (int i = 0; i < shifts.length; i++) {
            shifts[i] = edit(String.format(Locale.US, "%.0f", snapshot.shiftSpeeds[i]));
            shifts[i].setEnabled(!snapshot.autoShiftSpeeds);
            TextView rowLabel = label((snapshot.autoShiftSpeeds ? "Auto gear " : "Gear ") + (i + 1) + " speed km/h", 13, MUTED);
            right.addView(rowLabel, matchWrap());
            right.addView(shifts[i], matchWrap());
        }
        if (shiftCount == 0) {
            TextView none = label("No shift speeds while gears are disabled.", 14, MUTED);
            none.setGravity(Gravity.CENTER);
            right.addView(none, matchWrap());
        }
        columns.addView(right, columnParams());
        scroll.addView(columns);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                430));

        Button save = actionButton("Save");
        save.setOnClickListener(v -> {
            if (!snapshot.autoShiftSpeeds) {
                for (int i = 0; i < shifts.length; i++) {
                    try {
                        EngineConfig.setShiftSpeed(i, Float.parseFloat(shifts[i].getText().toString()));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            EngineConfig.save(this);
            dialog.dismiss();
        });
        panel.addView(save, centeredButtonParams());
        showDialog(dialog, panel, 1040);
    }

    private void showTurboDialog() {
        EngineConfig.load(this);
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("TURBO", "Boost sound settings");
        EngineConfig.Snapshot snapshot = EngineConfig.snapshot();

        CheckBox turbo = check("Turbo", snapshot.turbo);
        turbo.setOnCheckedChangeListener((buttonView, isChecked) -> {
            EngineConfig.setTurboEnabled(isChecked);
            EngineConfig.save(this);
        });
        panel.addView(turbo, matchWrap());

        CheckBox flutter = check("Flutter on lift-off", snapshot.turboFlutter);
        flutter.setOnCheckedChangeListener((buttonView, isChecked) -> {
            EngineConfig.setTurboFlutter(isChecked);
            EngineConfig.save(this);
        });
        panel.addView(flutter, matchWrap());

        // v0.1.63: Max boost PSI - higher spools later/harder, louder + longer flutter.
        addSlider(panel, "Max boost PSI", snapshot.maxBoostPsi, 4, 30);

        int[] turboTypes = {
                EngineConfig.TURBO_HAIR_DRYER,
                EngineConfig.TURBO_REALISTIC,
                EngineConfig.TURBO_FUTURISTIC
        };
        String[] turboLabels = {"Hair Dryer", "Realistic", "Futuristic"};
        for (int i = 0; i < turboTypes.length; i++) {
            final int type = turboTypes[i];
            Button b = optionButton(turboLabels[i], snapshot.turboType == type);
            b.setOnClickListener(v -> {
                EngineConfig.setTurboType(type);
                EngineConfig.save(this);
                dialog.dismiss();
                showTurboDialog();
            });
            panel.addView(b, matchButtonParams());
        }

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 620);
    }

    private void showAdvancedAudioDialog() {
        EngineConfig.load(this);
        final Dialog dialog = new Dialog(this);
        EngineConfig.Snapshot snapshot = EngineConfig.snapshot();
        LinearLayout panel = dialogPanel("ADVANCED AUDIO", "These can make the sound ugly fast");
        TextView warning = label("Use small changes. Gain and limiter affect clipping, distortion, and speaker harshness.", 14, MUTED);
        warning.setGravity(Gravity.CENTER);
        panel.addView(warning, matchWrap());
        panel.addView(stepperRow("Gain", snapshot.outputGainAdjust,
                value -> {
                    EngineConfig.setOutputGainAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());
        panel.addView(stepperRow("Limiter", snapshot.limiterAdjust,
                value -> {
                    EngineConfig.setLimiterAdjust(value);
                    EngineConfig.save(this);
                }), matchWrap());

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 620);
    }

    private void showDiagnosticsDialog() {
        EngineConfig.load(this);
        EngineConfig.Snapshot snapshot = EngineConfig.snapshot();
        DiagnosticLogger.configure(this, snapshot.loggingEnabled, snapshot.verboseLogging);

        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("DIAGNOSTICS + LOGS", "Writes MG4Zorst-diagnostic-log.txt to Downloads");

        CheckBox logging = check("Logging enabled", snapshot.loggingEnabled);
        CheckBox verbose = check("Verbose logging", snapshot.verboseLogging);
        panel.addView(logging, matchWrap());
        panel.addView(verbose, matchWrap());

        TextView path = label("Downloads: " + DiagnosticLogger.downloadsPath(this), 13, MUTED);
        path.setGravity(Gravity.CENTER);
        panel.addView(path, matchWrap());

        TextView status = label(SignalState.getTelemetryStatus() + "\n" + SignalState.getAudioDebugStatus(), 13, TEXT);
        status.setPadding(14, 12, 14, 12);
        status.setBackground(round(Color.rgb(12, 14, 18), 10, Color.rgb(54, 62, 72)));
        panel.addView(status, matchWrap());

        CompoundButton.OnCheckedChangeListener listener = (buttonView, isChecked) -> {
            if (buttonView == logging && !isChecked) {
                verbose.setChecked(false);
            } else if (buttonView == verbose && isChecked && !logging.isChecked()) {
                logging.setChecked(true);
            }
            EngineConfig.setLogging(logging.isChecked(), verbose.isChecked());
            EngineConfig.save(this);
            EngineConfig.Snapshot updated = EngineConfig.snapshot();
            DiagnosticLogger.configure(this, updated.loggingEnabled, updated.verboseLogging);
        };
        logging.setOnCheckedChangeListener(listener);
        verbose.setOnCheckedChangeListener(listener);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        panel.addView(buttons, matchWrap());

        Button export = actionButton("Export Log");
        export.setOnClickListener(v -> exportDiagnosticsLog());
        buttons.addView(export, equalButtonParams());

        Button clear = actionButton("Clear Log");
        clear.setOnClickListener(v -> {
            DiagnosticLogger.clear(this);
            Toast.makeText(this, "Log cleared", Toast.LENGTH_SHORT).show();
        });
        buttons.addView(clear, equalButtonParams());

        Button route = actionButton("Audio Route Test");
        route.setOnClickListener(v -> showAudioRouteDialog());
        panel.addView(route, centeredButtonParams());

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 760);
    }

    private void exportDiagnosticsLog() {
        if (needsStoragePermission()) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_WRITE_STORAGE_FOR_LOG);
            return;
        }
        File file = DiagnosticLogger.exportToDownloads(this);
        Toast.makeText(this, "Log exported to " + file.getName(), Toast.LENGTH_LONG).show();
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
                if ("Turbo volume".equals(name)) {
                    EngineConfig.setTurboVolume(actual);
                    EngineConfig.save(MainActivity.this);
                }
                if ("Max boost PSI".equals(name)) {
                    EngineConfig.setMaxBoostPsi(actual);
                    EngineConfig.save(MainActivity.this);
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
        EngineConfig.setTurboEnabled(true);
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
        float rpm = SignalState.getAudioRpm();
        int maxRpm = Math.max(3000, config.maxRpm);
        if (mRpmGauge != null) {
            mRpmGauge.setRpm(rpm, maxRpm);
        }
        if (mDigitalRpm != null) {
            mDigitalRpm.setText(String.format(Locale.US, "%.0f RPM", rpm));
        }
        if (mDigitalGear != null) {
            mDigitalGear.setText(displayGear(config));
        }
    }

    private String displayGear(EngineConfig.Snapshot config) {
        DriveSignal signal = SignalState.getSignal();
        if (signal.gear == 1) {
            return "P";
        }
        if (signal.gear == 2 || signal.gear == 3) {
            return "R";
        }
        if (config.gearMode == 0) {
            return "D";
        }
        return String.format(Locale.US, "%d", Math.max(1, Math.min(6, SignalState.getAudioGear())));
    }

    private void showGaugePage(boolean show) {
        mShowingGaugePage = show;
        if (mMainPage != null) {
            mMainPage.setVisibility(show ? View.GONE : View.VISIBLE);
        }
        if (mGaugePage != null) {
            mGaugePage.setVisibility(show ? View.VISIBLE : View.GONE);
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

    private LinearLayout rpmStepperRow(String title, int initial, IntValueListener listener) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, 8, 0, 2);

        TextView titleView = label(title, 13, MUTED);
        titleView.setGravity(Gravity.CENTER);
        wrap.addView(titleView, matchWrap());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        TextView value = label(String.format(Locale.US, "%d", initial), 15, TEXT);
        value.setGravity(Gravity.CENTER);
        value.setBackground(round(Color.rgb(12, 14, 18), 10, Color.rgb(54, 62, 72)));

        final int[] current = {initial};
        Button minus = actionButton("-");
        Button plus = actionButton("+");
        minus.setOnClickListener(v -> {
            current[0] = Math.max(3000, current[0] - 250);
            value.setText(String.format(Locale.US, "%d", current[0]));
            listener.onValue(current[0]);
        });
        plus.setOnClickListener(v -> {
            current[0] = Math.min(12000, current[0] + 250);
            value.setText(String.format(Locale.US, "%d", current[0]));
            listener.onValue(current[0]);
        });

        row.addView(minus, smallStepperButtonParams());
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(96, 52);
        valueParams.setMargins(6, 4, 6, 4);
        row.addView(value, valueParams);
        row.addView(plus, smallStepperButtonParams());
        wrap.addView(row, matchWrap());
        return wrap;
    }

    private LinearLayout percentStepperRow(String title, int initial, int min, int max, IntValueListener listener) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, 8, 0, 2);

        TextView titleView = label(title, 13, MUTED);
        titleView.setGravity(Gravity.CENTER);
        wrap.addView(titleView, matchWrap());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        TextView value = label(String.format(Locale.US, "%d%%", initial), 15, TEXT);
        value.setGravity(Gravity.CENTER);
        value.setBackground(round(Color.rgb(12, 14, 18), 10, Color.rgb(54, 62, 72)));

        final int[] current = {initial};
        Button minus = actionButton("-");
        Button plus = actionButton("+");
        minus.setOnClickListener(v -> {
            current[0] = Math.max(min, current[0] - 5);
            value.setText(String.format(Locale.US, "%d%%", current[0]));
            listener.onValue(current[0]);
        });
        plus.setOnClickListener(v -> {
            current[0] = Math.min(max, current[0] + 5);
            value.setText(String.format(Locale.US, "%d%%", current[0]));
            listener.onValue(current[0]);
        });

        row.addView(minus, smallStepperButtonParams());
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(86, 52);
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

    private static String synthModeName(int mode) {
        switch (mode) {
            case EngineConfig.SYNTH_CLEAN_TONE:
                return "Clean Tone";
            case EngineConfig.SYNTH_NO_NOISE:
                return "No Noise";
            case EngineConfig.SYNTH_PULSE_ONLY:
                return "Pulse Only";
            case EngineConfig.SYNTH_RUMBLE_ONLY:
                return "Rumble Only";
            case EngineConfig.SYNTH_SAMPLED_V6:
                return "Sampled V6";
            case EngineConfig.SYNTH_ENGINE:
            default:
                return "Engine";
        }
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

    private String currentVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
            return FALLBACK_VERSION;
        }
    }

    private void checkForUpdates(final boolean manual) {
        if (manual) {
            Toast.makeText(this, "Checking for updates", Toast.LENGTH_SHORT).show();
        }
        new Thread(() -> {
            try {
                UpdateInfo info = fetchLatestRelease();
                if (info == null || info.version == null || info.apkUrl == null) {
                    if (manual) showToast("No downloadable update found");
                    return;
                }
                if (compareVersions(info.version, currentVersion()) <= 0) {
                    if (manual) showToast("Already on latest version");
                    return;
                }
                showUpdateDialog(info);
            } catch (Throwable throwable) {
                if (manual) showToast("Update check failed");
            }
        }).start();
    }

    private UpdateInfo fetchLatestRelease() throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(RELEASES_LATEST_URL);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(12000);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "MG4Zorst");
            String json = readAll(connection.getInputStream());
            JSONObject root = new JSONObject(json);
            String version = normalizeVersion(root.optString("tag_name", ""));
            String releaseNotes = root.optString("body", "");
            JSONArray assets = root.optJSONArray("assets");
            String apkUrl = null;
            String apkName = null;
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) continue;
                    String name = asset.optString("name", "");
                    if (name.endsWith(".apk")) {
                        apkName = name;
                        apkUrl = asset.optString("browser_download_url", null);
                        break;
                    }
                }
            }
            if (version.length() == 0 || apkUrl == null) return null;
            return new UpdateInfo(version, apkName, apkUrl, releaseNotes);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String readAll(InputStream stream) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
        StringBuilder builder = new StringBuilder();
        String line;
        try {
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        } finally {
            reader.close();
        }
        return builder.toString();
    }

    private void showUpdateDialog(final UpdateInfo info) {
        mHandler.post(() -> {
            if (mUpdatePromptShowing || isFinishing()) {
                return;
            }
            mUpdatePromptShowing = true;
            final Dialog dialog = new Dialog(MainActivity.this);
            LinearLayout panel = dialogPanel("UPDATE AVAILABLE", "MG4Zorst " + info.version + " is ready");

            TextView notesTitle = label("Release notes", 16, TEXT);
            panel.addView(notesTitle, matchWrap());

            TextView notes = label(cleanReleaseNotes(info.releaseNotes), 14, TEXT);
            notes.setLineSpacing(3f, 1.05f);
            notes.setPadding(16, 12, 16, 12);
            notes.setBackground(round(Color.rgb(12, 14, 18), 10, Color.rgb(54, 62, 72)));
            ScrollView scroll = new ScrollView(MainActivity.this);
            scroll.addView(notes);
            LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    230);
            scrollParams.setMargins(0, 8, 0, 18);
            panel.addView(scroll, scrollParams);

            LinearLayout buttons = new LinearLayout(MainActivity.this);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.CENTER);
            Button cancel = actionButton("Not Now");
            cancel.setOnClickListener(v -> dialog.dismiss());
            Button download = actionButton("Download");
            download.setOnClickListener(v -> {
                dialog.dismiss();
                downloadUpdate(info);
            });
            buttons.addView(cancel, equalButtonParams());
            buttons.addView(download, equalButtonParams());
            panel.addView(buttons, matchWrap());

            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface dialogInterface) {
                    mUpdatePromptShowing = false;
                }
            });
            showDialog(dialog, panel, 760);
        });
    }

    private String cleanReleaseNotes(String notes) {
        if (notes == null || notes.trim().length() == 0) {
            return "No release notes supplied.";
        }
        return notes
                .replace("\r\n", "\n")
                .replace("###", "")
                .replace("##", "")
                .replace("#", "")
                .trim();
    }

    private void downloadUpdate(UpdateInfo info) {
        mPendingUpdate = info;
        if (needsStoragePermission()) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_WRITE_STORAGE_FOR_UPDATE);
            return;
        }
        startUpdateDownload(info);
    }

    private boolean needsStoragePermission() {
        return Build.VERSION.SDK_INT >= 23
                && Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED;
    }

    private void startUpdateDownload(UpdateInfo info) {
        try {
            String fileName = info.apkName != null ? info.apkName : "MG4Zorst-" + info.version + "-platform-signed.apk";
            Toast.makeText(this, "Downloading update to Downloads", Toast.LENGTH_LONG).show();
            downloadApkManually(info.apkUrl, fileName);
        } catch (Throwable throwable) {
            showDownloadFallback(info);
        }
    }

    private void downloadApkManually(final String apkUrl, final String fileName) {
        new Thread(() -> {
            HttpURLConnection connection = null;
            InputStream input = null;
            FileOutputStream output = null;
            try {
                File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!downloads.exists() && !downloads.mkdirs()) {
                    throw new IllegalStateException("Downloads folder unavailable");
                }
                File target = new File(downloads, fileName);
                connection = openDownloadConnection(apkUrl, 0);
                input = connection.getInputStream();
                output = new FileOutputStream(target);
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
                output.flush();
                showToast("Downloaded to Downloads");
                mHandler.post(this::openDownloads);
            } catch (Throwable throwable) {
                mHandler.post(() -> {
                    if (mPendingUpdate != null) {
                        showDownloadFallback(mPendingUpdate);
                    } else {
                        Toast.makeText(MainActivity.this, "Download failed", Toast.LENGTH_LONG).show();
                    }
                });
            } finally {
                try {
                    if (output != null) output.close();
                } catch (Throwable ignored) {
                }
                try {
                    if (input != null) input.close();
                } catch (Throwable ignored) {
                }
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }).start();
    }

    private HttpURLConnection openDownloadConnection(String url, int redirects) throws Exception {
        if (redirects > 5) {
            throw new IllegalStateException("Too many redirects");
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "MG4Zorst");
        int code = connection.getResponseCode();
        if (code == HttpURLConnection.HTTP_MOVED_PERM
                || code == HttpURLConnection.HTTP_MOVED_TEMP
                || code == HttpURLConnection.HTTP_SEE_OTHER
                || code == 307
                || code == 308) {
            String location = connection.getHeaderField("Location");
            connection.disconnect();
            if (location == null || location.length() == 0) {
                throw new IllegalStateException("Redirect missing location");
            }
            return openDownloadConnection(location, redirects + 1);
        }
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code);
        }
        return connection;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_WRITE_STORAGE_FOR_UPDATE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED && mPendingUpdate != null) {
                startUpdateDownload(mPendingUpdate);
            } else if (mPendingUpdate != null) {
                showDownloadFallback(mPendingUpdate);
            }
        } else if (requestCode == REQUEST_WRITE_STORAGE_FOR_LOG) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                exportDiagnosticsLog();
            } else {
                Toast.makeText(this, "Storage permission denied", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showDownloadFallback(final UpdateInfo info) {
        final Dialog dialog = new Dialog(this);
        LinearLayout panel = dialogPanel("DOWNLOAD FAILED", "The direct APK download was refused");
        TextView message = label("You can open the GitHub download link instead.", 15, TEXT);
        message.setGravity(Gravity.CENTER);
        panel.addView(message, matchWrap());

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER);
        Button cancel = actionButton("Cancel");
        cancel.setOnClickListener(v -> dialog.dismiss());
        Button open = actionButton("Open Link");
        open.setOnClickListener(v -> {
            dialog.dismiss();
            openUpdateLink(info);
        });
        buttons.addView(cancel, equalButtonParams());
        buttons.addView(open, equalButtonParams());
        panel.addView(buttons, matchWrap());
        showDialog(dialog, panel, 680);
    }

    private void openUpdateLink(UpdateInfo info) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl));
            startActivity(intent);
        } catch (Throwable throwable) {
            Toast.makeText(this, "No app can open update link", Toast.LENGTH_LONG).show();
        }
    }

    private void openDownloads() {
        try {
            startActivity(new Intent("android.intent.action.VIEW_DOWNLOADS"));
        } catch (Throwable first) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    private void showToast(final String message) {
        mHandler.post(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show());
    }

    private String normalizeVersion(String value) {
        if (value == null) return "";
        value = value.trim();
        if (value.startsWith("v") || value.startsWith("V")) {
            return value.substring(1);
        }
        return value;
    }

    private int compareVersions(String left, String right) {
        String[] leftParts = normalizeVersion(left).split("\\.");
        String[] rightParts = normalizeVersion(right).split("\\.");
        int count = Math.max(leftParts.length, rightParts.length);
        for (int i = 0; i < count; i++) {
            int l = i < leftParts.length ? parsePart(leftParts[i]) : 0;
            int r = i < rightParts.length ? parsePart(rightParts[i]) : 0;
            if (l != r) return l < r ? -1 : 1;
        }
        return 0;
    }

    private int parsePart(String value) {
        try {
            return Integer.parseInt(value.replaceAll("[^0-9].*$", ""));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static final class UpdateInfo {
        final String version;
        final String apkName;
        final String apkUrl;
        final String releaseNotes;

        UpdateInfo(String version, String apkName, String apkUrl, String releaseNotes) {
            this.version = version;
            this.apkName = apkName;
            this.apkUrl = apkUrl;
            this.releaseNotes = releaseNotes;
        }
    }

    private static final class RpmGaugeView extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mArc = new RectF();
        private final android.graphics.Path mNeedlePath = new android.graphics.Path();
        private float mTargetRpm;
        private float mShownRpm;
        private int mMaxRpm = 7000;
        private long mLastFrameNs;

        RpmGaugeView(Context context) {
            super(context);
        }

        void setRpm(float rpm, int maxRpm) {
            mTargetRpm = Math.max(0f, rpm);
            mMaxRpm = Math.max(3000, maxRpm);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            // Frame-time based needle smoothing: the needle glides toward the
            // live RPM instead of jumping between polls.
            long now = System.nanoTime();
            float dt = mLastFrameNs > 0 ? Math.min(0.10f, (now - mLastFrameNs) / 1_000_000_000f) : 0.016f;
            mLastFrameNs = now;
            float k = 1f - (float) Math.exp(-dt / 0.075f);
            mShownRpm += (mTargetRpm - mShownRpm) * k;

            int width = getWidth();
            int height = getHeight();
            float size = Math.min(width, height) - 20f;
            float cx = width / 2f;
            float cy = height / 2f;
            float radius = size / 2f;

            // face
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(PANEL);
            canvas.drawCircle(cx, cy, radius, mPaint);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(4f);
            mPaint.setColor(Color.rgb(52, 60, 70));
            canvas.drawCircle(cx, cy, radius, mPaint);

            float startAngle = 135f;
            float sweepTotal = 270f;
            int thousands = Math.max(3, Math.round(mMaxRpm / 1000f));
            float redFrac = 0.86f;

            // background track + red zone
            float trackR = radius - 26f;
            mArc.set(cx - trackR, cy - trackR, cx + trackR, cy + trackR);
            mPaint.setStrokeWidth(16f);
            mPaint.setStrokeCap(Paint.Cap.BUTT);
            mPaint.setColor(Color.rgb(40, 46, 54));
            canvas.drawArc(mArc, startAngle, sweepTotal, false, mPaint);
            mPaint.setColor(Color.rgb(150, 44, 50));
            canvas.drawArc(mArc, startAngle + sweepTotal * redFrac, sweepTotal * (1f - redFrac), false, mPaint);

            // live arc
            float frac = Math.min(1f, mShownRpm / mMaxRpm);
            mPaint.setColor(frac >= redFrac ? Color.rgb(238, 84, 84) : ACCENT);
            canvas.drawArc(mArc, startAngle, sweepTotal * frac, false, mPaint);

            // ticks + numerals
            mPaint.setStrokeCap(Paint.Cap.ROUND);
            mPaint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i <= thousands * 2; i++) {
                boolean major = (i % 2) == 0;
                float f = i / (float) (thousands * 2);
                float ang = (float) Math.toRadians(startAngle + sweepTotal * f);
                float outer = radius - 38f;
                float inner = outer - (major ? 20f : 10f);
                mPaint.setStyle(Paint.Style.STROKE);
                mPaint.setStrokeWidth(major ? 5f : 3f);
                mPaint.setColor(f >= redFrac ? Color.rgb(238, 110, 110) : (major ? TEXT : MUTED));
                canvas.drawLine(
                        cx + (float) Math.cos(ang) * inner,
                        cy + (float) Math.sin(ang) * inner,
                        cx + (float) Math.cos(ang) * outer,
                        cy + (float) Math.sin(ang) * outer,
                        mPaint);
                if (major) {
                    int label = i / 2;
                    float tr = inner - 24f;
                    mPaint.setStyle(Paint.Style.FILL);
                    mPaint.setStrokeWidth(0f);
                    mPaint.setTextSize(26f);
                    mPaint.setColor(f >= redFrac ? Color.rgb(238, 110, 110) : TEXT);
                    canvas.drawText(String.valueOf(label),
                            cx + (float) Math.cos(ang) * tr,
                            cy + (float) Math.sin(ang) * tr + 9f,
                            mPaint);
                }
            }

            // needle (tapered)
            float needleAng = (float) Math.toRadians(startAngle + sweepTotal * frac);
            float nx = (float) Math.cos(needleAng);
            float ny = (float) Math.sin(needleAng);
            float px = -ny;
            float py = nx;
            float len = radius - 58f;
            mNeedlePath.reset();
            mNeedlePath.moveTo(cx + nx * len, cy + ny * len);
            mNeedlePath.lineTo(cx - nx * 22f + px * 8f, cy - ny * 22f + py * 8f);
            mNeedlePath.lineTo(cx - nx * 22f - px * 8f, cy - ny * 22f - py * 8f);
            mNeedlePath.close();
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(Color.rgb(238, 84, 84));
            canvas.drawPath(mNeedlePath, mPaint);

            // hub
            mPaint.setColor(PANEL_2);
            canvas.drawCircle(cx, cy, 18f, mPaint);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(3f);
            mPaint.setColor(Color.rgb(64, 72, 82));
            canvas.drawCircle(cx, cy, 18f, mPaint);

            // digital readout
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setStrokeWidth(0f);
            mPaint.setColor(TEXT);
            mPaint.setTextSize(40f);
            canvas.drawText(String.format(Locale.US, "%d", Math.round(mShownRpm / 10f) * 10),
                    cx, cy + radius * 0.52f, mPaint);
            mPaint.setTextSize(18f);
            mPaint.setColor(MUTED);
            canvas.drawText("RPM  (x1000 dial)", cx, cy + radius * 0.52f + 26f, mPaint);

            if (Math.abs(mTargetRpm - mShownRpm) > 4f) {
                invalidate();
            }
        }
    }

    private interface IntValueListener {
        void onValue(int value);
    }
}
