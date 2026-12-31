package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;
import java.util.*;

/** 잘림 · 겹침 (12-23 layout check): names, units and values that ran into each other keep a gap, at their longest values, in both languages. */
public final class OverlapTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final Map<String,float[]> at=new LinkedHashMap<String,float[]>();static final List<float[]> all=new ArrayList<float[]>(),rungs=new ArrayList<float[]>();
    static void draw(Telemetry m,int s,int look,boolean media){
        if(look>=0)PitRenderer.look(s,look);PitRenderer p=new PitRenderer();boolean sym=s>ClusterPicker.F1;p.setSymmetric(sym);p.setPage(sym?ClusterPicker.page(s):0);
        at.clear();all.clear();rungs.clear();p.draw(new Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()),800,480,s==ClusterPicker.F1,m,5000,0,media,null);
    }
    static float[] box(String s){float[] b=at.get(s);check(b!=null,"drawn: "+s+" in "+at.keySet());return b;}
    /** Clear space from a text to the nearest one right of it on its row (a value is drawn digit by digit). */
    static void gap(String l,float px){float[] a=box(l);float near=1e9f;
        for(float[] b:all)if(b!=a&&Math.abs(b[2]-a[2])<16&&b[0]>a[0]+1&&b[0]<near)near=b[0];
        check(near<1e9f&&a[1]+px<=near,l+" ends "+a[1]+", the next starts "+near);}
    /** Whether the number (10 tall, from its baseline up) comes within r of a point. */
    static boolean hit(float[] b,float x,float y,float r){float dx=Math.max(0,Math.max(b[0]-x,x-b[1])),dy=Math.max(0,Math.max(b[2]-10-y,y-b[2]));return dx*dx+dy*dy<r*r;}
    public static void main(String[] a){
        Canvas.textHook=(s,b)->{float[] k=b.clone();at.put(s,k);all.add(k);if(s.matches("[+-]0[.][2468]"))rungs.add(k);};
        Telemetry m=new Telemetry();long t=5000;
        float[][] v={{0,4000},{7,130},{8,4},{Telemetry.GEAR_SELECTOR,3},{9,100},{10,100},{Telemetry.THROTTLE_POS,100},{2,112},{Telemetry.BOOST,-1.2f},{Telemetry.INTAKE,68},{Telemetry.CLUTCH_ODD,188},{Telemetry.CLUTCH_EVEN,196}};
        for(float[] q:v)m.tm((int)q[0],q[1],true,t);
        int classic=PitRenderer.look(ClusterPicker.CLASSIC),analog=PitRenderer.look(ClusterPicker.ANALOG),tacho=PitRenderer.look(ClusterPicker.TACHO);
        for(String lang:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lang,lang);
            draw(m,ClusterPicker.F1,-1,true);String pedal=com.veloster.i18n.UiText.t("가속 · 스로틀");gap(pedal,5);check(box(pedal)[2]+17<436,"F1 미디어: the pedal bar (17 under its name) above the keys");}
        com.veloster.i18n.UiText.configure("ko","ko");
        for(int look:new int[]{1,4}){draw(m,ClusterPicker.TACHO,look,false);gap("bar",8);}
        // the scale's name in the dial's open bottom: under the hub, where the needle never points
        draw(m,ClusterPicker.CLASSIC,ClusterRenderer.CLASSIC_IDS[1],false);check(box("x1000 r/min")[2]>262+34,"순정: under the hub");
        draw(m,ClusterPicker.ANALOG,0,false);check(box("x1000 r/min")[2]>214,"클래식 다이얼: under the hub");
        draw(m,ClusterPicker.ANALOG,4,false);check(box("x1000 r/min")[2]>214,"레이스 다이얼: under the hub");
        // 레이스 과열: the badge (7 under its words) over the bar's name (9 tall; its still picture starts at y 52)
        m.tm(2,112,true,t);draw(m,ClusterPicker.ANALOG,4,false);check(box("H 과열")[2]-52+7+9<=box("냉각수")[2],"레이스 다이얼: the badge clear of 냉각수");
        for(int top:new int[]{4,6,8,10,12,14,16,18,20,24}){int st=PowerCluster.kNStep(top);check(top%st==0&&top/st>=4&&top/st<=7,"견인력: the axis to "+top+" by "+st);}
        // HUD: at any lean no ladder number on the bank pointer (157 from 400,270) or on the G marker's ring
        for(int i=-20;i<=20;i+=2)for(int j=-6;j<=6;j+=3){float la=i*.05f,lo=j*.1f;Telemetry g=new Telemetry();g.tm(11,la,true,t);g.tm(12,lo,true,t);draw(g,13,-1,false);
            float px=400+157*(float)Math.sin(la*.55),py=270-157*(float)Math.cos(la*.55);
            for(float[] q:rungs)check(!hit(q,px,py,8)&&!hit(q,400+la*130,270+lo*130,9),"HUD: a ladder number at "+q[0]+","+q[2]+" on a marker, "+la+" / "+lo+" G");}
        // 에코 배기구 (12-25): the guide's pill (20 over its line, 8 under) on no other words: it hid the won a minute at the panel's foot
        boolean coins=EcoCluster.coins,hint=EcoCluster.hintDone;
        for(boolean pipe:new boolean[]{true,false}){EcoCluster.coins=pipe;EcoCluster.hintDone=false;draw(m,ClusterPicker.ECO,-1,false);float[] g=box(pipe?"누르면 페트병 보기":"누르면 배기구 보기");
            for(float[] b:all)check(b==g||b[0]>=218||b[1]<=36||b[2]<=g[2]-20||b[2]-b[3]*.72f>=g[2]+8,"에코 "+(pipe?"배기구":"페트병")+": the guide on "+Arrays.toString(b));}
        EcoCluster.coins=coins;EcoCluster.hintDone=hint;
        // 정비 상태 (12-25): the codes' answer beside the lamp's
        final String[] n=new String[2];int tab=PitRenderer.look(ClusterPicker.MAINT);MaintItems.Store kept=MaintenanceCluster.store;
        MaintenanceCluster.store=new MaintItems.Store(){@Override public String get(String k){return k.equals(MaintenanceCluster.DTC_COUNT)?n[0]:k.equals(MaintenanceCluster.DTC_UNREAD)?n[1]:"";}@Override public void put(String k,String v){}};
        // the last ones: kept by an earlier build, which did not say what it could not read
        for(String[] q:new String[][]{{"0","0","코드 없음"},{"2","0","개"},{"0","2","읽은 제어기에는 없음 · 2곳 읽지 못함"},{"2","2","개 · 2곳 읽지 못함"},{"","","조회 기록 없음"},{"0","","조회 기록 없음"},{"3","","조회 기록 없음"}}){n[0]=q[0];n[1]=q[1];MaintenanceCluster.stale=true;draw(m,ClusterPicker.MAINT,2,false);
            check(at.keySet().stream().anyMatch(k->k.endsWith(q[2])),"정비 상태: "+q[0]+" / "+q[1]+" in "+at.keySet());}
        // ECU 번호: on the 시험 cars too, marked 시험 (12-29); not on a 기록만 car nor a hybrid (other units), and the cards left stay on their places
        for(String car:new String[]{"pd_kr","ad_kr","adpe_kr","js_kr","lffl_kr","ig_kr","ig19_kr","os_kr","tlfl_kr","qx_kr","tm_kr","vf_kr","nc18_kr","lfflhev_kr","aehev_kr","ighev_kr","jsn_kr"}){CarModel.use(car);MaintenanceCluster.stale=true;draw(m,ClusterPicker.MAINT,2,false);
            check(at.keySet().stream().anyMatch(k->k.endsWith(car.equals("pd_kr")?"ECU 번호":"ECU 번호 · 시험"))!=(car.equals("jsn_kr")||car.contains("hev"))&&at.keySet().stream().anyMatch(k->k.endsWith("주유 · 연료 품질")),"정비 상태 on "+car+": "+at.keySet());}
        CarModel.use("pd_kr");
        MaintenanceCluster.store=kept;MaintenanceCluster.stale=true;PitRenderer.look(ClusterPicker.MAINT,tab);
        for(float[] r:Tiles.RECTS[Tiles.RETRO])check(r[0]>=12&&r[2]<=788,"레트로's cells inside its panels' edges");
        PitRenderer.look(ClusterPicker.CLASSIC,classic);PitRenderer.look(ClusterPicker.ANALOG,analog);PitRenderer.look(ClusterPicker.TACHO,tacho);Canvas.textHook=null;
        System.out.println("PASS OverlapTest");
    }
}
