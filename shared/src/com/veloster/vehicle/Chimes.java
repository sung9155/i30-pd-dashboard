// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/** The chimes ShiftBeep.playChime plays, made from numbers once each: 과속 차임, DPF 재생 알림, 차로 보조 해제음. No Android: host-tested (LaneOffSoundTest). */
final class Chimes {
    private Chimes(){}
    static final int RATE=22050;   // ShiftBeep's own track
    /** 과속 차임 sounds, in SpeedChime.NAMES order: per sound its length (ms) and hits. A hit is {at ms, kind, noise, ...}:
     *  kind 0 a struck bell, then partials Hz, amplitude, decay ms; kind 1 a square beep, then Hz, ms;
     *  kind 2 the bell with a soft 6 ms attack. The last two are DPF 재생 알림 (DpfChime.START_SOUND, END_SOUND: owner 12-22, "낮고 묵직하게"), not in the 차임 소리 list. AE86 and GR86 were
     *  measured from a comparison video (AE86: 킨 2,560 Hz, 콘 2,233 Hz 0.37 s later, a 6,050 Hz plate ring and a short
     *  7,590 / 6,960 Hz click; GR86: three 2,221 Hz beeps 0.12 s apart); the rest the owner picked from a sample page. */
    static final int[] MS={1000,340,1600,1800,700,300,1300,1300, 700,850,700,600,1000};
    static final double[][][] SOUNDS={
        {{0,0,.15, 2560,1,110, 6051,.9,260, 7588,.5,18, 6963,.35,25},{370,0,.12, 2233,1,100, 6051,.3,260, 7588,.35,18}},   // AE86 킨콘
        {{0,1,0,2221,80},{120,1,0,2221,80},{240,1,0,2221,80}},                                                          // GR86 삐삐삐
        {{0,0,.25, 2093,.5,700, 4186,.18,350, 6279,.12,180, 8791,.1,90}},                                                // 기계식 종
        {{0,0,0, 1319,.55,900, 3640,.22,300, 7123,.10,120}},                                                            // 딩
        {{0,0,0, 2637,.55,260, 6118,.2,120},{180,0,0, 2637,.55,260, 6118,.2,120}},                                      // 유리 톡톡
        {{0,1,0,2000,90},{160,1,0,2000,90}},                                                                            // 전자 부저
        {{0,2,0, 392,1,168, 784,.45,91, 1176,.18,49},{140,2,0, 587,1,360, 1174,.45,195, 1761,.18,105}},                  // DPF 시작: 낮은 두 음, 솔 → 레 (USB를 끼우는 느낌)
        {{0,2,0, 587,1,168, 1174,.45,91, 1761,.18,49},{140,2,0, 392,1,360, 784,.45,195, 1176,.18,105}},                  // DPF 끝: 레 → 솔 (빼는 느낌)
        // 차로 보조 해제음 (LaneOff.NAMES, from LaneOff.FIRST; made for it 2026-12-30, LaneOffSoundTest writes the sample page). kind 3: a glide,
        // then from Hz, to Hz, ms: loudness and pitch run down together
        {{0,2,0, 1047,1,150, 2094,.4,90, 3141,.15,50},{190,2,0, 698,1,260, 1396,.5,170, 2094,.2,90}},                      // 내림 두 음: 도 → 파
        {{0,2,0, 1319,.9,110, 2638,.3,60},{140,2,0, 988,.95,120, 1976,.35,70},{280,2,0, 659,1,280, 1318,.5,180, 1977,.2,90}},   // 내림 세 음: 미 → 시 → 미
        {{0,3,0, 1150,300,640}},                                                                                         // 힘 빠짐
        {{0,2,0, 494,1,90, 988,.7,70, 1482,.4,45},{230,2,0, 466,1,170, 932,.7,120, 1398,.4,70}},                          // 낮게 두 번: 반음 처지는 둘째
        {{0,2,0, 1568,.8,240, 2447,.3,150, 3300,.15,80},{260,2,0, 1175,1,360, 1834,.35,220, 2470,.15,110}}};              // 종소리 내림: 솔 → 레
    private static final short[][] PCM=new short[SOUNDS.length*2][];
    static synchronized short[] pcm(int sound,boolean mix){
        int slot=sound*2+(mix?1:0);if(PCM[slot]!=null)return PCM[slot];
        int rate=mix?EngineSynth.RATE:RATE,lead=mix?0:Math.round(rate*0.06f),n=lead+rate*MS[sound]/1000;double[] w=new double[n];
        java.util.Random r=new java.util.Random(7);
        for(double[] h:SOUNDS[sound]){int start=lead+(int)Math.round(rate*h[0]/1000);
            for(int i=start;i<n;i++){double tm=(i-start)/(double)rate,ms=tm*1000,v=0;
                if(h[1]==1){double dur=h[4];if(ms<dur){double q=0;for(int k=1;k<=7;k+=2)q+=Math.sin(2*Math.PI*h[3]*k*tm)/k;v=.4*q*Math.min(1,Math.min(ms/4,(dur-ms)/4));}}
                else if(h[1]==3){double T=h[5];if(ms<T){double k=Math.log(h[4]/h[3]),ph=2*Math.PI*h[3]*T/1000/k*(Math.exp(k*ms/T)-1);
                    v=(Math.sin(ph)+.5*Math.sin(2*ph)+.25*Math.sin(3*ph))*Math.min(1,ms/8)*Math.pow(1-ms/T,.8);}}
                else{for(int p=3;p+2<h.length;p+=3)if(h[p]<rate*.45)v+=h[p+1]*Math.exp(-ms/h[p+2])*Math.sin(2*Math.PI*h[p]*tm);
                    v*=Math.min(1,h[1]==2?ms/6:ms);if(h[2]>0&&ms<2)v+=h[2]*(r.nextDouble()*2-1)*(1-ms/2);}   // struck: a 1 ms attack and a click
                w[i]+=v;}}
        double peak=1e-9;for(double x:w)peak=Math.max(peak,Math.abs(x));
        int fade=Math.round(rate*0.03f);short[] out=new short[n];
        for(int i=0;i<n;i++){double g=Math.min(1,(n-1-i)/(double)fade);out[i]=(short)Math.round(w[i]/peak*.8*g*32767);}
        return PCM[slot]=out;
    }
}
