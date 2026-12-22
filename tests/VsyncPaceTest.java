package com.veloster.vehicle;

/** VsyncPace: which waits go in step with the display, what an odd refresh rate does, and the spacing before / after on a
 *  simulated 60.35 Hz display with the lateness the car's logs show. */
public final class VsyncPaceTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    /** 60 s of frames; the timer runs 1-3 ms late. Returns the spacing counts, [0] = frames. */
    static int[] run(long wait,double p,boolean aim){
        java.util.Random r=new java.util.Random(1);VsyncPace v=new VsyncPace();int n=0;double t=0;
        while(t<60000){double f=Math.ceil(t/p)*p;v.frame(f+1,p);n++;   // +1: not from 0
            int k=aim?VsyncPace.steps(wait,p):0;
            t=(k>0?VsyncPace.at(f,k,p):t+wait)+1+2*r.nextDouble();}
        int[] h=new int[7];h[0]=n;for(int k=1;k<=6;k++)h[k]=v.seen(k);return h;
    }
    public static void main(String[] a){
        double car=VsyncPace.period(60.35f);
        check(Math.abs(car-16.57)<.01,"60.35 Hz = 16.57 ms");
        for(double hz:new double[]{0,-1,1,29,131,1000,Double.NaN,Double.POSITIVE_INFINITY})
            check(VsyncPace.period((float)hz)==0&&VsyncPace.steps(33,VsyncPace.period((float)hz))==0,hz+" Hz: the timer, as before");
        for(double p:new double[]{car,1000/60.0,1000/59.94}){
            check(VsyncPace.steps(33,p)==2&&VsyncPace.steps(50,p)==3&&VsyncPace.steps(100,p)==6,"33 / 50 / 100 ms = 2 / 3 / 6 refreshes");
            for(long w:new long[]{16,35,40,45,200,250,300,500,1000})check(VsyncPace.steps(w,p)==0,w+" ms: not touched");
            for(long w=33;w<=100;w++){int k=VsyncPace.steps(w,p);if(k>0)check(k*p-w>=-.6&&k*p-w<=1,w+" ms: at most 0.6 ms sooner, 1 ms later");}}
        check(VsyncPace.steps(33,20)==0&&VsyncPace.steps(50,20)==0&&VsyncPace.steps(100,20)==5,"50 Hz: only 100 ms is a multiple");
        for(int[] c:new int[][]{{33,2},{50,3},{100,6}}){
            int[] was=run(c[0],car,false),now=run(c[0],car,true);
            check(was[Math.min(6,c[1]+1)]>0||c[1]==6,c[0]+" ms, timer: some frames a refresh late");
            check(now[c[1]]==now[0]-1,c[0]+" ms, in step: every frame "+c[1]+" refreshes apart");
            check(now[0]>=was[0],c[0]+" ms: never fewer frames");
            System.out.printf("%d ms: timer %.1f fps, %d of %d frames off the beat -> in step %.1f fps, %d off%n",c[0],was[0]/60.0,c[1]==6?0:was[0]-1-was[c[1]],was[0],now[0]/60.0,now[0]-1-now[c[1]]);}
        VsyncPace v=new VsyncPace();check(v.take().equals(""),"nothing drawn: no text");
        v.frame(1000,car);v.frame(1000+2*car,car);v.frame(1000+5*car,car);v.frame(9000,car);
        check(v.take().equals(" steps 0/1/1/0/0/1")&&v.take().equals(""),"counted, then cleared");
        System.out.println("PASS "+checks+" vsync pace checks");
    }
}
