package com.mg4.zorst.audio.engine;





import java.util.Arrays;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/* JADX INFO: loaded from: classes.dex */
final class EngineSynth {
    private static final int BLOCK = 256;
    static final int CHARGER_NONE = 0;
    static final int CHARGER_SUPERCHARGER = 3;
    static final int CHARGER_TURBO = 1;
    static final int CHARGER_TURBO_FLUTTER = 2;
    private static final double FADE_SEC = 0.06d;
    private static final double INTAKE_WIDTH = 200.0d;
    private static final int MAX_CYL = 12;
    private static final double MUTE_SEC = 0.08d;
    static final float SR = 44100.0f;
    private static final int TABLE = 1024;
    double camAmount, idleAmount;
    private double extraLope;
    private EngineProfile active;
    private double boost;
    private boolean geared;
    private double rotor, previousPedal, shiftDecay;
    private static final double BLOCK_SECONDS = BLOCK / 44100.0;

    void gearedTurbo(boolean enabled, int transmission, double upshiftSeconds) {
        boolean active = enabled && (chargerMode == CHARGER_TURBO || chargerMode == CHARGER_TURBO_FLUTTER);
        if (active != geared) rotor = boost;
        geared = active;
        shiftDecay = 1;
        if (active && upshiftSeconds > 0) {
            // Retention is per shift, independent of shift aggression and block duration.
            double retain = transmission == 1 ? .95 : transmission == 2 ? .90 : transmission == 3 ? .65 : .80;
            shiftDecay = Math.pow(retain, BLOCK_SECONDS / upshiftSeconds);
        }
    }

    private double gearedBoost(double pedal, boolean firing, boolean released) {
        if (shiftDecay < 1 && pedal > .1 && firing) {
            rotor *= shiftDecay;
        } else {
            double speed = clamp((sim.rpm() - 1500) / 2800, 0, 1);
            double target = firing ? peak * Math.pow(pedal, 1.35) * Math.pow(speed, 1.15) : 0;
            double tau = target > rotor ? .49 : pedal > .1 ? .62 : .26;
            rotor += (target - rotor) * (1 - Math.exp(-BLOCK_SECONDS / tau));
        }
        if (released) rotor *= .5;
        return boost + (rotor - boost) * (BLOCK_SECONDS / .022);
    }

    /** Current manifold boost 0..1 (1.0 = full / 1 bar on the cluster). */
    double boost() {
        return boost;
    }
    private double bovEnv;
    private double crank;
    private volatile String device;
    private double drift;
    /** Rotary BRAP accent phase — slow at idle (long brap + gap), speeds up under throttle. */
    private double rotaryAccentPhase;
    volatile String error;
    private double flutterEnv;
    private double flutterPhase;
    private double flutterTime;
    private final TurboFlutterVoice turboFlutter = new TurboFlutterVoice();
    private volatile int generation;
    private double hardness;
    private double lastBlockLoad;
    private volatile double latencyMs;
    private double load;
    private volatile boolean muted;
    private volatile boolean reopen;
    private double rpm;
    private final RootsVoice[] blowers = {new RootsVoice(0), new RootsVoice(1), new RootsVoice(2)};
    private int blowerStyle;
    private double ratio = 2.36, peak = 1;

    void induction(int mode, int release, int style, double pulley, double peakBar) {
        if (mode != chargerMode) {
            rotor = boost = bovEnv = flutterTime = 0;
            chargerMode = mode;
        }
        turboFlutter.select(mode == CHARGER_TURBO_FLUTTER ? release : 0);
        blowerStyle = Math.max(0, Math.min(2, style));
        ratio = clamp(pulley, 1, 3.5);
        peak = clamp(peakBar, .1, 1);
    }
    private final SoundSource sim;
    private double starterPhase;
    private volatile boolean stopping;
    private double throttle;
    private double turboPhase;
    
    private int voicePos;
    private static final double[] SHAPE_SOFT = new double[1025];
    private static final double[] SHAPE_HARD = new double[1025];
    private final Random rnd;
    private long noiseState = -7046029254386353131L;
    private volatile boolean running = true;
    private volatile int bufferMs = 46;
    private volatile int audioUsage = 13;
    
    private double duck = 1.0d;
    volatile double voiceVolume = 0.8d;
    volatile double volume = 0.8d;
    private double fade = 1.0d;
    private double muteGain = 1.0d;
    volatile double interior = 0.35d;
    volatile EngineProfile profile = EngineProfile.DEFAULT;
    volatile RpmScale scale = RpmScale.NONE;
    volatile int chargerMode = 0;
    volatile double chargerVolume = 0.6d;
    private final Biquad whoosh = new Biquad();
    private final Biquad bovFilter = new Biquad();
    private final Biquad flutterFilter = new Biquad();
    private final double[] jitter = new double[MAX_CYL];
    private final double[] pulsePos = new double[MAX_CYL];
    private final double[] pulseAmp = new double[MAX_CYL];
    private final double[] burst = new double[MAX_CYL];
    private final double[] intakePos = new double[MAX_CYL];
    private final double[] cylGain = new double[MAX_CYL];
    private final Delay[] runner = new Delay[MAX_CYL];
    private final double[] runnerDelay = new double[MAX_CYL];
    private final double[] runnerLp = new double[MAX_CYL];
    private final Delay[] pipe = {new Delay(TABLE), new Delay(TABLE)};
    private final double[] pipeLp = new double[CHARGER_TURBO_FLUTTER];
    private final double[] collector = new double[CHARGER_TURBO_FLUTTER];
    private final double[] tailPrev = new double[CHARGER_TURBO_FLUTTER];
    private final double[] out = new double[CHARGER_TURBO_FLUTTER];
    private final Biquad[] dcBlock = {new Biquad(), new Biquad()};
    private final Biquad[] muffler = {new Biquad(), new Biquad()};
    private final Biquad[] chamber = {new Biquad(), new Biquad()};
    private final Biquad[] rasp = {new Biquad(), new Biquad()};
    private final Biquad intakeRes = new Biquad();
    private final Biquad intakeHiss = new Biquad();
    private final Biquad valvetrain = new Biquad();
    private final Biquad cabinLp1 = new Biquad();
    private final Biquad cabinLp2 = new Biquad();
    private final Biquad cabinBoom = new Biquad();
    private final Biquad[] outDc = {new Biquad(), new Biquad()};

    static {
        double dMax = 0.0d;
        double dMax2 = 0.0d;
        for (int i = 0; i <= TABLE; i++) {
            double d = ((double) i) / 1024.0d;
            double[] dArr = SHAPE_SOFT;
            dArr[i] = Math.pow(Math.sin(Math.sqrt(d) * 3.141592653589793d), 2.0d) * (1.0d - d);
            double[] dArr2 = SHAPE_HARD;
            double d2 = -d;
            dArr2[i] = (1.0d - Math.exp(45.0d * d2)) * Math.exp(d2 * 7.5d);
            dMax = Math.max(dMax, dArr[i]);
            dMax2 = Math.max(dMax2, dArr2[i]);
        }
        for (int i2 = 0; i2 <= TABLE; i2++) {
            double[] dArr3 = SHAPE_SOFT;
            dArr3[i2] = dArr3[i2] / dMax;
            double[] dArr4 = SHAPE_HARD;
            dArr4[i2] = dArr4[i2] / dMax2;
        }
    }

    void setAudioUsage(int i) {
        if (i != this.audioUsage) {
            this.audioUsage = i;
            this.reopen = true;
        }
    }

    void setMuted(boolean z) {
        this.muted = z;
    }

    EngineSynth(SoundSource soundSource) {
        this(soundSource, new Random());
    }

    EngineSynth(SoundSource soundSource, Random random) {
        this.rnd = random;
        this.sim = soundSource;
        for (int i = 0; i < MAX_CYL; i++) {
            this.pulsePos[i] = -1.0d;
            this.intakePos[i] = -1.0d;
            this.runner[i] = new Delay(512);
            this.cylGain[i] = ((this.rnd.nextDouble() - 0.5d) * 0.14d) + 1.0d;
        }
        for (int i2 = 0; i2 < CHARGER_TURBO_FLUTTER; i2++) {
            this.dcBlock[i2].highpass(22.0d, 0.7d, 44100.0d);
            this.outDc[i2].highpass(25.0d, 0.7d, 44100.0d);
        }
        this.bovFilter.bandpass(2600.0d, 0.7d, 44100.0d);
        this.flutterFilter.bandpass(750.0d, 0.8d, 44100.0d);
        this.valvetrain.bandpass(4800.0d, 1.8d, 44100.0d);
        this.intakeHiss.bandpass(2600.0d, 0.9d, 44100.0d);
        this.cabinLp1.lowpass(900.0d, 0.6d, 44100.0d);
        this.cabinLp2.lowpass(1400.0d, 0.7d, 44100.0d);
        this.cabinBoom.bandpass(52.0d, 1.6d, 44100.0d);
    }

    void stop() {
        this.stopping = true;
    }

    void setBufferMs(int i) {
        this.bufferMs = i;
        this.reopen = true;
    }

    double latencyMs() {
        return this.latencyMs;
    }

    private double noise() {
        long j = this.noiseState;
        long j2 = j ^ (j << 13);
        long j3 = j2 ^ (j2 >>> 7);
        long j4 = j3 ^ (j3 << 17);
        this.noiseState = j4;
        return (j4 >> 11) * 2.220446049250313E-16d;
    }

    private static double clamp(double d, double d2, double d3) {
        if (d < d2) {
            return d2;
        }
        return d > d3 ? d3 : d;
    }

    /* JADX WARN: Code duplicated, block: B:128:0x0459 A[PHI: r86
  0x0459: PHI (r86v4 double) = (r86v1 double), (r86v1 double), (r86v6 double) binds: [B:124:0x0450, B:126:0x0456, B:119:0x0445] A[DONT_GENERATE, DONT_INLINE]] */
    void render(byte[] bArr) {
        double d;
        double d2;
        double d3;
        int i;
        int i2;
        double d4;
        char c;
        int i3;
        double d5;
        double dSin;
        double dSin2;
        double d6;
        double d7;
        double d8;
        boolean z;
        boolean zFiring = this.sim.firing();
        EngineProfile engineProfile = this.profile;
        if (engineProfile != this.active) {
            switchProfile(engineProfile);
        }
        int iCylinders = engineProfile.cylinders();
        double map = this.scale.map(this.sim.rpm());
        double dLoad = this.sim.load();
        double dPedal = this.sim.pedal();
        boolean zOverrun = this.sim.overrun();
        burn(zOverrun || liftSeconds >= 0, dPedal);
        boolean z2 = (!zFiring || this.sim.limiter() || zOverrun) ? false : true;
        boolean z3 = ((zOverrun || liftSeconds >= 0) && lastLift < 2.5d && map > 2000.0d) || this.sim.limiter();
        boolean zCranking = this.sim.cranking();
        if (this.stopping) {
            double d9 = this.fade - 0.09674980926016967d;
            this.fade = d9;
            if (d9 <= 0.0d) {
                this.fade = 0.0d;
                this.running = false;
            }
        }
        double d10 = this.muted ? 0.0d : 1.0d;
        double d11 = this.muteGain;
        double dMin = d11 + ((d10 - d11) * Math.min(1.0d, 0.07256235694512725d));
        this.muteGain = dMin;
        if (dMin < 5.0E-4d) {
            this.muteGain = 0.0d;
        }
        double d12 = this.volume * this.fade * this.muteGain;
        double dClamp = clamp(this.interior, 0.0d, 1.0d);
        extraLope += (camAmount * 0.65 + idleAmount * 1.15 - extraLope) * 0.08;
        // Rotary keeps lope/wobble further up the rev range so character isn't idle-only.
        // Diesel keeps a bit of lope into the midrange for truck-ish thump.
        double lopeFade = engineProfile.rotary ? 3200.0d : engineProfile.diesel ? 2200.0d : 1400.0d;
        double dClamp2 = clamp(1.0d - ((this.rpm - 700.0d) / lopeFade), 0.0d, 1.0d) * (engineProfile.lope + extraLope);
        this.hardness += ((z2 ? clamp((this.load * 1.3d) * engineProfile.bark * (1 + camAmount * 0.12), 0.0d, 1.0d) : 0.0d) - this.hardness) * 0.05d;
        double dMin2 = (this.load * 160.0d) + 470.0d + (Math.min(this.rpm, 9000.0d) * 0.012d);
        for (int i4 = 0; i4 < iCylinders; i4++) {
            this.runnerDelay[i4] = ((engineProfile.runnerLen[i4] * 2.0d) / dMin2) * 44100.0d;
        }
        double d13 = ((engineProfile.pipeLen[0] * 2.0d) / dMin2) * 44100.0d;
        double d14 = ((engineProfile.pipeLen[1] * 2.0d) / dMin2) * 44100.0d;
        int i5 = this.chargerMode;
        boolean z4 = i5 == 1 || i5 == CHARGER_TURBO_FLUTTER;
        double d15 = this.load;
        double d16 = (d15 - this.lastBlockLoad) / 0.00580498855561018d;
        this.lastBlockLoad = d15;
        if (z4) {
            // A shift unloads the drivetrain, but only a pedal lift should vent the turbo.
            if (geared) d16 = (dPedal - previousPedal) / BLOCK_SECONDS;
            previousPedal = dPedal;
            double dClamp3 = !geared && z2 ? clamp(Math.pow(this.load, 1.6d) * Math.pow(clamp((this.sim.rpm() - 2000.0d) / 2500.0d, 0.0d, 1.0d), 1.5d), 0.0d, 1.0d) : 0.0d;
            dClamp3 *= peak;
            double d17 = this.boost;
            if (i5 == CHARGER_TURBO_FLUTTER) {
                if (this.turboFlutter.update(dPedal, d17, zFiring && !this.muted, BLOCK / 44100.0d)) {
                    this.boost = d17 * 0.5d;
                }
            } else if (d17 > 0.3d && d16 < -2.5d && this.bovEnv < 0.05d && this.flutterTime <= 0.0d) {
                if (i5 != 1) {
                    this.flutterTime = (0.6d * d17) + 0.25d;
                    this.flutterEnv = d17;
                    this.flutterPhase = 0.0d;
                } else {
                    this.bovEnv = d17;
                }
                this.boost = d17 * 0.5d;
            }
            double d18 = this.boost;
            // A momentary limiter cut is not a pedal lift; the rotor keeps spinning.
            double dMin3 = geared ? gearedBoost(dPedal, zFiring, d18 < d17)
                    : d18 + ((dClamp3 - d18) * Math.min(1.0d, BLOCK_SECONDS / (dClamp3 > d18 ? 0.7d : 0.35d)));
            this.boost = dMin3;
            this.whoosh.bandpass((dMin3 * 2600.0d) + 900.0d, 1.2d, 44100.0d);
        } else {
            // The bypass opens on lift. Rotor speed stays coupled to the crank.
            boost = i5 == CHARGER_SUPERCHARGER && zFiring && !muted
                    ? peak * clamp((dPedal - .07) / .93, 0, 1)
                    * clamp(Math.sqrt(Math.max(0, sim.rpm()) / 4200) * ratio / 2.36, 0, 1) : 0;
            this.turboFlutter.update(0.0d, 0.0d, false, BLOCK / 44100.0d);
        }
        double d19 = this.boost;
        double d20 = (((0.88d * d19) + 0.12d) * 3700.0d) + 1800.0d;
        double dPow = (z4 && zFiring) ? Math.pow(d19, 2.2d) * 0.18d : 0.0d;
        double blowerGain = zFiring ? 2.1 * Math.sqrt(peak / .8) : 0;
        double shaftRpm = sim.rpm();
        double d21 = this.chargerVolume;
        int i6 = i5;
        double dMin5 = ((this.load * 1700.0d) + 320.0d + (Math.min(this.rpm, 12000.0d) * 0.18d)) * engineProfile.brightness * (z4 ? 0.85d : 1.0d);
        for (int i7 = 0; i7 < CHARGER_TURBO_FLUTTER; i7++) {
            this.muffler[i7].lowpass(Math.min(dMin5, 12000.0d), 0.75d, 44100.0d);
            this.rasp[i7].bandpass(engineProfile.rasp[i7], 1.6d, 44100.0d);
        }
        this.intakeRes.bandpass((Math.min(this.rpm, 15000.0d) * 0.045d) + 170.0d, 3.0d, 44100.0d);
        double d22 = (-0.38d) - ((1.0d - this.load) * 0.1d);
        double d23 = ((this.hardness * 0.45d) + 0.12d) * engineProfile.bark * (z4 ? 0.7d : 1.0d);
        double dClamp5 = clamp(this.rpm / 6000.0d, FADE_SEC, 1.0d) * 0.05d;
        double d24 = engineProfile.crossMix;
        double d25 = (((double) iCylinders) * 3.141592653589793d) / 360.0d;
        int i8 = 0;
        while (i8 < BLOCK) {
            double d26 = this.rpm;
            this.rpm = d26 + ((map - d26) * 0.0025d);
            double d27 = this.load;
            this.load = d27 + ((dLoad - d27) * 0.002d);
            double d28 = this.throttle;
            this.throttle = d28 + ((dPedal - d28) * 0.002d);
            this.drift += ((noise() * 0.004d) - this.drift) * 4.0E-4d;
            if (engineProfile.rotary) {
                // Idle/crawl: slow BRAP. Throttle densifies rate but must not erase the gate
                // (old tip/0.28 path opened to continuous "smooth" rotary on first stab).
                double band = clamp(1.0d - ((this.rpm - 750.0d) / 5200.0d), 0.0d, 1.0d);
                double park = band * band;
                double tip = clamp(this.throttle / 0.72d, 0.0d, 1.0d);
                tip *= tip;
                double leave = Math.max(1.0d - park, tip * 0.85d);
                // Video idle ~4.7 Hz; denser under throttle, still pulsed.
                double brapHz = 4.40d + leave * 9.0d;
                this.rotaryAccentPhase += 2.0d * Math.PI * brapHz / 44100.0d;
                if (this.rotaryAccentPhase > 2.0d * Math.PI) {
                    this.rotaryAccentPhase -= 2.0d * Math.PI;
                }
            }
            double dSin3 = 0.035d * dClamp2 * Math.sin(this.crank * d25);
            double d29 = this.rpm;
            int i9 = i8;
            double d30 = ((6.0d * d29) / 44100.0d) * (dSin3 + 1.0d + (this.drift * dClamp2 * 4.0d));
            double d31 = this.crank;
            double d32 = d31 + d30;
            this.crank = d32;
            boolean z5 = d32 >= 720.0d;
            if (z5) {
                this.crank = d32 - 720.0d;
            }
            if (d29 <= 30.0d) {
                d = d21;
                d2 = d24;
                d3 = map;
                i = i6;
                i2 = i9;
                d4 = 0.0d;
                c = 1;
            } else {
                int i10 = 0;
                while (i10 < iCylinders) {
                    double d33 = engineProfile.fireAngle[i10] + this.jitter[i10];
                    if (d33 < 0.0d) {
                        d33 += 720.0d;
                    } else if (d33 >= 720.0d) {
                        d33 -= 720.0d;
                    }
                    d8 = d21;
                    z = z5 ? d33 >= d31 || d33 < this.crank : d33 >= d31 && d33 < this.crank;
                    if (z) {
                        fire(i10, iCylinders, z2, zCranking, z3, dClamp2);
                    }
                    i10++;
                    i9 = i9;
                    d24 = d24;
                    d21 = d8;
                    d31 = d31;
                    map = map;
                    i6 = i6;
                }
                d = d21;
                d2 = d24;
                d3 = map;
                i = i6;
                i2 = i9;
                d4 = 0.0d;
                c = 1;
            }
            double[] dArr = this.collector;
            dArr[c] = d4;
            dArr[0] = d4;
            int i11 = 0;
            double dSin4 = d4;
            while (i11 < iCylinders) {
                double d34 = this.pulsePos[i11];
                if (d34 >= d4) {
                    double d35 = d34 / engineProfile.pulseWidth;
                    if (d35 >= 1.0d) {
                        this.pulsePos[i11] = -1.0d;
                        d7 = 0.0d;
                    } else {
                        double d36 = d35 * 1024.0d;
                        int i12 = (int) d36;
                        double d37 = d36 - ((double) i12);
                        double[] dArr2 = SHAPE_SOFT;
                        double d38 = dArr2[i12];
                        int i13 = i12 + 1;
                        double d39 = d38 + ((dArr2[i13] - d38) * d37);
                        double[] dArr3 = SHAPE_HARD;
                        double d40 = dArr3[i12];
                        d7 = this.pulseAmp[i11] * (d39 + (((d40 + ((dArr3[i13] - d40) * d37)) - d39) * this.hardness));
                        if (engineProfile.rotary) {
                            // Fat boom body, slightly punchier attack than the soft "close" pass.
                            double opening = 1 - Math.exp(-26 * d35);
                            double body = Math.exp(-0.65 * d35);
                            double closing = Math.pow(1 - d35, 0.90);
                            d7 = this.pulseAmp[i11] * opening * (0.74 * body + 0.26 * closing);
                        } else if (engineProfile.diesel) {
                            // Hard front knock + shorter thump body (diesel clatter, not petrol bark).
                            double opening = 1 - Math.exp(-48 * d35);
                            double body = Math.exp(-1.55 * d35);
                            double closing = Math.pow(1 - d35, 1.35);
                            d7 = this.pulseAmp[i11] * opening * (0.62 * body + 0.38 * closing);
                        }
                        double[] dArr4 = this.pulsePos;
                        dArr4[i11] = dArr4[i11] + d30;
                    }
                } else {
                    d7 = 0.0d;
                }
                if (this.burst[i11] > 1.0E-4d) {
                    double dNoise = noise();
                    double[] dArr5 = this.burst;
                    double d41 = dArr5[i11];
                    d7 += dNoise * d41;
                    dArr5[i11] = d41 * 0.9965d;
                }
                double[] dArr6 = this.intakePos;
                double d42 = dArr6[i11];
                if (d42 >= 0.0d) {
                    double d43 = d42 / INTAKE_WIDTH;
                    if (d43 >= 1.0d) {
                        dArr6[i11] = -1.0d;
                    } else {
                        dSin4 -= Math.sin(d43 * 3.141592653589793d);
                        double[] dArr7 = this.intakePos;
                        dArr7[i11] = dArr7[i11] + d30;
                    }
                }
                double d44 = this.runner[i11].read(this.runnerDelay[i11]);
                double[] dArr8 = this.runnerLp;
                double d45 = dArr8[i11];
                double d46 = d45 + ((d44 - d45) * 0.38d);
                dArr8[i11] = d46;
                double d47 = d7 + ((-0.55d) * d46);
                this.runner[i11].write(d47);
                double[] dArr9 = this.collector;
                int i14 = engineProfile.bank[i11];
                dArr9[i14] = dArr9[i14] + d47;
                i11++;
                d4 = 0.0d;
            }
            int i15 = 0;
            while (i15 < CHARGER_TURBO_FLUTTER) {
                double d48 = this.pipe[i15].read(i15 == 0 ? d13 : d14);
                double[] dArr10 = this.pipeLp;
                double d49 = dArr10[i15];
                double d50 = d49 + ((d48 - d49) * 0.22d);
                dArr10[i15] = d50;
                double d51 = this.collector[i15] + (d50 * d22);
                this.pipe[i15].write(d51);
                this.out[i15] = this.dcBlock[i15].process(d51);
                i15++;
            }
            double[] dArr11 = this.out;
            double d52 = dArr11[0];
            double d53 = 1.0d - d2;
            double d54 = dArr11[c];
            double d55 = (d52 * d53) + (d54 * d2);
            double d56 = (d54 * d53) + (d52 * d2);
            int i16 = 0;
            // Rotary: fat boom chamber at idle (BRAP body); rasp/metallic ducked (was cling/clang).
            // Diesel: heavy low chamber + more metallic rasp for knock/clatter.
            double chamberMix = 1.3d;
            double raspMix = d23;
            if (engineProfile.rotary) {
                double rpmN = clamp((this.rpm - 750.0d) / 5500.0d, 0.0d, 1.0d);
                double park = (1.0d - rpmN);
                park *= park;
                chamberMix = 1.75d - 0.40d * rpmN;
                raspMix *= 1.0d - 0.90d * park;
            } else if (engineProfile.diesel) {
                double rpmN = clamp((this.rpm - 700.0d) / 3800.0d, 0.0d, 1.0d);
                chamberMix = 1.95d - 0.35d * rpmN;
                raspMix *= 1.55d + 0.35d * this.load;
            }
            while (i16 < CHARGER_TURBO_FLUTTER) {
                double d57 = i16 == 0 ? d55 : d56;
                double dProcess = this.muffler[i16].process(d57) + (this.chamber[i16].process(d57) * chamberMix) + (this.rasp[i16].process(d57) * raspMix);
                double[] dArr12 = this.tailPrev;
                double d58 = dProcess + ((dProcess - dArr12[i16]) * 0.6d);
                dArr12[i16] = dProcess;
                this.out[i16] = d58;
                i16++;
            }
            double d59 = this.throttle * ((this.rpm / 6500.0d) + 0.25d);
            double dProcess2 = (this.intakeRes.process(dSin4) * d59 * 0.9d) + (this.intakeHiss.process(noise()) * d59 * 0.12d);
            double dProcess3 = this.valvetrain.process(noise() * ((Math.abs(Math.sin(this.crank * 0.03490658503988659d)) * 0.5d) + 0.5d)) * dClamp5;
            double release = 0;
            int i17 = i;
            if (i17 == CHARGER_SUPERCHARGER) {
                i3 = i2;
                dSin = blowers[blowerStyle].next(shaftRpm, dPedal, ratio) * blowerGain;
                d5 = dProcess3;
            } else {
                i3 = i2;
                if (!z4) {
                    d5 = dProcess3;
                    dSin = 0.0d;
                } else {
                    double d61 = this.turboPhase + ((d20 * 6.283185307179586d) / 44100.0d);
                    this.turboPhase = d61;
                    if (d61 > 6.283185307179586d) {
                        this.turboPhase = d61 - 6.283185307179586d;
                    }
                    d5 = dProcess3;
                    dSin = ((Math.sin(this.turboPhase) + (Math.sin(this.turboPhase * 2.0d) * 0.2d)) * dPow) + (this.whoosh.process(noise()) * 0.15d * Math.pow(this.boost, 1.5d) * (this.load + 0.3d));
                    if (this.bovEnv > 1.0E-4d) {
                        double dProcess4 = this.bovFilter.process(noise());
                        double d62 = this.bovEnv;
                        release += dProcess4 * d62 * 1.4d;
                        this.bovEnv = d62 * 0.9999d;
                    }
                    if (i5 == CHARGER_TURBO_FLUTTER) {
                        release += this.turboFlutter.next();
                    } else {
                        double d63 = this.flutterTime;
                        if (d63 > 0.0d) {
                            double d64 = d63 - 2.2675736545352265E-5d;
                            this.flutterTime = d64;
                            double d65 = this.flutterPhase + ((((d64 * 12.0d) + 13.0d) * 6.283185307179586d) / 44100.0d);
                            this.flutterPhase = d65;
                            double dProcess5 = this.flutterFilter.process(noise()) * Math.pow(Math.max(0.0d, Math.sin(d65)), 4.0d);
                            double d66 = this.flutterEnv;
                            release += dProcess5 * d66 * 9.0d;
                            this.flutterEnv = d66 * 0.99996d;
                        }
                    }
                }
            }
            // 100% matches the previous release at its default 70% turbo level.
            double d67 = dSin * d + release * .70 * bovGain;
            if (zCranking) {
                double dSin5 = this.starterPhase + ((((this.rpm * 5.2d) + (Math.sin(((this.crank / 720.0d) * 2.0d) * 3.141592653589793d) * 40.0d)) * 6.283185307179586d) / 44100.0d);
                this.starterPhase = dSin5;
                if (dSin5 > 6.283185307179586d) {
                    this.starterPhase = dSin5 - 6.283185307179586d;
                }
                dSin2 = (Math.sin(this.starterPhase) + (Math.sin(this.starterPhase * 2.0d) * 0.4d)) * FADE_SEC;
            } else {
                dSin2 = 0.0d;
            }
            double[] dArr13 = this.out;
            double d68 = dProcess2 * 0.4d;
            double d69 = 0.8d * d67;
            double d70 = (((dArr13[c] * 0.75d) + (dArr13[0] * 0.35d)) * engineProfile.gain) + d68 + d5 + d69;
            double[] dArr14 = this.out;
            double d71 = dSin2;
            double d72 = (((dArr14[0] * 0.75d) + (dArr14[c] * 0.35d)) * engineProfile.gain) + d68 + d5 + d69;
            double[] dArr15 = this.out;
            double d73 = (dArr15[0] + dArr15[c]) * 0.5d * engineProfile.gain;
            double dProcess6 = (this.cabinLp2.process(this.cabinLp1.process((dProcess2 * 0.9d) + d73 + (d5 * 0.5d))) * 1.3d) + (this.cabinBoom.process(d73) * 1.6d) + (d67 * 0.45d);
            d6 = 0.0d;
            double d76 = 1.0d;
            double d77 = 0.65d * d12 * d76;
            double d78 = 1.0d - dClamp;
            double[] dArr16 = this.out;
            double d79 = dArr16[c];
            double d80 = dArr16[0];
            double d81 = d71 * d12;
            double d82 = (((d70 * d78) + ((dProcess6 + ((d79 - d80) * MUTE_SEC)) * dClamp)) * d77) + d81;
            double d83 = (((d78 * d72) + ((dProcess6 + ((d80 - d79) * MUTE_SEC)) * dClamp)) * d77) + d81;
            int iClamp = (int) (clamp(Math.tanh(this.outDc[0].process(d82)) + d6, -1.0d, 1.0d) * 32000.0d);
            int iClamp2 = (int) (clamp(Math.tanh(this.outDc[c].process(d83)) + d6, -1.0d, 1.0d) * 32000.0d);
            int i19 = i3 * 4;
            bArr[i19] = (byte) iClamp;
            bArr[i19 + 1] = (byte) (iClamp >> 8);
            bArr[i19 + CHARGER_TURBO_FLUTTER] = (byte) iClamp2;
            bArr[i19 + CHARGER_SUPERCHARGER] = (byte) (iClamp2 >> 8);
            i8 = i3 + 1;
            i6 = i17;
            d24 = d2;
            d21 = d;
            map = d3;
        }
    }

    private void switchProfile(EngineProfile engineProfile) {
        heat = captured = 0;
        lastLift = -1;
        this.active = engineProfile;
        for (int i = 0; i < MAX_CYL; i++) {
            this.pulsePos[i] = -1.0d;
            this.intakePos[i] = -1.0d;
            this.jitter[i] = 0.0d;
            this.burst[i] = 0.0d;
        }
        for (int i2 = 0; i2 < CHARGER_TURBO_FLUTTER; i2++) {
            this.chamber[i2].bandpass(engineProfile.chamber[i2], 2.2d, 44100.0d);
        }
    }

    double liftSeconds = -1, bovGain = 2;
    int overrunStyle;
    private final java.util.Random pops = new java.util.Random(3579);
    private double nextPop, lastLift, heat, captured, hit;
    private int group;

    // Capture load once on lift, then cluster releases on actual firing events.
    private void burn(boolean coast,double pedal) {
        if(!coast){
            heat+=(pedal-heat)*.029;
            lastLift=-1;
            return;
        }
        if(lastLift<0){
            captured=Math.sqrt(heat)*clamp((sim.rpm()-1450)/3000,.08,1);
            nextPop=.051+.058*pops.nextDouble();
            group=0;hit=0;
        }
        lastLift = liftSeconds >= 0 ? liftSeconds : sim.overrunTime();
    }
    private void fire(int i, int i2, boolean z, boolean z2, boolean z3, double d) {
        double dMax;
        double d2;
        this.jitter[i] = this.rnd.nextGaussian() * ((2.2d * d) + 0.4d);
        double d3 = (d * 0.22d) + 0.05d;
        if (z) {
            dMax = ((this.load * 0.68d) + 0.32d) * this.cylGain[i] * Math.max(0.3d, (this.rnd.nextGaussian() * d3) + 1.0d);
            double d4 = this.load;
            d2 = (0.5d * d4 * d4) + MUTE_SEC;
        } else if (sim.limiter() && !sim.overrun() && this.rnd.nextDouble() < .014) {
            dMax = 1.4;
            d2 = 1.6;
        } else {
            dMax = z2 ? 0.13d : 0.12d;
            d2 = 0.02d;
        }
        if (overrunStyle > 0 && z3 && lastLift >= 0 && captured > .11 && !sim.limiter()) {
            double tail=overrunStyle==1?.94:overrunStyle==2?1.64:2.38;
            double energy=captured*Math.exp(-lastLift/tail);
            if(lastLift>=nextPop && lastLift<tail*(.48+.52*captured)){
                if(group==0){
                    group=1+pops.nextInt(overrunStyle+1);
                    hit=(.67+.54*pops.nextDouble())*(overrunStyle==1?.56:overrunStyle==2?.99:1.34);
                }
                hit*=.9;
                group--;
                nextPop=lastLift+(group>0?.036+.051*pops.nextDouble():
                      (.13+.226*pops.nextDouble())*(1.38-.18*overrunStyle)*(1.32-.45*energy));
                dMax += .05 + energy*hit;
                d2 += .01 + energy*hit*(overrunStyle==1?.18:overrunStyle==2?.58:1.06);
            } else {
                dMax += energy*(.025+.055*pops.nextDouble());
            }
        }
        this.pulsePos[i] = 0.0d;
        if (this.active.diesel && z) {
            // Extra metallic knock burst on combustion events.
            d2 = Math.max(d2, 0.55d + 0.75d * this.load);
            dMax *= 1.08d + 0.12d * this.load;
        }
        if (this.active.rotary) {
            double band = clamp(1.0d - ((this.rpm - 750.0d) / 5200.0d), 0.0d, 1.0d);
            double park = band * band;
            double tip = clamp(this.throttle / 0.72d, 0.0d, 1.0d);
            tip *= tip;
            // Keep gated BRAP through crawl/light accel. Tip softens gaps; high RPM opens.
            // Floor stops the one-brap-then-smooth cut when moving off.
            double closed = park * (0.42d + 0.58d * (1.0d - tip));
            double local = this.rotaryAccentPhase / (2.0d * Math.PI);
            if (local < 0.0d) local = 0.0d;
            double duty = 0.52d;
            double env = 0.0d;
            if (local < duty) {
                double t = local / duty;
                // Front-load the hit, then fat body — more aggressive than a plain half-sine.
                env = Math.sin(t * Math.PI);
                env = env * (0.55d + 0.45d * Math.exp(-3.2d * t));
            }
            double accent = (1.0d - closed) + closed * (0.015d + 1.55d * env);
            dMax *= accent;
            // Keep burst mostly killed (cling/clang), tiny bite on the peak only.
            d2 *= 1.0d - (0.88d * closed);
            if (closed > 0.4d) {
                d2 = Math.max(d2, 0.10d * env);
            }
        }
        this.pulseAmp[i] = dMax;
        this.burst[i] = d2;
        if (z || z2) {
            this.intakePos[(i + (i2 / CHARGER_TURBO_FLUTTER)) % i2] = 0.0d;
        }
    }

    private static final class Delay {
        private final double[] buf;
        private final int mask;
        private int w;

        Delay(int i) {
            this.buf = new double[i];
            this.mask = i - 1;
        }

        double read(double d) {
            double d2 = ((double) this.w) - d;
            int iFloor = (int) Math.floor(d2);
            double d3 = d2 - ((double) iFloor);
            double[] dArr = this.buf;
            int i = this.mask;
            double d4 = dArr[iFloor & i];
            return d4 + ((dArr[(iFloor + 1) & i] - d4) * d3);
        }

        void write(double d) {
            double[] dArr = this.buf;
            int i = this.w;
            dArr[i] = d;
            this.w = this.mask & (i + 1);
        }
    }
}
