package com.mg4.zorst.audio.engine;

/** Locked turbo-flutter v10: mid-ridge + ST attack. Used when chargerMode is flutter. */
final class TurboFlutterVoice {
    private static final double RATE = 44100.0, TAU = Math.PI * 2;
    private final Biquad resonance = new Biquad(), air = new Biquad(), dc = new Biquad();
    private final Biquad consonant = new Biquad();
    private long random = 0x1f83d9abfb41bd6bL;
    private double previousPedal, heldPedal, liftPedal, triggerPedal, capturePressure;
    private double age = 10, duration, strength, targetStrength, phase, pulsePhase;
    private double frequency, modulation, pulseVariation = 1, output, gate, targetGate, bridge;
    private boolean initialized, armed = true;
    private int events, pulses, frame;

    TurboFlutterVoice() {
        air.bandpass(2000, .8, RATE);
        dc.highpass(100, .707, RATE);
        resonance.bandpass(850, 4.6, RATE);
        consonant.bandpass(3200, 1.1, RATE);
    }

    boolean update(double pedal, double boost, boolean enabled, double dt) {
        pedal = clamp(pedal, 0, 1);
        boost = clamp(boost, 0, 1);
        if (!Double.isFinite(dt) || dt <= 0) throw new IllegalArgumentException("Positive finite dt required");
        targetGate = enabled ? 1 : 0;
        if (!initialized || !enabled) {
            previousPedal = heldPedal = pedal;
            initialized = true;
            if (!enabled) {
                armed = true;
                targetStrength = 0;
                if (gate < 1e-5) duration = 0;
            }
            return false;
        }
        double rate = (pedal - previousPedal) / dt;
        previousPedal = pedal;
        heldPedal = Math.max(pedal, heldPedal - dt * .35);
        if (!armed && age > .20 && (pedal > triggerPedal + .12 || age > duration + .25)) {
            armed = true;
            heldPedal = pedal;
        }
        if (!armed && age > .25 && pedal < triggerPedal - .12) armed = true;
        boolean triggered = false;
        double drop = heldPedal - pedal;
        if (armed && drop > .025 && rate < -.45 && boost > .07) {
            liftPedal = heldPedal;
            triggerPedal = pedal;
            capturePressure = boost;
            bridge = output;
            age = 0;
            duration = targetStrength = 0;
            pulsePhase = 0;
            armed = false;
            events++;
            pulses++;
            triggered = true;
        }
        if (age < .22) {
            double release = clamp(liftPedal - pedal, 0, 1);
            targetStrength = Math.max(targetStrength, Math.pow(capturePressure, .70) * Math.pow(release, .70));
            duration = Math.max(duration, (style == 1 ? .16 : .18) + (style == 3 ? 1.68 : style == 2 ? 1.29 : 1.10) * Math.sqrt(capturePressure * release));
        }
        if (age >= duration) targetStrength = 0;
        if (pedal > triggerPedal + .15 && age > .12) targetStrength *= .7;
        return triggered;
    }

    private int style = 1;
    private final Biquad surgeDc=new Biquad(), surgeAir=new Biquad(), surgeBand=new Biquad();

    void select(int next) {
        if (style == next) return;
        style = next;
        initialized = false;
        armed = true;
        age = 10;
        duration = strength = targetStrength = bridge = output = 0;
    }

    private final Biquad lower=new Biquad(), upper=new Biquad(), jet=new Biquad(),
            whistle=new Biquad(), intake=new Biquad(), top=new Biquad();
    private final Biquad reed=new Biquad();
    private double lip, throat, lipGain, throatGain, turbulence;
    private static double bump(double t,double center,double width){
        double d=(t-center)/width;
        return Math.exp(-d*d);
    }
    private double opening, pitch, vent, decay, ring, hiss, surge;
    {
        surgeDc.highpass(250,.93,RATE);
        lower.bandpass(428,7,RATE);
        upper.bandpass(661,6,RATE);
        surgeAir.bandpass(1310,5,RATE);
        surgeBand.bandpass(2850,14,RATE);
        intake.bandpass(2050,1.15,RATE);
        jet.bandpass(4700,1.7,RATE);
        top.lowpass(8500,.72,RATE);
    }
    private double nextRelease() {
        gate+=(targetGate-gate)*.004;
        strength+=(targetStrength-strength)*.006;
        bridge*=.991;
        if(age>=duration){
            age+=1/RATE;
            return output=surgeDc.process(0)*gate;
        }
        double n=noise();
        modulation+=.008*(n-modulation);
        double x=age*(style==3 ? 1.86 : 1.47)/duration;
        double t=style==3 ? Math.max(0,x-.39) : x;
        if((frame++ & 15)==0){
            if (style == 3) {
                double scale=.94+.06*capturePressure;
                pitch=(702-55*bump(x,.038,.012)+61*bump(x,.058,.014)
                        -111*clamp((x-.069)/.013,0,1)-30*bump(x,.146,.014)
                        -147*clamp((x-.202)/.052,0,1)+88*bump(x,.29,.024)+228*modulation)*scale;
                reed.bandpass(pitch,13,RATE);
                throat=(1300-55*bump(x,.13,.035)+83*bump(x,.18,.028)-49*bump(x,.25,.044)+310*modulation)*scale;
                lipGain=.13+.53*bump(x,.021,.023)+.44*bump(x,.065,.015)
                        +.36*bump(x,.132,.018)+.63*bump(x,.178,.025)+.19*bump(x,.291,.023);
                throatGain=.056+.45*bump(x,.052,.015)+.154*bump(x,.13,.025)+.19*bump(x,.262,.039)+.13*bump(x,.365,.019);
                opening=clamp((.393-x)/.094,0,1);
            }
            double k=clamp((t-.20)/1.10,0,1);
            double progress=k*k*(3-2*k);
            frequency=(2640-1360*progress)*(1+.031*modulation)*(.94+.06*capturePressure);
            whistle.bandpass(frequency,52,RATE);
            resonance.bandpass(365+72*progress,9,RATE);
            double end=clamp((1.47-t)/.30,0,1);
            decay= Math.exp(-t*.77)*end*end*(3-2*end);
            vent=clamp(1.23-1.12*t,0,1);
            ring=clamp((t-.17)*5,0,1)*clamp((1.4-t)*2.3,0,1);
            hiss=clamp(1.23-t*.65,.35,1);
            surge=clamp((t-.21)*10,0,1);
        }
        if(t>0) pulsePhase+=(8.1-3.9*Math.min(1,t/.93))*pulseVariation/RATE;
        if(pulsePhase>=1){pulsePhase-=1;pulseVariation=1+.06*noise();}
        double valve=.5+.5*Math.cos(TAU*(pulsePhase-.18));
        double low=1.65*lower.process(n)+1.3*upper.process(noise())+1.22*resonance.process(noise());
        double mid=.83*surgeAir.process(n)+.25*intake.process(noise());
        double rush=.24*jet.process(n)+.86*surgeBand.process(noise());
        double tone=whistle.process(noise());
        double pressure=low*(1.95+surge*(1.55*valve-1.33)) + mid*(.60+.14*valve)
                + rush*(.31+.68*vent+.48*ring)*(1.02-.22*valve)*hiss*(.6+.16*surge)
                + tone*(.1+ring*1.48);
        if(style==3 && opening>0){
            phase+=TAU*pitch/RATE+.073*noise();
            lip+=TAU*throat/RATE+.094*noise();
            turbulence+=.042*(noise()-turbulence);
            double jetNote=lipGain*(Math.sin(phase)*(1+.77*turbulence)+2.1*reed.process(n))
                    +throatGain*Math.sin(lip)*(1+1.6*turbulence);
            double airMix=.29+.48*clamp((x-.183)/.055,0,1);
            double breath=.18+.30*bump(x,.105,.031)+.17*bump(x,.028,.028);
            pressure+=opening*(jetNote+(airMix-1)*pressure+.31*mid+breath*rush);
        }
        output=(surgeDc.process(top.process(Math.tanh(pressure*1.9)))*.78*strength*decay+bridge)*gate;
        age+=1/RATE;
        return output;
    }
    double next() {
        if (style >= 2) return nextRelease();
        gate += (targetGate - gate) * .004;
        strength += (targetStrength - strength) * .003;
        double noise = noise();
        modulation += (noise - modulation) * .018;
        double remaining = clamp((duration - age) / .16, 0, 1);
        bridge *= .995;
        if (remaining <= 0) {
            output = dc.process(0) * gate;
            age += 1 / RATE;
            return output;
        }

        double cadence = 9.7 + 3.9 * (1 - Math.exp(-age / .70));
        pulsePhase += cadence * pulseVariation / RATE;
        if (pulsePhase >= 1) {
            pulsePhase -= 1;
            pulseVariation = 1 + noise() * .025;
            pulses++;
        }
        double cycle = clamp(pulsePhase / .70, 0, 1);
        double attack = clamp(pulsePhase / .055, 0, 1);
        attack = attack * attack * (3 - 2 * attack);
        double window = attack * Math.pow(Math.sin(Math.PI * cycle), 1.25);
        double envelope = (1 - Math.exp(-age / .007)) * Math.exp(-age / (.40 + .70 * capturePressure));
        envelope *= remaining * remaining * (3 - 2 * remaining);
        frequency = (320 + (560 + 260 * capturePressure) * Math.exp(-age / .85))
                * (1 + .055 * Math.sin(TAU * pulsePhase) + .035 * modulation);
        phase += TAU * frequency / RATE;
        if (phase >= TAU) phase -= TAU;
        if ((frame++ & 31) == 0) resonance.bandpass(frequency, 4.6, RATE);
        double resonantAir = resonance.process(noise);
        double breath = air.process(noise);
        double voiced = Math.sin(phase) + .12 * Math.sin(2 * phase + .35);
        double body = .45 * voiced + 2.4 * resonantAir + .17 * breath;
        double sample = body * window;
        double sEnv = Math.exp(-pulsePhase / .016);
        double tEnv = Math.exp(-pulsePhase / .005);
        double rush = consonant.process(noise);
        sample += (0.95 * sEnv * (0.65 * Math.abs(rush) + 0.35 * Math.abs(breath))
                + 0.55 * tEnv * rush) * (0.55 + 0.45 * window);
        output = (dc.process(sample * .85 * strength * envelope) + bridge) * gate;
        age += 1 / RATE;
        return output;
    }

    double lastSample() { return output; }

    private double noise() {
        random ^= random << 13; random ^= random >>> 7; random ^= random << 17;
        return (random >> 11) * 0x1.0p-52;
    }

    private static double clamp(double x, double low, double high) {
        return Double.isFinite(x) ? Math.max(low, Math.min(high, x)) : low;
    }
}
