package com.veloster.vehicle;

/**
 * 자동's source mode, asked once a second on a thread of its own ("engine-sound-source"): the question is a call into system_server,
 * and while that one collects its garbage the answer can take a second, in which the audio thread wrote nothing. The audio thread
 * only looks at `reads` and `mode`. One reading at a time, `every` ms after the last answer, until `life` ends. Host-tested.
 */
final class SourceWatch implements Runnable {
    interface Source{int mode();}
    private final Source source;private final Thread life;private final long every;
    /** The mode last read, and how many readings there were: a new one = look again (mode is written first). */
    volatile int mode;volatile int reads;
    SourceWatch(Source s,Thread life,long every,int mode){source=s;this.life=life;this.every=every;this.mode=mode;}
    SourceWatch start(){Thread t=new Thread(this,"engine-sound-source");t.setDaemon(true);t.start();return this;}
    public void run(){
        try{while(true){life.join(every);if(!life.isAlive())return;mode=source.mode();reads++;}}   // the only writer
        catch(InterruptedException e){/* ends */}
    }
}
