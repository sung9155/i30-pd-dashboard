package com.veloster.dashboard;

import com.veloster.vehicle.CarModel;
import com.veloster.vehicle.Telemetry;
import k88.HeadSignals;

/** 집 헤드유닛 대역 (scripts/k88): what it sends as each car comes out of the app's own decoder as the drive it was told. */
public final class HeadSignalsTest {
    static int checks;
    static void near(String what,Telemetry t,int id,double want,double by,long now){
        checks++;Telemetry.Sample s=t.sample(id,now);if(!s.valid||Math.abs(s.value-want)>by)throw new AssertionError(what+": wanted "+want+", got "+(s.valid?""+s.value:"nothing"));}
    /** The car's slot table turned round, as Head does on the tablet. */
    static HeadSignals.Slots slots(final CarModel car){return new HeadSignals.Slots(){
        public int car(int pd){for(int i=0;i<256;i++)if(car.slot(i)==pd)return i;return -1;}
        public int size(int pd,int full){return car.size(pd,full);}};}
    public static void main(String[] a){
        try{for(String product:new String[]{"pd_kr","ad_kr","js_kr","lffl_kr","adpe_kr","ig_kr","os_kr","os19_kr","tlfl_kr","qx_kr","tm_kr","ig19_kr"}){
            CarModel.use(product);CarModel car=CarModel.current();if(!car.product.equals(product))throw new AssertionError(product);
            final Telemetry t=new Telemetry();
            HscanFrameDecoder d=new HscanFrameDecoder(new HscanFrameDecoder.Sink(){public void record(int f,byte[] b,long at){t.hscanPd(0xc7,f,b,at);}});
            HeadSignals h=new HeadSignals("0:0:P:0:0 3:0:D:0:20 4:0:D:30:0 14:60:D:30:0 20:60:D:12:0",false);
            long now=100000;
            for(int i=0;i<=20000/81;i++,now+=81){h.at(i*0.081);byte[] b=h.block(slots(car));d.accept(b,0,b.length,now);
                if(i==12){near(product+" stands",t,7,0,0.1,now);near(product+" idles",t,0,780,80,now);}
                if(i==43)near(product+" brake",t,10,15,10,now);}
            now-=81;HeadSignals.State s=h.now;
            near(product+" speed",t,7,60,0.6,now);near(product+" rpm",t,0,s.rpm,2,now);near(product+" coolant",t,2,86,1,now);
            near(product+" gear lever",t,Telemetry.GEAR_SELECTOR,3,0,now);near(product+" outside",t,Telemetry.AMBIENT,18,0.6,now);near(product+" intake",t,Telemetry.INTAKE,31,1,now);
            near(product+" odometer",t,Telemetry.ODOMETER,12345,1,now);
            if(car.battery()){near(product+" battery",t,Telemetry.BAT_SOC,68,0,now);near(product+" battery V",t,Telemetry.BAT_VOLTAGE,14.1,0.2,now);}
            if(product.equals("pd_kr"))near("gear",t,8,s.gear,0,now);}
        }finally{CarModel.use("pd_kr");}
        HeadSignals off=new HeadSignals("0:0:P:0:0 1:0:X:0:0 5:0:X:0:0",false);for(double t=0;t<5;t+=0.081)off.at(t);
        checks++;if(off.now.rpm!=0)throw new AssertionError("engine off, rpm "+off.now.rpm);
        checks++;if((off.obd(HeadSignals.EMS,new byte[]{1,0x46})[2]&255)!=58)throw new AssertionError("outside air");
        for(String bad:new String[]{"0:0:P:0","0:0:Q:0:0","2:0:P:0:0 1:0:P:0:0"})try{new HeadSignals(bad,false);throw new AssertionError("took "+bad);}catch(IllegalArgumentException e){checks++;}
        System.out.println("HeadSignalsTest: "+checks+" checks");
    }
}
