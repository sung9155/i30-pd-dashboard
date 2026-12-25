import com.veloster.vehicle.CarEngine;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.Telemetry;

/** The outlet's pace: each published state sent once, at the moment it was published, and a heartbeat a second when the engine
 *  is quiet. On a clock of the test's own (CarOutlet.clock): time moves only when the loop is asleep, so a busy PC changes
 *  nothing here (on the real clock 3 of 12 runs failed, the PC waking late, 2026-12-25). */
public final class OutletPaceTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** The loop's time. The loop parks in sleep(); a kick or its own deadline lets it go, and to() waits until it is parked again. */
    static final class Steps extends CarOutlet.Clock {
        volatile long t=1000000;volatile boolean parked;private volatile long due;private volatile Object lock;volatile Thread loop;private volatile int asks;
        @Override public long now(){asks++;return t;}
        @Override public void sleep(Object l,long ms)throws InterruptedException{lock=l;due=t+ms;asks=0;parked=true;while(parked)l.wait();}
        @Override public void wake(Object l){parked=false;l.notifyAll();}
        void settle()throws InterruptedException{
            while(!parked){Thread.State s=loop.getState();
                check(s!=Thread.State.TERMINATED,"the loop ended by itself");
                check(s!=Thread.State.TIMED_WAITING,"the loop sleeps past its clock: states would go out later than published");
                check(asks<100000,"the loop runs round without sleeping: a state is held back");
                Thread.sleep(1);}
        }
        void go(){synchronized(lock){wake(lock);}}
        void to(long x)throws InterruptedException{settle();while(due<=x){t=due;go();settle();}t=x;}
    }
    /** Each line's arrival on the client side, in the loop's time. */
    static final class Client extends java.io.OutputStream {
        final Steps time;final StringBuilder cur=new StringBuilder();
        final java.util.List<long[]> states=new java.util.ArrayList<long[]>();final java.util.List<Long> beats=new java.util.ArrayList<Long>();
        Client(Steps time){this.time=time;}
        @Override public synchronized void write(int b){if(b!='\n'){cur.append((char)b);return;}
            String l=cur.toString();cur.setLength(0);long now=time.now();
            if(l.startsWith("{\"seq\":")){int a=l.indexOf("\"at\":")+5;states.add(new long[]{now,Long.parseLong(l.substring(a,l.indexOf(',',a)))});}
            else if(l.startsWith("{\"hb\":"))beats.add(now);}
    }
    public static void main(String[] args)throws Exception{
        final Telemetry m=new Telemetry();final Steps time=new Steps();final Client out=new Client(time);
        CarOutlet.clock=time;CarOutlet.open=true;
        Thread c=new Thread(){public void run(){try{CarOutlet.stream(out);}catch(java.io.IOException e){throw new RuntimeException(e);}}};
        c.setDaemon(true);time.loop=c;c.start();
        time.to(time.t+200);
        int[] gap={81,81,66,96,81,12,150,81};   // hscan's chunks, 81 ms on average, some late and the next one right behind
        int n=40;long at=time.t;java.util.List<Long> ticks=new java.util.ArrayList<Long>();
        for(int i=0;i<n;i++){at+=gap[i%gap.length];time.to(at);ticks.add(at);
            m.tm(0,800+i*50,true,at);m.tm(7,i,true,at);CarEngine.tick(m,at,0);time.settle();}
        time.to(at+2300);   // the engine stops publishing: heartbeats only
        CarOutlet.open=false;time.go();c.join(10000);
        check(!c.isAlive(),"the loop ends when the outlet closes");
        check(out.states.size()==n,"every published state sent once: "+out.states.size()+" of "+n);
        for(int i=0;i<n;i++){long[] s=out.states.get(i);
            check(s[1]==ticks.get(i),"state "+i+" is the one published then");
            check(s[0]==s[1],"state "+i+" sent as published, not later: "+(s[0]-s[1])+" ms");}
        java.util.List<Long> quiet=new java.util.ArrayList<Long>();for(long b:out.beats)if(b>at)quiet.add(b-at);
        check(quiet.equals(java.util.Arrays.asList(1000L,2000L)),"a quiet engine still gets a heartbeat a second: at "+quiet+" ms");
        System.out.println("PASS OutletPaceTest: "+n+"/"+n+" states sent at their own ticks, heartbeats at "+quiet+" ms");
    }
}
