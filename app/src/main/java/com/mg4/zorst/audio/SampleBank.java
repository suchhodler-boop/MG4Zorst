package com.mg4.zorst.audio;

import android.content.res.AssetManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * v0.1.60: engine-sim V6 loop bank (rendered by Codex's engine-sim
 * bank renderer, cleaned + cycle-aligned offline). Two rails:
 * coast (light throttle) and power (heavy throttle), each with loops at
 * measured true RPMs. The runtime crossfades within and between rails.
 */
public final class SampleBank {
    public static final float[] COAST_RPM = {1034.1f, 1850.3f, 3482.5f, 5658.2f};
    public static final float[] POWER_RPM = {1034.1f, 2395.0f, 4461.7f, 6964.9f};
    private static final String[] COAST_NAMES = {"idle", "low_light", "mid_light", "high_light"};
    private static final String[] POWER_NAMES = {"idle", "low_heavy", "mid_heavy", "high_heavy"};

    private static volatile float[][] sCoast;
    private static volatile float[][] sPower;
    private static volatile boolean sLoaded = false;

    private SampleBank() {
    }

    public static boolean isLoaded() {
        return sLoaded;
    }

    public static float[] coast(int index) {
        float[][] c = sCoast;
        return c != null && index >= 0 && index < c.length ? c[index] : null;
    }

    public static float[] power(int index) {
        float[][] p = sPower;
        return p != null && index >= 0 && index < p.length ? p[index] : null;
    }

    public static synchronized void load(AssetManager assets) {
        if (sLoaded) {
            return;
        }
        try {
            float[][] c = new float[COAST_NAMES.length][];
            float[][] p = new float[POWER_NAMES.length][];
            for (int i = 0; i < COAST_NAMES.length; i++) {
                c[i] = read(assets, "esbank/" + COAST_NAMES[i] + ".raw");
            }
            for (int i = 0; i < POWER_NAMES.length; i++) {
                p[i] = read(assets, "esbank/" + POWER_NAMES[i] + ".raw");
            }
            sCoast = c;
            sPower = p;
            sLoaded = true;
        } catch (Throwable t) {
            sLoaded = false;
        }
    }

    private static float[] read(AssetManager assets, String name) throws IOException {
        InputStream in = assets.open(name);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(1 << 16);
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) {
                bo.write(buf, 0, r);
            }
            byte[] b = bo.toByteArray();
            float[] x = new float[b.length / 2];
            for (int i = 0; i < x.length; i++) {
                x[i] = ((short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8))) / 32768f;
            }
            return x;
        } finally {
            in.close();
        }
    }
}
