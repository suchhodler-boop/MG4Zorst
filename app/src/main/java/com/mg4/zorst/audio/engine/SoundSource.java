package com.mg4.zorst.audio.engine;

/* JADX INFO: loaded from: classes.dex */
interface SoundSource {
    boolean cranking();

    boolean firing();

    boolean limiter();

    double load();

    boolean overrun();

    double overrunTime();

    double pedal();

    double rpm();
}
