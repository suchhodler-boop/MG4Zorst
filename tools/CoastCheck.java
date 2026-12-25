import com.mg4.zorst.audio.ZorstSynthEngine;
import com.mg4.zorst.audio.engine.EnginePowertrain;
import com.mg4.zorst.audio.engine.EngineRenderer;
import com.mg4.zorst.telemetry.SignalState;
import static com.mg4.zorst.telemetry.EngineConfig.*;
import java.lang.reflect.Field;

/** Offline pedal sweep using the release renderer. Run with -ea and app resources. */
public class CoastCheck {
    private static Field field(Object obj, String name) throws Exception {
        Field f = obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    public static void main(String[] args) throws Exception {
        setFollowDriveMode(false);
        setGlobalOverrun(2);
        for (int style = 0; style < 3; style++) {
            for (int box = 0; box < 4; box++) drive(ENGINE_V8, style, box, 6, 0);
        }
        for (int id = 0; id < ENGINE_COUNT; id++) drive(id, 1, 1, 4 + id % 3, 1 + id % 3);
        setGlobalOverrun(0);
        drive(ENGINE_V8, 1, 1, 6, 0);
        drive(ENGINE_V8, 1, 1, 0, 0);
    }

    private static void drive(int id, int style, int box, int gears, int release) throws Exception {
        setEngineLayout(id);
        setGears(gears);
        setGlobalTransmission(box);
        setShiftStyle(style);
        if (supportsTurbo(id)) {
            InductionSettings tune = inductionSettings(id);
            tune.inductionMode = TURBO;
            tune.blowoffStyle = release;
            setInductionSettings(tune);
        }
        var cfg = snapshot();
        assert cfg.turbo == supportsTurbo(id);
        assert cfg.gearMode == gears && cfg.shiftStyle == style && cfg.transmission == box;
        var synth = new ZorstSynthEngine(44100);
        var train = (EnginePowertrain)field(synth, "powertrain").get(synth);
        var renderer = (EngineRenderer)field(synth, "renderer").get(synth);
        Object voice = field(renderer,"synth").get(renderer);
        Object flutter = field(voice,"turboFlutter").get(voice);
        Field events = field(flutter,"events"), bov = field(voice,"bovEnv");
        int liftGear = 0, peak = 0, vents = 0;
        double last = 0, boost = 0;
        short[] block = new short[512];
        for (int n = 0; n < 44100 * 15; n += 256) {
            double t = n / 44100. - 9;
            double v = t < 0 ? Math.max(0, 120 + 14.4*t) : 120 - 12*t;
            double pedal = t < 0 ? Math.min(.9, Math.max(0, (t+8.46)*2.2)) : 0;
            SignalState.setSignal((float)pedal,t < 0 ? 0 : .55f,(float)v,true,4,3,0);
            if (t >= 0 && liftGear == 0) {
                liftGear = train.gear();
                boost = renderer.boost();
                assert vents == 0 && events.getInt(flutter) == 0 : "vent under acceleration";
            }
            synth.render(block,256);
            double env = bov.getDouble(voice);
            if (env > last) vents++;
            last = env;
            for (short sample : block) peak = Math.max(peak, Math.abs((int)sample));
            if (t >= 0 && cfg.overrunStyle > 0 && gears > 0 && (style != 0 || t < 1.15))
                assert train.gear() <= liftGear : "coast upshift " + engineName(id);
        }
        int releases = vents + events.getInt(flutter);
        System.out.printf("%s map%d box%d gears%d %.2f bar g%d->%d vents%d peak%d%n",
                engineName(id),style,box,gears,boost,liftGear,train.gear(),releases,peak);
        assert peak > 0;
        if (cfg.turbo && gears > 0) assert boost > .3 && releases == 1;
        if (!cfg.turbo) assert boost == 0 && releases == 0;
        if (gears == 6 && id == ENGINE_V8) {
            if (cfg.overrunStyle > 0 && box == 1) {
                double expected = new double[]{.60, .86, .84}[style];
                assert Math.abs(boost - expected) < .025 : "DSG boost diverged from preview";
            }
            if (style == 0 || cfg.overrunStyle == 0) assert train.gear() > liftGear;
            else assert train.gear() == liftGear - (style == 2 ? 1 : 0);
        }
        if (gears == 0) assert train.directDrive();
    }
}
