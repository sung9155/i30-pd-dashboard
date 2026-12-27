package com.veloster.vehicle;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/**
 * V6, 6500 rpm. A standalone, single-threaded voice for the dashboard mixer.
 * Load the immutable bank once outside the audio loop. No platform or telemetry access.
 * The caller owns stream lifetime, volume policy, output routing and voice ducking.
 */
public final class UserV6 {
    public static final int RATE=11025, MAX_RPM=6500;
    private static final int STEPS=120, ROWS=12, N=256, BANDS=7, SUB=128;
    public static final class Bank {
        private final float[] axis=new float[ROWS], env=new float[STEPS*ROWS*BANDS];
        private final short[] wave=new short[STEPS*ROWS*N];
        private final short[][] noise=new short[BANDS][];
        private Bank(ByteBuffer b) throws IOException {
            for(int i=0;i<ROWS;i++){
                axis[i]=b.getFloat();
                if(!(axis[i]>=-100 && axis[i]<=100) || i>0 && axis[i]<=axis[i-1]) throw new IOException("Invalid axis");
            }
            for(int i=0;i<wave.length;i++) wave[i]=b.getShort();
            for(int i=0;i<env.length;i++){
                env[i]=b.getFloat();
                if(!(env[i]>=0 && env[i]<.5f))throw new IOException("Invalid band gain");
            }
            for(int i=0;i<BANDS;i++){
                if(b.remaining()<4)throw new IOException("Missing band");
                int size=b.getInt();
                if(size<12000 || size>25000 || b.remaining()<2*size)throw new IOException("Band length");
                short[] a=noise[i]=new short[size];
                for(int j=0;j<size;j++)a[j]=b.getShort();
            }
            if(b.hasRemaining())throw new IOException("Extra band data");
        }
    }
    /** Caller closes the input stream after loading. Do this before starting audio. */
    public static Bank load(InputStream input) throws IOException {
        DataInputStream in=new DataInputStream(input);
        if(in.readInt()!=0x56365042 || in.readInt()!=2)throw new IOException("Not an V6 V02 bank");
        int len=in.readInt(), expected=in.readInt();
        if(len!=1049390)throw new IOException("Unexpected bank size");
        byte[] raw=new byte[len]; in.readFully(raw);
        CRC32 crc=new CRC32(); crc.update(raw);
        if((int)crc.getValue()!=expected) throw new IOException("Corrupt V6 V02 bank");
        if(in.read()!=-1)throw new IOException("Trailing V6 data");
        try{return new Bank(ByteBuffer.wrap(raw));}
        catch(java.nio.BufferUnderflowException ex){throw new IOException("Incomplete V6 bank");}
    }
    private static volatile Bank prepared;
    public static boolean ready(){return prepared!=null;}
    public static void prepare(InputStream input) throws IOException {prepared=load(input);}
    private Bank bank;
    private final float sampleRate;
    private final int[] pos=new int[BANDS];
    private float[] prev=new float[N+1], next=new float[N+1];
    private final float[] levels=new float[BANDS], steps=new float[BANDS], pulsation=new float[N];
    private float rpm=950, last=0, velocity, age, pedal, wantPedal, trend, phase, trim, jit, breath, output;
    private float up=1, down=1, hp1,hp2;
    private boolean on=false, primed=false;
    private int gear=0, seed=0x35a1832;
    public int upshifts, downshifts;
    public UserV6(Bank data){
        this(RATE);
        if(data==null) throw new IllegalArgumentException("Missing V6 bank");
        bank=data;
    }
    UserV6(double rate){
        sampleRate=(float)rate;
        bank=prepared;
        for(int j=0;j<N;j++) pulsation[j]=(float)Math.cos(12*Math.PI*j/N);
    }
    private static float clamp(float a,float lo,float hi){return a<lo?lo:(a>hi?hi:a);}
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    private static float bell(float t,float c,float w){
        float x=(t-c)/w;
        if(x<=-1 || x>=1)return 0;
        float u=1-x*x; return u*u;
    }
    private float random(){
        int z=seed; z^=z<<13; z^=z>>>17; seed=z^(z<<5);return (seed&65535)*(1f/32768)-1;
    }
    public float currentRpm(){return rpm;}
    public boolean running(){return on;}
    /** Optional validity gate. Unknown age, stale RPM, reverse and invalid data fade out. */
    public void telemetry(double raw, double throttle, double boost, int selected, boolean dct,
                          boolean valid, long ageMs, boolean reverse){
        set(valid && !reverse && ageMs>=0 && ageMs<=1000 ? raw : Double.NaN,throttle,boost,selected,dct);
    }
    /** Same inputs as UserSynth.set. Boost is reserved. A missing input is a NaN, not a held RPM. */
    public void set(double raw,double throttle,double boost,int selected,boolean dct){
        if(selected==14 || !(raw>300 && raw<15000)){
            on=false; last=velocity=age=0; wantPedal=0; gear=0; up=down=1;return;
        }
        float x=clamp((float)raw,550,UserSynth.maxRpm()+500);
        int g=selected>=1&&selected<=7?selected:0;
        wantPedal=throttle>=0 && throttle<=100?clamp((float)throttle,0,1):0;
        if(!on){
            if(trim<.001f){rpm=x;primed=false;hp1=hp2=0;}
            trend=0;last=x;velocity=age=0;
        }
        boolean changed=on&&dct&&gear!=0&&g!=0&&gear!=g;
        if(changed){
            if(g>gear && up>.22f){up=0;upshifts++;}
            if(g<gear && down>.22f){down=0;downshifts++;}
            velocity=0;
        }
        if(x!=last){
            float v=(x-last)/clamp(age,.008f,.25f);
            if(!dct && v< -5000 && pedal>.5f && last>3000 && up>.32f){up=0;upshifts++;}
            velocity=changed || Math.abs(v)>4800 || age>.25f?0:.28f*velocity+.72f*v;
            age=0; last=x;
        }
        gear=g;
        on=true;
    }

    private final float[] cycle=new float[N];
    private static final float[] road={550.00000f,600.00000f,630.00000f,650.00000f,700.00000f,750.00000f,800.00000f,850.00000f,900.00000f,950.00000f,1000.00000f,1050.00000f,1100.00000f,1150.00000f,1200.00000f,1300.00000f,1400.00000f,1500.00000f,1600.00000f,1750.00000f,1900.00000f,2050.00000f,2250.00000f,2425.00000f,2575.00000f,2750.00000f,2850.00000f,3000.00000f,3100.00000f,3250.00000f,3450.00000f,3650.00000f,3900.00000f,4100.00000f,4275.00000f,4500.00000f,4700.00000f,5000.00000f,5250.00000f,5500.00000f,5750.00000f,6000.00000f,6250.00000f,6500.00000f,7000.00000f},one={0.74388f,0.83176f,0.91201f,0.96161f,1.05317f,1.14683f,1.27350f,1.30317f,1.25314f,1.21339f,1.20365f,1.20921f,1.23880f,1.40443f,1.61065f,1.74783f,1.74783f,1.74783f,1.71396f,1.68267f,1.71791f,1.74985f,1.96110f,2.13796f,2.24388f,2.27772f,2.09411f,1.63493f,1.73980f,2.20546f,2.29087f,2.34423f,2.19786f,2.15030f,2.08209f,1.82810f,1.98609f,1.96562f,1.99067f,2.03002f,1.88799f,1.91426f,1.93197f,1.94089f,1.94089f},two={0.69984f,0.77446f,0.84140f,0.88308f,0.95170f,1.02565f,1.13501f,1.15878f,1.11173f,1.07895f,1.06782f,1.07399f,1.09648f,1.23453f,1.39155f,1.49968f,1.49624f,1.48765f,1.45546f,1.40605f,1.39637f,1.40767f,1.49968f,1.59038f,1.67494f,1.71199f,1.58855f,1.25026f,1.34741f,1.71593f,1.79473f,1.84289f,1.77215f,1.75388f,1.60879f,1.42397f,1.53462f,1.57036f,1.57943f,1.61250f,1.51008f,1.52055f,1.52581f,1.53285f,1.53285f};
    private static float ramp(float x){float w=clamp(x,0f,1f);return w*w*(3f-2f*w);}
    private static float voicing(float rpm,float vol,float load){
        int lo=0,hi=road.length-1;
        while(hi-lo>1){int mid=(lo+hi)>>>1;if(road[mid]<=rpm)lo=mid;else hi=mid;}
        float frac=clamp((rpm-road[lo])/(road[hi]-road[lo]),0f,1f);
        float low=mix(one[lo],one[hi],frac), high=mix(two[lo],two[hi],frac);
        float slider=clamp(vol-1f,0f,1f);
        float drv=ramp((rpm-1050f)/1700f);
        float lift=1f+.060f*drv*(1f-ramp(load/.5f));
        float drive=.35f*ramp((rpm-1200f)/1250f)+.65f*ramp((rpm-2050f)/1050f);
        float unity=low*(1f-.155f*drive);
        float loud=high*(1f-.323f*drive);
        if(vol>1f)return mix(unity,2f*loud,slider)*lift/Math.min(vol,2f);
        return mix(low,unity,clamp((vol-.7f)/.3f,0f,1f))*lift;
    }
    private void update(float speed,float v,int n,float physical,float load){
        float x=clamp((speed-550)*.02f,0f,STEPS-1);
        int col=Math.min((int)x,STEPS-2); float wx=x-col;
        float[] ax=bank.axis;
        int row=0;
        while(row<ROWS-2&&v>ax[row+1])row++;
        float wy=clamp((v-ax[row])/(ax[row+1]-ax[row]),0,1);
        int left=(row*STEPS+col)*N, right=left+STEPS*N;
        short[] a=bank.wave;
        float idleMix=(.35f+.31f*ramp((physical-550f)/225f))*(1f-ramp((physical-930f)/820f))*(1f-.40f*load);
        float edge=.095f+.16f*(1f-ramp((physical-1750f)/1250f));
        int idleIndex=(5*STEPS+9)*N;
        for(int i=0;i<N;i++){
            float u=mix(a[left+i],a[left+N+i],wx),w=mix(a[right+i],a[right+N+i],wx);
            cycle[i]=mix(mix(u,w,wy),a[idleIndex+i],idleMix)*(1f/32768);
        }
        for(int i=0;i<N;i++){
            float shoulders=.5f*(cycle[(i-4)&(N-1)]+cycle[(i+4)&(N-1)]);
            next[i]=cycle[i]+edge*(cycle[i]-shoulders);
        }
        next[N]=next[0];
        if(!primed) System.arraycopy(next,0,prev,0,N+1);
        float[] b=bank.env;
        left=(row*STEPS+col)*BANDS;right=left+STEPS*BANDS;
        float transientLevel=bell(up,.064f,.062f);
        for(int j=0;j<BANDS;j++){
            float g=mix(mix(b[left+j],b[left+BANDS+j],wx),mix(b[right+j],b[right+BANDS+j],wx),wy);
            if(j==3||j==4)g+=.009f*transientLevel;
            if(j==5)g+=.003f*transientLevel;
            g*=1f/6000;
            if(!primed)levels[j]=g;
            steps[j]=(g-levels[j])/n;
        }
        primed=true;
    }
    /** Fill mono -1..1 float samples. Render and set must be called serially on one audio thread. */
    public void render(float[] out,int off,int n,double volume){
        if(off<0 || n<0 || off>out.length-n)throw new IndexOutOfBoundsException();
        if(bank==null){
            bank=prepared;
            if(bank==null){java.util.Arrays.fill(out,off,off+n,0f);return;}
        }
        float vol=volume>=0&&volume<=8?(float)volume:0;
        while(n>0){
            int m=Math.min(SUB,n);
            if(!on && trim<.0001f){
                trim=output=0;hp1=hp2=0;primed=false;
                java.util.Arrays.fill(out,off,off+n,0f);return;
            }
            part(out,off,m,vol);
            off+=m;n-=m;
        }
    }
    private void part(float[] out,int off,int n,float vol){
        float dt=n/sampleRate,inv=1f/n;
        age+=dt;
        float proj=age<.13f?velocity*(age+.023f):velocity*.153f*clamp((.20f-age)/.07f,0,1);
        if(up<.18f || down<.20f)proj=0;
        float target=on?clamp(last+clamp(proj,-170,170),550,UserSynth.maxRpm()+500):rpm;
        float end=mix(rpm,target,dt/(dt+(Math.abs(target-rpm)>245?.016f:.032f)));
        pedal=mix(pedal,wantPedal,dt/(dt+.031f));
        float speedRate=(end-rpm)*.05f/dt;
        if(up<.19f)speedRate=Math.max(8f,trend);
        trend=mix(trend,clamp(speedRate,-72,72),dt/(dt+.083f));
        jit=mix(jit,random(),dt/(dt+.019f));
        breath=mix(breath,random(),dt/(dt+.046f));
        float physical=Math.max(0f,end-500f);float top=clamp((end-2750)/850,0,1),idle=1f-ramp((physical-970f)/470f);
        float revMatch=bell(down,.098f,.236f);
        float force=Math.max(pedal,revMatch);
        float coast=.620f+.272f*idle;
        float level=mix(coast,.96f+.167f*clamp((end-2850)/3300,0,1),force);
        float cut=1-.31f*bell(up,.022f,.072f)+.135f*bell(up,.108f,.104f);
        trim=mix(trim,on?1f:0f,dt/(dt+.022f));
        float goal=vol*voicing(physical,vol,force)*trim*level*cut*1.31f*(1+.335f*breath+.065f*jit);
        float gainStep=(goal-output)*inv;
        update(end,trend,n,physical,force);
        float inc=(rpm+jit*(9+11*top))*(N/(120f*sampleRate)),delta=(end-rpm)*(N/(120f*sampleRate))*inv;
        float b=0, ph=phase, gain=output, h1=hp1,h2=hp2;
        float[] a=prev,z=next;short[][] noise=bank.noise;
        float fuzz=.0021f+.0082f*top;
        for(int i=0;i<n;i++){
            inc+=delta;ph+=inc+fuzz*random();if(ph>=N)ph-=N;
            int j=(int)ph;float fraction=ph-j;b+=inv;
            float y=mix(mix(a[j],a[j+1],fraction),mix(z[j],z[j+1],fraction),b);
            float texture=0;
            for(int band=0;band<BANDS;band++){
                short[] s=noise[band];int ptr=pos[band];levels[band]+=steps[band];
                texture+=levels[band]*s[ptr];pos[band]=++ptr==s.length?0:ptr;
            }
            y+=texture*(1+.22f*pulsation[j]);
            // 31 Hz high-pass, transposed biquad. All states survive block boundaries.
            float v=.98758524f*y+h1;
            h1=-1.97517049f*y+1.97501636f*v+h2;
            h2=.98758524f*y-.97532462f*v;
            gain+=gainStep;v*=gain;
            if(v>.78f){float q=v-.78f;v=.78f+.18f*q/(.18f+q);}
            else if(v<-.78f){float q=-v-.78f;v=-.78f-.18f*q/(.18f+q);}
            out[off+i]=v;
        }
        hp1=h1;hp2=h2;phase=ph;rpm=end;output=goal;prev=z;next=a;
        up=Math.min(2,up+dt);down=Math.min(2,down+dt);
    }
}
