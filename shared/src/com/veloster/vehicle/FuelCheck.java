package com.veloster.vehicle;

/**
 * 주유 기록 · 연료 품질 (owner 12-11). A refuel is the tank level (OBD 01 2F, every 30 s) up by REFUEL_PCT or more over the
 * last level seen, twice in a row (one reading is a slosh); it is kept with the date, the odometer and the litres (the rise x
 * TANK_L). What the fuel did: the spark timing (EMS16 SPK_TIME_CUR, hscan) at warm engine and real load, kept per cell of
 * 500 rpm x 10 % load (TQI), for the tank before and the tank since. The verdict compares the two in the cells both have, each
 * weighted by the fewer samples: later spark after the refuel = more retard (the ECU pulling timing for knock).
 * Only values known to be right go in: no per-cylinder knock (22 E00A, scale not known), no octane learning (no identifier
 * found). A petrol engine only (a diesel has no spark).
 * How big a change means anything: two drives on one tank (12-01, report 2026-12-11/dyno_fuel) differed by
 * 1.8 degrees over 338 shared samples with the intake 5 °C warmer, and binning by intake temperature did not take it away, so
 * DEG is 3: it sees a tank much worse or better (a wrong grade, bad fuel), not one brand against another.
 * ponytail: each tank keeps its mean intake temperature and a gap over IAT_GAP says 판단 보류 instead of a correction.
 * TANK_L is the PD's 50 L; another car's comes from CarSpec, the litres NaN ("—") while it is not known. No Android: host-tested (FuelCheckTest).
 */
public final class FuelCheck {
    public static final float REFUEL_PCT=15,TANK_L=50,WARM_C=75,LOAD_MIN=25,DEG=3.0f,IAT_GAP=8;
    public static final int RPM_LO=1500,RPM_STEP=500,RPM_CELLS=8,LOAD_STEP=10,LOAD_CELLS=6,MIN_CELL=5,MIN_SAMPLES=200,KEEP=8;
    static final int CELLS=RPM_CELLS*LOAD_CELLS;

    /** One tank's spark: sum and count per cell, and the intake temperature's sum over the same samples. */
    public static final class Tank {
        final double[] sum=new double[CELLS];final int[] cnt=new int[CELLS];double iatSum;int iatN;
        public int samples(){int s=0;for(int c:cnt)s+=c;return s;}
        public float iat(){return iatN==0?Float.NaN:(float)(iatSum/iatN);}
        void clear(){java.util.Arrays.fill(sum,0);java.util.Arrays.fill(cnt,0);iatSum=0;iatN=0;}
        void copy(Tank o){System.arraycopy(o.sum,0,sum,0,CELLS);System.arraycopy(o.cnt,0,cnt,0,CELLS);iatSum=o.iatSum;iatN=o.iatN;}
        String enc(){StringBuilder b=new StringBuilder();b.append(Math.round(iatSum)).append(':').append(iatN);
            for(int i=0;i<CELLS;i++)if(cnt[i]>0)b.append(':').append(i).append('=').append(Math.round(sum[i]*10)/10.0).append('/').append(cnt[i]);return b.toString();}
        void dec(String s){clear();if(s.length()==0)return;String[] p=s.split(":");iatSum=Double.parseDouble(p[0]);iatN=Integer.parseInt(p[1]);
            for(int k=2;k<p.length;k++){int e=p[k].indexOf('='),sl=p[k].indexOf('/');int i=Integer.parseInt(p[k].substring(0,e));sum[i]=Double.parseDouble(p[k].substring(e+1,sl));cnt[i]=Integer.parseInt(p[k].substring(sl+1));}}
    }
    /** Mean spark after minus before over the shared cells (degrees; negative = more retard), NaN under MIN_SAMPLES shared. */
    public static float delta(Tank before,Tank after){
        double s=0,w=0;int n=0;
        for(int i=0;i<CELLS;i++){if(before.cnt[i]<MIN_CELL||after.cnt[i]<MIN_CELL)continue;
            int k=Math.min(before.cnt[i],after.cnt[i]);s+=k*(after.sum[i]/after.cnt[i]-before.sum[i]/before.cnt[i]);w+=k;n+=after.cnt[i];}
        return n<MIN_SAMPLES||w==0?Float.NaN:(float)(s/w);
    }
    /** "점화 리타드 늘어남" / "점화 비슷" / "점화 리타드 줄어듦" / "판단 보류 · 흡기 온도 차" / "자료 모으는 중". */
    public static String verdict(float d,Tank before,Tank after){
        if(Float.isNaN(d))return "자료 모으는 중";
        float a=before.iat(),b=after.iat();if(!Float.isNaN(a)&&!Float.isNaN(b)&&Math.abs(a-b)>IAT_GAP)return "판단 보류 · 흡기 온도 차";
        return d<=-DEG?"점화 리타드 늘어남":d>=DEG?"점화 리타드 줄어듦":"점화 비슷";
    }

    public static final class Refuel {
        public long wall;public float odo=Float.NaN,litres,from,to;public float delta=Float.NaN;public String verdict="자료 모으는 중";
    }

    // ---- state (kept in one string, MaintItems.Store key KEY) ----
    public static final String KEY="fuel_log";
    final Tank before=new Tank(),now=new Tank();
    public final java.util.List<Refuel> refuels=new java.util.ArrayList<Refuel>();   // newest last
    float level=Float.NaN,rise=Float.NaN;int version;

    /** A fuel level reading (OBD 2F, %): a rise held over two readings is a refuel. odo: km, NaN unknown. */
    public synchronized void level(float pct,long wall,float odo){
        if(Float.isNaN(pct))return;
        if(Float.isNaN(level)){level=pct;version++;return;}
        if(pct-level>=REFUEL_PCT){if(!Float.isNaN(rise)){refuel(wall,odo,level,pct);level=pct;rise=Float.NaN;}else rise=pct;return;}
        rise=Float.NaN;
        if(pct<level-.5f||pct>level+.5f&&pct<level+3){level=pct;version++;}   // a fill made with the head unit on rises in steps: up only by a little, so the step stays measured from before it
    }
    static float tankL(){return CarModel.current()==CarModel.PD?TANK_L:CarSpec.tankL();}
    private void refuel(long wall,float odo,float from,float to){
        Refuel r=new Refuel();r.wall=wall;r.odo=odo;r.from=from;r.to=to;r.litres=(to-from)/100*tankL();
        Refuel prev=refuels.isEmpty()?null:refuels.get(refuels.size()-1);
        if(prev!=null){prev.delta=delta(before,now);prev.verdict=verdict(prev.delta,before,now);}   // the old tank's verdict is final
        before.copy(now);now.clear();
        refuels.add(r);while(refuels.size()>KEEP)refuels.remove(0);version++;
    }
    /** A spark sample: degrees BTDC, rpm, TQI load %, coolant °C, intake °C (NaN allowed). Petrol, warm, loaded only. */
    public synchronized void spark(float deg,float rpm,float load,float coolant,float iat){
        if(Float.isNaN(deg)||Float.isNaN(rpm)||Float.isNaN(load)||!(coolant>=WARM_C)||load<LOAD_MIN)return;
        int r=(int)((rpm-RPM_LO)/RPM_STEP),l=(int)((load-LOAD_MIN)/LOAD_STEP);if(rpm<RPM_LO||r>=RPM_CELLS||l<0)return;if(l>=LOAD_CELLS)l=LOAD_CELLS-1;
        int c=r*LOAD_CELLS+l;now.sum[c]+=deg;now.cnt[c]++;if(!Float.isNaN(iat)){now.iatSum+=iat;now.iatN++;}
        if((now.cnt[c]&63)==0)version++;   // saved now and then, not every sample
    }
    /** The latest refuel with the live verdict (this tank against the one before); null before the first. */
    public synchronized Refuel latest(){
        if(refuels.isEmpty())return null;Refuel r=refuels.get(refuels.size()-1);r.delta=delta(before,now);r.verdict=verdict(r.delta,before,now);
        for(Refuel q:refuels)q.litres=(q.to-q.from)/100*tankL();   // the car may have been recognised since
        return r;
    }
    public int version(){return version;}

    public synchronized String encode(){
        StringBuilder b=new StringBuilder("1|").append(f(level)).append('|').append(before.enc()).append('|').append(now.enc()).append('|');
        for(int i=0;i<refuels.size();i++){Refuel r=refuels.get(i);if(i>0)b.append(';');
            b.append(r.wall).append(',').append(f(r.odo)).append(',').append(f(r.from)).append(',').append(f(r.to)).append(',').append(f(r.delta)).append(',').append(r.verdict.replace(",","").replace(";","").replace("|",""));}
        return b.toString();
    }
    public synchronized boolean decode(String s){
        if(s==null||s.length()==0)return false;
        try{String[] p=s.split("\\|",-1);if(p.length!=5||!p[0].equals("1"))return false;
            Tank b=new Tank(),n=new Tank();b.dec(p[2]);n.dec(p[3]);java.util.List<Refuel> l=new java.util.ArrayList<Refuel>();
            if(p[4].length()>0)for(String x:p[4].split(";")){String[] q=x.split(",",-1);Refuel r=new Refuel();r.wall=Long.parseLong(q[0]);r.odo=pf(q[1]);r.from=pf(q[2]);r.to=pf(q[3]);
                r.litres=(r.to-r.from)/100*tankL();r.delta=pf(q[4]);r.verdict=q[5];l.add(r);}
            level=pf(p[1]);before.copy(b);now.copy(n);refuels.clear();refuels.addAll(l);version++;return true;}
        catch(RuntimeException e){return false;}
    }
    /** Two saved logs as one (a backup put back on a car in use): mine with other's refuels it lacks, the newest KEEP. The spark
     *  tanks go with the newest refuel (mine at a tie), the level is mine. Nothing new, or other not readable: mine as it is. */
    static String merge(String mine,String other){
        FuelCheck a=new FuelCheck(),b=new FuelCheck();
        if(!b.decode(other))return mine;if(!a.decode(mine))return other;
        java.util.TreeMap<Long,Refuel> all=new java.util.TreeMap<Long,Refuel>();
        for(Refuel r:b.refuels)all.put(r.wall,r);for(Refuel r:a.refuels)all.put(r.wall,r);
        if(all.size()==a.refuels.size())return mine;
        long top=a.refuels.isEmpty()?Long.MIN_VALUE:a.refuels.get(a.refuels.size()-1).wall;
        if(all.lastKey()>top){a.before.copy(b.before);a.now.copy(b.now);}
        while(all.size()>KEEP)all.remove(all.firstKey());
        a.refuels.clear();a.refuels.addAll(all.values());if(Float.isNaN(a.level))a.level=b.level;
        return a.encode();
    }
    /** For the phone: the refuels only ("wall,odo,litres,delta,verdict;..."), latest with the live verdict. */
    public synchronized String line(){
        latest();StringBuilder b=new StringBuilder();
        for(int i=0;i<refuels.size();i++){Refuel r=refuels.get(i);if(i>0)b.append(';');b.append(r.wall).append(',').append(f(r.odo)).append(',').append(f(r.litres)).append(',').append(f(Math.round(r.delta*2)/2f)).append(',').append(r.verdict);}   // half degrees: the line is resent when it changes
        return b.toString();
    }
    /** line() read back (the phone). */
    public static java.util.List<Refuel> parseLine(String s){
        java.util.List<Refuel> l=new java.util.ArrayList<Refuel>();if(s==null||s.length()==0)return l;
        for(String x:s.split(";")){String[] q=x.split(",",-1);if(q.length<5)continue;
            try{Refuel r=new Refuel();r.wall=Long.parseLong(q[0]);r.odo=pf(q[1]);r.litres=pf(q[2]);r.delta=pf(q[3]);r.verdict=q[4];l.add(r);}catch(RuntimeException e){/* skipped */}}
        return l;
    }
    private static String f(float x){return Float.isNaN(x)?"n":String.valueOf(Math.round(x*10)/10f);}
    private static float pf(String s){return s.equals("n")?Float.NaN:Float.parseFloat(s);}

    /** The car's one tracker (VehicleDash feeds and saves it, 정비 → 상태 shows it). */
    private static final FuelCheck SHARED=new FuelCheck();
    public static FuelCheck shared(){return SHARED;}
}
