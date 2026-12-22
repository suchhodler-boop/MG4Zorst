package com.mg4.zorst.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import com.mg4.zorst.telemetry.EngineConfig;

import java.util.ArrayList;

/** Drive profiles for use from the driver's seat, in a fixed 1920 x 720 design space. */
final class DriveProfilesView extends View {
    interface Host {
        void changed(int profile);
        void enabled(boolean on);
        void preview(int profile);
        void list();
        void close();
    }

    private static final int HOME = 0, PROFILE = 1, CHOOSE = 2;
    private static final int ENGINE = 0, INDUCTION = 1, OVERRUN = 2, VOLUME = 3,
            GEARBOX = 4, TRANSMISSION = 5, SHIFT = 6, DASHBOARD = 7;
    private static final int BACK = 1, CLOSE = 2, LIST = 3, TOGGLE = 4, OPEN = 5, TAB = 6,
            FIELD = 7, DOWN = 8, UP = 9, PICK = 10;
    private static final String[] NAMES = {"Eco", "Normal", "Sports"};
    private static final String[] FIELDS = {"Engine", "Induction", "Overrun", "Volume",
            "Gearbox", "Transmission", "Shift style", "Dashboard"};
    private static final int BG = 0xff0a0c0f, PANEL = 0xff1e232b, BUTTON = 0xff262c36, ARROW = 0xff333b47;
    private static final int TEXT = 0xfff4f7f9, SOFT = 0xffc3ccd3, DARK = 0xff08100e;

    private static final class Hit {
        float left, top, right, bottom;
        int action, value;
        boolean same(Hit other) { return other != null && action == other.action && value == other.value; }
    }

    private final Host host;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final ArrayList<Hit> hits = new ArrayList<>();
    private Hit pressed;
    private int page = HOME, at, field;
    private int lastKey = -2;
    // Electric, F1 and turbo engines override these. Put them back when stepping past one.
    private final int[] keptInduction = {-1, -1, -1}, keptOverrun = {-1, -1, -1};

    // The car can change drive mode while this screen is open.
    private final Runnable watcher = new Runnable() {
        @Override public void run() {
            EngineConfig.Snapshot s = EngineConfig.snapshot();
            int key = s.profileIndex + (s.hasCarMode ? 4 : 0);
            if (key != lastKey) {
                lastKey = key;
                invalidate();
            }
            postDelayed(this, 400);
        }
    };

    DriveProfilesView(Context context, Host host) {
        super(context);
        this.host = host;
        setContentDescription("Drive profiles");
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(watcher);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(watcher);
        super.onDetachedFromWindow();
    }

    /** True when there was an inner screen to leave. */
    boolean back() {
        if (page == HOME) return false;
        page = page == CHOOSE ? PROFILE : HOME;
        invalidate();
        return true;
    }

    private static boolean on() { return EngineConfig.snapshot().profileIndex >= 0; }

    private static String[] options(int field) {
        switch (field) {
            case ENGINE:
                String[] engines = new String[EngineConfig.ENGINE_COUNT];
                for (int i = 0; i < engines.length; i++) engines[i] = EngineConfig.engineName(i);
                return engines;
            case INDUCTION: return MainActivity.INDUCTION;
            case OVERRUN: return MainActivity.OVERRUN;
            case GEARBOX: return MainActivity.GEAR_NAMES;
            case TRANSMISSION: return MainActivity.TRANSMISSIONS;
            case SHIFT: return MainActivity.SHIFT_STYLES;
            default: return MainActivity.DASHES;
        }
    }

    /** Turbo engines keep their turbo, so only the blowoff types (1 to 4) are offered. */
    private static boolean locked(EngineConfig.DriveProfile p, int field) {
        return field == INDUCTION && EngineConfig.alwaysTurbo(p.engine);
    }

    private static int selected(EngineConfig.DriveProfile p, int field) {
        switch (field) {
            case ENGINE: return p.engine;
            case INDUCTION: return p.inductionMode == EngineConfig.NONE ? 0
                    : p.inductionMode == EngineConfig.TURBO ? 1 + p.blowoffStyle : 5 + p.blowerStyle;
            case OVERRUN: return p.overrunStyle;
            case GEARBOX: return p.gears == 0 ? 0 : p.gears - 3;
            case TRANSMISSION: return MainActivity.transmissionIndex(p.transmission);
            case SHIFT: return p.shift;
            default: return p.dashboard;
        }
    }

    private void choose(int field, int choice) {
        EngineConfig.DriveProfile p = EngineConfig.profile(at);
        switch (field) {
            case ENGINE:
                if (!unused(p, INDUCTION) && !locked(p, INDUCTION)) keptInduction[at] = p.inductionMode;
                if (!unused(p, OVERRUN)) keptOverrun[at] = p.overrunStyle;
                p.engine = choice;
                if (keptInduction[at] >= 0) p.inductionMode = keptInduction[at];
                if (keptOverrun[at] >= 0) p.overrunStyle = keptOverrun[at];
                break;
            case INDUCTION:
                if (choice == 0) p.inductionMode = EngineConfig.NONE;
                else if (choice < 5) { p.inductionMode = EngineConfig.TURBO; p.blowoffStyle = choice - 1; }
                else { p.inductionMode = EngineConfig.SUPERCHARGER; p.blowerStyle = choice - 5; }
                break;
            case OVERRUN: p.overrunStyle = choice; break;
            case GEARBOX: p.gears = MainActivity.GEAR_COUNTS[choice]; break;
            case TRANSMISSION: p.transmission = MainActivity.TRANSMISSION_IDS[choice]; break;
            case SHIFT: p.shift = choice; break;
            case DASHBOARD: p.dashboard = choice; break;
            case VOLUME: p.volume = choice * 5; break;
        }
        EngineConfig.setProfile(at, p);
        host.changed(at);
    }

    private static boolean unused(EngineConfig.DriveProfile p, int field) {
        return field == INDUCTION && !EngineConfig.supportsTurbo(p.engine)
                || field == OVERRUN && !EngineConfig.supportsOverrun(p.engine)
                || (field == TRANSMISSION || field == SHIFT) && p.gears == 0;
    }

    private static String value(EngineConfig.DriveProfile p, int field) {
        if (field == VOLUME) return Math.round(p.volume / 5f) + "%";
        if (unused(p, field)) return field == INDUCTION ? "None" : field == OVERRUN ? "Off" : "Not used";
        String name = options(field)[selected(p, field)];
        return name.substring(name.lastIndexOf('/') + 1).trim();
    }

    private static String induction(EngineConfig.DriveProfile p) {
        if (unused(p, INDUCTION) || p.inductionMode == EngineConfig.NONE) return "No turbo";
        return p.inductionMode == EngineConfig.TURBO ? "Turbo" : "Supercharger";
    }

    private void step(int field, int by) {
        EngineConfig.DriveProfile p = EngineConfig.profile(at);
        if (field == VOLUME) {
            choose(field, Math.max(0, Math.min(100, Math.round(p.volume / 5f) + by * 5)));
            return;
        }
        int first = locked(p, field) ? 1 : 0, count = first == 1 ? 4 : options(field).length;
        choose(field, first + (selected(p, field) - first + by + count) % count);
    }

    // Without a live car mode, opening a profile also plays it, so changes can be heard.
    private void select(int profile) {
        at = profile;
        EngineConfig.Snapshot s = EngineConfig.snapshot();
        if (s.profileIndex >= 0 && !s.hasCarMode && s.profileIndex != profile) host.preview(profile);
    }

    private void perform(Hit hit) {
        switch (hit.action) {
            case BACK: back(); break;
            case CLOSE: host.close(); break;
            case LIST: host.list(); break;
            case TOGGLE: host.enabled(!on()); break;
            case OPEN: select(hit.value); page = PROFILE; break;
            case TAB: select(hit.value); break;
            case FIELD: field = hit.value; page = CHOOSE; break;
            case DOWN: step(hit.value, -1); break;
            case UP: step(hit.value, 1); break;
            case PICK: choose(field, hit.value); page = PROFILE; break;
        }
        invalidate();
    }

    private float scale() { return Math.min(getWidth() / 1920f, getHeight() / 720f); }

    private Hit find(MotionEvent event) {
        float scale = scale();
        if (scale <= 0) return null;
        float x = (event.getX() - (getWidth() - 1920 * scale) / 2) / scale;
        float y = (event.getY() - (getHeight() - 720 * scale) / 2) / scale;
        for (Hit hit : hits)
            if (x >= hit.left && x < hit.right && y >= hit.top && y < hit.bottom) return hit;
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = find(event);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                Hit hit = find(event), started = pressed;
                pressed = null;
                invalidate();
                if (hit != null && hit.same(started)) {
                    playSoundEffect(android.view.SoundEffectConstants.CLICK);
                    perform(hit);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = null;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        hits.clear();
        canvas.drawColor(BG);
        float scale = scale();
        canvas.save();
        canvas.translate((getWidth() - 1920 * scale) / 2, (getHeight() - 720 * scale) / 2);
        canvas.scale(scale, scale);
        // Everything inside a profile needs profiles switched on.
        if (!on()) page = HOME;
        if (page == HOME) home(canvas);
        else if (page == PROFILE) profile(canvas);
        else if (field == VOLUME) volume(canvas);
        else chooser(canvas);
        canvas.restore();
    }

    private void box(Canvas c, float x, float y, float w, float h, float radius, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        rect.set(x, y, x + w, y + h);
        c.drawRoundRect(rect, radius, radius, paint);
    }

    private void button(Canvas c, float x, float y, float w, float h, float radius, int color, int action, int value) {
        box(c, x, y, w, h, radius, color);
        Hit hit = new Hit();
        hit.left = x;
        hit.top = y;
        hit.right = x + w;
        hit.bottom = y + h;
        hit.action = action;
        hit.value = value;
        hits.add(hit);
        if (hit.same(pressed)) box(c, x, y, w, h, radius, 0x30ffffff);
    }

    private float text(Canvas c, String s, float x, float y, float size, int color, Paint.Align align,
                       boolean bold, float width) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : medium);
        paint.setTextAlign(align);
        paint.setTextSize(size);
        float w = paint.measureText(s);
        if (w > width) paint.setTextSize(size * width / w);
        c.drawText(s, x, y + paint.getTextSize() * .355f, paint);
        return Math.min(w, width);
    }

    private void stroke(int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
    }

    private void line(Canvas c, float x, float y, float u, float v) { c.drawLine(x, y, u, v, paint); }

    private void chevron(Canvas c, float x, float y, float size, int direction, int color) {
        stroke(color, size * .34f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float tip = x + direction * size * .45f, tail = x - direction * size * .45f;
        line(c, tail, y - size, tip, y);
        line(c, tip, y, tail, y + size);
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    private void sign(Canvas c, float x, float y, float size, boolean plus, int color) {
        stroke(color, size * .32f);
        line(c, x - size, y, x + size, y);
        if (plus) line(c, x, y - size, x, y + size);
    }

    private float headerButton(Canvas c, float right, String name, int color, int ink, int action, int value) {
        paint.setTypeface(medium);
        paint.setTextSize(34);
        float w = paint.measureText(name) + 76;
        button(c, right - w, 24, w, 96, 14, color, action, value);
        text(c, name, right - w / 2, 72, 34, ink, Paint.Align.CENTER, false, w);
        return right - w - 20;
    }

    private float close(Canvas c) {
        button(c, 1768, 24, 120, 96, 14, BUTTON, CLOSE, 0);
        stroke(TEXT, 6);
        line(c, 1812, 56, 1844, 88);
        line(c, 1844, 56, 1812, 88);
        return 1748;
    }

    private void innerHeader(Canvas c, String title) {
        button(c, 32, 24, 150, 96, 14, BUTTON, BACK, 0);
        chevron(c, 107, 72, 22, -1, TEXT);
        text(c, title, 206, 72, 44, MainActivity.PROFILE_COLORS[at], Paint.Align.LEFT, false, 800);
    }

    private void home(Canvas c) {
        boolean on = on();
        text(c, on ? "Drive profiles" : "Drive profiles are off", 32, 72, 44, TEXT, Paint.Align.LEFT, false, 800);
        float right = close(c);
        right = headerButton(c, right, "List view", BUTTON, TEXT, LIST, 0);
        headerButton(c, right, on ? "Profiles on" : "Turn on", on ? BUTTON : 0xff45d5a6, on ? TEXT : DARK, TOGGLE, 0);
        int active = EngineConfig.snapshot().profileIndex;
        float w = (1856 - 48) / 3f;
        for (int i = 0; i < 3; i++) {
            EngineConfig.DriveProfile p = EngineConfig.profile(i);
            float x = 32 + i * (w + 24);
            boolean live = i == active;
            int color = MainActivity.PROFILE_COLORS[i], ink = live ? DARK : on ? TEXT : 0xff848c94;
            if (on) button(c, x, 144, w, 544, 20, live ? color : PANEL, OPEN, i);
            else box(c, x, 144, w, 544, 20, 0xff14181d);
            text(c, NAMES[i], x + 38, 202, 40, live ? DARK : on ? color : ink, Paint.Align.LEFT, false, 300);
            if (live) text(c, "Active", x + w - 38, 202, 32, DARK, Paint.Align.RIGHT, false, 200);
            text(c, value(p, ENGINE), x + 38, 390, 92, ink, Paint.Align.LEFT, true, w - 76);
            text(c, induction(p), x + 38, 576, 38, ink, Paint.Align.LEFT, false, 290);
            text(c, value(p, GEARBOX), x + 38, 628, 38, ink, Paint.Align.LEFT, false, 290);
            glyph(c, p.dashboard, x + w - 38 - 190, 557, ink);
        }
    }

    /** Small outline of the profile's dashboard, 190 x 95. */
    private void glyph(Canvas c, int style, float x, float y, int color) {
        c.save();
        c.translate(x, y);
        c.scale(190 / 120f, 190 / 120f);
        stroke(color, 3.5f);
        if (style == GaugeClusterView.CLASSIC) {
            c.drawCircle(30, 32, 22, paint);
            c.drawCircle(90, 32, 22, paint);
            line(c, 30, 32, 18, 20);
            line(c, 90, 32, 100, 18);
        } else {
            line(c, 14, 6, 106, 6); line(c, 106, 6, 116, 16); line(c, 116, 16, 116, 44); line(c, 116, 44, 106, 54);
            line(c, 106, 54, 14, 54); line(c, 14, 54, 4, 44); line(c, 4, 44, 4, 16); line(c, 4, 16, 14, 6);
            if (style == GaugeClusterView.DIGITAL) {
                line(c, 20, 18, 100, 18);
                for (int i = 0; i < 3; i++) c.drawRect(22 + i * 29, 30, 40 + i * 29, 44, paint);
            } else {
                line(c, 4, 34, 116, 34);
                line(c, 56, 34, 36, 54);
                line(c, 64, 34, 84, 54);
                line(c, 24, 22, 96, 22);
            }
        }
        c.restore();
    }

    private void profile(Canvas c) {
        int active = EngineConfig.snapshot().profileIndex;
        innerHeader(c, NAMES[at] + (at == active ? ", active" : ""));
        float right = close(c);
        for (int i = 2; i >= 0; i--) {
            int color = MainActivity.PROFILE_COLORS[i];
            right = headerButton(c, right, NAMES[i], i == at ? color : BUTTON, i == at ? DARK : color, TAB, i);
        }
        EngineConfig.DriveProfile p = EngineConfig.profile(at);
        for (int i = 0; i < FIELDS.length; i++) {
            float x = 32 + (i / 4) * 940, y = 144 + (i % 4) * 140;
            boolean off = unused(p, i);
            int ink = off ? 0xff848c94 : TEXT;
            if (off) {
                box(c, x, y, 916, 124, 18, 0xff14181d);
            } else {
                // One rounded row; the arrows overlap its right end.
                button(c, x, y, 608, 124, 18, PANEL, FIELD, i);
                box(c, x + 580, y, 32, 124, 0, PANEL);
                button(c, x + 766, y, 150, 124, 18, ARROW, UP, i);
                box(c, x + 762, y, 30, 124, 0, ARROW);
                button(c, x + 612, y, 150, 124, 0, ARROW, DOWN, i);
                box(c, x + 608, y, 4, 124, 0, BG);
                box(c, x + 762, y, 4, 124, 0, BG);
                if (i == VOLUME) {
                    sign(c, x + 687, y + 62, 26, false, TEXT);
                    sign(c, x + 841, y + 62, 26, true, TEXT);
                } else {
                    chevron(c, x + 687, y + 62, 28, -1, TEXT);
                    chevron(c, x + 841, y + 62, 28, 1, TEXT);
                }
            }
            String name = FIELDS[i];
            if (i == INDUCTION && !off && p.inductionMode != EngineConfig.NONE)
                name += p.inductionMode == EngineConfig.TURBO ? ", turbo" : ", supercharger";
            text(c, name, x + 30, y + 34, 30, off ? ink : SOFT, Paint.Align.LEFT, false, 540);
            text(c, value(p, i), x + 30, y + 82, 52, ink, Paint.Align.LEFT, true, 540);
        }
    }

    private void chooser(Canvas c) {
        innerHeader(c, NAMES[at] + ": " + FIELDS[field]);
        close(c);
        String[] names = options(field);
        EngineConfig.DriveProfile p = EngineConfig.profile(at);
        int first = locked(p, field) ? 1 : 0, selected = selected(p, field) - first;
        if (first == 1) names = java.util.Arrays.copyOfRange(names, 1, 5);
        int columns = names.length > 12 ? 6 : names.length > 6 ? 4 : names.length == 4 ? 2 : 3;
        int rows = (names.length + columns - 1) / columns;
        float w = (1856 - 16 * (columns - 1)) / (float) columns, h = (544 - 16 * (rows - 1)) / (float) rows;
        float size = columns == 6 ? 44 : 58;
        for (int i = 0; i < names.length; i++) {
            float x = 32 + (i % columns) * (w + 16), y = 144 + (i / columns) * (h + 16);
            boolean on = i == selected;
            button(c, x, y, w, h, 20, on ? MainActivity.PROFILE_COLORS[at] : PANEL, PICK, first + i);
            int ink = on ? DARK : TEXT, split = names[i].indexOf(" / ");
            String name = split < 0 ? names[i] : names[i].substring(split + 3);
            text(c, name, x + w / 2, y + h / 2 - (split < 0 ? 0 : 20), size, ink, Paint.Align.CENTER, true, w - 28);
            if (split >= 0) text(c, names[i].substring(0, split), x + w / 2, y + h / 2 + 34, 34, ink,
                    Paint.Align.CENTER, false, w - 28);
        }
    }

    private void volume(Canvas c) {
        innerHeader(c, NAMES[at] + ": Volume");
        close(c);
        button(c, 32, 144, 420, 544, 20, BUTTON, DOWN, VOLUME);
        button(c, 1468, 144, 420, 544, 20, BUTTON, UP, VOLUME);
        sign(c, 242, 416, 58, false, TEXT);
        sign(c, 1678, 416, 58, true, TEXT);
        text(c, value(EngineConfig.profile(at), VOLUME), 960, 416, 240, MainActivity.PROFILE_COLORS[at],
                Paint.Align.CENTER, true, 960);
    }
}
