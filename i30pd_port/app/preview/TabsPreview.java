package com.veloster.vehicle;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Replays an hscan raw log through the app's own Telemetry.hscanPd() and renders every dashboard tab
 * with the real PitRenderer through the Java2D android.graphics shim.
 * Frame times are spread evenly over the capture (the dump has no per-frame clock).
 */
public final class TabsPreview {
    public static void main(String[] a) throws Exception {
        List<String> raw=new ArrayList<>();
        for(String line:Files.readAllLines(new File(a[0]).toPath(),StandardCharsets.UTF_8))if(line.startsWith("RAW "))raw.add(line.substring(4).replace(" ","").trim());
        File out=new File(a[1]);out.mkdirs();
        Theme.select(System.getProperty("preview.theme","n"));
        Telemetry.setTorqueUnit(Integer.getInteger("preview.torque",0));   // PREVIEW_TORQUE=0 N·m, 1 kgf·m, 2 lb·ft
        RpmText.set(Integer.getInteger("preview.rpmstep",RpmText.DEFAULT));   // PREVIEW_RPMSTEP=1|5|10|50: 설정 → RPM 숫자 단위
        {String r=System.getProperty("preview.root","");java.io.File m=new java.io.File(r,"apps/dashboard/res/raw/chakra_petch_medium.ttf");   // the 수동 screen's face, as the car loads it
         if(m.isFile()){LambdaCluster.FACE=android.graphics.Typeface.createFromFile(m);LambdaCluster.FACE_BOLD=android.graphics.Typeface.createFromFile(new java.io.File(r,"apps/dashboard/res/raw/chakra_petch_bold.ttf"));}}   // PREVIEW_THEME=lambo|bmw|ice|mono|amber|teal|night|rose|copper|red|green in preview.sh
        CarPaint.select(System.getProperty("preview.paint","blue"));   // PREVIEW_PAINT=white|red|black|grey|navy|brown|intense|orange|marina|silver|copper|purple|khaki
        float at=a.length>2?Float.parseFloat(a[2]):1f;   // 0..1 position in the log
        long secs=600_000;for(String line:Files.readAllLines(new File(a[0]).toPath(),StandardCharsets.UTF_8))
            if(line.startsWith("# PC_START")&&line.contains("SECS="))secs=Long.parseLong(line.replaceAll(".*SECS=(\\d+).*","$1"))*1000;
        int last=Math.max(0,Math.min(raw.size()-1,(int)(at*(raw.size()-1))));
        long step=Math.max(1,secs/Math.max(1,raw.size()));
        Telemetry model=new Telemetry();
        PitRenderer rec=new PitRenderer();rec.setSymmetric(true);  // keeps DriveStats for the whole replay
        TripSummary trip=new TripSummary();   // the drive's one distance, as VehicleDash.engineMain (80년대 · 워프 · 에코 read it)
        for(int n=0;n<=last;n++){
            long now=1_000_000+n*step;feed(model,raw.get(n),now);rec.stats().update(model.snapshot(now),now);trip.feed(model.snapshot(now),now,now);trip.publish();
        }
        long now=1_000_000+last*step;
        {String ct=System.getProperty("preview.ctemp");if(ct!=null&&!ct.isEmpty()){float t=Float.parseFloat(ct);model.tm(1,t,true,now);model.tm(2,t,true,now);}}   // PREVIEW_CTEMP=30: 냉간 한계 (oil and coolant)
        {byte[] l=new byte[55];int[] v={0xFF,0xFF,0xFF,0xE0,0x02,0x00,0xD2,0xFF,0x2B,0xFF,0x30,0,0,0,0,0,0,0,0,0xFF,0x2B};for(int i=0;i<v.length;i++)l[i]=(byte)v[i];
            int[] t={0x36,0x24,0x00,0xAB,0x00,0xAB,0x03,0xE0,0x05,0x2E,0xFF,0x83,0xFF,0x83,0x03,0x5A,0x01,0x7E};for(int i=0;i<t.length;i++)l[37+i]=(byte)t[i];
            model.obd(Telemetry.DID_TCU_LIFE,l,now);model.obd(Telemetry.DID_TCU_F,new byte[]{0x36,0x24},now);}   // 01A9 = 01A7 data 37..38 on our car (11-12 scan)   // the log has no OBD
        {String fs=System.getProperty("preview.floatscale");if(fs!=null&&!fs.isEmpty())FloatPanel.scale=FloatPanel.cleanScale(Integer.parseInt(fs));}   // PREVIEW_FLOATSCALE=150: 플로팅 배율 (the gallery and the 플로팅 settings)
        DayNight.oemDim=1;DayNight.HOLD.night=false;   // B (Look.sync): the day look unless a shot says night (the log's headlamps would judge night)
        PitRenderer p=new PitRenderer();
        save(out,"1_overview",p,model,now,false,false);
        {   // 전체 조망 사용자 맞춤 (owner 12-13): sizes, hidden cards, 편집 (veil, chips, empty places), the 항목 list
            OverviewLayout ol=new OverviewLayout();PitRenderer q=new PitRenderer();q.setOverviewLayout(ol);
            ol.size(7,OverviewLayout.S22);ol.size(0,OverviewLayout.S21);ol.size(Telemetry.BOOST,OverviewLayout.S12);ol.on(13,false);ol.on(11,false);ol.on(12,false);
            save(out,"1_overview_custom_a",q,model,now,false,false);
            OverviewLayout.maxChip=true;q.ovEdit=true;save(out,"1_overview_edit",q,model,now,false,false);   // the car's edit: 출력 · 토크's MAX 지움 chip (owner 12-14)
            q.ovList=true;save(out,"1_overview_edit_list",q,model,now,false,false);q.ovList=false;q.ovEdit=false;
            ol.reset();ol.size(Telemetry.POWER,OverviewLayout.S22);ol.move(Telemetry.POWER,0);ol.size(1,OverviewLayout.S12);ol.size(2,OverviewLayout.S12);ol.size(Telemetry.TPMS_FL,OverviewLayout.S22);
            save(out,"1_overview_custom_b",q,model,now,false,false);
            ol.reset();for(int k=0;k<ol.all();k++)ol.on(ol.item(k),false);int[] big={7,0,8,Telemetry.BOOST,1,2};for(int s:big)ol.on(s,true);
            ol.size(7,OverviewLayout.S22);ol.size(0,OverviewLayout.S22);ol.size(8,OverviewLayout.S12);ol.size(Telemetry.BOOST,OverviewLayout.S21);ol.size(1,OverviewLayout.S11);ol.size(2,OverviewLayout.S11);
            save(out,"1_overview_custom_c",q,model,now,false,false);
            ol.load("");}
        {   // 단속 카메라 · 구간단속 (SpeedCam): the header chip, and the floating window's 단속 표시 칸 (a cell shows it instead of its reading)
            String P="12-01 12:00:30.710 I/Navi    ( 1038): E  [NEngRG][P][Camera][1] [pos:0,0,0 ico:1 cam:1 lnk:1 ";
            String[][] cs={{"0_before",null},{"1_cam","rd:230 rt:4294967295 spdLmt:70 orgSpdLmt:70 chkType:0]"},{"2_cam_over","rd:120 rt:4294967295 spdLmt:70 orgSpdLmt:70 OverSpeed chkType:0]"},
                {"3_section","rd:4899 rt:220 spdLmt:90 avgSpd:86 orgSpdLmt:90 chkType:1]"},{"4_section_over","rd:1800 rt:70 spdLmt:90 avgSpd:94 orgSpdLmt:90 chkType:1]"},{"5_after",null}};
            int sh0=FloatPanel.shape,slot0=FloatPanel.camSlot;FloatPanel.shape=FloatPanel.CARD;Telemetry.Sample[] cq=model.snapshot(now);
            for(String[] k:cs){SpeedCam.set(k[1]==null?SpeedCam.NONE:SpeedCam.parse(P+k[1]),now);
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                PitRenderer cp=new PitRenderer();cp.setSymmetric(true);cp.setPage(PitRenderer.PAGE_RACE);cp.draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now,0,false,null);
                java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(FloatPanel.CARD,4,1),FloatPanel.defaultY(FloatPanel.CARD,4,1)+80);
                FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.CARD,4,1,cq,VehicleProfile.PETROL_DCT,now);
                ImageIO.write(img,"png",new File(out,"x_speedcam_"+k[0]+".png"));}
            // 단속 표시 칸 = 첫 칸 / 2번 칸 / 맨 아래 칸 (the default), and other shapes, 2x for a closer look
            SpeedCam.set(SpeedCam.parse(P+cs[4][1]),now);
            int[] slots={0,1,FloatSettings.CAM_LAST};String[] sn={"first","2","last"};
            int[][] shp={{FloatPanel.CARD,4},{FloatPanel.STRIP,4},{FloatPanel.ROUND,4},{FloatPanel.HERO,4},{FloatPanel.VRPM,7},{FloatPanel.PILL,2},{FloatPanel.TICK,4},{FloatPanel.MUSIC,2}};
            for(int si=0;si<slots.length;si++)for(int[] q:shp){if(si<2&&q[0]!=FloatPanel.CARD)continue;FloatPanel.camSlot=slots[si];FloatPanel.shape=q[0];
                int w=FloatPanel.width(q[0],q[1],1),h=FloatPanel.height(q[0],q[1],1);BufferedImage img=new BufferedImage(w*2+16,h*2+16,BufferedImage.TYPE_INT_RGB);
                java.awt.Graphics2D g2=img.createGraphics();g2.setColor(new java.awt.Color(0x4a5a50));g2.fillRect(0,0,img.getWidth(),img.getHeight());g2.translate(8,8);g2.scale(2,2);
                FloatPanel.draw(new android.graphics.Canvas(g2),q[0],q[1],1,cq,VehicleProfile.PETROL_DCT,now);
                ImageIO.write(img,"png",new File(out,"x_speedcam_slot_"+sn[si]+(q[0]==FloatPanel.CARD?"":"_shape"+q[0])+".png"));}
            SpeedCam.set(SpeedCam.NONE,0);FloatPanel.shape=sh0;FloatPanel.camSlot=slot0;
        }
        {   // 날씨 · 노면 결빙 (Wx): the header chip, the black ice band, the floating 날씨 cell and the alert slot, Korean and English
            Object[][] ws={{"clear",Wx.NONE,Wx.K_CLEAR,"12°","12","맑음","맑음",""},{"rain",Wx.NONE,Wx.K_RAIN,"9°","9","비","비",""},
                {"snow",Wx.COLD,Wx.K_SNOW,"-1°","-1","눈","눈",""},{"caution",Wx.CAUTION,Wx.K_RAIN,"2°","2","비","결빙 주의","2°C · 체감 -2° · 6시간 비 0.7 mm · Open-Meteo.com"},
                {"risk",Wx.RISK,Wx.K_SNOW,"-10°","-10","눈","노면 결빙 위험","-10°C · 체감 -16° · 6시간 눈 3.5 cm · 와이퍼 · Open-Meteo.com"}};
            int sh0=FloatPanel.shape,c0=FloatPanel.cells[1];FloatPanel.shape=FloatPanel.CARD;FloatPanel.cells[1]=FloatPanel.WX;Telemetry.Sample[] cq=model.snapshot(now);
            for(String lang:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lang,lang);
                for(Object[] w:ws){Wx.level=(Integer)w[1];Wx.kind=(Integer)w[2];Wx.temp=(String)w[3];Wx.tempNum=(String)w[4];Wx.name=(String)w[5];Wx.title=(String)w[6];Wx.detail=(String)w[7];for(String t:new String[]{"체감","6시간 눈","6시간 비","와이퍼"})Wx.detail=Wx.detail.replace(t,com.veloster.i18n.UiText.t(t));
                    Wx.bandUntil=w[7].toString().isEmpty()?0:Long.MAX_VALUE;Wx.version++;
                    BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                    PitRenderer cp=new PitRenderer();cp.setSymmetric(true);cp.setPage(PitRenderer.PAGE_RACE);cp.draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now,0,false,null);
                    java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(FloatPanel.CARD,4,1),FloatPanel.defaultY(FloatPanel.CARD,4,1)+80);
                    FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.CARD,4,1,cq,VehicleProfile.PETROL_DCT,now);
                    ImageIO.write(img,"png",new File(out,"x_weather_"+w[0]+"_"+lang+".png"));}}
            com.veloster.i18n.UiText.configure("ko","ko");
            Wx.level=Wx.NONE;Wx.kind=Wx.K_NONE;Wx.temp="";Wx.tempNum="—";Wx.name="날씨";Wx.title="";Wx.detail="";Wx.bandUntil=0;Wx.version++;
            FloatPanel.shape=sh0;FloatPanel.cells[1]=c0;
        }
        {   // 터널 내기 알림 (TunnelAlert, item 291): the header chip and the floating 단속 표시 칸, entry and exit, Korean and English
            int sh0=FloatPanel.shape;FloatPanel.shape=FloatPanel.CARD;Telemetry.Sample[] cq=model.snapshot(now);
            for(String lang:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lang,lang);
                for(int k:new int[]{TunnelAlert.ENTER,TunnelAlert.EXIT}){TunnelAlert.shared().show(k,60000,now);
                    BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                    PitRenderer cp=new PitRenderer();cp.setSymmetric(true);cp.setPage(PitRenderer.PAGE_RACE);cp.draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now,0,false,null);
                    java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(FloatPanel.CARD,4,1),FloatPanel.defaultY(FloatPanel.CARD,4,1)+80);
                    FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.CARD,4,1,cq,VehicleProfile.PETROL_DCT,now);
                    ImageIO.write(img,"png",new File(out,"x_tunnel_"+(k==TunnelAlert.ENTER?"enter":"exit")+"_"+lang+".png"));}}
            TunnelAlert.shared().show(TunnelAlert.NONE,0,0);com.veloster.i18n.UiText.configure("ko","ko");FloatPanel.shape=sh0;
        }
        BufferedImage intro=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        PitRenderer ip=new PitRenderer();android.graphics.Canvas ic=new android.graphics.Canvas(intro.createGraphics());
        ip.draw(ic,800,480,false,model,now);ip.drawIntro(ic,0.42f);
        ImageIO.write(intro,"png",new File(out,"0_intro.png"));
        save(out,"2_f1",p,model,now,true,false);
        save(out,"3_f1_media",p,model,now,true,true);
        PitRenderer perf=new PitRenderer();perf.setSymmetric(true);perf.setPage(PitRenderer.PAGE_PERFORMANCE);LapTimer lap=new LapTimer();lap.tap(now-310000);lap.tap(now-222000);lap.tap(now-137500);lap.tap(now-51800);perf.setLap(lap);   // lap 4 running; lap 2 is the best, lap 3 is 1.2 s off it
        save(out,"4b_performance",perf,model,now,false,false);
        lap.hold(now-20000);save(out,"4b_performance_lap_stopped",perf,model,now,false,false);   // stopped 20 s ago: frozen, hold clears
        perf.setLap(new LapTimer());save(out,"4b_performance_lap_idle",perf,model,now,false,false);
        PitRenderer show=new PitRenderer();show.setSymmetric(true);show.setPage(PitRenderer.PAGE_SHOW);
        save(out,"4e_show",show,model,now,false,false);
        rec.setPage(PitRenderer.PAGE_RACE);save(out,"4c_race",rec,model,now,false,false);
        {   // 길안내: the stock navigation's next turn as a band over the page, then opened big
         String d=String.join("\n","Navigation Cluster:","  TBT SubInfo:","    distance      = 12.4 METER","    minutes       = 21","    time type     = 1","",
             "  TBT Info:","    Display Type  = TURN","    Direction     = 270.0","    Distance      = 350.0 METER","","  DestName = 0xf4 0x00 0x8c 0xd6 0xac 0xc0 ","");
         Tbt.set(Tbt.parse(d),now);save(out,"4c_race_tbt",rec,model,now,false,false);   // 350 m: the header chip only
         save(out,"1_overview_tbt",new PitRenderer(),model,now,false,false);
         Tbt.set(Tbt.parse(d.replace("350.0 METER","120.0 METER")),now);save(out,"4c_race_tbt_near",rec,model,now,false,false);   // within 300 m: the band too
         Tbt.set(Tbt.parse(d),now);
         PitRenderer tb=new PitRenderer();tb.setSymmetric(true);tb.setPage(PitRenderer.PAGE_RACE);tb.tbtBig=true;save(out,"4c_race_tbt_big",tb,model,now,false,false);
         Tbt.set(Tbt.NONE,now);}
        {   // 상단 바 안내 (owner 12-11): turn + lanes + limit / camera in one header chip, on 36 파워트레인, 휠 다이노, the list, the race and classic pages, a narrow header (logo + 12 h), and off
         String d=String.join("\n","Navigation Cluster:","  TBT SubInfo:","    distance      = 12.4 METER","    minutes       = 21","    time type     = 1","",
             "  TBT Info:","    Display Type  = TURN","    Direction     = 90.0","    Distance      = 350.0 METER","");
         String P="12-01 12:00:30.710 I/Navi    ( 1038): E  [NEngRG][P][Camera][1] [pos:0,0,0 ico:1 cam:1 lnk:1 ";
         byte[] ln=new byte[NaviLanes.SIZE];ln[1]=5;for(int i=0;i<5;i++){ln[19+3*i]=(byte)(i<2?1:3);ln[3+i]=(byte)(i==2||i==3?1:i<2?3:0);}
         PitRenderer pt=new PitRenderer();pt.setSymmetric(true);pt.setPage(ClusterPicker.page(ClusterPicker.TRAIN));
         PitRenderer pw=new PitRenderer();pw.setSymmetric(true);pw.setPage(ClusterPicker.page(ClusterPicker.POWER));pw.clusterTap(696,72);
         PitRenderer cl=new PitRenderer();cl.setSymmetric(true);cl.setPage(PitRenderer.PAGE_CLASSIC);
         Object[][] cases={{"turn_lanes_limit",d,null,ln,50},{"turn_cam",d,"rd:230 rt:4294967295 spdLmt:70 orgSpdLmt:70 chkType:0]",null,0},
             {"cam_only",null,"rd:230 rt:4294967295 spdLmt:70 orgSpdLmt:70 chkType:0]",null,0},{"lanes_only",null,null,ln,60},
             {"all",d,"rd:120 rt:4294967295 spdLmt:70 orgSpdLmt:70 OverSpeed chkType:0]",ln,0},{"section",d,"rd:4899 rt:220 spdLmt:90 avgSpd:86 orgSpdLmt:90 chkType:1]",ln,0},{"none",null,null,null,0}};
         for(Object[] k:cases){String n=(String)k[0];
             Tbt.set(k[1]==null?Tbt.NONE:Tbt.parse((String)k[1]),now);SpeedCam.set(k[2]==null?SpeedCam.NONE:SpeedCam.parse(P+k[2]),now);
             PitRenderer.naviLanes=k[3]==null?null:NaviLanes.from((byte[])k[3]);PitRenderer.naviLimit=(Integer)k[4];
             save(out,"nav_race_"+n,rec,model,now,false,false);
             if(n.equals("all")||n.equals("turn_lanes_limit")){save(out,"nav_36_"+n,pt,model,now,false,false);save(out,"nav_dyno_"+n,pw,model,now,false,false);save(out,"nav_classic_"+n,cl,model,now,false,false);
                 save(out,"nav_overview_"+n,new PitRenderer(),model,now,false,false);
                 rec.setPicker(true,false,0);save(out,"nav_list_"+n,rec,model,now,false,false);rec.setPicker(false,false,0);
                 PitRenderer.headerLogo=true;rec.clock12=true;save(out,"nav_race_narrow_"+n,rec,model,now,false,false);PitRenderer.headerLogo=false;rec.clock12=false;
                 com.veloster.i18n.UiText.configure("en","en");save(out,"nav_race_en_"+n,rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");
                 PitRenderer.tbtBand=false;save(out,"nav_race_off_"+n,rec,model,now,false,false);save(out,"nav_36_off_"+n,pt,model,now,false,false);PitRenderer.tbtBand=true;}}
         Tbt.set(Tbt.parse(d.replace("350.0 METER","120.0 METER")),now);save(out,"nav_race_near_band",rec,model,now,false,false);   // within 300 m: the band under the bar too
         // 12-13 owner's photo (same moment as the stock row): U-turn · left · left · ahead · ahead · slight right ×2 = 5 7 7 1 1 2 2, left pocket 2,
         // all on the route; then a few other rows: 4 lanes one to take with a shared ahead+right, 8 lanes with a right pocket, and the narrow header
         // 12-14 owner's photo (U-turn + left in the left pocket · ahead ×3 · right in the right pocket): the two-way lane comes as the
         // engine's part images 0x0e (left) + 0x0a (U-turn), as its log shows idx 14 + 10; then two- and three-way rows:
         // ahead+left · ahead · ahead+right, left+right · U-turn · slight right+right · ahead+left+right
         {int[][] rows={{5,7,7,1,1,2,2},{7,1,0x10,3},{7,7,1,1,1,1,3,4},{0x0e,1,1,1,3},{0x09,1,0x10},{0x1f,5,0x15,0x2f}};
          int[][] icon2={{},{0,0,0x12,0},{},{0x0a,0,0,0,0},{0x0c,0,0x12},{0x20,0,0x12,0x31}};int[][] icon3={{},{},{},{},{},{0,0,0,0x35}};
          int[][] takeL={{1,1,1,1,1,1,1},{0,0,1,0},{0,0,1,1,1,1,0,0},{1,1,1,1,1},{1,0,0},{0,1,0,0}};int[] pocket={0x30,0x00,0x01,0x11,0x00,0x10};
          String[] names={"photo","four","eight","photo1214","combo3","combo4"};
          for(int r=0;r<rows.length;r++){byte[] q=new byte[NaviLanes.SIZE];q[1]=(byte)rows[r].length;q[2]=(byte)pocket[r];
              for(int i=0;i<rows[r].length;i++){q[19+3*i]=(byte)rows[r][i];int p0=takeL[r][i]==1?1:3;q[3+i]=(byte)p0;   // NaviLanes: 1 the route's lane, 3 off it
                  if(icon2[r].length>i&&icon2[r][i]>0){q[19+3*i+1]=(byte)icon2[r][i];q[3+i]=(byte)(p0|p0<<2);}
                  if(icon3[r].length>i&&icon3[r][i]>0){q[19+3*i+2]=(byte)icon3[r][i];q[3+i]=(byte)(p0|p0<<2|p0<<4);}}
              PitRenderer.naviLanes=NaviLanes.from(q);PitRenderer.naviLimit=r==3?60:50;Tbt.set(Tbt.NONE,now);SpeedCam.set(SpeedCam.NONE,0);
              save(out,"lanes_36_"+names[r],pt,model,now,false,false);
              // owner 12-14 (안 B): lanes with no turn arrow, the next point's distance after them (a DIRECTION reading: guided, no maneuver)
              Tbt.set(Tbt.parse(d.replace("= TURN","= DIRECTION STRAIGHT").replace("350.0 METER",r==2?"1240.0 METER":"70.0 METER")),now);save(out,"lanes_36_dist_"+names[r],pt,model,now,false,false);
              PitRenderer.headerLogo=true;rec.clock12=true;save(out,"lanes_race_narrow_dist_"+names[r],rec,model,now,false,false);PitRenderer.headerLogo=false;rec.clock12=false;Tbt.set(Tbt.NONE,now);
              Tbt.set(Tbt.parse(d),now);save(out,"lanes_36_turn_"+names[r],pt,model,now,false,false);
              SpeedCam.set(SpeedCam.parse(P+"rd:4899 rt:220 spdLmt:90 avgSpd:86 orgSpdLmt:90 chkType:1]"),now);
              PitRenderer.headerLogo=true;rec.clock12=true;save(out,"lanes_race_narrow_all_"+names[r],rec,model,now,false,false);PitRenderer.headerLogo=false;rec.clock12=false;}}
         {   // 12-16 버스 전용차로 + 추천 차로: median bus lane (engine lane:1, no arrow) · left off the route · ahead 추천 (poss 2) · ahead ·
             // a curb bus lane with slight right (owner 12-16: the bus icon)
          byte[] q=new byte[NaviLanes.SIZE];q[1]=5;int[] bi={0,7,1,1,2},bp={0,3,2,1,3};for(int i=0;i<5;i++){q[19+3*i]=(byte)bi[i];q[3+i]=(byte)bp[i];}q[71]=0x11;
          PitRenderer.naviLanes=NaviLanes.from(q);PitRenderer.naviLimit=50;SpeedCam.set(SpeedCam.NONE,0);
          Tbt.set(Tbt.parse(d),now);save(out,"bus_36_turn",pt,model,now,false,false);
          Tbt.set(Tbt.parse(d.replace("= TURN","= DIRECTION STRAIGHT").replace("350.0 METER","70.0 METER")),now);save(out,"bus_36_dist",pt,model,now,false,false);
          PitRenderer.headerLogo=true;rec.clock12=true;save(out,"bus_race_narrow",rec,model,now,false,false);PitRenderer.headerLogo=false;rec.clock12=false;}
         {   // 12-16 회전 아이콘 (owner: 우회전 ↱, not →): each turn at 120 m, the header chip and the 300 m band
          PitRenderer.naviLanes=null;PitRenderer.naviLimit=0;
          String[][] tv={{"right","TURN","90.0"},{"left","TURN","270.0"},{"slight_right","TURN","45.0"},{"slight_left","TURN","315.0"},
              {"sharp_right","TURN","135.0"},{"sharp_left","TURN","225.0"},{"uturn","U TURN","0.0"},{"ahead","TURN","0.0"}};
          for(String[] v:tv){Tbt.set(Tbt.parse(d.replace("= TURN","= "+v[1]).replace("= 90.0","= "+v[2]).replace("350.0 METER","120.0 METER")),now);
              save(out,"turn_race_"+v[0],rec,model,now,false,false);}}
         Tbt.set(Tbt.NONE,now);SpeedCam.set(SpeedCam.NONE,0);PitRenderer.naviLanes=null;PitRenderer.naviLimit=0;}
        {   // 설정 → 언어 · 단위 → 상단 바 로고: the "i30 PD" logo at the left end, the clock before the list button; 24- and 12-hour, with and without the turn chip
         String d=String.join(String.valueOf((char)10),"Navigation Cluster:","  TBT Info:","    Display Type  = TURN","    Direction     = 270.0","    Distance      = 350.0 METER","");
         PitRenderer.headerLogo=true;
         for(boolean twelve:new boolean[]{false,true}){rec.clock12=twelve;String n="4c_race_logo"+(twelve?"_12h":"");
             save(out,n,rec,model,now,false,false);Tbt.set(Tbt.parse(d),now);save(out,n+"_tbt",rec,model,now,false,false);Tbt.set(Tbt.NONE,now);}
         save(out,"1_overview_logo",new PitRenderer(),model,now,false,false);
         rec.clock12=false;PitRenderer.headerLogoN=true;save(out,"4c_race_logo_n",rec,model,now,false,false);save(out,"1_overview_logo_n",new PitRenderer(),model,now,false,false);PitRenderer.headerLogoN=false;PitRenderer.headerLogo=false;}   // 끔 -> i30 PD -> N
        if(System.getProperty("preview.cars")!=null){   // 차종별 로고 (owner 12-22): header logo, intro, the media page's name; pd_kr first as the reference
         for(String car:System.getProperty("preview.cars").split(",")){CarModel.use(car);PitRenderer.headerLogo=true;
             save(out,"car_"+car+"_race_logo",rec,model,now,false,false);save(out,"car_"+car+"_overview_logo",new PitRenderer(),model,now,false,false);PitRenderer.headerLogo=false;
             BufferedImage ci=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);PitRenderer cp=new PitRenderer();android.graphics.Canvas cc=new android.graphics.Canvas(ci.createGraphics());
             cp.draw(cc,800,480,false,model,now);cp.drawIntro(cc,0.42f);ImageIO.write(ci,"png",new File(out,"car_"+car+"_intro.png"));
             save(out,"car_"+car+"_media",p,model,now,true,true);}
         CarModel.use("pd_kr");}
        model.hscanPd(0xc7,0x1c,new byte[]{2,1,0,0},now);save(out,"4c_race_tcs_off",rec,model,now,false,false);   // stability switches: TCS off, then TCS and ESC off
        model.hscanPd(0xc7,0x1c,new byte[]{2,2,0,0},now);save(out,"4c_race_esc_off",rec,model,now,false,false);model.hscanPd(0xc7,0x1c,new byte[]{0,0,0,0},now);
        save(out,"4c_race_music",rec,model,now,false,true);   // race tab with the music panel toggled on
        race(out,"4c_race_mt",rec,model,now,VehicleProfile.PETROL_MT,1);       // 6MT: clutch cell left of the brake, pressed
        race(out,"4c_race_mt_out",rec,model,now,VehicleProfile.PETROL_MT,0);   // and released
        race(out,"4c_race_mt_hint",rec,model,now,VehicleProfile.PETROL_MT,0,4); // the ECU's shift hint (▲4) on its red band
        race(out,"4c_race_diesel",rec,model,now,VehicleProfile.DIESEL_DCT,-1); // DPF slot instead of SPARK
        {Telemetry dz=new Telemetry();byte[] e=new byte[56];e[36]=35;e[38]=58;e[46]=1;e[47]=(byte)0xE2;e[48]=0x08;   // only the Hyundai ED03 block: 15.1 kPa, 372 C, 123.4 km
         for(int n=0;n<=last;n++)feed(dz,raw.get(n),1_000_000+n*step);dz.obd(Telemetry.DID_DPF,e,now);race(out,"4c_race_diesel_ed03",rec,dz,now,VehicleProfile.DIESEL_DCT,-1);
         dz.obd(Telemetry.DID_SOOT,new byte[]{0,0,0,0,0x0C,(byte)0xCD,0,0},now);race(out,"4c_race_diesel_soot",rec,dz,now,VehicleProfile.DIESEL_DCT,-1);}   // + 22 ED1D: 12.8 g leads the cell
        {byte[] ct=new byte[33];ct[30]=(byte)76;ct[32]=(byte)98;model.obd(Telemetry.DID_CLUTCH,ct,now);}   // 7DCT clutch temperatures odd 112 / even 156 C (TCU 22 01A4, x2-40)
        race(out,"4c_race_dct_clutch",rec,model,now,VehicleProfile.PETROL_DCT,-1); // odd / even clutch left of the brake, amber from 150 C
        model.obd(0x8b,new byte[]{0x11,0x01,(byte)0x9e,0,0,0,0},now);model.obd(0x7a,new byte[]{0x01,0x05,(byte)0xdc,0,0,0,0},now);model.obd(0x7c,new byte[]{0x01,0x19,0x64,0,0,0,0,0,0},now);   // standard DPF PIDs: regenerating, trigger 62 %, 15 kPa, 610 °C
        race(out,"4c_race_diesel_regen",rec,model,now,VehicleProfile.DIESEL_DCT,-1);
        // after it: trigger 38 %, 6.5 kPa, 310 °C, 123 km since the regeneration ended (ECU average 480 km, shown in turn)
        model.obd(0x8b,new byte[]{0x51,0x00,(byte)0x61,0,0,0x01,(byte)0xe0},now);model.dpfRegenEnd(model.sample(Telemetry.ODOMETER,now).value-123);
        model.obd(0x8b,new byte[]{0x51,0x00,(byte)0x61,0,0,0x01,(byte)0xe0},now);model.obd(0x7a,new byte[]{0x01,0x02,(byte)0x8a,0,0,0,0},now);model.obd(0x7c,new byte[]{0x01,0x0d,(byte)0xac,0,0,0,0,0,0},now);
        race(out,"4c_race_diesel_dpf",rec,model,now/6000*6000,VehicleProfile.DIESEL_DCT,-1);race(out,"4c_race_diesel_dpf_avg",rec,model,now/6000*6000+3000,VehicleProfile.DIESEL_DCT,-1);
        rec.setPage(PitRenderer.PAGE_RECORDS);save(out,"4d_records",rec,model,now,false,false);
        {DriveStats d=rec.stats();float[] keep={d.maxLat,d.maxDecel,d.maxBoost,d.maxRpm,d.maxSpeed,d.maxClutchOdd,d.maxClutchEven};   // the car photo 2026-11-04: six cells, 6242 rpm ran into the next one
         d.maxLat=1.12f;d.maxDecel=1.08f;d.maxBoost=1.52f;d.maxRpm=6742;d.maxSpeed=236;d.maxClutchOdd=196;d.maxClutchEven=102;
         d.brakeLastM=d.brakeBestM=36.4f;d.brakeLastS=2.71f;d.quarterLastS=d.quarterBestS=14.86f;d.quarterTrap=158;save(out,"4d_records_full",rec,model,now,false,false);
         d.quarterRunning=true;d.quarterStart=now-6200;d.quarterDist=168;save(out,"4d_records_quarter_live",rec,model,now,false,false);d.quarterRunning=false;
         d.maxLat=keep[0];d.maxDecel=keep[1];d.maxBoost=keep[2];d.maxRpm=keep[3];d.maxSpeed=keep[4];d.maxClutchOdd=keep[5];d.maxClutchEven=keep[6];}
        model.obd(0x46,new byte[]{(byte)58},now);model.obd(0x2f,new byte[]{(byte)158},now);   // ambient 18 C, fuel 62 % (the replayed log has neither; the classic tiles show them)
        String[] layouts={"9a_cluster_classic","9b_cluster_retro","9c_cluster_rally","9d_cluster_taxi","9e_cluster_80s","9f_cluster_hud","9g_cluster_8bit","9g_cluster_8bit_chase",
            "9i_cluster_gcircle","9j_cluster_night","9k_cluster_drag","9l_cluster_engine","9m_cluster_cassette","9n_cluster_warp","9o_cluster_circuit"};
        for(int i=0;i<layouts.length;i++){rec.setPage(PitRenderer.PAGE_CLASSIC+i);save(out,layouts[i],rec,model,now,false,false);}
        TaxiCluster.style=1;rec.setPage(PitRenderer.PAGE_CLASSIC+3);save(out,"9d_cluster_taxi_pro1",rec,model,now,false,false);TaxiCluster.style=0;   // 택시 모습 2: Pro-1 (owner 12-14)
        rec.clock12=true;rec.setPage(PitRenderer.PAGE_CLASSIC+9);save(out,"9j_cluster_night_12h",rec,model,now,false,false);rec.clock12=false;
        {   // 야간 모습 (owner 12-13): each look in N, red, emerald, then with a door open (the warning slot lit)
         String thWas=Theme.chosen().id;rec.setPage(PitRenderer.PAGE_CLASSIC+9);
         for(int st=0;st<NightCluster.COUNT;st++){NightCluster.style=st;
             for(String th:new String[]{"n","red","emerald"}){Theme.select(th);save(out,"v_night_s"+st+"_"+th,rec,model,now,false,false);}
             Theme.select("n");model.tm(Telemetry.DOOR_DRIVER,1,true,now);save(out,"v_night_s"+st+"_warn",rec,model,now,false,false);model.tm(Telemetry.DOOR_DRIVER,0,true,now);}
         NightCluster.style=0;Theme.select(thWas);}
        {   // 클래식 모습 (owner 12-13): each look in three themes (through the still layer, as on the car), one with warnings lit, one with the banner
         String thWas=Theme.chosen().id;String[] thm={"n","red","emerald"};
         for(int st:ClusterRenderer.CLASSIC_IDS){ClusterRenderer.classic=st;
             for(String th:thm){Theme.select(th);PitRenderer cp=new PitRenderer();cp.setSymmetric(true);cp.setPage(PitRenderer.PAGE_CLASSIC);save(out,"v_classic_s"+st+"_"+th,cp,model,now,false,false);}
             for(String th:new String[]{"n","ice","mono"})for(int md:new int[]{1,3}){Theme.select(th);Theme.mode(md);   // 모드 색 (owner 12-21): SPORT / ECO over the theme
                 try{PitRenderer cp=new PitRenderer();cp.setSymmetric(true);cp.setPage(PitRenderer.PAGE_CLASSIC);save(out,"v_classic_s"+st+"_"+th+(md==1?"_sport":"_eco"),cp,model,now,false,false);}finally{Theme.mode(-1);}}
             for(String th:new String[]{"ice","mono","champagne"}){Theme.select(th);PitRenderer cp=new PitRenderer();cp.setSymmetric(true);cp.setPage(PitRenderer.PAGE_CLASSIC);save(out,"v_classic_s"+st+"_"+th,cp,model,now,false,false);}
             Theme.select("n");Telemetry.Sample[] q=model.snapshot(now);float[][] w={{0,6650},{7,98},{8,3},{2,112},{Telemetry.DOOR_DRIVER,1},{Telemetry.PARK_BRAKE,1},{Telemetry.TPMS_FL,24},{Telemetry.MIL,1},{Telemetry.ABS,1}};
             for(float[] k:w)q[(int)k[0]]=new Telemetry.Sample(k[1],true,false,true,false,0);
             BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
             new PitRenderer().draw(c,800,480,false,model,now,0,false,null);new ClusterRenderer().draw(c,0,q,now,new DriveStats(),VehicleProfile.PETROL_DCT,model,null);
             ImageIO.write(img,"png",new File(out,"v_classic_s"+st+"_warn.png"));}
         ClusterRenderer.classic=0;PitRenderer cp=new PitRenderer();cp.setSymmetric(true);cp.setPage(PitRenderer.PAGE_CLASSIC);save(out,"v_classic_tmp",cp,model,now,false,false);
         cp.clusterTap(600,300);save(out,"v_classic_s1_banner",cp,model,now+200,false,false);new File(out,"v_classic_tmp.png").delete();
         ClusterRenderer.classic=0;Theme.select(thWas);}
        com.veloster.i18n.UiText.configure("en","en");   // 12-12 small labels in English: F1's empty music cell, 출력·토크's Gear, G circle, engine
        save(out,"2_f1_en",new PitRenderer(),model,now,true,false);
        {PitRenderer pw=new PitRenderer();pw.setSymmetric(true);pw.setPage(ClusterPicker.POWER-ClusterPicker.F1);save(out,"9w_power_en",pw,model,now,false,false);}
        rec.setPage(PitRenderer.PAGE_CLASSIC+8);save(out,"9i_cluster_gcircle_en",rec,model,now,false,false);rec.setPage(PitRenderer.PAGE_CLASSIC+11);save(out,"9l_cluster_engine_en",rec,model,now,false,false);
        com.veloster.i18n.UiText.configure("ko","ko");   // 나이트 시계는 12시간 설정을 따름 (owner 12-12)
        rec.setPicker(true,false,0);save(out,"9_cluster_list",rec,model,now,false,false);rec.setPicker(false,false,0);
        {   // trim (the dashboard out of sight): every screen with kept bitmaps draws the same after letting go of them
            int[] pages=new int[layouts.length+6];for(int i=0;i<layouts.length;i++)pages[i]=PitRenderer.PAGE_CLASSIC+i;pages[layouts.length]=PitRenderer.PAGE_ECO;pages[layouts.length+1]=PitRenderer.PAGE_TACHO;for(int i=0;i<3;i++)pages[layouts.length+2+i]=PitRenderer.PAGE_TACHO+1+i;pages[layouts.length+5]=PitRenderer.PAGE_CLASSIC;
            int bad=0;StringBuilder why=new StringBuilder();
            for(int pg:pages){BufferedImage[] im=new BufferedImage[2];
                for(int m=0;m<2;m++){if(m==1)rec.trim();rec.setPage(pg);BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                    rec.draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);im[m]=img;}
                int diff=0;for(int yy=0;yy<480;yy++)for(int xx=0;xx<800;xx++)if(im[0].getRGB(xx,yy)!=im[1].getRGB(xx,yy))diff++;
                if(diff>0){bad++;why.append(" page "+pg+": "+diff+" px");}}
            rec.setPage(PitRenderer.PAGE_CLASSIC);System.out.println("trim: "+pages.length+" screens redrawn, "+bad+" differ"+why);
            if(bad>0)throw new AssertionError("a screen draws differently after trim:"+why);}
        {   // 엔진 경고등(MIL) lit: the new lamp where each screen gives it a home — race status strip, EICAS stack, classic/retro/rally warnings row
            model.tm(Telemetry.MIL,1,true,now);
            rec.setPage(PitRenderer.PAGE_RACE);save(out,"x_mil_race",rec,model,now,false,false);
            rec.setPage(PitRenderer.PAGE_CLASSIC+11);save(out,"x_mil_engine",rec,model,now,false,false);
            rec.setPage(PitRenderer.PAGE_CLASSIC+0);save(out,"x_mil_classic",rec,model,now,false,false);
            rec.setPage(PitRenderer.PAGE_CLASSIC+1);save(out,"x_mil_retro",rec,model,now,false,false);
            rec.setPage(PitRenderer.PAGE_CLASSIC+2);save(out,"x_mil_rally",rec,model,now,false,false);
            rec.setPage(PitRenderer.PAGE_CLASSIC+4);save(out,"x_mil_80s",rec,model,now,false,false);
            rec.setPage(PitRenderer.PAGE_CLASSIC+9);save(out,"x_mil_night",rec,model,now,false,false);
            model.tm(Telemetry.MIL,0,true,now);rec.setPage(PitRenderer.PAGE_CLASSIC);
        }
        Telemetry.Sample sel=model.sample(Telemetry.GEAR_SELECTOR,now);   // G circle in the DCT manual gate (S -> "M" + gear), then the lever back
        model.hscanPd(0xc7,0x1d,new byte[]{0,8,0,0,0,0,0,0},now);rec.setPage(PitRenderer.PAGE_CLASSIC+java.util.Arrays.asList(layouts).indexOf("9i_cluster_gcircle"));
        save(out,"9i_cluster_gcircle_m",rec,model,now,false,false);
        {Telemetry gm=new Telemetry();for(long t=now-3900;t<=now;t+=100){double ph=(t-now+3900)/3900.0*Math.PI*2;   // a lap of hard corners: peaks on all four sides (the peak labels)
            gm.tm(11,(float)(0.62*Math.sin(ph)),true,t);gm.tm(12,(float)(0.48*Math.cos(ph)-0.1),true,t);gm.tm(7,80,true,t);gm.tm(0,4200,true,t);}
         PitRenderer gp=new PitRenderer();gp.setSymmetric(true);gp.setPage(PitRenderer.PAGE_CLASSIC+java.util.Arrays.asList(layouts).indexOf("9i_cluster_gcircle"));
         DriveStats gs=gp.stats();float[] keepG={gs.maxAcc,gs.maxDecel,gs.maxLeft,gs.maxRight};gs.maxAcc=gs.maxDecel=gs.maxLeft=gs.maxRight=Float.NaN;   // the peaks are DriveStats' (12-18): this lap's
         gs.maxAcc=gs.maxDecel=gs.maxLeft=gs.maxRight=0;
         for(long t=now-3900;t<=now;t+=100){double ph=(t-now+3900)/3900.0*Math.PI*2;float la=(float)(0.62*Math.sin(ph)),lo=(float)(0.48*Math.cos(ph)-0.1);
             gs.maxLeft=Math.max(gs.maxLeft,la);gs.maxRight=Math.max(gs.maxRight,-la);gs.maxAcc=Math.max(gs.maxAcc,lo);gs.maxDecel=Math.max(gs.maxDecel,-lo);}   // as DriveStats.update would keep them (its trail and G MAX left alone for the later shots)
         save(out,"9i_cluster_gcircle_peaks",gp,gm,now,false,false);gs.maxAcc=keepG[0];gs.maxDecel=keepG[1];gs.maxLeft=keepG[2];gs.maxRight=keepG[3];}
        for(int[] pv:new int[][]{{7,'R'},{6,'N'}}){model.hscanPd(0xc7,0x1d,new byte[]{0,(byte)pv[0],0,0,0,0,0,0},now);   // 80s: R / N lit in the gear segments (P needs no gear, the preview drives in 4th)
            rec.setPage(PitRenderer.PAGE_CLASSIC+java.util.Arrays.asList(layouts).indexOf("9e_cluster_80s"));save(out,"x_80s_gear_"+(char)pv[1],rec,model,now,false,false);}
        int back=!sel.valid?5:sel.value==0?0:sel.value==1?7:sel.value==2?6:sel.value==4?8:5;model.hscanPd(0xc7,0x1d,new byte[]{0,(byte)back,0,0,0,0,0,0},now);
        // Which layouts follow the theme: render a few under Copper. Night/Engine/Warp (and G-circle/Drag) recolour; 8-bit and HUD keep their own palette.
        rec.setPicker(false,false,0);Theme.select("copper");
        int[] tl={9,11,13,8,10,6,5};String[] tn={"night","engine","warp","gcircle","drag","8bit","hud"};
        for(int ti=0;ti<tl.length;ti++){rec.setPage(PitRenderer.PAGE_CLASSIC+tl[ti]);save(out,"z_theme_"+tn[ti]+"_copper",rec,model,now,false,false);}
        Theme.select(System.getProperty("preview.theme","n"));   // back to the theme this run renders in
        String[] cats={"screens","mode","float","theme","paint","lang","font","rpm","sound","fx","navi","diag"};   // settings (the gear), one shot per category, in SettingsLayout order
        rec.setPicker(true,true,(1<<2)|(1<<7)|(1<<12)|(1<<20));rec.setModeOptions(true,false);rec.setSound(true,0,0,0,SettingsLayout.SOUND_DEFAULT);
        int[] targets={ClusterPicker.GAUGES,-1,ClusterPicker.F1+2};   // ECO · NORMAL · SPORT (12-14): ECO to the gauges, SPORT to the race page
        rec.appVersion="test-1209-89586dca";   // 언어 · 단위 → 앱 버전 · 업데이트 내역, 진단 → the status row
        for(int k=0;k<cats.length;k++){rec.setSettings(k,"auto",-1,targets);if(k==SettingsLayout.THEME)saveFull(out,"9_settings_"+cats[k],rec,model,now);else save(out,"9_settings_"+cats[k],rec,model,now);}
        {   // B 밤 (owner 12-19 B 2단계): the car's night (DayNight.HOLD) on the B parts, Look.sync; the gauges as they are
            DayNight.oemDim=2;DayNight.HOLD.night=true;
            for(String k2:new String[]{"mode","float","theme"}){int k=java.util.Arrays.asList(cats).indexOf(k2);rec.setSettings(k,"auto",-1,targets);save(out,"n_9_settings_"+k2,rec,model,now);}
            rec.setPicker(true,false,0);save(out,"n_9_cluster_list",rec,model,now,false,false);rec.setPicker(true,true,(1<<2)|(1<<7)|(1<<12)|(1<<20));
            save(out,"n_1_overview",new PitRenderer(),model,now,false,false);
            DayNight.oemDim=1;DayNight.HOLD.night=false;}
        com.veloster.i18n.UiText.configure("en","ko");rec.setSettings(SettingsLayout.THEME,"auto",-1,targets);saveFull(out,"9_settings_theme_en",rec,model,now);com.veloster.i18n.UiText.configure("ko","ko");   // 테마 (owner 12-14 안 A1): previews over the grid
        {   // 화면 list once every row's preview is made (one a frame on the car, VehicleDash asks frames while previewsPending)
            rec.setSettings(SettingsLayout.SCREENS,"auto",-1,targets);BufferedImage scrap=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
            for(int n=0;n<200&&rec.previewsPending();n++)rec.draw(new android.graphics.Canvas(scrap.createGraphics()),800,480,false,model,now,0,false,null);
            save(out,"9_settings_screens_thumbs",rec,model,now,false,false);rec.setOrder(null,SettingsLayout.maxScreenScroll()/2);save(out,"9_settings_screens_thumbs_mid",rec,model,now,false,false);rec.setOrder(null,0);}
        {   // 화면 옵션 (owner 12-14): the 상단 바 and 기타 groups below, 모드 화면 on; the 화면 list's 되돌리기 after a 사용 chip
            rec.setModeOptions(true,true);rec.setSettings(SettingsLayout.MODE,"auto",-1,targets);save(out,"9_settings_mode_on",rec,model,now,false,false);
            rec.setModeOptions(true,false);
            rec.setSettings(SettingsLayout.SCREENS,"auto",-1,targets);rec.undoUntil=now+3000;rec.undoText="게이지 미사용";save(out,"9_settings_screens_undo",rec,model,now,false,false);rec.undoUntil=0;}
        {   // 주행 모드 따라가기 (모드 테마, 12-11): the 테마 pane per tab (the dashboard shows the tab's theme while it is open), English, then pages in ECO and SPORT
            String[] tabs={"eco","normal","sport"};Theme.modeThemeOn=true;rec.setSettings(SettingsLayout.THEME,"auto",-1,targets);
            for(int k=0;k<3;k++){rec.themeTab=k;Theme.show(k==1?null:Theme.tab(k));saveFull(out,"9_settings_theme_mode_"+tabs[k],rec,model,now);}
            com.veloster.i18n.UiText.configure("en","ko");saveFull(out,"9_settings_theme_mode_en",rec,model,now);com.veloster.i18n.UiText.configure("ko","ko");
            rec.themeTab=1;Theme.show(null);rec.setPicker(false,false,0);
            int[] pages={PitRenderer.PAGE_RACE,PitRenderer.PAGE_CLASSIC};String[] pn={"race","classic"};
            for(int pi=0;pi<pages.length;pi++){rec.setPage(pages[pi]);for(int code:new int[]{3,0,1}){Theme.show(Theme.forMode(code));save(out,"9_mode_theme_"+pn[pi]+"_"+(code==3?"eco":code==1?"sport":"normal"),rec,model,now,false,false);}}
            Theme.show(null);Theme.modeThemeOn=false;rec.setPage(PitRenderer.PAGE_CLASSIC+5);rec.setPicker(true,true,(1<<2)|(1<<7)|(1<<12)|(1<<20));
        }
        rec.setSettings(SettingsLayout.NAVI,"auto",-1,targets);com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_navi_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");
        rec.navi.state=2;save(out,"9_settings_navi_patched",rec,model,now,false,false);   // 내비 패치 적용 중
        rec.navi.map=true;save(out,"9_settings_navi_map_need",rec,model,now,false,false);   // 지도 자주 그리기 on, not in the patch yet
        com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_navi_map_need_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");
        rec.navi.mapIn=1;save(out,"9_settings_navi_map_on",rec,model,now,false,false);rec.navi.map=false;save(out,"9_settings_navi_map_off_need",rec,model,now,false,false);
        rec.navi.map=true;rec.navi.mapIn=2;save(out,"9_settings_navi_map_unfit",rec,model,now,false,false);rec.navi.map=false;rec.navi.mapIn=0;
        rec.navi.hud=true;save(out,"9_settings_navi_card",rec,model,now,false,false);   // 안내 카드 on
        com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_navi_card_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");rec.navi.hud=false;
        rec.navi.state=3;rec.navi.version=1;rec.navi.latest=2;save(out,"9_settings_navi_outdated",rec,model,now,false,false);   // 예전 패치: 패치됨 · 새 버전 있음 (upstream 1602042)
        com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_navi_outdated_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");
        rec.navi.state=5;save(out,"9_settings_navi_factory_changed",rec,model,now,false,false);   // 순정 내비가 바뀜: 다시 설치
        rec.navi.state=1;rec.navi.step="원래대로 되돌림";save(out,"9_settings_navi_restored",rec,model,now,false,false);rec.navi.step="";   // after 원래대로
        rec.navi.step="설치 실패";rec.navi.error=true;rec.navi.detail="저장공간 부족 · 설치 안 함 · 85 MB < 120 MB";save(out,"9_settings_navi_error",rec,model,now,false,false);   // a failure: the detail pieces translated
        com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_navi_error_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");rec.navi.step="";rec.navi.error=false;rec.navi.detail="";
        rec.btOutName="Mi A1";rec.btOutState="연결됨";rec.setSettings(SettingsLayout.DIAG,"auto",-1,targets);save(out,"9_settings_diag_phone",rec,model,now,false,false);   // 진단 → 폰 연결, a phone chosen
        com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_diag_phone_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");rec.btOutName=null;rec.btOutState="";
        CarModel.use("ad_kr");rec.setSettings(SettingsLayout.DIAG,"auto",-1,targets);save(out,"9_settings_diag_ad",rec,model,now,false,false);CarModel.use("js_kr");rec.setSettings(SettingsLayout.DIAG,"auto",-1,targets);save(out,"9_settings_diag_js",rec,model,now,false,false);CarModel.use("pd_kr");   // the status row: 아반떼 AD · 시험, 벨로스터 JS · 시험
        SpeedChime.kmh=105;rec.setSettings(SettingsLayout.FX,"auto",-1,targets);save(out,"9_settings_fx_chime_on",rec,model,now,false,false);SpeedChime.kmh=0;
        SettingsLayout.diesel=true;DpfChime.on=true;rec.setSettings(SettingsLayout.FX,"auto",-1,targets);save(out,"9_settings_fx_dpf",rec,model,now,false,false);   // a diesel: DPF 재생 알림
        com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_fx_dpf_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");DpfChime.on=false;SettingsLayout.diesel=false;
        rec.setSettings(SettingsLayout.DIAG,"auto",-1,targets);rec.devOpen=true;save(out,"9_settings_diag_dev",rec,model,now,false,false);   // 진단 → 개발자 항목
        {   // 진단 → 연결 상태 (owner 12-19: the '—' 이유 here, not in the header): OBD 95 s, hscan 8 s, hscan now
            java.util.Calendar k=java.util.Calendar.getInstance();k.set(2026,11,19,13,2,0);long w0=k.getTimeInMillis();WhyLog g=WhyLog.SHARED;
            g.note(CarEngine.WHY_OBD,w0);g.note(0,w0+95_000);g.note(CarEngine.WHY_HSCAN,w0+1_200_000);g.note(0,w0+1_208_000);g.note(CarEngine.WHY_HSCAN,w0+3_600_000);
            rec.devOpen=false;save(out,"9_settings_diag_link_row",rec,model,now,false,false);   // the 진단 pane: 연결 상태 · hscan 끊김
            rec.linkOpen=true;save(out,"9_settings_diag_link",rec,model,now,false,false);
            com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_diag_link_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");
            rec.linkOpen=false;g.note(0,w0+3_612_000);rec.devOpen=true;}
        SettingsLayout.spick=SettingsLayout.SPK_BEEP;rec.setSettings(SettingsLayout.FX,"auto",-1,targets);save(out,"9_settings_sheet_beep",rec,model,now,false,false);   // the sound sheet
        SettingsLayout.spick=SettingsLayout.SPK_DOWN1;save(out,"9_settings_sheet_down",rec,model,now,false,false);
        SettingsLayout.spick=-1;rec.setSettings(SettingsLayout.SOUND,"auto",-1,targets);
        {   // 엔진 사운드 (owner 12-23, 안 가): each family's engines and sliders, a recording, 재생 설정, values moved
            java.util.Map<String,Object> m=new java.util.HashMap<String,Object>();String[] ko={"ko","ko"},eng={"en","ko"};
            for(String[] l:new String[][]{ko,eng}){com.veloster.i18n.UiText.configure(l[0],l[1]);String x=l==eng?"_en":"";
                for(int k=0;k<3;k++){m.put("engine_sound_kind",k);SynthSet.vals=SynthSet.read(m);SoundPane.open();save(out,"9_settings_sound"+k+"_engines"+x,rec,model,now,false,false);
                    SoundPane.go(1);save(out,"9_settings_sound"+k+"_tune"+x,rec,model,now,false,false);SoundPane.go(2);save(out,"9_settings_sound"+k+"_fine"+x,rec,model,now,false,false);}
                m.put("engine_sound_kind",0);SynthSet.vals=SynthSet.read(m);rec.setSound(true,0,21,0,SettingsLayout.SOUND_DEFAULT);SoundPane.open(21);save(out,"9_settings_sound3_engines"+x,rec,model,now,false,false);SoundPane.go(1);save(out,"9_settings_sound3_tune"+x,rec,model,now,false,false);SoundPane.go(2);save(out,"9_settings_sound3_fine"+x,rec,model,now,false,false);rec.setSound(true,0,0,0,SettingsLayout.SOUND_DEFAULT);
                SoundPane.go(3);save(out,"9_settings_sound_play"+x,rec,model,now,false,false);}
            com.veloster.i18n.UiText.configure("ko","ko");
            m.put("engine_sound_kind",0);SynthSet.vals=SynthSet.read(m);rec.setSound(false,0,12,0,new int[]{70,100,100,100,100,80,100,0,0,0});SoundPane.open();SoundPane.go(1);save(out,"9_settings_sound_recording",rec,model,now,false,false);
            m.put("engine_sound_kind",1);m.put("engine_sound_a",5);m.put("engine_sound_a_v10_pipe",50);m.put("engine_sound_a_v10_pops",0);m.put("engine_sound_a_v10_turbo",100);SynthSet.vals=SynthSet.read(m);
            SoundPane.open();SoundPane.go(1);save(out,"9_settings_sound1_moved",rec,model,now,false,false);SynthSet.vals=SynthSet.read(null);SoundPane.open();rec.setSound(true,0,0,0,SettingsLayout.SOUND_DEFAULT);
        }
        com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_diag_dev_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");rec.devOpen=false;
        PlatePixels.wide="12가 3456";PlatePixels.narrow="I30N";   // 차량 색 with both plates set by the owner
        rec.setSettings(SettingsLayout.PAINT,"auto",-1,targets);save(out,"9_settings_paint_plates",rec,model,now,false,false);PlatePixels.wide="";PlatePixels.narrow="";
        {   // 글꼴: the stock row, the ten fonts inside the app (each name in its own face), one picked; the next page; a refused head unit
            java.io.File fd=new java.io.File(System.getProperty("preview.root",""),"apps/dashboard/assets/fonts"),fp=new java.io.File(System.getProperty("preview.root",""),"fontpack/fonts");
            int n=1+BundledFonts.FONTS.length;PitRenderer.FontView v=new PitRenderer.FontView();
            v.names=new String[n];v.details=new String[n];v.usable=new boolean[n];v.faces=new android.graphics.Typeface[n];
            v.names[0]="순정 글꼴 (Mobis · Roboto)";v.details[0]="공장 출고 설정";v.usable[0]=true;
            for(int i=0;i<BundledFonts.FONTS.length;i++){BundledFonts.Font b=BundledFonts.FONTS[i];v.names[i+1]=b.name;v.usable[i+1]=true;
                v.details[i+1]=(b.pack?(i==3?"글꼴 팩 필요 · ":"글꼴 팩 · "):"앱에 포함 · ")+(b.kind==BundledFonts.HANDWRITING?"손글씨":b.kind==BundledFonts.MYEONGJO?"명조":"고딕")+" · "+(b.bold!=null?"R·B":"R")+" · 한글 전체"+String.format(java.util.Locale.US," · %.1f MB",b.bytes/1048576.0);
                if(b.pack&&i==3)v.usable[i+1]=false;   // one pack font not on the stick: dimmed
                v.faces[i+1]=android.graphics.Typeface.createFromFile(new java.io.File(b.pack?fp:fd,b.regular));}
            v.scanned=true;v.current=0;v.pick=2;v.currentName=v.names[0];v.free=40265318L;v.root=true;
            v.regular=v.faces[2];v.bold=android.graphics.Typeface.createFromFile(new java.io.File(fd,BundledFonts.FONTS[1].bold));
            rec.setSettings(SettingsLayout.FONT,"auto",-1,targets);rec.setFonts(v);save(out,"9_settings_font",rec,model,now,false,false);
            v.top=6;v.pick=8;v.regular=v.faces[8];v.bold=null;v.pending=true;v.busy=true;save(out,"9_settings_font_page2",rec,model,now,false,false);
            v.top=0;v.pick=0;v.regular=null;v.loading=false;v.busy=false;v.pending=false;v.refusal="확인하지 않은 amossu입니다 (0123456789ab…)";save(out,"9_settings_font_refused",rec,model,now,false,false);
            v.refusal=null;v.pick=1;v.regular=v.faces[1];v.bold=android.graphics.Typeface.createFromFile(new java.io.File(fd,BundledFonts.FONTS[0].bold));
            com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_font_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");
        }
        {   // 플로팅 전체 모양 시안: FORMS 18개를 개요 배경 위에 자동 칸으로 (design overhaul reference)
            int[] FG=FloatPanel.FORMS;
            String[] fs={"card","strip","side","tick","fills","round","dial","twin","bars","pill","gearbox","wedge","shift","vcap","vrpm","tower","hero","diag","music","lyrics"};
            if(fs.length!=FG.length)throw new AssertionError("float gallery names out of step with FloatPanel.FORMS");
            MediaState fm=new MediaState();fm.mode(0x36);fm.update(1,true,"한강 따라 달리는 밤의 드라이브 (Night Drive Remix)",true,"City Lights Band",true,83000,true,214000,false,now);fm.playback(1,1);
            FloatPanel.music(fm.snapshot(now),null);
            int shape0=FloatPanel.shape;boolean glide0=FloatPanel.glideOn;FloatPanel.glideOn=false;FloatPanel.shape=FloatPanel.CARD;   // no glide: every shot here shares one clock, so a bar would never arrive   // 자동 cells: a DCT shows both clutches 4th, a 6MT moves intake up
            if(FloatPanel.resolve(-1,3,VehicleProfile.PETROL_DCT)!=FloatPanel.DCT2)throw new AssertionError("auto: DCT clutches 4th on a DCT");
            if(FloatPanel.resolve(-1,3,VehicleProfile.PETROL_MT)!=Telemetry.INTAKE)throw new AssertionError("auto: a 6MT skips the DCT cell");
            Telemetry.Sample[] gq=model.snapshot(now).clone();   // the log predates the BCM tyre temperatures: example ones, so the tyre cells show them
            {float[] tt={28,29,31,30};for(int w=0;w<4;w++)gq[Telemetry.TIRE_TEMP_FL+w]=new Telemetry.Sample(tt[w],true,false,true,false,0);}
            int count0=FloatPanel.count;
            for(int i=0;i<FG.length;i++){int sh=FG[i],n=FloatPanel.fitCount(sh,4),sz=1;FloatPanel.shape=sh;FloatPanel.count=n;   // each shape's own 자동 cells; count: 배율's screen cap is the window's
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,sz),FloatPanel.defaultY(sh,n,sz));
                FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,sz,gq,VehicleProfile.PETROL_DCT,now);
                ImageIO.write(img,"png",new File(out,"x_floatall_"+fs[i]+".png"));}
            DayNight.oemDim=2;DayNight.HOLD.night=true;   // B 밤: a few shapes at night (the same now: FloatPanel.dayNight does not judge again)
            for(int i=0;i<FG.length;i++){if(i!=0&&i!=5&&i!=9&&i!=18)continue;int sh=FG[i],n=FloatPanel.fitCount(sh,4),sz=1;FloatPanel.shape=sh;FloatPanel.count=n;
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,sz),FloatPanel.defaultY(sh,n,sz));
                FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,sz,gq,VehicleProfile.PETROL_DCT,now);
                ImageIO.write(img,"png",new File(out,"x_floatall_night_"+fs[i]+".png"));}
            DayNight.oemDim=1;DayNight.HOLD.night=false;
            Theme.modeThemeOn=true;   // 모드 테마 (12-11): the floating window in ECO / NORMAL / SPORT, over the page in the same mode
            for(int i=0;i<Math.min(4,FG.length);i++)for(int code:new int[]{3,0,1}){int sh=FG[i],n=FloatPanel.fitCount(sh,4),sz=1;FloatPanel.shape=sh;FloatPanel.count=n;Theme.show(Theme.forMode(code));
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,sz),FloatPanel.defaultY(sh,n,sz));
                FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,sz,gq,VehicleProfile.PETROL_DCT,now);
                ImageIO.write(img,"png",new File(out,"x_floatmode_"+fs[i]+"_"+(code==3?"eco":code==1?"sport":"normal")+".png"));}
            Theme.show(null);Theme.modeThemeOn=false;
            if(ColdRpm.shown>0){int c0=FloatPanel.cells[0];FloatPanel.cells[0]=0;   // 냉간 한계 (PREVIEW_CTEMP): rpm as the first cell, on every shape that has bars or dials
                for(int i=0;i<FG.length;i++){int sh=FG[i],n=FloatPanel.fitCount(sh,4),sz=1;if(sh==FloatPanel.MUSIC||sh==FloatPanel.LYRICS)continue;FloatPanel.shape=sh;FloatPanel.count=n;
                    BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                    new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                    java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,sz),FloatPanel.defaultY(sh,n,sz));
                    FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,sz,gq,VehicleProfile.PETROL_DCT,now);
                    ImageIO.write(img,"png",new File(out,"x_floatcold_"+fs[i]+".png"));}
                FloatPanel.cells[0]=c0;}
            FloatPanel.count=count0;
            {   // the three quiet looks on all 19 shapes; coolant 112 degrees (signals 1 and 2) so the warning colours show, the white body's included
                Telemetry.Sample[] wq=gq.clone();wq[1]=wq[2]=new Telemetry.Sample(112,true,false,true,false,0);
                int[] sk={FloatSkin.CARD,FloatSkin.WHITE,FloatSkin.OEM};String[] skn={"card","white","oem"};int skin0=FloatPanel.skin,night0=FloatPanel.skinNight;
                for(int si=0;si<sk.length;si++){FloatPanel.setActiveSkin(sk[si]);
                    for(int i=0;i<FG.length;i++){int sh=FG[i],n=FloatPanel.fitCount(sh,4);FloatPanel.shape=sh;
                        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                        new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                        java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,1),FloatPanel.defaultY(sh,n,1));
                        FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,1,wq,VehicleProfile.PETROL_DCT,now);
                        ImageIO.write(img,"png",new File(out,"x_floatlook_"+skn[si]+"_"+fs[i]+".png"));}}
                FloatPanel.skin=skin0;FloatPanel.skinNight=night0;}
            {   // 세로 캡슐 with 음악 띠 on and a track playing: its last two rows give way to the track box
                int sh=FloatPanel.VCAP,n=FloatPanel.fitCount(sh,4);FloatPanel.shape=sh;FloatPanel.musicStrip=true;
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,1),FloatPanel.defaultY(sh,n,1));
                FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,1,gq,VehicleProfile.PETROL_DCT,(now/100000)*100000);
                ImageIO.write(img,"png",new File(out,"x_floatall_vcap_music.png"));FloatPanel.musicStrip=false;}
            {   // 변속 알림 steps: 800, 400 and 100 rpm under the shift point (yellow warming to red), then at it (the flash on), side by side
                int tgt=ShiftGuide.target(0,VehicleProfile.PETROL_DCT);int[] rpms={tgt-800,tgt-400,tgt-100,tgt+100};
                if(!Float.isNaN(FloatPanel.shiftLevel(gq,VehicleProfile.PETROL_DCT)))throw new AssertionError("shift light: idle rpm shows nothing");
                String[] sn={"card","vcap","pill"};int[] ss={FloatPanel.CARD,FloatPanel.VCAP,FloatPanel.PILL};
                for(int m=0;m<ss.length;m++){int sh=ss[m],n=FloatPanel.fitCount(sh,4);FloatPanel.shape=sh;int w=FloatPanel.width(sh,n,1),h=FloatPanel.height(sh,n,1),x0=FloatPanel.defaultX(sh,n,1),y0=FloatPanel.defaultY(sh,n,1);
                    int pad=10,cw=w+2*pad,ch=Math.min(480,h+2*pad);BufferedImage strip=new BufferedImage(cw*rpms.length+8*(rpms.length-1),ch,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D sg=strip.createGraphics();sg.setColor(new java.awt.Color(0x282828));sg.fillRect(0,0,strip.getWidth(),ch);
                    for(int st=0;st<rpms.length;st++){Telemetry.Sample[] sq=gq.clone();sq[0]=new Telemetry.Sample(rpms[st],true,false,true,false,0);sq[8]=new Telemetry.Sample(3,true,false,true,false,0);
                        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                        new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                        java.awt.Graphics2D g2=img.createGraphics();g2.translate(x0,y0);
                        FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,1,sq,VehicleProfile.PETROL_DCT,now-now%180);
                        int cx=Math.max(0,x0-pad),cy=Math.max(0,y0-pad);sg.drawImage(img.getSubimage(cx,cy,Math.min(cw,800-cx),Math.min(ch,480-cy)),st*(cw+8),0,null);}
                    ImageIO.write(strip,"png",new File(out,"x_floatstage_"+sn[m]+".png"));}}
            {   // 변속 번쩍임: 6,500 rpm in 3rd (over the default shift point), the flash's on phase
                Telemetry.Sample[] hq=gq.clone();hq[0]=new Telemetry.Sample(6500,true,false,true,false,0);hq[8]=new Telemetry.Sample(3,true,false,true,false,0);
                long on=now-now%180;
                for(int i=0;i<FG.length;i++){int sh=FG[i],n=FloatPanel.fitCount(sh,4),sz=1;FloatPanel.shape=sh;
                    BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                    new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                    java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,sz),FloatPanel.defaultY(sh,n,sz));
                    FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,sz,hq,VehicleProfile.PETROL_DCT,on);
                    ImageIO.write(img,"png",new File(out,"x_floatflash_"+fs[i]+".png"));}}
            FloatPanel.shape=shape0;FloatPanel.glideOn=glide0;
            FloatPanel.music(null,null);
        }
        com.veloster.i18n.UiText.configure("en","ko");   // English: the longer words must still fit
        for(int k:new int[]{SettingsLayout.SCREENS,SettingsLayout.FLOAT,SettingsLayout.SOUND,SettingsLayout.PAINT,SettingsLayout.LANG}){rec.setSettings(k,"auto",-1,targets);save(out,"9_settings_"+cats[k]+"_en",rec,model,now,false,false);}
        com.veloster.i18n.UiText.configure("ko","ko");
        rec.setSettings(SettingsLayout.SCREENS,"auto",-1,targets);rec.setOrder(null,62);rec.setScreenDrag(2,250);save(out,"9_settings_screens_drag",rec,model,now,false,false);rec.setScreenDrag(-1,0);
        rec.setOrder(null,62*4.5f);save(out,"9_settings_screens_line",rec,model,now,false,false);   // the favourites line between the 7th and 8th screen
        com.veloster.i18n.UiText.configure("en","en");save(out,"9_settings_screens_line_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");rec.setOrder(null,0);
        rec.setPicker(true,true,(1L<<9)|(1L<<13)|(1L<<20));rec.setOrder(null,SettingsLayout.maxScreenScroll());save(out,"9_settings_screens_off",rec,model,now,false,false);   // three screens off: under the 미사용 line at the bottom
        com.veloster.i18n.UiText.configure("en","en");save(out,"9_settings_screens_off_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");rec.setPicker(true,true,0);rec.setOrder(null,0);
        {   // the floating window (FloatPanel): shapes, cell counts and sizes over the 개요 page standing in for another app
            int[][] combos={{1,4,1},{1,4,3},{1,2,1},{1,1,2},{2,4,1},{2,2,0},{3,4,1},{3,2,2}};
            String[] cn={"card4","card4_xl","card2","card1_l","strip4","strip2_s","side4","side2_l"};FloatPanel.cells[2]=-1;
            for(int ci=0;ci<combos.length;ci++){int sh=combos[ci][0],n=combos[ci][1],sz=combos[ci][2];
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,sz),FloatPanel.defaultY(sh,n,sz));
                FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,sz,model.snapshot(now),VehicleProfile.PETROL_DCT,now);ImageIO.write(img,"png",new File(out,"x_float_"+cn[ci]+".png"));}
            for(String lg:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lg,lg);FloatPanel.cells[2]=Telemetry.DCT_LIFE_LOW;FloatPanel.cells[3]=Telemetry.DCT_LIFE_ODD;   // DCT 클러치 잔량: the lower one, and the odd clutch
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(1,4,1),FloatPanel.defaultY(1,4,1));
                FloatPanel.draw(new android.graphics.Canvas(g2),1,4,1,model.snapshot(now),VehicleProfile.PETROL_DCT,now);ImageIO.write(img,"png",new File(out,"x_float_card4_dct_life_"+lg+".png"));
                FloatPanel.cells[2]=-1;FloatPanel.cells[3]=-1;}
            com.veloster.i18n.UiText.configure("ko","ko");
            {   // music: the 음악 띠 under four shapes and the 음악 shape (1 and 2 cells, two sizes, nothing playing)
                MediaState mm=new MediaState();mm.mode(0x36);mm.update(1,true,"한강 따라 달리는 밤의 드라이브 (Night Drive Remix)",true,"City Lights Band",true,83000,true,214000,false,now);mm.playback(1,1);
                MediaState none=new MediaState();
                Object[][] mc={{FloatPanel.CARD,4,1,true,"strip_card"},{FloatPanel.STRIP,4,1,true,"strip_strip"},{FloatPanel.SIDE,2,1,true,"strip_side"},{FloatPanel.ROUND,4,1,true,"strip_round"},
                    {FloatPanel.MUSIC,2,1,true,"shape2"},{FloatPanel.MUSIC,1,1,true,"shape1"},{FloatPanel.MUSIC,2,2,true,"shape2_large"},{FloatPanel.MUSIC,2,1,false,"shape_none"},{FloatPanel.CARD,4,1,false,"strip_none"}};
                for(Object[] m:mc){int sh=(Integer)m[0],n=(Integer)m[1],sz=(Integer)m[2];FloatPanel.musicStrip=sh!=FloatPanel.MUSIC;FloatPanel.music(((Boolean)m[3]?mm:none).snapshot(now),null);
                    BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                    java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(sh,n,sz),FloatPanel.defaultY(sh,n,sz));
                    FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,sz,model.snapshot(now),VehicleProfile.PETROL_DCT,now);ImageIO.write(img,"png",new File(out,"x_float_music_"+m[4]+".png"));}
                {FloatPanel.musicStrip=false;FloatPanel.music(mm.snapshot(now),null);FloatPanel.cells[0]=Telemetry.BOOST;FloatPanel.cells[1]=0;   // vacuum beside the rpm: the large value gives way
                 Telemetry.Sample[] vq=model.snapshot(now);vq[Telemetry.BOOST]=new Telemetry.Sample(-0.65f,true,false,true,false,0);vq[0]=new Telemetry.Sample(1561,true,false,true,false,0);
                 BufferedImage img=new BufferedImage(300,140,BufferedImage.TYPE_INT_RGB);FloatPanel.draw(new android.graphics.Canvas(img.createGraphics()),FloatPanel.MUSIC,2,1,vq,VehicleProfile.PETROL_DCT,now);
                 ImageIO.write(img,"png",new File(out,"x_float_music_shape2_vacuum.png"));FloatPanel.cells[0]=-1;FloatPanel.cells[1]=-1;}
                {android.graphics.Bitmap cover=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888);{android.graphics.Canvas cc=new android.graphics.Canvas(cover);android.graphics.Paint cp=new android.graphics.Paint(1);
                    cp.setColor(0xff7a3cc8);cc.drawRect(0,0,64,64,cp);cp.setColor(0xffffc04a);cc.drawCircle(40,26,18,cp);cp.setColor(0xff1b1030);cc.drawRect(0,46,64,64,cp);}   // a stand-in album cover
                 FloatPanel.musicStrip=true;FloatPanel.music(mm.snapshot(now),cover);int sk0=FloatPanel.skin,night0=FloatPanel.skinNight;   // the 음악 띠 in every 색감, still and scrolled 2.5 s on
                 for(int sk=0;sk<FloatSkin.NAMES.length;sk++)for(long dt:new long[]{0,2500}){FloatPanel.setActiveSkin(sk);int w=FloatPanel.width(FloatPanel.CARD,4,1),h=FloatPanel.height(FloatPanel.CARD,4,1);
                     BufferedImage img=new BufferedImage(w+20,h+20,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();g2.setColor(new java.awt.Color(0x6a7d8a));g2.fillRect(0,0,w+20,h+20);g2.translate(10,10);
                     long t0=(now/100000)*100000;FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.CARD,4,1,model.snapshot(now),VehicleProfile.PETROL_DCT,t0+dt);ImageIO.write(img,"png",new File(out,"x_float_music_strip_skin"+sk+"_"+dt+".png"));}
                 for(int sk=0;sk<FloatSkin.NAMES.length;sk++){FloatPanel.setActiveSkin(sk);FloatPanel.musicStrip=false;int w=FloatPanel.width(FloatPanel.MUSIC,2,1),h=FloatPanel.height(FloatPanel.MUSIC,2,1);   // the 음악 shape in every 색감
                     BufferedImage img=new BufferedImage(w+20,h+20,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();g2.setColor(new java.awt.Color(0x6a7d8a));g2.fillRect(0,0,w+20,h+20);g2.translate(10,10);
                     FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.MUSIC,2,1,model.snapshot(now),VehicleProfile.PETROL_DCT,now);ImageIO.write(img,"png",new File(out,"x_float_music_shape_skin"+sk+".png"));}
                 for(int sh:new int[]{FloatPanel.SIDE,FloatPanel.TOWER}){FloatPanel.setActiveSkin(0);FloatPanel.musicStrip=true;FloatPanel.music(mm.snapshot(now),cover);int[] cs=FloatPanel.counts(sh);int n=cs[cs.length-1];   // narrow shapes: the strip is words only
                     int w=FloatPanel.width(sh,n,1),h=FloatPanel.height(sh,n,1);BufferedImage img=new BufferedImage(w+16,h+16,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();g2.setColor(new java.awt.Color(0x6a7d8a));g2.fillRect(0,0,w+16,h+16);g2.translate(8,8);
                     FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,1,model.snapshot(now),VehicleProfile.PETROL_DCT,(now/100000)*100000);ImageIO.write(img,"png",new File(out,"x_float_music_narrow_"+sh+".png"));}
                 FloatPanel.skin=sk0;FloatPanel.skinNight=night0;}
                FloatPanel.musicStrip=false;FloatPanel.music(null,null);}
            {   // the three graphs, the line filled from the last 30 s of the drive (a sample every 0.5 s)
                Telemetry hm=new Telemetry();long t0=now-30000;int from=Math.max(0,last-(int)(31000/step));
                for(int q2=0;q2<=last;q2++){long tq=1_000_000+q2*step;feed(hm,raw.get(q2),tq);if(q2>=from&&(q2-from)%Math.max(1,(int)(500/step))==0)FloatPanel.draw(new android.graphics.Canvas(new BufferedImage(400,300,BufferedImage.TYPE_INT_ARGB).createGraphics()),FloatPanel.CARD,4,2,hm.snapshot(tq),VehicleProfile.PETROL_DCT,tq);}
                FloatPanel.graphs[0]=FloatPanel.LINE;FloatPanel.graphs[1]=FloatPanel.BAR;FloatPanel.graphs[2]=FloatPanel.LED;FloatPanel.graphs[3]=FloatPanel.LINE;FloatPanel.cells[3]=0;
                for(int[] cb:new int[][]{{1,4,2},{2,4,1}}){BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                    new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                    java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(cb[0],cb[1],cb[2]),FloatPanel.defaultY(cb[0],cb[1],cb[2]));
                    FloatPanel.draw(new android.graphics.Canvas(g2),cb[0],cb[1],cb[2],hm.snapshot(1_000_000+last*step),VehicleProfile.PETROL_DCT,1_000_000+last*step);ImageIO.write(img,"png",new File(out,"x_float_graphs_"+(cb[0]==1?"card":"strip")+".png"));}
                {   // no values yet (the car just woke): every cell the value alone, large and centred
                    BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                    java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(1,4,2),FloatPanel.defaultY(1,4,2));
                    FloatPanel.draw(new android.graphics.Canvas(g2),1,4,2,new Telemetry().snapshot(now),VehicleProfile.PETROL_DCT,now+1);ImageIO.write(img,"png",new File(out,"x_float_graphs_empty.png"));}
                FloatPanel.cells[3]=-1;
                {   // FloatPanel.tick: a redraw only when the window would look different
                    Telemetry.Sample[] e=new Telemetry().snapshot(now);int[] keep=FloatPanel.graphs.clone();java.util.Arrays.fill(FloatPanel.graphs,FloatPanel.BAR);long ft0=now+100000;
                    FloatPanel.tick(4,1,e,VehicleProfile.PETROL_DCT,ft0);
                    if(FloatPanel.tick(4,1,e,VehicleProfile.PETROL_DCT,ft0+50)||FloatPanel.tick(4,1,e,VehicleProfile.PETROL_DCT,ft0+2000))throw new AssertionError("float tick: nothing changed, no draw");
                    FloatPanel.graphs[0]=FloatPanel.LINE;
                    if(!FloatPanel.tick(4,1,e,VehicleProfile.PETROL_DCT,ft0+2050))throw new AssertionError("float tick: a graph changed, draw");
                    if(FloatPanel.tick(4,1,e,VehicleProfile.PETROL_DCT,ft0+2100))throw new AssertionError("float tick: same line sample, no draw");
                    if(!FloatPanel.tick(4,1,e,VehicleProfile.PETROL_DCT,ft0+2700))throw new AssertionError("float tick: a new line sample, draw");
                    if(!FloatPanel.tick(4,1,model.snapshot(now),VehicleProfile.PETROL_DCT,ft0+2750))throw new AssertionError("float tick: values changed, draw");
                    FloatPanel.tick(4,1,new Telemetry.Sample[e.length],VehicleProfile.DIESEL_DCT,ft0+2800);   // no sample for a signal: like no value, no crash
                    FloatPanel.track(4,model.snapshot(now),VehicleProfile.PETROL_DCT,ft0+2850);
                    System.arraycopy(keep,0,FloatPanel.graphs,0,4);}
            }
            FloatPanel.shape=FloatPanel.CARD;FloatPanel.count=2;   // the settings shot below shows the window on, two cells
        }
        {   // the 플로팅 pane: on with four cells, then a cell's chooser open (cell 2, the line graph picked)
            FloatPanel.shape=FloatPanel.CARD;FloatPanel.count=4;FloatPanel.graphs[1]=FloatPanel.LINE;FloatPanel.graphs[2]=FloatPanel.LED;
            rec.setSettings(SettingsLayout.FLOAT,"auto",-1,targets);rec.setFloatEdit(-1,0,-1,0,0);save(out,"9_settings_float_on",rec,model,now,false,false);
            com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_float_on_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");
            rec.setFloatEdit(1,1,2,FloatPanel.LINE,1);save(out,"9_settings_float_sheet",rec,model,now,false,false);rec.setFloatEdit(1,1,7,FloatPanel.BAR,4);save(out,"9_settings_float_sheet_drive",rec,model,now,false,false);rec.setFloatEdit(1,1,FloatSettings.ECO_NOW,FloatPanel.BAR,2);save(out,"9_settings_float_sheet_fuel",rec,model,now,false,false);rec.setFloatEdit(-1,0,-1,0,0);   // 계산 값 (12-10): the trip after 터보·연료's readings
            FloatPanel.shape=FloatPanel.STRIP;save(out,"9_settings_float_strip",rec,model,now,false,false);FloatPanel.shape=FloatPanel.CARD;
            FloatPanel.setActiveSkin(0);FloatPanel.shape=FloatPanel.ROUND;save(out,"9_settings_float_round",rec,model,now,false,false);
            rec.setFloatEdit(0,0,-1,0,2);save(out,"9_settings_float_round_sheet",rec,model,now,false,false);rec.setFloatEdit(-1,0,-1,0,0);
            for(int[] cb:new int[][]{{4,1},{2,2},{1,3}}){int n=cb[0],sz=cb[1];   // round gauges over the 개요 page
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);new PitRenderer().draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now);
                java.awt.Graphics2D g2=img.createGraphics();g2.translate(FloatPanel.defaultX(FloatPanel.ROUND,n,sz),FloatPanel.defaultY(FloatPanel.ROUND,n,sz));
                FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.ROUND,n,sz,model.snapshot(now),VehicleProfile.PETROL_DCT,now);ImageIO.write(img,"png",new File(out,"x_float_round"+n+"_"+sz+".png"));}
            FloatPanel.shape=FloatPanel.CARD;FloatPanel.setActiveSkin(0);
            for(int al=0;al<FloatPanel.ALPHA_NAMES.length;al++){FloatPanel.alpha=al;   // 투명도, over a bright striped ground so it shows
                BufferedImage img=new BufferedImage(260,140,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();
                for(int sx=0;sx<260;sx+=20){g2.setColor(new java.awt.Color(sx/20%2==0?0x6fa86a:0xd8d2b8));g2.fillRect(sx,0,20,140);}g2.translate(6,6);
                FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.CARD,4,1,model.snapshot(now),VehicleProfile.PETROL_DCT,now);ImageIO.write(img,"png",new File(out,"x_float_alpha_"+al+".png"));}
            FloatPanel.alpha=1;
            // 스킨: every skin as a 4-cell card over a map-like ground (1 and 2 cells, strip, side, big size for two of them)
            for(int sk=0;sk<FloatPanel.skinCount();sk++){FloatPanel.setActiveSkin(sk);
                for(int[] v:new int[][]{{FloatPanel.CARD,4,1},{FloatPanel.STRIP,4,1},{FloatPanel.SIDE,2,0},{FloatPanel.CARD,1,3}}){int sh=v[0],n=v[1],sz=v[2];
                    int w=FloatPanel.width(sh,n,sz),hh=FloatPanel.height(sh,n,sz);
                    BufferedImage img=new BufferedImage(w+24,hh+24,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();
                    g2.setColor(new java.awt.Color(0xe2ded2));g2.fillRect(0,0,w+24,hh+24);g2.setColor(new java.awt.Color(0xffffff));for(int sx=-hh;sx<w+24;sx+=46)g2.fillPolygon(new int[]{sx,sx+8,sx+8+hh+24,sx+hh+24},new int[]{0,0,hh+24,hh+24},4);
                    g2.setColor(new java.awt.Color(0x2f7df0));g2.fillRect(0,(hh+24)/2,w+24,7);g2.translate(12,12);
                    FloatPanel.draw(new android.graphics.Canvas(g2),sh,n,sz,model.snapshot(now),VehicleProfile.PETROL_DCT,now);
                    ImageIO.write(img,"png",new File(out,"x_float_skin_"+sk+"_"+sh+n+sz+".png"));}}
            // the layouts: each with 4 (and the pill and the dial with 2 / 1) in the plain look and three skins
            for(int f:new int[]{FloatPanel.PILL,FloatPanel.HERO,FloatPanel.GEARBOX,FloatPanel.DIAG,FloatPanel.DIAL,FloatPanel.SHIFT,FloatPanel.TICK,FloatPanel.FILLS,FloatPanel.BARS,FloatPanel.TWIN,FloatPanel.WEDGE,FloatPanel.TOWER})for(int sk:new int[]{0,1,4,8,6,7})for(int n:new int[]{4,2,1}){
                if(n!=4&&sk!=0||!FloatPanel.fits(f,n))continue;FloatPanel.setActiveSkin(sk);FloatPanel.count=n;int w=FloatPanel.width(f,n,1),hh=FloatPanel.height(f,n,1);
                BufferedImage img=new BufferedImage(w+24,hh+24,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();
                g2.setColor(new java.awt.Color(0xe2ded2));g2.fillRect(0,0,w+24,hh+24);g2.setColor(new java.awt.Color(0xffffff));for(int sx=-hh;sx<w+24;sx+=46)g2.fillPolygon(new int[]{sx,sx+8,sx+8+hh+24,sx+hh+24},new int[]{0,0,hh+24,hh+24},4);
                g2.setColor(new java.awt.Color(0x2f7df0));g2.fillRect(0,(hh+24)/2,w+24,7);g2.translate(12,12);
                FloatPanel.draw(new android.graphics.Canvas(g2),f,n,1,model.snapshot(now),VehicleProfile.PETROL_DCT,now);
                ImageIO.write(img,"png",new File(out,"x_float_form_"+f+"_"+sk+"_"+n+".png"));}
            FloatPanel.count=4;FloatPanel.setActiveSkin(0);
            {   // partial redraw: the kept bitmap + the moving part must look like the whole drawing, every shape x look x count, two cell sets
                int[] keepC=FloatPanel.cells.clone(),keepG=FloatPanel.graphs.clone();int bad=0,checked=0;StringBuilder why=new StringBuilder();
                for(int variant=0;variant<2;variant++){
                    if(variant==1){FloatPanel.cells[0]=FloatPanel.QUAD_P;FloatPanel.graphs[1]=FloatPanel.LED;FloatPanel.graphs[2]=FloatPanel.NUM;FloatPanel.graphs[3]=FloatPanel.LINE;}
                    for(int f:FloatPanel.FORMS)for(int sk=0;sk<FloatPanel.skinCount();sk++)for(int n:FloatPanel.counts(f)){
                        FloatPanel.setActiveSkin(sk);FloatPanel.count=n;int w=FloatPanel.width(f,n,1),hh=FloatPanel.height(f,n,1);BufferedImage[] im=new BufferedImage[2];
                        for(int m=0;m<2;m++){FloatPanel.layerOn=m==1;
                            for(int rep=0;rep<2;rep++){BufferedImage img=new BufferedImage(w,hh,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();   // twice: the bitmap is built, the bars have landed
                                for(int sx=0;sx<w;sx+=10){g2.setColor(new java.awt.Color(sx/10%2==0?0x6fa86a:0xd8d2b8));g2.fillRect(sx,0,10,hh);}
                                FloatPanel.draw(new android.graphics.Canvas(g2),f,n,1,model.snapshot(now),VehicleProfile.PETROL_DCT,now);im[m]=img;}}
                        int diff=0,worst=0;for(int yy=0;yy<hh;yy++)for(int xx=0;xx<w;xx++){int c0=im[0].getRGB(xx,yy),c1=im[1].getRGB(xx,yy);
                            int dd=Math.max(Math.abs((c0>>16&255)-(c1>>16&255)),Math.max(Math.abs((c0>>8&255)-(c1>>8&255)),Math.abs((c0&255)-(c1&255))));worst=Math.max(worst,dd);if(dd>3)diff++;}
                        checked++;if(diff>0){if(bad++<400)why.append(" shape="+f+" look="+sk+" n="+n+" v="+variant+": "+diff+" px (worst "+worst+")");
                            if(bad<=3){ImageIO.write(im[0],"png",new File(out,"x_layer_whole_"+f+"_"+sk+"_"+n+".png"));ImageIO.write(im[1],"png",new File(out,"x_layer_split_"+f+"_"+sk+"_"+n+".png"));}}}}
                FloatPanel.layerOn=true;System.arraycopy(keepC,0,FloatPanel.cells,0,4);System.arraycopy(keepG,0,FloatPanel.graphs,0,4);FloatPanel.setActiveSkin(0);FloatPanel.count=4;
                System.out.println("partial redraw: "+checked+" windows, "+bad+" differ"+why);
                if(bad>0&&!Boolean.getBoolean("preview.lenient"))throw new AssertionError("partial redraw differs from the whole drawing:"+why);}   // PREVIEW_LENIENT=1: printed only, the later screens still drawn
            {   // where bars start: boost from the left end (0 bar idle, then +0.8), lateral G and steering from the middle (left turn)
                int[] keepC=FloatPanel.cells.clone();FloatPanel.cells[0]=Telemetry.BOOST;FloatPanel.cells[1]=11;FloatPanel.cells[2]=Telemetry.STEERING;FloatPanel.cells[3]=2;
                Telemetry.Sample[] ex=FloatPanel.example().clone();ex[11]=new Telemetry.Sample(-.4f,true,false,true,false,0);ex[Telemetry.STEERING]=new Telemetry.Sample(-90,true,false,true,false,0);
                for(float bv:new float[]{-.6f,0,.8f,1.8f}){ex[Telemetry.BOOST]=new Telemetry.Sample(bv,true,false,true,false,0);
                    for(int[] v:new int[][]{{FloatPanel.ROUND,0},{FloatPanel.DIAL,0},{FloatPanel.TWIN,0},{FloatPanel.CARD,0},{FloatPanel.CARD,1},{FloatPanel.CARD,2},{FloatPanel.FILLS,0}}){
                        int f=v[0];FloatPanel.setActiveSkin(v[1]);int w=FloatPanel.width(f,4,1),hh=FloatPanel.height(f,4,1);
                        BufferedImage img=new BufferedImage(w+24,hh+24,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();
                        g2.setColor(new java.awt.Color(0x2a3036));g2.fillRect(0,0,w+24,hh+24);g2.translate(12,12);
                        FloatPanel.drawStill(new android.graphics.Canvas(g2),f,4,1,ex,VehicleProfile.PETROL_DCT,now);
                        ImageIO.write(img,"png",new File(out,"x_float_zero_"+f+"_"+v[1]+"_"+(bv<0?"a_idle":bv==0?"b_zero":bv<1?"c_08":"d_13")+".png"));}}
                // text against needles and rings: every shape at idle after a +1.3 bar pull (so the peaks show), in the plain and 8-bit looks
                for(int f:FloatPanel.FORMS)for(int sk:new int[]{0,6}){FloatPanel.setActiveSkin(sk);int w=FloatPanel.width(f,4,1),hh=FloatPanel.height(f,4,1);
                    BufferedImage img=new BufferedImage(w+24,hh+24,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();
                    g2.setColor(new java.awt.Color(0x2a3036));g2.fillRect(0,0,w+24,hh+24);g2.translate(12,12);
                    ex[Telemetry.BOOST]=new Telemetry.Sample(1.3f,true,false,true,false,0);FloatPanel.draw(new android.graphics.Canvas(new BufferedImage(w,hh,BufferedImage.TYPE_INT_RGB).createGraphics()),f,4,1,ex,VehicleProfile.PETROL_DCT,now);
                    ex[Telemetry.BOOST]=new Telemetry.Sample(-.6f,true,false,true,false,0);FloatPanel.draw(new android.graphics.Canvas(new BufferedImage(w,hh,BufferedImage.TYPE_INT_RGB).createGraphics()),f,4,1,ex,VehicleProfile.PETROL_DCT,now+1000);
                    FloatPanel.draw(new android.graphics.Canvas(g2),f,4,1,ex,VehicleProfile.PETROL_DCT,now+1200);   // the needles have glided to idle
                    ImageIO.write(img,"png",new File(out,"x_float_occl_"+f+"_"+sk+".png"));}
                System.arraycopy(keepC,0,FloatPanel.cells,0,4);FloatPanel.setActiveSkin(0);}
            {   // 타이어 4개: pressure and temperature cells in the plain card, three skins, the round gauge and two layouts
                int[] keepC=FloatPanel.cells.clone();FloatPanel.cells[0]=FloatPanel.QUAD_P;FloatPanel.cells[1]=FloatPanel.QUAD_T;
                for(int[] v:new int[][]{{FloatPanel.CARD,0},{FloatPanel.CARD,1},{FloatPanel.CARD,6},{FloatPanel.CARD,4},{FloatPanel.ROUND,0},{FloatPanel.HERO,0},{FloatPanel.GEARBOX,1}}){
                    int f=v[0];FloatPanel.setActiveSkin(v[1]);int w=FloatPanel.width(f,4,1),hh=FloatPanel.height(f,4,1);
                    BufferedImage img=new BufferedImage(w+24,hh+24,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=img.createGraphics();
                    g2.setColor(new java.awt.Color(0xe2ded2));g2.fillRect(0,0,w+24,hh+24);g2.translate(12,12);
                    FloatPanel.drawStill(new android.graphics.Canvas(g2),f,4,1,model.snapshot(now),VehicleProfile.PETROL_DCT,now);
                    ImageIO.write(img,"png",new File(out,"x_float_quad_"+f+"_"+v[1]+".png"));}
                System.arraycopy(keepC,0,FloatPanel.cells,0,4);FloatPanel.setActiveSkin(0);}
            FloatPanel.shape=FloatPanel.HERO;rec.setFloatEdit(-1,0,-1,0,0);save(out,"9_settings_float_form",rec,model,now,false,false);
            rec.setFloatEdit(SettingsLayout.FORM_SHEET,0,-1,0,0);save(out,"9_settings_float_form_sheet",rec,model,now,false,false);rec.setFloatEdit(-1,0,-1,0,0);
            FloatPanel.shape=FloatPanel.LYRICS;FloatPanel.count=1;FloatPanel.lyricBar=Telemetry.BOOST;save(out,"9_settings_float_lyrics",rec,model,now,false,false);   // 가사: the 음악 띠 chip is the 가사 막대 one
            rec.setFloatEdit(SettingsLayout.BAR_SHEET,0,-1,0,0);save(out,"9_settings_float_lyric_bar_sheet",rec,model,now,false,false);rec.setFloatEdit(-1,0,-1,0,0);FloatPanel.lyricBar=0;FloatPanel.count=4;
            FloatPanel.shape=FloatPanel.GEARBOX;FloatPanel.count=2;FloatPanel.setActiveSkin(1);save(out,"9_settings_float_gear2",rec,model,now,false,false);   // 단수 중심: 2 or 4, the 1 dim
            rec.setFloatEdit(SettingsLayout.SKIN_SHEET,0,-1,0,0);save(out,"9_settings_float_look_gear2",rec,model,now,false,false);rec.setFloatEdit(-1,0,-1,0,0);FloatPanel.count=4;FloatPanel.shape=FloatPanel.CARD;
            FloatPanel.skin=FloatPanel.AUTO;FloatPanel.screen=5;rec.setFloatEdit(-1,0,-1,0,0);save(out,"9_settings_float_skin",rec,model,now,false,false);   // 계기판 따라 on the 레이스 screen
            FloatPanel.setActiveSkin(1);rec.setFloatEdit(SettingsLayout.SKIN_SHEET,0,-1,0,0);save(out,"9_settings_float_skin_sheet",rec,model,now,false,false);FloatPanel.skin=FloatPanel.AUTO;
            rec.setFloatEdit(0,0,-1,0,1);save(out,"9_settings_float_skin_cell",rec,model,now,false,false);rec.setFloatEdit(-1,0,-1,0,0);FloatPanel.setActiveSkin(0);FloatPanel.screen=0;
            {   // 색감 row: 자동 / 낮 / 밤 with a day look and a night look (night now: the night chip lit), 계기판 따라, round gauges, English
                FloatPanel.skin=0;FloatPanel.skinDay=FloatSkin.WHITE;FloatPanel.skinNight=FloatSkin.CARD;String[] dns={"auto","day","night"};
                for(int d=0;d<3;d++){FloatPanel.dn=d;save(out,"9_settings_float_dn_"+dns[d],rec,model,now,false,false);}
                FloatPanel.dn=DayNight.AUTO;FloatPanel.skin=FloatPanel.AUTO;FloatPanel.screen=5;save(out,"9_settings_float_dn_follow",rec,model,now,false,false);FloatPanel.skin=0;FloatPanel.screen=0;
                FloatPanel.shape=FloatPanel.ROUND;save(out,"9_settings_float_dn_round",rec,model,now,false,false);FloatPanel.shape=FloatPanel.CARD;
                FloatPanel.skinNight=7;com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_float_dn_en",rec,model,now,false,false);
                rec.setFloatEdit(SettingsLayout.SKIN_SHEET,0,-1,0,0);save(out,"9_settings_float_skin_sheet_en",rec,model,now,false,false);rec.setFloatEdit(-1,0,-1,0,0);com.veloster.i18n.UiText.configure("ko","ko");   // the longest English look: Cassette
                FloatPanel.skinNight=FloatSkin.CARD;rec.setFloatEdit(SettingsLayout.SKIN_SHEET_DAY,0,-1,0,0);save(out,"9_settings_float_skin_sheet_day",rec,model,now,false,false);rec.setFloatEdit(-1,0,-1,0,0);
                FloatPanel.dn=DayNight.NIGHT;FloatPanel.skinDay=FloatSkin.WHITE;FloatPanel.setActiveSkin(0);}
            FloatPanel.skin=FloatPanel.AUTO;FloatPanel.screen=5;int fs5=FloatPanel.skinNow();FloatPanel.screen=0;int fs0=FloatPanel.skinNow();FloatPanel.setActiveSkin(0);if(fs5!=1||fs0!=0)throw new AssertionError("계기판 따라: 레이스 → 레이스 스킨, 전체 조망 → 기본");
            // this car's values only: a petrol DCT drops the DPF pair, a 6MT the DCT clutches, a diesel keeps all
            for(int gg:FloatPanel.groups(VehicleProfile.PETROL_DCT)){int[] vs=FloatPanel.group(gg,VehicleProfile.PETROL_DCT);
                if(vs.length>SettingsLayout.S_MAX_VALUES)throw new AssertionError("float chooser: group "+gg+" has more readings than the sheet shows");
                for(int sg:vs)if(sg==Telemetry.DPF_SOOT||sg==Telemetry.DPF_TEMP)throw new AssertionError("float chooser: no DPF on a petrol");}
            for(int gg:FloatPanel.groups(VehicleProfile.PETROL_MT))for(int sg:FloatPanel.group(gg,VehicleProfile.PETROL_MT))if(sg==Telemetry.CLUTCH_ODD)throw new AssertionError("float chooser: no DCT clutch on a 6MT");
            for(int gg:FloatPanel.groups(VehicleProfile.DIESEL_DCT))if(FloatPanel.group(gg,VehicleProfile.DIESEL_DCT).length>SettingsLayout.S_MAX_VALUES)throw new AssertionError("float chooser: diesel group too long");
            FloatPanel.cells[0]=Telemetry.DPF_SOOT;if(FloatPanel.signal(0,VehicleProfile.PETROL_DCT)!=Telemetry.BOOST)throw new AssertionError("float: a saved DPF cell falls back to 자동 on a petrol");FloatPanel.cells[0]=-1;
            FloatPanel.graphs[1]=FloatPanel.BAR;FloatPanel.graphs[2]=FloatPanel.BAR;FloatPanel.count=2;
        }
        rec.setBeep(true,2,70,new int[]{0,2,-1},1);rec.setSettings(SettingsLayout.RPM,"auto",-1,targets);SettingsLayout.floatBeep=true;save(out,"9_settings_rpm_beep",rec,model,now,false,false);SettingsLayout.floatBeep=false;rec.setBeep(false,0,70,new int[]{-1,-1,-1},0);
        rec.setModeOptions(true,true);rec.setSettings(SettingsLayout.MODE,"auto",-1,targets);save(out,"9_settings_mode_on",rec,model,now,false,false);
        rec.setSettings(SettingsLayout.MODE,"auto",0,targets);save(out,"9_settings_mode_pick",rec,model,now,false,false);
        {Telemetry.Sample[] q=model.snapshot(now);q[7]=new Telemetry.Sample(103,true,false,true,false,0);   // GPS speed calibration off / on: the speedometer's 103 shown as a true 100
         for(int on=0;on<2;on++){Telemetry.speedScale=on==1?0.971f:1;BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
          new PitRenderer().draw(c,800,480,false,model,now,0,false,null);android.graphics.Paint bg=new android.graphics.Paint(1);bg.setColor(Theme.current().map(0xff040506));c.drawRect(0,53,800,480,bg);
          new RaceRenderer().draw(c,q,ShiftGuide.evaluate(q,ShiftGuide.target(0,VehicleProfile.PETROL_DCT),VehicleProfile.PETROL_DCT,now),now,rec.stats(),VehicleProfile.PETROL_DCT,false,null,null);
          ImageIO.write(img,"png",new File(out,on==1?"x_speedcal_on.png":"x_speedcal_off.png"));}Telemetry.speedScale=1;}
        rec.setSpeedCal(true,0.968f,1240);rec.setSettings(SettingsLayout.LANG,"auto",-1,targets);save(out,"9_settings_diag_speedcal",rec,model,now,false,false);rec.setSpeedCal(false,0.968f,1240);save(out,"9_settings_diag_speedcal_off",rec,model,now,false,false);rec.setSpeedCal(false,Float.NaN,35);save(out,"9_settings_diag_measuring",rec,model,now,false,false);rec.setSpeedCal(false,Float.NaN,0);rec.setSettings(SettingsLayout.DIAG,"auto",-1,targets);save(out,"9_settings_diag_rows",rec,model,now,false,false);   // GPS speed calibration learned, on; then 진단 itself
        rec.setPicker(false,false,0);rec.setModeOptions(false,false);
        // Missing signals (empty model) and a 6MT profile, drawn straight through ClusterRenderer.
        Telemetry none=new Telemetry();
        for(int i=0;i<layouts.length;i++)cluster(out,"x_"+layouts[i].substring(3)+"_empty",i,none,now,new DriveStats(),VehicleProfile.PETROL_DCT);
        cluster(out,"x_cluster_mt",0,model,now,rec.stats(),VehicleProfile.PETROL_MT);
        // Taxi right panel: the radio during a trip (sample track), the receipt after 운행 종료 (x_cluster_taxi_empty: 운행 시작).
        MediaState ms=new MediaState();ms.mode(0x36);
        ms.update(1,true,"한강 따라 달리는 밤의 드라이브 (Night Drive Remix)",true,"City Lights Band",true,83000,true,214000,false,now);ms.playback(1,1);
        taxi(out,"9d_cluster_taxi_music",model,now,ms.snapshot(now),false);
        {   // 8비트 with a track playing: the now-playing box on the right (a made-up cover; a Korean title and an English one)
            BufferedImage art=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);java.awt.Graphics2D ag=art.createGraphics();
            ag.setPaint(new java.awt.GradientPaint(0,0,new java.awt.Color(0xff5f8a),64,64,new java.awt.Color(0x3a6ea5)));ag.fillRect(0,0,64,64);
            ag.setColor(new java.awt.Color(0xffe04a));ag.fillOval(18,14,28,28);ag.setColor(new java.awt.Color(0x1d2025));ag.fillRect(0,46,64,18);ag.dispose();
            for(int pass=0;pass<5;pass++){   // 3, 4: Arcade with and without a cover
                MediaState m8=new MediaState();m8.mode(0x36);
                if(pass!=1)m8.update(1,true,"한강 따라 달리는 밤의 드라이브 (Night Drive Remix)",true,"서울 시티 라이츠 밴드 & 한강 오케스트라",true,83000,true,214000,false,now);
                else m8.update(1,true,"Midnight Run",true,"Neon Riders",true,150000,true,200000,false,now);
                m8.playback(1,1);
                ClusterKit.artwork=pass!=1&&pass!=4?android.graphics.Bitmap.of(art):null;
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
                new PitRenderer().draw(c,800,480,false,model,now,0,false,null);
                PixelCluster pk=new PixelCluster(pass>=3);pk.frame(c,model.snapshot(now),model,new DriveStats(),VehicleProfile.PETROL_DCT,now,m8.snapshot(now));
                if(pass==2)pk.frame(c,model.snapshot(now),model,new DriveStats(),VehicleProfile.PETROL_DCT,now+4500,m8.snapshot(now));
                ImageIO.write(img,"png",new File(out,pass==0?"9g_cluster_8bit_music.png":pass==1?"9g_cluster_8bit_music_en.png":pass==2?"9g_cluster_8bit_music_scroll.png":pass==3?"9g_cluster_8bit_chase_music.png":"9g_cluster_8bit_chase_music_nocover.png"));}
            ClusterKit.artwork=null;
        }
        for(String plate:new String[]{"","I30N","N-123"}){   // the 좁은 번호판 on the Arcade car: blank = "i30 PD", two of the owner's
            PlatePixels.narrow=plate;
            BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
            new PitRenderer().draw(c,800,480,false,model,now,0,false,null);
            new PixelCluster(true).frame(c,model.snapshot(now),model,new DriveStats(),VehicleProfile.PETROL_DCT,now,null);
            ImageIO.write(img,"png",new File(out,"9g_cluster_8bit_chase_plate_"+(plate.isEmpty()?"default":plate)+".png"));
            PlatePixels.narrow="";}
        {   // 앞차 피하기 on the Arcade view: parked in P, brake held -> countdown, then playing (wheel right), a crash, game over
            PixelCluster pk=new PixelCluster(true);long t=now;Telemetry.Sample[] q=model.snapshot(now);ClusterKit.artwork=null;
            q[7]=new Telemetry.Sample(0,true,false,true,false,0);q[8]=new Telemetry.Sample(0,false,false,true,false,0);q[Telemetry.GEAR_SELECTOR]=new Telemetry.Sample(0,true,false,true,false,0);
            q[Telemetry.BRAKE_SWITCH]=new Telemetry.Sample(1,true,false,true,false,0);q[10]=new Telemetry.Sample(30,true,false,true,false,0);q[Telemetry.STEERING]=new Telemetry.Sample(0,true,false,true,false,0);
            String[] shots={"count","go","play","steer_past","crash","over"};long[] gAt={1520,3320,9000,9600,0,0};int si=0;
            for(long e=0;e<=9600;e+=40){t=now+e;if(e>=3400){q[Telemetry.BRAKE_SWITCH]=new Telemetry.Sample(0,true,false,true,false,0);q[10]=new Telemetry.Sample(1,true,false,true,false,0);
                    q[Telemetry.STEERING]=new Telemetry.Sample(e<9200?-(float)(45*Math.sin(e/900.0)):-140,true,false,true,false,0);
                    q[9]=new Telemetry.Sample(e>=8800&&e<9200?40:0,true,false,true,false,0);}   // gas pressed at the play shot: the crossed-out pedal
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
                boolean shot=si<4&&e==gAt[si];if(shot)new PitRenderer().draw(c,800,480,false,model,now,0,false,null);
                pk.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,t,null);
                if(shot)ImageIO.write(img,"png",new File(out,"x_arcade_game_"+shots[si++]+".png"));}
            if(pk.game.state==ArcadeGame.PLAY){   // the three obstacles side by side: a cone, a drum, a barricade
                for(int i=0;i<ArcadeGame.CARS;i++)pk.game.carM[i]=pk.game.pos+60+i*3;float[] obAt={3.4f,4.6f,6.2f};
                for(int i=0;i<3;i++){pk.game.carM[i]=pk.game.pos+obAt[i];pk.game.carLane[i]=i;pk.game.carCol[i]=i;}pk.game.x=0;pk.game.hitAt=Long.MIN_VALUE/2;
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());new PitRenderer().draw(c,800,480,false,model,now,0,false,null);
                pk.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,t+20,null);ImageIO.write(img,"png",new File(out,"x_arcade_game_obstacles.png"));}
            for(int k=0;k<3&&pk.game.state==ArcadeGame.PLAY;k++){for(int i=0;i<ArcadeGame.CARS;i++)pk.game.carM[i]=pk.game.pos+30+i*3;pk.game.carM[0]=pk.game.pos+1.6f;pk.game.carLane[0]=1;pk.game.carV[0]=0;pk.game.x=0;pk.game.hitAt=Long.MIN_VALUE/2;
                t+=40;pk.frame(new android.graphics.Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()),q,model,new DriveStats(),VehicleProfile.PETROL_DCT,t,null);
                if(k==0){t+=40;BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());new PitRenderer().draw(c,800,480,false,model,now,0,false,null);
                    pk.game.carM[0]=pk.game.pos+0.95f;pk.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,t,null);ImageIO.write(img,"png",new File(out,"x_arcade_game_crash.png"));}}
            {t+=40;BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());new PitRenderer().draw(c,800,480,false,model,now,0,false,null);
                pk.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,t,null);ImageIO.write(img,"png",new File(out,"x_arcade_game_over.png"));}
            {Telemetry.Sample[] q2=q.clone();q2[Telemetry.BRAKE_SWITCH]=new Telemetry.Sample(0,true,false,true,false,0);q2[10]=new Telemetry.Sample(1,true,false,true,false,0);   // parked, brake off: the hint
                PixelCluster p2=new PixelCluster(true);BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());new PitRenderer().draw(c,800,480,false,model,now,0,false,null);
                p2.frame(c,q2,model,new DriveStats(),VehicleProfile.PETROL_DCT,now,null);ImageIO.write(img,"png",new File(out,"x_arcade_game_hint.png"));}
        }
        taxi(out,"9d_cluster_taxi_receipt",model,now,ms.snapshot(now),true);
        taxiArea(out,"9d_cluster_taxi_busan_out",model,now,ms.snapshot(now));
        for(int ci=0;ci<Circuits.count();ci++)circuit(out,"9o_circuit_"+Circuits.id(ci),ci,model,now);
        {   // in Seoul: 자동 shows the nearest circuit and how far; then the list, nearest first
            BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
            CircuitCluster k=new CircuitCluster();CircuitTrack.NOW.fix(37.5663,126.9779,0);
            GpsFix.lat=37.5663;GpsFix.lon=126.9779;GpsFix.accuracy=6;GpsFix.at=System.nanoTime()/1000000;
            k.frame(c,model.snapshot(now),model,new DriveStats(),VehicleProfile.PETROL_DCT,now,null);ImageIO.write(img,"png",new File(out,"9o_circuit_seoul.png"));
            k.tap(100,80);k.frame(c,model.snapshot(now),model,new DriveStats(),VehicleProfile.PETROL_DCT,now,null);ImageIO.write(img,"png",new File(out,"9o_circuit_list.png"));
            GpsFix.at=0;
        }
        // Theme switch on a live renderer: draw once in the selected theme, then switch to lambo and draw again.
        String was=Theme.current().id;PitRenderer sw=new PitRenderer();sw.setSymmetric(true);sw.setPage(PitRenderer.PAGE_RACE);
        save(out,"x_theme_before",sw,model,now,false,false);Theme.select("lambo");save(out,"x_theme_switch",sw,model,now,false,false);Theme.select(was);
        p=new PitRenderer();p.setGaugeLayout(new GaugeLayout());save(out,"5_gauge",p,model,now,false,false);
        GaugeLayout dense=new GaugeLayout();dense.dense(true);p.setGaugeLayout(dense);save(out,"6_gauge_4x3",p,model,now,false,false);
        GaugeLayout pd=new GaugeLayout();pd.dense(true);
        int[] pick={Telemetry.FUEL_RATE,Telemetry.AVG_FUEL,Telemetry.RANGE,Telemetry.THROTTLE_POS,Telemetry.TORQUE_CORR,Telemetry.TORQUE_FRICTION,
            Telemetry.SPARK,Telemetry.BRAKE_SWITCH,Telemetry.STEER_TORQUE,Telemetry.DRIVE_MODE,Telemetry.PARK_BRAKE,Telemetry.ENGINE_LOAD};
        for(int i=0;i<pick.length;i++)pd.set(i,pick[i],i==0||i==1||i==6||i==8?0:i==4||i==5||i==11?1:2);
        p.setGaugeLayout(pd);save(out,"6b_gauge_pd_signals",p,model,now,false,false);
        p=new PitRenderer();p.setGraphLayout(new GraphLayout());save(out,"7_graph",p,model,now,false,false);
        GraphLayout picked=new GraphLayout();picked.signal(0,0);picked.signal(1,7);picked.signal(2,Telemetry.STEERING);picked.window(300000);
        p.setGraphLayout(picked);save(out,"8_graph_rpm_speed_steer_5min",p,model,now,false,false);
        // 6MT clutch on F1 and performance, diesel DPF on engine/night/classic/retro (synthetic values on top of the log).
        Telemetry mt=new Telemetry();
        for(int k=0;k<31;k++)mt.hscanPd(0xc7,0x1d,new byte[]{0,0,0,0,0,0,0,0},now-40+k);   // frozen lever slot: a 6MT
        mt.hscanPd(0xc7,0x0c,new byte[]{0,0,0,0,0,0,0x66,0},now);mt.hscanPd(0xc7,0x08,new byte[]{5,11,(byte)0xe0,0x2e,11,10,0,0x7f},now);
        mt.hscanPd(0xc7,0x09,new byte[]{0,(byte)0xaf,0,(byte)0x8c,0,0,0,0x10},now);   // EMS12 clutch IN
        save(out,"x_f1_mt_clutch",new PitRenderer(),mt,now,true,false);
        Telemetry.Sample[] ps=model.snapshot(now);ps[Telemetry.CLUTCH]=new Telemetry.Sample(1,true,false,true,false,0);
        {BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas pc=new android.graphics.Canvas(img.createGraphics());
         perf.draw(pc,800,480,false,model,now,0,false,null);android.graphics.Paint bg=new android.graphics.Paint(1);bg.setColor(Theme.current().map(0xff040506));pc.drawRect(0,53,800,480,bg);
         new PerformanceRenderer().draw(pc,ps,null,now,VehicleProfile.PETROL_MT);ImageIO.write(img,"png",new File(out,"x_perf_mt_clutch.png"));}
        model.obd(0x8b,new byte[]{0x11,0x01,(byte)0x9e,0,0,0,0},now);   // regenerating, trigger 62 %
        int[] dl={11,9,0,2};String[] dn={"engine","night","classic","rally"};   // classic and rally carry the warning-lamp row
        for(int k=0;k<dl.length;k++)cluster(out,"x_"+dn[k]+"_diesel_regen",dl[k],model,now,rec.stats(),VehicleProfile.DIESEL_DCT);
        // another car (CarModel, owner 12-22): the AD (시험) on classic, no turbo: engine load where boost was
        CarModel.use("ad_kr");rec.setPage(PitRenderer.PAGE_CLASSIC);save(out,"x_classic_ad",rec,model,now,false,false);CarModel.use("pd_kr");
        // hold-to-edit tiles (Tiles): a few picks on each layout, then back to the defaults
        Tiles.picked[Tiles.CLASSIC]=new int[]{1,Telemetry.CAT_TEMP,Telemetry.BOOST,Telemetry.THROTTLE_POS,Tiles.TIRES,Telemetry.CLUTCH_ODD,Telemetry.BAT_VOLTAGE,Tiles.CORNER_MAX_LAT};
        Tiles.picked[Tiles.RACE]=new int[]{Tiles.TIRES,Tiles.CLUTCH,Telemetry.CAT_TEMP,Telemetry.DCT_LIFE_LOW};
        Tiles.picked[Tiles.F1]=new int[]{Tiles.TIRES,Tiles.CLUTCH};
        Tiles.picked[Tiles.RETRO]=new int[]{Tiles.TIRES,Tiles.CLUTCH,Telemetry.AMBIENT,Telemetry.FUEL_LEVEL};
        rec.setPage(PitRenderer.PAGE_CLASSIC);save(out,"x_tiles_classic",rec,model,now,false,false);
        race(out,"x_tiles_race",rec,model,now,VehicleProfile.PETROL_DCT,-1);
        save(out,"x_tiles_f1",new PitRenderer(),model,now,true,false);
        rec.setPage(PitRenderer.PAGE_RETRO);save(out,"x_tiles_retro",rec,model,now,false,false);
        for(int[] t:Tiles.picked)java.util.Arrays.fill(t,-1);
        cluster(out,"x_tiles_classic_mt",0,model,now,rec.stats(),VehicleProfile.PETROL_MT);   // a 6MT: engine load instead of the DCT clutches
        {Telemetry.Sample[] q=model.snapshot(now);DriveStats dst=new DriveStats();   // 수동 on a 7DCT: learned ratios, M gate, clutch temperatures
         float[] perKmh={0,49.5f,29.4f,19.4f,14.6f,11.6f,9.5f,8.0f};
         for(int g=1;g<=7;g++){dst.ratios.update(0,g,perKmh[g]*150,150,false);dst.ratios.update(2000,g,perKmh[g]*150,150,false);}
         {long t=10_000;for(int i=0;i<10;i++,t+=20)dst.coach.updateAuto(t,90*11.6f,90,5,0,dst.ratios);for(int i=0;i<12;i++,t+=20)dst.coach.updateAuto(t,1250+i*5,90,4,i<6?-0.25f:-0.1f,dst.ratios);for(int i=0;i<30;i++,t+=20)dst.coach.updateAuto(t,1314,90,4,-0.1f,dst.ratios);}   // the last shift: paddle 5>4
         q[8]=new Telemetry.Sample(4,true,false,true,false,0);q[7]=new Telemetry.Sample(90,true,false,true,false,0);q[0]=new Telemetry.Sample(90*14.6f,true,false,true,false,0);
         q[Telemetry.CLUTCH_ODD]=new Telemetry.Sample(112,true,false,true,false,0);q[Telemetry.CLUTCH_EVEN]=new Telemetry.Sample(156,true,false,true,false,0);q[10]=new Telemetry.Sample(18,true,false,true,false,0);
         BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
         new PitRenderer().draw(c,800,480,false,model,now,0,false,null);new LambdaCluster().frame(c,q,model,dst,VehicleProfile.PETROL_DCT,now,null);
         ImageIO.write(img,"png",new File(out,"9p_manual_dct.png"));}
        for(int rv=0;rv<2;rv++){Telemetry.Sample[] q=model.snapshot(now);   // 수동, 6MT in R and in N: the one N/R/P circle shows it
         q[8]=new Telemetry.Sample(rv==0?14:0,true,false,true,false,0);q[7]=new Telemetry.Sample(rv==0?4:0,true,false,true,false,0);q[0]=new Telemetry.Sample(rv==0?1200:800,true,false,true,false,0);
         BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
         new PitRenderer().draw(c,800,480,false,model,now,0,false,null);new LambdaCluster().frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_MT,now,null);
         ImageIO.write(img,"png",new File(out,rv==0?"9p_manual_reverse.png":"9p_manual_neutral.png"));}
        {Telemetry.Sample[] q=model.snapshot(now);   // 수동 with 모드 색 on in SPORT: the accent turns red
         q[8]=new Telemetry.Sample(3,true,false,true,false,0);q[7]=new Telemetry.Sample(90,true,false,true,false,0);q[0]=new Telemetry.Sample(4200,true,false,true,false,0);
         q[Telemetry.DRIVE_MODE]=new Telemetry.Sample(1,true,false,true,false,0);q[Telemetry.CLUTCH]=new Telemetry.Sample(0,true,false,true,false,0);q[9]=new Telemetry.Sample(80,true,false,true,false,0);
         Theme.mode(1);BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
         new PitRenderer().draw(c,800,480,false,model,now,0,false,null);new LambdaCluster().frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_MT,now,null);
         ImageIO.write(img,"png",new File(out,"9p_manual_sport_color.png"));Theme.mode(-1);}
        {   // 람다 모습 (owner 12-13): each look × 6MT before the blip (clutch, brake) · on the 3rd's target · cruising after a
            // heel-and-toe 4>3 · a 7DCT braking in 4th with learned ratios; the match in the red and emerald themes; v_lambda_*
         float m3=RevMatch.rpmIn(VehicleProfile.PETROL_MT,null,62,3);
         float[][] sc={{4,62,2300,1,30,0},{4,62,Math.round(m3/10)*10+40,1,30,20},{3,60,2800,0,0,25},{4,90,90*14.6f,0,18,0}};
         String[] scn={"a_mt_before","b_mt_match","c_mt_last","d_dct"};
         DriveStats dct=new DriveStats();float[] perKmh={0,49.5f,29.4f,19.4f,14.6f,11.6f,9.5f,8.0f};
         for(int gg=1;gg<=7;gg++){dct.ratios.update(0,gg,perKmh[gg]*150,150,false);dct.ratios.update(2000,gg,perKmh[gg]*150,150,false);}
         {long t=10_000;for(int i=0;i<10;i++,t+=20)dct.coach.updateAuto(t,90*11.6f,90,5,0,dct.ratios);for(int i=0;i<12;i++,t+=20)dct.coach.updateAuto(t,1250+i*5,90,4,i<6?-0.25f:-0.1f,dct.ratios);for(int i=0;i<30;i++,t+=20)dct.coach.updateAuto(t,1314,90,4,-0.1f,dct.ratios);}
         String[] thm={"","","red","emerald"};
         for(int st=0;st<LambdaCluster.COUNT;st++)for(int i=0;i<sc.length+2;i++){float[] r=sc[i<sc.length?i:1];String th=i<sc.length?"":thm[i-sc.length+2];
             String thWas=Theme.chosen().id;if(!th.isEmpty())Theme.select(th);LambdaCluster.style=st;
             Telemetry.Sample[] q=model.snapshot(now);boolean dctScene=i==3;
             q[8]=new Telemetry.Sample(r[0],true,false,true,false,0);q[7]=new Telemetry.Sample(r[1],true,false,true,false,0);q[0]=new Telemetry.Sample(r[2],true,false,true,false,0);
             q[Telemetry.CLUTCH]=new Telemetry.Sample(r[3],true,false,true,false,0);q[10]=new Telemetry.Sample(r[4],true,false,true,false,0);q[9]=new Telemetry.Sample(r[5],true,false,true,false,0);
             q[Telemetry.BRAKE_SWITCH]=new Telemetry.Sample(r[4]>5?1:0,true,false,true,false,0);q[Telemetry.SHIFT_HINT]=new Telemetry.Sample(0,true,false,true,false,0);
             if(dctScene){q[Telemetry.CLUTCH_ODD]=new Telemetry.Sample(112,true,false,true,false,0);q[Telemetry.CLUTCH_EVEN]=new Telemetry.Sample(156,true,false,true,false,0);}
             DriveStats dst=dctScene?dct:new DriveStats();if(!dctScene){dst.coach.count=11;dst.coach.last=new ShiftCoach.Shift(4,3,true,40,0.42f,0.08f);}
             BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
             new PitRenderer().draw(c,800,480,false,model,now,0,false,null);LambdaCluster k=new LambdaCluster();
             k.frame(c,q,model,dst,dctScene?VehicleProfile.PETROL_DCT:VehicleProfile.PETROL_MT,now,null);
             ImageIO.write(img,"png",new File(out,"v_lambda_s"+st+"_"+(i<sc.length?scn[i]:"t_"+th)+".png"));Theme.select(thWas);
             if(i==0){   // the touch rule: on the figure the targets switch, elsewhere a step by half (and back)
                 float[][] fig={{172,280},{400,290},{400,200}};boolean dWas=LambdaCluster.downAlways;ClusterKit.driving=false;   // parked: one tap steps (M2); the switch on the column, the hub, the chips (H2)
                 if(!k.control(fig[st][0],fig[st][1])||!k.tap(fig[st][0],fig[st][1])||LambdaCluster.downAlways==dWas||LambdaCluster.style!=st)throw new AssertionError("lambda figure tap, look "+st);
                 LambdaCluster.downAlways=dWas;
                 if(k.control(780,470)||!k.tap(780,470)||LambdaCluster.style!=(st+1)%LambdaCluster.COUNT)throw new AssertionError("lambda right tap, look "+st);
                 LambdaCluster.style=st;if(k.control(10,470)||!k.tap(10,470)||LambdaCluster.style!=(st+LambdaCluster.COUNT-1)%LambdaCluster.COUNT)throw new AssertionError("lambda left tap, look "+st);
                 LambdaCluster.style=st;}}
         {LambdaCluster.style=1;Telemetry.Sample[] q=model.snapshot(now);   // the banner after a step
          BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
          new PitRenderer().draw(c,800,480,false,model,now,0,false,null);LambdaCluster k=new LambdaCluster();k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_MT,now,null);
          k.lookStep(1);k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_MT,now+100,null);ImageIO.write(img,"png",new File(out,"v_lambda_banner.png"));}
         {LambdaCluster.style=0;Telemetry.Sample[] q=model.snapshot(now);boolean dWas=LambdaCluster.downAlways;   // the switch on the gear column, its banner (H2, 12-14)
          BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
          new PitRenderer().draw(c,800,480,false,model,now,0,false,null);LambdaCluster k=new LambdaCluster();k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_MT,now,null);
          k.tap(172,300);k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_MT,now+100,null);ImageIO.write(img,"png",new File(out,"v_lambda_switch.png"));LambdaCluster.downAlways=dWas;}
         LambdaCluster.style=0;
        }
        {   // 에코: a scripted 3-minute trip fed through the trip counter, then frames in each state and view
         java.io.File rr=new java.io.File(System.getProperty("preview.root"),"apps/dashboard/res/raw");
         EcoCluster.CAR=android.graphics.Bitmap.of(ImageIO.read(new File(rr,"eco_car_rear.png")));EcoCluster.PAINT=android.graphics.Bitmap.of(ImageIO.read(new File(rr,"eco_car_paint.png")));
         EcoCluster k=new EcoCluster();EcoCluster.hintDone=true;
         float[][] K={{0,0,.65f,0},{4,0,.65f,0},{6,12,9,45},{9,35,11,50},{12,50,6.5f,38},{16,50,2.6f,22},{18,55,3.4f,26},{21,58,3,24},{22,58,0,0},{28,40,0,0},{29,40,2.2f,18},{33,42,2.4f,19},{35,46,16,70},{38,76,20,85},{40,80,9,45},{44,80,4.6f,28},{46,80,0,0},{50,58,0,0}};
         long t0=1000000;TripSummary et=new TripSummary();et.publish();EcoCluster.reset(0);   // 에코 counts from the drive's sums since 12-18 (VehicleDash.engineMain feeds them): this trip's, from 0
         for(int i=0;i<3600*4;i++){float ts=(i*0.25f)%50;float[] r=ecoAt(K,ts);long t=t0+i*250L;   // an hour: a few bottles on the shelf
             Telemetry.Sample[] eq=ecoQ(model,now,r,ts>=11&&ts<=24);et.feed(eq,t,t);et.publish();k.background(eq,t);}
         String[] names={"9q_eco_cruise","9q_eco_idle","9q_eco_cut","9q_eco_coins","9q_eco_coins_hard","9q_eco_l100","9q_eco_price","9q_eco_diesel_regen","9q_eco_price_diesel"};
         float[] ecoT={14,2,25,25,37,14,14,14,14};
         for(int n=0;n<=names.length;n++){boolean en=n==names.length;if(en){n=3;com.veloster.i18n.UiText.configure("en","en");}   // last: 동전 in English ("100 won")
             EcoCluster.coins=n==3||n==4;EcoCluster.l100=n==5;
             VehicleProfile pf=n>=7?VehicleProfile.DIESEL_DCT:VehicleProfile.PETROL_DCT;
             long t=t0+3600*4*250L+(en?names.length:n)*100000L;/* the clock only goes forward */BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
             for(int f=0;f<60;f++){float ts=ecoT[n]-3+f*0.05f;Telemetry.Sample[] q=ecoQ(model,now,ecoAt(K,ts),n==7);if(n==6&&f==0)EcoCluster.grade=1;
                 et.feed(q,t+f*50L,t+f*50L);et.publish();k.background(q,t+f*50L);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
                 if(f==59)new PitRenderer().draw(c,800,480,false,model,now,0,false,null);
                 if((n==6||n==8)&&f==58)k.tap(665,120);
                 k.frame(c,q,model,new DriveStats(),pf,t+f*50L,null);}
             ImageIO.write(img,"png",new File(out,names[n]+(en?"_en":"")+".png"));if(en){com.veloster.i18n.UiText.configure("ko","ko");break;}}
         EcoCluster.coins=false;EcoCluster.l100=false;EcoCluster.grade=0;
        }
        {   // 타코: {gear, km/h, rpm, clutch, brake bar, pedal %}; neutral after a frame in 5th, so the last gear is known
         float[][] tk={{5,75,2030,0,0,22},{3,68,2300,1,22,35},{0,73,900,1,0,0},{2,52,5950,0,0,100},{4,90,2970,0,0,30}};
         String[] tcn={"9r_tacho_cruise","9r_tacho_blip","9r_tacho_neutral","9r_tacho_shift","9r_tacho_dct"};
         TachoCluster k=new TachoCluster();k.shiftTarget=6000;
         for(int i=0;i<tk.length;i++){float[] r=tk[i];Telemetry.Sample[] q=model.snapshot(now);
             q[8]=new Telemetry.Sample(r[0],true,false,true,false,0);q[7]=new Telemetry.Sample(r[1],true,false,true,false,0);q[0]=new Telemetry.Sample(r[2],true,false,true,false,0);
             q[Telemetry.CLUTCH]=new Telemetry.Sample(r[3],true,false,true,false,0);q[10]=new Telemetry.Sample(r[4],true,false,true,false,0);q[9]=new Telemetry.Sample(r[5],true,false,true,false,0);
             VehicleProfile pf=i==4?VehicleProfile.PETROL_DCT:VehicleProfile.PETROL_MT;
             if(i==2){Telemetry.Sample[] w=model.snapshot(now);w[8]=new Telemetry.Sample(5,true,false,true,false,0);w[7]=new Telemetry.Sample(80,true,false,true,false,0);
                 BufferedImage tmp=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);k.frame(new android.graphics.Canvas(tmp.createGraphics()),w,model,new DriveStats(),pf,now,null);}
             BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
             new PitRenderer().draw(c,800,480,false,model,now,0,false,null);k.frame(c,q,model,new DriveStats(),pf,now+i*1000,null);
             ImageIO.write(img,"png",new File(out,tcn[i]+".png"));}
         // the five looks (a tap steps them): 6MT 4th 62 km/h before the blip, the blip on the 3rd's target, coasting in N
         // after 4th, and a 7DCT in 4th
         float m3=RevMatch.rpmIn(VehicleProfile.PETROL_MT,null,62,3);
         float[][] sc={{4,62,2300,1,30,0},{4,62,Math.round(m3/10)*10+40,1,30,20},{0,62,900,1,0,0},{4,90,2970,0,0,30},{4,90,2970,0,0,30},{4,62,2300,1,30,0}};
         String[] scn={"a_blip_before","b_blip_match","c_neutral","d_dct","e_dct_start","t_"};   // e: right after the start, nothing learned (the 7DCT table); t_: themes
         String[] thm={"red","emerald","purple"};
         for(int st=0;st<TachoCluster.COUNT;st++){TachoCluster.style=st;
             for(int ii=0;ii<sc.length+thm.length-1;ii++){int i=Math.min(ii,sc.length-1);float[] r=sc[i];String thWas=Theme.chosen().id;if(i==5)Theme.select(thm[ii-5]);
                 TachoCluster k2=new TachoCluster();k2.shiftTarget=6000;Telemetry.Sample[] q=model.snapshot(now);
                 q[8]=new Telemetry.Sample(r[0],true,false,true,false,0);q[7]=new Telemetry.Sample(r[1],true,false,true,false,0);q[0]=new Telemetry.Sample(r[2],true,false,true,false,0);
                 q[Telemetry.CLUTCH]=new Telemetry.Sample(r[3],true,false,true,false,0);q[10]=new Telemetry.Sample(r[4],true,false,true,false,0);q[9]=new Telemetry.Sample(r[5],true,false,true,false,0);
                 VehicleProfile pf=i==3||i==4?VehicleProfile.PETROL_DCT:VehicleProfile.PETROL_MT;
                 if(i==2){Telemetry.Sample[] w=model.snapshot(now);w[8]=new Telemetry.Sample(4,true,false,true,false,0);w[7]=new Telemetry.Sample(64,true,false,true,false,0);w[0]=new Telemetry.Sample(2400,true,false,true,false,0);
                     BufferedImage tmp=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);k2.frame(new android.graphics.Canvas(tmp.createGraphics()),w,model,new DriveStats(),pf,now,null);}
                 DriveStats ds=new DriveStats();if(i==3){float[][] dr={{3,47},{4,33},{5,25.6f}};for(float[] d:dr){ds.ratios.update(0,d[0],60*d[1],60,false);ds.ratios.update(2000,d[0],60*d[1],60,false);}}   // a DCT's ratios as learned driving
                 BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
                 new PitRenderer().draw(c,800,480,false,model,now,0,false,null);k2.frame(c,q,model,ds,pf,now+500+i*1000,null);
                 ImageIO.write(img,"png",new File(out,"9r_tacho_s"+st+"_"+scn[i]+(i==5?thm[ii-5]:"")+".png"));Theme.select(thWas);}}
         TachoCluster.style=0;
        }
        {   // 정비 (screen 30): an in-memory store with a few records around the replay's odometer, each tab, Korean and English
         final java.util.HashMap<String,String> mk=new java.util.HashMap<String,String>();
         MaintItems.Store mst=new MaintItems.Store(){public String get(String k){String x=mk.get(k);return x==null?"":x;}public void put(String k,String x){mk.put(k,x);}};
         int odo=Math.round(model.sample(Telemetry.ODOMETER,now).value),today=MaintItems.today();
         MaintItems.Rec r=new MaintItems.Rec();r.km=odo-7660;r.date=MaintItems.addMonths(today,-5);MaintItems.save(mst,MaintItems.Id.OIL,r);
         r=new MaintItems.Rec();r.km=odo-11200;r.date=MaintItems.addMonths(today,-13);MaintItems.save(mst,MaintItems.Id.CABIN,r);
         r=new MaintItems.Rec();r.km=odo-3000;r.date=MaintItems.addMonths(today,-3);r.dot=2324;MaintItems.save(mst,MaintItems.Id.TIRE_REPLACE,r);
         r=new MaintItems.Rec();r.date=MaintItems.addMonths(today,-40);MaintItems.save(mst,MaintItems.Id.BATTERY,r);
         r=new MaintItems.Rec();r.km=odo-9500;MaintItems.save(mst,MaintItems.Id.TIRE_ROTATE,r);
         r=new MaintItems.Rec();r.km=odo-37000;MaintItems.save(mst,MaintItems.Id.AIR,r);   // 3,000 of 40,000 km left: under 10 %, amber before the reminder's 1,000 km
         r=new MaintItems.Rec();r.km=odo+900;MaintItems.save(mst,MaintItems.Id.SPARK,r);   // a record above the odometer
         MaintItems.setFirstRegDate(mst,20180301);mst.put(MaintenanceCluster.DTC_COUNT,"0");mst.put(MaintenanceCluster.DTC_UNREAD,"0");mst.put("maint_dtc_date",String.valueOf(today));
         mst.put(ClutchLife.KEY,"20240310 61000 75.0 83.3;20240702 66200 73.1 82.4;20241015 71800 70.4 80.6;20250120 76400 67.6 79.6;20250503 80900 65.7 77.8;20250811 85300 63.0 75.9;20251102 89700 60.2 74.1;20260214 110000 55.6 70.4;20260520 115000 53.7 69.4;20260830 120000 51.9 68.5;20261210 123456 50.0 66.7;");   // made-up DCT 클러치 잔량 추이 (상태 card, its graph below)
         MaintenanceCluster.store=mst;
         String[] mtn={"9v_maint_change","9v_maint_tires","9v_maint_status"};
         for(int lang=0;lang<2;lang++)for(int i=0;i<3;i++){MaintenanceCluster.tab=i;if(lang==1)com.veloster.i18n.UiText.configure("en","en");
             rec.setPage(ClusterPicker.page(ClusterPicker.MAINT));save(out,mtn[i]+(lang==1?"_en":""),rec,model,now+i*1000L+lang*5000L,false,false);}
         for(int lang=0;lang<2;lang++){MaintenanceCluster.tab=2;MaintenanceCluster.detail=true;com.veloster.i18n.UiText.configure(lang==1?"en":"ko",lang==1?"en":"ko");   // 상태 → DCT 클러치 잔량 pressed
             rec.setPage(ClusterPicker.page(ClusterPicker.MAINT));save(out,"9v_maint_life_graph"+(lang==1?"_en":""),rec,model,now+30000L+lang*1000L,false,false);}
         MaintenanceCluster.detail=false;
         com.veloster.i18n.UiText.configure("ko","ko");
         // every 교환 item recorded: the cards shrink to one line
         int k=0;for(MaintItems.Id id:MaintItems.Id.values())if(id.ordinal()<MaintItems.Id.TIRE_ROTATE.ordinal()&&MaintItems.load(mst,id).km<0){
             r=new MaintItems.Rec();r.km=odo-2000-1500*k;r.date=MaintItems.addMonths(today,-1-k);MaintItems.save(mst,id,r);k++;}
         MaintenanceCluster.tab=0;rec.setPage(ClusterPicker.page(ClusterPicker.MAINT));save(out,"9v_maint_full",rec,model,now+20000L,false,false);
         MaintenanceCluster.store=null;MaintenanceCluster.tab=0;PitRenderer e=new PitRenderer();e.setSymmetric(true);e.setPage(ClusterPicker.page(ClusterPicker.MAINT));save(out,"9v_maint_empty",e,new Telemetry(),now,false,false);
        }
        {   // 아날로그, 네온 (the screens after RPM): the replay through PitRenderer, set moments, and no data at all
         String[] mn={"9t_cluster_analog","9u_cluster_neon"};
         for(int i=0;i<2;i++){rec.setPage(PitRenderer.PAGE_TACHO+1+i);for(int f=0;f<6;f++)save(out,mn[i],rec,model,now+f*50L,false,false);}   // a few frames: the needles ease in
         for(int i=0;i<2;i++){PitRenderer e=new PitRenderer();e.setSymmetric(true);e.setPage(PitRenderer.PAGE_TACHO+1+i);save(out,mn[i]+"_nodata",e,new Telemetry(),now,false,false);}
         int[] ix={7,0,8,9,10,11,12,Telemetry.STEERING,2,Telemetry.BOOST,Telemetry.OIL_ECU};
         // 네온: 300 rpm before the shift target (the glitch), and overheating at the target
         for(int n=0;n<2;n++){NeonCluster k=new NeonCluster();k.shiftTarget=6000;
              Telemetry.Sample[] q=with(model,now,ix,new float[]{118,n==0?5700:6050,3,100,0,0.1f,0.4f,4,n==0?96:116,1.3f,104});
              BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
              new PitRenderer().draw(c,800,480,false,model,now,0,false,null);k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,now+n*70,null);
              ImageIO.write(img,"png",new File(out,n==0?"9u_neon_glitch.png":"9u_neon_hot.png"));}
         // 신스웨이브 모습 (a tap steps them): each look in three themes at a cruise, and near the shift target (the glitch)
         for(int st=0;st<NeonCluster.COUNT;st++){NeonCluster.style=st;String thWas=Theme.chosen().id;
             for(String th:new String[]{"n","red","emerald","glitch"}){Theme.select(th.equals("glitch")?"n":th);NeonCluster k=new NeonCluster();k.shiftTarget=6000;
                 boolean gl=th.equals("glitch");Telemetry.Sample[] q=with(model,now,ix,new float[]{gl?118:84,gl?5750:2600,gl?3:5,gl?100:24,0,0.1f,0.2f,4,92,gl?1.3f:-0.3f,96});
                 BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
                 new PitRenderer().draw(c,800,480,false,model,now,0,false,null);k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,now+70,null);
                 ImageIO.write(img,"png",new File(out,"v_neon_s"+st+"_"+th+".png"));}
             Theme.select(thWas);}
         {NeonCluster.style=1;NeonCluster k=new NeonCluster();k.shiftTarget=6000;Telemetry.Sample[] q=with(model,now,ix,new float[]{84,2600,5,24,0,0.1f,0.2f,4,92,-0.3f,96});   // the banner after a step
          BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
          new PitRenderer().draw(c,800,480,false,model,now,0,false,null);k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,now,null);k.tap(600,200);k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,now+10,null);
          ImageIO.write(img,"png",new File(out,"v_neon_banner.png"));}
         NeonCluster.style=0;
         // 아날로그: every dial look (a tap steps through them), the needles eased in
         for(int s=0;s<AnalogCluster.STYLE_NAMES.length;s++){AnalogCluster.style=s;AnalogCluster k=new AnalogCluster();BufferedImage img=null;
              Telemetry.Sample[] q=with(model,now,ix,new float[]{96,4300,4,55,0,0,0,0,90,0.8f,98});
              for(int f=0;f<40;f++){img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
                  new PitRenderer().draw(c,800,480,false,model,now,0,false,null);k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,now+f*50L,null);}
              ImageIO.write(img,"png",new File(out,"9t_analog_style"+s+".png"));}
         AnalogCluster.style=0;
         // 레트로 9종: every style
         for(int s=0;s<RetroCluster.COUNT;s++){RetroCluster.style=s;RetroCluster k=new RetroCluster();BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
              Telemetry.Sample[] q=with(model,now,ix,new float[]{96,4300,4,55,0,0,0,0,90,0.8f,98});android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
              new PitRenderer().draw(c,800,480,false,model,now,0,false,null);k.frame(c,q,model,new DriveStats(),VehicleProfile.PETROL_DCT,now,null);
              ImageIO.write(img,"png",new File(out,"9v_retro8_style"+s+".png"));}
         RetroCluster.style=0;
         rec.setPage(PitRenderer.PAGE_CLASSIC);
        }
        // 수동 screen (the Λ layout, 6MT): {gear, km/h, rpm, clutch, brake bar}; the race and performance pages turn the rpm green on a match
        float[][] ds={{4,80,1500,1,22},{5,100,2800,0,0},{3,60,2800,0,25},{6,96,2200,0,0},{4,80,3720,1,22},{3,122,5750,0,0}};String[] dsn={"a_4th80_clutch","b_5th100_cruise","c_3rd60_brake","d_6th96","e_4th80_match","f_3rd122_upshift"};
        for(int k=0;k<ds.length;k++){Telemetry.Sample[] q=model.snapshot(now);float[] d=ds[k];
            q[8]=new Telemetry.Sample(d[0],true,false,true,false,0);q[7]=new Telemetry.Sample(d[1],true,false,true,false,0);q[0]=new Telemetry.Sample(d[2],true,false,true,false,0);
            q[Telemetry.CLUTCH]=new Telemetry.Sample(d[3],true,false,true,false,0);q[10]=new Telemetry.Sample(d[4],true,false,true,false,0);q[Telemetry.SHIFT_HINT]=new Telemetry.Sample(0,true,false,true,false,0);q[Telemetry.BRAKE_SWITCH]=new Telemetry.Sample(d[4]>5?1:0,true,false,true,false,0);
            ShiftGuide.Cue cue=ShiftGuide.evaluate(q,ShiftGuide.target(0,VehicleProfile.PETROL_MT),VehicleProfile.PETROL_MT,now);
            BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
            PitRenderer bgR=new PitRenderer();bgR.draw(c,800,480,false,model,now,0,false,null);android.graphics.Paint bg=new android.graphics.Paint(1);bg.setColor(Theme.current().map(0xff040506));c.drawRect(0,53,800,480,bg);
            if(k==0||k==4)q[9]=new Telemetry.Sample(28,true,false,true,false,0);if(k==5)q[9]=new Telemetry.Sample(100,true,false,true,false,0);   // heel-toe: throttle blipped with the brake on, clutch in
            DriveStats dst=new DriveStats();ShiftCoach co=dst.coach;co.count=11;
            co.last=k==1||k==5?new ShiftCoach.Shift(2,3,false,-60,0.31f,0.06f):k==2?new ShiftCoach.Shift(4,3,false,-320,0.55f,0.21f):k==3?null:new ShiftCoach.Shift(5,4,true,40,0.42f,0.08f);
            new LambdaCluster().frame(c,q,model,dst,VehicleProfile.PETROL_MT,now,null);
            ImageIO.write(img,"png",new File(out,"9p_manual_"+dsn[k]+".png"));
            if(k==4){String kr=CarEngine.stats.ratios.encode("p");CarEngine.stats.ratios.reset();   // a 6MT's match: not the ratios the DCT log taught (RevMatch reads CarEngine.stats' since 12-18)
                img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);c=new android.graphics.Canvas(img.createGraphics());bgR.draw(c,800,480,false,model,now,0,false,null);c.drawRect(0,53,800,480,bg);
                new RaceRenderer().draw(c,q,cue,now,rec.stats(),VehicleProfile.PETROL_MT,false,null,null);ImageIO.write(img,"png",new File(out,"x_race_mt_match.png"));
                img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);c=new android.graphics.Canvas(img.createGraphics());bgR.draw(c,800,480,false,model,now,0,false,null);c.drawRect(0,53,800,480,bg);
                new PerformanceRenderer().draw(c,q,null,now,VehicleProfile.PETROL_MT);ImageIO.write(img,"png",new File(out,"x_perf_mt_match.png"));CarEngine.stats.ratios.restore(kr,"p");}}
    }
    /** The snapshot with some signals set (received, fresh). */
    private static Telemetry.Sample[] with(Telemetry m,long now,int[] idx,float[] val){Telemetry.Sample[] q=m.snapshot(now);for(int i=0;i<idx.length;i++)q[idx[i]]=new Telemetry.Sample(val[i],true,false,true,false,0);return q;}
    static void feed(Telemetry model,String hex,long now){   // MusicPreview too
        byte[] b=new byte[hex.length()/2];
        for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        if(b.length<12)return;
        int n=b[9]&255,i=11;
        for(int k=0;k<n&&i+2<=b.length;k++){
            int f=b[i]&255,l=b[i+1]&255;if(i+2+l>b.length)break;
            byte[] p=new byte[l];System.arraycopy(b,i+2,p,0,l);model.hscanPd(0xc7,f,p,now);i+=2+l;
        }
    }
    /** Race tab for a profile the 7DCT log cannot detect: header from PitRenderer, body redrawn with prof and the
     * clutch sample forced (-1 leaves it as logged). */
    private static void race(File dir,String name,PitRenderer r,Telemetry m,long now,VehicleProfile prof,int clutch) throws Exception {race(dir,name,r,m,now,prof,clutch,0);}
    private static void race(File dir,String name,PitRenderer r,Telemetry m,long now,VehicleProfile prof,int clutch,int hint) throws Exception {
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
        r.draw(c,800,480,false,m,now,0,false,null);
        Telemetry.Sample[] s=m.snapshot(now);
        if(clutch>=0)s[Telemetry.CLUTCH]=new Telemetry.Sample(clutch,true,false,true,false,0);
        if(hint!=0)s[Telemetry.SHIFT_HINT]=new Telemetry.Sample(hint,true,false,true,false,0);
        android.graphics.Paint bg=new android.graphics.Paint(1);bg.setColor(Theme.current().map(0xff040506));c.drawRect(0,53,800,480,bg);
        new RaceRenderer().draw(c,s,ShiftGuide.evaluate(s,ShiftGuide.target(0,prof),prof,now),now,r.stats(),prof,false,null,null);
        ImageIO.write(img,"png",new File(dir,name+".png"));
    }
    private static void cluster(File dir,String name,int layout,Telemetry m,long now,DriveStats st,VehicleProfile prof) throws Exception {
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        new ClusterRenderer().draw(new android.graphics.Canvas(img.createGraphics()),layout,m.snapshot(now),now,st,prof,m,null);
        ImageIO.write(img,"png",new File(dir,name+".png"));
    }
    private static void taxi(File dir,String name,Telemetry m,long now,MediaState.Snapshot track,boolean endTrip) throws Exception {
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);ClusterRenderer r=new ClusterRenderer();
        android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
        r.draw(c,3,m.snapshot(now),now,new DriveStats(),VehicleProfile.PETROL_DCT,m,track);   // the car moves: trip starts
        if(endTrip)r.tap(3,150,420);
        r.draw(c,3,m.snapshot(now),now+50,new DriveStats(),VehicleProfile.PETROL_DCT,m,track);
        ImageIO.write(img,"png",new File(dir,name+".png"));
    }
    /** A trip started in Busan (GpsFix), then four seconds in Yangsan: Busan's table with its 30 % out-of-area surcharge. */
    private static void taxiArea(File dir,String name,Telemetry m,long now,MediaState.Snapshot track) throws Exception {
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);ClusterRenderer r=new ClusterRenderer();
        android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
        GpsFix.set(35.1798,129.0750,8);   // Busan City Hall
        r.draw(c,3,m.snapshot(now),now,new DriveStats(),VehicleProfile.PETROL_DCT,m,track);
        GpsFix.set(35.3350,129.0373,8);   // Yangsan City Hall
        for(int i=1;i<=4;i++)r.draw(c,3,m.snapshot(now),now+i*1001,new DriveStats(),VehicleProfile.PETROL_DCT,m,track);
        GpsFix.at=0;
        ImageIO.write(img,"png",new File(dir,name+".png"));
    }
    /** Circuit ci driven along its own track at about 120 km/h (one fix a second): a lap and a half, the second lap
     *  2 s quicker, drawn mid-lap. */
    private static void circuit(File dir,String name,int ci,Telemetry m,long now) throws Exception {
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
        CircuitCluster k=new CircuitCluster();
        int n=Circuits.points(ci);double t=0,want=33.3,s=0,next=0;double[] at=Circuits.point(ci,n-3);
        CircuitTrack.NOW.fix(at[0],at[1],0);   // just before the line
        for(int lap=0;lap<3;lap++)for(int i=0;i<n;i++){
            if(lap==2&&i>n*0.45)break;
            double[] a=Circuits.point(ci,i),b=Circuits.point(ci,(i+1)%n);
            double kx=111320*Math.cos(Math.toRadians(a[0])),len=Math.hypot((b[1]-a[1])*kx,(b[0]-a[0])*110540),v=lap==1?want*1.03:want;
            double d=next;for(;d<len;d+=v){double f=d/len;CircuitTrack.NOW.lateral((float)(0.85+0.04*lap+0.25*Math.sin(t/7000.0)),(long)t+500);t+=1000;CircuitTrack.NOW.fix(a[0]+f*(b[0]-a[0]),a[1]+f*(b[1]-a[1]),(long)t);}
            next=d-len;   // a segment shorter than the step is crossed, not skipped (a 130 m jump the sectors rightly refused)
        }
        GpsFix.lat=at[0];GpsFix.lon=at[1];GpsFix.accuracy=4;GpsFix.at=System.nanoTime()/1000000;   // fresh, without a new fix (seq) for the cluster to take
        k.frame(c,m.snapshot(now),m,new DriveStats(),VehicleProfile.PETROL_DCT,now,null);
        ImageIO.write(img,"png",new File(dir,name+".png"));
        if(ci==1){   // KIC: the GPS gone for 6 s mid-lap (CircuitTrack.expire): the lap given up, no dot, GPS 끊김
            GpsFix.at=System.nanoTime()/1000000-6000;CircuitTrack.NOW.expire(CircuitTrack.NOW.fixT+6000);
            k.frame(c,m.snapshot(now),m,new DriveStats(),VehicleProfile.PETROL_DCT,now,null);
            ImageIO.write(img,"png",new File(dir,name+"_gps_lost.png"));}
        GpsFix.at=0;
    }
    private static void save(File dir,String name,PitRenderer r,Telemetry model,long now) throws Exception {save(dir,name,r,model,now,false,false);}
    /** The 테마 previews are made one a frame (as on the car): draw until they are all there. */
    private static void saveFull(File dir,String name,PitRenderer r,Telemetry model,long now) throws Exception {
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        for(int i=0;i<8;i++){r.draw(new android.graphics.Canvas(img.createGraphics()),800,480,false,model,now,0,false,null);if(!r.previewsPending())break;}
        ImageIO.write(img,"png",new File(dir,name+".png"));
    }
    private static void save(File dir,String name,PitRenderer r,Telemetry model,long now,boolean cluster,boolean media) throws Exception {
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        r.draw(new android.graphics.Canvas(img.createGraphics()),800,480,cluster,model,now,0,media,null);
        ImageIO.write(img,"png",new File(dir,name+".png"));
    }
    private static float[] ecoAt(float[][] K,float t){for(int i=0;i<K.length-1;i++)if(t<=K[i+1][0]){float[] a=K[i],b=K[i+1];float f=(t-a[0])/(b[0]-a[0]);return new float[]{a[1]+(b[1]-a[1])*f,a[2]+(b[2]-a[2])*f,a[3]+(b[3]-a[3])*f};}
        float[] e=K[K.length-1];return new float[]{e[1],e[2],e[3]};}
    private static Telemetry.Sample[] ecoQ(Telemetry model,long now,float[] r,boolean regen){Telemetry.Sample[] q=model.snapshot(now);
        q[7]=new Telemetry.Sample(r[0],true,false,true,false,0);q[Telemetry.FUEL_RATE]=new Telemetry.Sample(r[1]+(regen&&r[1]>0.05f?1.3f:0),true,false,true,false,0);
        q[9]=new Telemetry.Sample(r[2],true,false,true,false,0);q[0]=new Telemetry.Sample(r[0]<3?780:900+r[0]*28,true,false,true,false,0);
        q[8]=new Telemetry.Sample(r[0]<3?0:r[0]<18?1:r[0]<30?2:r[0]<45?3:r[0]<60?4:5,true,false,true,false,0);
        q[Telemetry.DPF_REGEN]=new Telemetry.Sample(regen?1:0,true,false,true,false,0);return q;}
}
