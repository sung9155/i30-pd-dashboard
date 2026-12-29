package com.veloster.vehicle;

/** The late ring's tail (RingTail): the same work at any rpm (it was 10 x at a low, moving one, on the audio thread), our own sound
 *  never touched, at a steady rpm the bytes of before, and no rougher than our own sound while the rpm moves. No sound: numbers only. */
public class RingTailTest {
    static final int RATE=11025*8,CH=2,L=RATE,KEEP=(11025*120/600+100)*8,TAIL=L*2/5,HOLD=11025*3/10*8,SEAM=11025/100*8,TOP=(int)(SourceTone.CEIL*32000);
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** As it was before (EngineSound.Ring.lay): what a steady rpm must still give, and what the runs were. */
    static final class Before{
        double lastRpm,slope,rpm;int runs;short[] pcm;
        double lim(double v,double m){return v>m?m:v<-m?-m:v;}
        double rpmAt(double i){return Math.max(600,rpm+lim(slope*i,400));}
        void copy(int from,int to,int n){for(;n>0;){int m=Math.min(n,Math.min(L-from,L-to));System.arraycopy(pcm,from,pcm,to,m);from=(from+m)%L;to=(to+m)%L;n-=m;}}
        void lay(short[] p,int w,int n,double r0){pcm=p;rpm=r0;int k=SEAM;double cyc=120.0*RATE;runs=0;
            slope+=((lastRpm>0?lim((rpm-lastRpm)/n,3000.0/RATE):0)-slope)*.5;lastRpm=rpm;int d0=0,was=0,run;
            for(int i=0;i<TAIL;i+=run){double d=cyc/rpmAt(i),r=rpmAt(i-d/2),s=Math.abs(slope)*cyc;d=cyc/r;int D=Math.min(KEEP-CH,(int)d/CH*CH);if(i==0)d0=D;
                run=Math.min(TAIL-i,D);if(s>0&&r*r/s<run)run=Math.max(8,(int)(r*r/s));run=Math.max(CH,Math.min(run,TAIL-i)/CH*CH);runs++;copy((w+i-D+2*L)%L,(w+i)%L,run);
                if(D!=was&&i>0)for(int q=0,m=Math.min(run,8*CH);q<m;q++){int j=(w+i+q)%L,v=pcm[j];pcm[j]=(short)(v+(pcm[(j-was+L)%L]-v)*(m-q)/(m+1));}was=D;
                if(i<k)for(int c=0;c<CH;c++){float gap=(pcm[(w-CH+c+L)%L]-pcm[(w-CH+c-d0+2*L)%L])/(float)k;for(int q=i+c,j=(w+i+c)%L;q<Math.min(k,i+run);q+=CH,j=(j+CH)%L){int v=pcm[j]+(int)(gap*(k-q));pcm[j]=(short)(v>TOP?TOP:v<-TOP?-TOP:v);}}}
            int f=TAIL-HOLD;for(int q=0,j=(w+HOLD)%L,down=(65535<<8)/f,g=65535<<8;q<f;q++,g-=down,j=(j+1)%L)pcm[j]=(short)(pcm[j]*(g>>8)>>16);}
    }
    /** An engine-like tone (14 harmonics of the firing, some noise) up to w at rpm, rising by slope a second. */
    static short[] ring(int w,double rpm,double slope){
        short[] p=new short[L];java.util.Random r=new java.util.Random(1);double ph=0,lp=0;int n=L/2;
        for(int i=0;i<n;i++){double at=Math.max(620,rpm-slope*(n-i)/44100.0);ph+=at/60/44100;double x=0;for(int h=1;h<=14;h++)x+=Math.sin(4*Math.PI*ph*h+h*h)/h;lp+=.2*(r.nextGaussian()*.12-lp);
            int j=(w-2*(n-i)+2*L)%L;p[j]=p[j+1]=(short)((x+lp)*7000);}
        return p;}
    static double rough(short[] p,int w,int n){double s=0;for(int i=2;i<n;i+=2){double d=p[(w+i)%L]-p[(w+i-2)%L];s+=d*d;}return Math.sqrt(s/(n/2));}
    static int step(short[] p,int w,int from,int n){int m=0;for(int i=from;i<n;i+=2)m=Math.max(m,Math.abs(p[(w+i+L)%L]-p[(w+i-2+L)%L]));return m;}
    public static void main(String[] a){
        int w=61000,n=2048,most=0,before=0;double worst=0,seam=0;
        for(int rpm=620;rpm<7000;rpm+=rpm<2000?90:500)for(int s:new int[]{0,-3000,-1600,-900,-300,300,900,1500,3000}){
            short[] p=ring(w,rpm,s),q=p.clone(),src=p.clone();RingTail t=new RingTail(RATE,CH,KEEP,TAIL,HOLD,SEAM);Before b=new Before();
            for(int i=14;i>=0;i--){double at=rpm-(double)s*i*n/RATE;   // the slope settles, as over the last puts
                if(i>0){System.arraycopy(src,0,p,0,L);System.arraycopy(src,0,q,0,L);}else{System.arraycopy(src,0,p,0,L);System.arraycopy(src,0,q,0,L);}
                t.lay(p,w,n,at);b.lay(q,w,n,at);}
            most=Math.max(most,t.runs);before=Math.max(before,b.runs);
            for(int i=TAIL;i<L;i++)check(p[(w+i)%L]==src[(w+i)%L],"our own sound untouched, rpm "+rpm+" slope "+s);
            if(s==0)check(java.util.Arrays.equals(p,q),"steady: the bytes of before, rpm "+rpm);
            worst=Math.max(worst,rough(p,w,HOLD)/Math.max(rough(src,w-HOLD,HOLD),rough(q,w,HOLD)));seam=Math.max(seam,step(p,w,0,HOLD)/(double)Math.max(step(q,w,0,HOLD),step(src,w,-20000,0)));
        }
        check(before>4000,"the case it is about: "+before);check(most<=TAIL/RingTail.RUN+2,"runs a put: "+most);
        // the many short runs dulled a moving low rpm (rms step down to .57 of our own sound's); now it stays near it, never well above
        check(worst<1.12&&seam<1.3,"no rougher than our own sound or the tail of before: rms step x"+worst+", biggest step x"+seam);
        System.out.println("RingTailTest OK: "+most+" runs at most (before "+before+"), roughness x"+Math.round(worst*100)/100.0+", biggest step x"+Math.round(seam*100)/100.0);
    }
}
