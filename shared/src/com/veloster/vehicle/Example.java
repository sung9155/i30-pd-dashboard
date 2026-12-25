package com.veloster.vehicle;

/** 화면 미리보기의 예시 값 (owner 12-24): the 화면 list's and the 테마 pane's pictures are drawn with one made-up moment of a drive,
 *  never the car's values: a picture kept on the disk (ThumbDisk) must not show a speed or a clock of another day, and the
 *  same settings must give the same picture. While on() (the UI thread, inside PitRenderer.picture) the shared stores the
 *  screens read by themselves answer with the example too: the clock, the learned curve, the peaks, the trip, the
 *  records, 정비, the laps, GPS. Other threads see their own values. No Android: host-tested. */
final class Example {
    private Example(){}
    /** The example's time on the screens' clock: past any uptime, so nothing kept by the real clock (a banner's end) is still to come. */
    static final long NOW=1L<<33;
    /** 10:08 on a June day, by the unit's own zone. */
    static long wall(){java.util.Calendar c=java.util.Calendar.getInstance();c.clear();c.set(2026,java.util.Calendar.JUNE,15,10,8,30);return c.getTimeInMillis();}
    static final int TODAY=20260615;
    static final float TRIP_KM=23.4f;
    private static volatile Thread at;
    static boolean on(){return at==Thread.currentThread();}
    static void on(boolean b){at=b?Thread.currentThread():null;}

    /** 34 s of driving up to NOW (the graphs' lines), the last moment the values shown. p: the car's own fuel, gearbox, turbo. */
    static Telemetry data(VehicleProfile p){
        Telemetry m=new Telemetry();m.as=p;
        m.keepsPeak=false;   // not the drive's peak power
        boolean diesel=p.fuel==VehicleProfile.Fuel.DIESEL,mt=p.trans==VehicleProfile.Trans.MT;float top=diesel?.62f:1;
        for(int k=0;k<=68;k++){long t=NOW-(68-k)*500L;double a=k/68.0;
            float v=(float)(40+44*a+6*Math.sin(k/7.0)),r=(float)(2500+900*Math.sin(k/9.0)+700*a)*top;
            put(m,0,Math.round(r/10)*10,t);for(int w=3;w<=7;w++)put(m,w,Math.round(v),t);
            put(m,9,(float)(34+20*Math.sin(k/6.0)),t);put(m,Telemetry.THROTTLE_POS,(float)(30+16*Math.sin(k/6.0)),t);
            put(m,11,(float)(.32*Math.sin(k/8.0)),t);put(m,12,(float)(.18*Math.cos(k/6.0)),t);put(m,13,(float)(-14*Math.sin(k/8.0)),t);
            if(p.turbo)put(m,Telemetry.BOOST,(float)(.55+.35*Math.sin(k/6.0)),t);
            put(m,Telemetry.ENGINE_LOAD,(float)(48+18*Math.sin(k/6.0)),t);put(m,Telemetry.POWER,(float)(74+30*Math.sin(k/6.0)),t);put(m,Telemetry.TORQUE,(float)(168+50*Math.sin(k/6.0)),t);
            put(m,Telemetry.FUEL_RATE,6.4f,t);put(m,Telemetry.YAW,(float)(4*Math.sin(k/8.0)),t);}
        float[][] still={{1,96},{2,90},{10,0},{14,18},{Telemetry.TPMS_FL,35},{Telemetry.TPMS_FR,35},{Telemetry.TPMS_RL,34},{Telemetry.TPMS_RR,34},
            {Telemetry.TCS,0},{Telemetry.ESC,0},{Telemetry.ABS,0},{Telemetry.BAT_SOC,82},{Telemetry.BAT_VOLTAGE,14.1f},{Telemetry.BAT_CURRENT,4},{Telemetry.BAT_TEMP,26},
            {Telemetry.INTAKE,32},{Telemetry.ODOMETER,12345},{Telemetry.DRIVE_MODE,0},{Telemetry.PARK_BRAKE,0},{Telemetry.RANGE,420},{Telemetry.AVG_FUEL,12.6f},{Telemetry.BRAKE_SWITCH,0},
            {Telemetry.FUEL_LEVEL,63},{Telemetry.CAT_TEMP,480},{Telemetry.MIL,0},{Telemetry.OIL_ECU,96},{Telemetry.HEAD_LAMP,0},{Telemetry.TAIL_LAMP,0},{Telemetry.GRADE,2},
            {Telemetry.TIRE_TEMP_FL,34},{Telemetry.TIRE_TEMP_FR,35},{Telemetry.TIRE_TEMP_RL,32},{Telemetry.TIRE_TEMP_RR,32}};
        for(float[] x:still)put(m,(int)x[0],x[1],NOW);
        if(diesel){put(m,Telemetry.DPF_SOOT,9,NOW);put(m,Telemetry.DPF_TEMP,240,NOW);put(m,Telemetry.EGT_CAT,260,NOW);put(m,Telemetry.DPF_SINCE_KM,120,NOW);put(m,Telemetry.DPF_REGEN,0,NOW);}
        else put(m,Telemetry.SPARK,18,NOW);
        if(p.topGear>0)put(m,8,4,NOW);   // an IVT has no gear
        if(mt)put(m,Telemetry.CLUTCH,0,NOW);
        else{put(m,Telemetry.GEAR_SELECTOR,3,NOW);put(m,Telemetry.CLUTCH_ODD,104,NOW);put(m,Telemetry.CLUTCH_EVEN,97,NOW);}
        return m;
    }
    private static void put(Telemetry m,int sig,float v,long t){m.tm(sig,v,true,t);}
    /** A drive's bests, as the screens that list them show after some driving. */
    static DriveStats stats(){
        DriveStats s=new DriveStats();s.maxG=.62f;s.maxLat=.58f;s.maxDecel=.61f;s.maxAcc=.41f;s.maxLeft=.55f;s.maxRight=.58f;
        s.maxBoost=1.1f;s.maxBoostRpm=2800;s.maxRpm=5200;s.maxSpeed=98;s.maxClutchOdd=112;s.maxClutchEven=106;s.cornerMinSpeed=42;s.cornerMaxLat=.58f;s.pullMaxBoost=1.1f;
        for(int i=4;i<22;i++)s.boostByRpm[i]=(float)Math.min(1.1,.15+(i-4)*.14);
        return s;
    }
    private static final Telemetry.Peak PS=new Telemetry.Peak(Telemetry.POWER),NM=new Telemetry.Peak(Telemetry.TORQUE);static{PS.take(118,3600);NM.take(232,3100);}
    /** This drive's MAX lines. */
    static Telemetry.Peak peak(int s){return s==Telemetry.POWER?PS:s==Telemetry.TORQUE?NM:null;}
    private static PowerCurve curve;
    /** A fully learned curve (RPM 바에 토크 농담, 출력·토크). */
    static PowerCurve curve(){
        if(curve==null){PowerCurve c=new PowerCurve();
            for(int i=5;i<PowerCurve.N;i++){float r=PowerCurve.rpmOf(i);if(r>6600)break;
                c.tq[i]=r<1900?150+(r-1500)*.29f:r<4400?265:265-(r-4400)*.044f;c.ps[i]=c.tq[i]*r/7023.5f;c.cnt[i]=PowerCurve.CONF_N;}
            c.version++;c.bestVersion++;c.confVersion++;curve=c;}
        return curve;
    }
}
