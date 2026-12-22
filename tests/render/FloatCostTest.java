package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.awt.image.BufferedImage;

/** 플로팅 한 장 그리기 비용 (2026-12-10). 실차 12-09 FLOAT 줄: 세로 캡슐(shape=19 n=6 size=1, 낮 화이트)이 한 번 그리기 9~16 ms.
 *  세로 캡슐만 위쪽에 부스트 다이얼이 있고, 4.2 하드웨어 캔버스는 시작 · 각도가 새로운 drawArc마다 호를 CPU에서 텍스처로 굽는다
 *  (모양 캐시 1 MB, 이 크기 호 약 CACHE개). 0.5도 간격이면 움직이는 값이 거의 매번 새 호였다 → KeyPath.dialArc(가장자리 1 px 안의
 *  간격, 34 px 다이얼은 1.5도). 주행처럼 값이 바뀌는 프레임(33 ms마다 그림, 값은 81 ms마다)을 그리며 프레임당 그리기 호출 · drawText ·
 *  measureText · 글자 크기 수와, LRU 모양 캐시로 흉내 낸 호 굽기 횟수를 센다.
 *  고치기 전 → 후 (세로 캡슐 화이트, 3000장 ≈ 100초): 호 모양 294 → 99종, 굽기 957 → 74번 (프레임의 31.9 → 2.5 %).
 *  measureText 15 → 0.2/장 (NumText가 마침표 · 부호 너비를, NumText.Memo가 이름 · 단위 32개를 기억).
 *  -Dcost.all=true: 세로 캡슐 · 세로 띠 RPM · 카드 x 모든 스킨 300장씩 수치만 찍음. */
public final class FloatCostTest {
    static int texts,arcCalls,bakes;static final java.util.Set<Float> sizes=new java.util.HashSet<Float>();static final java.util.Set<String> arcs=new java.util.HashSet<String>();
    /** hwui's shape cache (1 MB on 4.2) holds about this many dial arcs of this size; a miss bakes the arc on the UI thread and uploads it. */
    static final int CACHE=150;
    static final java.util.LinkedHashMap<String,Boolean> lru=new java.util.LinkedHashMap<String,Boolean>(256,.75f,true){protected boolean removeEldestEntry(java.util.Map.Entry<String,Boolean> e){return size()>CACHE;}};
    /** 세로 캡슐 at the owner's day skin (화이트), 3000 frames: arcs baked in at most this share of frames. */
    static final float BAKE_MAX=.10f;
    /** ... and measureText a frame at most this (was 15 before the width caches). */
    static final float MEASURE_MAX=3;static float measured;
    public static void main(String[] a){
        FloatPanel.skin=0;FloatPanel.size=1;FloatPanel.scale=100;FloatPanel.layerOn=true;FloatPanel.glideOn=true;
        if(Boolean.getBoolean("cost.all")){
            for(int sh:new int[]{FloatPanel.VCAP,FloatPanel.VRPM,FloatPanel.CARD})for(int sk=0;sk<FloatPanel.skinCount();sk++)System.out.println(run(sh,sk,300));
            return;}
        float share=bakes(run(FloatPanel.VCAP,FloatSkin.WHITE,3000));
        if(share>BAKE_MAX)throw new AssertionError("세로 캡슐: arcs baked in "+share*100+" % of frames (at most "+BAKE_MAX*100+")");
        if(measured>MEASURE_MAX)throw new AssertionError("세로 캡슐: measureText "+measured+" a frame (at most "+MEASURE_MAX+")");
        // 가사 모양 (2026-12-10): FloatMusic.fit / width kept, was 8.4 (short title) and 14.4 (long) measureText a frame
        String lrc="[00:01.00] 우리는 창문을 내리고 바람을 맞으며 아무 말 없이 끝없는 길을 따라 달려가\n[00:05.00] One more mile\n[00:09.00] And I would drive this road with you until the morning comes\n[00:13.00] 노래를 불러\n[00:17.00] Stay";
        for(String title:new String[]{"해안도로의 밤","Midnight Expressway (feat. Everyone From The Rest Area) - Extended Tunnel Remix"}){
            MediaState ms=new MediaState();ms.mode(0x36);ms.update(1,true,title,true,"Moonbird",true,9500,true,200000,false,1000);ms.playback(1,1);
            ms.lyrics(ArtCache.key("Moonbird",title),Lrc.parse(lrc));FloatPanel.music(ms.snapshot(1000),null);
            System.out.println(run(FloatPanel.LYRICS,FloatSkin.WHITE,1000));
            if(measured>MEASURE_MAX)throw new AssertionError("가사 ("+title+"): measureText "+measured+" a frame (at most "+MEASURE_MAX+")");}
        System.out.println("PASS FloatCostTest");
    }
    private static float bakes(String line){System.out.println(line);return bakes/3000f;}
    /** Draws shape sh with skin sk for frames frames after 30 to warm up, as FloatService does; one line of counts per frame. */
    static String run(int sh,int sk,int frames){
        Telemetry.Sample[] q=FloatPanel.example().clone();
        FloatPanel.shape=sh;int n=sh==FloatPanel.VCAP?6:sh==FloatPanel.VRPM?7:sh==FloatPanel.LYRICS?1:4;FloatPanel.count=n;FloatPanel.skinDay=sk;FloatPanel.skinNight=sk;
        int w=FloatPanel.width(sh,n,1),h=FloatPanel.height(sh,n,1);
        Canvas c=new Canvas(new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB).createGraphics());
        Canvas.textHook=(s,b)->{texts++;sizes.add(Math.round(b[3]*100)/100f);};
        Canvas.arcHook=r->{arcCalls++;String key=java.util.Arrays.toString(r);arcs.add(key);if(lru.put(key,Boolean.TRUE)==null)bakes++;};lru.clear();
        long m0=0,o0=0;int builds0=FloatPanel.layerBuilds;long now=1_000_000;
        try{for(int f=0;f<frames+30;f++){now+=33;
            if(f%5==0||f%5==2){double t=f*0.033;   // a new hscan value about every 81 ms
                put(q,0,(float)(1800+1600*Math.sin(t*0.9)+300*Math.sin(t*3.1)));put(q,7,(float)(60+30*Math.sin(t*0.3)));
                put(q,Telemetry.BOOST,(float)(0.3+0.8*Math.sin(t*0.9)));put(q,9,(float)(30+28*Math.sin(t*1.3)));
                put(q,2,(float)(88+2*Math.sin(t*0.05)));put(q,Telemetry.INTAKE,(float)(31+3*Math.sin(t*0.1)));put(q,8,(float)(3+Math.round(Math.sin(t*0.2))));}
            if(f==30){texts=0;sizes.clear();arcs.clear();arcCalls=0;bakes=0;m0=Paint.measures;o0=Canvas.ops;}   // after the first layer and the caches warm up
            FloatPanel.tick(n,1,q,VehicleProfile.PETROL_DCT,now);FloatPanel.draw(c,sh,n,1,q,VehicleProfile.PETROL_DCT,now);}}
        finally{Canvas.textHook=null;Canvas.arcHook=null;}
        return String.format(java.util.Locale.US,"shape %d skin %d, %d frames: draw calls %.1f/frame, drawText %.1f, measureText %.1f, text sizes %d, arcs %d (%d shapes, %d baked: %.1f %% of frames), layer builds %d",
            sh,sk,frames,(Canvas.ops-o0)/(float)frames,texts/(float)frames,(measured=(Paint.measures-m0)/(float)frames),sizes.size(),arcCalls,arcs.size(),bakes,bakes*100f/frames,FloatPanel.layerBuilds-builds0);
    }
    static void put(Telemetry.Sample[] q,int i,float v){q[i]=new Telemetry.Sample(v,true,true,true,false,0);}
}
