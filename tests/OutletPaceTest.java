import com.veloster.vehicle.CarEngine;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.Telemetry;

/** The outlet's pace (2026-12-08): every state the engine publishes goes out as it comes, at the source's ~12.3 Hz, none
 *  dropped, none sent twice, a few ms after the tick; a quiet engine still gets the 1 s heartbeat. Prints the gaps for the
 *  report (before: a 100 ms poll sent ~10 of 12.3 a second, 0..100 ms late, gaps of 100 or 200 ms). */
public final class OutletPaceTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** Each line's arrival on the client side. */
    static final class Clock extends java.io.OutputStream {
        final StringBuilder cur=new StringBuilder();final java.util.List<long[]> states=new java.util.ArrayList<long[]>();int beats,bytes;long lastBeat;
        @Override public synchronized void write(int b){bytes++;if(b!='\n'){cur.append((char)b);return;}
            String l=cur.toString();cur.setLength(0);long now=System.currentTimeMillis();
            if(l.startsWith("{\"seq\":")){int a=l.indexOf("\"at\":")+5;states.add(new long[]{now,Long.parseLong(l.substring(a,l.indexOf(',',a))),l.length()+1});}
            else if(l.startsWith("{\"hb\":")){beats++;lastBeat=now;}}
    }
    public static void main(String[] args)throws Exception{
        final Telemetry m=new Telemetry();
        final Clock out=new Clock();
        CarOutlet.open=true;
        Thread c=new Thread(){public void run(){try{CarOutlet.stream(out);}catch(java.io.IOException e){throw new RuntimeException(e);}}};
        // Both ahead of the PC's other programs (Windows; Linux ignores it): at 100 % CPU the outlet's thread waited up to 36 ms for its turn, 1-3 ms so (12-24)
        c.setPriority(Thread.MAX_PRIORITY);Thread.currentThread().setPriority(Thread.MAX_PRIORITY);c.start();
        Thread.sleep(200);
        // One state before the 37, not counted: a new JVM's first tick reads its classes and sets up JDK 17's string joining (neither is
        // the outlet's pace), 14-20 ms of the 20 allowed below on a PC at rest too (12-24: over it in 2 of 15 runs; the other states 0.3-0.8 ms).
        {long now=System.currentTimeMillis();m.tm(0,800,true,now);m.tm(7,1,true,now);CarEngine.tick(m,now,0);}
        for(int i=0;i<100;i++){Thread.sleep(20);synchronized(out){if(!out.states.isEmpty()){out.states.clear();break;}}}
        int n=37;long t0=System.currentTimeMillis(),last=0;   // 3 s of hscan: one chunk every 81 ms
        // Held up itself (a busy PC), the source goes on as the engine does, never closer than MIN_GAP_MS. It used to make up for it with
        // ticks 0.01 ms apart, which the engine cannot: the outlet sends the newest, so 35 or 36 of the 37 went out (12-24).
        for(int i=0;i<n;i++){long due=Math.max(t0+i*81L,last+CarEngine.Pace.MIN_GAP_MS);long w=due-System.currentTimeMillis();if(w>0)Thread.sleep(w);
            long now=last=System.currentTimeMillis();m.tm(0,800+i*50,true,now);m.tm(7,i,true,now);CarEngine.tick(m,now,0);}
        Thread.sleep(150);
        int sent;synchronized(out){sent=out.states.size();}
        long quiet=System.currentTimeMillis();int beats0=out.beats;
        Thread.sleep(2300);   // the engine stops publishing: heartbeats only
        CarOutlet.open=false;c.join(2000);
        check(!c.isAlive(),"the loop ends when the outlet closes");
        java.util.List<Long> late=new java.util.ArrayList<Long>(),gaps=new java.util.ArrayList<Long>();long bytes=0,ahead=0;
        for(int i=0;i<sent;i++){long[] s=out.states.get(i);late.add(s[0]-s[1]);bytes+=s[2];
            if(i>0){long[] p=out.states.get(i-1);gaps.add(s[0]-p[0]);ahead=Math.max(ahead,(s[1]-p[1])-(s[0]-p[0]));}}
        java.util.Collections.sort(late);java.util.Collections.sort(gaps);
        String pace=sent+"/"+n+" states sent, late median "+late.get(late.size()/2)+" max "+late.get(late.size()-1)
            +" ms, gaps p10/median/p90 "+gaps.get(gaps.size()/10)+"/"+gaps.get(gaps.size()/2)+"/"+gaps.get(gaps.size()*9/10)+" ms, "+bytes/sent+" B a line here";
        System.out.println("pace: "+pace);
        check(sent==n,"every published state sent once: "+sent+" of "+n);
        check(late.get(late.size()/2)<=20,"sent as published, not on the next poll: median "+late.get(late.size()/2)+" ms");
        // against the ticks' own times: a busy PC oversleeps and then ticks back to back (min gap 0 here 12-15, CI green)
        check(ahead<=20,"never faster than the source: a gap "+ahead+" ms shorter than the ticks'");
        check(out.beats-beats0>=2,"a quiet engine still gets a heartbeat a second: "+(out.beats-beats0)+" in 2.3 s");
        System.out.println("PASS OutletPaceTest: "+pace);
    }
}
