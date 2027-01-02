package com.veloster.vehicle;

/**
 * rpm per km/h of each gear, learned while driving, for gearboxes without a ratio table here (the 7DCT, a diesel): a
 * gear counts once it has held HOLD_MS with the clutch closed, above MIN_KMH and MIN_RPM, and then follows the reading
 * slowly (a smoothing factor of 0.05 a sample). A gear never driven yet has no ratio here (GearRpm / RevMatch fall back
 * to the petrol tables). Kept across starts (owner 12-13): keep(), each state. No Android: host-tested.
 */
public final class GearRatios {
    /** pit_vehicle_ui, encode()'s text; other cars than the i30 PD send it to the phone too (CarOutlet.config). */
    public static final String KEY="gear_ratios";
    public static final long HOLD_MS=1500;public static final float MIN_KMH=20,MIN_RPM=1000;
    /** The last text of another gearbox: what the car was told to be for a while (a diesel or a 6MT before its first values, a
     *  petrol car without its spark signal) does not write over its own. ponytail: one kept, a key per gearbox if three ever mix. */
    static final String WAS="gear_ratios_was";
    private final float[] perKmh=new float[9];
    private final boolean[] driven=new boolean[9];   // learned on since the start, not only read
    private int gear=-1;private long since;private int changes;
    /** A torque converter slips by its load: a gear counts only while rpm per km/h has kept within this (max / min) for HOLD_MS. */
    static final float STEADY=1.03f;
    private float lo,hi;

    /** An automatic (AT): only locked, or as good as. */
    public void updateAt(long now,float gearValue,float rpm,float kmh){updateAt(now,gearValue,rpm,kmh,rpmAt+1,kmhAt+1);}
    /** rpmAt, kmhAt: when the two values came (update). */
    void updateAt(long now,float gearValue,float rpm,float kmh,long rpmAt,long kmhAt){
        float x=kmh>=MIN_KMH&&rpm>=MIN_RPM?rpm/kmh:Float.NaN;int g=Float.isNaN(gearValue)?-1:(int)gearValue;
        if(g!=gear||Float.isNaN(x)||x>lo*STEADY||x*STEADY<hi){gear=g;since=now;lo=hi=x;return;}
        lo=Math.min(lo,x);hi=Math.max(hi,x);update(now,gearValue,rpm,kmh,false,rpmAt,kmhAt);
    }

    /** Every frame; clutch: a 6MT clutch pedal in (a DCT passes false). */
    public void update(long now,float gearValue,float rpm,float kmh,boolean clutch){update(now,gearValue,rpm,kmh,clutch,rpmAt+1,kmhAt+1);}
    private long rpmAt=-1,kmhAt=-1;   // the values last learned from
    /** rpmAt, kmhAt: when the two values came. The engine ticks over the same ones two or three times: each is learned from once,
     *  so how fast a gear follows is the car's rate, not the ticks'. */
    void update(long now,float gearValue,float rpm,float kmh,boolean clutch,long rpmAt,long kmhAt){
        int g=Float.isNaN(gearValue)?-1:(int)gearValue;
        if(g!=gear){gear=g;since=now;return;}
        if(g<1||g>8||clutch||!(kmh>=MIN_KMH)||!(rpm>=MIN_RPM)||now-since<HOLD_MS||rpmAt==this.rpmAt||kmhAt==this.kmhAt)return;
        this.rpmAt=rpmAt;this.kmhAt=kmhAt;
        float x=rpm/kmh;perKmh[g]=perKmh[g]==0?x:perKmh[g]+(x-perKmh[g])*0.05f;driven[g]=true;changes++;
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
        java.util.Arrays.fill(perKmh,0);java.util.Arrays.fill(driven,false);
        float[] t=read(text,tag);if(t!=null)System.arraycopy(t,0,perKmh,0,9);
    }
    /** encode(tag)'s values; null: another gearbox, damaged, or all zeros (written over the learned ones until 2026-12-26). */
    private static float[] read(String text,String tag){
        if(text==null||!text.startsWith(tag+":"))return null;
        String[] v=text.substring(tag.length()+1).split(",");if(v.length!=8)return null;
        float[] t=new float[9];boolean any=false;
        try{for(int g=1;g<=8;g++){float x=Float.parseFloat(v[g-1]);if(!(x>=0&&x<1000))return null;t[g]=x;any|=x>0;}}catch(NumberFormatException e){return null;}
        return any?t:null;
    }
    // ---- kept in pit_vehicle_ui across starts: VehicleDash reads it with the settings (load), engineMain asks each state (keep).
    // The first states can come before the settings (마지막 화면), and the gearbox is only known a while after both: so each of the
    // two reads first, and reads again when the gearbox changes. ----
    static final long KEEP_MS=60000;
    private long savedAt=Long.MIN_VALUE/2;private int savedN;private VehicleProfile from;
    private static String tag(VehicleProfile p){return p.fuel.name()+"_"+p.trans.name();}
    /** This gearbox's saved ratios, for the gears not driven since the start. Main thread, as all below. */
    public void load(MaintItems.Store s,VehicleProfile p){
        if(p==from)return;from=p;
        String t=tag(p);float[] k=read(s.get(KEY),t);if(k==null)k=read(s.get(WAS),t);
        for(int g=1;g<=8;g++)if(!driven[g])perKmh[g]=k==null?0:k[g];
    }
    /** A backup put back (BackupRecords), {KEY's text, WAS's}: this car's own ratios stay, the gears it has not learned come from the
     *  file; the file's of another gearbox are kept beside them (WAS). */
    static String[] merged(String key,String was,String fileKey,String fileWas){
        float[] a=any(key),b=any(fileKey);
        if(a==null)return new String[]{fileKey==null?key:fileKey,any(was)!=null?was:fileWas};
        if(b!=null){String t=key.substring(0,key.indexOf(':'));
            if(fileKey.startsWith(t+":")){StringBuilder o=new StringBuilder(t).append(':');for(int g=1;g<=8;g++)o.append(g>1?",":"").append(a[g]==0?b[g]:a[g]);key=o.toString();}
            else fileWas=fileKey;}
        return new String[]{key,any(was)!=null?was:fileWas};
    }
    private static float[] any(String text){int c=text==null?-1:text.indexOf(':');return c<1?null:read(text,text.substring(0,c));}
    /** Each state: saved once a minute when a gear was learned on. */
    public void keep(MaintItems.Store s,VehicleProfile p,long now){
        load(s,p);
        if(changes==savedN||now-savedAt<=KEEP_MS)return;   // nothing learned: nothing written
        savedAt=now;savedN=changes;
        String t=tag(p),old=s.get(KEY);int c=old==null?-1:old.indexOf(':');
        float[] had=read(old,t);if(had!=null)for(int g=1;g<=8;g++)if(perKmh[g]==0)perKmh[g]=had[g];   // a backup put back while the app ran on (the phone's, no dashboard up): its gears stay
        if(c>0&&!old.startsWith(t+":")&&read(old,old.substring(0,c))!=null)s.put(WAS,old);
        s.put(KEY,encode(t));
    }
    /** 지우기, the saved ones too. */
    public void clear(MaintItems.Store s){reset();savedN=changes;s.put(KEY,"");s.put(WAS,"");}
    /** 지우기: nothing learned (the tables show until the gears are driven again). */
    public void reset(){java.util.Arrays.fill(perKmh,0);java.util.Arrays.fill(driven,false);changes++;}
    /** rpm per km/h of gear g as learned; NaN before g has been driven. */
    public float perKmh(int g){return g<1||g>8||perKmh[g]==0?Float.NaN:perKmh[g];}
    /** The rpm gear g would turn at this speed, to 50 rpm; NaN before g has been driven. */
    public float rpmIn(float kmh,int g){
        return g<1||g>8||perKmh[g]==0||Float.isNaN(kmh)?Float.NaN:Math.round(kmh*perKmh[g]/50f)*50f;
    }
}
