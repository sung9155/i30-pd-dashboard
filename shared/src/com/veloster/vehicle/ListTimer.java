package com.veloster.vehicle;

/** 화면 목록 미리보기 (ENGINE_UI_RULES 3-5): when making waits for the finger, and the one line of what making them took. The line splits
 *  the time: draw against its cpu (the thread wanted to run and did not: the other processes, GC, the disk), the whole against
 *  draw (the waits between frames). No Android: host-tested. */
final class ListTimer {
    /** A finger down holds the making this long after its last move (then it rests; a lost ACTION_UP holds no longer either), a lifted one this long: the next flick. */
    static final long REST_MS=2000,LIFT_MS=300;
    static boolean held(long now,long touchAt,boolean down){return now-touchAt<(down?REST_MS:LIFT_MS);}

    private boolean on,wasHeld;private long at,cpu0,last,heldMs,drawNs,drawCpu,makeNs,makeCpu,maxNs;private int frames,made,reads0;
    boolean on(){return on;}
    void start(long now,long cpu,int reads){on=true;at=last=now;cpu0=cpu;heldMs=drawNs=drawCpu=makeNs=makeCpu=maxNs=0;frames=made=0;reads0=reads;wasHeld=false;}
    /** One frame: its draw (wall, this thread's cpu), the previews made in it, held as it was drawn. */
    void frame(long now,long ns,long cpu,int n,boolean held){
        if(wasHeld)heldMs+=now-last;last=now;wasHeld=held;
        frames++;drawNs+=ns;drawCpu+=cpu;maxNs=Math.max(maxNs,ns);if(n>0){made+=n;makeNs+=ns;makeCpu+=cpu;}
    }
    /** cpu: the thread's now. */
    String end(long now,long cpu,boolean all,int reads){
        on=false;if(wasHeld)heldMs+=now-last;
        return "LIST "+(all?"previews shown ":"left ")+(now-at)+" ms (main cpu "+ms(cpu-cpu0)+", finger "+heldMs+"), made "+made+" in "+ms(makeNs)+" ms (cpu "+ms(makeCpu)+"), "
            +frames+" frames "+ms(drawNs)+" ms (cpu "+ms(drawCpu)+"), longest "+ms(maxNs)+", files read "+(reads-reads0);
    }
    private static long ms(long ns){return ns/1000000;}
}
