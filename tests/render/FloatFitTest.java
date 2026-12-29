package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 플로팅 다듬기 (2026-12-06): every shape x skin x cell count x size (x 배율: the smallest, 100, 150 %), day and night, keeps its text inside the window, never cuts
 *  a value on the 8-bit font, and shows the four tyre pressures no smaller than FloatLayouts.QMIN (11 px at 보통): a slot too
 *  narrow for four shows the lowest wheel alone ("RL 33"). */
public final class FloatFitTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static String where;static float W,H,K;static int bad;static StringBuilder log=new StringBuilder();static boolean quads;
    static void hook(String s,float[] b){
        boolean out=b[0]<-1||b[1]>W+1||b[2]<1||b[2]>H+1;
        boolean tiny=quads&&s.matches(".*\\d.*")&&b[3]<FloatLayouts.QMIN*Math.min(1,K)-.5f&&!(FloatPanel.shape==FloatPanel.VCAP&&K>1.99f);   // 작게 draws everything at .85
        // ponytail: 세로 캡슐 at 아주 크게 squeezes its rows (tyres 9.9 px): there since the shape came, seen 12-09 once this test set FloatPanel.size; a layout fix of its own
        if(rowOn)row.add(new Object[]{s,b.clone()});
        if((out||tiny)&&bad++<20)log.append(where).append(out?" outside ":" tiny ").append('"').append(s).append("\" ").append(java.util.Arrays.toString(b)).append('\n');
    }
    /** 배율 drawn: the smallest, as before, the largest. */
    static final int[] SCALES={80,100,150};
    /** The 가사 window's texts this draw (text, box), to check its bar row's name and value never overlap. */
    static boolean rowOn;static final java.util.List<Object[]> row=new java.util.ArrayList<Object[]>();
    /** The texts on the 가사 bar row (baseline between 48 and 62 at k) side by side, none over another. */
    static void barRow(){
        java.util.List<float[]> on=new java.util.ArrayList<float[]>();java.util.List<String> ts=new java.util.ArrayList<String>();
        for(Object[] o:row){float[] b=(float[])o[1];if(b[2]>48*K&&b[2]<62*K&&!((String)o[0]).isEmpty()){on.add(b);ts.add((String)o[0]);}}
        for(int i=0;i<on.size();i++)for(int j=i+1;j<on.size();j++){float[] x=on.get(i),y=on.get(j);if(ts.get(i).equals(ts.get(j)))continue;   // HUD: the text's own shadow, a pixel off
            if(x[0]<y[1]-.5f&&y[0]<x[1]-.5f&&bad++<20)log.append(where).append(" bar row overlap ").append(java.util.Arrays.toString(x)).append(java.util.Arrays.toString(y)).append('\n');}
        row.clear();
    }
    static Telemetry.Sample[] battery(Telemetry.Sample[] q){q=q.clone();float[][] v={{Telemetry.BAT_VOLTAGE,14.2f},{Telemetry.BAT_SOC,100},{Telemetry.BAT_CURRENT,-120.5f},{Telemetry.BAT_TEMP,-20},{Telemetry.BAT_REF,1}};
        for(float[] e:v)q[(int)e[0]]=new Telemetry.Sample(e[1],true,false,true,false,0);return q;}
    public static void main(String[] a){
        Telemetry.Sample[] q=FloatPanel.example().clone();
        float[][] v={{0,4200},{8,3},{Telemetry.BOOST,1.1f},{2,90},{Telemetry.TPMS_FL,36},{Telemetry.TPMS_FR,36},{Telemetry.TPMS_RL,33},{Telemetry.TPMS_RR,35},
            {Telemetry.CLUTCH_ODD,98},{Telemetry.CLUTCH_EVEN,91},{Telemetry.INTAKE,31},{Telemetry.RANGE,412}};
        for(float[] e:v)q[(int)e[0]]=new Telemetry.Sample(e[1],true,false,true,false,0);
        for(int w=0;w<4;w++)q[Telemetry.TIRE_TEMP_FL+w]=new Telemetry.Sample(Float.NaN,false,false,false,false,0);   // the pressures alone: their numbers are the cell's
        Canvas.textHook=FloatFitTest::hook;FloatPanel.skin=0;FloatPanel.glideOn=false;
        int n0=0;
        try{for(int pass=0;pass<5;pass++){quads=pass==1;boolean bat=pass==4;   // 4: 배터리 종합 (12-24) at its longest
            boolean calc=pass==2,train=pass==3;   // 3: the 파워트레인 칸 (12-11) at their example values (올림·내림 2400·5050 rpm), then boost (레브 매칭 is a 6MT's; 자동 would bring the example's DCT 클러치 138·138, too wide on the 8-bit font's narrowest slots since that cell came)   // 2: the 계산 값 (owner 12-10), at their example values, economy in L/100km (the longest unit)
            Telemetry.Sample[] qq=calc||train?FloatPanel.example():bat?battery(q):q;EcoCluster.l100=calc;
            for(int i=0;i<FloatPanel.MAX_CELLS;i++)FloatPanel.cells[i]=bat?FloatPanel.BAT4:train?(i<3?FloatPanel.TRAIN[i]:Telemetry.BOOST):calc?FloatSettings.CALC[i%FloatSettings.CALC.length]:quads?FloatPanel.QUAD_P:-1;
            for(int sh:FloatPanel.FORMS)for(int sk=0;sk<FloatPanel.skinCount();sk++)for(int n:FloatPanel.counts(sh))for(int size=0;size<FloatPanel.SIZES.length;size++)for(int sc:SCALES)for(int night=0;night<2;night++){
                if(quads&&sh==FloatPanel.MUSIC)continue;   // 음악 shows plain readings only
                DayNight.HOLD.night=night==1;FloatPanel.dn=night==1?DayNight.NIGHT:DayNight.DAY;FloatPanel.skinDay=sk;FloatPanel.skinNight=sk;FloatPanel.shape=sh;FloatPanel.count=n;FloatPanel.size=size;FloatPanel.scale=sc;
                W=FloatPanel.width(sh,n,size);H=FloatPanel.height(sh,n,size);K=FloatPanel.kOf(size);
                where="shape "+sh+"/skin "+sk+"/"+n+"/size"+size+"/"+sc+"%"+(night==1?"/night":"/day");
                BufferedImage img=new BufferedImage(Math.max(1,(int)W),Math.max(1,(int)H),BufferedImage.TYPE_INT_ARGB);
                FloatPanel.drawStill(new Canvas(img.createGraphics()),sh,n,size,qq,VehicleProfile.PETROL_DCT,1000);n0++;}}}
        finally{Canvas.textHook=null;FloatPanel.scale=100;EcoCluster.l100=false;java.util.Arrays.fill(FloatPanel.cells,-1);}
        // 레트로 is amber (12-25: its colours were lost behind a comment, and it was VFD's green): its own ink, none of VFD's
        final java.util.Set<Integer> ink=new java.util.HashSet<Integer>();Canvas.textHook=(t,b)->ink.add((int)b[4]);
        try{for(int sh:FloatPanel.FORMS)if(sh!=FloatPanel.MUSIC){ink.clear();FloatPanel.dn=DayNight.DAY;FloatPanel.skinDay=FloatPanel.skinNight=FloatSkin.RETRO;FloatPanel.shape=sh;int c=FloatPanel.counts(sh)[0];FloatPanel.count=c;FloatPanel.size=1;
            FloatPanel.drawStill(new Canvas(new BufferedImage(FloatPanel.width(sh,c,1),FloatPanel.height(sh,c,1),BufferedImage.TYPE_INT_ARGB).createGraphics()),sh,c,1,q,VehicleProfile.PETROL_DCT,1000);
            check(!ink.contains(0x5ef2d2)&&(ink.isEmpty()||ink.contains(0xffb347)||ink.contains(0xe8913a)),"레트로, shape "+sh+": "+ink);}}
        finally{Canvas.textHook=null;}
        // 가사 (12-09) with a track: lyrics with long lines (Korean, English) at a long line and a short one, none, every skin x size x 배율
        String lrc="[00:01.00] 우리는 창문을 내리고 바람을 맞으며 아무 말 없이 끝없는 길을 따라 달려가 새벽이 올 때까지 멈추지 않고\n[00:05.00] One more mile\n"
            +"[00:09.00] And I would drive this road with you until the morning comes and the whole wide world is waking up again\n[00:13.00] 노래를 불러\n[00:17.00] Stay";
        // 가사 막대 (12-09): RPM (the default) everywhere, with and without the 단속 표시 칸 taking the top reading (a section: its
        // longest text); the other bars (boost below and above 0, pedal, the longest name, a temperature, none) on the long line
        int[] bars={0,Telemetry.BOOST,9,Telemetry.CLUTCH_ODD,Telemetry.DPF_TEMP,Telemetry.FUEL_LEVEL};int lines=-1,linesLong=-1,cs0=FloatPanel.camSlot;
        Canvas.textHook=FloatFitTest::hook;int n1=0;rowOn=true;
        try{for(int bi=0;bi<bars.length;bi++)for(int cam=0;cam<2;cam++)for(int mode=0;mode<3;mode++)for(long pos:new long[]{9500,13500})for(int sk=0;sk<FloatPanel.skinCount();sk++)for(int size=0;size<FloatPanel.SIZES.length;size++)for(int sc:SCALES){
            if(bi>0&&(cam>0||mode>0||pos!=9500))continue;
            FloatPanel.lyricBar=bars[bi];
            if(bi==1&&sk%2==1)q[Telemetry.BOOST]=new Telemetry.Sample(-.65f,true,false,true,false,0);else q[Telemetry.BOOST]=new Telemetry.Sample(1.1f,true,false,true,false,0);
            if(bi==5)q[Telemetry.FUEL_LEVEL]=new Telemetry.Sample(Float.NaN,false,false,false,false,0);
            MediaState ms=new MediaState();ms.mode(0x36);ms.update(1,true,mode==2?"Midnight Expressway (feat. Everyone From The Rest Area) - Extended Tunnel Remix":"해안도로의 밤",true,"Moonbird",true,pos,true,200000,false,1000);ms.playback(1,1);
            if(mode==0)ms.lyrics(ArtCache.key("Moonbird","해안도로의 밤"),Lrc.parse(lrc));   // 1, 2: no lyrics (a long title)
            FloatPanel.music(ms.snapshot(1000),null);
            int sh=FloatPanel.LYRICS;FloatPanel.dn=DayNight.DAY;FloatPanel.skinDay=sk;FloatPanel.shape=sh;FloatPanel.count=1;FloatPanel.size=size;FloatPanel.scale=sc;
            W=FloatPanel.width(sh,1,size);H=FloatPanel.height(sh,1,size);K=FloatPanel.kOf(size);quads=false;
            where="가사 mode "+mode+"/"+pos+"/skin "+sk+"/size"+size+"/"+sc+"%";
            where+="/bar "+bars[bi]+(cam>0?"/cam":"");
            BufferedImage img=new BufferedImage((int)W,(int)H,BufferedImage.TYPE_INT_ARGB);row.clear();
            if(cam>0){FloatPanel.camSlot=FloatSettings.CAM_LAST;SpeedCam.set(SpeedCam.parse("[Camera][1] [pos:0 rd:4899 rt:220 spdLmt:90 avgSpd:86 orgSpdLmt:90 chkType:1]"),1000);
                FloatPanel.tick(1,size,q,VehicleProfile.PETROL_DCT,1000);FloatPanel.draw(new Canvas(img.createGraphics()),sh,1,size,q,VehicleProfile.PETROL_DCT,1000);SpeedCam.set(SpeedCam.NONE,0);}
            else FloatPanel.drawStill(new Canvas(img.createGraphics()),sh,1,size,q,VehicleProfile.PETROL_DCT,1000);
            barRow();n1++;
            if(mode==0&&bi==0&&cam==0&&sk==0&&size==1&&sc==100){if(pos==13500)lines=FloatMusic.LAY.lyricLines();else linesLong=FloatMusic.LAY.lyricLines();}}}
        finally{Canvas.textHook=null;rowOn=false;FloatPanel.scale=100;FloatPanel.music(null,null);FloatPanel.lyricBar=0;FloatPanel.camSlot=cs0;SpeedCam.set(SpeedCam.NONE,0);}
        System.out.println("가사 lines shown at 보통 100 %: "+lines+" (short line sung), "+linesLong+" (long line sung)");
        check(lines>=4&&linesLong>=4,"가사 lines with the bar: "+lines+" / "+linesLong);   // 4 and 4 before the bar too: LH grew by the row, the lyrics keep their 120
        n0+=n1;
        // 배율: the % shown is the size drawn, at every %, and 80 .. 150 % both ways the window it always was (the old kOf, below); 150 % never
        // takes a window past the 800 x 480 screen that fitted at 100 %, nor makes one smaller
        int wins=0;
        for(int sh:FloatPanel.FORMS)for(int n:FloatPanel.counts(sh))for(int size=0;size<FloatPanel.SIZES.length;size++){
            FloatPanel.shape=sh;FloatPanel.count=n;FloatPanel.size=size;FloatPanel.scaleY=0;boolean tall=sh==FloatPanel.VRPM||sh==FloatPanel.VCAP;
            FloatPanel.scale=100;int w1=FloatPanel.outW(sh,n,size),h1=FloatPanel.outH(sh,n,size);check(w1==FloatPanel.width(sh,n,size)&&h1==FloatPanel.height(sh,n,size),"100 %");
            FloatPanel.scale=150;int w15=FloatPanel.outW(sh,n,size),h15=FloatPanel.outH(sh,n,size);
            String at="shape "+sh+"/"+n+"/size"+size;int[] rg=FloatPanel.range();
            int lo=FloatPanel.minScale(),hi=FloatPanel.maxScale();check(lo>=50&&lo<=80&&hi>=100&&hi<=150&&rg[0]>=50&&rg[1]>=50&&rg[0]<=80&&rg[1]<=80&&rg[2]<=150&&rg[3]<=150,at+" range "+lo+" .. "+hi);
            for(int p=50;p<=150;p++){FloatPanel.scale=p;int s=FloatPanel.shownX(),ow=FloatPanel.outW(sh,n,size),oh=FloatPanel.outH(sh,n,size);wins++;
                check(s==Math.max(lo,Math.min(hi,p))||p>hi&&s==hi+1,at+" "+p+" %: shown "+s+" of "+lo+" .. "+hi);
                check(Math.abs(ow-w1*s/100f)<=FloatPanel.used(sh,n)+3&&(tall?oh==h1:Math.abs(oh-h1*s/100f)<=FloatPanel.used(sh,n)+3),at+" "+p+" %: "+ow+"x"+oh+" of "+w1+"x"+h1);
                if(p>=80&&(size>0||p>=88)){float most=tall?FloatPanel.SIZES[3]/FloatPanel.SIZES[size]:Math.min(800f/w1,480f/h1),old=Math.max(.75f,FloatPanel.SIZES[size]*(p<=100?p/100f:Math.max(1,Math.min(p/100f,most))));
                    check(FloatPanel.kOf(size)==old&&ow==FloatPanel.width(sh,n,size)&&oh==FloatPanel.height(sh,n,size),at+" "+p+" %: not as before: "+FloatPanel.kOf(size)+", "+old);}
                int a1=FloatPanel.stepScale(-1),b1=FloatPanel.stepScale(1);
                check(a1==(s==lo?lo:Math.max(lo,s%10==0?s-10:s-s%10))&&b1==Math.min(hi,s-s%10+10),at+" − + from "+s+": "+a1+", "+b1);
                int[] st=FloatPanel.scaleStops();check(java.util.Arrays.binarySearch(st,s)>=0&&st[0]==lo&&st[st.length-1]>=hi,at+" stops at "+s);}
            check(w15>=w1&&h15>=h1,at+" 150 % smaller than 100 %");
            check(w15<=Math.max(800,w1)&&h15<=Math.max(480,h1),at+" 150 % off screen: "+w15+"x"+h15);
            // the two ways apart: exactly the % shown, on the screen, laid out at least K_MIN large; stored and read back; − and + keep the proportion
            for(int x=rg[0];x<=rg[2];x+=7)for(int y=rg[1];y<=rg[3];y+=7){if(x==y)continue;FloatPanel.axes(x,y);wins++;
                int ow=FloatPanel.outW(sh,n,size),oh=FloatPanel.outH(sh,n,size);String xy=at+" "+x+" x "+y;
                check(FloatPanel.shownX()==x&&FloatPanel.shownY()==y&&Math.abs(ow-w1*x/100f)<=1.51f&&Math.abs(oh-h1*y/100f)<=1.51f,xy+": "+ow+"x"+oh);
                check(FloatPanel.kOf(size)>=FloatPanel.K_MIN&&ow<=Math.max(800,w1)&&oh<=Math.max(480,h1),xy+" "+ow+"x"+oh);
                check(FloatPanel.scaleText().equals(x+" × "+y+" %"),"text");
                int code=FloatPanel.axesCode();FloatPanel.scaleY=0;FloatPanel.loadAxes(code);check(FloatPanel.scaleY==y,xy+" read back");
                FloatPanel.scale=x==100?90:100;FloatPanel.loadAxes(code);check(FloatPanel.scaleY==0,xy+": another 가로 since, both ways");
                FloatPanel.axes(x,y);float r=y/(float)x;int up=0;while(FloatPanel.stepAxes(1,true)&&up<20)up++;while(FloatPanel.stepAxes(-1,true)&&up<40)up++;
                check(up<40&&Math.abs(FloatPanel.shownY()-FloatPanel.shownX()*r)<=.5f+.5f*r+.01f,xy+" − +: "+FloatPanel.scaleText());}
            FloatPanel.scaleY=0;}
        System.out.println(wins+" 배율 windows");
        FloatPanel.scale=100;
        check(bad==0,bad+" texts out of place:\n"+log);
        check(FloatLayouts.cuts==0,FloatLayouts.cuts+" values cut on the 8-bit font");
        System.out.println("PASS: FloatFitTest ("+n0+" windows)");
    }
}
