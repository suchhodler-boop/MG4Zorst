package com.mg4.zorst.audio.engine;

/* JADX INFO: loaded from: classes.dex */
final class RpmScale {
    private static final double MAX = 20000.0d;
    static final RpmScale NONE = new RpmScale(7000.0d);
    private static final double START = 1000.0d;
    final double dispMax;

    RpmScale(double d) {
        this.dispMax = Math.max(1500.0d, d);
    }

    static RpmScale forMax(double d) {
        return new RpmScale(d);
    }

    double map(double d) {
        return d <= START ? d : Math.min(MAX, (((d - START) * (this.dispMax - START)) / 6000.0d) + START);
    }
}
