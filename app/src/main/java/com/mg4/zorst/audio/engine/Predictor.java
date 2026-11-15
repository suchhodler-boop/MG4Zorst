package com.mg4.zorst.audio.engine;

/* JADX INFO: loaded from: classes.dex */
final class Predictor {
    private boolean init;
    private long lastTime;
    private double lastValue;
    private final double maxRate;
    private double slope;
    private final double tau;
    private double value;

    Predictor(double d, double d2) {
        this.tau = d;
        this.maxRate = d2;
    }

    void sample(double d, long j) {
        if (!this.init) {
            this.value = d;
            this.lastValue = d;
            this.lastTime = j;
            this.init = true;
            return;
        }
        long j2 = this.lastTime;
        if (j == j2) {
            return;
        }
        double d2 = (j - j2) / 1.0E9d;
        if (d2 > 0.0d && d2 < 0.6d) {
            double d3 = (d - this.lastValue) / d2;
            double d4 = this.maxRate;
            double dMax = Math.max(-d4, Math.min(d4, d3));
            double d5 = this.slope;
            this.slope = d5 + ((dMax - d5) * 0.6d);
        } else {
            this.slope = 0.0d;
        }
        this.lastValue = d;
        this.lastTime = j;
    }

    double update(long j, double d) {
        if (!this.init) {
            return this.value;
        }
        double dMin = this.lastValue + (this.slope * Math.min(0.25d, Math.max(0.0d, (j - this.lastTime) / 1.0E9d)));
        double d2 = this.value;
        double dMin2 = d2 + ((dMin - d2) * Math.min(1.0d, d / this.tau));
        this.value = dMin2;
        return dMin2;
    }

    void reset() {
        this.init = false;
        this.slope = 0.0d;
    }
}
