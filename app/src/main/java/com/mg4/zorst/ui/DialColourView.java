package com.mg4.zorst.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/** Dark or white faces for the Classic dials. */
final class DialColourView extends TouchPanel {
    interface Host { void picked(int style); void close(); }

    private static final int CLOSE = -1;
    private final Host host;
    private final int current;
    private final Bitmap faces = load("dials.webp", false), soft = load("soft.webp", false);

    DialColourView(Context context, int current, Host host) {
        super(context);
        this.host = host;
        this.current = current;
        setContentDescription("Dial colour");
    }

    @Override void perform(int action, int value) {
        if (action == CLOSE) host.close();
        else host.picked(action);
    }

    @Override void paint(Canvas c) {
        image(c, soft, 0, 0, 1920, 720);
        text(c, "Dial colour", 960, 72, 46, TEXT, Paint.Align.CENTER, true, 900);
        key(c, 1768, 24, 120, 96, 18, false, ACCENT, CLOSE, 0);
        stroke(TEXT, 6);
        line(c, 1812, 56, 1844, 88);
        line(c, 1844, 56, 1812, 88);
        int[] styles = {GaugeClusterView.CLASSIC, GaugeClusterView.CLASSIC_WHITE};
        for (int i = 0; i < 2; i++) {
            float x = 32 + i * 936;
            boolean on = styles[i] == current;
            key(c, x, 144, 920, 470, 24, on, ACCENT, styles[i], 0);
            image(c, faces, 0, i * 240, 640, i * 240 + 240, x + 16, 160, 888, 333);
            text(c, i == 0 ? "Dark" : "White", x + 460, 554, 54, on ? DARK : TEXT, Paint.Align.CENTER, true, 800);
        }
        text(c, "Hold a finger on the Classic dials to open this", 960, 658, 34, SOFT, Paint.Align.CENTER, false, 1400);
    }
}
