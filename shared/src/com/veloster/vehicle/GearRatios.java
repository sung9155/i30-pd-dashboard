package com.veloster.vehicle;

/**
 * rpm per km/h of each gear, learned while driving, for gearboxes without a ratio table here (the 7DCT, a diesel): a
 * gear counts once it has held HOLD_MS with the clutch closed, above MIN_KMH and MIN_RPM, and then follows the reading
 * slowly (a smoothing factor of 0.05 a sample). A gear never driven yet has no ratio here (GearRpm / RevMatch fall back
 * to the petrol tables). Kept across starts (owner 12-13): encode() is saved once a minute when changed() moved, restore()
 * at start. No Android: host-tested.
 */
public final class GearRatios {
    /** pit_vehicle_ui, encode()'s text; other cars than the i30 PD send it to the phone too (CarOutlet.config). */
    public static final String KEY="gear_ratios";
    public static final long HOLD_MS=1500;public static final float MIN_KMH=20,MIN_RPM=1000;
    private final float[] perKmh=new float[9];
    private int gear=-1;private long since;private int changes;
    /** A torque converter slips by its load: a gear counts only while rpm per km/h has kept within this (max / min) for HOLD_MS. */
    static final float STEADY=1.03f;
    private float lo,hi;

    /** An automatic (AT): only locked, or as good as. */
    public void updateAt(long now,float gearValue,float rpm,float kmh){
        float x=kmh>=MIN_KMH&&rpm>=MIN_RPM?rpm/kmh:Float.NaN;int g=Float.isNaN(gearValue)?-1:(int)gearValue;
        if(g!=gear||Float.isNaN(x)||x>lo*STEADY||x*STEADY<hi){gear=g;since=now;lo=hi=x;return;}
        lo=Math.min(lo,x);hi=Math.max(hi,x);update(now,gearValue,rpm,kmh,false);
    }

    /** Every frame; clutch: a 6MT clutch pedal in (a DCT passes false). */
    public void update(long now,float gearValue,float rpm,float kmh,boolean clutch){
        int g=Float.isNaN(gearValue)?-1:(int)gearValue;
        if(g!=gear){gear=g;since=now;return;}
        if(g<1||g>8||clutch||!(kmh>=MIN_KMH)||!(rpm>=MIN_RPM)||now-since<HOLD_MS)return;
        float x=rpm/kmh;perKmh[g]=perKmh[g]==0?x:perKmh[g]+(x-perKmh[g])*0.05f;changes++;
    }
    /** Counts learned updates: save when it moved since the last save. */
    public int changes(){return changes;}
    /** The learned values as "tag:g1,g2,...,g8" (0 = not learned); tag names the gearbox they were learned on. */
    public String encode(String tag){
        StringBuilder b=new StringBuilder(tag).append(':');
        for(int g=1;g<=8;g++){if(g>1)b.append(',');b.append(perKmh[g]);}
        return b.toString();
    }
    /** Puts back what encode(tag) wrote; a text for another gearbox (tag differs) or a damaged one leaves nothing learned. */
    public void restore(String text,String tag){
        java.util.Arrays.fill(perKmh,0);
        if(text==null||!text.startsWith(tag+":"))return;
        String[] v=text.substring(tag.length()+1).split(",");if(v.length!=8)return;
        float[] t=new float[9];
        try{for(int g=1;g<=8;g++){float x=Float.parseFloat(v[g-1]);if(!(x>=0&&x<1000))return;t[g]=x;}}catch(NumberFormatException e){return;}
        System.arraycopy(t,0,perKmh,0,9);
    }
    // ---- kept in pit_vehicle_ui across starts: VehicleDash reads it with the settings (load), engineMain asks each state (keep) ----
    static final long KEEP_MS=60000;
    private long savedAt=Long.MIN_VALUE/2;private int savedN=-1;
    private static String tag(VehicleProfile p){return p.fuel.name()+"_"+p.trans.name();}
    /** With the settings (the dashboard's view, the floating window): once a process. Main thread, as all below. */
    public void load(MaintItems.Store s,VehicleProfile p){if(savedN<0){restore(s.get(KEY),tag(p));savedN=changes;}}
    /** Each state: saved once a minute when a gear was learned on. */
    public void keep(MaintItems.Store s,VehicleProfile p,long now){
        if(changes==savedN||now-savedAt<=KEEP_MS)return;
        savedAt=now;savedN=changes;s.put(KEY,encode(tag(p)));
    }
    /** 지우기, the saved ones too. */
    public void clear(MaintItems.Store s){reset();savedN=changes;s.put(KEY,"");}
    /** 지우기: nothing learned (the tables show until the gears are driven again). */
    public void reset(){java.util.Arrays.fill(perKmh,0);changes++;}
    /** rpm per km/h of gear g as learned; NaN before g has been driven. */
    public float perKmh(int g){return g<1||g>8||perKmh[g]==0?Float.NaN:perKmh[g];}
    /** The rpm gear g would turn at this speed, to 50 rpm; NaN before g has been driven. */
    public float rpmIn(float kmh,int g){
        return g<1||g>8||perKmh[g]==0||Float.isNaN(kmh)?Float.NaN:Math.round(kmh*perKmh[g]/50f)*50f;
    }
}
