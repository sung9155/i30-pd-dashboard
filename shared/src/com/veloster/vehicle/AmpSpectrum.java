package com.veloster.vehicle;

/** Only the dedicated playback sessions (the Veloster N JSN numbers, from upstream e06f4977; unchecked on the PD: a wrong
 *  number just shows no bars). Never attach to the global mix (session 0) or the microphone. */
final class AmpSpectrum {
    static final int BANDS=32,BLUETOOTH=13;
    static int session(String source){
        return "USB".equals(source)?11:"Bluetooth".equals(source)?BLUETOOTH:"iPod".equals(source)?15:0;
    }
    final int session;
    final boolean asPlayed;   // the capture asks for the playing level (카세트's music needles), else the default
    /** 카세트 · 카오디오 (from upstream e3adaba9 · 11dfd9ee): read more often (AmpCapture.DECK_MS), a full bar down in 96 ms, its cap held
     *  100 ms and down in 180. N앰프 keeps its own times. */
    final boolean deck;
    private static final float DECK_FALL=1/96f,DECK_CAP_FALL=1/180f;
    volatile float fall=1;
    private final float[] bars=new float[BANDS],peaks=new float[BANDS];
    private final long[] hold=new long[BANDS];
    private final int[] edge=new int[BANDS+1];
    private int length,rate;
    /** The waveform kept: 304 of the capture's samples (a wide picture); copy() thins it to the caller's length. */
    static final int SAMPLES=304;
    private final float[] trace=new float[SAMPLES];
    // The level needles of 카세트 (from upstream 5c06d2ac): dB against the capture's range over the whole buffer, not a
    // calibrated level nor two channels. The labels are the bands' real middles: made when the capture format changes.
    private float rmsDb,peakDb,instantDb;
    static final int HOLD_MS=100;
    private long peakUntil;
    private String[] labels;
    private void updateLabels(){
        String[] next=new String[7];
        for(int i=0;i<next.length;i++){
            int k=i*5,hz=Math.round((edge[k]+edge[k+1]-1)*.5f*rate/length);
            next[i]=hz<1000?Integer.toString(hz):hz>=10000?Math.round(hz/1000f)+"k":Math.round(hz/100f)/10f+"k";
        }
        labels=next;
    }
    private static float db(double amplitude){return amplitude>0?(float)(20*Math.log10(amplitude)):Float.NEGATIVE_INFINITY;}
    /** 카세트: the bands, their peaks and {RMS, peak} dB; the band labels, or null with no fresh signal. */
    synchronized String[] copyDeck(float[] levels,float[] caps,float[] db,long now){
        if(stamp<0||now-stamp>300)return null;
        System.arraycopy(bars,0,levels,0,BANDS);
        System.arraycopy(peaks,0,caps,0,BANDS);
        db[0]=hasWave?rmsDb:Float.NaN;
        db[1]=hasWave?now<peakUntil?peakDb:instantDb:Float.NaN;   // the hold ends on time even when the next capture is late
        return labels;
    }
    private boolean hasWave;
    private long stamp=-1;
    AmpSpectrum(int id){this(id,false,false);}
    AmpSpectrum(int id,boolean asPlayed){this(id,asPlayed,true);}
    AmpSpectrum(int id,boolean asPlayed,boolean deck){session=id;this.asPlayed=asPlayed;this.deck=deck;}

    // Visualizer stores DC and Nyquist in bytes 0 and 1, then signed real/imaginary pairs.
    synchronized void accept(byte[] fft,byte[] wave,int hz,long now){
        if(hz<8000||fft==null||fft.length<128){stamp=-1;return;}
        if(length!=fft.length||rate!=hz){
            length=fft.length;rate=hz;stamp=-1;
            int stop=Math.max(BANDS+1,Math.min(length/2,Math.round(18000f*length/hz)));
            edge[0]=1;
            for(int i=1;i<=BANDS;i++){
                int bin=(int)Math.round(Math.pow(stop,i/(double)BANDS));
                edge[i]=Math.min(stop-BANDS+i,Math.max(edge[i-1]+1,bin));
            }
            updateLabels();
        }
        boolean reset=stamp<0||now-stamp>300;
        long dt=reset?0:Math.max(0,now-stamp);
        stamp=now;
        hasWave=wave!=null&&wave.length>=128;
        if(hasWave){
            for(int j=0;j<SAMPLES;j++)trace[j]=((wave[j*wave.length/SAMPLES]&255)-128)/128f;
            int sum=0,peak=0;
            for(int j=0;j<wave.length;j++){int v=(wave[j]&255)-128;peak=Math.max(peak,Math.abs(v));sum+=v*v;}
            rmsDb=db(Math.sqrt(sum/(double)wave.length)/128);
            instantDb=db(peak/128f);
            if(reset||now>=peakUntil||instantDb>=peakDb){peakDb=instantDb;peakUntil=now+HOLD_MS;}
        }else peakUntil=0;
        float drop=deck?dt*DECK_FALL:dt*.0028f*fall;
        for(int i=0;i<BANDS;i++){
            int power=0;
            for(int k=edge[i];k<edge[i+1];k++){
                int re=fft[2*k],im=fft[2*k+1];
                power=Math.max(power,re*re+im*im);
            }
            float level=power==0?0:Math.min(1,(float)(Math.log1p(power)/9.7));
            bars[i]=reset?level:Math.max(level,bars[i]-drop);
            if(reset||bars[i]>=peaks[i]){peaks[i]=bars[i];hold[i]=now+(deck?100:230);}
            else if(now>=hold[i])peaks[i]=Math.max(bars[i],peaks[i]-(deck?Math.min(dt,now-hold[i])*DECK_CAP_FALL:dt*.0018f*fall));
        }
    }
    synchronized int copy(float[] levels,float[] caps,float[] samples,long now){
        if(stamp<0||now-stamp>300)return 0;
        System.arraycopy(bars,0,levels,0,BANDS);
        System.arraycopy(peaks,0,caps,0,BANDS);
        if(hasWave)for(int j=0;j<samples.length;j++)samples[j]=trace[j*SAMPLES/samples.length];
        else java.util.Arrays.fill(samples,0);
        return rate;
    }
}
