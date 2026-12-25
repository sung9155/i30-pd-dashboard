package com.veloster.vehicle;

/**
 * Downshift targets for the 람다 and RPM screens, the 파워트레인 screen, the downshift sounds and the rev-match cue: the rpm
 * each gear one to three below the current one would turn at this speed. One calculation for all of them (owner 12-18,
 * all_dup 1A): the ratio this car's gears were learned at while driving (GearRatios, on the car's own speed) first, else
 * the table (GearRpm.perKmh: the 1.6 T-GDi 6MT table, the 7DCT's overall ratios), else none (a diesel before the gear has
 * been driven). The speed is the car's own (not the GPS-corrected display speed): the ratios are learned against it.
 * Only gears the engine can take count: from LOW_RPM up to the redline; one that would over-rev is left out, not warned
 * about (the owner's call: people read a positive cue faster than a negative one). The rev match itself (clutch in, the
 * rpm within MATCH_RPM of a target) needs a clutch pedal, so it is the 6MT's only. No Android: host-tested.
 */
public final class RevMatch {
    public static final float MATCH_RPM=100,LOW_RPM=1500;
    private RevMatch(){}

    /** A petrol 6MT: the car the ratio table fits, and the one with a clutch to match the blip on. */
    public static boolean applies(VehicleProfile p){return p.trans==VehicleProfile.Trans.MT&&p.fuel==VehicleProfile.Fuel.PETROL;}
    /** The clutch in or the brake pressed (Telemetry.braking): the moment of a downshift, when the marks show at full strength. */
    public static boolean active(Telemetry.Sample[] s){
        Telemetry.Sample k=s[Telemetry.CLUTCH],b=s[10],sw=s[Telemetry.BRAKE_SWITCH];
        return k.valid&&k.value>0||Telemetry.braking(sw.valid?sw.value:Float.NaN,b.valid?b.value:Float.NaN);
    }
    /** The rpm gear g would turn at this speed (the car's own km/h), to 50 rpm: learned first, else the table; NaN without either. */
    public static float rpmIn(VehicleProfile p,GearRatios learned,float kmh,int g){
        float k=Float.isNaN(kmh)?Float.NaN:GearRpm.perKmh(p,learned,g);return Float.isNaN(k)?k:Math.round(kmh*k/50f)*50f;
    }
    /** The one target list (RPM screen, 람다, sounds, rev match): gears below base (and base itself when withBase: the RPM
     *  screen coasting in N after it) that the engine can take at kmh (the car's own speed, 10 up), nearest first; a 6MT
     *  up to three down, a DCT one (the paddle steps one gear at a time). Fills gear[] / rpm[] up to their length. */
    public static int targetsFrom(VehicleProfile p,GearRatios learned,float kmh,int base,boolean withBase,float redline,int[] gear,float[] rpm){
        if(p.unknown(redline))return 0;   // the car's redline is not known: no gear down is called safe
        if(!(kmh>=10)||base<1||base>p.topGear)return 0;
        int most=p.trans==VehicleProfile.Trans.MT?3:1,n=0;
        for(int k=withBase?0:1;k<=most&&base-k>=1&&n<gear.length;k++){float t=rpmIn(p,learned,kmh,base-k);
            if(t>=LOW_RPM&&t<redline){gear[n]=base-k;rpm[n]=t;n++;}}
        return n;
    }
    /** Fills gear[] / rpm[] (length 3, one gear down first) with the gears worth showing from the gear the car is in. */
    public static int targets(Telemetry.Sample[] s,VehicleProfile p,GearRatios learned,int[] gear,float[] rpm){
        Telemetry.Sample g=s[8],v=s[7];if(!g.valid||!v.valid)return 0;
        return targetsFrom(p,learned,v.value,(int)g.value,false,p.redline,gear,rpm);
    }
    /** The petrol 6MT's targets from the table alone (host tests). */
    public static int targets(float kmh,float current,float redline,int[] gear,float[] rpm){
        return Float.isNaN(current)?0:targetsFrom(VehicleProfile.PETROL_MT,null,kmh,(int)current,false,redline,gear,rpm);
    }
    /** The gear the rpm is matched to (6MT, clutch in, within MATCH_RPM of its target), or 0; the engine's learned ratios
     *  (CarEngine.stats, the same the screens draw the targets from). */
    public static int matched(Telemetry.Sample[] s,VehicleProfile p){return matched(s,p,CarEngine.stats.ratios);}
    public static int matched(Telemetry.Sample[] s,VehicleProfile p,GearRatios learned){
        Telemetry.Sample k=s[Telemetry.CLUTCH],r=s[0],g=s[8],v=s[7];
        if(!applies(p)||!k.valid||k.value<=0||!r.valid||!g.valid||!v.valid)return 0;
        return matched(p,learned,r.value,v.value,(int)g.value,p.redline);
    }
    /** How many gears down the blip is matched to (1-3), or 0: the 람다 screen's downshift sounds. */
    public static int downs(Telemetry.Sample[] s,VehicleProfile p){
        int m=matched(s,p);return m>0?(int)s[8].value-m:0;
    }
    /** When a downshift sound plays: as the blip lands on a gear's target, once; not again for the same gear within
     *  MIN_GAP ms, so rpm hovering at the edge of the window does not chirp. Pure, host-tested. */
    public static final class Cue {
        public static final long MIN_GAP=800;
        private int was,lastDowns;private long lastAt=Long.MIN_VALUE/2;
        public int fire(int downs,long now){
            boolean edge=downs>0&&downs!=was;was=downs;
            if(!edge||downs==lastDowns&&now-lastAt<MIN_GAP)return 0;
            lastDowns=downs;lastAt=now;return downs;
        }
    }
    /** With the clutch in: the lower gear whose target the rpm is within MATCH_RPM of, or 0 (the table: host tests). */
    public static int matched(float rpm,float kmh,float current,float redline){
        return Float.isNaN(current)?0:matched(VehicleProfile.PETROL_MT,null,rpm,kmh,(int)current,redline);
    }
    static int matched(VehicleProfile p,GearRatios learned,float rpm,float kmh,int current,float redline){
        int[] g=new int[3];float[] t=new float[3];int n=targetsFrom(p,learned,kmh,current,false,redline,g,t);
        for(int i=0;i<n;i++)if(Math.abs(rpm-t[i])<=MATCH_RPM)return g[i];
        return 0;
    }
}
