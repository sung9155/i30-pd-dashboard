package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 세컨드 디스플레이: the dashboard's renderers draw every screen a phone page can hold from what RemoteState publishes (the
 *  head unit's own JSON line), at a landscape phone's size, a portrait one's and the car's 800 x 480, and every floating
 *  shape; the received rpm is what they read. -Dsd.out=<dir> keeps the pictures. */
public final class SecondDisplayRenderTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args)throws Exception{
        Telemetry car=new Telemetry();long t=5000;
        car.tm(0,4321,true,t);car.tm(7,97,true,t);car.tm(2,92,true,t);car.tm(8,3,true,t);car.tm(Telemetry.GEAR_SELECTOR,3,true,t);car.tm(9,45,true,t);car.tm(Telemetry.BOOST,0.8f,true,t);
        String labels=CarOutlet.labels(),state=CarOutlet.json(CarEngine.tick(car,t,0));
        CarEngine.state=null;
        com.i30pd.seconddisplay.Frame f=new com.i30pd.seconddisplay.Frame();RemoteState r=new RemoteState();
        f.feed(labels);r.labels(f.labels());f.feed(state);
        long now=777000;r.apply(f.values,f.fields.get("fuel"),f.fields.get("trans"),now);
        check(CarEngine.fresh(now)&&CarEngine.state.samples[0].value==4321,"the received rpm is the engine's state");
        String out=System.getProperty("sd.out");
        int[][] sizes={{1920,1152},{1080,648},{800,480}};int drawn=0;
        for(int s:com.i30pd.seconddisplay.Pages.dashScreens())for(int[] z:sizes){
            if(s==ClusterPicker.GAUGES||s==ClusterPicker.GRAPHS||s==ClusterPicker.CAR3D||s==ClusterPicker.NEON_DRIVE)continue;   // not PitRenderer's on the phone: PhoneCards, the 3D view, PhoneNeon
            PitRenderer p=new PitRenderer();boolean sym=s>ClusterPicker.F1;p.setSymmetric(sym);p.setPage(sym?ClusterPicker.page(s):0);
            BufferedImage img=new BufferedImage(z[0],z[1],BufferedImage.TYPE_INT_RGB);
            p.draw(new Canvas(img.createGraphics()),z[0],z[1],s==ClusterPicker.F1,r.model,now);drawn++;
            if(out!=null&&z[0]==1920)javax.imageio.ImageIO.write(img,"png",new java.io.File(out,"dash_"+s+".png"));}
        config();
        System.out.println("PASS SecondDisplayRenderTest ("+drawn+" pictures)");
    }
    /** The head unit's cfg lines (CarOutlet) through Frame into RemoteConfig: all, then a change, a key gone back to its default;
     *  each group followed or this phone's own; the kept line reads back the same. */
    static void config(){
        java.util.Map<String,Object> ui=new java.util.TreeMap<String,Object>();
        ui.put("theme","navy");ui.put("car_paint","red");ui.put("rpm_step",50);ui.put("clock_12h",true);ui.put("shift_target",5500);ui.put("tile_race_1",4);ui.put("mode_color",true);
        com.i30pd.seconddisplay.Frame f=new com.i30pd.seconddisplay.Frame();com.veloster.vehicle.RemoteConfig c=new com.veloster.vehicle.RemoteConfig();
        f.feed("123 "+com.veloster.vehicle.CarOutlet.cfgLine(ui,null));check(f.kind==com.i30pd.seconddisplay.Frame.CFG&&f.cfgFull,"a full cfg line");c.merge(f.cfg,f.cfgFull);
        c.apply(true,"n",true);
        check(com.veloster.vehicle.Theme.current().id.equals("navy")&&com.veloster.vehicle.CarPaint.id().equals("red")&&c.modeColor,"look followed");
        check(com.veloster.vehicle.RpmText.step==50&&c.clock12&&c.shiftTarget==5500&&com.veloster.vehicle.Tiles.picked[1][1]==4,"units and tiles followed");
        check(new com.veloster.vehicle.RemoteState().apply(new java.util.HashMap<String,Double>(),"PETROL","DCT",1000).shiftTarget==5500,"목표 and the shift lamps on the phone's pages: the car's target (12-25: always the powertrain's own)");
        java.util.Map<String,Object> now=new java.util.TreeMap<String,Object>(ui);now.remove("rpm_step");now.put("theme","red");
        f.feed(com.veloster.vehicle.CarOutlet.cfgLine(now,ui));check(f.kind==com.i30pd.seconddisplay.Frame.CFG&&!f.cfgFull&&f.cfg.containsKey("rpm_step")&&f.cfg.get("rpm_step")==null,"a change line: gone is null");
        c.merge(f.cfg,false);c.apply(true,"n",true);
        check(com.veloster.vehicle.Theme.current().id.equals("red")&&com.veloster.vehicle.RpmText.step==com.veloster.vehicle.RpmText.DEFAULT&&c.shiftTarget==5500,"changed theme, rpm step back to default, the rest kept");
        c.apply(false,"teal",false);
        check(com.veloster.vehicle.Theme.current().id.equals("teal")&&!c.clock12&&com.veloster.vehicle.Tiles.picked[1][1]==-1&&!c.modeColor,"this phone's own: its theme, the rest default");
        check(c.shiftTarget==5500,"the shift target is the car's, whatever is followed: F1's − / + here set the car's (12-25)");
        com.i30pd.seconddisplay.Frame g=new com.i30pd.seconddisplay.Frame();g.feed(c.line());com.veloster.vehicle.RemoteConfig d=new com.veloster.vehicle.RemoteConfig();d.merge(g.cfg,g.cfgFull);
        check(d.car.equals(c.car)&&g.cfgFull,"kept line reads back: "+c.line());
        check(!f.feed("{\"cfg\":1,\"v\":[1]}")&&f.kind==com.i30pd.seconddisplay.Frame.NONE,"a cfg line without values is skipped");
        c.apply(true,"n",true);com.veloster.vehicle.Theme.select("n");com.veloster.vehicle.Tiles.picked[1][1]=-1;com.veloster.vehicle.RpmText.set(com.veloster.vehicle.RpmText.DEFAULT);
    }
}
