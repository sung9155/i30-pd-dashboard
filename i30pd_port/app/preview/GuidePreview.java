package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.imageio.ImageIO;

/** The pictures of 설치 안내's "처음 쓰는 법" (docs/install/kit/first, guide_preview.sh): the real renderers fed with a drive log,
 *  one picture per press, Korean and English. The odometer is a made-up number. */
public final class GuidePreview {
    static Telemetry model;static long now;static File out;static String lang;
    static BufferedImage image(){return new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);}
    static android.graphics.Canvas canvas(BufferedImage b){return new android.graphics.Canvas(b.createGraphics());}
    static void save(String name,PitRenderer r) throws Exception {
        BufferedImage img=image();
        for(int i=0;i<200;i++){r.draw(canvas(img),800,480,false,model,now,0,false,null);if(!r.previewsPending())break;}
        ImageIO.write(img,"png",new File(out,name+"."+lang+".png"));
    }
    /** The race page with the lever and gear set (a parked car: engine idling), or a 6MT's page. */
    static void race(String name,PitRenderer r,VehicleProfile prof,float lever,float gear,boolean parked) throws Exception {
        BufferedImage img=image();android.graphics.Canvas c=canvas(img);r.draw(c,800,480,false,model,now,0,false,null);
        Telemetry.Sample[] q=model.snapshot(now);
        q[Telemetry.GEAR_SELECTOR]=s(lever);q[8]=gear>0?s(gear):new Telemetry.Sample(Float.NaN,false,false,false,false,0);
        q[Telemetry.CLUTCH]=s(0);
        if(parked){q[7]=s(0);q[0]=s(750);q[9]=s(0);q[11]=s(0);q[12]=s(0);q[10]=s(12);q[Telemetry.BOOST]=s(0);}
        android.graphics.Paint bg=new android.graphics.Paint(1);bg.setColor(Theme.current().map(0xff040506));c.drawRect(0,53,800,480,bg);
        new RaceRenderer().draw(c,q,ShiftGuide.evaluate(q,ShiftGuide.target(0,prof),prof,now),now,r.stats(),prof,false,null,null);
        ImageIO.write(img,"png",new File(out,name+"."+lang+".png"));
    }
    static Telemetry.Sample s(float v){return new Telemetry.Sample(v,true,false,true,false,0);}

    public static void main(String[] a) throws Exception {
        out=new File(a[1]);out.mkdirs();model=new Telemetry();Theme.select("n");
        PitRenderer stats=new PitRenderer();int n=0;
        for(String line:Files.readAllLines(new File(a[0]).toPath(),StandardCharsets.UTF_8))if(line.startsWith("RAW ")){
            now=1_000_000+n++*160L;TabsPreview.feed(model,line.substring(4).replace(" ","").trim(),now);stats.stats().update(model.snapshot(now),now);}
        model.tm(Telemetry.ODOMETER,12345,true,now);model.tm(1,88,true,now);
        byte[] ct=new byte[33];ct[30]=58;ct[32]=61;model.obd(Telemetry.DID_CLUTCH,ct,now);model.obd(0x2f,new byte[]{(byte)158},now);   // OBD values the log has not: clutch 58 / 61 °C, fuel 62 %
        DayNight.oemDim=1;DayNight.HOLD.night=false;
        int race=ClusterPicker.F1+2;
        int[] before={ClusterPicker.OVERVIEW,ClusterPicker.CLASSIC,ClusterPicker.ANALOG,ClusterPicker.ECO,race},after={ClusterPicker.OVERVIEW,ClusterPicker.CLASSIC,ClusterPicker.ANALOG,race,ClusterPicker.ECO};
        for(String l:new String[]{"ko","en"}){
            lang=l;UiText.configure(l,l);
            PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(PitRenderer.PAGE_CLASSIC);
            r.setOrder(ClusterPicker.validOrder(before),0);r.setFav(4);
            save("classic",r);
            r.setPicker(true,true,0);r.setModeOptions(true,false);r.setSound(true,0,0,0,SettingsLayout.SOUND_DEFAULT);
            r.setSettings(SettingsLayout.SCREENS,"auto",-1,new int[]{ClusterPicker.GAUGES,-1,race});
            save("fav_list",r);                                                            // 에코 above the line, 레이스 just under it
            r.setFav(5);save("fav_done",r);                                                // ▲ on 레이스: across the line
            r.setPicker(false,false,0);r.setPage(PitRenderer.PAGE_RACE);save("race",r);
            // 플로팅
            r.setPage(PitRenderer.PAGE_CLASSIC);r.setPicker(true,true,0);r.setSettings(SettingsLayout.FLOAT,"auto",-1,new int[]{ClusterPicker.GAUGES,-1,race});
            r.setPicker(false,false,0);save("classic_fav",r);r.setPicker(true,true,0);     // the bar with 레이스 on it
            FloatPanel.shape=FloatPanel.OFF;FloatPanel.lastShape=FloatPanel.CARD;FloatPanel.count=4;save("float_off",r);
            FloatPanel.shape=FloatPanel.CARD;save("float_on",r);
            int w=FloatPanel.width(FloatPanel.CARD,4,1),h=FloatPanel.height(FloatPanel.CARD,4,1);
            BufferedImage f=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);FloatPanel.draw(canvas(f),FloatPanel.CARD,4,1,model.snapshot(now),VehicleProfile.PETROL_DCT,now);
            ImageIO.write(f,"png",new File(out,"window."+l+".png"));
            System.out.println("window "+w+"x"+h+" at "+FloatPanel.defaultX(FloatPanel.CARD,4,1)+","+FloatPanel.defaultY(FloatPanel.CARD,4,1));
            FloatPanel.shape=FloatPanel.OFF;
            // 칸 바꾸기: 부스트 → 유온
            r.setPicker(false,false,0);Tiles.picked[Tiles.CLASSIC][2]=1;save("tile_done",r);Tiles.picked[Tiles.CLASSIC][2]=-1;
            StringBuilder list=new StringBuilder();for(int g:Tiles.groups(VehicleProfile.PETROL_DCT,true))list.append(UiText.t(Tiles.GROUPS[g])).append(" | ");   // the hold-to-edit list's words
            list.append("\n");for(int s:Tiles.group(1,VehicleProfile.PETROL_DCT,true))list.append(UiText.t(Tiles.label(s))).append(" | ");System.out.println(list);
            // 변속기
            r.setPage(PitRenderer.PAGE_RACE);
            race("gear_p",r,VehicleProfile.PETROL_DCT,0,0,true);race("gear_d",r,VehicleProfile.PETROL_DCT,3,1,true);race("gear_mt",r,VehicleProfile.PETROL_MT,0,4,false);
        }
    }
}
