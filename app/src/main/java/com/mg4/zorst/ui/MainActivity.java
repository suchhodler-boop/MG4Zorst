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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.mg4.zorst.diagnostics.DiagnosticLogger;
import com.mg4.zorst.audio.AudioOutputDevices;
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
    private static final String FALLBACK_VERSION = "0.1.100";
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
    private TextView mCurrentEngine, mEngineSummary;
    private View mMainPage;
    private View mGaugePage;
    private GaugeClusterView mCluster;
    private SeekBar mThrottle;
    private SeekBar mSpeed;
    private SeekBar mMaster;
    private boolean mRunning;
    private boolean mManualMode;
    private UpdateInfo mPendingUpdate;
    private boolean mUpdatePromptShowing;
    private boolean mShowingGaugePage;
    private LinearLayout mGaugeControls;
    private final Runnable mHideGaugeControls = () -> mGaugeControls.animate().alpha(0f)
            .setDuration(260).withEndAction(() -> mGaugeControls.setVisibility(View.INVISIBLE)).start();

    private void revealGaugeControls() {
        mHandler.removeCallbacks(mHideGaugeControls);
        mGaugeControls.animate().cancel();
        mGaugeControls.setVisibility(View.VISIBLE);
        mGaugeControls.animate().alpha(1f).setDuration(160).start();
        mHandler.postDelayed(mHideGaugeControls, 5000);
    }
    private float mTouchDownX;
    private float mTouchDownY;
    private int mDiagnosticTaps;
    private long mLastDiagnosticTap;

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
        applyFullscreen();
        mHandler.postDelayed(() -> checkForUpdates(false), 900);
    }

    // Track settings separately so returning to the dials never dismisses update prompts.
    private final java.util.ArrayList<Dialog> settingsDialogs = new java.util.ArrayList<>();

    private Dialog settingsDialog() {
        return new Dialog(this) {
            @Override protected void onStart() {
                super.onStart();
                settingsDialogs.add(this);
            }

            @Override protected void onStop() {
                settingsDialogs.remove(this);
                super.onStop();
            }
        };
    }

    @Override
    protected void onStart() {
        super.onStart();
        // A warm launcher return starts the same activity. Window focus also changes
        // when a dialog closes, so it is not a reliable signal for opening the dials.
        if (getSharedPreferences("dashboard", MODE_PRIVATE).getBoolean("openOnLaunch", false)) {
            for (int i = settingsDialogs.size() - 1; i >= 0; i--) {
                settingsDialogs.get(i).dismiss();
            }
            if (!mShowingGaugePage) showGaugePage(true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        EngineConfig.load(this);
        mHandler.removeCallbacks(mStatusTick);
        mHandler.post(mStatusTick);
        if (mShowingGaugePage) revealGaugeControls();
    }

    @Override
    protected void onPause() {
        mHandler.removeCallbacks(mStatusTick);
        mHandler.removeCallbacks(mHideGaugeControls);
        super.onPause();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            mTouchDownX = event.getX();
            mTouchDownY = event.getY();
            if (mShowingGaugePage) mHandler.removeCallbacks(mHideGaugeControls);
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
        // Dispatch first so tapping a hidden button's position only reveals the controls.
        boolean handled = super.dispatchTouchEvent(event);
        if (mShowingGaugePage && (event.getAction() == MotionEvent.ACTION_UP
                || event.getAction() == MotionEvent.ACTION_CANCEL)) revealGaugeControls();
        return handled;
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

        return shell;
    }

    private LinearLayout buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 28, 48, 20);
        root.setBackgroundColor(BG);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageResource(com.mg4.zorst.R.drawable.ic_launcher);
        icon.setContentDescription("MG4Zorst icon");
        icon.setTooltipText("MG4Zorst");
        icon.setOnClickListener(v -> onDiagnosticIconTap());
        LinearLayout.LayoutParams iconLayout = new LinearLayout.LayoutParams(52, 52);
        iconLayout.rightMargin = 18;
        header.addView(icon, iconLayout);
        TextView brand = label("MG4 EXHAUST", 30, TEXT);
        brand.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        mStatus = label("Stopped", 18, ACCENT);
        header.addView(mStatus, new LinearLayout.LayoutParams(-2, -2));
        root.addView(header, new LinearLayout.LayoutParams(-1, 68));
        View rule = new View(this); rule.setBackgroundColor(Color.rgb(48,60,65));
        root.addView(rule, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout content = new LinearLayout(this);
        content.setPadding(0, 32, 0, 24);
        LinearLayout live = new LinearLayout(this);
        live.setOrientation(LinearLayout.VERTICAL);
        live.setPadding(0, 6, 48, 0);
        live.addView(label("CURRENT ENGINE", 16, MUTED), matchWrap());
        mCurrentEngine = label("", 32, TEXT);
        mCurrentEngine.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        live.addView(mCurrentEngine, matchWrap());
        mEngineSummary = label("", 18, MUTED);
        live.addView(mEngineSummary, matchWrap());
        mTelemetry = label("Telemetry: waiting", 14, MUTED);
        mTelemetry.setMaxLines(3);
        mTelemetry.setEllipsize(android.text.TextUtils.TruncateAt.END);
        live.addView(mTelemetry, new LinearLayout.LayoutParams(-1, 78));
        View space = new View(this);
        live.addView(space, new LinearLayout.LayoutParams(1, 0, 1));
        Button dials = optionButton("Open instruments", true);
        dials.setTextSize(22);
        dials.setOnClickListener(v -> showGaugePage(true));
        live.addView(dials, new LinearLayout.LayoutParams(-1, 74));
        LinearLayout power = new LinearLayout(this);
        Button start = actionButton("Start");
        start.setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_media_play,0,0,0);
        start.setOnClickListener(v -> { mRunning=true; mManualMode=false; startServiceAction(ZorstService.ACTION_START,false); updateStatus(); });
        Button stop = actionButton("Stop");
        stop.setOnClickListener(v -> { mRunning=false; mManualMode=false; startService(new Intent(this,ZorstService.class).setAction(ZorstService.ACTION_STOP)); updateStatus(); });
        power.addView(start,equalButtonParams());power.addView(stop,equalButtonParams());
        live.addView(power,matchWrap());
        content.addView(live,new LinearLayout.LayoutParams(0,-1,0.37f));

        LinearLayout settings = new LinearLayout(this);
        settings.setOrientation(LinearLayout.VERTICAL);
        settings.addView(label("CONFIGURATION",16,MUTED),matchWrap());
        String[] titles={"Engine","Gearbox","Forced Induction","Startup","Test","Diagnostics"};
        int[] icons={android.R.drawable.ic_menu_manage,android.R.drawable.ic_menu_sort_by_size,
                android.R.drawable.ic_menu_compass,android.R.drawable.ic_lock_power_off,
                android.R.drawable.ic_media_play,android.R.drawable.ic_menu_info_details};
        Runnable[] actions={this::showEngineConfigDialog,this::showGearboxDialog,this::showInductionDialog,
                this::showStartupDialog,this::showTestDialog,this::showDiagnosticsDialog};
        for(int row=0;row<3;row++) {
            LinearLayout pair=new LinearLayout(this);
            for(int col=0;col<2;col++) {
                int at=row*2+col;
                Button button=menuButton(titles[at]);
                button.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
                button.setPadding(28,0,28,0);
                button.setTextSize(24);
                button.setCompoundDrawablesWithIntrinsicBounds(icons[at],0,0,0);
                button.setCompoundDrawablePadding(22);
                button.setOnClickListener(v -> actions[at].run());
                LinearLayout.LayoutParams item=new LinearLayout.LayoutParams(0,-1,1);
                item.setMargins(col==0?0:8,8,col==0?8:0,8);
                pair.addView(button,item);
            }
            settings.addView(pair,new LinearLayout.LayoutParams(-1,0,1));
        }
        content.addView(settings,new LinearLayout.LayoutParams(0,-1,.63f));
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        View bottomRule=new View(this);bottomRule.setBackgroundColor(Color.rgb(48,60,65));
        root.addView(bottomRule,new LinearLayout.LayoutParams(-1,1));
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER_VERTICAL);
        Button update=actionButton("Check for Update");update.setOnClickListener(v->checkForUpdates(true));
        footer.addView(update,new LinearLayout.LayoutParams(240,54));
        TextView version=label(PUBLISHED_VERSION_PREFIX+currentVersion(),16,MUTED);
        version.setGravity(Gravity.RIGHT);
        footer.addView(version,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(footer,new LinearLayout.LayoutParams(-1,72));
        return root;
    }

    private LinearLayout buildGaugeLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(24, 0, 24, 0);
        Button back = actionButton("Back");
        back.setOnClickListener(v -> showGaugePage(false));
        toolbar.addView(back, new LinearLayout.LayoutParams(132, 52));
        TextView title = label("MG4 EXHAUST", 21, TEXT);
        title.setPadding(28, 0, 0, 0);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        mCluster = new GaugeClusterView(this);
        int style = getSharedPreferences("dashboard", MODE_PRIVATE).getInt("style", 0);
        mCluster.setStyle(style);
        android.content.SharedPreferences dashboard = getSharedPreferences("dashboard", MODE_PRIVATE);
        boolean mph = dashboard.getBoolean("mph", false);
        mCluster.setMph(mph);
        Button units = optionButton(mph ? "mph" : "km/h", false);
        units.setOnClickListener(v -> {
            boolean next = !dashboard.getBoolean("mph", false);
            dashboard.edit().putBoolean("mph", next).apply();
            units.setText(next ? "mph" : "km/h");
            mCluster.setMph(next);
        });
        LinearLayout.LayoutParams unitSize = new LinearLayout.LayoutParams(144, 52);
        unitSize.rightMargin = 24;
        mGaugeControls = new LinearLayout(this);
        mGaugeControls.addView(units, unitSize);
        String[] styles = {"Classic", "Digital", "Futuristic"};
        Button[] choices = new Button[styles.length];
        for (int i = 0; i < styles.length; i++) {
            final int choice = i;
            choices[i] = optionButton(styles[i], mCluster.getStyle() == i);
            choices[i].setOnClickListener(v -> selectDashboardStyle(choice, choices));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(180, 52);
            size.leftMargin = i == 0 ? 0 : 12;
            mGaugeControls.addView(choices[i], size);
        }
        toolbar.addView(mGaugeControls, new LinearLayout.LayoutParams(-2, 52));
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, 64));
        root.addView(mCluster, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private void selectDashboardStyle(int style, Button[] choices) {
        if (style != mCluster.getStyle()) mCluster.startSequence();
        mCluster.setStyle(style);
        getSharedPreferences("dashboard", MODE_PRIVATE).edit().putInt("style", style).apply();
        for (int i = 0; i < choices.length; i++) {
            choices[i].setBackground(round(style == i ? ACCENT : PANEL_2, 8, PANEL_2));
            choices[i].setTextColor(style == i ? BG : TEXT);
        }
    }

    private boolean audioDiagnosticsEnabled() {
        return getSharedPreferences("developer_tools", MODE_PRIVATE)
                .getBoolean("audio_diagnostics", false);
    }

    private void onDiagnosticIconTap() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - mLastDiagnosticTap > 3000) mDiagnosticTaps = 0;
        mLastDiagnosticTap = now;
        if (++mDiagnosticTaps < 10) return;
        mDiagnosticTaps = 0;
        boolean enabled = !audioDiagnosticsEnabled();
        getSharedPreferences("developer_tools", MODE_PRIVATE).edit()
                .putBoolean("audio_diagnostics", enabled).apply();
        Toast.makeText(this, enabled ? "Audio diagnostics enabled" : "Audio diagnostics hidden",
                Toast.LENGTH_SHORT).show();
    }

    private void showStartupDialog() {
        EngineConfig.load(this);
        final Dialog dialog = settingsDialog();
        LinearLayout panel = dialogPanel("STARTUP & VOLUME", "");
        LinearLayout startupColumns = new LinearLayout(this);
        LinearLayout levels = configColumn("Levels");
        LinearLayout automation = configColumn("Playback & automation");
        startupColumns.addView(levels, columnParams());
        startupColumns.addView(automation, columnParams());
        panel.addView(startupColumns, matchWrap());

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        automation.addView(actions, matchWrap());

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
        SeekBar carVolume = addSlider(levels, "Car mode volume", Math.round(config.carVolume * 100f), 0, 500);
        boolean sc = config.inductionMode == EngineConfig.SUPERCHARGER;
        SeekBar turboVolume = addSlider(levels, sc ? "Whine volume" : "Turbo volume",
                sc ? config.whineVolume : config.turboVolume, 0, 100);
        turboVolume.setEnabled(EngineConfig.supportsTurbo(config.engineLayout));
        CheckBox autoOn = check("Auto start on", config.autoStartOn);
        CheckBox autoDrive = check("Auto start drive", config.autoStartDrive);
        automation.addView(autoOn, matchWrap());
        automation.addView(autoDrive, matchWrap());
        android.content.SharedPreferences dashboard = getSharedPreferences("dashboard", MODE_PRIVATE);
        CheckBox instruments = check("Open dials when app opens", dashboard.getBoolean("openOnLaunch", false));
        instruments.setOnCheckedChangeListener((v, checked) ->
                dashboard.edit().putBoolean("openOnLaunch", checked).apply());
        automation.addView(instruments, matchWrap());
        CheckBox sounds = check("Startup & shutdown sounds", config.startSounds);
        sounds.setOnCheckedChangeListener((v, checked) -> {
            EngineConfig.setStartSounds(checked);
            EngineConfig.save(this);
        });
        automation.addView(sounds, matchWrap());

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
        showDialog(dialog, panel, 1100);
    }

    private void showTestDialog() {
        final Dialog dialog = settingsDialog();
        LinearLayout panel = dialogPanel("TEST", "");
        LinearLayout testColumns = new LinearLayout(this);
        LinearLayout inputs = configColumn("Manual inputs");
        LinearLayout controls = configColumn("Playback");
        testColumns.addView(inputs, columnParams());
        testColumns.addView(controls, columnParams());
        panel.addView(testColumns, matchWrap());

        mThrottle = addSlider(inputs, "Throttle", 0, 0, 100);
        mSpeed = addSlider(inputs, "Speed", 0, 0, 220);
        mMaster = addSlider(inputs, "Volume", Math.round(SignalState.getMasterVolume() * 100f), 0, 500);

        EngineConfig.Snapshot config = EngineConfig.snapshot();
        boolean turboOk = EngineConfig.supportsTurbo(config.engineLayout);
        Button induction = actionButton("Forced Induction");
        induction.setEnabled(turboOk);
        induction.setOnClickListener(v -> showInductionDialog());
        controls.addView(induction, matchWrap());
        LinearLayout gears = new LinearLayout(this);
        gears.setOrientation(LinearLayout.HORIZONTAL);
        gears.setGravity(Gravity.CENTER);
        controls.addView(gears, matchWrap());
        Button gearbox = actionButton("Gearbox");
        gearbox.setOnClickListener(v -> showGearboxDialog());
        gears.addView(gearbox, equalButtonParams());

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        controls.addView(buttons, matchWrap());

        Button run = actionButton("Run Test");
        run.setOnClickListener(v -> {
            mRunning = true;
            mManualMode = true;
            pushTestSignal(true);
            updateStatus();
        });
        buttons.addView(run, equalButtonParams());

        Button turboTest = actionButton("Induction Test");
        turboTest.setEnabled(turboOk);
        turboTest.setOnClickListener(v -> {
            if (!EngineConfig.supportsTurbo(EngineConfig.snapshot().engineLayout)) return;
            runInductionTest();
        });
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

        if (audioDiagnosticsEnabled()) {
            Button route = actionButton("Audio route test");
            route.setOnClickListener(v -> showAudioRouteDialog());
            controls.addView(route, centeredButtonParams());
        }

        showDialog(dialog, panel, 1200);
    }

    private void showSynthModeDialog() {
        final Dialog dialog = settingsDialog();
        LinearLayout panel = dialogPanel("SYNTH MODES", "Use these to isolate the crackle source");

        EngineConfig.Snapshot config = EngineConfig.snapshot();
        int[] modes = {
                EngineConfig.SYNTH_ENGINE,
                EngineConfig.SYNTH_CLEAN_TONE,
                EngineConfig.SYNTH_NO_NOISE,
                EngineConfig.SYNTH_PULSE_ONLY,
                EngineConfig.SYNTH_RUMBLE_ONLY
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
        if (!audioDiagnosticsEnabled()) return;
        final Dialog dialog = settingsDialog();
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
        if (!audioDiagnosticsEnabled()) return;
        SignalState.setAudioRoute(route);
        SignalState.setMasterVolume(1f);
        if (mMaster != null) {
            mMaster.setProgress(100);
        }

        Intent stop = new Intent(this, ZorstService.class);
        stop.putExtra("immediate", true);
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
        final Dialog dialog = settingsDialog();
        LinearLayout panel = dialogPanel("ENGINE CONFIGURATION", "");

        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        columns.setPadding(0, 4, 0, 4);

        EngineConfig.Snapshot snapshot = EngineConfig.snapshot();
        if (EngineConfig.supportsTurbo(snapshot.engineLayout)) {
            LinearLayout heading = (LinearLayout) panel.getChildAt(0);
            LinearLayout induction = new LinearLayout(this);
            induction.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, 56);
            params.rightMargin = 32;
            heading.addView(induction, 1, params);
            drawEngineInduction(induction);
        }
        LinearLayout left = configColumn("Engine");
        int[] engineOptions = {
                EngineConfig.ENGINE_3_CYL,
                EngineConfig.ENGINE_STRAIGHT_4,
                EngineConfig.ENGINE_TURBO_4,
                EngineConfig.ENGINE_FLAT_4,
                EngineConfig.ENGINE_STRAIGHT_6,
                EngineConfig.ENGINE_DIESEL_I6,
                EngineConfig.ENGINE_FLAT_6,
                EngineConfig.ENGINE_V6,
                EngineConfig.ENGINE_V8_FLAT,
                EngineConfig.ENGINE_V8,
                EngineConfig.ENGINE_V8_TWIN_TURBO,
                EngineConfig.ENGINE_V10,
                EngineConfig.ENGINE_F1_V10,
                EngineConfig.ENGINE_V12,
                EngineConfig.ENGINE_VOLVO_5,
                EngineConfig.ENGINE_ROTARY,
                EngineConfig.ENGINE_FUTURISTIC,
                EngineConfig.ENGINE_FUTURISTIC_B
        };
        // 3 columns × 6 rows fits the dialog with no scrolling.
        LinearLayout engineRow = null;
        for (int i = 0; i < engineOptions.length; i++) {
            if (i % 3 == 0) { engineRow = new LinearLayout(this); left.addView(engineRow, matchWrap()); }
            final int engine = engineOptions[i];
            Button b = optionButton(EngineConfig.engineName(engine), snapshot.engineLayout == engine);
            b.setTextSize(19f);
            b.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            b.setPadding(8, 10, 8, 10);
            b.setOnClickListener(v -> {
                EngineConfig.setEngineLayout(engine);
                EngineConfig.save(this);
                if (!mManualMode) {
                    SignalState.setMasterVolume(EngineConfig.snapshot().carVolume);
                }
                updateStatus();
                dialog.dismiss();
                showEngineConfigDialog();
            });
            LinearLayout.LayoutParams engineCell = new LinearLayout.LayoutParams(0, 72, 1);
            engineCell.setMargins(4, 4, 4, 4);
            engineRow.addView(b, engineCell);
        }
        columns.addView(left, new LinearLayout.LayoutParams(0, -2, 1.85f));
        LinearLayout character = configColumn("Character");
        boolean combustionCharacter = EngineConfig.supportsCombustionCharacter(snapshot.engineLayout);
        if (combustionCharacter) {
            for (int mode = 0; mode < 2; mode++) {
                final boolean cam = mode == 1;
                Button choice = optionButton(cam ? "Lumpy cam" : "Smooth", cam == snapshot.lumpyCam);
                choice.setOnClickListener(v -> {
                    EngineConfig.setEngineType(!cam, cam, EngineConfig.snapshot().lumpyIdle);
                    EngineConfig.save(this);
                    dialog.dismiss();
                    showEngineConfigDialog();
                });
                character.addView(choice, matchButtonParams());
            }
            CheckBox idle = check("Lumpy idle", snapshot.lumpyIdle);
            idle.setOnCheckedChangeListener((button, enabled) -> {
                EngineConfig.Snapshot current = EngineConfig.snapshot();
                EngineConfig.setEngineType(current.smooth, current.lumpyCam, enabled);
                EngineConfig.save(this);
            });
            character.addView(idle, matchWrap());
        } else {
            String voiceLabel = snapshot.engineLayout == EngineConfig.ENGINE_FUTURISTIC_B
                    ? "Orbit EV (futuristic)" : "Electric swell voice";
            character.addView(label(voiceLabel, 16, TEXT), matchWrap());
            character.addView(label("Cam / idle character N/A", 14, MUTED), matchWrap());
        }
        if (!EngineConfig.supportsTurbo(snapshot.engineLayout)) {
            character.addView(label("No turbo", 16, TEXT), matchWrap());
            character.addView(label("Forced induction is unavailable for this engine", 14, MUTED), matchWrap());
        }
        // Same 0..500 scale as Startup; stored per selected engine.
        String engineVolumeLabel = EngineConfig.engineName(snapshot.engineLayout) + ": Car Volume";
        character.addView(label("This slider sets and saves volume for this specific engine", 13, MUTED), matchWrap());
        addSlider(character, engineVolumeLabel, Math.round(snapshot.carVolume * 100f), 0, 500);
        character.addView(label("Maximum RPM", 16, TEXT), matchWrap());
        LinearLayout rpm = new LinearLayout(this);
        final int[] limit = {snapshot.maxRpm};
        final int rpmCeiling = snapshot.engineLayout == EngineConfig.ENGINE_F1_V10 ? 19000 : 12000;
        TextView rpmValue = label(String.valueOf(limit[0]), 20, TEXT);
        rpmValue.setGravity(Gravity.CENTER);
        Button minus = actionButton("-");
        Button plus = actionButton("+");
        minus.setOnClickListener(v -> { limit[0] = Math.max(3000, limit[0] - 500); rpmValue.setText(String.valueOf(limit[0])); EngineConfig.setMaxRpm(limit[0]); EngineConfig.save(this); });
        plus.setOnClickListener(v -> { limit[0] = Math.min(rpmCeiling, limit[0] + 500); rpmValue.setText(String.valueOf(limit[0])); EngineConfig.setMaxRpm(limit[0]); EngineConfig.save(this); });
        rpm.addView(minus, equalButtonParams());
        rpm.addView(rpmValue, new LinearLayout.LayoutParams(0, 64, 1));
        rpm.addView(plus, equalButtonParams());
        character.addView(rpm, matchWrap());
        columns.addView(character, columnParams());

        panel.addView(columns, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 1360);
    }

    private void showGearboxDialog() {
        EngineConfig.load(this);
        final Dialog dialog = settingsDialog();
        EngineConfig.Snapshot snapshot = EngineConfig.snapshot();
        boolean boxed = EngineConfig.hasGearbox(snapshot.gearMode);
        LinearLayout panel = dialogPanel("GEARBOX", boxed ? "6-speed automatic" : "No gearbox / direct drive");
        ScrollView scroll = new ScrollView(this);
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.VERTICAL);

        Button none = optionButton("No gearbox", !boxed);
        none.setOnClickListener(v -> {
            EngineConfig.setGears(0);
            EngineConfig.setFollowDriveMode(false);
            EngineConfig.save(this);
            dialog.dismiss();
            showGearboxDialog();
        });
        choices.addView(none, matchButtonParams());

        int[] modes = {EngineConfig.SHIFT_STYLE_ECO, EngineConfig.SHIFT_STYLE_NORMAL,
                EngineConfig.SHIFT_STYLE_SPORTS, EngineConfig.SHIFT_STYLE_LIMITER};
        String[] names = {"Early", "Normal", "Sport", "Hold to limiter"};
        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            boolean selected = boxed && snapshot.shiftStyle == mode;
            Button choice = optionButton(names[i], selected);
            choice.setOnClickListener(v -> {
                EngineConfig.setGears(6);
                EngineConfig.setShiftStyle(mode);
                EngineConfig.setFollowDriveMode(false);
                EngineConfig.save(this);
                dialog.dismiss();
                showGearboxDialog();
            });
            choices.addView(choice, matchButtonParams());
        }
        CheckBox follow = check("Follow car drive mode", snapshot.followDriveMode && boxed);
        follow.setEnabled(boxed);
        follow.setOnCheckedChangeListener((button, enabled) -> {
            if (!EngineConfig.hasGearbox(EngineConfig.snapshot().gearMode)) return;
            EngineConfig.setFollowDriveMode(enabled);
            EngineConfig.save(this);
        });
        choices.addView(follow, matchWrap());
        if (!boxed) {
            choices.addView(label("Continuous RPM from speed and pedal. No shift sounds.", 14, MUTED), matchWrap());
        }
        scroll.addView(choices);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 420));
        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 760);
    }

    private void drawEngineInduction(LinearLayout row) {
        row.removeAllViews();
        int selected = EngineConfig.snapshot().inductionMode;
        String[] names = {"NA", "Turbo", "Supercharger"};
        for (int mode = 0; mode < names.length; mode++) {
            final int value = mode;
            Button button = optionButton(names[mode], mode == selected);
            button.setSelected(mode == selected);
            button.setPadding(16, 0, 16, 0);
            if (mode == EngineConfig.NONE) {
                button.setContentDescription("Naturally aspirated");
                button.setTooltipText("Naturally aspirated");
            }
            button.setOnClickListener(v -> {
                if (value == selected) return;
                EngineConfig.setInduction(value);
                EngineConfig.save(this);
                drawEngineInduction(row);
                updateStatus();
            });
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(
                    mode == EngineConfig.SUPERCHARGER ? 202 : 122, 52);
            cell.rightMargin = 8;
            row.addView(button, cell);
        }
        android.widget.ImageButton tune = new android.widget.ImageButton(this);
        tune.setImageResource(android.R.drawable.ic_menu_manage);
        tune.setImageTintList(android.content.res.ColorStateList.valueOf(TEXT));
        tune.setBackground(round(PANEL_2, 6, PANEL_2));
        tune.setContentDescription("Forced induction settings");
        tune.setTooltipText("Forced induction settings");
        tune.setOnClickListener(v -> showInductionDialog(() -> drawEngineInduction(row)));
        row.addView(tune, new LinearLayout.LayoutParams(58, 52));
    }

    private void showInductionDialog() {
        showInductionDialog(null);
    }

    private void showInductionDialog(Runnable onClose) {
        EngineConfig.load(this);
        Dialog dialog = settingsDialog();
        if (onClose != null) dialog.setOnDismissListener(d -> onClose.run());
        LinearLayout panel = dialogPanel("FORCED INDUCTION", "");
        LinearLayout heading = (LinearLayout) panel.getChildAt(0);
        EngineConfig.Snapshot current = EngineConfig.snapshot();
        TextView engine = label(EngineConfig.engineName(current.engineLayout), 20, MUTED);
        engine.setPadding(0, 0, 32, 0);
        heading.addView(engine, 1);
        if (!EngineConfig.supportsTurbo(current.engineLayout)) {
            panel.addView(label("Forced induction is unavailable for this engine.", 20, MUTED));
        } else {
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(8, 18, 8, 0);
            panel.addView(body, matchWrap());
            drawInduction(body);
            TextView saved = label("Saved per engine", 17, MUTED);
            saved.setPadding(16, 12, 0, 0);
            panel.addView(saved, matchWrap());
        }
        showDialog(dialog, panel, 1360);
    }

    private void inductionChoice(LinearLayout body, LinearLayout group, String name, boolean selected,
                                 Runnable select, int height) {
        Button button = optionButton(name, selected);
        button.setTextSize(21);
        button.setOnClickListener(v -> {
            if (selected) return;
            select.run();
            EngineConfig.save(this);
            drawInduction(body);
            updateStatus();
        });
        boolean horizontal = group.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(horizontal ? 0 : -1, height,
                horizontal ? 1 : 0);
        lp.setMargins(6, 5, 6, 5);
        group.addView(button, lp);
    }

    private void drawInduction(LinearLayout body) {
        body.removeAllViews();
        EngineConfig.Snapshot s = EngineConfig.snapshot();
        LinearLayout modes = new LinearLayout(this);
        body.addView(modes, matchWrap());
        String[] names = {"None", "Turbo", "Supercharger"};
        for (int i=0; i<names.length; i++) {
            final int mode = i;
            inductionChoice(body, modes, names[i], s.inductionMode == mode,
                    () -> EngineConfig.setInduction(mode), 74);
        }
        boolean sc = s.inductionMode == EngineConfig.SUPERCHARGER;
        LinearLayout columns = new LinearLayout(this);
        columns.setPadding(0, 24, 0, 8);
        columns.setMinimumHeight(390);
        body.addView(columns, matchWrap());
        if (s.inductionMode == EngineConfig.NONE) {
            TextView none = label("Naturally aspirated", 24, MUTED);
            none.setGravity(Gravity.CENTER);
            columns.addView(none, new LinearLayout.LayoutParams(-1,-1));
            return;
        }
        LinearLayout styles = configColumn(sc ? "Supercharger style" : "Blowoff type");
        LinearLayout tuning = configColumn("Tuning");
        columns.addView(styles, new LinearLayout.LayoutParams(0,-2,42));
        View line = new View(this);
        line.setBackgroundColor(Color.rgb(58, 66, 76));
        LinearLayout.LayoutParams divider = new LinearLayout.LayoutParams(1,-1);
        divider.setMargins(28, 14, 28, 14);
        columns.addView(line, divider);
        columns.addView(tuning, new LinearLayout.LayoutParams(0,-2,56));
        String[] options = sc ? new String[]{"Hellcat", "Classic Roots", "Street Blower"}
                : new String[]{"Standard BOV", "Flutter", "Surge", "Snap"};
        for (int i=0; i<options.length; i++) {
            final int style = i;
            inductionChoice(body, styles, options[i], (sc ? s.blowerStyle : s.blowoffStyle) == i,
                    () -> {
                        if (sc) EngineConfig.setBlower(style);
                        else EngineConfig.setBlowoff(style);
                    }, sc ? 82 : 59);
        }
        inductionSlider(tuning, sc ? "Whine volume" : "Turbo volume", sc ? s.whineVolume : s.turboVolume,
                false, sc ? EngineConfig::setWhine : EngineConfig::setTurboVolume);
        if (sc) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(label("Pulley ratio", 21, TEXT), new LinearLayout.LayoutParams(0,-2,1));
            TextView value = label(ratioLabel(s.pulleyRatio), 22, TEXT);
            value.setGravity(Gravity.CENTER);
            for (int step : new int[]{-1,1}) {
                Button adjust = actionButton(step < 0 ? "-" : "+");
                adjust.setContentDescription(step < 0 ? "Decrease pulley ratio" : "Increase pulley ratio");
                adjust.setOnClickListener(v -> {
                    EngineConfig.setPulley(EngineConfig.snapshot().pulleyRatio + step * 5);
                    value.setText(ratioLabel(EngineConfig.snapshot().pulleyRatio));
                    EngineConfig.save(this);
                });
                row.addView(adjust, new LinearLayout.LayoutParams(106,64));
                if (step < 0) row.addView(value, new LinearLayout.LayoutParams(164,64));
            }
            tuning.addView(row, new LinearLayout.LayoutParams(-1,80));
        }
        inductionSlider(tuning, "Peak boost", s.peakTenths, true, EngineConfig::setPeak);
    }

    private String ratioLabel(int value) {
        return String.format(Locale.US, "%.2f : 1", value / 100.0);
    }

    private void inductionSlider(LinearLayout column, String name, int initial, boolean bar, IntValueListener apply) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, 10, 0, 0);
        row.addView(label(name, 21, TEXT), new LinearLayout.LayoutParams(0,-2,1));
        TextView number = label("", 22, ACCENT);
        row.addView(number);
        column.addView(row, matchWrap());
        SeekBar seek = new SeekBar(this);
        seek.setContentDescription(name);
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.rgb(86,218,244)));
        int min = bar ? 1 : 0;
        seek.setMax(bar ? 9 : 100);
        seek.setProgress(initial-min);
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar slider, int progress, boolean user) {
                int value = min+progress;
                number.setText(bar ? String.format(Locale.US,"%.1f bar",value/10.0) : value+"%");
                if (user) {
                    apply.onValue(value);
                    EngineConfig.save(MainActivity.this);
                }
            }
            public void onStartTrackingTouch(SeekBar seek) {}
            public void onStopTrackingTouch(SeekBar seek) {}
        };
        listener.onProgressChanged(seek, initial-min, false);
        seek.setOnSeekBarChangeListener(listener);
        column.addView(seek, new LinearLayout.LayoutParams(-1,58));
    }

    private void showAdvancedAudioDialog() {
        EngineConfig.load(this);
        final Dialog dialog = settingsDialog();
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

        final Dialog dialog = settingsDialog();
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

        if (audioDiagnosticsEnabled()) {
            Button route = actionButton("Audio Route Test");
            route.setOnClickListener(v -> showAudioRouteDialog());
            panel.addView(route, centeredButtonParams());
        }

        Button output = actionButton("Output device");
        output.setOnClickListener(v -> showAudioOutputDialog());
        panel.addView(output, centeredButtonParams());

        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        showDialog(dialog, panel, 760);
    }

    private void showAudioOutputDialog() {
        final Dialog dialog = settingsDialog();
        LinearLayout panel = dialogPanel("OUTPUT DEVICE", "");
        TextView route = label("Stream: " + SignalState.getAudioRouteName(), 16, TEXT);
        panel.addView(route, matchWrap());
        TextView status = label(SignalState.getAudioOutputStatus(), 14, TEXT);
        panel.addView(status, matchWrap());
        ScrollView scroll = new ScrollView(this);
        LinearLayout devices = new LinearLayout(this);
        devices.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(devices);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 160));
        Runnable refresh = () -> {
            devices.removeAllViews();
            android.content.SharedPreferences prefs = AudioOutputDevices.preferences(this);
            Button system = optionButton("System default", prefs.getInt("type", -1) < 0);
            system.setOnClickListener(v -> AudioOutputDevices.select(this, null));
            devices.addView(system, matchButtonParams());
            try {
                android.media.AudioDeviceInfo[] available = AudioOutputDevices.outputs(this);
                int selectedId = AudioOutputDevices.selectedId(this, available);
                for (android.media.AudioDeviceInfo device : available) {
                    Button choice = optionButton(AudioOutputDevices.label(device), device.getId() == selectedId);
                    choice.setTextSize(14);
                    choice.setSingleLine(false);
                    choice.setOnClickListener(v -> AudioOutputDevices.select(this, device));
                    devices.addView(choice, new LinearLayout.LayoutParams(-1, -2));
                }
                if (available.length == 0) devices.addView(label("No output devices reported", 14, MUTED), matchWrap());
            } catch (RuntimeException error) {
                devices.addView(label("Cannot read outputs: " + error.getMessage(), 14, MUTED), matchWrap());
            }
        };
        android.media.AudioManager manager = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        android.media.AudioDeviceCallback changes = new android.media.AudioDeviceCallback() {
            @Override public void onAudioDevicesAdded(android.media.AudioDeviceInfo[] added) { refresh.run(); }
            @Override public void onAudioDevicesRemoved(android.media.AudioDeviceInfo[] removed) { refresh.run(); }
        };
        android.content.SharedPreferences.OnSharedPreferenceChangeListener selection = (p, key) -> {
            if ("request".equals(key)) refresh.run();
        };
        AudioOutputDevices.preferences(this).registerOnSharedPreferenceChangeListener(selection);
        manager.registerAudioDeviceCallback(changes, mHandler);
        Runnable update = new Runnable() {
            public void run() {
                status.setText(SignalState.getAudioOutputStatus());
                route.setText("Stream: " + SignalState.getAudioRouteName());
                mHandler.postDelayed(this, 500);
            }
        };
        LinearLayout actions = new LinearLayout(this);
        Button test = actionButton("Test output");
        test.setOnClickListener(v -> {
            mRunning = true; mManualMode = true;
            sendTestSignal(0, 0, 0, Math.min(1f, SignalState.getMasterVolume()), true);
        });
        actions.addView(test, equalButtonParams());
        Button stop = actionButton("Stop test");
        stop.setOnClickListener(v -> {
            mRunning = false; mManualMode = false;
            startService(new Intent(this, ZorstService.class).setAction(ZorstService.ACTION_STOP).putExtra("immediate", true));
            SignalState.setMasterVolume(EngineConfig.snapshot().carVolume);
            updateStatus();
        });
        actions.addView(stop, equalButtonParams());
        panel.addView(actions, matchWrap());
        actions.setVisibility(audioDiagnosticsEnabled() ? View.VISIBLE : View.GONE);
        LinearLayout tools = new LinearLayout(this);
        Button streams = actionButton("Stream test");
        streams.setOnClickListener(v -> showAudioRouteDialog());
        tools.addView(streams, equalButtonParams());
        streams.setVisibility(audioDiagnosticsEnabled() ? View.VISIBLE : View.GONE);
        Button bluetooth = actionButton("Bluetooth settings");
        bluetooth.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
            catch (RuntimeException error) { Toast.makeText(this, "Bluetooth settings unavailable", Toast.LENGTH_SHORT).show(); }
        });
        tools.addView(bluetooth, equalButtonParams());
        panel.addView(tools, matchWrap());
        Button close = actionButton("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close, centeredButtonParams());
        dialog.setOnDismissListener(d -> {
            mHandler.removeCallbacks(update);
            manager.unregisterAudioDeviceCallback(changes);
            AudioOutputDevices.preferences(this).unregisterOnSharedPreferenceChangeListener(selection);
        });
        refresh.run();
        ScrollView popup = new ScrollView(this);
        popup.setFillViewport(true);
        popup.addView(panel);
        showDialog(dialog, popup, 1120);
        mHandler.post(update);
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
        TextView value = label("", 18, TEXT);
        root.addView(value, matchWrap());

        SeekBar seek = new SeekBar(this);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.rgb(95,207,237)));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        seek.setMinimumHeight(56);
        seek.setMax(max - min);
        seek.setProgress(progress - min);
        seek.setPadding(0, 4, 0, 18);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int valueProgress, boolean fromUser) {
                int actual = min + valueProgress;
                value.setText(String.format(Locale.US, "%s: %d", name, actual));
                if ("Car mode volume".equals(name) || name.endsWith(": Car Volume")) {
                    EngineConfig.setCarVolume(actual / 100f);
                    EngineConfig.save(MainActivity.this);
                    if (!mManualMode) {
                        SignalState.setMasterVolume(actual / 100f);
                    }
                }
                if ("Whine volume".equals(name)) {
                    EngineConfig.setWhine(actual);
                    EngineConfig.save(MainActivity.this);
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

    private void runInductionTest() {
        if (EngineConfig.snapshot().inductionMode == EngineConfig.NONE) {
            showInductionDialog();
            return;
        }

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
        if (mCurrentEngine != null) {
            mCurrentEngine.setText(EngineConfig.engineName(config.engineLayout));
            String aspiration = !EngineConfig.supportsTurbo(config.engineLayout) ? "No turbo"
                    : config.inductionMode == EngineConfig.SUPERCHARGER ? "Supercharged" : config.turbo ? "Turbo" : "Naturally aspirated";
            mEngineSummary.setText(config.maxRpm + " RPM limit  /  " + aspiration);
        }
        String mode = mRunning ? (mManualMode ? "Running - test" : "Running - car") : "Stopped";
        if (config.autoStartDrive) mode += " / auto drive";
        else if (config.autoStartOn) mode += " / auto on";
        mStatus.setText(mode);
        if (mTelemetry != null) {
            mTelemetry.setText(SignalState.getTelemetryStatus());
        }
        float rpm = SignalState.getAudioRpm();
        int maxRpm = Math.max(3000, config.maxRpm);
        if (mCluster != null && mShowingGaugePage) {
            DriveSignal signal = SignalState.getSignal();
            boolean showBoost = EngineConfig.supportsTurbo(config.engineLayout) && config.inductionMode != EngineConfig.NONE;
            mCluster.setValues(rpm, maxRpm, signal.speedKmh, signal.throttle01,
                    displayGear(config), EngineConfig.engineName(config.engineLayout),
                    signal.driveMode < 0 ? (mManualMode ? "TEST" : "DRIVE MODE --") : SignalState.driveModeName(signal.driveMode),
                    showBoost, SignalState.getAudioBoost());
        }
    }

    private String displayGear(EngineConfig.Snapshot config) {
        DriveSignal signal = SignalState.getSignal();
        if (signal.gear == 1) {
            return "P";
        }
        if (signal.gear == 2) {
            return "R";
        }
        if (signal.gear == 3) return "N";
        if (config.gearMode == 0) {
            return "D";
        }
        return String.format(Locale.US, "%d", Math.max(1, Math.min(6, SignalState.getAudioGear())));
    }

    private void showGaugePage(boolean show) {
        mShowingGaugePage = show;
        if (show) revealGaugeControls();
        else mHandler.removeCallbacks(mHideGaugeControls);
        applyFullscreen();
        if (mMainPage != null) {
            mMainPage.setVisibility(show ? View.GONE : View.VISIBLE);
        }
        if (mGaugePage != null) {
            mGaugePage.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        updateStatus();
        if (show) mCluster.startSequence();
    }

    private void applyFullscreen() {
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) applyFullscreen();
    }

    @Override public void onBackPressed() {
        if (mShowingGaugePage) showGaugePage(false); else super.onBackPressed();
    }

    private LinearLayout dialogPanel(String titleText, String subtitle) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(32, 20, 32, 24);
        panel.setBackground(round(PANEL, 8, Color.rgb(58, 66, 76)));

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(titleText, 24, TEXT);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.ImageButton close = new android.widget.ImageButton(this);
        close.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
        close.setImageTintList(android.content.res.ColorStateList.valueOf(TEXT));
        close.setBackground(round(PANEL_2, 6, PANEL_2));
        close.setContentDescription("Close"); close.setTooltipText("Close"); close.setTag("dialog-close");
        heading.addView(close, new LinearLayout.LayoutParams(52, 52));
        panel.addView(heading, matchWrap());
        TextView sub = label(subtitle, 13, MUTED);
        sub.setGravity(Gravity.LEFT);
        if (!subtitle.isEmpty()) panel.addView(sub, matchWrap());
        return panel;
    }

    private LinearLayout configColumn(String title) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(12, 10, 12, 10);
        TextView label = label(title.toUpperCase(Locale.US), 17, MUTED);
        label.setGravity(Gravity.LEFT);
        col.addView(label, matchWrap());
        return col;
    }

    private Button menuButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(18);
        b.setTextColor(TEXT);
        b.setAllCaps(false);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x2245d5a6),
                round(PANEL_2, 8, Color.rgb(58, 70, 78)), null));
        b.setLetterSpacing(0);
        b.setMinHeight(52);
        b.setElevation(0);
        return b;
    }

    private Button actionButton(String text) {
        Button b = menuButton(text);
        b.setTextSize(18);
        return b;
    }

    private Button optionButton(String text, boolean selected) {
        Button b = actionButton(text);
        b.setTextColor(selected ? Color.rgb(8, 16, 14) : TEXT);
        b.setBackground(round(selected ? ACCENT : PANEL_2, 6, selected ? ACCENT : Color.rgb(62, 70, 82)));
        return b;
    }

    private CheckBox check(String text, boolean checked) {
        CheckBox c = new CheckBox(this);
        c.setText(text);
        c.setTextSize(18);
        c.setMinHeight(56);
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
            case EngineConfig.SYNTH_HYBRID_V6:
                return "Hybrid V6";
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
        View close = content.findViewWithTag("dialog-close");
        if (close != null) close.setOnClickListener(v -> dialog.dismiss());
        View panel = content instanceof ScrollView ? ((ScrollView) content).getChildAt(0) : content;
        if (panel instanceof LinearLayout) {
            LinearLayout layout = (LinearLayout) panel;
            for (int i = layout.getChildCount() - 1; i >= 0; i--) {
                View child = layout.getChildAt(i);
                if (child instanceof Button && "Close".contentEquals(((Button) child).getText())) layout.removeViewAt(i);
            }
        }
        ScrollView viewport;
        if (content instanceof ScrollView) viewport = (ScrollView) content;
        else { viewport = new ScrollView(this); viewport.addView(content); }
        viewport.setFillViewport(true);
        dialog.setContentView(viewport);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
        Window shown = dialog.getWindow();
        if (shown != null) {
            shown.getDecorView().setPadding(0, 0, 0, 0);
            android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
            int available = metrics.heightPixels - 48;
            int dialogWidth = Math.min(width + 160, metrics.widthPixels - 64);
            viewport.measure(View.MeasureSpec.makeMeasureSpec(dialogWidth, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(available, View.MeasureSpec.AT_MOST));
            shown.setLayout(dialogWidth, Math.min(available, viewport.getMeasuredHeight()));
            shown.setDimAmount(.72f);
            shown.setBackgroundDrawableResource(android.R.color.transparent);
            shown.getDecorView().setSystemUiVisibility(getWindow().getDecorView().getSystemUiVisibility());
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


    private interface IntValueListener {
        void onValue(int value);
    }
}
