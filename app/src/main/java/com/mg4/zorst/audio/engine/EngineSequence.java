package com.mg4.zorst.audio.engine;

import static java.lang.Math.*;

/** One sequence per playback session. Never overwrites the live gearbox state. */
public final class EngineSequence {
    private static final int RATE = EngineRenderer.RATE;
    private final String profile;
    private final boolean ev, diesel, race, large;
    private final short[] starter;
    private final double rate, catchAt;
    private int frame;
    private boolean starting, stopping;
    private double lastRpm, stopRpm, release, volume, starterMix = 1, gain = 1;

    public static boolean electric(String id) {
        return "futuristic".equals(id) || "futuristicb".equals(id);
    }

    public static boolean longStarter(String id) {
        return id.startsWith("v8") || id.equals("v10") || id.equals("v12") || id.equals("dieseli6");
    }

    public EngineSequence(String id, short[] sample, boolean start) {
        profile = id;
        ev = electric(id);
        race = id.equals("f1v10");
        diesel = id.equals("dieseli6");
        large = longStarter(id);
        rate = race ? 1.35 : diesel ? .86 : 1;
        starter = sample;
        catchAt = sample == null ? 0 : sample.length / (2.0 * RATE * rate) - .007;
        starting = start && (ev || sample != null);
        if (!starting) starterMix = 0;
        if (starting) gain = 0;
    }

    private static double smooth(double x) {
        x = min(1, max(0, x));
        return x*x*(3-2*x);
    }

    public void prepare(EngineRenderer.State s, boolean skip, boolean stop) {
        volume = s.ready ? s.volume : 0;
        if (skip || stop || !s.ready || !profile.equals(s.profile)) starting = false;
        if (stop && !stopping) {
            stopRpm = lastRpm;
            release = 0;
        }
        stopping = stop;
        if (stop) {
            boolean electric = electric(s.profile);
            release += EngineRenderer.BLOCK / (RATE * (electric ? .62 : .46));
            s.rpm = stopRpm * (1 - .94 * smooth(release));
            s.pedal = 0;
            s.load = .09 * (1 - smooth(release));
            s.charger = 0;
        } else if (starting) {
            double t = frame / (double) RATE;
            if (ev) {
                double rise = smooth(t/.87)*(1-smooth((t-.87)/1.52));
                s.rpm = 850 + 3820*rise + (s.rpm-850)*smooth((t-1.6)/.79);
                s.pedal = .56*smooth(t/.52)*(1-smooth((t-.54)/1.1));
                if (t >= 2.39) starting = false;
            } else {
                double u = t-catchAt;
                double attack = race ? .24 : diesel ? .39 : large ? .30 : .32;
                double peak = race ? 6850 : diesel ? 1210 : large ? 1820 : 1650;
                double decay = race ? .37 : diesel ? .44 : large ? .58 : .47;
                double crank = race ? 510 : diesel ? 174 : large ? 167 : 222;
                double lift = smooth(u/attack), settle = exp(-max(0,u-attack)/decay);
                double idle = race ? 3000 : diesel ? 750 : large ? 765 : 845;
                double blend = smooth((u-1.25)/.75);
                double target = crank + (idle-crank)*lift + (peak-idle)*lift*settle;
                target += lift*(diesel?64:race?135:32)*sin(27*u)*exp(-max(0,u)/.57);
                s.rpm += (target-s.rpm)*(1-blend);
                s.load = .12+(diesel?.53:.45)*smooth(u/.05)*settle*(1-blend);
                s.pedal = (race?.52:diesel?.23:.35)*smooth(u/.055)*settle*(1-blend);
                if (u >= 2) starting = false;
            }
            s.charger = 0;
        }
        lastRpm = s.rpm;
    }

    public void mix(short[] pcm, int frames) {
        if (!starting && !stopping && gain == 1 && starterMix == 0) return;
        for (int i=0; i<frames; i++,frame++) {
            double t = frame/(double)RATE;
            double u = t-catchAt;
            if (!starting) starterMix = max(0,starterMix-1.0/640);
            if (starting) gain = ev ? smooth(t/.52) : smooth(u/.052);
            else if (stopping) gain = min(gain,1-smooth(release)) ;
            else gain = min(1,gain+1.0/880);
            double pos = frame*rate;
            int idx = (int)pos;
            double hit = 0;
            if (starting && !ev && u >= -.007 && u < .6) {
                double age = u+.007;
                hit = .105*sin(2*PI*(diesel?67:race?144:84)*age)*exp(-age/.076);
            }
            for (int ch=0;ch<2;ch++) {
                double extra = hit * 32767;
                if (starterMix>0 && starter!=null && idx+1<starter.length/2) {
                    int n=idx*2+ch;
                    extra += starterMix*(starter[n]+(starter[n+2]-starter[n])*(pos-idx));
                }
                int at=i*2+ch;
                pcm[at]=(short)round(max(-32767,min(32767,pcm[at]*gain+extra*volume*.5)));
            }
        }
    }
}
