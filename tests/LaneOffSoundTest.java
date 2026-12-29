// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Base64;

/** 차로 보조 해제음: its sounds by the numbers (length, level, a falling pitch, apart from the app's other chimes), never played.
 *  -Dout=DIR also writes each as a WAV and index_one_file.html, a page with a play button per sound (nothing plays by itself). */
public final class LaneOffSoundTest {
    static int checks;
    static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
    static final int RATE=Chimes.RATE;
    /** The strongest frequency from..to s, 150-5000 Hz (a DFT every 5 Hz). */
    static double peak(short[] p,double from,double to){int a=(int)(from*RATE),b=Math.min(p.length,(int)(to*RATE));double best=0,at=0;
        for(double f=150;f<5000;f+=5){double re=0,im=0;for(int i=a;i<b;i++){double w=.5-.5*Math.cos(2*Math.PI*(i-a)/(b-a));re+=w*p[i]*Math.cos(2*Math.PI*f*i/RATE);im+=w*p[i]*Math.sin(2*Math.PI*f*i/RATE);}double m=re*re+im*im;if(m>best){best=m;at=f;}}
        return at;}
    static double rms(short[] p,int a,int b){double s=0;for(int i=a;i<b;i++)s+=(double)p[i]*p[i];return Math.sqrt(s/Math.max(1,b-a))/32767;}
    static byte[] wav(short[] p)throws Exception{ByteArrayOutputStream o=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(o);int n=p.length*2;
        d.writeBytes("RIFF");le(d,36+n,4);d.writeBytes("WAVEfmt ");le(d,16,4);le(d,1,2);le(d,1,2);le(d,RATE,4);le(d,RATE*2,4);le(d,2,2);le(d,16,2);d.writeBytes("data");le(d,n,4);for(short s:p)le(d,s,2);return o.toByteArray();}
    static void le(DataOutputStream d,int v,int n)throws Exception{for(int i=0;i<n;i++)d.write(v>>8*i);}
    /** The start of its last note, s (after the 60 ms lead). */
    static final double[] LAST={.19,.28,.40,.23,.26};
    static final String[] FEEL={"두 음이 한 번 내려감","세 음이 차례로 내려감","힘이 빠지듯 음높이가 떨어짐","낮은 소리가 두 번, 둘째가 살짝 처짐","부드러운 종이 높은 데서 낮은 데로"};
    public static void main(String[] a)throws Exception{
        int n=LaneOff.NAMES.length;check(n==5&&LaneOff.FIRST+n==Chimes.SOUNDS.length&&Chimes.MS.length==Chimes.SOUNDS.length&&LaneOff.FIRST>=SpeedChime.NAMES.length+2,"their places in the table, after the speed's and the DPF's");
        StringBuilder rows=new StringBuilder();String dir=System.getProperty("out");
        for(int k=0;k<n;k++){short[] p=Chimes.pcm(LaneOff.FIRST+k,false);String s=LaneOff.NAMES[k];int lead=Math.round(RATE*.06f);
            int max=0;for(short x:p)max=Math.max(max,Math.abs(x));double len=(p.length-lead)/(double)RATE;int end=p.length;while(end>0&&Math.abs(p[end-1])<max/100)end--;
            double first=peak(p,.06,.06+(k==2?.12:.13)),last=peak(p,.06+LAST[k],.06+LAST[k]+.18),r=rms(p,lead,end);
            check(len>=.4&&len<=1.0,s+" length "+len);check(max>=26000&&max<=26300,s+" peak "+max);check(r>.1,s+" level "+r);
            check(p[0]==0&&Math.abs(p[p.length-1])<40,s+" starts and ends in silence");for(int i=1;i<p.length;i++)check(Math.abs(p[i]-p[i-1])<20000,s+" no click");
            check(last<first*.96,s+" falls: "+first+" -> "+last);check(first<1700&&last>=400,s+" where a cabin lets it through: "+first+", "+last);
            for(int o=0;o<LaneOff.FIRST;o++){short[] q=Chimes.pcm(o,false);double qf=peak(q,.06,.19);
                check(Math.abs(qf/first-1)>.06||Math.abs(peak(q,.06+LAST[k],.06+LAST[k]+.18)/last-1)>.06,s+" is not the chime "+o);}
            short[] mix=Chimes.pcm(LaneOff.FIRST+k,true);check(Math.abs(mix.length/(double)EngineSynth.RATE-len)<.01,s+" the same beside the engine sound");
            System.out.printf("%s: %.2f s (heard %.2f), peak %d, rms %.3f, %.0f -> %.0f Hz%n",s,len,(end-lead)/(double)RATE,max,r,first,last);
            if(dir!=null){byte[] w=wav(p);new File(dir).mkdirs();Files.write(new File(dir,"lane_off_"+(k+1)+".wav").toPath(),w);
                StringBuilder line=new StringBuilder();for(int x=0;x<300;x++){int m=0;for(int i=x*p.length/300;i<(x+1)*p.length/300;i++)m=Math.max(m,Math.abs(p[i]));line.append("M").append(x).append(" ").append(30-m*28/32767).append("V").append(30+m*28/32767);}
                rows.append("<li><button data-k=\"").append(k).append("\">▶ 듣기</button><div><b>").append(k+1).append(". ").append(s).append("</b><p>").append(FEEL[k]).append(" · ").append(String.format("%.2f초 · %.0f → %.0f Hz",len,first,last))
                    .append("</p></div><svg viewBox=\"0 0 300 60\"><path d=\"").append(line).append("\"/></svg><audio preload=\"none\" src=\"data:audio/wav;base64,").append(Base64.getEncoder().encodeToString(w)).append("\"></audio></li>\n");}
        }
        if(dir!=null)Files.write(new File(dir,"index_one_file.html").toPath(),("<!doctype html><html lang=\"ko\"><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\"><title>차로 보조 해제음 고르기</title><style>"
            +"body{margin:0;background:#0b0d0e;color:#eef2f3;font:17px/1.5 'Pretendard','Malgun Gothic',sans-serif}main{max-width:820px;margin:auto;padding:32px 20px}h1{font-size:26px;margin:0 0 4px}p{margin:0;color:#9aa5a9;font-size:15px}"
            +"ul{list-style:none;padding:0;margin:24px 0}li{display:flex;gap:18px;align-items:center;padding:16px 0;border-top:1px solid #23292c}li div{flex:1}button{font:inherit;min-width:104px;height:52px;border:0;border-radius:10px;background:#7fa9ba;color:#0b0d0e;font-weight:700}button:focus-visible{outline:3px solid #fff}"
            +"svg{width:220px;height:48px}path{stroke:#7fa9ba;fill:none}label{display:flex;gap:12px;align-items:center}@media(max-width:620px){svg{display:none}}</style><main><h1>차로 보조 해제음 고르기</h1><p>단추를 눌러야 소리가 납니다. 고른 번호를 알려 주세요.</p><ul>\n"+rows
            +"</ul><label>크기 <input id=v type=range min=0 max=100 value=50></label></main><script>var a=[].slice.call(document.querySelectorAll('audio')),v=document.getElementById('v');"
            +"document.querySelectorAll('button').forEach(function(b){b.onclick=function(){a.forEach(function(x){x.pause()});var x=a[b.dataset.k];x.volume=v.value/100;x.currentTime=0;x.play()}});</script></html>").getBytes("UTF-8"));
        System.out.println("PASS LaneOffSoundTest "+checks+" checks");
    }
}
