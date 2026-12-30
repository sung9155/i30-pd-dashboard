// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/** 차로 보조 해제음: the four sounds are, sample for sample, the ones the owner listened to and picked from (2026-12-30), and the app's
 *  other chimes are untouched. By the numbers only, never played. */
public final class LaneOffSoundTest {
    static int checks;
    static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
    static final int RATE=Chimes.RATE;
    /** SHA-256 (first 16 digits) of the samples as 16-bit little endian, as in a WAV. */
    static String sum(short[] p)throws Exception{byte[] b=new byte[p.length*2];for(int i=0;i<p.length;i++){b[2*i]=(byte)p[i];b[2*i+1]=(byte)(p[i]>>8);}
        return String.format("%064x",new java.math.BigInteger(1,java.security.MessageDigest.getInstance("SHA-256").digest(b))).substring(0,16);}
    /** 과속 차임 6, DPF 재생 알림 2: alone, then beside the engine sound. */
    static final String[] OTHERS={"f4ddce321d2ebd6a","a00bc36df0ee0bd7","09cc4d36c8773de1","6efe7a3804f60e09","fc0667ab87e75c19","f25104885b758a68","998bedb7682b85f5","cf16b6f0c91da123",
        "bc7cb3b3c4e91354","a264d58957500301","ecfab2a2a35b2d45","ba4ea177dbc0ae89","a96347460576375f","fea2aac0aff29d99","17ec410596db6f25","b0008075a2a4672a"};
    /** The picked page's low_1.wav .. low_4.wav. */
    static final String[] PICKED={"b2a52bc80546ec61","7841029c1c79b642","efaac96041bcb31e","a41492885d7a16ee"};
    public static void main(String[] a)throws Exception{
        int n=LaneOff.NAMES.length;check(n==4&&LaneOff.NAMES[0].equals("둥근 두 음"),"the owner's pick first");
        check(LaneOff.FIRST==SpeedChime.NAMES.length+2&&LaneOff.FIRST+n==Chimes.SOUNDS.length&&Chimes.MS.length==Chimes.SOUNDS.length,"their places in the table, after the speed's and the DPF's");
        for(int k=0;k<LaneOff.FIRST*2;k++)check(sum(Chimes.pcm(k%LaneOff.FIRST,k>=LaneOff.FIRST)).equals(OTHERS[k]),"chime "+k+" as it was");
        for(int k=0;k<n;k++){short[] p=Chimes.pcm(LaneOff.FIRST+k,false);String s=LaneOff.NAMES[k];
            check(sum(p).equals(PICKED[k]),s+": the samples the owner heard");
            int max=0;for(short x:p)max=Math.max(max,Math.abs(x));check(max>=26000&&max<=26300,s+" peak "+max);
            double[][] h=Chimes.SOUNDS[LaneOff.FIRST+k];double first=h[0][3],last=h[1][1]==3?h[1][4]:h[1][3];check(first<466&&last<first,s+" is low and falls: "+first+" -> "+last);
            short[] mix=Chimes.pcm(LaneOff.FIRST+k,true);check(Math.abs(mix.length/(double)EngineSynth.RATE-(p.length/(double)RATE-.06))<.01,s+" the same beside the engine sound");}
        System.out.println("PASS LaneOffSoundTest "+checks+" checks");
    }
}
