package com.mg4.zorst.audio.engine;

/* JADX INFO: loaded from: classes.dex */
final class LiveEngine implements SoundSource {
    static final double CUT_OFF = 6250.0d;
    static final double CUT_ON = 6450.0d;
    static final double FINAL_DRIVE = 3.15d;
    private static final double FREE_FALL_BASE = 1500.0d;
    private static final double FREE_FALL_PER_RPM = 0.45d;
    static final double IDLE = 750.0d;
    private static final double LIMITER_FALL = 4000.0d;
    static final double MIN_SHIFT_INTERVAL = 1.3d;
    static final double[] RATIOS = {4.17d, 2.34d, 1.52d, 1.14d, 0.87d, 0.69d};
    static final double RPM_MAX = 7000.0d;
    private static final double[] FOUR = {3.35, 1.94, 1.28, .85};
    private static final double[] FIVE = {3.88, 2.22, 1.48, 1.07, .78};
    private double[] ratios = RATIOS;

    void setGearCount(int count) {
        double[] next = count == 4 ? FOUR : count == 5 ? FIVE : RATIOS;
        if (next == ratios) return;
        resetCoast();
        ratios = next;
        gear = Math.min(gear, ratios.length);
        shifting = false;
    }

    static final int SHIFT_LIMITER = 2;
    static final int SHIFT_LOW = 3;
    static final int SHIFT_NORMAL = 0;
    static final int SHIFT_SPORT = 1;
    static final double SHIFT_TIME = 0.35d;
    static final double STALL = 2400.0d;
    static final double WHEEL_RADIUS = 0.34d;
    volatile boolean active;
    private boolean dipArmed;
    private double evLastMs;
    private double evLastT;
    volatile boolean evMode;
    private double extAccel;
    private int extGear;
    private double extLoad;
    private double extRpm;
    private double extSpeed;
    private double extThrottle;
    private double idleDip;
    volatile boolean limiter;
    private double limiterHold;
    volatile double load;
    volatile boolean lockup;
    volatile boolean neutral;
    volatile boolean overrun;
    volatile double overrunTime;
    volatile double pedal;
    volatile boolean regen;
    volatile double rpm;
    private double shiftPedal;
    private double shiftTimer;
    int transmission;
    double aggression = .5, match;
    private double duration = SHIFT_TIME, entryRpm;
    boolean coastEnabled;
    private boolean liftArmed, coastShifted;
    private double coastTime = -1, liftSpeed;

    double upshiftDuration() { return shifting && !down ? duration : 0; }

    void resetCoast() {
        coastTime = -1;
        liftArmed = false;
    }
    private boolean down;
    volatile boolean shifting;
    volatile double speed;
    volatile int gear = 1;
    volatile double powerKw = Double.NaN;
    volatile int shiftMode = 0;
    private double extPower = Double.NaN;
    private double sinceShift = 10.0d;
    private double testTime = -1.0d;
    private final Predictor speedPred = new Predictor(0.03d, 60.0d);
    private final Predictor rpmPred = new Predictor(0.03d, 8000.0d);

    LiveEngine() {
    }

    synchronized void feedEv(double d, double d2) { feedEv(d, d2, System.nanoTime()); }

    synchronized void feedEv(double d, double d2, long now) {
        long jNanoTime = now;
        double d3 = d / 3.6d;
        double d4 = this.evLastT;
        if (d4 != 0.0d) {
            double d5 = (jNanoTime - d4) / 1.0E9d;
            if (d5 > 0.001d) {
                this.extAccel = (d3 - this.evLastMs) / d5;
            }
        }
        this.evLastMs = d3;
        this.evLastT = jNanoTime;
        this.speedPred.sample(d, jNanoTime);
        this.extSpeed = d3;
        this.extThrottle = d2 >= 0.0d ? clamp(d2, 0.0d, 1.0d) : -1.0d;
        this.extLoad = -1.0d;
        this.extPower = Double.NaN;
        this.powerKw = Double.NaN;
        this.active = true;
    }

    synchronized void disconnect() {
        resetCoast();
        this.active = false;
        this.limiter = false;
        this.regen = false;
        this.shifting = false;
        this.overrun = false;
        this.powerKw = Double.NaN;
        this.speedPred.reset();
        this.rpmPred.reset();
    }

    synchronized void setEvMode(boolean z) {
        if (this.evMode == z) {
            return;
        }
        this.evMode = z;
        this.gear = 1;
        this.shifting = false;
    }

    synchronized void soundTest() {
        if (!this.active) {
            this.testTime = 0.0d;
        }
    }

    private static double clamp(double d, double d2, double d3) {
        if (d < d2) {
            return d2;
        }
        return d > d3 ? d3 : d;
    }

    synchronized void step(double d) { step(d, System.nanoTime()); }

    synchronized void step(double d, long now) {
        if (!this.active) {
            stepTest(d);
            return;
        }
        long jNanoTime = now;
        this.speed = Math.max(0.0d, this.speedPred.update(jNanoTime, d) / 3.6d);
        if (this.evMode) {
            stepVirtualGearbox(d);
        } else {
            stepCombustion(d, jNanoTime);
        }
    }

    private void stepCombustion(double d, long j) {
        double d2;
        double dMax = this.extLoad;
        if (dMax < 0.0d) {
            dMax = Math.max(0.0d, this.extThrottle);
        }
        this.rpm = Math.max(0.0d, this.rpmPred.update(j, d));
        boolean z = false;
        this.limiter = false;
        double d3 = d / 0.05d;
        this.load += (dMax - this.load) * Math.min(1.0d, d3);
        this.pedal += (Math.max(0.0d, this.extThrottle) - this.pedal) * Math.min(1.0d, d3);
        this.lockup = false;
        if (this.extGear != this.gear) {
            if (this.extGear > 0 && this.gear > 0) {
                this.shifting = true;
                this.shiftTimer = SHIFT_TIME;
            }
            this.gear = this.extGear;
        }
        if (this.shifting) {
            double d4 = this.shiftTimer - d;
            this.shiftTimer = d4;
            d2 = 0.0d;
            if (d4 <= 0.0d) {
                this.shifting = false;
            }
        } else {
            d2 = 0.0d;
        }
        if (dMax < 0.05d && this.extRpm > 1300.0d && this.extSpeed > 3.0d) {
            z = true;
        }
        if (z) {
            this.overrunTime = this.overrun ? this.overrunTime + d : d2;
        }
        this.overrun = z;
    }

    private void stepVirtualGearbox(double d) {
        double dClamp;
        boolean z;
        double dMax;
        double dMax2;
        double d2;
        this.sinceShift += d;
        if (this.shifting) {
            double d3 = this.shiftTimer - d;
            this.shiftTimer = d3;
            if (d3 <= 0.0d) {
                this.shifting = false;
            }
        }
        double d4 = this.extThrottle;
        if (d4 >= 0.0d) {
            dClamp = d4;
        } else {
            double d5 = this.extLoad;
            if (d5 >= 0.0d) {
                dClamp = d5;
            } else {
                double d6 = this.extAccel;
                dClamp = d6 > 0.1d ? clamp((d6 / 3.0d) + 0.15d, 0.0d, 1.0d) : (this.speed * 0.003d) + 0.08d;
            }
        }
        this.pedal += (clamp(dClamp, 0.0d, 1.0d) - this.pedal) * Math.min(1.0d, d / 0.05d);
        this.shiftPedal += (this.pedal - this.shiftPedal) * Math.min(1.0d, d / 0.6d);
        if (Double.isNaN(this.extPower)) {
            z = this.pedal < 0.03d && this.extAccel < -0.3d && this.speed > 3.0d;
        } else {
            z = this.extPower < -3.0d && this.speed > 3.0d;
        }
        this.regen = z;
        double d7 = (this.speed / 2.1362830044410597d) * 60.0d;
        double d8 = ratios[this.gear - 1] * d7 * FINAL_DRIVE;
        this.lockup = this.gear >= SHIFT_LIMITER && !this.shifting && d8 > 1150.0d;
        if (this.regen) {
            dMax = 0.0d;
        } else {
            double d9 = this.extLoad;
            if (d9 < 0.0d) {
                d9 = 0.0d;
            }
            dMax = Math.max(d9, Math.max(this.pedal, 0.12d));
        }
        if (this.shifting) {
            double remaining = shiftTimer / duration;
            dMax *= transmission == 0 ? .8 * (1 - aggression)
                    : transmission == 3 ? .76 : .35 * (1 - aggression);
            if (down) dMax += match * .7 * Math.sin(Math.PI * remaining);
        }
        this.load += (dMax - this.load) * Math.min(1.0d, d / 0.04d);
        boolean z2 = this.regen && this.lockup && this.rpm > 1300.0d;
        if (z2) {
            this.overrunTime = this.overrun ? this.overrunTime + d : 0.0d;
        }
        this.overrun = z2;
        if (this.lockup) {
            d2 = 0.025d;
            dMax2 = d8;
        } else if (!this.neutral) {
            dMax2 = Math.max((this.pedal * 1650.0d) + IDLE, d8 + 60.0d + (this.pedal * 180.0d));
            d2 = this.shifting ? 0.1d : 0.12d;
            if (shifting) {
                double progress = 1 - shiftTimer / duration;
                if (transmission == 3) {
                    // Converter slip under torque followed by a long, progressive lockup.
                    double lock = clamp((progress - .10) / .88, 0, 1);
                    lock *= lock * (3 - 2 * lock);
                    double flare = down ? 0 : pedal * 340 * Math.sin(Math.min(1, progress / .52) * Math.PI);
                    dMax2 = entryRpm * (1 - lock) + dMax2 * lock + flare;
                    d2 = .064;
                } else if (transmission != 0) {
                    d2 = duration * .28;
                }
                if (down) dMax2 += 690 * match * Math.sin(Math.PI * progress);
            }
        } else {
            dMax2 = ((this.pedal / 0.42d) * 5700.0d) + IDLE;
            d2 = ((1.0d - this.pedal) * 0.2d) + 0.05d;
        }
        follow(dMax2, d2, d, (this.lockup || this.shifting) ? false : true);
        if (!holdOnLift(d, d7, d8)) shiftLogic(d7, d8);
    }

    // A closed pedal is not a request for a taller gear during engine braking.
    private boolean holdOnLift(double dt, double wheelRpm, double coupledRpm) {
        if (!coastEnabled || neutral || shiftMode == SHIFT_LIMITER || speed < 3 || coupledRpm < 1350) {
            resetCoast();
            return false;
        }
        if (extThrottle > .035) {
            coastTime = -1;
            if (extThrottle > .12) liftArmed = true;
            return false;
        }
        if (liftArmed && extThrottle >= 0 && extThrottle <= .015) {
            liftArmed = false;
            coastTime = 0;
            liftSpeed = speed;
            coastShifted = false;
        }
        if (coastTime < 0 || extThrottle < 0 || coupledRpm >= CUT_ON) {
            resetCoast();
            return false;
        }
        coastTime += dt;
        if (coastTime > (shiftMode == SHIFT_LOW ? 1.2 : 6.0)) {
            resetCoast();
            return false;
        }
        if (shiftMode == SHIFT_SPORT && !coastShifted && !shifting && gear > 1
                && sinceShift > MIN_SHIFT_INTERVAL && coastTime >= 1.0
                && speed <= liftSpeed * .63 && extAccel < 0) {
            double landing = ratios[gear - 2] * wheelRpm * FINAL_DRIVE;
            if (landing < CUT_OFF - 750) {
                beginShift(gear - 1);
                coastShifted = true;
            }
        }
        return true;
    }

    private void follow(double d, double d2, double d3, boolean z) {
        if (z && this.rpm < 900.0d && this.rpm > d && d <= 800.0d && this.dipArmed) {
            this.idleDip = 100.0d;
            this.dipArmed = false;
        }
        if (this.rpm > 1350.0d) {
            this.dipArmed = true;
        }
        double d4 = this.idleDip;
        double dMin = d4 - (Math.min(1.0d, d3 / SHIFT_TIME) * d4);
        this.idleDip = dMin;
        double d5 = d - dMin;
        if (this.limiter) {
            this.rpm -= LIMITER_FALL * d3;
            if (this.rpm <= CUT_OFF) {
                this.limiter = false;
            }
        } else if (!z || d5 >= this.rpm) {
            this.rpm += (Math.min(d5, 6550.0d) - this.rpm) * Math.min(1.0d, d3 / ((d < CUT_ON || this.rpm <= 6150.0d) ? d2 : Math.min(d2, 0.02d)));
            if (this.rpm >= CUT_ON) {
                this.limiter = true;
            }
        } else {
            this.rpm = Math.max(d5, this.rpm - (((this.rpm * FREE_FALL_PER_RPM) + FREE_FALL_BASE) * d3));
        }
        this.limiterHold = d >= CUT_ON ? this.limiterHold + d3 : 0.0d;
    }

    private void shiftLogic(double d, double d2) {
        double d3;
        double d4;
        double d5;
        if (this.speed < 1.0d && this.gear != 1) {
            this.gear = 1;
            return;
        }
        if (this.shifting || this.sinceShift < (transmission == 1 ? .52 : transmission == 2 ? .42 : MIN_SHIFT_INTERVAL)) {
            return;
        }
        double d6 = this.shiftPedal;
        switch (this.shiftMode) {
            case 1:
                double d7 = d6 > 0.85d ? 6350.0d : (4100.0d * d6) + 2300.0d;
                d3 = (d6 * 2700.0d) + 1600.0d;
                d4 = d7;
                break;
            case SHIFT_LIMITER /* 2 */:
                if (d6 > 0.85d) {
                    d5 = this.limiterHold >= 0.4d ? 0.0d : Double.MAX_VALUE;
                } else {
                    d5 = (4100.0d * d6) + 2300.0d;
                }
                d3 = (d6 * 2700.0d) + 1600.0d;
                d4 = d5;
                break;
            case SHIFT_LOW /* 3 */:
                d4 = d6 > 0.92d ? 5000.0d : (2500.0d * d6) + 1300.0d;
                d3 = (d6 * 1400.0d) + 900.0d;
                break;
            default:
                d4 = d6 > 0.92d ? 6150.0d : (4300.0d * d6) + 1700.0d;
                d3 = (d6 * 2300.0d) + 1150.0d;
                break;
        }
        if (this.gear < ratios.length && d2 > d4) {
            if (ratios[this.gear] * d * FINAL_DRIVE > d3 + 250.0d) {
                beginShift(this.gear + 1);
            }
        } else if (this.gear > 1) {
            double d8 = ratios[this.gear - 2] * d * FINAL_DRIVE;
            if (d2 < d3 && d8 < d4 - 350.0d) {
                beginShift(this.gear - 1);
            }
        }
    }

    private void beginShift(int i) {
        down = i < gear;
        entryRpm = rpm;
        duration = (transmission == 1 ? .115 : transmission == 2 ? .105 :
                transmission == 3 ? .51 : SHIFT_TIME) * (1.25 - .5 * aggression);
        this.gear = i;
        this.shifting = true;
        this.shiftTimer = duration;
        this.sinceShift = 0.0d;
    }

    private void stepTest(double d) {
        double d2;
        double d3;
        double d4 = this.testTime;
        if (d4 < 0.0d) {
            d2 = 0.0d;
            d3 = 0.0d;
        } else {
            double d5 = d4 + d;
            this.testTime = d5;
            boolean z = d5 > 1.5d && d5 < 2.9d;
            double d6 = z ? RPM_MAX : IDLE;
            double d7 = z ? 0.95d : 0.15d;
            if (d5 > 5.5d) {
                this.testTime = -1.0d;
            }
            d2 = d6;
            d3 = d7;
        }
        follow(d2, 0.25d, d, true);
        if (this.rpm < 0.0d) {
            this.rpm = 0.0d;
        }
        this.load += (d3 - this.load) * Math.min(1.0d, d / 0.05d);
        this.pedal = d3;
        this.overrun = false;
        this.speed = 0.0d;
    }

    double speedKmh() {
        return this.speed * 3.6d;
    }

    @Override // engine.SoundSource
    public boolean firing() {
        return this.rpm > 250.0d;
    }

    @Override // engine.SoundSource
    public boolean cranking() {
        return false;
    }

    @Override // engine.SoundSource
    public double rpm() {
        return this.rpm;
    }

    @Override // engine.SoundSource
    public double load() {
        return this.load;
    }

    @Override // engine.SoundSource
    public double pedal() {
        return this.pedal;
    }

    @Override // engine.SoundSource
    public boolean limiter() {
        return this.limiter;
    }

    @Override // engine.SoundSource
    public boolean overrun() {
        return this.overrun;
    }

    @Override // engine.SoundSource
    public double overrunTime() {
        return this.overrunTime;
    }
}
