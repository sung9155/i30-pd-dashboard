package com.veloster.vehicle;

import java.awt.image.BufferedImage;

/** 길안내 0 m · 목적지 구간 (owner 2026-12-18): the race page's header chip, band and big view from Tbt as the car reads
 *  it. A 0 m the reader did not hold says "0 m" with its arrow (not "—"), and the band is down; on the way to the
 *  destination without a turn the chip shows (the pin, what is left, the arrival), without a route (time type 3) not. */
public final class NaviChipTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final Telemetry MODEL=new Telemetry();static final long NOW=1_000_000;
    static String dump(String type,String dist,String sub,String min,int timeType){
        return String.join("\n","Navigation Cluster:","  TBT SubInfo:","    distance      = "+sub+" METER","    minutes       = "+min,"    time type     = "+timeType,"",
            "  TBT Info:","    Display Type  = "+type,"    Direction     = 90.0","    Distance      = "+dist,"");}
    static BufferedImage page(String dump,boolean big){
        Tbt.set(Tbt.NONE,NOW-60_000);if(dump!=null)Tbt.set(Tbt.parse(dump),NOW);
        PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(PitRenderer.PAGE_RACE);r.tbtBig=big;
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        r.draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,MODEL,NOW,0,false,null);return img;}
    static boolean same(BufferedImage a,BufferedImage b,int l,int t,int r,int bt){
        for(int y=t;y<bt;y++)for(int x=l;x<r;x++)if(a.getRGB(x,y)!=b.getRGB(x,y))return false;return true;}
    static boolean chipSame(BufferedImage a,BufferedImage b){return same(a,b,150,4,800,50);}   // the header past the clock: the tabs give way to a chip
    static boolean bandSame(BufferedImage a,BufferedImage b){return same(a,b,18,56,782,108);}
    public static void main(String[] a){
        Theme.select("n");com.veloster.i18n.UiText.configure("ko","ko");
        BufferedImage none=page(null,false);
        BufferedImage zero=page(dump("TURN","0.0 METER","11.4","41",1),false),noDist=page(dump("TURN","65535.15 unknown scale(0x0f)","11.4","41",1),false),
            m20=page(dump("TURN","20.0 METER","11.4","41",1),false);
        check(!chipSame(zero,none)&&!chipSame(zero,noDist)&&!chipSame(zero,m20),"0 m: the chip says 0 m (not —, not 20 m)");
        check(!bandSame(zero,none)&&bandSame(noDist,none),"0 m: the band is down (no distance: not)");
        BufferedImage dest=page(dump("DIRECTION TO DESTINATION","0.0 METER","11.4","41",1),false),noRoute=page(dump("DIRECTION TO DESTINATION","0.0 METER","11.4","255",3),false);
        check(!chipSame(dest,none),"on the way to the destination: the chip");
        check(chipSame(noRoute,none),"no route (time type 3): no chip");
        check(bandSame(dest,none),"on the way to the destination: no band (the chip only)");
        BufferedImage bigDest=page(dump("DIRECTION TO DESTINATION","0.0 METER","11.4","41",1),true),bigTurn=page(dump("TURN","300.0 METER","11.4","41",1),true);
        check(!same(bigDest,bigTurn,100,120,780,420),"the big view: the pin and what is left, not a turn");
        // '—' 이유 (owner 12-19): not in the header any more (설정 → 진단 → 연결 상태): with guidance or without, the chip is the same
        BufferedImage turn=page(dump("TURN","300.0 METER","11.4","41",1),false);
        ObdSchedule.deadAt=1;BufferedImage turnWhy=page(dump("TURN","300.0 METER","11.4","41",1),false),noneWhy=page(null,false);ObdSchedule.deadAt=0;
        check(chipSame(turnWhy,turn),"a reason during guidance: the chip as it was");
        check(chipSame(noneWhy,none),"a reason without guidance: no chip");
        Tbt.set(Tbt.NONE,NOW-60_000);com.veloster.i18n.UiText.configure("auto","en");
        System.out.println("PASS NaviChipTest 9 checks");
    }
}
