package com.mg4.zorst.audio.engine;

import static java.lang.Math.*;

/** Rotor and port pressure at the renderer's sample rate. No spool or release sample. */
final class RootsVoice {
    private static final double R=44100;
    private final int type,lobes;
    private double ratio;
    private int seed = 450;
    private double noise(){
        seed ^= seed << 13; seed ^= seed >>> 17; seed ^= seed << 5;
        return seed / 2147483648.0;
    }
    final Biquad air=new Biquad(),mesh=new Biquad();
    final Biquad port=new Biquad(),caseRing=new Biquad(),rotor=new Biquad(),inlet=new Biquad();
    double knock,swirl,fluct,previous;
    double shaft,load,rpm=780,warp,grain;
    int frame;
    RootsVoice(int k){
        type=k;lobes=k==1?3:4;
        ratio=k==0?2.36:k==1?2.13:2.22;
        port.bandpass(k==1?748:1050,k==1?2.25:1.12,R);
        caseRing.bandpass(k==1?1380:1780,k==1?3.1:1.65,R);
        inlet.lowpass(k==1?2800:2200,.72,R);
        air.bandpass(k==1?890:1570,1.2,R);
    }
    double next(double speed, double pedal, double targetRatio){
        ratio += (targetRatio-ratio)*.001;
        rpm+=(speed-rpm)*.0025;
        load+=(pedal-load)*(pedal>load?.00058:.00086);
        // Keep the shaft harmonics at take-off; open up the noisy port and
        // gear-mesh components progressively with rotor speed and load.
        double opening=min(1,max(0,(rpm-1050)/3200))*min(1,load/.55);
        double texture=.09+.86*opening*opening*(3-2*opening);
        double r=rpm/6500, n=noise()*texture;
        warp+=.004*(n-warp);
        grain+=.12*(n-grain);
        shaft+=2*PI*ratio*rpm/(60*R)*(1+.044*warp);
        if(shaft>2*PI)shaft-=2*PI;
        double f=ratio*lobes*rpm/60;
        if((frame++&31)==0)mesh.bandpass(f*2,8,R);
        double p=shaft*lobes+.085*sin(shaft)+.33*warp+.07*grain;
        double w=mesh.process(n),h=air.process(n);
        double pressure=.12+.86*pow(load,.86);
        double amp=(.17+.83*sqrt(r))*pressure*(1-max(0,load-.20)*(type==2?.20:.44));
        if(type==0){
            double belt=sin(2*p+.24*sin(p)+.55*grain);
            return amp*.28*(.56*sin(p)+.82*belt+.14*sin(3*p)+.11*sin(5*shaft)
                    +1.45*w+.37*h)*(1+.10*sin(shaft));
        }
        boolean classic=type==1;
        if((frame&31)==1)rotor.bandpass(f,classic?12:8,R);
        double z=noise()*texture;
        swirl+=.013*(z-swirl);
        fluct+=.002*(n-fluct);
        double angle=p+.82*swirl+.55*fluct;
        double gap=1-cos(angle);
        double outlet=exp(-gap*(classic?4.8:2.2));
        double bleed=exp(-(1+cos(angle))*(classic?3.6:2));
        double flow=(outlet+(classic?.55:.86)*bleed)*(1+.12*sin(shaft)+.65*swirl+.18*z);
        double event=flow-previous;
        previous=flow;
        knock+=.04*(flow-knock);
        double caseSound=caseRing.process(event*2.7+z*(.09+.42*flow));
        double breath=port.process(n*(.55+flow)+.23*(flow-knock));
        double resonance=rotor.process(z)*sqrt(850/max(180,f));
        double valve=classic?1.26+.31*(1-load):1.12+.25*(1-load);
        double natural=classic?
             .88*(flow-knock)+(.30+.78*texture)*caseSound+.68*breath+2.05*resonance+1.4*w+.14*h:
             .32*(flow-knock)+(.14+.30*texture)*caseSound+.85*breath+1.45*resonance+2.05*w+.35*h;
        return amp*valve*(classic?.55:.365)*inlet.process(natural)*(1+.75*fluct);
    }
}
