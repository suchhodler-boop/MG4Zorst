package com.mg4.zorst.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;

/** Large touch controls drawn in a fixed 1920 x 720 design space. Redraws only when something changes. */
abstract class TouchPanel extends View {
    static final int BG = 0xff0a0c0f, PANEL = 0xff1e232b, BUTTON = 0xff262c36, ARROW = 0xff333b47, OFF = 0xff14181d;
    static final int TEXT = 0xfff4f7f9, SOFT = 0xffc3ccd3, DARK = 0xff08100e, FADED = 0xff848c94;
    static final int ACCENT = 0xff48d7b3;

    static final int ENGINE = 0, TURBO = 1, GEARBOX = 2, TUNE = 3, SOUND = 4, DIALS = 5, PLAY = 6,
            STOP = 7, TEST = 8, PULSE = 9, UPDATE = 10, DRIVE = 11, KEY = 12, LINK = 13,
            FLAG = 14, NONE = 15, BLOWER = 16, TICK = 17, ROTOR = 18, WAVE = 19, BOLT = 20,
            BOOST = 21;
    // Outlines in a 48 x 48 box, using absolute M, L, C and Z only.
    private static final String[] ICONS = {
            "M8 20L14 20L18 14L30 14L34 20L38 20L38 25L42 25L42 20L44 20L44 38L42 38L42 33L38 33L38 38L16 38L12 33L8 33ZM20 8L30 8M25 8L25 14",
            "M25 9C16.8 8.9 9.8 15 8.9 23.2C8 31.3 13.4 38.9 21.4 40.6C29.4 42.4 37.4 37.8 40 30M25 9L42 9L42 20L31 20M25 18C21.1 18 18 21.1 18 25C18 28.9 21.1 32 25 32C28.9 32 32 28.9 32 25",
            "M12 10L12 38M24 10L24 38M36 10L36 24L12 24M12 6.5L12 9.5M24 6.5L24 9.5M36 6.5L36 9.5",
            "M10 7L10 16M10 26L10 41M24 7L24 28M24 38L24 41M38 7L38 11M38 21L38 41M10 16C7.2 16 5 18.2 5 21C5 23.8 7.2 26 10 26C12.8 26 15 23.8 15 21C15 18.2 12.8 16 10 16M24 28C21.2 28 19 30.2 19 33C19 35.8 21.2 38 24 38C26.8 38 29 35.8 29 33C29 30.2 26.8 28 24 28M38 11C35.2 11 33 13.2 33 16C33 18.8 35.2 21 38 21C40.8 21 43 18.8 43 16C43 13.2 40.8 11 38 11",
            "M8 19L15 19L25 11L25 37L15 29L8 29ZM31 18C34.1 21.4 34.1 26.6 31 30M36 13C41.8 19.2 41.8 28.8 36 35",
            "M8 34C5.5 26.9 7.9 19.1 13.9 14.6C19.9 10.1 28.1 10.1 34.1 14.6C40.1 19.1 42.5 26.9 40 34M24 28L32 18M12 34L36 34",
            "M16 10L38 24L16 38Z",
            "M13 13L35 13L35 35L13 35Z",
            "M14 38L34 38M24 38L24 26M10 26C10 18.3 16.3 12 24 12C31.7 12 38 18.3 38 26M24 26L31 17",
            "M9 25L16 25L21 12L28 36L33 25L39 25",
            "M24 8L24 28M15 20L24 29L33 20M10 38L38 38",
            "M14 10L23 10C30.7 10 37 16.3 37 24C37 31.7 30.7 38 23 38L14 38Z",
            "M17 31C13.1 31 10 27.9 10 24C10 20.1 13.1 17 17 17C20.9 17 24 20.1 24 24C24 27.9 20.9 31 17 31M22 24L41 24M35 24L35 31",
            "M20 28L28 20M17 22L12 27C9.2 29.8 9.2 34.2 12 37C14.8 39.8 19.2 39.8 22 37L27 32M31 26L36 21C38.8 18.2 38.8 13.8 36 11C33.2 8.2 28.8 8.2 26 11L21 16",
            "M12 42L12 8L36 8L30 17L36 26L12 26",
            "M24 9C15.7 9 9 15.7 9 24C9 32.3 15.7 39 24 39C32.3 39 39 32.3 39 24C39 15.7 32.3 9 24 9M14 34L34 14",
            "M8 16L40 16L40 34L8 34ZM16 16L16 9L32 9L32 16M15 25L33 25M15 34L15 39M33 34L33 39",
            "M12 25L20 33L36 15",
            "M24 5C34.7 12.3 40.3 21.7 41 33C29.7 38.3 18.3 38.3 7 33C7.7 21.7 13.3 12.3 24 5Z",
            "M4 22L12 22L17 9L25 35L32 15L37 22L44 22",
            "M28 5L11 27L22 27L19 43L37 19L26 19Z",
            "M20 16C15.8 16.2 12.3 19.4 11.6 23.6C11 27.7 13.3 31.8 17.2 33.4C21.2 34.9 25.6 33.5 28 30M20 16L30 16",
    };

    private static final class Hit {
        float left, top, right, bottom, from, span;
        int action, value;
        boolean same(Hit other) { return other != null && action == other.action && value == other.value; }
    }

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint picture = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final ArrayList<Hit> hits = new ArrayList<>();
    private final HashMap<Long, LinearGradient> shades = new HashMap<>();
    private final Path[] outlines = new Path[ICONS.length];
    private Hit pressed;
    private boolean sliding;

    TouchPanel(Context context) { super(context); }

    abstract void paint(Canvas canvas);
    abstract void perform(int action, int value);

    /** A slider moved to this fraction. The last call of a drag has done set. */
    void slide(int action, float fraction, boolean done) {}

    /** Pictures travel as plain files beside the shift recordings. */
    static Bitmap load(String name, boolean mutable) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inMutable = mutable;
        options.inScaled = false;
        try (InputStream in = TouchPanel.class.getResourceAsStream("/ui/" + name)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) throw new IllegalStateException("Cannot read " + name);
            return bitmap;
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private float scale() { return Math.min(getWidth() / 1920f, getHeight() / 720f); }

    private float designX(MotionEvent event) {
        return (event.getX() - (getWidth() - 1920 * scale()) / 2) / scale();
    }

    private Hit find(MotionEvent event) {
        if (scale() <= 0) return null;
        float x = designX(event);
        float y = (event.getY() - (getHeight() - 720 * scale()) / 2) / scale();
        for (Hit hit : hits)
            if (x >= hit.left && x < hit.right && y >= hit.top && y < hit.bottom) return hit;
        return null;
    }

    /** Forget a touch that something else has taken over. */
    void release() {
        if (sliding) slide(pressed.action, -1, true);
        pressed = null;
        sliding = false;
        invalidate();
    }

    private void drag(MotionEvent event, boolean done) {
        slide(pressed.action, Math.max(0, Math.min(1, (designX(event) - pressed.from) / pressed.span)), done);
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = find(event);
                sliding = pressed != null && pressed.span > 0;
                if (sliding) drag(event, false);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (sliding) drag(event, false);
                return true;
            case MotionEvent.ACTION_UP:
                if (sliding) {
                    drag(event, true);
                    sliding = false;
                    pressed = null;
                    return true;
                }
                Hit hit = find(event), started = pressed;
                pressed = null;
                invalidate();
                if (hit != null && hit.same(started)) {
                    playSoundEffect(android.view.SoundEffectConstants.CLICK);
                    perform(hit.action, hit.value);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                release();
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
        paint(canvas);
        canvas.restore();
    }

    void image(Canvas c, Bitmap bitmap, float x, float y, float w, float h) {
        image(c, bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), x, y, w, h);
    }

    void image(Canvas c, Bitmap bitmap, int l, int t, int r, int b, float x, float y, float w, float h) {
        android.graphics.Rect part = new android.graphics.Rect();
        part.set(l, t, r, b);
        rect.set(x, y, x + w, y + h);
        c.drawBitmap(bitmap, part, rect, picture);
    }

    void box(Canvas c, float x, float y, float w, float h, float radius, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        rect.set(x, y, x + w, y + h);
        c.drawRoundRect(rect, radius, radius, paint);
    }

    /** Top to bottom shading. Shaders are cached by outer colours and height. */
    void shaded(Canvas c, float x, float y, float w, float h, float radius, int top, int middle, int bottom) {
        long key = ((top & 0xffffffL) << 24 | bottom & 0xffffffL) << 12 | Math.round(h) & 0xfffL;
        LinearGradient shade = shades.get(key);
        if (shade == null) shades.put(key, shade = new LinearGradient(0, 0, 0, h,
                new int[]{top, middle, bottom}, null, Shader.TileMode.CLAMP));
        c.save();
        c.translate(x, y);
        paint.setShader(shade);
        box(c, 0, 0, w, h, radius, 0xffffffff);
        paint.setShader(null);
        c.restore();
    }

    private Hit hit(float x, float y, float w, float h, int action, int value) {
        Hit hit = new Hit();
        hit.left = x;
        hit.top = y;
        hit.right = x + w;
        hit.bottom = y + h;
        hit.action = action;
        hit.value = value;
        hits.add(hit);
        return hit;
    }

    void button(Canvas c, float x, float y, float w, float h, float radius, int color, int action, int value) {
        box(c, x, y, w, h, radius, color);
        if (hit(x, y, w, h, action, value).same(pressed)) box(c, x, y, w, h, radius, 0x30ffffff);
    }

    /** A raised satin key. The chosen one is backlit in the given colour. */
    void key(Canvas c, float x, float y, float w, float h, float radius, boolean lit, int color, int action, int value) {
        for (int i = 4; i > 0; i--) {
            float grow = i * (lit ? 4 : 2.5f);
            box(c, x - grow, y - grow + 5, w + 2 * grow, h + 2 * grow, radius + grow,
                    lit ? color & 0xffffff | 0x12000000 : 0x1c000000);
        }
        box(c, x, y, w, h, radius, lit ? mix(color, 0xffffffff, .62f) : 0xff5a6473);
        if (lit) shaded(c, x, y + 2, w, h - 2, radius, mix(color, 0xffffffff, .2f), color, mix(color, 0xff000000, .14f));
        else shaded(c, x, y + 2, w, h - 2, radius, 0xff3c4656, 0xff29313d, 0xff1f252f);
        if (hit(x, y, w, h, action, value).same(pressed)) box(c, x, y, w, h, radius, 0x30ffffff);
    }

    static int mix(int from, int to, float by) {
        int out = 0xff;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            out = out << 8 | Math.round(a + (b - a) * by);
        }
        return out;
    }

    /** Sunken strip that groups related keys. */
    void well(Canvas c, float x, float y, float w, float h) {
        box(c, x, y, w, h, 22, 0x14ffffff);
        box(c, x + 1.5f, y + 1.5f, w - 3, h - 3, 21, 0xff0b0e13);
    }

    /** The whole block reacts to a finger, not only the thin track. */
    void slider(Canvas c, float x, float y, float w, String name, int icon, String value, float at,
                boolean active, int action) {
        int ink = active ? TEXT : FADED;
        if (icon >= 0) icon(c, icon, x, y, 48, active ? ACCENT : FADED, 3);
        text(c, name, icon < 0 ? x : x + 70, y + 25, 36, ink, Paint.Align.LEFT, false, w - 190);
        text(c, value, x + w, y + 25, 48, ink, Paint.Align.RIGHT, true, 190);
        box(c, x, y + 74, w, 24, 12, 0xff343e4b);
        if (!active) return;
        Hit hit = hit(x - 24, y - 16, w + 48, 146, action, 0);
        hit.from = x + 32;
        hit.span = w - 64;
        float knob = x + 32 + (w - 64) * at;
        shaded(c, x, y + 74, knob - x, 24, 12, 0xff6cebcb, ACCENT, 0xff2fbd99);
        box(c, knob - 34, y + 57, 68, 68, 34, 0x60000000);
        box(c, knob - 32, y + 54, 64, 64, 32, ACCENT);
        shaded(c, knob - 27, y + 59, 54, 54, 27, 0xffffffff, 0xffdfe5e9, 0xffb9c3cb);
    }

    float width(String s, float size, boolean bold) {
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : medium);
        paint.setTextSize(size);
        return paint.measureText(s);
    }

    float text(Canvas c, String s, float x, float y, float size, int color, Paint.Align align,
               boolean bold, float width) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextAlign(align);
        float w = width(s, size, bold);
        if (w > width) paint.setTextSize(size * width / w);
        c.drawText(s, x, y + paint.getTextSize() * .355f, paint);
        return Math.min(w, width);
    }

    void stroke(int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
    }

    void line(Canvas c, float x, float y, float u, float v) { c.drawLine(x, y, u, v, paint); }

    void chevron(Canvas c, float x, float y, float size, int direction, int color) {
        stroke(color, size * .34f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float tip = x + direction * size * .45f, tail = x - direction * size * .45f;
        line(c, tail, y - size, tip, y);
        line(c, tip, y, tail, y + size);
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    void sign(Canvas c, float x, float y, float size, boolean plus, int color) {
        stroke(color, size * .32f);
        line(c, x - size, y, x + size, y);
        if (plus) line(c, x, y - size, x, y + size);
    }

    void icon(Canvas c, int name, float x, float y, float size, int color, float width) {
        if (outlines[name] == null) outlines[name] = outline(ICONS[name]);
        c.save();
        c.translate(x, y);
        c.scale(size / 48, size / 48);
        stroke(color, width);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        if (name == PLAY || name == STOP || name == BOLT) paint.setStyle(Paint.Style.FILL_AND_STROKE);
        c.drawPath(outlines[name], paint);
        paint.setStrokeJoin(Paint.Join.MITER);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
        c.restore();
    }

    private static Path outline(String data) {
        Path path = new Path();
        int at = 0;
        while (at < data.length()) {
            char command = data.charAt(at++);
            int end = at;
            while (end < data.length() && "MLCZ".indexOf(data.charAt(end)) < 0) end++;
            if (command == 'Z') { path.close(); continue; }
            String[] numbers = data.substring(at, end).split(" ");
            float[] n = new float[numbers.length];
            for (int i = 0; i < n.length; i++) n[i] = Float.parseFloat(numbers[i]);
            if (command == 'M') path.moveTo(n[0], n[1]);
            else if (command == 'L') path.lineTo(n[0], n[1]);
            else path.cubicTo(n[0], n[1], n[2], n[3], n[4], n[5]);
            at = end;
        }
        return path;
    }
}
