package com.mg4.zorst.audio.engine;

import java.util.LinkedHashMap;
import java.util.Map;

/* JADX INFO: loaded from: classes.dex */
final class EngineProfile {
    static final Map<String, EngineProfile> ALL = new LinkedHashMap();
    static final EngineProfile DEFAULT = add(new EngineProfile("v8", "V8 Cross-Plane (US-Muscle)", even(8), new int[]{0, 1, 0, 1, 1, 0, 1, 0}, new double[]{0.62d, 0.71d, 0.55d, 0.8d, 0.66d, 0.58d, 0.75d, 0.69d}, new double[]{2.55d, 2.85d}, 0.2d, 230.0d, 1.0d, 1.0d, new double[]{92.0d, 104.0d}, new double[]{1150.0d, 1290.0d}, 1.0d, 1.0d));
    final boolean rotary;
    final boolean diesel;
    final int[] bank;
    final double bark;
    final double brightness;
    final double[] chamber;
    final double crossMix;
    final double[] fireAngle;
    final double gain;
    final String id;
    final double lope;
    final String name;
    final double[] pipeLen;
    final double pulseWidth;
    final double[] rasp;
    final double[] runnerLen;

    private EngineProfile(String str, String str2, double[] dArr, int[] iArr, double[] dArr2, double[] dArr3, double d, double d2, double d3, double d4, double[] dArr4, double[] dArr5, double d5, double d6) {
        this.rotary = str.equals("13b");
        this.diesel = str.equals("dieseli6");
        this.id = str;
        this.name = str2;
        this.fireAngle = dArr;
        this.bank = iArr;
        this.runnerLen = dArr2;
        this.pipeLen = dArr3;
        this.crossMix = d;
        this.pulseWidth = d2;
        this.lope = d3;
        this.bark = d4;
        this.chamber = dArr4;
        this.rasp = dArr5;
        this.brightness = d5;
        this.gain = Math.sqrt(8.0d / ((double) dArr.length)) * d6;
    }

    int cylinders() {
        return this.fireAngle.length;
    }

    private static double[] even(int i) {
        double[] dArr = new double[i];
        for (int i2 = 0; i2 < i; i2++) {
            dArr[i2] = (((double) i2) * 720.0d) / ((double) i);
        }
        return dArr;
    }

    private static int[] alternating(int i) {
        int[] iArr = new int[i];
        for (int i2 = 0; i2 < i; i2++) {
            iArr[i2] = i2 & 1;
        }
        return iArr;
    }

    private static double[] runners(int i, double d) {
        double[] dArr = new double[i];
        for (int i2 = 0; i2 < i; i2++) {
            dArr[i2] = ((Math.sin(((double) i2) * 2.4d) * 0.04d) + 1.0d) * d;
        }
        return dArr;
    }

    static {
        // Experimental inline-three: 240-degree firing spacing, not a pitch-shifted four.
        add(new EngineProfile("r3", "Inline 3", even(3), new int[]{0, 0, 0},
                new double[]{0.52d, 0.56d, 0.49d}, new double[]{2.15d, 2.2d},
                0.5d, 240.0d, 0.58d, 1.1d, new double[]{112.0d, 120.0d},
                new double[]{1450.0d, 1580.0d}, 1.12d, 0.79d));
        // Volvo 2.5 inline-five: physical-cylinder order 1-2-4-5-3; 144-degree event spacing.
        add(new EngineProfile("volvo5", "Volvo 2.5 Inline 5",
                new double[]{0,144,576,288,432}, new int[]{0,0,0,0,0},
                new double[]{0.48,0.54,0.62,0.67,0.72}, new double[]{2.35,2.45},
                0.5,235,0.45,1.1,new double[]{105,118},new double[]{1380,1620},1.08,0.82));
        // Two-rotor Wankel — fat boom chamber (BRAP), not mid rasp (cling/clang).
        add(new EngineProfile("13b", "Mazda 13B",
                new double[]{0,180,360,540}, new int[]{0,1,0,1},
                new double[]{0.22,0.36,0.24,0.34}, new double[]{2.20,2.45},
                0.28,160,0.55,0.62,new double[]{62,82},new double[]{200,280},0.98,1.00));
        add(new EngineProfile("v8flat", "V8 Flat-Plane (Rennsport)", even(8), alternating(8), runners(8, 0.46d), new double[]{1.85d, 1.95d}, 0.15d, 215.0d, 0.3d, 1.25d, new double[]{135.0d, 148.0d}, new double[]{1750.0d, 1900.0d}, 1.35d, 0.87d));
        add(new EngineProfile("r6", "Reihen-6 (seidig)", even(6), alternating(6), runners(6, 0.6d), new double[]{2.35d, 2.45d}, 0.45d, 235.0d, 0.35d, 0.85d, new double[]{110.0d, 118.0d}, new double[]{1450.0d, 1550.0d}, 1.1d, 0.82d));
        add(new EngineProfile("r4", "Reihen-4 (Hot Hatch)", even(4), new int[]{0, 1, 0, 1}, runners(4, 0.5d), new double[]{2.1d, 2.2d}, 0.5d, 240.0d, 0.5d, 1.1d, new double[]{125.0d, 132.0d}, new double[]{1600.0d, 1700.0d}, 1.2d, 0.79d));
        add(new EngineProfile("boxer", "Boxer-4 (Grummeln)", even(4), new int[]{0, 1, 0, 1}, new double[]{0.42d, 0.79d, 0.46d, 0.84d}, new double[]{2.3d, 2.3d}, 0.55d, 240.0d, 0.8d, 1.0d, new double[]{98.0d, 104.0d}, new double[]{1300.0d, 1380.0d}, 1.0d, 0.77d));
        add(new EngineProfile("v10", "V10 (hoch und rau)", even(10), alternating(10), runners(10, 0.48d), new double[]{1.95d, 2.05d}, 0.15d, 210.0d, 0.3d, 1.3d, new double[]{140.0d, 155.0d}, new double[]{2100.0d, 2300.0d}, 1.4d, 1.18d));
        add(new EngineProfile("v12", "V12 (glatt und dicht)", even(12), alternating(12), runners(12, 0.55d), new double[]{2.15d, 2.25d}, 0.2d, 220.0d, 0.2d, 0.9d, new double[]{118.0d, 126.0d}, new double[]{1900.0d, 2050.0d}, 1.25d, 1.43d));
    }

    private static EngineProfile add(EngineProfile engineProfile) {
        ALL.put(engineProfile.id, engineProfile);
        return engineProfile;
    }

    static EngineProfile get(String str) {
        return ALL.getOrDefault(str, DEFAULT);
    }

    static {
        // Even-fire V6: six events over 720 degrees, with distinct paired-bank exhaust paths.
        add(new EngineProfile("v6", "V6", even(6), alternating(6),
                new double[]{0.48,0.62,0.54,0.69,0.58,0.65}, new double[]{2.55,2.7},
                0.22,245,0.55,1.08,new double[]{98,112},new double[]{1280,1490},1.02,0.84));
        add(new EngineProfile("r4t", "Turbo 4 Cyl", even(4), new int[]{0,1,0,1},
                new double[]{0.36,0.42,0.39,0.45},new double[]{2.35,2.45},
                0.48,245,0.42,1.04,new double[]{116,128},new double[]{1460,1600},1.08,0.80));
        // F1 idle: V8-style uneven runners/lope, but milder (smoother than cross-plane V8).
        double[] f1Fire = new double[10], f1Run = new double[10];
        int[] f1Banks = new int[10];
        // Compressed V8 runner contrast (~45% of muscle V8 spread) across 10 cylinders.
        double[] f1RunShape = {0.62, 0.71, 0.55, 0.80, 0.66, 0.58, 0.75, 0.69, 0.64, 0.72};
        double runMean = 0;
        for (double v : f1RunShape) runMean += v;
        runMean /= f1RunShape.length;
        for (int n = 0; n < 10; n++) {
            f1Fire[n] = n * 72.0d;
            f1Banks[n] = n & 1;
            f1Run[n] = 0.26d * (1.0d + 0.45d * ((f1RunShape[n] / runMean) - 1.0d));
        }
        // V8 lope is 0.20; a bit smoother for F1.
        add(new EngineProfile("f1v10", "F1 V10", f1Fire, f1Banks, f1Run,
                new double[]{0.94d, 0.94d * 1.045d}, 0.14d, 120.0d, 0.12d, 1.35d,
                new double[]{360.0d, 360.0d * 1.07d}, new double[]{2750.0d, 2750.0d * 1.08d}, 1.45d, 0.78d));
        // Futuristic uses ElectricSwellVoice; stub profile kept for id lookup only.
        add(new EngineProfile("futuristic", "Futuristic", even(4), new int[]{0,1,0,1},
                new double[]{0.40,0.44,0.42,0.46}, new double[]{2.40,2.50},
                0.20,180,0.20,0.90,new double[]{90,100},new double[]{1100,1200},0.85,0.70));
        // Diesel inline-six: low thump, metallic knock, short rev ceiling character.
        add(new EngineProfile("dieseli6", "Diesel Inline 6", even(6), new int[]{0,0,0,0,0,0},
                new double[]{0.68,0.74,0.71,0.78,0.70,0.76}, new double[]{2.85,2.95},
                0.55,290,0.42,1.35,new double[]{58,72},new double[]{420,560},0.58,0.92));
        // Flat-six / boxer-six: opposing banks, bright mid howl.
        add(new EngineProfile("flat6", "Flat 6", even(6), alternating(6),
                new double[]{0.40,0.78,0.44,0.82,0.48,0.86}, new double[]{2.15,2.15},
                0.35,225,0.28,1.15,new double[]{118,128},new double[]{1680,1820},1.28,0.86));
        // Twin-turbo cross-plane V8: darker muscle boom with turbo-oriented exhaust.
        add(new EngineProfile("v8tt", "Twin Turbo V8",
                even(8), new int[]{0,1,0,1,1,0,1,0},
                new double[]{0.58,0.68,0.52,0.76,0.62,0.55,0.72,0.66}, new double[]{2.70,2.95},
                0.18,240,0.22,1.08,new double[]{78,90},new double[]{980,1120},0.88,1.05));
        // Preserve the original id for saved selections and per-engine settings.
        add(new EngineProfile("futuristicb", "Orbit EV", even(4), new int[]{0,1,0,1},
                new double[]{0.40,0.44,0.42,0.46}, new double[]{2.40,2.50},
                0.20,180,0.20,0.90,new double[]{90,100},new double[]{1100,1200},0.85,0.70));
    }
}
