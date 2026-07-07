import java.io.*;
import java.util.Random;

/** Offline high-quality V6 exhaust renderer - quality over CPU.
 *  Renders seamless steady-state loops per (rpm, load) for the in-app
 *  granular player. Waveguide runners -> collector -> muffler -> tailpipe. */
public class V6Render {
    static final int FS = 48000;
    static final Random SEED = new Random(0x563636);
    static final float[] CYL_GAIN = new float[6];
    static final float[] CYL_TIME = new float[6];
    static {
        for (int i = 0; i < 6; i++) {
            CYL_GAIN[i] = 1f + (SEED.nextFloat()*2f-1f)*0.055f;
            CYL_TIME[i] = (SEED.nextFloat()*2f-1f)*0.0022f;
        }
    }

    static class LP { float s, k; LP(float hz){ k=(float)(1-Math.exp(-2*Math.PI*hz/FS)); } float f(float x){ s+=(x-s)*k; return s; } }
    static class Res {
        float z1,z2,a1,a2,g;
        Res(float hz,float q){ float bw=hz/q, r=(float)(1-Math.PI*bw/FS); r=Math.max(0.5f,Math.min(0.9995f,r));
            a1=(float)(2*r*Math.cos(2*Math.PI*hz/FS)); a2=-r*r; g=1-r; }
        float f(float x){ float y=g*x+a1*z1+a2*z2; z2=z1; z1=y; return y; }
    }
    static class Pipe {
        float[] buf; int idx; float fb; LP damp;
        Pipe(float ms, float fb, float dampHz){ buf=new float[Math.max(8,(int)(FS*ms/1000f))]; this.fb=fb; damp=new LP(dampHz); }
        float f(float in){
            float out = buf[idx];
            buf[idx] = in + damp.f(out) * fb;
            idx = (idx+1) % buf.length;
            return out;
        }
    }

    public static void main(String[] args) throws Exception {
        int[] rpms = {850, 1100, 1400, 1800, 2300, 2900, 3600, 4400, 5300, 6300, 7300};
        new File("bank").mkdirs();
        StringBuilder idx = new StringBuilder();
        for (int rpm : rpms) {
            for (int load = 0; load < 2; load++) {
                float[] loop = render(rpm, load == 1);
                String name = String.format("v6_%04d_%s.raw", rpm, load==1?"p":"c");
                write("bank/" + name, loop);
                idx.append(name).append(' ').append(loop.length).append('\n');
                System.out.println(name + "  " + loop.length + " samples");
            }
        }
        try (FileWriter w = new FileWriter("bank/index.txt")) { w.write(idx.toString()); }
    }

    static float[] render(int rpm, boolean power) {
        Random rnd = new Random(rpm * 31L + (power?7:3));
        float cyclesPerSec = rpm / 120f;
        int nCycles = Math.max(6, Math.round(0.72f * cyclesPerSec));
        int loopLen = Math.round(nCycles / cyclesPerSec * FS);
        int warm = (int)(FS * 1.5f), fade = (int)(FS * 0.06f);
        int total = warm + loopLen + fade;

        Pipe bankA = new Pipe(2.08f, -0.44f, 5200f);
        Pipe bankB = new Pipe(2.41f, -0.44f, 5200f);
        Pipe collector = new Pipe(1.35f, 0.26f, 4200f);
        Res m1 = new Res(96f, 4.2f), m2 = new Res(212f, 3.2f), m3 = new Res(430f, 2.4f);
        Res nzBp = new Res(1750f, 1.1f);
        Res boxRes = new Res(64f, 2.8f);
        LP muffLp = new LP(5200f);
        LP nzLp = new LP(2600f);
        float loadAmp = power ? 1.0f : 0.26f;
        float turb = power ? 0.85f : 0.35f;

        float tauR = 0.00042f, tauD = 0.0031f / (float)Math.pow(rpm/2000f, 0.22);
        int evLen = (int)(FS * (tauD * 6f + 0.004f));
        float[] out = new float[total];
        float cycle = 0f;
        int[] evAge = new int[24]; float[] evGain = new float[24]; boolean[] evOn = new boolean[24]; int[] evBank = new int[24];
        float prevRad = 0f;
        float dcX = 0f, dcY = 0f;
        for (int n = 0; n < total; n++) {
            float prev = cycle;
            cycle += cyclesPerSec / FS;
            if (cycle >= 1f) cycle -= 1f;
            for (int c = 0; c < 6; c++) {
                float off = c / 6f + CYL_TIME[c];
                off -= Math.floor(off);
                boolean crossed = prev < cycle ? (off >= prev && off < cycle) : (off >= prev || off < cycle);
                if (crossed) {
                    for (int s = 0; s < evOn.length; s++) if (!evOn[s]) {
                        evOn[s]=true; evAge[s]=0; evGain[s]=CYL_GAIN[c]*loadAmp*(0.97f+rnd.nextFloat()*0.06f);
                        evBank[s]=c%2; break;
                    }
                }
            }
            float exA = 0f, exB = 0f;
            for (int s = 0; s < evOn.length; s++) {
                if (!evOn[s]) continue;
                float t = evAge[s] / (float)FS;
                float pulse = (float)(Math.exp(-t/tauD) - Math.exp(-t/tauR)) * evGain[s];
                float nz = nzBp.f((rnd.nextFloat()*2f-1f)) * (float)Math.exp(-t/0.0024f) * turb * evGain[s] * 0.9f;
                float v = pulse * 1.35f + nz;
                if (evBank[s]==0) exA += v; else exB += v;
                if (++evAge[s] >= evLen) evOn[s]=false;
            }
            float chuff = rpm < 1300 ? nzLp.f((rnd.nextFloat()*2f-1f)) * 0.012f : 0f;
            float a = bankA.f(exA), b = bankB.f(exB);
            float coll = collector.f(a + b) + (a + b) * 0.5f;
            float muff = m1.f(coll)*1.25f + m2.f(coll)*0.85f + m3.f(coll)*0.55f + muffLp.f(coll)*0.30f;
            float body = boxRes.f(coll) * 1.5f;
            float rad = (muff - prevRad) * 0.85f; prevRad = muff;
            // tailpipe radiates the pressure derivative; direct term small.
            float pre = muff * 0.22f + rad * 1.15f + body * 0.85f + chuff;
            // DC blocker ~19 Hz
            dcY = pre - dcX + 0.9975f * dcY; dcX = pre;
            out[n] = (float)Math.tanh(dcY * 1.35f);
        }
        float[] loop = new float[loopLen];
        System.arraycopy(out, warm, loop, 0, loopLen);
        for (int i = 0; i < fade; i++) {
            float w = i / (float)fade;
            loop[i] = loop[i] * w + out[warm + loopLen + i] * (1f - w);
        }
        double sum = 0; for (float v : loop) sum += v*v;
        float rms = (float)Math.sqrt(sum/loop.length);
        // power loops hot, coast loops baked ~6 dB quieter (real load dynamic)
        float target = (float)Math.pow(10, (power ? -16 : -22)/20.0);
        float g = rms > 1e-6f ? target/rms : 1f;
        for (int i = 0; i < loop.length; i++) loop[i] = Math.max(-0.98f, Math.min(0.98f, loop[i]*g));
        return loop;
    }

    static void write(String path, float[] x) throws IOException {
        BufferedOutputStream o = new BufferedOutputStream(new FileOutputStream(path));
        for (float v : x) { short s = (short)(v*32767f); o.write(s & 0xff); o.write((s>>8)&0xff); }
        o.close();
    }
}
