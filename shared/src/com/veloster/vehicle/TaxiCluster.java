package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.Calendar;
import java.util.Locale;

/**
 * Taxi meter: seven-segment fare in the theme's accent, lamps, the classic running horse in an LED window, and a receipt. The fare is
 * TaxiFare on the table of the area where the trip started (TaxiZones from the GPS, TaxiTariff), with that area's
 * out-of-area surcharge once the car is in another 시·군 (a metropolitan city, 세종 and 제주 are one area each). Without a
 * GPS fix it keeps the last area's table (Seoul before any). The trip starts when the car moves or with the 운행 시작
 * button, and ends with the 운행 종료 button (the same button, labelled by state); it keeps counting while another
 * page is up (tick runs every frame). The right panel is
 * the car radio (now playing) until a trip ends; then it is that trip's receipt until tapped or the next trip starts.
 */
final class TaxiCluster extends ClusterKit {
    // Meter LEDs in the theme's accent (user choice 2026-11-03): the fare, horse and bar; the distance and time cells and
    // the radio too. Unlit segments and the window tints are the accent scaled toward black (opaque, no blending).
    private int RED,RED_OFF,AMB,AMB_OFF,WIN_BG,WIN_EDGE,LBL,HINT,WON,HORSE_BG,CELL_BG,ALBL,ALT,RADIO_BG,RADIO_EDGE,ledFor;
    private static int dim(int c,float f){return 0xff000000|(int)(((c>>16)&255)*f)<<16|(int)(((c>>8)&255)*f)<<8|(int)((c&255)*f);}
    private void leds(){
        int a=Theme.current().accent;
        if(a==ledFor)return;
        ledFor=a;recycle(horseBmp);   // the dot horse's stamps carry the LED colour
        RED=a;RED_OFF=dim(a,0.17f);WIN_BG=dim(a,0.03f);WIN_EDGE=dim(a,0.23f);LBL=dim(a,0.55f);HINT=dim(a,0.64f);WON=a;HORSE_BG=dim(a,0.07f);
        AMB=a;AMB_OFF=dim(a,0.15f);CELL_BG=dim(a,0.03f);ALBL=dim(a,0.55f);ALT=dim(a,0.78f);RADIO_BG=dim(a,0.07f);RADIO_EDGE=dim(a,0.23f);
    }
    private boolean hired;
    private final TaxiFare fare=new TaxiFare();
    { fare.start(0); }   // the idle meter shows the base fare
    /** Hour of day, read once a second (the surcharge and its lamp). */
    private int hour=-1;private long hourAt;
    /** The last trip ended with the 빈차 button: show its receipt instead of the radio. */
    private boolean ended;
    /** Ended while still moving: the next trip waits for a stop (3 km/h or less) so the receipt stays up. */
    private boolean waitStop;
    private float km,slowSec,tripSec;
    private long last;
    /** 모습 (owner 12-14): 0 점 말 (the beach-video gallop, as before 12-14), 1 Pro-1 (TaxiHorse); pit_vehicle_ui "taxi_look".
     *  The old 1 · 2 · 3 (기계식 · LED · 카드형, dropped 12-13) are read as 0 once (VehicleDash.lookLoad, taxi_look_v2). */
    static final String[] NAMES={"기본","Pro-1"};static final int COUNT=NAMES.length;static int style;
    static int validStyle(int s){return s>=0&&s<COUNT?s:0;}
    private long bannerUntil;
    @Override boolean lookStep(int dir){if(lookArmed(this,now))style=stepped(validStyle(style),dir,COUNT);bannerUntil=now+1800;return true;}   // driving: two taps (M2)
    private int frame;
    private long frameAt;
    private float stride;   // gallop phase in frames
    /**
     * One gallop stride (10 frames, 0.4 s at 25 fps) traced from a video of a horse running on a beach: the dark
     * silhouette above the waterline, lined up on the torso and averaged into 48x28 cells (lit when 38 % covered).
     * Row-major bits, 4 per hex digit.
     */
    private static final String[] STRIDE={
        "00000000000000000000200000000007fc0000000007fc000000000ffc000000001ffc000000007ffc000001e0fffe000003ffff9e0003dfffff8f0007ffffff86000fffffff00003fcfffff00003f07ffff80000003ffff00000003cfff00000001c1ff00000001c01f80000003c003c0000006c001e0000006e001200000023003200000021806300000020c0c10000003060018000001820018000000c0000000000080000000",
        "00000000000000000000000000000001f8000000000ffc000000000ffc000000001ffe000000007ffe000000c0fffe000007ffffde00079fffff8f000fffffff03001fffffff00003f1fffff00003e0fffff00000007ffff000000078fff0000000783ff0000000f800f8000001d8003800000198001c0000011c000c0000010c000c00000104000e00000102000b000001030009800000c18008c00000c08000400001000000000",
        "00000000000000000000000000000000f80000000007fc000000001ffc000000000ffe000000007ffe000000807fff000007f1ffff00077fffffc7800fffffff83001fffffff80003c1fffff00003c1fffff0000301fffff0000001f1ffe0000000e07fe0000001c001e00000038001f00000070000b800000700009c00000e00008c00003b000086000001000083000001000081800001800080c00000c000c0e00000800000000",
        "00000000000000000000000000000000f80000000003f8000000001ffc000000000ffe000000003ffe000001c03fff00000ffdffff0003ffffffc7800fffffff81801fffffff80003c1fffff0000301fffff0000001ffffe0000001f9ffe0000003e07fe00000038007e00000060007e000000600066000003c000630000018000418000008000c1800000800080c000008000804000008000806000008000c03000000000000000",
        "00000000000000000000000000000000fc0000000001fc000000001ffe000000000ffe000000001fff000003f07fff80001fffffef8003ffffffc38007ffffff80001fffffff80003c1fffff0000381fffff0000001ffffe0000001fdffe0000003e03fe00000030007c00000070007c0000006000cc000000e0018c0000008001840000018003040000070002060000000006020000000004020000000004020000000002000000",
        "00000000000000000000380000000000f80000000001fc000000000ffe000000001ffe000000001fff000003f87fff80001fffffc38003ffffffc18007ffffff80000fffffff80003e1fffff0000001fffff0000001ffffe0000001fcffe0000003c01fc00000078007c0000006800700000004c0060000000c800e00000039000e00000038001a0000000000620000000001c200000000000200000000000200000000000000000",
        "00000000000000000000780000000000fc0000000003fc000000000ffe000000000fff000000e01fff800003feffef80000fffffc18001bfffffc00003ffffff80000fffffff80001f8fffff0000100fffff0000000fffff0000003fe3fe0000003f00fe0000003200780000002100f80000002080f00000002080f00000006180a0000000c10fe00000008001000000000001000000000003000000000001000000000000000000",
        "00000000300000000000780000000001fc0000000007fe0000000007fe000000000fff000001f83fff800003ffffe780000fffffc18001ffffffc00003ffffff800007ffffff80001fcfffff80000f07ffff80000007ffff0000001ff1fe0000001dc07c00000019807c00000008c07c00000008604c0000000c30cc0000000c11fc0000001831e0000000000200000000000600000000000c000000000008000000000008000000",
        "00000000f00000000003f80000000007fc0000000007fe000000000ffe000000001ffe000001f87fff000007ffffc700000fffffc30001bfffffc00003ffffff800003ffffff80000fe7ffff80001f03ffff80000203ffff00000003b3ff00000003307f000000073033800000033031c0000001b03040000000d830800000004fb10000000067ef0000000062000000000003000000000001000000000000000000000000000000",
        "00000000f00000000003f80000000007fc000000001ffc000000001ffe000000001ffe000001e07fff000007ffffcf00000fffffc38003ffffff830003ffffff800007ffffff80000fefffff80001e07ffff80001c01ffff00000001e7ff00000000e07fc0000000e01de0000001e00e70000000c00230000000e00630000000703c200000007838200000002c006000000014004000000018000000000008000000000000000000"
    };
    private static boolean[][] horse(){
        boolean[][] f=new boolean[STRIDE.length][48*28];
        for(int k=0;k<STRIDE.length;k++)for(int i=0;i<48*28;i++)f[k][i]=(Character.digit(STRIDE[k].charAt(i>>2),16)>>(3-(i&3))&1)!=0;
        return f;
    }
    /** Gallop frames on a 48x28 dot grid (STRIDE), decoded once. */
    private static final boolean[][] HORSE=horse();
    /** The same frames as small bitmaps, painted on first use (one stamp per frame instead of ~250 squares). */
    private final Bitmap[] horseBmp=new Bitmap[HORSE.length];
    /** Pro-1 말 (TaxiHorse, from upstream 09c83c9c): vector poses, nothing cached per colour. */
    private final TaxiHorse horse=new TaxiHorse();
    @Override void trim(){super.trim();recycle(horseBmp);horse.reset();bannerUntil=0;artRound=recycle(artRound);artFor=null;}

    /** The table in use: the trip's, or while vacant the one where the car is. */
    private TaxiTariff tariff=TaxiTariff.of("서울");
    /** Area (TaxiZones) the car was last placed in, and the one the trip started in (-1: none yet). */
    private int zone=-1,startZone=-1;
    /** In another area than the trip's start, after FLIP agreeing seconds (the borders are simplified to 200 m). */
    private boolean outside;
    private int flip;
    private static final int FLIP=3;
    private float sur(){return tariff.surcharge(hour,outside);}
    /** 설정 → 화면 옵션 → 택시 미터 바로 시작 (taxi_launch, off by default; upstream 89edaab9): the first trip starts when the
     *  dashboard opens, parked too; later trips on departure as before. launch(): VehicleDash, once per app start. */
    static volatile boolean launchStart;private static volatile boolean launchDue;
    static void launch(){if(launchStart)launchDue=true;}   // hour -1: not read yet, no night surcharge
    /** Once a second: where the car is, and whether that is out of the trip's area. */
    private void place(){
        if(!GpsFix.fresh())return;
        int z=TaxiZones.at(GpsFix.lat,GpsFix.lon);
        if(z<0)return;   // at sea or abroad: keep what was known
        zone=z;
        if(!hired){
            TaxiTariff t=TaxiTariff.of(TaxiZones.tariff(z));
            if(t!=tariff&&!ended){tariff=t;fare.start(t,sur());}   // the idle meter shows this area's base fare
            return;
        }
        if(startZone<0)startZone=z;   // started before the first fix: this is the trip's area
        boolean o=z!=startZone;
        if(o==outside)flip=0;else if(++flip>=FLIP){outside=o;flip=0;}
    }
    @Override protected void tick(){
        if(remote)return;   // a phone: the head unit's numbers only (restore)
        float v=s[7].valid?s[7].value:Float.NaN;   // the car's own speed: the fare distance is not GPS-calibrated
        long dt=last==0?0:now-last;last=now;
        if(hour<0||now-hourAt>=1000){hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);hourAt=now;place();}
        if(held!=null){   // the kept trip: read and judged first, the drive meanwhile counted after
            int k=keep.decide(System.currentTimeMillis(),now);
            if(k==TaxiKeep.WAIT){held.add(new float[]{v,dt});return;}
            if(k==TaxiKeep.RESUME){put(keep.meter);startZone=keep.startZone;flip=0;launchDue=false;}
            java.util.List<float[]> h=held;held=null;for(float[] d:h)step(d[0],(long)d[1]);
        }
        step(v,dt);kept(false);
    }
    private void step(float v,long dt){
        float sur=sur();
        if(waitStop&&!Float.isNaN(v)&&v<=3)waitStop=false;
        if(launchDue){launchDue=false;if(!hired&&!waitStop)startTrip(sur);}   // after the hour and the area are read
        if(!hired&&!waitStop&&!Float.isNaN(v)&&v>3)startTrip(sur);
        if(dt>0&&dt<2000&&hired&&!Float.isNaN(v)){km+=v*dt/3600000f;tripSec+=dt/1000f;if(v<=15)slowSec+=dt/1000f;fare.add(v,dt/1000f,sur);}
    }
    // ---- 운행 이어 가기 (TaxiKeep): the car's meter only; null on a phone and in the previews ----
    TaxiKeep keep;
    /** The ticks (km/h, ms) since the start while TaxiKeep still waits for its file or the clock; null once decided. */
    private java.util.List<float[]> held;
    /** What the file holds: 0 nothing, 1 a running trip, 2 a receipt, -1 not known (an old one to delete). */
    private int keptAs=-1;private long keptAt;
    void keep(TaxiKeep k){keep=k;held=new java.util.ArrayList<float[]>();}
    /** The file follows the meter: at every change, each EVERY_MS on a trip (its clock says when the unit went off), and when
     *  asked for at once (ACC off, the engine stopping: a receipt's clock too). Vacant: none. Main thread. */
    void kept(boolean atOnce){
        if(keep==null||held!=null)return;
        int as=hired?1:ended?2:0;
        if(as==keptAs&&(as==0||!atOnce&&(as==2||now-keptAt<TaxiKeep.EVERY_MS&&now>=keptAt)))return;
        keptAs=as;keptAt=now;if(as==0)keep.clear();else keep.save(System.currentTimeMillis(),startZone,line());
    }
    private void startTrip(float sur){
        if(zone>=0)tariff=TaxiTariff.of(TaxiZones.tariff(zone));
        startZone=GpsFix.fresh()?zone:-1;outside=false;flip=0;
        hired=true;ended=false;km=0;slowSec=0;tripSec=0;fare.start(tariff,sur());
    }
    /** The table's name line and its night · 시계외 line, made once per table and language (String.format every frame was
     *  a Formatter and its strings at each draw: ENGINE_UI_RULES 3-4). */
    private TaxiTariff wordsFor;private String wordsLang;private final String[] words=new String[2];
    private String[] words(){
        String l=com.veloster.i18n.UiText.language();
        if(tariff!=wordsFor||!l.equals(wordsLang)){wordsFor=tariff;wordsLang=l;String r=t(tariff.region);
            words[0]=tariff.borrowed?String.format(t("%s · 서울 요금"),r):String.format(t("%s 요금"),r);
            words[1]=String.format(Locale.US,t("심야 %s시 최대 %d%%"),tariff.nightHours(),tariff.nightMax())+" · "+(tariff.out>0?Fmt.f(t("시계외 %d%%"),tariff.out):t("시계외 없음"));}
        return words;
    }
    /** The table's name, borrowed (세종), out of area, or no GPS yet, for the meter's top line. */
    private String areaLabel(){
        String r=words()[0];
        if(hired&&outside)r+=" · "+t("시계외");
        if(!(remote?gpsSeen:GpsFix.any()))r+=" · "+t("GPS 없음");
        return r;
    }
    @Override protected void draw(Canvas c){
        leds();float v=v(7),sur=sur();style=validStyle(style);
        // 점 말: gallop phase by elapsed time, so frames step at the right rate between 50 ms redraws: 95 ms a frame (0.95 s a
        // stride) at a walk, down to the source video's 40 ms (0.4 s) from 60 km/h.
        if(style==0){if(hired&&!Float.isNaN(v)&&v>0.5f&&frameAt>0)stride+=Math.max(0,Math.min(500,now-frameAt))/Math.max(40f,100-v);   // time back (replay seek, clock set) made the frame negative: crash (12-16)
            stride%=HORSE.length;frameAt=now;frame=(int)stride;}
        int total=fare.total();

        lay();fill(c,0,52,800+Math.max(0,ex),480+ey,0xff14110e);
        round(c,14,60,mr,mb,14,0xff1d1d20);round(c,22,68,mr-8,mb-8,10,0xff0c0c0d);
        text(c,"KOREA DIGITAL TAXIMETER",34,88,12,0xff5d5d63,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        bold(c,areaLabel(),mr-20,88,12,hired&&outside?0xffffb020:0xff8a8a90,Paint.Align.RIGHT);
        // lamps
        String[] ln={t("빈차"),t("주행 / Taxi hired"),t("할증"),t("예약"),t("호출")};boolean[] on={!hired,hired,sur>0,false,false};int[] lc={0xffff3b2f,0xff2fe06a,0xffffb020,0xff3fa2ff,0xffff3b2f};
        for(int i=0;i<5;i++){float d=(mr-52)/5,x=34+i*d;round(c,x,98,x+d-10,128,5,on[i]?lc[i]:0xff1a1a1c);bold(c,ln[i],x+d/2-5,119,16,on[i]?0xff111111:0xff4a4a50,Paint.Align.CENTER);}
        // fare window: horse + fare
        round(c,34,140,mr-20,wb,8,WIN_BG);outline(c,34,140,mr-20,wb,8,1.5f,WIN_EDGE);
        bold(c,v>0.5f?t("요금 · 주행"):t("요금 · 정차"),46,162,13,LBL,Paint.Align.LEFT);
        c.save();if(phoneShape()){c.translate(hx,hy);c.scale(hk,hk);c.translate(-40,-168);}
        if(style==0){int hf=hired&&v>0.5f?frame:3;boolean[] dots=HORSE[hf];
            fill(c,44,174,154,240,HORSE_BG);   // ponytail: lit dots only (about 250 squares), no ghost grid: cheap in software
            if(horseBmp[hf]==null){Bitmap b=bitmap(108,63);Canvas bc=new Canvas(b);
                for(int y=0;y<28;y++)for(int x=0;x<48;x++)if(dots[y*48+x])fill(bc,x*2.25f,y*2.25f,1.8f+x*2.25f,1.8f+y*2.25f,RED);horseBmp[hf]=b;}
            blit(c,horseBmp[hf],0,0,108,63,46,176,154,239);}
        else{fill(c,40,168,160,256,HORSE_BG);
            horse.draw(c,hired,v,now,46,170,0.6f,RED,RED_OFF);}
        c.restore();
        String shown=String.valueOf(total);while(shown.length()<5)shown=" "+shown;
        seg7(c,shown,mr-70,fy,fh,RED,RED_OFF,false);
        fitText(c,t("원"),mr-28,fy+fh+2,22*fh/90,40,WON,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);   // "won" ran into the last digit
        boolean slowNow=!Float.isNaN(v)&&v<=15;
        text(c,waitStop?t("멈추면 다음 운행 준비"):!hired?t("움직이면 자동 시작 · 버튼으로 바로 시작"):slowNow?Fmt.f(t("시간 요금 · %d초당 100원"),tariff.stepS):Fmt.f(t("다음 100원까지 %.0f m"),Math.ceil(fare.toNext())),46,hintY,ey>0?14:12,HINT,Paint.Align.LEFT,Typeface.DEFAULT);
        fill(c,pl,pt,pr,pt+8,RED_OFF);fill(c,pl,pt,pl+(pr-pl)*fare.progress(),pt+8,RED);
        // distance / time / slow time
        String[] lab={t("주행 거리 km"),t("주행 시간"),t("저속 시간")};
        String[] val={Fmt.f("%.2f",km),mmss(tripSec),mmss(slowSec)};
        for(int i=0;i<3;i++){float d=(mr-48)/3;cell(c,34+i*d,ct,d-10,ch,lab[i],val[i]);}
        // one button, labelled by state: start (vacant), end (hired), or a note while an ended trip still rolls
        // A raised meter key: dark recess, shadow lip, face, a highlight along the top edge, and a lamp in the state's colour.
        key(c,34,kt,kr,kb,hired?t("운행 종료 · 버튼"):waitStop?t("정차 후 다음 운행"):t("운행 시작"),26,hired?KEY_RED:waitStop?KEY_GREY:KEY_GREEN,0);
        String night=words()[1];float ix=kr+14,iy=(kt+kb)/2;int dot=night.indexOf(" · ");
        boolean three=dot>0&&NumText.pieces()!=null&&width(night,NumText.least(infoZ,ix,iy,NumText.LEAST_DP),Typeface.DEFAULT)>infoW;   // the phone: too long for one line at a size to read
        fitText(c,Fmt.f(t("기본 %,d원 (%.1f km)"),tariff.base,tariff.baseM/1000f),ix,iy-(three?17:5),infoZ,infoW,0xff8a8a90,Paint.Align.LEFT,Typeface.DEFAULT);
        if(three)fitText(c,night.substring(dot+3),ix,iy+27,infoZ,infoW,0xff8a8a90,Paint.Align.LEFT,Typeface.DEFAULT);
        fitText(c,three?night.substring(0,dot):night,ix,iy+(three?5:19),infoZ,infoW,0xff8a8a90,Paint.Align.LEFT,Typeface.DEFAULT);   // English ran under the radio panel
        b=true;try{if(ended){float k=Math.min((b0-t0-8)/402,(r0-l0-2)/246);c.save();if(phoneShape()){round(c,l0,t0,r0,b0,14,0xff1d1d20);c.translate((l0+r0)/2,(t0+b0)/2);c.scale(k,k);c.translate(-661,-258);}receipt(c,total,v);c.restore();}else radio(c);}finally{b=false;}   // the right panel (음악 · 영수증) in B, the meter as before B (owner 12-19 item 366)
        lookDots(c,style,COUNT,476);lookBanner(c,NAMES[style],style,COUNT,bannerUntil);   // 모습: the halves (owner 12-14)
    }
    // ---- where things are: the car's places, or a phone page's (Shapes; ex: both panels wider; ey: the right panel under the meter, the fare as wide as it) ----
    private float mr,mb,wb,fy,fh,hx,hy,hk,hintY,pl,pr,pt,ct,ch,kt,kb,kr,infoZ,infoW,l0,t0,r0,b0;
    private static boolean phoneShape(){return ex!=0||ey!=0;}
    private void lay(){
        mr=522;mb=470;wb=290;fy=160;fh=90;hk=1;hintY=280;ct=302;ch=72;kt=386;kb=452;kr=268;infoZ=13;infoW=226;l0=538;t0=60;r0=786;b0=470;
        if(ey>0){float d=clamp((ey-439)*.35f,0,90);
            hx=374;hy=146;fy=244;fh=128;wb=388+.2f*d;hintY=194;ct=wb+12;ch=72+.4f*d;kt=ct+ch+12;kb=kt+66+.4f*d;mb=kb+18;kr=286;infoZ=14;l0=14;t0=mb+14;r0=522;b0=470+ey;}
        else if(ex>0){float w=ex*.6f;mr+=w;hx=40;hy=168;hk=1+ex*.0006f;fh=90+ex*.07f;fy=250-fh+ex*.025f;kr+=w*.45f;infoZ+=ex*.012f;l0+=w;r0+=ex;}
        if(phoneShape())infoW=mr-34-kr;
        pl=ey>0?46:mr-232;pr=ey>0?346:mr-32;pt=ey>0?210:wb-18;
    }
    /** One readout cell of the meter (주행 거리 · 시간 · 저속 시간): the tinted box, the label, the seven-segment value
     *  right-aligned. The phone's extra cells on its 택시 page draw this too (spare). */
    void cell(Canvas c,float x,float y,float w,float h,String label,String value){cell(c,x,y,w,h,label,value,12);}
    private void cell(Canvas c,float x,float y,float w,float h,String label,String value,float ls){
        leds();round(c,x,y,x+w,y+h,6,CELL_BG);text(c,label,x+10,y+18,ls,ALBL,Paint.Align.LEFT,Typeface.DEFAULT);
        float z=h-38,q=phoneShape()?Math.max(seg7W("00:00",z),seg7W(value,z)):0;if(q>w-20)z*=(w-20)/q;   // the three as tall as each other
        seg7(c,value,x+w-10,y+h-10-z,z,AMB,AMB_OFF,false);
    }
    /** A cell in the meter's frame (draw(): the bezel, its dark face), w x h: the phone's 택시 page extra values. */
    void spare(Canvas c,float w,float h,String label,String value,float least){
        float ls=Math.max(12,least);round(c,0,0,w,h,14,0xff1d1d20);round(c,5,5,w-5,h-5,10,0xff0c0c0d);float m=width(label,ls,Typeface.DEFAULT),room=w-40;
        cell(c,10,10,w-20,h-20,label,value,m>room?Math.max(9,ls*room/m):ls);   // a long label shrinks to the cell; least: the phone's caption floor
    }
    /** Taxi dash radio: the album art (B: round corners), title over two lines and artist in the middle of the room left,
     *  progress, and the play state with the source under it, in the meter's amber. Owner 12-19: the art shown, the two
     *  dead knobs gone, the screen filling the panel (small margins). No art: the text in the middle of the screen. */
    private void radio(Canvas c){
        // the meter's frame (draw(): 14 · 60 to 522 · 470, face 8 in): same top, bottom and calls, the right margin its left one (owner 12-19)
        leds();float l=l0,tp=t0,rr=r0,b=b0,sl=l+12,sr=rr-12,st=tp+12,sb=b-12,x0=sl+12,lw=sr-sl-24,mid=(l+rr)/2,yb=b-22;   // yb: the bottom line's baseline, on the 운행 시작 key's visible bottom (its lip, 448)
        round(c,l,tp,rr,b,14,0xff1d1d20);round(c,l+8,tp+8,rr-8,b-8,10,0xff0c0c0d);
        boolean has=music!=null&&music.title!=null&&!music.title.isEmpty();
        round(c,sl,st,sr,sb,6,RADIO_BG);outline(c,sl,st,sr,sb,6,1.5f,RADIO_EDGE);
        if(!has&&!phoneShape()){
            text(c,"CAR AUDIO",x0,st+24,12,0xff5d5d63,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
            bold(c,t("재생 중인 곡 없음"),mid,(st+sb)/2,17,ALBL,Paint.Align.CENTER);
            fitText(c,t("운행 마치면 영수증"),mid,yb,12,lw,0xff5a5a60,Paint.Align.CENTER,Typeface.DEFAULT);
            return;
        }
        float top=st+12,pb=yb-24;   // pb: the progress bar; times, play state and source under it
        boolean beside=ey>0&&b-tp<440;float side=beside?Math.min(sb-st-24,280):ey>0?Math.min(330,b-tp-158):ex>0?Math.min(250,ART+ex*.24f):ART,big=phoneShape()?26:22;
        if(beside){if(cover(c,x0,(st+sb-side)/2,side)){x0+=side+18;lw=sr-12-x0;mid=x0+lw/2;}}
        else if(cover(c,mid-side/2,top,side))top+=side;
        boolean playing=has&&music.playState==1;
        String title=has?music.title:t("재생 중인 곡 없음"),who=has?music.artist:t("운행 마치면 영수증");   // nothing playing on a phone page: the same places, a note for the art
        firm=true;String[] lines=wrap(title,big,lw);   // the title bold at a phone's size too (B's faces are light from 24 up)
        boolean artist=who!=null&&!who.isEmpty(),cut=lines[lines.length-1].endsWith("…")&&!title.endsWith("…");   // does not fit two lines: scroll it on one instead of ending in …
        if(cut)lines=new String[]{title};
        float row=big+6,h=20+(lines.length-1)*row+(artist?26:0)+5,y=top+Math.max(0,(pb-10-top-h)/2)+20;   // the title's first line: the text block in the middle of the room left
        if(cut)marquee(c,title,x0,y,lw,big,AMB,Typeface.DEFAULT_BOLD,45);
        else for(int i=0;i<lines.length;i++)bold(c,lines[i],x0,y+i*row,big,has?AMB:ALT,Paint.Align.LEFT);
        firm=false;
        float ay=y+(lines.length-1)*row+26;
        if(!has&&NumText.pieces()!=null){float z=NumText.least(16,x0,ay,NumText.LEAST_DP);String[] ws=wrap(who,z,lw);for(int i=0;i<ws.length;i++)fitText(c,ws[i],x0,ay+i*(z+5),z,lw,ALT,Paint.Align.LEFT,Typeface.DEFAULT);}
        else if(!has)fitText(c,who,x0,ay,16,lw,ALT,Paint.Align.LEFT,Typeface.DEFAULT);   // a hint stands still
        else if(artist)marquee(c,who,x0,ay,lw,16,ALT,Typeface.DEFAULT,38);
        if(has&&music.hasProgress()){   // position and duration both known
            long pos=Math.min(music.durationMs,music.positionMs+(playing?music.timeAgeMs:0));
            float f=clamp(pos/(float)music.durationMs,0,1);
            fill(c,x0,pb,x0+lw,pb+4,AMB_OFF);fill(c,x0,pb,x0+lw*f,pb+4,AMB);
            mono(c,clock(pos),x0,pb+24,13,ALT,Paint.Align.LEFT);mono(c,clock(music.durationMs),x0+lw,pb+24,13,ALBL,Paint.Align.RIGHT);
        }
        String src=!has?"CAR AUDIO":music.source!=null&&music.source.length()>0?music.source:music.playState>=0?(playing?t("재생 중"):t("일시정지")):"";
        String state=!has||music.playState<0?"":playing?"▶ ":"❚❚ ";   // -1: the source never said; no mark
        if(state.length()+src.length()>0){if(beside)fitText(c,state+src,x0,st+30,14,lw,ALBL,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
            else fitText(c,state+src,mid,pb+24,12,lw-100,ALBL,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);}
    }
    /** The art's side (car px): ends above y 284 (84 + 196), where the phone's 택시 page (Pages.landRows) cuts the panel in two rows. */
    private static final int ART=196;
    /** The art cut square with round corners (B: Look.R_CARD), made once per picture: a frame only copies it 1:1
     *  (ENGINE_UI_RULES 3-4); twice as large on a phone, which draws it larger. */
    private Bitmap artRound,artFor;
    private final Paint artPaint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path artClip=new android.graphics.Path();
    private final android.graphics.RectF artDst=new android.graphics.RectF();
    private final android.graphics.Rect artSrc=new android.graphics.Rect();
    /** Draws the art at x, y (side square) and says true; without art a note in its place on a phone page (its panel is large), in the car false: text only. */
    private boolean cover(Canvas c,float x,float y,float side){
        Bitmap a=artwork;
        if(a==null||a.isRecycled()||a.getWidth()<=0||a.getHeight()<=0){if(!phoneShape())return false;
            round(c,x,y,x+side,y+side,Look.R_CARD*side/ART,AMB_OFF);bold(c,"♪",x+side/2,y+side*.68f,side*.5f,ALBL,Paint.Align.CENTER);return true;}
        int n=phone?2*ART:ART;float rad=Look.R_CARD*n/(float)ART;
        if(artRound==null||artRound.isRecycled()){artRound=bitmap(n,n);artFor=null;}
        if(a!=artFor){artFor=a;int w=a.getWidth(),h=a.getHeight(),sq=Math.min(w,h);
            artRound.eraseColor(0);Canvas bc=new Canvas(artRound);
            artDst.set(0,0,n,n);artClip.reset();artClip.addRoundRect(artDst,rad,rad,android.graphics.Path.Direction.CW);
            bc.clipPath(artClip);artSrc.set((w-sq)/2,(h-sq)/2,(w+sq)/2,(h+sq)/2);bc.drawBitmap(a,artSrc,artDst,artPaint);}
        if(n==side)c.drawBitmap(artRound,x,y,null);else{artDst.set(x,y,x+side,y+side);c.drawBitmap(artRound,null,artDst,artPaint);}
        return true;
    }
    /** Up to two lines that fit maxW at this size, breaking anywhere (titles may have no spaces); the rest becomes …. */
    private String[] wrap(String s,float size,float maxW){
        java.util.List<String> out=new java.util.ArrayList<String>();int i=0;
        while(i<s.length()&&out.size()<2){
            int j=i+1;while(j<s.length()&&width(s.substring(i,j+1),size,Typeface.DEFAULT_BOLD)<=maxW)j++;
            if(phoneShape()&&j<s.length()){int k=s.lastIndexOf(' ',j);if(k>i)j=k;}   // at a space, where the line has one
            String line=s.substring(i,j);
            if(out.size()==1&&j<s.length()){while(line.length()>1&&width(line+"…",size,Typeface.DEFAULT_BOLD)>maxW)line=line.substring(0,line.length()-1);line+="…";}
            out.add(line.trim());i=j;
        }
        return out.toArray(new String[0]);
    }
    private static String clock(long ms){long sec=Math.max(0,ms)/1000;return Fmt.f("%d:%02d",sec/60,sec%60);}
    private void receipt(Canvas c,int total,float v){
        float l=538,t=64,rr=784,b=444;
        fill(c,l+6,t+6,rr+4,b+6,0x80000000);fill(c,l,t,rr,b,0xfff1ede3);
        for(float x=l;x<rr;x+=12)fill(c,x,b,x+6,b+8,0xfff1ede3);
        int ink=0xff2a2724,soft=0xff7a756c;
        bold(c,t("영 수 증"),(l+rr)/2,t+30,18,0xff1d1b18,Paint.Align.CENTER);
        for(float x=l+16;x<rr-16;x+=6)fill(c,x,t+44,x+3,t+45,0xffbdb7aa);
        mono(c,t("거리  ")+Fmt.f("%.2f km",km),l+16,t+68,13,ink,Paint.Align.LEFT);
        mono(c,t("시간  ")+mmss(tripSec),l+16,t+88,13,ink,Paint.Align.LEFT);
        for(float x=l+16;x<rr-16;x+=6)fill(c,x,t+102,x+3,t+103,0xffbdb7aa);
        TaxiTariff tf=fare.tariff();
        String[] a={Fmt.f(t("기본요금 %.1f km"),tf.baseM/1000f),Fmt.f(t("거리 %d m × "),tf.stepM)+fare.distUnits,
            Fmt.f(t("시간 %d초 × "),tf.stepS)+fare.timeUnits,t("할증 (심야·시계외)")};
        int[] w={tf.base,fare.distWon,fare.timeWon,fare.surcharge()};
        for(int i=0;i<4;i++){text(c,a[i],l+16,t+126+i*24,13,ink,Paint.Align.LEFT,Typeface.DEFAULT);mono(c,Fmt.f("%,d",w[i]),rr-16,t+126+i*24,14,ink,Paint.Align.RIGHT);}
        fill(c,l+16,t+212,rr-16,t+214,ink);
        bold(c,t("합계"),l+16,t+242,16,0xff1d1b18,Paint.Align.LEFT);bold(c,Fmt.f(t("%,d원"),total),rr-16,t+242,20,0xffb3261e,Paint.Align.RIGHT);
        text(c,hired?t("운행 중"):t("운행 종료"),l+16,t+268,12,soft,Paint.Align.LEFT,Typeface.DEFAULT);
        text(c,t("현재 ")+fmt("%.0f",v)+" km/h · "+gear(),l+16,t+288,12,soft,Paint.Align.LEFT,Typeface.DEFAULT);
        for(int i=0,x=(int)l+30;x<rr-30;i++){int bw=1+((i*7)%3);fill(c,x,t+310,x+bw,t+344,ink);x+=bw+1+((i*5)%2);}
        text(c,t("누르면 음악으로"),(l+rr)/2,t+370,12,soft,Paint.Align.CENTER,Typeface.DEFAULT);
    }
    @Override boolean showsMusic(){return !ended;}   // the radio panel, until a receipt replaces it
    /** The control at x, y (car body px): "button" (운행 시작 · 종료), "receipt" (the receipt back to the radio), or null. The
     *  phone sends the name to the car (Board.taxiTap). 기계식 · LED · 카드형 were dropped (owner 12-13); 점 말 · Pro-1 are the looks (12-14). */
    String which(float x,float y){
        lay();if(x>=34&&x<=kr&&y>=kt+2&&y<=kb-2)return "button";
        if(x>=l0&&x<=r0-2&&y>=t0+4&&y<=b0-18&&ended)return "receipt";
        return null;
    }
    @Override boolean control(float x,float y){return which(x,y)!=null;}
    /** The meter's controls first (the button takes its tap even when it has nothing to do: 정차 후 다음 운행), elsewhere the
     *  halves step the look. */
    @Override void taps(Taps t){
        t.probe("taxi",new Taps.Hit(){public int at(float x,float y){String w=which(x,y);return w==null?-1:w.equals("button")?0:1;}},
            new String[]{tr(hired?"운행 종료":"운행 시작"),"receipt"},"",Taps.TAP);
        t.halves(400);}
    @Override boolean tap(float x,float y){
        if("button".equals(which(x,y))){
            held=null;   // the driver's own start does not wait for a kept trip
            if(hired){hired=false;ended=true;waitStop=true;return true;}
            if(!waitStop)startTrip(sur());   // 운행 시작 by hand (also starts it parked)
            return true;
        }
        if("receipt".equals(which(x,y))){ended=false;return true;}   // receipt back to the radio
        return lookStep(x<400?-1:1);
    }
    private static String mmss(float sec){int s=(int)sec;return Fmt.f("%02d:%02d",s/60,s%60);}

    // ---- the phone (apps/seconddisplay) over CarOutlet: the head unit counts, the phone shows its numbers ----
    /** Shown on a phone: the numbers come from restore, the GPS label from there too. */
    private boolean remote,gpsSeen;
    /** The bits that go out at once when they change (CarOutlet.taxi), the rest at most once a second. */
    int status(){return (hired?1:0)|(ended?2:0)|(waitStop?4:0)|(outside?8:0);}
    /** The meter as one line: "fare" and "sur" for a reader that only wants the total, the rest to put it back (restore). */
    String line(){
        return new StringBuilder(300).append("{\"taxi\":1,\"fare\":").append(fare.total()).append(",\"sur\":").append(fare.surcharge())
            .append(",\"hired\":").append(hired).append(",\"ended\":").append(ended).append(",\"wait\":").append(waitStop).append(",\"out\":").append(outside)
            .append(",\"gps\":").append(GpsFix.any()).append(",\"hour\":").append(hour).append(",\"region\":\"").append(tariff.region)
            .append("\",\"km\":").append(km).append(",\"trip\":").append(tripSec).append(",\"slow\":").append(slowSec)
            .append(",\"m\":").append(fare.meters()).append(",\"du\":").append(fare.distUnits).append(",\"tu\":").append(fare.timeUnits)
            .append(",\"dw\":").append(fare.distWon).append(",\"tw\":").append(fare.timeWon).append(",\"won\":").append(fare.won()).append('}').toString();
    }
    /** A line's values (SettingsBackup.parseJson of line()) on the phone. Never ticks there: nothing is counted twice. */
    void restore(java.util.Map<String,Object> v){
        remote=true;gpsSeen=b(v,"gps");hour=(int)n(v,"hour",-1);put(v);
    }
    /** The trip itself: on the phone, and the car's own again (TaxiKeep). */
    private void put(java.util.Map<String,Object> v){
        hired=b(v,"hired");ended=b(v,"ended");waitStop=b(v,"wait");outside=b(v,"out");
        Object r=v.get("region");tariff=TaxiTariff.of(r instanceof String?(String)r:"서울");
        km=n(v,"km",0);tripSec=n(v,"trip",0);slowSec=n(v,"slow",0);
        fare.restore(tariff,n(v,"m",0),(int)n(v,"du",0),(int)n(v,"tu",0),(int)n(v,"dw",0),(int)n(v,"tw",0),n(v,"won",tariff.base));
    }
    private static boolean b(java.util.Map<String,Object> m,String k){return Boolean.TRUE.equals(m.get(k));}
    private static float n(java.util.Map<String,Object> m,String k,float d){Object o=m.get(k);return o instanceof Number?((Number)o).floatValue():d;}
    /** A press sent from the phone (CarOutlet command "taxi"), on the main thread: the same tap as on the screen. */
    boolean press(String a){return "button".equals(a)?tap(150,420):"receipt".equals(a)&&tap(660,250);}

}
