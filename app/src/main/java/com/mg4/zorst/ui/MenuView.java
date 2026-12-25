package com.mg4.zorst.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

import com.mg4.zorst.telemetry.EngineConfig;

import java.util.Locale;

/** Main page and the settings pages behind it. Each setting lives on one page only. */
final class MenuView extends TouchPanel {
    interface Host {
        /** A setting changed: save it and apply it to the sound. */
        void changed();
        /** Volume moved under a finger: apply it now, save later. */
        void volume();
        void play(boolean on);
        boolean option(int option);
        void option(int option, boolean on);
        void open(int action);
        String version();
    }

    static final int HOME = 0, ENGINES = 1, TUNING = 2, INDUCTION = 3, TRANSMISSION = 4, LEVELS = 5, MORE = 6;
    static final int START_ON = 0, START_DRIVE = 1, STOP_PARK = 2, DIALS_FIRST = 3, START_SOUNDS = 4, REMOTE = 5;
    static final int SHOW_DIALS = 100, SHOW_PROFILES = 101, SHOW_TEST = 102, SHOW_DIAGNOSTICS = 103,
            SHOW_UPDATES = 104, APP_ICON = 105;

    private static final int GO = 1, BACK = 2, STEP = 3, PLAYING = 4, PICK = 5, CAM = 6, IDLE = 7, OVERRUN = 8,
            OWN_OVERRUN = 9, RPM = 10, OPTION = 11, TYPE = 12, STYLE = 13, OWN_INDUCTION = 14, PULLEY = 15,
            GEAR_SOUND = 16, OWN_GEAR_SOUND = 17, GEARS = 18, SHIFTS = 19, LAUNCH = 20;
    private static final int ENGINE_LEVEL = 30, TURBO_LEVEL = 31, BLOWOFF_LEVEL = 32, WHINE_LEVEL = 33,
            PEAK = 34, GEAR_TUNE = 35;

    private static final String[] GROUPS = {"Inline", "V engines", "Flat, rotary and electric"};
    private static final int[][] ENGINE_GROUPS = {
            {EngineConfig.ENGINE_3_CYL, EngineConfig.ENGINE_STRAIGHT_4, EngineConfig.ENGINE_TURBO_4,
                    EngineConfig.ENGINE_VOLVO_5, EngineConfig.ENGINE_STRAIGHT_6, EngineConfig.ENGINE_DIESEL_I6},
            {EngineConfig.ENGINE_V6, EngineConfig.ENGINE_V8_FLAT, EngineConfig.ENGINE_V8,
                    EngineConfig.ENGINE_V8_TWIN_TURBO, EngineConfig.ENGINE_V10, EngineConfig.ENGINE_F1_V10,
                    EngineConfig.ENGINE_V12},
            {EngineConfig.ENGINE_FLAT_4, EngineConfig.ENGINE_FLAT_6, EngineConfig.ENGINE_ROTARY,
                    EngineConfig.ENGINE_FUTURISTIC, EngineConfig.ENGINE_FUTURISTIC_B}
    };
    private static final int GLASS = 0xdb262e3a;

    private final Host host;
    private final Bitmap photo = load("home.webp", false), soft = load("soft.webp", false);
    private final LinearGradient dusk = new LinearGradient(0, 380, 0, 720,
            new int[]{0x0006080c, 0x5c06080c, 0xb806080c}, null, Shader.TileMode.CLAMP);
    private final LinearGradient veil = new LinearGradient(0, 0, 0, 720,
            new int[]{0x4c06080c, 0x7506080c, 0x9e06080c}, null, Shader.TileMode.CLAMP);
    private int page = HOME;
    private boolean playing, testing;
    private long lastState, tapped = -2500;
    private EngineConfig.Snapshot now;

    MenuView(Context context, Host host) {
        super(context);
        this.host = host;
        setContentDescription("MG4 Exhaust settings");
    }

    boolean home() { return page == HOME; }

    void open(int page) {
        this.page = page;
        release();
    }

    /** True when there was an inner page to leave. */
    boolean back() {
        if (page == HOME) return false;
        open(page == TUNING ? ENGINES : HOME);
        return true;
    }

    /** Called several times a second. The car and other apps can change settings while a page is open. */
    void refresh(boolean playing, boolean testing) {
        EngineConfig.Snapshot s = EngineConfig.snapshot();
        boolean moved = now != null && now.profileIndex != s.profileIndex;
        long state = 0;
        for (int n : new int[]{playing ? 1 : 0, testing ? 1 : 0, s.profileIndex, s.engineLayout, s.inductionMode,
                s.blowoffStyle, s.blowerStyle, s.overrunStyle, Math.round(s.carVolume * 20), s.gearMode,
                s.transmission, s.shiftStyle, s.autoStartOn ? 1 : 0, s.autoStartDrive ? 1 : 0,
                s.stopInPark ? 1 : 0, s.silentProfile ? 1 : 0})
            state = state * 31 + n + 1;
        // Starting takes a moment, so trust a tap on Start or Stop until the service has caught up.
        boolean waiting = android.os.SystemClock.uptimeMillis() - tapped < 2500;
        if (state == lastState && (playing == this.playing || waiting)) return;
        lastState = state;
        this.playing = playing;
        this.testing = testing;
        // A drag must not carry over to the profile the car has just switched to.
        if (moved) release();
        invalidate();
    }

    // Settings. With drive profiles on, edits belong to the active profile, as the sound does.

    private boolean profiled() { return now.profileIndex >= 0; }

    private EngineConfig.DriveProfile profile() { return EngineConfig.profile(now.profileIndex); }

    private void store(EngineConfig.DriveProfile p) { EngineConfig.setProfile(now.profileIndex, p); }

    private void engine(int engine) {
        if (profiled()) {
            EngineConfig.DriveProfile p = profile();
            DriveProfilesView.changeEngine(p, now.profileIndex, engine);
            store(p);
        } else EngineConfig.setEngineLayout(engine);
    }

    private void stepEngine(int by) {
        int count = 0, at = 0;
        for (int[] group : ENGINE_GROUPS) for (int engine : group) {
            if (engine == now.engineLayout) at = count;
            count++;
        }
        if (now.silentProfile) at = by > 0 ? -1 : 0;
        at = (at + by + count) % count;
        for (int[] group : ENGINE_GROUPS) {
            if (at < group.length) { engine(group[at]); return; }
            at -= group.length;
        }
    }

    private void overrun(int style) {
        if (profiled()) {
            EngineConfig.DriveProfile p = profile();
            p.overrunStyle = style;
            store(p);
        } else if (now.engineOverrun >= 0) EngineConfig.setEngineOverrun(now.engineLayout, style);
        else EngineConfig.setGlobalOverrun(style);
    }

    private void gearSound(int type) {
        if (profiled()) {
            EngineConfig.DriveProfile p = profile();
            p.transmission = type;
            store(p);
        } else if (now.engineTransmission >= 0) EngineConfig.setEngineTransmission(now.engineLayout, type);
        else EngineConfig.setGlobalTransmission(type);
    }

    private boolean ownInduction() {
        return EngineConfig.inductionSettings(now.engineLayout).inductionMode != EngineConfig.INHERIT;
    }

    /** Tuning in use: the engine's own, or the one shared by all engines. */
    private EngineConfig.InductionSettings tuning() {
        return EngineConfig.inductionSettings(ownInduction() ? now.engineLayout : EngineConfig.GLOBAL);
    }

    private void ownInduction(boolean own) {
        EngineConfig.InductionSettings mine = EngineConfig.inductionSettings(now.engineLayout);
        if (own) {
            // Start from what is playing, so nothing jumps.
            EngineConfig.InductionSettings all = EngineConfig.inductionSettings(EngineConfig.GLOBAL);
            int mode = all.inductionMode;
            mine.blowoffStyle = all.blowoffStyle;
            mine.setBlower(all.blowerStyle);
            mine.pulleyRatio = all.pulleyRatio;
            mine.turboVolume = all.turboVolume;
            mine.bovVolume = all.bovVolume;
            mine.whineVolume = all.whineVolume;
            for (int kind = EngineConfig.TURBO; kind <= EngineConfig.SUPERCHARGER; kind++) {
                mine.inductionMode = all.inductionMode = kind;
                mine.setPeak(all.peakTenths());
            }
            mine.inductionMode = mode;
        } else mine.inductionMode = EngineConfig.INHERIT;
        EngineConfig.setInductionSettings(mine);
    }

    private void inductionType(int type) {
        if (profiled()) {
            EngineConfig.DriveProfile p = profile();
            p.inductionMode = type;
            store(p);
        } else {
            EngineConfig.InductionSettings t = tuning();
            t.inductionMode = type;
            EngineConfig.setInductionSettings(t);
        }
    }

    private void inductionStyle(int style) {
        boolean blower = now.inductionMode == EngineConfig.SUPERCHARGER;
        if (profiled()) {
            EngineConfig.DriveProfile p = profile();
            if (blower) p.blowerStyle = style;
            else p.blowoffStyle = style;
            store(p);
        } else {
            EngineConfig.InductionSettings t = tuning();
            if (!blower) t.blowoffStyle = style;
            else if (t.blowerStyle != style) t.setBlower(style);
            EngineConfig.setInductionSettings(t);
        }
    }

    private void peak(int tenths) {
        EngineConfig.InductionSettings t = tuning();
        int mode = t.inductionMode;
        t.inductionMode = now.inductionMode;
        t.setPeak(tenths);
        t.inductionMode = mode;
        EngineConfig.setInductionSettings(t);
    }

    private void gears(int count) {
        if (profiled()) {
            EngineConfig.DriveProfile p = profile();
            p.gears = count;
            store(p);
        } else EngineConfig.setGears(count);
    }

    private void shifts(int style) {
        if (profiled()) {
            EngineConfig.DriveProfile p = profile();
            p.shift = style;
            store(p);
            return;
        }
        EngineConfig.setFollowDriveMode(style == MainActivity.SHIFT_STYLES.length);
        if (style < MainActivity.SHIFT_STYLES.length) EngineConfig.setShiftStyle(style);
    }

    private int rpmLimit() { return now.engineLayout == EngineConfig.ENGINE_F1_V10 ? 19000 : 12000; }

    @Override void perform(int action, int value) {
        now = EngineConfig.snapshot();
        switch (action) {
            case GO: open(value); return;
            case BACK: back(); return;
            case PLAYING:
                playing = !playing;
                tapped = android.os.SystemClock.uptimeMillis();
                host.play(playing);
                return;
            case OPTION: host.option(value, !host.option(value)); return;
            case STEP: stepEngine(value); break;
            case PICK: engine(value); break;
            case CAM: EngineConfig.setEngineType(value == 0, value == 1, now.lumpyIdle); break;
            case IDLE: EngineConfig.setEngineType(now.smooth, now.lumpyCam, value == 1); break;
            case OVERRUN: overrun(value); break;
            case OWN_OVERRUN:
                EngineConfig.setEngineOverrun(now.engineLayout, now.engineOverrun >= 0 ? -1 : now.overrunStyle);
                break;
            case RPM: EngineConfig.setMaxRpm(Math.max(3000, Math.min(rpmLimit(), now.maxRpm + value * 500))); break;
            case TYPE: inductionType(value); break;
            case STYLE: inductionStyle(value); break;
            case OWN_INDUCTION: if ((value == 1) == ownInduction()) return; ownInduction(value == 1); break;
            case PULLEY:
                EngineConfig.InductionSettings t = tuning();
                t.pulleyRatio = Math.max(100, Math.min(350, t.pulleyRatio + value * 5));
                EngineConfig.setInductionSettings(t);
                break;
            case GEAR_SOUND: gearSound(value); break;
            case OWN_GEAR_SOUND:
                EngineConfig.setEngineTransmission(now.engineLayout,
                        now.engineTransmission >= 0 ? -1 : now.transmission);
                break;
            case GEARS: gears(value); break;
            case SHIFTS: shifts(value); break;
            case LAUNCH: EngineConfig.launchAudio = !EngineConfig.launchAudio; break;
            default: host.open(action); return;
        }
        host.changed();
    }

    @Override void slide(int action, float at, boolean done) {
        now = EngineConfig.snapshot();
        if (at >= 0) {
            int percent = Math.round(at * 100);
            EngineConfig.InductionSettings t = tuning();
            switch (action) {
                case ENGINE_LEVEL: EngineConfig.setCarVolume(percent / 20f); host.volume(); break;
                case TURBO_LEVEL: t.turboVolume = percent * EngineConfig.MAX_TURBO_GAIN / 100; break;
                case BLOWOFF_LEVEL: t.bovVolume = percent * EngineConfig.MAX_BOV_VOLUME / 100; break;
                case WHINE_LEVEL: t.whineVolume = percent; break;
                case PEAK: peak(1 + Math.round(at * 9)); break;
                default: EngineConfig.tuneTransmission(now.transmission, action - GEAR_TUNE, percent);
            }
            if (action >= TURBO_LEVEL && action <= WHINE_LEVEL) EngineConfig.setInductionSettings(t);
        }
        if (done) host.changed();
    }

    // Drawing.

    @Override void paint(Canvas c) {
        now = EngineConfig.snapshot();
        if (page == HOME) { main(c); return; }
        image(c, soft, 0, 0, 1920, 720);
        shade(c, veil);
        switch (page) {
            case ENGINES: engines(c); break;
            case TUNING: tune(c); break;
            case INDUCTION: turbo(c); break;
            case TRANSMISSION: gearbox(c); break;
            case LEVELS: sound(c); break;
            default: more(c);
        }
    }

    private void shade(Canvas c, LinearGradient shader) {
        paint.setShader(shader);
        box(c, 0, 0, 1920, 720, 0, 0xffffffff);
        paint.setShader(null);
    }

    private String engineName() { return EngineConfig.engineName(now.engineLayout); }

    private String profileName() { return DriveProfilesView.NAMES[now.profileIndex] + " profile"; }

    private int profileColor() { return MainActivity.PROFILE_COLORS[now.profileIndex]; }

    /** Icon and name side by side, centred in a key. */
    private void face(Canvas c, float x, float y, float w, float h, int icon, float iconSize, String name,
                      float size, int ink, int iconInk) {
        float room = w - 40 - (icon < 0 ? 0 : iconSize + 20);
        float wide = Math.min(room, width(name, size, true));
        float left = x + (w - wide - (icon < 0 ? 0 : iconSize + 20)) / 2;
        if (icon >= 0) {
            icon(c, icon, left, y + (h - iconSize) / 2, iconSize, iconInk, 3.2f);
            left += iconSize + 20;
        }
        text(c, name, left, y + h / 2, size, ink, Paint.Align.LEFT, true, room);
    }

    private void choice(Canvas c, float x, float y, float w, float h, int icon, String name, float size,
                        boolean lit, boolean active, int action, int value) {
        if (active) key(c, x, y, w, h, 16, lit, ACCENT, action, value);
        else box(c, x, y, w, h, 16, lit ? 0xff262e37 : OFF);
        int ink = !active ? FADED : lit ? DARK : TEXT;
        face(c, x, y, w, h, icon, h * .46f, name, size, ink, active && !lit ? ACCENT : ink);
    }

    private void choices(Canvas c, float x, float y, float w, float h, String[] names, float size, int lit,
                         boolean active, int action) {
        float each = (w - 12 * (names.length - 1)) / names.length;
        for (int i = 0; i < names.length; i++)
            choice(c, x + i * (each + 12), y, each, h, -1, names[i], size, i == lit, active, action, i);
    }

    /** Tick box key: the setting beside it is for this engine only. */
    private void only(Canvas c, float x, float y, float w, float h, boolean on, boolean active, int action) {
        if (!active) return;
        key(c, x, y, w, h, 16, false, ACCENT, action, 0);
        box(c, x + 24, y + h / 2 - 20, 40, 40, 9, on ? ACCENT : 0xff0d1116);
        if (on) icon(c, TICK, x + 25, y + h / 2 - 19, 38, DARK, 5.5f);
        text(c, "Only " + engineName(), x + 82, y + h / 2, 32, TEXT, Paint.Align.LEFT, false, w - 100);
    }

    private void header(Canvas c, int icon, String title) {
        key(c, 32, 24, 130, 96, 18, false, ACCENT, BACK, 0);
        chevron(c, 97, 72, 22, -1, TEXT);
        if (icon < 0) dots(c, 224, 72, 1.35f);
        else icon(c, icon, 192, 40, 64, ACCENT, 3);
        float end = 278 + text(c, title, 278, 72, 46, TEXT, Paint.Align.LEFT, true, 640);
        if (page != MORE && profiled())
            text(c, profileName(), end + 32, 74, 34, profileColor(), Paint.Align.LEFT, false, 330);
    }

    private void listen(Canvas c) {
        choice(c, 1500, 24, 388, 96, playing ? STOP : PLAY, playing ? "Stop" : "Listen", 38, !playing, true, PLAYING, 0);
    }

    private void row(Canvas c, float y, float h, int icon, String name) {
        well(c, 32, y, 1856, h);
        icon(c, icon, 66, y + h / 2 - 28, 56, ACCENT, 3);
        text(c, name, 146, y + h / 2, 36, TEXT, Paint.Align.LEFT, false, 400);
    }

    private void main(Canvas c) {
        image(c, photo, 0, 0, 1920, 720);
        shade(c, dusk);
        button(c, 32, 18, 330, 96, 16, 0, APP_ICON, 0);
        appIcon(c);
        text(c, "MG4 Exhaust", 138, 66, 36, TEXT, Paint.Align.LEFT, false, 260);
        String status = playing ? testing ? "Test running" : "Running" : "Stopped";
        if (playing && now.silentProfile) status = "Silent profile";
        if (!playing && now.autoStartDrive) status = "Starts in Drive";
        else if (!playing && now.autoStartOn) status = "Starts with the car";
        box(c, 400, 58, 18, 18, 9, playing ? ACCENT : FADED);
        text(c, status, 434, 67, 32, SOFT, Paint.Align.LEFT, false, 450);

        button(c, 48, 150, 120, 150, 18, GLASS, STEP, -1);
        chevron(c, 108, 225, 26, -1, TEXT);
        button(c, 760, 150, 120, 150, 18, GLASS, STEP, 1);
        chevron(c, 820, 225, 26, 1, TEXT);
        text(c, now.silentProfile ? "None" : engineName(), 464, profiled() ? 206 : 225, 104, TEXT, Paint.Align.CENTER, true, 550);
        if (profiled()) text(c, profileName(), 464, 280, 34, profileColor(), Paint.Align.CENTER, false, 550);

        button(c, 48, 330, 404, 130, 18, playing ? GLASS : ACCENT, PLAYING, 0);
        face(c, 48, 330, 404, 130, playing ? STOP : PLAY, 62, playing ? "Stop" : "Start", 48,
                playing ? TEXT : DARK, playing ? ACCENT : DARK);
        button(c, 476, 330, 404, 130, 18, GLASS, SHOW_DIALS, 0);
        face(c, 476, 330, 404, 130, DIALS, 72, "Dials", 48, TEXT, TEXT);

        String[] names = {"Engine", "Turbo", "Gearbox", "Drive profiles", "Sound & startup", "More"};
        int[] icons = {ENGINE, TURBO, GEARBOX, TUNE, SOUND, -1};
        int[] pages = {ENGINES, INDUCTION, TRANSMISSION, -1, LEVELS, MORE};
        for (int i = 0; i < names.length; i++) {
            float x = 48 + i * 306;
            button(c, x, 512, 290, 172, 20, GLASS, pages[i] < 0 ? SHOW_PROFILES : GO, Math.max(0, pages[i]));
            if (icons[i] < 0) dots(c, x + 145, 573, 1.6f);
            else icon(c, icons[i], x + 108, 536, 74, ACCENT, 3);
            text(c, names[i], x + 145, 644, 33, TEXT, Paint.Align.CENTER, false, 266);
        }
    }

    private void dots(Canvas c, float x, float y, float size) {
        for (int i = -1; i <= 1; i++) box(c, x + (i * 13.5f - 4) * size, y - 4 * size, 8 * size, 8 * size, 4 * size, ACCENT);
    }

    private android.graphics.drawable.Drawable badge;

    private void appIcon(Canvas c) {
        if (badge == null) badge = getContext().getDrawable(com.mg4.zorst.R.drawable.ic_exhaust_tile);
        badge.setBounds(48, 30, 120, 102);
        badge.draw(c);
    }

    private void engines(Canvas c) {
        header(c, ENGINE, "Engine");
        listen(c);
        well(c, 32, 144, 500, 544);
        image(c, photo, 690, 72, 1866, 512, 44, 156, 476, 178);
        text(c, "Selected", 68, 372, 32, SOFT, Paint.Align.LEFT, false, 420);
        text(c, engineName(), 68, 442, 86, TEXT, Paint.Align.LEFT, true, 430);
        String summary = now.maxRpm + " RPM";
        if (EngineConfig.supportsOverrun(now.engineLayout))
            summary = (now.overrunStyle == 0 ? "No" : MainActivity.OVERRUN[now.overrunStyle]) + " overrun, " + summary;
        text(c, summary, 68, 516, 32, SOFT, Paint.Align.LEFT, false, 430);
        key(c, 56, 560, 452, 104, 16, false, ACCENT, GO, TUNING);
        face(c, 56, 560, 452, 104, TUNE, 52, "Tune", 40, TEXT, ACCENT);
        for (int g = 0; g < GROUPS.length; g++) {
            float y = 140 + g * 186;
            text(c, GROUPS[g], 562, y + 18, 30, SOFT, Paint.Align.LEFT, false, 800);
            int[] group = ENGINE_GROUPS[g];
            float w = (1326 - 12 * (group.length - 1)) / (float) group.length;
            for (int i = 0; i < group.length; i++) {
                boolean on = !now.silentProfile && group[i] == now.engineLayout;
                float x = 562 + i * (w + 12);
                key(c, x, y + 42, w, 132, 16, on, ACCENT, PICK, group[i]);
                cylinders(c, group[i], x + w / 2, y + 86, on ? DARK : ACCENT);
                text(c, EngineConfig.engineName(group[i]), x + w / 2, y + 140, 33, on ? DARK : TEXT,
                        Paint.Align.CENTER, true, w - 16);
            }
        }
    }

    /** How the cylinders sit, seen from above. */
    private void cylinders(Canvas c, int engine, float x, float y, int color) {
        int banks = 2, each;
        switch (engine) {
            case EngineConfig.ENGINE_3_CYL: banks = 1; each = 3; break;
            case EngineConfig.ENGINE_STRAIGHT_4: case EngineConfig.ENGINE_TURBO_4: banks = 1; each = 4; break;
            case EngineConfig.ENGINE_VOLVO_5: banks = 1; each = 5; break;
            case EngineConfig.ENGINE_STRAIGHT_6: case EngineConfig.ENGINE_DIESEL_I6: banks = 1; each = 6; break;
            case EngineConfig.ENGINE_V6: case EngineConfig.ENGINE_FLAT_6: each = 3; break;
            case EngineConfig.ENGINE_FLAT_4: each = 2; break;
            case EngineConfig.ENGINE_V10: case EngineConfig.ENGINE_F1_V10: each = 5; break;
            case EngineConfig.ENGINE_V12: each = 6; break;
            case EngineConfig.ENGINE_ROTARY:
                icon(c, ROTOR, x - 25, y - 25, 50, color, 3.4f);
                box(c, x - 6, y - 3, 12, 12, 6, color);
                return;
            case EngineConfig.ENGINE_FUTURISTIC: icon(c, WAVE, x - 34, y - 34, 68, color, 2.6f); return;
            case EngineConfig.ENGINE_FUTURISTIC_B: icon(c, BOLT, x - 24, y - 24, 48, color, 1); return;
            default: each = 4;
        }
        boolean flat = engine == EngineConfig.ENGINE_FLAT_4 || engine == EngineConfig.ENGINE_FLAT_6;
        float lean = banks == 1 || flat ? 0 : 4, apart = banks == 1 ? 0 : flat ? 15 : 10.5f;
        for (int bank = 0; bank < banks; bank++) {
            int side = bank * 2 - 1;
            for (int i = 0; i < each; i++)
                box(c, x + (i - (each - 1) / 2f) * 17 + side * lean - 6.2f, y + side * apart - 6.2f, 12.4f, 12.4f, 6.2f, color);
        }
        if (flat) {
            stroke(color, 3);
            line(c, x - each * 10, y, x + each * 10, y);
        }
        if (EngineConfig.alwaysTurbo(engine)) icon(c, BOOST, x + 34, y - 22, 40, color, 3.4f);
    }

    private void tune(Canvas c) {
        header(c, TUNE, "Tune " + engineName());
        listen(c);
        boolean character = EngineConfig.supportsCombustionCharacter(now.engineLayout);
        boolean overrun = EngineConfig.supportsOverrun(now.engineLayout);
        String[] feel = {"Smooth", "Lumpy"};
        row(c, 144, 124, ENGINE, "Cam");
        choices(c, 560, 160, 1304, 92, feel, 36, character && now.lumpyCam ? 1 : 0, character, CAM);
        row(c, 284, 124, PULSE, "Idle");
        choices(c, 560, 300, 1304, 92, feel, 36, character && now.lumpyIdle ? 1 : 0, character, IDLE);
        row(c, 424, 124, SOUND, "Overrun");
        boolean scope = overrun && !profiled();
        choices(c, 560, 440, scope ? 930 : 1304, 92, MainActivity.OVERRUN, 34, now.overrunStyle, overrun, OVERRUN);
        only(c, 1512, 440, 352, 92, now.engineOverrun >= 0, scope, OWN_OVERRUN);
        row(c, 564, 124, DIALS, "Maximum RPM");
        key(c, 560, 580, 300, 92, 16, false, ACCENT, RPM, -1);
        sign(c, 710, 626, 20, false, now.maxRpm > 3000 ? TEXT : FADED);
        key(c, 1564, 580, 300, 92, 16, false, ACCENT, RPM, 1);
        sign(c, 1714, 626, 20, true, now.maxRpm < rpmLimit() ? TEXT : FADED);
        text(c, String.valueOf(now.maxRpm), 1212, 626, 60, TEXT, Paint.Align.CENTER, true, 500);
    }

    private void sound(Canvas c) {
        header(c, SOUND, "Sound & startup");
        listen(c);
        well(c, 32, 144, 900, 544);
        EngineConfig.InductionSettings t = tuning();
        level(c, 0, "Engine volume", ENGINE, Math.round(now.carVolume * 20), true, ENGINE_LEVEL);
        if (now.inductionMode == EngineConfig.SUPERCHARGER) {
            level(c, 1, "Supercharger whine", BLOWER, t.whineVolume, true, WHINE_LEVEL);
        } else {
            boolean turbo = now.inductionMode == EngineConfig.TURBO;
            level(c, 1, "Turbo volume", TURBO, Math.round(t.turboVolume * 100f / EngineConfig.MAX_TURBO_GAIN),
                    turbo, TURBO_LEVEL);
            level(c, 2, "Blow-off volume", SOUND, Math.round(t.bovVolume * 100f / EngineConfig.MAX_BOV_VOLUME),
                    turbo, BLOWOFF_LEVEL);
        }
        String[] names = {"Start with the car", "Start in Drive", "Stop in Park", "Open dials first",
                "Start and stop sounds", "Other apps can control sound"};
        String[] notes = {"When the car turns on", "Stops automatically in Park",
                now.autoStartDrive ? "Included with Start in Drive" : "Stop when you return to Park",
                "Skip this menu when the app opens", "Starter motor and shutdown", ""};
        int[] icons = {KEY, DRIVE, STOP, DIALS, ENGINE, LINK};
        for (int i = 0; i < names.length; i++) {
            float y = 138 + i * 93;
            boolean included = i == STOP_PARK && now.autoStartDrive;
            if (included) box(c, 948, y, 940, 88, 18, PANEL);
            else key(c, 948, y, 940, 88, 18, false, ACCENT, OPTION, i);
            y -= 5;
            icon(c, icons[i], 976, y + 23, 52, ACCENT, 3);
            boolean note = !notes[i].isEmpty();
            text(c, names[i], 1054, y + (note ? 34 : 49), 36, TEXT, Paint.Align.LEFT, true, 650);
            if (note) text(c, notes[i], 1054, y + 73, 27, SOFT, Paint.Align.LEFT, false, 650);
            boolean on = included || host.option(i);
            box(c, 1736, y + 16, 124, 66, 33, on ? ACCENT : 0xff0d1116);
            shaded(c, on ? 1799 : 1741, y + 21, 56, 56, 28, 0xffffffff, 0xffdfe5e9, 0xffb9c3cb);
        }
    }

    private void level(Canvas c, int at, String name, int icon, int percent, boolean active, int action) {
        slider(c, 76, 186 + 176 * at, 812, name, icon, active ? percent + "%" : "No turbo", percent / 100f, active, action);
    }

    private void turbo(Canvas c) {
        header(c, TURBO, "Turbo");
        boolean possible = EngineConfig.supportsTurbo(now.engineLayout);
        boolean fixed = EngineConfig.alwaysTurbo(now.engineLayout);
        boolean own = ownInduction();
        if (!possible) {
            text(c, engineName() + " has no turbo", 1888, 72, 34, SOFT, Paint.Align.RIGHT, false, 700);
        } else if (fixed) {
            text(c, engineName() + " always has a turbo", 1888, 72, 34, SOFT, Paint.Align.RIGHT, false, 700);
        } else if (!profiled()) {
            choice(c, 1160, 24, 358, 96, -1, "All engines", 34, !own, true, OWN_INDUCTION, 0);
            choice(c, 1530, 24, 358, 96, -1, "Only " + engineName(), 34, own, true, OWN_INDUCTION, 1);
        }
        int mode = now.inductionMode;
        String[] types = {"None", "Turbo", "Supercharger"};
        int[] icons = {NONE, TURBO, BLOWER};
        for (int i = 0; i < 3; i++)
            choice(c, 32 + i * 624, 144, 608, 150, icons[i], types[i], 46, i == mode,
                    possible && (!fixed || i == EngineConfig.TURBO), TYPE, i);
        if (mode == EngineConfig.NONE) {
            well(c, 32, 318, 1856, 370);
            text(c, possible ? "Engine sound only" : "Pick another engine to add a turbo", 960, 503, 44, SOFT,
                    Paint.Align.CENTER, false, 1700);
            return;
        }
        boolean blower = mode == EngineConfig.SUPERCHARGER;
        text(c, blower ? "Supercharger style" : "Blow-off sound", 32, 336, 34, SOFT, Paint.Align.LEFT, false, 800);
        String[] styles = blower ? new String[]{"Hellcat", "Classic Roots", "Street Blower"}
                : new String[]{"Standard", "Flutter", "Surge", "Snap"};
        choices(c, 32, 370, 1856, 138, styles, 42, blower ? now.blowerStyle : now.blowoffStyle, true, STYLE);
        well(c, 32, 532, 1856, 156);
        slider(c, 76, 560, blower ? 940 : 1768, "Peak boost", DIALS,
                String.format(Locale.US, "%.1f bar", now.peakTenths / 10f), (now.peakTenths - 1) / 9f, true, PEAK);
        if (blower) {
            text(c, "Pulley", 1090, 610, 36, TEXT, Paint.Align.LEFT, false, 150);
            key(c, 1232, 556, 180, 108, 16, false, ACCENT, PULLEY, -1);
            sign(c, 1322, 610, 20, false, TEXT);
            text(c, String.format(Locale.US, "%.2f", now.pulleyRatio / 100f), 1548, 610, 52, TEXT,
                    Paint.Align.CENTER, true, 240);
            key(c, 1684, 556, 180, 108, 16, false, ACCENT, PULLEY, 1);
            sign(c, 1774, 610, 20, true, TEXT);
        }
    }

    private void gearbox(Canvas c) {
        header(c, GEARBOX, "Gearbox");
        listen(c);
        boolean boxed = EngineConfig.hasGearbox(now.gearMode);
        row(c, 144, 112, SOUND, "Sound");
        boolean scope = boxed && !profiled();
        float w = scope ? 1088 : 1464, each = (w - 36) / 4;
        for (int i = 1; i < MainActivity.TRANSMISSIONS.length; i++) {
            int type = MainActivity.TRANSMISSION_IDS[i];
            choice(c, 400 + (i - 1) * (each + 12), 156, each, 88, -1, MainActivity.TRANSMISSIONS[i], 36,
                    boxed && type == now.transmission, boxed, GEAR_SOUND, type);
        }
        only(c, 1512, 156, 352, 88, now.engineTransmission >= 0, scope, OWN_GEAR_SOUND);
        row(c, 268, 112, GEARBOX, "Gears");
        String[] gears = {"No shifts", "4 speed", "5 speed", "6 speed"};
        for (int i = 0; i < gears.length; i++)
            choice(c, 400 + i * 369, 280, 357, 88, -1, gears[i], 36, now.gearMode == MainActivity.GEAR_COUNTS[i], true,
                    GEARS, MainActivity.GEAR_COUNTS[i]);
        row(c, 392, 112, DIALS, "Shifts");
        // Profiles already belong to a drive mode, so there is nothing for them to follow.
        String[] shifts = profiled() ? new String[]{"Early", "Normal", "Sport", "Limiter"}
                : new String[]{"Early", "Normal", "Sport", "Limiter", "Follow car"};
        choices(c, 400, 404, 1464, 88, shifts, 34, !boxed ? -1 : now.followDriveMode ? 4 : now.shiftStyle, boxed, SHIFTS);
        well(c, 32, 516, 1856, 172);
        String[] names = {"Gear whine", "Shift kick", "Rev matching"};
        int[] values = {now.gearWhine, now.shiftAggression, now.revMatching};
        for (int i = 0; i < names.length; i++)
            slider(c, 76 + i * 474, 540, 410, names[i], -1, boxed ? values[i] + "%" : "--", values[i] / 100f, boxed,
                    GEAR_TUNE + i);
        boolean launch = EngineConfig.launchAudio;
        choice(c, 1500, 540, 364, 124, FLAG, launch ? "Launch: on" : "Launch: off", 34, launch, true, LAUNCH, 0);
    }

    private void more(Canvas c) {
        header(c, -1, "More");
        text(c, "Version " + host.version(), 1888, 72, 34, SOFT, Paint.Align.RIGHT, false, 700);
        String[] names = {"Test drive", "Diagnostics", "Updates"};
        String[] first = {"Try sounds, shifts", "Audio output, logs", "Check for a"};
        String[] second = {"and boost while parked", "and car signals", "new version"};
        int[] icons = {TEST, PULSE, UPDATE}, actions = {SHOW_TEST, SHOW_DIAGNOSTICS, SHOW_UPDATES};
        for (int i = 0; i < 3; i++) {
            float x = 32 + i * 624, middle = x + 304;
            key(c, x, 144, 608, 544, 24, false, ACCENT, actions[i], 0);
            icon(c, icons[i], middle - 75, 222, 150, ACCENT, 2.6f);
            text(c, names[i], middle, 452, 60, TEXT, Paint.Align.CENTER, true, 540);
            text(c, first[i], middle, 530, 36, SOFT, Paint.Align.CENTER, false, 540);
            text(c, second[i], middle, 578, 36, SOFT, Paint.Align.CENTER, false, 540);
        }
    }
}
