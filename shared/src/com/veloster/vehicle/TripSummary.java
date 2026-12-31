package com.veloster.vehicle;

import java.util.Locale;

/** 시동 끈 뒤 주행 요약 (owner 2026-12-11): one drive from the engine's first rpm to ACC off (the stock
 *  ACTION_ACC_STATUS_CHANGED, VehicleDash.accWatch) or QUIET_MS without the engine, summed on the main thread
 *  (VehicleDash.engineMain, once per state: primitives only, nothing made per state). end() makes its line, in the phone's
 *  DriveLog.Trip keys ("car": its id, the start's wall ms); keep() holds the newest KEEP (prefs "trip_sum"), and the outlet
 *  sends them all on each connection ({"trips":1,"l":[..]}), so a phone away at ACC off gets them next time.
 *  급가속 · 급제동: the speed's change over about a second (RATE_MS, the speed sample's own time), LAUNCH_KMH_S up or
 *  BRAKE_KMH_S down; one count per episode (again after it fell under half). Plain Java: host-tested (TripSummaryTest). */
public final class TripSummary {
    // ponytail: first values, 0.28 G and 0.31 G (Progressive's hard brake is 7 mph/s = 11.3 km/h/s); tune from a real drive.
    public static final float LAUNCH_KMH_S=10f,BRAKE_KMH_S=11f;
    public static final long RATE_MS=1000,GAP_MS=5000,QUIET_MS=120000;
    public static final int KEEP=5;public static final double MIN_KM=0.2;
    private static final int RING=32;

    private long startWall,endWall,lastAt=-1,onAt=-1,ms,spAt=Long.MIN_VALUE;
    private double km,fuelKm,fuelL;
    private float maxKmh=Float.NaN,maxRpm=Float.NaN,maxBoost=Float.NaN,maxCool=Float.NaN,maxOil=Float.NaN,odo0=Float.NaN,odo1=Float.NaN;
    private int launches,brakes;private final Harsh harsh=new Harsh();private final Battery bat=new Battery();

    /** The 12 V battery over one drive, by its own sensor: the charge first and last heard, the lowest and highest voltage; NaN
     *  without that sensor (the ECU's voltage alone is not taken). The one definition: the phone's own drives use it too
     *  (DriveLog). Numbers only, no verdict. Its keys come last in the line: an app without them leaves them be. */
    public static final class Battery{
        public double soc0=Double.NaN,soc1=Double.NaN,vMin=Double.NaN,vMax=Double.NaN;
        /** The sensor marked its charge as not settled (Telemetry.BAT_REF) at the start or the end. */
        public boolean ref;private boolean ref0;
        public void feed(double soc,double volt,boolean settling){
            if(Double.isNaN(soc))return;
            if(Double.isNaN(soc0)){soc0=soc;ref0=settling;}soc1=soc;ref=ref0||settling;
            if(!Double.isNaN(volt)){vMin=Double.isNaN(vMin)?volt:Math.min(vMin,volt);vMax=Double.isNaN(vMax)?volt:Math.max(vMax,volt);}
        }
        public boolean any(){return !Double.isNaN(soc0);}
        public void clear(){soc0=soc1=vMin=vMax=Double.NaN;ref=ref0=false;}
        /** Its keys for a summary line, a comma first; "" when nothing was heard. */
        public String json(){return any()?",\"soc0\":"+n(soc0)+",\"soc1\":"+n(soc1)+",\"v_min\":"+n(vMin)+",\"v_max\":"+n(vMax)+(ref?",\"soc_ref\":1":""):"";}
        public void read(java.util.Map<String,Object> m){soc0=num(m.get("soc0"));soc1=num(m.get("soc1"));vMin=num(m.get("v_min"));vMax=num(m.get("v_max"));ref=ref0=num(m.get("soc_ref"))>0;}
    }

    /** The one 이번 주행 distance (owner 12-18 all_dup 2A): this drive's km and time (since the engine's first rpm; 0 between
     *  drives), and km / km with fuel known / litres summed since the app started (never reset: 에코's fare keeps where it began,
     *  EcoCluster.reset). The car's drive (VehicleDash.TRIP) sets them, publish(); the phone takes the car's (CarSums).
     *  80년대 TRIP, 워프 DISTANCE, 네온 드라이브 TRIP and the floating TRIP read driveKm; nothing else sums a distance. */
    public static volatile float driveKm;public static volatile long driveMs;
    public static volatile double sumKm,sumFuelKm,sumFuelL;
    private double totKm,totFuelKm,totFuelL;
    /** This drive's numbers out to the statics above (the car's one TripSummary, after each feed). */
    public void publish(){driveKm=active()?(float)km:0;driveMs=active()?ms:0;sumKm=totKm;sumFuelKm=totFuelKm;sumFuelL=totFuelL;}

    /** A drive under way (the engine was seen running since the last end). */
    public boolean active(){return startWall!=0;}

    /** One engine state: now = its elapsed ms, wall = the clock. The samples as the screens read them (valid, under 1 s old).
     *  Returns the ended drive's line when the engine has been away QUIET_MS (no ACC broadcast on this head unit), else null. */
    public String feed(Telemetry.Sample[] s,long now,long wall){
        Telemetry.Sample sp=s[7];
        float oil=f(s[Telemetry.OIL_ECU],now);if(Float.isNaN(oil))oil=f(s[1],now);
        if(f(s[0],now)>0||f(s[7],now)>0)bat.feed(f(s[Telemetry.BAT_SOC],now),f(s[Telemetry.BAT_VOLTAGE],now),f(s[Telemetry.BAT_REF],now)>0);   // the engine on, as the drive itself
        return feed(now,wall,f(s[0],now),sp.valid&&sp.age(now)<=1000?sp.value*Telemetry.speedScale:Float.NaN,now-sp.age(now),
            f(s[Telemetry.BOOST],now),f(s[2],now),oil,f(s[Telemetry.FUEL_RATE],now),f(s[Telemetry.ODOMETER],now));
    }
    private static float f(Telemetry.Sample x,long now){return x!=null&&x.valid&&x.age(now)<=1000?x.value:Float.NaN;}

    /** The same with the values themselves (NaN: not received); kmhAt is the speed sample's time. */
    public String feed(long now,long wall,float rpm,float kmh,long kmhAt,float boost,float cool,float oil,float fuelLh,float odo){
        boolean on=rpm>0||kmh>0;   // rolling at 0 rpm: a hybrid on its motor
        if(!active()){if(!on)return null;startWall=wall;}
        if(!on){lastAt=-1;return onAt>=0&&now-onAt>QUIET_MS?end(wall):null;}
        long dt=lastAt>=0&&now>lastAt&&now-lastAt<=GAP_MS?now-lastAt:0;lastAt=now;onAt=now;endWall=wall;ms+=dt;
        if(!Float.isNaN(kmh)){double dk=kmh*dt/3600000.0;km+=dk;totKm+=dk;maxKmh=max(maxKmh,kmh);
            if(!Float.isNaN(fuelLh)&&fuelLh>=0){double dl=fuelLh*dt/3600000.0;fuelL+=dl;fuelKm+=dk;totFuelL+=dl;totFuelKm+=dk;}
            if(kmhAt!=spAt){spAt=kmhAt;int h=harsh.speed(kmhAt,kmh);if(h==Harsh.LAUNCH)launches++;else if(h==Harsh.BRAKE)brakes++;}}
        maxRpm=max(maxRpm,rpm);maxBoost=max(maxBoost,boost);maxCool=max(maxCool,cool);maxOil=max(maxOil,oil);
        if(!Float.isNaN(odo)&&odo>0){if(Float.isNaN(odo0))odo0=odo;odo1=odo;}
        return null;
    }
    private static float max(float a,float b){return Float.isNaN(b)?a:Float.isNaN(a)?b:Math.max(a,b);}
    /** 급가속 · 급제동, the one definition (owner 12-18 all_dup 4A: the phone's 리포트 counts with this too, DriveLog): the speed's
     *  rate against the newest sample at least RATE_MS older (up to twice that: a hole is no rate). */
    public static final class Harsh{
        public static final int LAUNCH=1,BRAKE=2;
        private final long[] rt=new long[RING];private final float[] rv=new float[RING];private int head,n;private boolean inLaunch,inBrake;
        /** One speed sample (km/h at its time t): LAUNCH or BRAKE when one starts with it, else 0. */
        public int speed(long t,float v){
            float rate=Float.NaN;
            for(int i=0;i<n;i++){int k=(head-1-i+RING)%RING;long d=t-rt[k];if(d>=RATE_MS){if(d<=2*RATE_MS)rate=(v-rv[k])*1000f/d;break;}}
            rt[head]=t;rv[head]=v;head=(head+1)%RING;if(n<RING)n++;
            if(Float.isNaN(rate))return 0;int out=0;
            if(rate>=LAUNCH_KMH_S){if(!inLaunch)out=LAUNCH;inLaunch=true;}else if(rate<LAUNCH_KMH_S/2)inLaunch=false;
            if(rate<=-BRAKE_KMH_S){if(!inBrake)out=BRAKE;inBrake=true;}else if(rate>-BRAKE_KMH_S/2)inBrake=false;
            return out;
        }
        void clear(){head=n=0;inLaunch=inBrake=false;}
    }

    /** ACC off (or QUIET_MS): the drive's line, or null when nothing was driven (under MIN_KM); starts over either way. */
    public String end(long wall){
        if(!active())return null;
        double d=km;float o=odo1-odo0;if(!Float.isNaN(o)&&o>=0&&o<2000&&o-km>1.5)d=o;   // the odometer (whole km) only where the sum missed a stretch
        String line=d<MIN_KM?null:line(startWall,endWall>0?endWall:wall,ms,d);
        reset();return line;
    }
    private String line(long start,long end,long ms,double d){
        StringBuilder b=new StringBuilder(320).append("{\"v\":1,\"car\":").append(start).append(",\"start\":").append(start).append(",\"end\":").append(end)
            .append(",\"ms\":").append(ms).append(",\"km\":").append(n(d)).append(",\"max_kmh\":").append(n(maxKmh))
            .append(",\"fuel_km\":").append(n(fuelKm)).append(",\"fuel_l\":").append(n(fuelL)).append(",\"boost\":").append(n(maxBoost))
            .append(",\"rpm\":").append(n(maxRpm)).append(",\"cool\":").append(n(maxCool)).append(",\"oil\":").append(n(maxOil))
            .append(",\"smooth\":-1,\"launch\":").append(launches).append(",\"brake\":").append(brakes).append(bat.json()).append('}');
        return b.toString();
    }
    private static String n(double v){return Double.isNaN(v)||Double.isInfinite(v)?"null":String.format(Locale.US,"%.3f",v);}
    private void reset(){startWall=endWall=0;lastAt=onAt=-1;ms=0;spAt=Long.MIN_VALUE;km=fuelKm=fuelL=0;
        maxKmh=maxRpm=maxBoost=maxCool=maxOil=odo0=odo1=Float.NaN;launches=brakes=0;harsh.clear();bat.clear();}

    /** The kept lines (newest first, one a line) with line on top, KEEP at most. */
    public static String keep(String kept,String line){
        StringBuilder b=new StringBuilder(line);int k=1;
        if(kept!=null)for(String l:kept.split("\n"))if(!l.isEmpty()&&k<KEEP&&!l.equals(line)){b.append('\n').append(l);k++;}
        return b.toString();
    }
    /** The outlet's line for the kept drives, null when none. */
    public static String outLine(String kept){
        if(kept==null||kept.isEmpty())return null;
        return "{\"trips\":1,\"l\":["+kept.replace("\n",",")+"]}";
    }
    /** One log line for an ended drive (VehicleDash: TRIP end ...). */
    public static String log(String line){
        java.util.Map<String,Object> m=SettingsBackup.parseJson(line);
        return String.format(Locale.US,"%.1f km, %d min, max %.0f km/h, launches %s, brakes %s",num(m.get("km")),Math.round(num(m.get("ms"))/60000),num(m.get("max_kmh")),m.get("launch"),m.get("brake"));
    }
    private static double num(Object o){return o instanceof Number?((Number)o).doubleValue():Double.NaN;}
}
