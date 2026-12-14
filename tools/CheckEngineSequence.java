import com.mg4.zorst.audio.engine.EngineRenderer;
import com.mg4.zorst.audio.engine.EngineSequence;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.Random;

public class CheckEngineSequence {
    static short[] sample(String id) throws IOException {
        if (EngineSequence.electric(id)) return null;
        String kind = EngineSequence.longStarter(id) ? "long" : "short";
        byte[] data = Files.readAllBytes(Paths.get("app/src/main/res/raw/starter_"+kind+".pcm"));
        short[] s = new short[data.length/2];
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
        return s;
    }

    public static void main(String[] args) throws Exception {
        for (String id:EngineRenderer.profileIds()) {
            EngineSequence seq = new EngineSequence(id, sample(id), true);
            int[] block = {0};
            EngineRenderer r = new EngineRenderer(s -> {
                s.rpm = id.equals("f1v10") ? 3000 : 820;
                s.profile = id;
                s.load = .12;
                s.pedal = 0;
                s.volume = 2;
                seq.prepare(s,false,block[0]>=690);
            },new Random(206));
            short[] buf = new short[512];
            int peak=0, idle=0, shutdown=0;
            try(DataOutputStream o=new DataOutputStream(new BufferedOutputStream(
                    new FileOutputStream("build/orbit-check/"+id+".pcm")))){
                for (int i=0;i<850;i++){
                    block[0]=i;
                    r.render(buf,256);
                    seq.mix(buf,256);
                    for(short v:buf){
                        int mag=Math.abs(v);
                        peak=Math.max(peak,mag);
                        if(i>560 && i<690) idle=Math.max(idle,mag);
                        if(i>705 && i<735) shutdown=Math.max(shutdown,mag);
                        if(i>810 && v!=0) throw new AssertionError("not silent "+id);
                        o.writeShort(Short.reverseBytes(v));
                    }
                }
            }
            System.out.println(id+" peak="+peak+" idle="+idle+" shutdown="+shutdown);
            if(idle<50||shutdown<10||peak>=32767)throw new AssertionError(id);
            EngineRenderer.State s = new EngineRenderer.State();
            s.profile=id;
            EngineSequence interrupted=new EngineSequence(id,sample(id),true);
            for(int i=0;i<180;i++){
                s.rpm=1700;
                interrupted.prepare(s,i==5,i>=30 && i<60);
                if((i>=5 && i<30 || i>=60) && s.rpm!=1700) throw new AssertionError("cancel");
                java.util.Arrays.fill(buf,(short)500);
                interrupted.mix(buf,256);
                if(i>=100 && buf[0]!=500) throw new AssertionError("not restored");
            }
        }
    }
}
