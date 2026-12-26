package com.veloster.vehicle;

/**
 * What a late engine-sound ring plays on with (EngineSound.lateOld says when): laid past our end by every put, the last engine
 * cycle (two turns) repeated at the rpm and slope of now, full for `hold` samples and then down to 0. On time the next put writes
 * over it before the head comes there, so it is heard only when the thread is late. No Android: host-tested.
 *
 * The cost has to be the same at any rpm: this runs 43 times a second on the audio thread. A run used to be as short as 8 samples
 * (low rpm with the rpm moving: 4400 runs a put, 10 x the work of a steady one), and a burst of lates came just there. Now a
 * run is RUN samples at least, so a put never makes more than tailN / RUN + 1 of them, and the eased part divides once a run.
 */
final class RingTail {
    /** The lowest rpm the cycle follows; the shortest run and what of it eases in, in samples. */
    static final int RPM=600,RUN=128,EASE=16;
    private static final int TOP=(int)(SourceTone.CEIL*32000);
    private final int rate,ch,keep,tailN,hold,seam;private double lastRpm,slope;   // slope: rpm per ring sample, eased over two puts
    /** The runs of the last lay (tests). */
    int runs;
    /** rate: ring samples a second (both channels'); keep: samples kept behind the head, more than the longest cycle. */
    RingTail(int rate,int ch,int keep,int tailN,int hold,int seam){this.rate=rate;this.ch=ch;this.keep=keep;this.tailN=tailN;this.hold=hold;this.seam=seam;}
    private static double lim(double v,double m){return v>m?m:v<-m?-m:v;}
    /** The rpm i samples past our end: on along the slope, never more than 400 rpm away (as the synth's own prediction). */
    double rpmAt(double rpm,double i){return Math.max(RPM,rpm+lim(slope*i,400));}
    private static void copy(short[] pcm,int from,int to,int n){int L=pcm.length;
        while(n>0){int m=Math.min(n,Math.min(L-from,L-to));System.arraycopy(pcm,from,pcm,to,m);from=(from+m)%L;to=(to+m)%L;n-=m;}}
    /** Lays the tail from w on; n samples were just put before it, rpm is theirs. Nothing before w is touched. */
    void lay(short[] pcm,int w,int n,double rpm){
        int L=pcm.length;double cyc=120.0*rate;   // samples of one cycle x rpm
        slope+=((lastRpm>0?lim((rpm-lastRpm)/n,3000.0/rate):0)-slope)*.5;lastRpm=rpm;runs=0;
        int d0=0,was=0,run;
        for(int i=0;i<tailN;i+=run){   // x(i) = x(i - one cycle); the cycle a little shorter (rising) or longer every run
            double d=cyc/rpmAt(rpm,i),r=rpmAt(rpm,i-d/2),s=Math.abs(slope)*cyc;d=cyc/r;int D=Math.min(keep-ch,(int)d/ch*ch);if(i==0)d0=D;
            run=Math.min(tailN-i,D);if(s>0&&r*r/s<run)run=Math.max(RUN,(int)(r*r/s));run=Math.max(ch,Math.min(run,tailN-i)/ch*ch);runs++;
            copy(pcm,(w+i-D+2*L)%L,(w+i)%L,run);
            if(D!=was&&i>0){   // the cycle's new length eases in, no small step; fixed point, one division a run: this CPU divides in software
                int m=Math.min(run,EASE*ch),st=16384/(m+1),j=(w+i)%L,o=(j-was+L)%L;
                for(int g=m*st;g>=st;g-=st){int v=pcm[j];pcm[j]=(short)(v+((pcm[o]-v)*g>>14));if(++j==L)j=0;if(++o==L)o=0;}}
            was=D;
            if(i<seam)for(int c=0;c<ch;c++){float gap=(pcm[(w-ch+c+L)%L]-pcm[(w-ch+c-d0+2*L)%L])/(float)seam;   // no step at our end: the two ends' difference eases out over the seam
                for(int q=i+c,j=(w+i+c)%L;q<Math.min(seam,i+run);q+=ch,j=(j+ch)%L){int v=pcm[j]+(int)(gap*(seam-q));pcm[j]=(short)(v>TOP?TOP:v<-TOP?-TOP:v);}}   // the tone's ceiling
        }
        int f=tailN-hold;for(int q=0,j=(w+hold)%L,down=f>0?(65535<<8)/f:0,g=65535<<8;q<f;q++,g-=down,j=j+1==L?0:j+1)pcm[j]=(short)(pcm[j]*(g>>8)>>16);
    }
}
