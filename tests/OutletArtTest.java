import com.veloster.vehicle.ArtCache;
import com.veloster.vehicle.BtUpdate;
import com.veloster.vehicle.CarEngine;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.SettingsBackup;
import com.veloster.vehicle.Telemetry;
import java.util.Map;

/** The car's album art to the phone (issue #11, 12-12): asked with {"cmd":"artreq"}, sent in parts each after the phone's ack,
 *  never two parts without a state line between them while the engine publishes, every state still sent at its pace;
 *  none and "same" (the phone has it) as one line; the hello says the car does it. */
public final class OutletArtTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** The phone: keeps each line's arrival, assembles the art parts and acks them. */
    static final class Phone extends java.io.OutputStream {
        final StringBuilder cur=new StringBuilder();final java.util.List<String> lines=new java.util.ArrayList<String>();
        final java.util.List<Long> states=new java.util.ArrayList<Long>();final ArtCache.Parts parts=new ArtCache.Parts();
        final java.io.PipedOutputStream cmd;byte[] got;int artLines,partsBack2Back;boolean lastWasPart;
        Phone(java.io.PipedOutputStream cmd){this.cmd=cmd;}
        @Override public synchronized void write(int b){if(b!='\n'){cur.append((char)(b&0xff));return;}
            String l=new String(cur.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1),java.nio.charset.StandardCharsets.UTF_8);cur.setLength(0);lines.add(l);
            if(l.startsWith("{\"seq\":")){states.add(System.currentTimeMillis());lastWasPart=false;return;}
            if(!l.startsWith("{\"artp\":1"))return;
            artLines++;if(lastWasPart)partsBack2Back++;lastWasPart=true;
            Map<String,Object> m=SettingsBackup.parseJson(l);String k=(String)m.get("k");
            byte[] r=parts.add(k,((Number)m.get("o")).intValue(),((Number)m.get("n")).intValue(),BtUpdate.unb64((String)m.get("d")));if(r!=null)got=r;
            try{cmd.write(("{\"cmd\":\"artack\",\"k\":\""+k.replace("\n","\\n")+"\",\"ok\":true}\n").getBytes("UTF-8"));cmd.flush();}catch(java.io.IOException e){throw new RuntimeException(e);}
        }
        synchronized String find(String start){for(String l:lines)if(l.startsWith(start))return l;return null;}
    }
    /** Waits for what must come, up to 5 s: a busy PC starts a thread later than any fixed sleep. */
    static void until(java.util.concurrent.Callable<Boolean> c)throws Exception{for(int i=0;i<500&&!c.call();i++)Thread.sleep(10);}
    static byte[] jpeg(int n){byte[] b=new byte[n];for(int i=0;i<n;i++)b[i]=(byte)(i*7+3);b[0]=(byte)0xff;b[1]=(byte)0xd8;b[2]=(byte)0xff;return b;}

    /** While our engine sound plays the picture is made ART_LATER_MS after it was asked for (a song change decodes the screen's own
     *  then), the newest track's only; without it at once. */
    static void later()throws Exception{
        final java.util.List<String> made=java.util.Collections.synchronizedList(new java.util.ArrayList<String>());final CarOutlet.ArtSource was=CarOutlet.artSource;
        CarOutlet.artSource=new CarOutlet.ArtSource(){public byte[] jpeg(String k){made.add(k);return OutletArtTest.jpeg(100);}};
        CarOutlet.ArtOut a=new CarOutlet.ArtOut();
        CarOutlet.artAsk(a,"{\"cmd\":\"artreq\",\"k\":\"a\\nx\",\"len\":0}");CarOutlet.artStep(a,1000);until(()->made.size()>0);check(made.size()==1,"no engine sound: made at once");
        java.lang.reflect.Field f=Class.forName("com.veloster.vehicle.EngineSynth").getDeclaredField("playing");f.setAccessible(true);
        java.util.concurrent.atomic.AtomicInteger playing=(java.util.concurrent.atomic.AtomicInteger)f.get(null);playing.incrementAndGet();
        try{CarOutlet.artAsk(a,"{\"cmd\":\"artreq\",\"k\":\"b\\nx\",\"len\":0}");
            for(long t=2000;t<4400;t+=81)check(CarOutlet.artStep(a,t)==null,"nothing sent meanwhile");Thread.sleep(150);check(made.size()==1,"not while the song changes: "+made);
            CarOutlet.artAsk(a,"{\"cmd\":\"artreq\",\"k\":\"c\\nx\",\"len\":0}");CarOutlet.artStep(a,4500);CarOutlet.artStep(a,6900);Thread.sleep(150);check(made.size()==1,"a newer track: its own wait");
            CarOutlet.artStep(a,7000);until(()->made.size()>1);check(made.size()==2&&made.get(1).startsWith("c"),"then the newest only: "+made);
            String l=CarOutlet.artStep(a,7100);check(l!=null&&l.startsWith("{\"artp\":1,\"k\":\"c"),"and sent: "+l);
        }finally{playing.decrementAndGet();CarOutlet.artSource=was;}
    }
    public static void main(String[] args)throws Exception{
        final byte[] img=jpeg(9000);
        CarOutlet.artSource=new CarOutlet.ArtSource(){public byte[] jpeg(String k){return k.startsWith("none")?null:img;}};
        final java.io.PipedOutputStream cmd=new java.io.PipedOutputStream();final java.io.PipedInputStream in=new java.io.PipedInputStream(cmd,1<<16);
        final Phone out=new Phone(cmd);final Telemetry m=new Telemetry();
        CarOutlet.open=true;
        Thread c=new Thread(){public void run(){try{CarOutlet.stream(in,out,false);}catch(java.io.IOException e){throw new RuntimeException(e);}}};c.start();
        until(()->out.find("{\"hello\":")!=null);
        check(out.find("{\"hello\":").contains("\"artp\":1"),"the hello says the car sends its art: "+out.find("{\"hello\":"));
        cmd.write("{\"cmd\":\"artreq\",\"k\":\"iu\\n밤편지\",\"len\":0}\n".getBytes("UTF-8"));cmd.flush();
        int n=50;long t0=System.currentTimeMillis();   // 4 s of hscan: one chunk every 81 ms
        for(int i=0;i<n;i++){long due=t0+i*81L;long w=due-System.currentTimeMillis();if(w>0)Thread.sleep(w);
            long now=System.currentTimeMillis();m.tm(0,800+i*50,true,now);m.tm(7,i,true,now);CarEngine.tick(m,now,0);}
        Thread.sleep(200);
        int sent,partsN,b2b;byte[] got;java.util.List<Long> st;
        synchronized(out){sent=out.states.size();partsN=out.artLines;b2b=out.partsBack2Back;got=out.got;st=new java.util.ArrayList<Long>(out.states);}
        check(got!=null&&java.util.Arrays.equals(got,img),"the art assembled on the phone: "+(got==null?"none":got.length+" B")+", "+partsN+" parts");
        check(partsN==(img.length+2047)/2048,"parts of 2 KB: "+partsN);
        check(b2b==0,"a state line between any two parts: "+b2b+" back to back");
        check(sent==n,"every published state sent once with the art going: "+sent+" of "+n);
        long maxGap=0;for(int i=1;i<st.size();i++)maxGap=Math.max(maxGap,st.get(i)-st.get(i-1));
        check(maxGap<200,"states keep their pace: max gap "+maxGap+" ms");
        cmd.write("{\"cmd\":\"artreq\",\"k\":\"none\\nx\",\"len\":0}\n".getBytes("UTF-8"));cmd.flush();until(()->out.find("{\"artp\":0,")!=null);
        check(out.find("{\"artp\":0,\"k\":\"none\\nx\"}")!=null,"none: one line");
        cmd.write(("{\"cmd\":\"artreq\",\"k\":\"iu\\n밤편지\",\"len\":"+img.length+"}\n").getBytes("UTF-8"));cmd.flush();until(()->out.find("{\"artp\":2,")!=null);
        check(out.find("{\"artp\":2,")!=null&&out.artLines==partsN,"the phone has it (same length): one line, no parts");
        CarOutlet.open=false;c.join(2000);check(!c.isAlive(),"the loop ends");
        later();
        System.out.println("PASS OutletArtTest: "+partsN+" parts for "+img.length+" B, "+sent+"/"+n+" states, max state gap "+maxGap+" ms");
    }
}
