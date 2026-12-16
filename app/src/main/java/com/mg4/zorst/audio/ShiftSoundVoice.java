package com.mg4.zorst.audio;

/** Clutch/exhaust transient; observes shifts, never chooses gears. */
public final class ShiftSoundVoice {
    public static final int ECO = 0, NORMAL = 1, SPORTS = 2;
    private static final double RATE = 44100;
    private long lastEvent;
    private int age, length, style, events;
    private int noise = 0x31574b29;
    private double load, frequency, phase, air, body, gain, wet, cut;
    private boolean enabled;
    private int type, activeType;
    private double aggression = .5, activeAttack, mesh, meshTarget, hz, hzTarget, shaft;
    private boolean down;
    private double dull;
    private final double[] lp = new double[2];
    private int channel;
    private static final double[] pull = readHit("pull.pcm");
    private static final double[] box = readHit("box.pcm");
    private static final double[] mass = readHit("mass.pcm");
    private static final int[] TEETH = {41,34,28,24,21,18};
    private double road, targetRoad, roadPhase, caseGain, coast, driveTarget, tone, targetSmooth;
    private int teeth;
    private double meshAngle, pressureSmooth, freqSmooth, resonance;
    private double bump(double x) { return 1/(1+x*x); }
    // Load the three short mono contacts once, never in the render loop.
    private static double[] readHit(String name) {
        try (java.io.InputStream in = ShiftSoundVoice.class.getResourceAsStream("/race/" + name)) {
            if (in == null) throw new java.io.IOException("Missing " + name);
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
            java.nio.ByteBuffer pcm = java.nio.ByteBuffer.wrap(bytes.toByteArray())
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN);
            double[] samples = new double[pcm.remaining()/2];
            double peak = 1;
            for (int i = 0; i < samples.length; i++) {
                samples[i] = pcm.getShort();
                peak = Math.max(peak, Math.abs(samples[i]));
            }
            for (int i = 0; i < samples.length; i++) samples[i] /= peak;
            return samples;
        } catch (java.io.IOException e) {
            android.util.Log.e("MG4Zorst", "Race contact unavailable: " + name, e);
            return new double[0];
        }
    }

    private static double play(double[] samples, double time) {
        double position = time * RATE;
        if (position < 0 || position >= samples.length - 1) return 0;
        int n = (int) position;
        return samples[n] + (samples[n+1] - samples[n]) * (position-n);
    }

    private static double smooth(double x) {
        x = Math.max(0, Math.min(1, x));
        return x*x*(3-2*x);
    }

    public void configure(int type, double aggression, double whine, double rpm, double pedal,
                          double speedKmh, double regen, int gear) {
        this.type = type;
        this.aggression = aggression;
        if (type != 2) {
            hzTarget = Math.max(90, Math.min(2300, rpm * 19 / 60));
            meshTarget = whine * (.018 + .047 * pedal);
            return;
        }
        // Race: tooth contact rate follows the output shaft, even during converter slip.
        teeth = TEETH[Math.max(1, Math.min(TEETH.length, gear))-1];
        targetRoad = speedKmh / (3.6*2.13628) * 3.15;
        driveTarget=pedal;
        coast=Math.min(1,regen*4.5);
        meshTarget=whine*.24;
        double f=targetRoad*teeth;
        caseGain=.70+.33*bump((f-960)/250)+.25*bump((f-1370)/220);
    }

    public void update(long event, int direction, int mode, double pedal, double rpm,
                       boolean ready, double volume) {
        enabled = ready;
        gain = Math.max(0, Math.min(1.5, volume / 2));
        if (!ready) { length = age = 0; body = 0; }
        if (event == lastEvent) return;
        lastEvent = event;
        if (!enabled || direction == 0) return;
        style = Math.max(ECO, Math.min(SPORTS, mode));
        load = Math.max(0, Math.min(1, pedal));
        length = (int) (RATE * (style == ECO ? .30 : style == NORMAL ? .24 : .18));
        activeType = type;
        activeAttack = aggression;
        down = direction < 0;
        if (type != 0) length = (int)(RATE * (type == 1 ? .115 : type == 2 ? .105 : .51)
                * (1.25 - .5 * aggression));
        if(type==2)length=(int)(RATE*.244);
        age = 0;
        phase = 0;
        air = 0;
        frequency = Math.max(65, Math.min(150, rpm / 35)) * (direction < 0 ? 1.12 : 1);
        events++;
    }

    private void raceMesh() {
        targetSmooth += (targetRoad - targetSmooth) * .0009;
        road += (targetSmooth - road) * .0009;
        if (mesh <= .00001) return;
        double inc=2*Math.PI*road/RATE;
        roadPhase+=inc;
        freqSmooth+=(teeth-freqSmooth)*.0019;
        meshAngle+=inc*freqSmooth;
        pressureSmooth+=(.027+.96*driveTarget+.105*coast*(1-driveTarget)-pressureSmooth)*.00052;
        resonance+=(caseGain-resonance)*.00067;
        double angle=meshAngle+.045*Math.sin(roadPhase);
        double loaded=.87*Math.sin(angle)+.105*Math.sin(2*angle+.35)+.025*Math.sin(3*angle);
        tone=mesh*gain*(pressureSmooth*resonance*loaded + .062*Math.sin(roadPhase*19));
    }

    public void nextFrame() {
        body += ((enabled ? 1 : 0) - body) * .004;
        wet = cut = dull = 0;
        mesh += ((enabled ? meshTarget : 0) - mesh) * .0015;
        tone = 0;
        if (type == 2) raceMesh();
        else if (mesh > .00001) {
            hz += (hzTarget - hz) * .006;
            shaft += 2 * Math.PI * hz / RATE;
            if (shaft > Math.PI * 2) shaft -= Math.PI * 2;
            wet = mesh * gain * (.77 * Math.sin(shaft) + .23 * Math.sin(2 * shaft));
        }
        if (length == 0 || age >= length) return;
        double t = age++ / (double) length;
        double edge = Math.sin(Math.PI * t);
        double envelope = edge * edge * body;
        phase += 2 * Math.PI * frequency * (1 - .22 * t) / RATE;
        noise = noise * 1664525 + 1013904223;
        double white = noise / 2147483648.0;
        air += (white - air) * (style == SPORTS ? .16 : .07);
        double thump = Math.sin(phase) + .22 * Math.sin(phase * 2.17);
        double burble = style == SPORTS ? .4 + .6 * Math.pow(Math.sin(t * Math.PI * 3), 2) : 1;
        double strength = (style == ECO ? .035 : style == NORMAL ? .065 : .12) * (.4 + .6 * load);
        double attack = .35 + 1.3 * activeAttack;
        if (activeType == 1) {
            double pulse = down ? 1 : .65 + .35 * Math.cos(6 * Math.PI * t);
            wet += (thump + air * .7) * pulse * envelope * (.045 + .08 * load) * attack * gain;
            cut = envelope * (down ? .1 : .35) * attack;
        } else if (activeType == 2) {
            double sec = age / RATE;
            double torque = (.42+.58*load)*(down?.68:1);
            double mute = Math.min(1,sec/.014)*Math.min(1,Math.max(0,(.100-sec)/.042));
            mute = mute*mute*(3-2*mute);
            tone *= 1-.95*mute;
            double u=sec*(down?1.22:1.0)* (1+.023*Math.sin(events*2.8));
            double loadCut=smooth(u/.018)*(1-smooth((u-.072)/.031));
            cut=loadCut*(down?.22:.62)*torque;
            dull=smooth(u/.020)*(1-smooth((u-.067)/.013))*(down?.16:.45);
            double v=1+.038*Math.cos(events*1.9);
            // Selector, loaded engagement and brief rebound as torque returns.
            double slack=play(pull,(u-.017)*1.14*v);
            double seat=play(mass,(u- .070)*.72*v);
            double rattle=play(box,(u-.014)*.91*v);
            double rebound=play(box,(u-.098)*1.24*v);
            double x0=Math.max(0,u-.077);
            double settle=smooth(x0/.012)*Math.exp(-x0/.066)*(1-smooth((u-.184)/.046));
            double twist=Math.sin(2*Math.PI*20*x0);
            cut+=.36*settle*twist*torque;
            double clack=.29*slack+.38*seat+.24*rattle-.115*rebound;
            wet=clack*(.49+.60*activeAttack)*body*gain*(.6+.4*load)*(down?.73:1)*(1-smooth((u-.207)/.023));
        } else if (activeType == 3) {
            wet += thump * envelope * .015 * attack * gain;
            cut = envelope * .028 * attack;
        } else {
            wet += (thump * .65 + air * .5) * burble * envelope * strength * gain * attack;
            cut = envelope * (style == ECO ? .025 : style == NORMAL ? .055 : .10) * attack;
        }
    }

    public short mix(short dry) {
        if (type == 2 || (activeType == 2 && age < length)) {
            channel ^= 1;
            lp[channel] += .105*(dry-lp[channel]);
            double s = (dry+dull*(lp[channel]-dry))*(1-cut)+32767*(wet+tone);
            if (Math.abs(s)>30000) s=Math.copySign(30000+2767*Math.tanh((Math.abs(s)-30000)/2767),s);
            return (short)Math.round(s);
        }
        if (tone == 0 && wet == 0 && cut == 0) return dry;
        // Leave the dry path bit-identical between shifts. A bounded convex mix reserves
        // transient headroom even when the engine already reaches full PCM scale.
        double base = dry * (1 - cut);
        double room = Math.max(0, 32767 - Math.abs(base));
        // Mix whine independently so cylinder peaks do not modulate its amplitude.
        double sum=base+wet*room+32767*tone;
        return (short)Math.round(sum);
    }

    public int eventCount() { return events; }
}
