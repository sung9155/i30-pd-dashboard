package com.veloster.vehicle;

/** 12-21 실차 (받기 cut under A2DP): a client's answers go out on the writer, in order, a big one BIG_GAP_MS after the last
 *  big one at the soonest with the state lines between; small answers at once; the reader waits, never drops. */
public final class OutletAnswerTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** What the writer's loop takes the time to be (CarOutlet.clock): the gap is kept on it. The wall clock at the write is
     *  later by whatever a busy PC held the thread for, so two writes could look 10 ms apart. */
    static final ThreadLocal<Long> loopNow=new ThreadLocal<Long>(){@Override protected Long initialValue(){return 0L;}};   // 0: the hello, before the loop
    private static String late;
    public static void main(String[] args)throws Exception{
        final CarOutlet.Clock real=CarOutlet.clock;
        CarOutlet.clock=new CarOutlet.Clock(){public long now(){long n=real.now();loopNow.set(n);return n;}
            public void sleep(Object lock,long ms)throws InterruptedException{real.sleep(lock,ms);}public void wake(Object lock){real.wake(lock);}};
        for(int k=0;k<5;k++){late=null;stream();if(late==null)break;}   // how soon is the PC's too: slow every time is the app's
        check(late==null,late);CarOutlet.clock=real;queue();
        System.out.println("PASS: OutletAnswerTest");
    }
    private static void stream()throws Exception{
        final java.util.List<long[]> at=new java.util.ArrayList<long[]>();final java.util.List<String> lines=new java.util.ArrayList<String>();
        final java.io.OutputStream out=new java.io.OutputStream(){final java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream();
            public void write(int c){if(c!='\n'){b.write(c);return;}synchronized(lines){lines.add(new String(b.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));at.add(new long[]{loopNow.get(),System.nanoTime()/1000000});}b.reset();}};
        BtUpdate.dir=java.nio.file.Files.createTempDirectory("ans").toFile();
        CarOutlet.open=false;CarOutlet.btOpen=true;
        final java.io.PipedOutputStream cmd=new java.io.PipedOutputStream();final java.io.PipedInputStream in=new java.io.PipedInputStream(cmd,1<<16);
        Thread c=new Thread(){public void run(){try{CarOutlet.stream(in,out,true);}catch(java.io.IOException e){throw new RuntimeException(e);}}};c.start();
        Thread.sleep(200);
        StringBuilder b=new StringBuilder();
        for(int i=0;i<8;i++)b.append("{\"cmd\":\"up\",\"a\":\"echo\",\"o\":").append(i*6144).append(",\"n\":6144,\"t\":1048576}\n");
        b.append("{\"cmd\":\"ping\",\"t\":7}\n");
        long t0=System.nanoTime()/1000000;cmd.write(b.toString().getBytes("UTF-8"));cmd.flush();
        Thread.sleep(800);CarOutlet.btOpen=false;c.join(2000);check(!c.isAlive(),"ends");
        java.util.List<Long> echo=new java.util.ArrayList<Long>();long pong=-1,first=-1;int order=0;boolean inOrder=true;
        synchronized(lines){for(int i=0;i<lines.size();i++){String l=lines.get(i);
            if(l.startsWith("{\"up\":\"echo\"")){echo.add(at.get(i)[0]);if(first<0)first=at.get(i)[1];inOrder&=l.startsWith("{\"up\":\"echo\",\"o\":"+order*6144+",");order++;}
            if(l.equals("{\"pong\":7}"))pong=at.get(i)[0];}}
        check(echo.size()==8&&inOrder,"all 8 echoes, in order: "+echo.size());
        for(int i=1;i<echo.size();i++)check(echo.get(i)-echo.get(i-1)>=CarOutlet.BIG_GAP_MS,"a big line "+CarOutlet.BIG_GAP_MS+" ms after the last: "+(echo.get(i)-echo.get(i-1)));
        if(echo.get(7)-echo.get(0)>=CarOutlet.BIG_GAP_MS*7+300)late="not slower than the gap: "+(echo.get(7)-echo.get(0))+" ms";
        if(first-t0>=100)late="the first at once: "+(first-t0)+" ms";
        check(pong>0&&pong>=echo.get(7),"a small answer after them, in order");
    }
    private static void queue()throws Exception{
        // the queue: in order, at most ANSWERS_MAX, a big one held while the gap runs
        java.util.Queue<String> q=new java.util.concurrent.ConcurrentLinkedQueue<String>();java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();
        char[] big=new char[CarOutlet.BIG];java.util.Arrays.fill(big,'x');String B=new String(big);
        q.add("a");q.add(B);q.add("b");q.add(B);long[] last={0};
        long w=CarOutlet.sendAnswers(o,q,last,1000);
        check(o.toString("UTF-8").equals("a\n"+B+"\nb\n")&&w==CarOutlet.BIG_GAP_MS&&q.size()==1,"small at once, a second big one waits: "+w);
        check(CarOutlet.sendAnswers(o,q,last,1000+CarOutlet.BIG_GAP_MS)==0&&q.isEmpty(),"then it goes");
    }
}
