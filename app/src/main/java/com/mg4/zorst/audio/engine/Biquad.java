package com.mg4.zorst.audio.engine;

/* JADX INFO: loaded from: classes.dex */
final class Biquad {
    private double a1;
    private double a2;
    private double b0;
    private double b1;
    private double b2;
    private double z1;
    private double z2;

    Biquad() {
    }

    void lowpass(double d, double d2, double d3) {
        double d4 = (d * 6.283185307179586d) / d3;
        double dCos = Math.cos(d4);
        double dSin = Math.sin(d4) / (d2 * 2.0d);
        double d5 = dSin + 1.0d;
        double d6 = 1.0d - dCos;
        double d7 = (d6 / 2.0d) / d5;
        this.b0 = d7;
        this.b1 = d6 / d5;
        this.b2 = d7;
        this.a1 = (dCos * (-2.0d)) / d5;
        this.a2 = (1.0d - dSin) / d5;
    }

    void highpass(double d, double d2, double d3) {
        double d4 = (d * 6.283185307179586d) / d3;
        double dCos = Math.cos(d4);
        double dSin = Math.sin(d4) / (d2 * 2.0d);
        double d5 = dSin + 1.0d;
        double d6 = dCos + 1.0d;
        double d7 = (d6 / 2.0d) / d5;
        this.b0 = d7;
        this.b1 = (-d6) / d5;
        this.b2 = d7;
        this.a1 = (dCos * (-2.0d)) / d5;
        this.a2 = (1.0d - dSin) / d5;
    }

    void bandpass(double d, double d2, double d3) {
        double d4 = (d * 6.283185307179586d) / d3;
        double dCos = Math.cos(d4);
        double dSin = Math.sin(d4) / (d2 * 2.0d);
        double d5 = dSin + 1.0d;
        this.b0 = dSin / d5;
        this.b1 = 0.0d;
        this.b2 = (-dSin) / d5;
        this.a1 = (dCos * (-2.0d)) / d5;
        this.a2 = (1.0d - dSin) / d5;
    }

    double process(double d) {
        double d2 = (this.b0 * d) + this.z1;
        this.z1 = ((this.b1 * d) - (this.a1 * d2)) + this.z2;
        this.z2 = (this.b2 * d) - (this.a2 * d2);
        return d2;
    }
}
