package com.veloster.vehicle;

/** Packet observations only. No CAN writes, preferences, simulation or Android dependency. */
public final class Telemetry {
    public static final int STEERING=13,AMBIENT=14,POWER=15,TORQUE=16,BOOST=17;
    /** Power and torque: on a Veloster N from its N-mode service, on an i30 PD the same OEM formula from EMS11 / EMS12
     *  (hscanPd 0x08, oemTorque). */
    public static boolean noSource(int s){return s>=3&&s<=6||(s==BAT_SOC||s==BAT_CURRENT||s==BAT_TEMP)&&!batSensor()||s==BAT_REF||s==ELSD||s==RETIRED_77||!DCT_LIFE_KNOWN&&s>=DCT_LIFE_ODD&&s<=DCT_LIFE_LOW;}   // wheel speeds, e-LSD: only the Veloster N paths (hscanJsn, canFrame, wheels) fill them
    public static final int TPMS_FL=18,TPMS_FR=19,TPMS_RL=20,TPMS_RR=21;
    public static final int TCS=22,ESC=23,ABS=24,BAT_SOC=25,BAT_VOLTAGE=26,STEERING_SPEED=27,ELSD=28;
    public static final int INTAKE=29,GEAR_SELECTOR=30,ODOMETER=31,ENGINE_LOAD=32,YAW=33,DRIVE_MODE=34,PARK_BRAKE=35;
    public static final int THROTTLE_POS=36,FUEL_RATE=37,RANGE=38,AVG_FUEL=39,TORQUE_CORR=40,TORQUE_FRICTION=41;
    public static final int SPARK=42,BRAKE_SWITCH=43,STEER_TORQUE=44,DOOR_DRIVER=45,WIPER=46,DOOR_PASSENGER=47,TRUNK=48,HOOD=49,TURN_LEFT=50,TURN_RIGHT=51,SHIFT_HINT=52,HEAD_LAMP=53,TAIL_LAMP=54,HIGH_BEAM=55,CLUTCH=56,FUEL_LEVEL=57,CAT_TEMP=58,ABS_LOAD=59;
    public static final int DPF_DP=60,DPF_TEMP=61,DPF_REGEN=62,DPF_TRIGGER=63;   // diesel, standard OBD PIDs 0x7A/0x7C/0x8B
    public static final int DPF_SINCE_KM=64,DPF_AVG_KM=65;   // km since the last regeneration the app saw end; ECU average between regenerations
    public static final int DPF_SOOT=68;
    public static final int TIRE_TEMP_FL=70,TIRE_TEMP_FR=71,TIRE_TEMP_RL=72,TIRE_TEMP_RR=73;   // tyre temperatures, °C: BCM 22 C00B, wheels in FL FR RR RL order (the rear two swapped on the owner's car, 2026-11-18)
    /** 7DCT clutch remaining life, %: the TCU's 22 01A9 (clutchLife), settled 2026-12-22 against a dealer scanner
     *  (docs/DCT_CLUTCH_LIFE_ko.md). false takes the slots out of every list, 정비, the trend and the phone's 리포트 again
     *  (ENGINE_UI_RULES 5-2), as from 12-10 to 12-22 while candidate E failed the scanners. */
    public static final boolean DCT_LIFE_KNOWN=true;
    /** What the slots' outlet keys began with until 12-22. A car of then sent candidate E under them, so the phone drops such a
     *  key (Frame), and a phone of then does not know the new ones: the old figure never shows as clutch life. */
    public static final String LIFE_KEY_V1="DCT 클러치 잔량 ";
    public static final int DCT_LIFE_ODD=74,DCT_LIFE_EVEN=75,DCT_LIFE_LOW=76,RETIRED_77=77;
    /** tm_hscan_service (telematics, read only): engine warning lamp and the run / idle / drive seconds since start. */
    public static final int MIL=78,ENGINE_RUNTIME=79,ENGINE_IDLE=80,ENGINE_DRIVE=81;
    /** Engine oil temperature from the engine ECU (22 E001 data 34 x0.7435 - 49.2, settled in the car 2026-11-24): the
     *  Gamma 1.6 T-GDI has no oil sensor, so this is the ECU's own figure. The oil slot (1) carries it on every PD; this one
     *  is the same value, out of the lists (Tiles.available), and a choice saved on it reads as 1 (pick). */
    public static final int OIL_ECU=82;
    /** Slot 82's outlet key from before 2026-11-24: still sent, so a phone of then keeps its 유온; the phone reads it back
     *  as LABELS[82] (Frame). Never shown. */
    public static final String OIL_ECU_KEY_V1="유온 (ECU 후보)";
    /** The outlet's key for slot i (CarOutlet.labels). */
    public static String key(int i){return i==OIL_ECU?OIL_ECU_KEY_V1:LABELS[i];}
    /** A saved choice as shown: 82 (picked before it left the lists) is the oil slot 1, the same value. */
    public static int pick(int s){return s==OIL_ECU?1:s;}
    /** 7DCT from the TCU's 22 01A4 (already asked every second for the clutch temperatures), 2026-12-11 from 11 279 of our
     *  replies (pi MicomD 11-17..12-09): data 9..10 / 11..12 = odd / even input shaft x10 rpm, 15..16 / 17..18 = clutch 1 / 2 slip
     *  x4 rpm, signed (engine rpm - shaft: about 0 on the clutch that drives, the other one the gap to its pre-selected gear),
     *  23 / 24 = the gear it is in / going to, 13..14 = the overall ratio of gear [24] x1000 (1st 16.913 .. 7th 2.591). */
    public static final int DCT_SHAFT_ODD=83,DCT_SHAFT_EVEN=84,DCT_SLIP_ODD=85,DCT_SLIP_EVEN=86;
    /** The gear each 7DCT shaft has engaged, the TCU's own (22 01A5 data 24 odd: 1 3 5 7, 25 even: 2 4 6, 8 = R; 0 none), owner
     *  12-11: of our 299 01A5 replies (pi MicomD), the 45 with a 01A4 within a second match the gears the shafts' rpm give, the
     *  few others being shafts that spin near a ratio with no gear engaged (P / N 1 and 8, 4th cruising with nothing on odd). Asked every second only while a 대기 단 is on show (ObdSchedule.wantGears). */
    public static final int DCT_GEAR_ODD=87,DCT_GEAR_EVEN=88;
    /** 경사 (Grade, owner 12-23): the road's slope along the car, whole %, up +, worked out in grade() on the engine's tick. The last
     *  slot: an older phone lists it as a value it does not know, an older car does not send it. */
    public static final int GRADE=89;
    /** 배터리 센서 (BAT11, hscan 0x00, owner 12-23): current A (charging +), temperature °C; its charge level is BAT_SOC and its
     *  voltage goes before slot 0x0a's. BAT_REF: 1 = the sensor marks its charge estimate as not settled (bytes 6 and 7 FF), so
     *  the name says 참고; no list offers it, it only tells the phone. The last slots: an older phone lists them as unknown
     *  values, an older car does not send them. false: as before 12-23 (ENGINE_UI_RULES 5-2). */
    public static final int BAT_CURRENT=90,BAT_TEMP=91,BAT_REF=92;
    public static final boolean BAT_SENSOR=true;
    /** Only the cars CarModel.battery names: another model's 0x00 may be anything. */
    static boolean batSensor(){return BAT_SENSOR&&CarModel.current().battery();}
    private static volatile boolean batRef;
    /** Slot i's name on a screen. LABELS stays the outlet's key (25: "배터리 SOC", what older phones know). */
    public static String name(int i){return i!=BAT_SOC?LABELS[i]:batRef?"충전율 참고":"배터리 충전율";}
    public static final int DID_TCU_GEARS=0x1A5;
    public static final int DID_E001=0xE001;
    public static final int DID_TCU_LIFE=0x1A7;
    /** Clutch life % from one 22 01A9 byte, the wear: 100 - raw x 100 / 108. A dealer scanner on the same car the same day read
     *  77.8 / 86.1 for 24 / 15; a new clutch is 0. Over 108 is no wear figure (FF = never written): NaN, not 0 %. */
    public static float clutchLife(int raw){return raw<0||raw>108?Float.NaN:100-raw*100f/108;}
    /** The clutch life slots from a TCU 22 01A9 reply: byte 0 = clutch 1 (odd gears), byte 1 = clutch 2 (even). A 7DCT only:
     *  another gearbox's 01A9 may be anything. */
    private void dctLife(byte[] d,long now){
        float o=clutchLife(d[0]&255),e=clutchLife(d[1]&255);boolean dct=profile().trans==VehicleProfile.Trans.DCT,ok=dct&&!Float.isNaN(o),ek=dct&&!Float.isNaN(e);
        put(DCT_LIFE_ODD,ok?o:0,ok,now);put(DCT_LIFE_EVEN,ek?e:0,ek,now);
        put(DCT_LIFE_LOW,ok&&ek?Math.min(o,e):0,ok&&ek,now);   // the lower of two: both must read
    }
    /** The candidates from the last TCU 22 01A7 reply and when it came (elapsedRealtime like the renderer's frameTime; made once
     *  per reply, not per frame). */
    public static volatile String[] dctCand;public static volatile long dctAt;
    /** Clutch life candidates from a TCU 22 01A7 reply for owners to match against a scanner, odd / even, names never reused:
     *  C = u16 at 43 / 51 /10, D = 100 + s16 at 7 / 9 /10, E = bytes 8 / 10. [3] and [4]: the raw words at 5..19 and 39..53
     *  (all the bytes that move; 0..4, 21..36 are fixed, 37..38 is 36 24) so a photo of the card tests any other formula.
     *  A value outside 0..100 shows a dash. Null when the reply is too short. */
    public static String[] dctCandidates(byte[] d){
        if(d==null||d.length<55)return null;
        return new String[]{pct(u16(d,43)/10f)+" / "+pct(u16(d,51)/10f),pct(100+(short)u16(d,7)/10f)+" / "+pct(100+(short)u16(d,9)/10f),
            pct(d[8]&255)+" / "+pct(d[10]&255),words(d,5,8),words(d,39,8)};
    }
    public static final int DID_TCU_F=0x1A9;
    /** Candidate F from the last TCU 22 01A9 reply ({value, raw hex}) and when it came (elapsedRealtime, as dctAt). */
    public static volatile String[] dctF;public static volatile long dctFAt;
    /** Candidate F (owner 12-21, issue #3): TCU 22 01A9, two data bytes. A DAG3+ asks it (12-14 record: "26 62 01 A9" 5 B),
     *  and on our car it equals 01A7 data 37..38 (11-12 scan: 36 24 in both; 36 24 in every 01A7 since, a stored value).
     *  Settled as the clutch life on 12-22 (clutchLife); this text only goes on the C / D / E card (PitRenderer.DCT_CDE).
     *  Null when too short. */
    public static String[] dctF(byte[] d){
        if(d==null||d.length<2)return null;int o=d[0]&255,e=d[1]&255;
        return new String[]{pct(clutchLife(o))+" / "+pct(clutchLife(e)),String.format(java.util.Locale.US,"%02X%02X",o,e)};
    }
    private static String pct(float v){return !(v>=0&&v<=100)?"—":format("%.1f",v);}
    private static String words(byte[] d,int from,int n){StringBuilder h=new StringBuilder();
        for(int i=0;i<n;i++){if(i>0)h.append(' ');h.append(String.format(java.util.Locale.US,"%04X",u16(d,from+2*i)));}return h.toString();}
    public static final int EGT_CAT=69;   // diesel exhaust temperature before the oxidation catalyst (ED03 [37]); DPF_TEMP is before the DPF   // diesel soot load, g: 22 ED1D (Kia Ceed CD 2018, the PD's sibling, in OBDb)
    public static final int CLUTCH_ODD=66,CLUTCH_EVEN=67;   // 7DCT clutch temperatures: #1 odd gears (1 3 5 7), #2 even gears (2 4 6 R); TCU 22 01A4
    /** DCT clutch heat for every screen: 0 normal, 1 warm (amber), 2 hot (red, the cell fills).
     *  ponytail: 150 / 180 °C are a guess (our car: 96 °C reversing after 11 min in town; owners report 145 in flat
     *  traffic, 180 on hills) - move them once the OEM "transmission temperature high" warning is caught with a reading. */
    public static final float CLUTCH_WARM=150,CLUTCH_HOT=180;
    public static int clutchLevel(float t){return Float.isNaN(t)?0:t>=CLUTCH_HOT?2:t>=CLUTCH_WARM?1:0;}
    /** Sink key for the TCU's mode 22 DID 01A4 reply (above every mode 01 PID). */
    public static final int DID_CLUTCH=0x1A4;
    /** Sink key for the diesel engine's mode 22 DID ED03 reply (Hyundai DPF block; the standard DPF PIDs get no answer on a PD diesel). */
    public static final int DID_DPF=0xED03;
    /** Sink key for the diesel's KWP 21 03 reply (local identifier 03, the older form of the same DPF block). */
    public static final int LID_DPF=0x2103;
    /** Sink key for 22 ED1D: the soot load (OBDb Kia-Ceed, verified there for 2018 only). */
    public static final int DID_SOOT=0xED1D;
    /** Sink key for the BCM's mode 22 DID C00B reply: four wheels of [pressure, temperature + 50, 01, 00] after a four-byte header. */
    public static final int DID_TIRE=0xC00B;
    public static final int DID_DPF2=0xE0F1;   // the DPF block a DAG3 asks (it never asks ED03)
    public static final String[] LABELS = {"엔진 회전수", "유온", "냉각수 온도", "앞 왼쪽 휠", "앞 오른쪽 휠", "뒤 왼쪽 휠", "뒤 오른쪽 휠", "차량 속도", "EMS 기어", "가속 페달", "브레이크 압력", "횡가속", "종가속", "조향각", "외기 온도", "출력 (계산)", "토크 (계산)", "부스트 (계산)", "앞 왼쪽 공기압", "앞 오른쪽 공기압", "뒤 왼쪽 공기압", "뒤 오른쪽 공기압", "TCS", "ESC", "ABS", "배터리 SOC", "배터리 전압", "조향 속도", "e-LSD 수치", "흡기 온도", "변속 레버", "주행거리", "엔진 부하", "요레이트", "주행 모드", "주차 브레이크", "스로틀 개도", "순간 연료소모", "주행가능거리", "평균 연비", "보정 토크", "마찰 토크", "점화 시기", "브레이크 스위치", "조향 토크", "운전석 문", "와이퍼", "조수석 문", "트렁크", "후드", "좌 방향지시등", "우 방향지시등", "변속 권장", "전조등", "미등", "상향등", "클러치 (수동)", "연료 잔량", "촉매 온도", "절대 부하", "DPF 차압", "DPF 온도", "DPF 재생", "DPF 재생 트리거", "DPF 재생 후 거리", "DPF 평균 재생 간격", "DCT 홀수단 클러치 온도", "DCT 짝수단 클러치 온도", "DPF 포집량", "산화촉매 앞 배기 온도", "앞 왼쪽 타이어 온도", "앞 오른쪽 타이어 온도", "뒤 왼쪽 타이어 온도", "뒤 오른쪽 타이어 온도", "클러치 잔량 홀수단", "클러치 잔량 짝수단", "클러치 잔량 최저", "(빈 자리)", "엔진 경고등", "엔진 가동 시간", "공회전 시간", "주행 시간", "유온 (ECU)", "DCT 홀수축 회전수", "DCT 짝수축 회전수", "DCT 클러치1 슬립", "DCT 클러치2 슬립", "DCT 홀수축 물린 단", "DCT 짝수축 물린 단", "경사", "배터리 전류", "배터리 온도", "충전율 참고 표시"};
    public static final String[] UNITS = {"rpm", "°C", "°C", "km/h", "km/h", "km/h", "km/h", "km/h", "", "%", "bar", "G", "G", "°", "°C", "PS", "N·m", "bar", "psi", "psi", "psi", "psi", "", "", "", "%", "V", "°/s", "", "°C", "", "km", "%", "°/s", "", "", "%", "L/h", "km", "km/L", "%", "%", "°", "", "Nm", "", "", "", "", "", "", "", "", "", "", "", "", "%", "°C", "%", "kPa", "°C", "", "%", "km", "km", "°C", "°C", "g", "°C", "°C", "°C", "°C", "°C", "%", "%", "%", "%", "", "", "", "", "°C", "rpm", "rpm", "rpm", "rpm", "", "", "%", "A", "°C", ""};
    public static final long STALE_MS = 60000; // UI freshness threshold, not an OEM timeout.
    /** hscan's fast driving values (81 ms blocks) go "—" FAST_STALE_MS after the last one, not STALE_MS: a stalled hscan with the
     *  engine on kept the last speed / rpm as live for a minute (ENGINE_UI_RULES 2-3, owner 12-12). Slow ones (coolant, ambient,
     *  doors, lamps, every OBD value) keep STALE_MS. */
    public static final long FAST_STALE_MS = 2500;
    /** The clutch life is a stored figure asked every 300 s (ObdSchedule): three missed answers, then "—". */
    public static final long LIFE_STALE_MS = 900000;
    static final boolean[] FAST=new boolean[LABELS.length];
    static{for(int i:new int[]{0,7,8,9,10,11,12,13,POWER,TORQUE,BOOST,STEERING_SPEED,GEAR_SELECTOR,ENGINE_LOAD,YAW,THROTTLE_POS,FUEL_RATE,SPARK,BRAKE_SWITCH,STEER_TORQUE,GRADE,BAT_CURRENT})FAST[i]=true;}
    /** How long slot i keeps its last value before it reads stale. */
    /** 느린 값 나이 (owner 12-19 C2): a slow value (STALE_MS, not one of hscan's fast ones) shown OLD_MS after it came is one
     *  step dimmer on the value tiles: an OBD value asked every 60 s, or coolant with hscan stopped, does not read as live. The
     *  same clock as Sample.valid (Sample.age, staleMs): dim at OLD_MS, '—' at STALE_MS. The asking does not change. */
    public static final long OLD_MS = STALE_MS/2;
    public static boolean old(Sample s,int i){return s!=null&&s.valid&&!s.stale&&i>=0&&i<FAST.length&&staleMs(i)==STALE_MS&&(s.dim||s.t>=OLD_MS);}
    public static long staleMs(int i){return i==DCT_GEAR_ODD||i==DCT_GEAR_EVEN?GearRpm.GEARS_FRESH_MS:i>=DCT_LIFE_ODD&&i<=DCT_LIFE_LOW?LIFE_STALE_MS:FAST[i]?FAST_STALE_MS:STALE_MS;}
    public static final long HISTORY_MS=300000,HISTORY_STEP_MS=250;
    private final History[] history=new History[LABELS.length];
    /** Display orientation follows the driver's reported left/right convention. Raw SAS stays unchanged. */
    /** GPS speed calibration (SpeedCal) applied to the shown vehicle speed; 1 when off or not learned yet. */
    public static volatile float speedScale=1;
    /** Foot on the brake: the brake switch (EMS12 BRAKE_ACT) when it is known, else pressure over 3 bar. Pressure alone
     *  is a poor test: another PD reads 1-2 bar with the foot off, and a held brake (auto hold) keeps pressure up. */
    public static final float BRAKING_BAR=3;
    public static boolean braking(float sw,float bar){return !Float.isNaN(sw)?sw>0:bar>BRAKING_BAR;}
    /** Engine torque (TORQUE) as shown, 설정 → 진단 → 토크 단위: 0 N·m (the default, as before), 1 kgf·m, 2 lb·ft. TORQUE stays
     *  N·m inside (history, logs); displayValue converts and UNITS[TORQUE] follows, both set here only when the setting changes. */
    public static final String[] TORQUE_UNITS={"N·m","kgf·m","lb·ft"};
    public static final float NM_PER_KGFM=9.80665f,NM_PER_LBFT=1.35582f;
    private static final float[] TORQUE_PER_NM={1,1/NM_PER_KGFM,1/NM_PER_LBFT};
    public static volatile int torqueUnit;private static volatile float torqueScale=1;
    public static void setTorqueUnit(int u){if(u<0||u>=TORQUE_UNITS.length)u=0;torqueUnit=u;torqueScale=TORQUE_PER_NM[u];UNITS[TORQUE]=TORQUE_UNITS[u];}
    /** Torque digits: kgf·m keeps a decimal (24.9), N·m and lb·ft whole numbers. */
    public static String torqueFormat(){return torqueUnit==1?"%.1f":"%.0f";}
    /** This drive's highest power or torque (stored raw: PS, N·m) and the rpm it came at, for the MAX line on every power /
     *  torque card. A one-frame spike does not count: a value counts only once it held (every sample at or above it) for
     *  HOLD_MS, so the peak is the highest 0.3 s plateau. A hole (invalid sample, or GAP_MS without one) starts the hold over;
     *  IDLE_MS without a valid sample (the engine was off) or a clock going back starts a new drive. Fed by put(); reset() is the
     *  driver's (the overview edit's MAX chip, or the tile list's 최대값 지우기). text() is built only when the peak or the torque unit changes. */
    public static final class Peak {
        static final long HOLD_MS=300,GAP_MS=500,IDLE_MS=600000;
        private final int sig;private final long[] t=new long[32];private final float[] v=new float[32],r=new float[32];private int n;
        private long lastAt=Long.MIN_VALUE;
        public float value=Float.NaN,rpm=Float.NaN;
        /** The level held right now: the lowest sample of the last HOLD_MS and its rpm (NaN while no full window). The 출력·토크
         *  curve learns from this, so its best bins and the run peaks are the same 0.3 s plateaus as MAX (owner 12-18 all_dup 9A). */
        public float heldV=Float.NaN,heldR=Float.NaN;
        private int version;private final String[] memo=new String[4];private final int[] memoKey={-1,-1,-1,-1};
        Peak(int s){sig=s;}
        /** A plateau filter only (PowerCurve: its learning and each run); text() is not used on it. */
        Peak(){this(POWER);}
        public synchronized void reset(){n=0;value=Float.NaN;rpm=Float.NaN;version++;}
        /** The peak and its rpm; take: the car's, on the phone (Peaks.take). */
        synchronized float[] get(){return new float[]{value,rpm};}
        synchronized void take(float v,float atRpm){n=0;value=v;rpm=atRpm;version++;}
        /** The app started again on the same drive (Peaks.restore): the kept peak, last read at `at`, unless a higher one came since. */
        synchronized void restore(float v,float atRpm,long at){
            if(Float.isNaN(v))return;if(lastAt==Long.MIN_VALUE)lastAt=at;
            if(Float.isNaN(value)||v>value){value=v;rpm=atRpm;version++;}}
        synchronized void feed(float x,float rpmNow,long now){
            if(lastAt!=Long.MIN_VALUE&&(now<lastAt||now-lastAt>IDLE_MS)){n=0;value=Float.NaN;rpm=Float.NaN;version++;lastAt=Long.MIN_VALUE;}
            heldV=heldR=Float.NaN;
            if(Float.isNaN(x)){n=0;return;}
            if(n>0&&(now-t[n-1]>GAP_MS||now<t[n-1]))n=0;
            lastAt=now;
            int drop=0;while(n-drop>=2&&t[drop+1]<=now-HOLD_MS)drop++;   // keep the newest sample at or before the window start: it covers it
            if(n==t.length)drop=Math.max(drop,1);
            if(drop>0){System.arraycopy(t,drop,t,0,n-drop);System.arraycopy(v,drop,v,0,n-drop);System.arraycopy(r,drop,r,0,n-drop);n-=drop;}
            t[n]=now;v[n]=x;r[n]=rpmNow;n++;
            if(now-t[0]<HOLD_MS)return;
            int m=0;for(int i=1;i<n;i++)if(v[i]<v[m])m=i;
            heldV=v[m];heldR=r[m];
            if(Float.isNaN(value)||v[m]>value){value=v[m];rpm=r[m];version++;}
        }
        /** "MAX 207 PS @5820" (unit / rpm left out when asked), null before any peak. Same string object until it changes. */
        public synchronized String text(boolean unit,boolean atRpm){
            int f=(unit?1:0)|(atRpm?2:0),k=(version*4+torqueUnit)*64+RpmText.step;
            if(memoKey[f]!=k){memoKey[f]=k;
                memo[f]=Float.isNaN(value)?null:"MAX "+Tiles.text(sig,displayValue(sig,value))+(unit?" "+UNITS[sig]:"")+(atRpm&&!Float.isNaN(rpm)?" @"+Math.round(RpmText.step(rpm)):"");}
            return memo[f];
        }
    }
    public static final Peak POWER_PEAK=new Peak(POWER),TORQUE_PEAK=new Peak(TORQUE);
    /** The peak of a power or torque signal, null for any other. */
    public static Peak peak(int s){if(Example.on())return Example.peak(s);return s==POWER?POWER_PEAK:s==TORQUE?TORQUE_PEAK:null;}
    /** 주행거리 as every screen shows it: the whole km gone by, as the car's own meter (never rounded up). */
    public static float odoKm(float km){return (float)Math.floor(km);}
    public static float displayValue(int signal,float raw){return signal==STEERING?(raw==0?0:-raw):signal==7?raw*(Example.on()?1:speedScale):signal==TORQUE?raw*torqueScale:signal==ODOMETER?odoKm(raw):signal==GRADE&&gradeUnit==1?Math.round(Math.toDegrees(Math.atan(raw/100))*2)/2f:raw;}
    /** What the outlet sends: as shown, but 경사 always in % (a phone turns it into the unit the car's settings line says) and
     *  주행거리 with its tenths (a drive's distance; the phone cuts them when it shows it). */
    static float outValue(int signal,float raw){return signal==GRADE||signal==ODOMETER?raw:displayValue(signal,raw);}
    /** 경사 as shown, 설정 → 언어 · 단위 → 경사 단위: 0 % (the default), 1 ° (by 0.5). GRADE stays % inside. */
    public static final String[] GRADE_UNITS={"%","°"};
    public static volatile int gradeUnit;
    public static void setGradeUnit(int u){gradeUnit=u==1?1:0;UNITS[GRADE]=GRADE_UNITS[gradeUnit];}
    /** "+4", "-3", "0" (%), "+2.5" (°): a sign on every slope, none on the flat. shown: displayValue's. */
    static String gradeText(float shown){return shown==0?"0":format(gradeUnit==1?"%+.1f":"%+.0f",shown);}
    /** String.format(Locale.US,f,x), but a value that rounds to zero loses its minus: idle boost -0.004 reads 0.00
     * (+0.00 under a '+' flag), not -0.00. */
    /** One formatted number (through the top-level Fmt, not java.util.Formatter), kept: most numbers on screen are formatted again every frame with the value unchanged, and
     *  String.format allocates a Formatter and several strings each time (garbage the head unit's old collector pauses for). */
    private static final class Fmt{final String f,s;final int bits;Fmt(String f,int bits,String s){this.f=f;this.bits=bits;this.s=s;}}
    private static final Fmt[] FMT=new Fmt[1024];   // direct-mapped; an entry is immutable, so a race only costs a miss
    public static String format(String f,float x){
        int bits=Float.floatToIntBits(x),at=(f.hashCode()*31+bits*0x9E3779B1>>>12)&1023;Fmt e=FMT[at];
        if(e!=null&&e.bits==bits&&(e.f==f||e.f.equals(f)))return e.s;
        String s=format0(f,x);FMT[at]=new Fmt(f,bits,s);return s;
    }
    private static String format0(String f,float x){
        String s=com.veloster.vehicle.Fmt.f(f,x);
        if(s.length()<2||s.charAt(0)!='-'||s.charAt(1)!='0')return s;
        // A character scan, not a regex: this runs for most numbers on screen every frame (String.matches compiles a Pattern per call).
        int i=2;if(i<s.length()&&s.charAt(i)=='.')for(i++;i<s.length()&&s.charAt(i)=='0';i++);
        if(i<s.length()&&s.charAt(i)>='0'&&s.charAt(i)<='9')return s;
        return (f.contains("%+")?"+":"")+s.substring(1);
    }
    /** Factor that pulls a G point (lat, lon) back onto a circle of radius edge g, so a spike past the plot's rim
     * stays on it instead of landing on the panel beside it. */
    public static float pinG(float lat,float lon,float edge){float g=(float)Math.hypot(lat,lon);return g>edge?edge/g:1;}
    public static final class Series {
        public final long[] times;
        public final float[] values;
        public final boolean[] valid,breakBefore;
        Series(int n){times=new long[n];values=new float[n];valid=new boolean[n];breakBefore=new boolean[n];}
        public int size(){return times.length;}
        /** This series read at the given times: the nearest sample within tolMs, else invalid (times ascending). */
        public Series at(long[] at,long tolMs){
            Series r=new Series(at.length);int j=0;
            for(int i=0;i<at.length;i++){
                while(j+1<times.length&&Math.abs(times[j+1]-at[i])<=Math.abs(times[j]-at[i]))j++;
                r.times[i]=at[i];
                if(j<times.length&&Math.abs(times[j]-at[i])<=tolMs){r.values[i]=values[j];r.valid[i]=valid[j];r.breakBefore[i]=breakBefore[j];}
            }
            return r;
        }
    }
    private static final class History {
        private static final int CAPACITY=(int)(HISTORY_MS/HISTORY_STEP_MS)+1;
        final long[] times=new long[CAPACITY];
        final float[] values=new float[CAPACITY];
        final boolean[] valid=new boolean[CAPACITY],breakBefore=new boolean[CAPACITY];
        int start,count;
        void add(float value,boolean ok,long now){
            ok=ok&&!Float.isNaN(value)&&!Float.isInfinite(value);
            int last=(start+count-1+CAPACITY)%CAPACITY;
            if(count>0&&now<times[last])return;
            if(count>0&&now/HISTORY_STEP_MS==times[last]/HISTORY_STEP_MS){
                breakBefore[last]|=!ok||!valid[last];times[last]=now;values[last]=value;valid[last]=ok;return;
            }
            boolean gap=count>0&&!valid[last];
            int at=(start+count)%CAPACITY;
            if(count==CAPACITY){start=(start+1)%CAPACITY;}else count++;
            times[at]=now;values[at]=value;valid[at]=ok;breakBefore[at]=gap||!ok;
            while(count>0&&times[start]<now-HISTORY_MS){start=(start+1)%CAPACITY;count--;}
        }
        Series snapshot(long now,long window){
            int n=0;long left=now-window;
            for(int i=0;i<count;i++){int at=(start+i)%CAPACITY;if(times[at]>=left&&times[at]<=now)n++;}
            Series result=new Series(n);into(result,now,window);return result;
        }
        /** The window's samples into result, as many as it holds; how many. */
        int into(Series result,long now,long window){
            int n=0;long left=now-window;
            for(int i=0;i<count&&n<result.size();i++){int at=(start+i)%CAPACITY;if(times[at]<left||times[at]>now)continue;
                result.times[n]=times[at];result.values[n]=values[at];result.valid[n]=valid[at];result.breakBefore[n]=breakBefore[at];n++;
            }
            return n;
        }
    }
    public synchronized Series history(int signal,long now,long window){
        if(signal<0||signal>=LABELS.length||window<=0||window>HISTORY_MS)throw new IllegalArgumentException("history range");
        return history[signal]==null?new Series(0):history[signal].snapshot(now,window);
    }
    /** The same into a Series the caller keeps (no garbage in a frame): how many samples. */
    public synchronized int history(int signal,long now,long window,Series into){return history[signal]==null?0:history[signal].into(into,now,window);}
    private int speedUnit=-1, rearView, rawSpeed;
    /** Set once hscan CLU11 speed arrives (i30 PD); OEM speed events then no longer touch signal 7. */
    private boolean hscanSpeed;
    /** Latest EMS14 barometric pressure (hPa) from slot 0x0a; NaN until received. Boost is relative to it. */
    private float baroHpa=Float.NaN;
    /** EMS12 TQ_STND (mux 3), N·m, and when it came; 0 = none yet. */
    private float pdStdNm;private long pdStdAt=Long.MIN_VALUE/2;
    /** TQ_STND rides every fourth EMS12 frame: in-car 1.04 s apart at p99, 1.06 s at most (four diesel drives, 11-05/06). */
    private static final long PD_STD_MS=3000;
    /** For the diesel boost-scale check: the last EMS19 byte1 (-1 before one) and OBD MAP (01 0B, kPa, -1 before one). */
    private int boostByte=-1,mapKpa=-1;
    private final long[] counts=new long[LABELS.length];
    private final float[] values = new float[LABELS.length];
    private final long[] times = new long[LABELS.length];
    private final boolean[] valid = new boolean[LABELS.length], changed = new boolean[LABELS.length], seen = new boolean[LABELS.length];
    private long epoch,ptVersion,gfVersion,ptTime,gfTime,stdTime,lastComputedPt=-1,lastComputedGf=-1;
    private boolean ptValid,gfValid,stdSeen;
    private float inputRpm,inputTqi,inputAcor,inputStd,inputBoost,inputAmbient,friction;
    private float observedPreviousRpm=-1;
    private boolean observedTorqueValid;
    private final ThreadLocal<Calculation> calculation=new ThreadLocal<Calculation>();
    private static final class Calculation {
        long epoch,pt,gf,time;
        float power,torque,boost;
        boolean valid;
    }
    /** One value of a snapshot. While nothing of it moves the next snapshots hand out the same object (sample), so it keeps when
     *  the value came, not how old it was: ask age() with its snapshot's own time. */
    public static final class Sample {
        public final float value;
        public final boolean valid, changed, seen, stale;
        /** OLD_MS or older in its snapshot (Telemetry.old). */
        final boolean dim;
        /** 0 or more: an age told outright; below 0: ~ the time the value came. */
        private final long t;
        public Sample(float v, boolean ok, boolean diff, boolean received, boolean old,long age) {this(v,ok,diff,received,old,false,age);}
        private Sample(float v, boolean ok, boolean diff, boolean received, boolean old,boolean dim,long t) {
            this.t=t;this.dim=dim;value=v; valid=ok; changed=diff; seen=received; stale=old;
        }
        /** How old the value was (ms) in the snapshot taken at `at` (CarEngine.CarState.at); Long.MAX_VALUE: never received. */
        public long age(long at){return t>=0?t:Math.max(0,at-~t);}
    }
    private float boostGood=Float.NaN,boostLast=Float.NaN;private long boostGoodAt;
    /**
     * Boost (bar) minus samples this turbo cannot make: outside -1..+2.5 bar, or a lone rise of more than 0.8 bar over
     * the last good sample under 1 s ago (~0.17 s per sample; a full-throttle spool is about 0.35 bar per sample, gentle
     * drive logs 0.28 at most). Falls are never filtered: the recirculation valve dumps boost that fast on a lift. Two
     * samples in a row within 0.15 bar take a new level. A dropped sample never reaches the display, graphs or MAX;
     * the previous value stays. In-car: 3.62 bar MAX after a throttle lift that an aftermarket gauge did not show.
     * ponytail: 0.8 is from physics, not a sport-drive log; retune from one if real spools get held back.
     */
    private void boost(float v,boolean ok,long now){
        hintBoost(v,ok,now);
        if(!CarModel.current().turbo())return;   // a non-turbo car: no boost value ('—'), the tiles show engine load (CarModel)
        boolean confirmed=Math.abs(v-boostLast)<=0.15f;
        boostLast=ok?v:Float.NaN;
        if(ok&&(v<-1f||v>2.5f||(now-boostGoodAt<1000&&v-boostGood>0.8f&&!confirmed)))return;
        if(ok){boostGood=v;boostGoodAt=now;}
        put(BOOST,v,ok,now);
    }
    /** Whether this one's power and torque count for the drive's peak (Telemetry.Peak, one for the app). Off on the phone while
     *  the car's own peaks come (RemotePeaks) and for a made-up drive (☷'s previews: they went into the MAX). */
    volatile boolean keepsPeak=true;
    /** 배터리 센서 (hscan 0x00 = CAN 0x549 BAT11, opendbc hyundai_2015_ccan). A value goes on screen only from a frame that makes
     *  sense whole: 8-16 V and 1-100 %, and no fault bit (byte 6 / 7 bit 7; both bytes FF is no fault but "not settled").
     *  Its current jitters by a few A and its voltage by 0.05 V at 10 Hz or more: smoothed, then held until it leaves the
     *  shown step (hold), so the last digit rests. */
    private void battery(byte[] b,long now){
        int soc=b[2]&255,a=(b[0]&255)|((b[1]&255)<<8),t=((b[4]&255)>>6)|((b[5]&127)<<2);
        float v=((b[3]&255)|((b[4]&63)<<8))*0.001f+6,amp=a*0.01f-327;
        boolean ref=b[6]==-1&&b[7]==-1,ok=(ref||(b[6]&0x80)==0&&(b[7]&0x80)==0)&&v>=8&&v<=16&&soc>=1&&soc<=100;
        put(BAT_SOC,ok?soc:0,ok,now);
        if(ok){batRef=ref;put(BAT_REF,ref?1:0,true,now);}
        put(BAT_TEMP,ok?t*0.5f-40:0,ok&&t>0&&t<256,now);   // 256 and up: 88 °C and more, no battery
        boolean aok=ok&&a>0&&a<0xffff&&Math.abs(amp)<=300;
        if(!ok){put(BAT_CURRENT,0,false,now);return;}
        if(now-batAt>BAT_GAP_MS||now<batAt){batFrom=now;batV=v;batA=Float.NaN;}
        float dt=Math.max(0,now-batAt);batAt=now;
        batV+=(v-batV)*(1-(float)Math.exp(-dt/1000));
        if(aok){batA=Float.isNaN(batA)?amp:batA+(amp-batA)*(1-(float)Math.exp(-dt/3000));batAShown=hold(batAShown,batA,0.5f);}
        put(BAT_CURRENT,aok?batAShown:0,aok,now);
        if(!batUse&&(!seen[BAT_VOLTAGE]||now-batFrom>=BAT_BACK_MS))batUse=true;
        if(batUse){batVShown=hold(batVShown,batV,0.1f);put(BAT_VOLTAGE,batVShown,true,now);}
    }
    /** The sensor's voltage reads 0.3-0.4 V over slot 0x0a's (EMS14, the engine ECU's own), so the shown figure must not hop between
     *  them: 0x0a takes over once the sensor has been silent (or at fault) for BAT_LOST_MS, the sensor again after BAT_BACK_MS
     *  of good frames with no gap over BAT_GAP_MS. The first voltage after the start is whichever comes. */
    static final long BAT_LOST_MS=10000,BAT_BACK_MS=5000,BAT_GAP_MS=2000;
    private boolean batUse;private long batAt=Long.MIN_VALUE/2,batFrom;private float batV,batA=Float.NaN,batVShown=Float.NaN,batAShown=Float.NaN;
    /** x on the step's grid; shown stays while x is within 0.7 of a step of it. */
    static float hold(float shown,float x,float step){return Math.abs(x-shown)<=0.7f*step?shown:Math.round(x/step)/(1/step);}
    private void put(int i, float v, boolean ok, long now) {
        changed[i] = ok && valid[i] && seen[i] && now-times[i] <= STALE_MS && values[i] != v;
        counts[i]++; values[i]=v; valid[i]=ok; seen[i]=true; times[i]=now;
        if(history[i]==null)history[i]=new History();
        history[i].add(v,ok,now);
        if(keepsPeak&&(i==POWER||i==TORQUE))peak(i).feed(ok?v:Float.NaN,valid[0]?values[0]:Float.NaN,now);
        if(ok){ if(i==SPARK)sparkSeen=true; else if(i==GEAR_SELECTOR&&v>0)selectorSeen=true; else if(i==0&&v>rpmMax)rpmMax=v; }
    }
    // Auto-detected powertrain variant: ignition timing -> petrol; a live shift lever -> DCT (its checksum byte cycles
    // every frame even parked in P, or it leaves P); a 6MT has no lever, so its LVR12 slot stays frozen at 0 = P, and
    // only a manual gets a gear from the EMS. A diesel (no spark, rpm capped low) or a manual (no lever, yet driving)
    // is inferred only once there is evidence, defaulting to the verified PETROL 7DCT otherwise. Display-only; the
    // decode is identical for every variant.
    private boolean sparkSeen, selectorSeen, leverAlive, emsGearSeen; private float rpmMax;
    /** EMS16 frames with the timing byte at 0 while the engine has run: a diesel's empty slot (a petrol always has timing). */
    private int zeroSpark;
    /** ambientHscan: the hscan outside temperature has been seen, so OBD 01 46 is ignored. */
    private boolean ambientHscan;
    private boolean diesel(){return !sparkSeen&&zeroSpark>=5;}
    private int leverCheck=-1, leverFrozen;
    // 6MT gear from rpm / speed. Ratios: Hyundai AU i30 PD spec sheet, 1.6 T-GDi 6MT (final drive 4.467, single);
    // Korean sources (catalog, Danawa) publish none. K = rpm per (km/h x overall ratio), measured on our 7DCT logs
    // with the same 225/40R18 tyres and CLU11 speed: 8.06-8.17 in 2nd/4th/5th. Adjacent gears are >=23 % apart, so a
    // +-9 % window cannot pick the wrong one; outside every window (clutch in, slipping, neutral) the gear is unknown.
    // ponytail: fixed table for the 1.6 T-GDi 6MT; another tyre size or gearbox would need its own K/ratios.
    private static final float[] MT_RATIO={3.308f,1.962f,1.294f,0.976f,0.778f,0.633f};
    private static final float MT_K=8.1f*4.467f;
    private static final long MT_HOLD_MS=300;
    // In gear the rpm/speed ratio is fixed; in neutral a rev-match blip moves the rpm while the speed stays put. So a new
    // gear also needs the ratio steady (max/min within 8 %) for the whole hold, or a slow blip's sweep through another
    // gear's window would show that gear. 8 %: on our 7DCT logs, 300 ms in-gear windows away from shifts exceed it 2-3 %
    // of the time above 20 km/h (4 % failed 10 %: speed lag under load); a blip moves the rpm tens of % in 300 ms.
    private static final float MT_STEADY=1.08f;
    private static final int MT_N=-1;   // mtShown/mtCand value for neutral; published as a valid gear 0
    private static final int MT_R=-2;   // reverse; published as a valid gear 14 (the TCU's R code)
    private boolean mtReverse;
    private float idleTarget=Float.NaN,idleKmh;   // EMS_H12 idle target rpm; speed when the engine settled at it
    private int mtCand,mtShown; private long mtCandAt; private float mtRatioMin,mtRatioMax;
    // EMS12 CLU_ACK (byte3 bit7) = drivetrain open: on our 7DCT 1 in P/N, 0 in D/R and driving (34 logs). Its receivers
    // are EPB/ESC (drive-away, hill-start); on the 6MT it follows the clutch pedal (owner-verified 2026-11-01, v1.5.4). It
    // counts only once it has toggled (a manual needs the clutch in to crank); a frozen bit keeps the plain match.
    private int clutchLast=-1; private boolean clutchToggled,mtStale;
    /** 6MT downshift targets: the rpm one, two and three gears below `gear` would turn at this speed, rounded to 50 rpm
     *  so a mark does not flicker; NaN where that gear does not exist, below 10 km/h, or with the gear unknown (N, R). */
    public static float[] mtDownshift(float kmh,float gear){
        float[] r={Float.NaN,Float.NaN,Float.NaN};
        if(!(kmh>=10)||!(gear>=2&&gear<=MT_RATIO.length))return r;
        int g=(int)gear;
        for(int k=1;k<=3&&g-k>=1;k++)r[k-1]=mtRpmIn(kmh,g-k);
        return r;
    }
    /** 6MT: rpm per km/h of `gear` (1..6), NaN for no such gear (GearRpm). */
    public static float mtPerKmh(int gear){return gear<1||gear>MT_RATIO.length?Float.NaN:MT_K*MT_RATIO[gear-1];}
    /** 6MT: the rpm `gear` (1..6) turns at this speed, to 50 rpm; NaN for no such gear. */
    public static float mtRpmIn(float kmh,int gear){return gear<1||gear>MT_RATIO.length||Float.isNaN(kmh)?Float.NaN:Math.round(kmh*MT_K*MT_RATIO[gear-1]/50f)*50f;}
    public static int mtGear(float rpm,float kmh){
        if(kmh<8||rpm<600||!CarModel.current().pdGears(VehicleProfile.Trans.MT))return 0;   // another 6MT's ratios are not these
        float r=rpm/kmh/MT_K;
        for(int i=0;i<MT_RATIO.length;i++)if(Math.abs(Math.log(r/MT_RATIO[i]))<0.09)return i+1;
        return 0;
    }
    /** The 변속기 setting from before 12-25 (now 엔진 · 변속기, CarSense), kept while several of the car's rows have it; null none. */
    public static volatile VehicleProfile.Trans transPick;
    /** Example's values: the car's own profile, not one told from them. */
    VehicleProfile as;
    public VehicleProfile profile() {
        if(as!=null)return as;
        CarModel car=CarModel.current();
        VehicleProfile.Fuel fuel = sparkSeen ? VehicleProfile.Fuel.PETROL
            : (diesel() || (rpmMax>2000 && rpmMax<5200) ? VehicleProfile.Fuel.DIESEL : VehicleProfile.Fuel.PETROL);
        // ponytail: 30 frozen lever frames is ~5 s at the 10/29 slot rate; never seen from a 6MT yet
        VehicleProfile.Trans trans = leverAlive || selectorSeen ? VehicleProfile.Trans.DCT
            : (emsGearSeen || leverFrozen>=30 || rpmMax>2000 ? VehicleProfile.Trans.MT : VehicleProfile.Trans.DCT);
        if(car==CarModel.PD){   // detected as above, as ever; a picked 구성 or the old setting beats that
            CarSpec s=CarSense.picked()?CarSpec.current():null;
            return s!=null?VehicleProfile.of(s.fuel,s.trans):VehicleProfile.of(fuel,transPick!=null?transPick:trans);
        }
        return VehicleProfile.car(CarSense.fuel(fuel),CarSense.trans(car.trans!=null?car.trans:trans));
    }
    /** What the engine and gearbox ECUs have told about the car since the start, for CarSense: read from frames that come anyway. */
    static final class Hints{
        VehicleProfile.Fuel fuel;              // null not known yet
        boolean lever,noLever,boost,noBoost;   // a live shift lever; surely none; a turbo's pressure; full load without any
        int dct,vol,top;                       // 1 a DCT, -1 another gearbox, 0 not known; 0.1 L, 0 none; the highest gear held
        VehicleProfile.Trans box;              // what CONF_TCU says, null nothing
        int chr=-1,tcu=-1,type=-1,std;         // raw, for the report: ENG_CHR, CONF_TCU, GEAR_TYPE, TQ_STND
        String raw(){return "vol "+vol+" chr "+chr+" tcu "+tcu+"/"+type+" std "+std;}
    }
    private int hVol,hVolN,hChr=-1,hTcu=-1,hTcuN,hType=-1,hGear,hTop;private long hGearAt,hBoostAt,hLoadAt;private boolean hBoost,hNoBoost;
    /** The same number in this many frames running counts. */
    private static final int HINT_N=20;
    synchronized Hints hints(){
        Hints h=new Hints();h.fuel=sparkSeen?VehicleProfile.Fuel.PETROL:diesel()?VehicleProfile.Fuel.DIESEL:null;
        h.lever=leverAlive||selectorSeen;h.noLever=!h.lever&&(emsGearSeen||leverFrozen>=30||rpmMax>2000);
        h.dct=hTcuN<HINT_N?0:hTcu==11?1:hTcu==10||hTcu==15?-1:0;   // the stock parser's four kinds; only 11 (our two DCT cars) was ever seen
        // CanCsm.getGearType's names. 0 is its AT, but also what a car that fills nothing in sends: only with a live lever, so not a manual.
        h.box=hTcuN<HINT_N?null:hTcu==10?VehicleProfile.Trans.IVT:hTcu==11?VehicleProfile.Trans.DCT:hTcu==15?VehicleProfile.Trans.MT:hTcu==0&&h.lever?VehicleProfile.Trans.AT:null;
        h.vol=hVolN<HINT_N?0:hVol;h.top=hTop;h.boost=hBoost;h.noBoost=hNoBoost;h.chr=hChr;h.tcu=hTcu;h.type=hType;h.std=(int)pdStdNm;return h;
    }
    private void hintsClear(){hVol=hVolN=hTcuN=hGear=hTop=0;hChr=hTcu=hType=-1;hGearAt=hBoostAt=hLoadAt=0;hBoost=hNoBoost=false;}
    private void hintEms12(byte[] b){
        int v=b[7]&255;if(v==hVol)hVolN++;else{hVol=v;hVolN=0;}
        hChr=(b[4]>>2)&15;
        if((b[0]&255)>>6==1){int t=b[0]&63;if(t==hTcu)hTcuN++;else{hTcu=t;hTcuN=0;}}
    }
    private void hintGear(int g,long now){
        if(g!=hGear){hGear=g;hGearAt=now;}else if((g==7||g==8)&&g>hTop&&now-hGearAt>=1000)hTop=g;
    }
    /** Pressure over the air's for 1 s: a turbo. Full load at 2000-5000 rpm for 1.5 s with none: no turbo. A frame stuck at 0 (-1 bar)
     *  or invalid says nothing. */
    private void hintBoost(float v,boolean ok,long now){
        if(!ok||v>2.5f||v<-.95f){hBoostAt=hLoadAt=0;return;}
        if(v<.2f)hBoostAt=0;else if(hBoostAt==0)hBoostAt=now;else if(now-hBoostAt>=1000)hBoost=true;
        boolean full=valid[ENGINE_LOAD]&&values[ENGINE_LOAD]>=70&&valid[0]&&values[0]>=2000&&values[0]<=5000&&v<.1f;
        if(!full)hLoadAt=0;else if(hLoadAt==0)hLoadAt=now;else if(now-hLoadAt>=1500)hNoBoost=true;
    }
    public synchronized void clear() {
        grade.reset();gradeAt=0;speedUnit=-1; rearView=0; rawSpeed=0; hscanSpeed=false;
        epoch++;ptValid=false;gfValid=false;stdSeen=false;pdStdNm=0;lastComputedPt=-1;lastComputedGf=-1;
        calculation.remove();
        observedPreviousRpm=-1;observedTorqueValid=false;
        sparkSeen=false;selectorSeen=false;leverAlive=false;emsGearSeen=false;rpmMax=0;zeroSpark=0;ambientHscan=false;regenHscan=false;
        hintsClear();leverCheck=-1;leverFrozen=0;mtCand=0;mtShown=0;mtCandAt=0;mtRatioMin=mtRatioMax=0;mtReverse=false;idleTarget=Float.NaN;idleKmh=0;clutchLast=-1;clutchToggled=false;mtStale=false;milSeen=false;
        for(int i=0;i<LABELS.length;i++) { counts[i]=0; valid[i]=false; changed[i]=false; seen[i]=false; history[i]=null; }
    }
    // Many signals have no source on this car. They share one sample instead of a new object each, every frame (from upstream 760eed8f).
    private static final Sample NEVER=new Sample(0,false,false,false,false,Long.MAX_VALUE);
    /** The last one handed out for each signal: given again while the value, its time and its flags are the same (every snapshot
     *  made ~100 of them, most equal to the last). */
    private final Sample[] made=new Sample[LABELS.length];
    public synchronized Sample sample(int i, long now) {
        if(!seen[i])return NEVER;
        boolean stale=now-times[i]>=staleMs(i);   // 01A5's gears 2.5 s (an old one is the shafts' estimate's to replace; the phone gets null), hscan's fast values 2.5 s, the rest 60 s
        // brake pressure rests at 1-2 bar with the pedal up; with the switch known released every screen reads 0, not "slightly pressed"
        float v=i==10&&valid[BRAKE_SWITCH]&&values[BRAKE_SWITCH]==0&&now-times[BRAKE_SWITCH]<FAST_STALE_MS?0:values[i];
        boolean ok=valid[i]&&!stale,diff=changed[i]&&!stale,dim=ok&&staleMs(i)==STALE_MS&&now-times[i]>=OLD_MS;
        long t=~times[i];Sample k=made[i];
        if(k!=null&&k.t==t&&k.valid==ok&&k.changed==diff&&k.stale==stale&&k.dim==dim&&Float.floatToRawIntBits(k.value)==Float.floatToRawIntBits(v))return k;
        return made[i]=new Sample(v,ok,diff,true,stale,dim,t);
    }
    public synchronized Sample[] snapshot(long now) {
        Sample[] result=new Sample[LABELS.length];
        for(int i=0;i<result.length;i++)result[i]=sample(i,now);
        return result;
    }
    /** Gear number text; a valid 0 / 14 is only ever published for 6MT neutral / reverse (DCT and JSN publish them as invalid). */
    public static String gearLabel(int raw) { return raw>=1&&raw<=8?String.valueOf(raw):raw==0?"N":raw==14?"R":"—"; }
    /** GEAR_SELECTOR value: 0=P 1=R 2=N 3=D 4=M (manual gate, i30 PD hscan 0x1d). */
    public static String selectorLabel(int code) { return code==0?"P":code==1?"R":code==2?"N":code==3?"D":code==4?"M":"—"; }
    /** Selector code to trust, or -1. A 6MT has no lever: its LVR12 slot reads 0 (P) whatever gear is in, so the
     * selector is ignored there, and P next to a forward gear number is ignored too (on the DCT 0x1f reads 0 in P). */
    public static int selector(float sel,float gear,VehicleProfile prof) {
        int code=Float.isNaN(sel)?-1:(int)sel;
        return prof.trans==VehicleProfile.Trans.MT || code==0&&!Float.isNaN(gear)&&gear>=1&&gear<=8 ? -1 : code;
    }
    /** Gear box text: P / R / N letters, the gear number in D, M + gear in the manual gate, the bare number on a 6MT. */
    public static String gearText(float gear,float sel,VehicleProfile prof) {
        boolean known=!Float.isNaN(gear)&&gear>=1&&gear<=prof.topGear;String g=known?gearLabel((int)gear):"";
        int code=selector(sel,gear,prof);
        return code==0?"P":code==1?"R":code==2?"N":code==3?(known?g:"D"):code==4?"M"+g:known?g:gear==0?"N":gear==14?"R":"—";   // valid 0 / 14 = 6MT neutral / reverse
    }
    /** SHIFT_HINT text as the cluster shows it: "▲4" / "▼2", "" when there is no recommendation. */
    public static String shiftHint(float hint) { return Float.isNaN(hint)||hint==0?"":(hint>0?"▲":"▼")+(int)Math.abs(hint); }
    /** DRIVE_MODE value = CLU13 CF_Clu_DrivingModeSwi code: 0=NORMAL 1=SPORT 3=ECO. */
    public static String driveModeLabel(int code) { return code==0?"NORMAL":code==1?"SPORT":code==3?"ECO":"—"; }
    /**
     * OBD-II mode 01 PID live data from the active poller (ObdLive, read-only): a and b are the first two data bytes
     * after the PID. Standard SAE formulas; the engine ECU answered these in the 2026-11-02 probe. Ambient fills the
     * AMBIENT slot the OEM event never sets on PD.
     */
    private boolean milSeen,milLast;
    /** hscan 후보 (speed_data 12-20): an OBD value and the hscan byte that may carry the same signal, side by side on the
     *  status line (ObdLive.summary "| pair"), so a drive's log settles it before any switch: EMS14 b0 bit1 (opendbc L_MIL)
     *  against 01 01 A bit7, unknown slot 0x0f b5 (fell 150 -> 140 over the 10/29 10-min drive) against 01 2F A.
     *  -1 = not seen. ponytail: statics, one Telemetry per app. */
    public static volatile int pairMilObd=-1,pairMilHscan=-1,pairFuelObd=-1,pairFuelHscan=-1;
    public synchronized void obd(int pid,int a,int b,long now){
        if(pid==0x01)pairMilObd=(a>>7)&1;else if(pid==0x2f)pairFuelObd=a;
        switch(pid){
            // monitor status, A bit 7 = MIL (SAE J1979). Shown only after two replies in a row agree, so one odd reply
            // neither lights nor clears it; no reply for STALE_MS and it goes unknown (dark), never "on".
            case 0x01: {boolean on=(a&0x80)!=0;if(milSeen&&on==milLast)put(MIL,on?1:0,true,now);milSeen=true;milLast=on;} break;
            // OBD로 읽기 (ObdOnly): asked on a unit without Blue Link alone, SAE J1979's own formulas
            case 0x0c: put(0,(a<<8|b)/4f,true,now); break;                // engine speed, (256A+B)/4 rpm
            case 0x0d: put(7,a,true,now);if(ObdOnly.on)ObdOnly.heard=true; break;   // vehicle speed, A km/h
            case 0x05: put(2,a-40,true,now); break;                       // coolant, A-40 °C
            case 0x0f: put(INTAKE,a-40,true,now); break;                  // intake air, A-40 °C
            case 0x04: put(ENGINE_LOAD,a*100f/255,true,now); break;       // calculated load, A*100/255 %
            case 0x11: put(THROTTLE_POS,a*100f/255,true,now); break;      // throttle position, A*100/255 %
            case 0x42: put(BAT_VOLTAGE,(a<<8|b)/1000f,true,now); break;   // control module voltage, (256A+B)/1000 V
            case 0x46: if(!ambientHscan)put(AMBIENT,a-40,true,now); break;                  // ambient air temperature, A-40 °C
            case 0x2f: put(FUEL_LEVEL,a*100f/255,true,now); break;        // fuel tank level, A*100/255 %
            case 0x3c: put(CAT_TEMP,((a<<8|b)/10f)-40,true,now); break;   // catalyst temperature, (256A+B)/10-40 °C
            case 0x43: put(ABS_LOAD,(a<<8|b)*100f/255,true,now); break;   // absolute load, (256A+B)*100/255 %
            case 0x0b: mapKpa=a;                                            // intake manifold absolute pressure, A kPa (logged, not shown)
                if(diesel()&&boostByte>0&&boostByte<255){fitN++;fitX+=boostByte;fitY+=a;fitXX+=(double)boostByte*boostByte;fitXY+=(double)boostByte*a;
                    fitLo=Math.min(fitLo,boostByte);fitHi=Math.max(fitHi,boostByte);}
                break;
        }
    }
    /**
     * A whole OBD-II mode 01 reply (d = the bytes after the PID). The diesel DPF PIDs (SAE J1979-DA) open with a
     * support byte and only the fields it marks are published: 0x7A bank 1 delta pressure (signed 0.01 kPa), 0x7C bank 1
     * inlet temperature (outlet when only that is there, 0.1 °C - 40), 0x8B regeneration status and the normalised
     * regeneration trigger (%). No PD diesel has answered yet: ObdLive logs the raw replies for a diesel owner's record.
     */
    public synchronized void obd(int pid,byte[] d,long now){
        int n=d.length;
        switch(pid){
            case 0x7a: if(n>=3&&(d[0]&1)!=0)put(DPF_DP,(short)u16(d,1)*0.01f,true,now); break;
            case 0x7c:
                if(n>=3&&(d[0]&1)!=0)put(DPF_TEMP,u16(d,1)/10f-40,true,now);
                else if(n>=5&&(d[0]&2)!=0)put(DPF_TEMP,u16(d,3)/10f-40,true,now);
                break;
            case 0x8b:
                if(n>=2&&(d[0]&1)!=0&&!regenHscan)regen(d[1]&1,now);
                if(n>=3&&(d[0]&0x10)!=0)put(DPF_TRIGGER,(d[2]&255)*100f/255,true,now);
                if(n>=7&&(d[0]&0x40)!=0)put(DPF_AVG_KM,u16(d,5),true,now);   // average distance between regenerations, km
                break;
            // 7DCT clutch temperatures (OBDb Hyundai-i30, CC BY-SA 4.0): u16 at data bytes 29 and 31 after 62 01 A4, x2 - 40 °C.
            // Our car: 28/30 cold, 32/34 at 5 min, 58/96 at 11 min. #2 ran hot while the same reply's gear byte read R,
            // and R rides on the even clutch, so #1 = odd gears, #2 = even gears (i30pd_port/OBD_PROBE.md).
            // raw u16 is already °C: our x2-40 read 116 / 126 where a DAG3 on the same car showed 80 / 87 (raw 78 / 83)
            // BCM 62 C0 0B (a PD, parked after a drive: FFFF0000 AE460100 AD460100 AD420100 AD420100, pressures broadcast 33 psi):
            // four wheels of four bytes after a four-byte header, the second byte of each is the tyre temperature, raw - 50 °C
            // (0x46 -> 20, 0x42 -> 16). Wheel order FL FR RL RR is assumed; a sensor that has not reported reads FF/00 and stays unpublished.
            // TCU 62 01 A7 (55 data bytes): the old clutch life candidates C / D / E (dctCandidates), not it.
            // 01A6 (a learned table) and 01A5 (97.1 / 97.0 on our car) were not it either: docs/DCT_CLUTCH_LIFE_ko.md.
            case DID_TCU_LIFE: if(n>=55){dctCand=dctCandidates(d);dctAt=now;} break;
            case DID_TCU_F: {String[] f=dctF(d);if(f!=null){dctF=f;dctFAt=now;if(DCT_LIFE_KNOWN)dctLife(d,now);}} break;   // the clutch life; a short reply changes nothing
            case DID_TIRE: if(n>=20)for(int w=0;w<4;w++){int raw=d[5+4*w]&255;put(TIRE_TEMP_FL+(w<2?w:5-w),raw-50f,raw>0&&raw<255,now);} break;   // bytes FL FR RR RL
            // EMS 62 E0 01 (51 B), whole-reply byte [37] = data byte 34: the oil temperature the Veloster N / i30 N gauges read
            // (x0.7435 - 49.2 °C; CN7 x0.75 - 48). Ours climbed 0x78 -> 0xBC over 15 min from cold (40 -> 91 °C, i30pd_port/OBD_PROBE.md),
            // and it was settled against the coolant in the car (below).
            case DID_E001: if(n>=35){int raw=d[34]&255;boolean ok=raw>0&&raw<255;float oil=raw*0.7435f-49.2f;put(OIL_ECU,oil,ok,now);
                // Settled in the car (2026-11-24, ecu_temp.csv from 14 C coolant, our 1.6 T-GDI): 6 C under the coolant at a cold
                // start, over it after 10 min, up to 6 C above it on the road. The oil slot takes it on every PD engine (the 1.4
                // and the diesel too, at the owner's word: not checked on them yet, a byte 00 / FF is withheld as before).
                if(ok)put(1,oil,true,now);} break;
            // FF FE (65534) is the TCU's "no value": a PD's floating window showed 65534 C on both clutches, parked (2026-11-25).
            // A clutch never nears 500 C (the warning is far below), so anything above is withheld and the cell reads "—".
            case DID_TCU_GEARS: if(n>=26){int o=d[24]&255,e=d[25]&255;put(DCT_GEAR_ODD,o,o==0||o%2==1&&o<=7,now);put(DCT_GEAR_EVEN,e,e==0||e%2==0&&e<=8,now);} break;
            case DID_CLUTCH: if(n>=33){int o=u16(d,29),e=u16(d,31);put(CLUTCH_ODD,o,o<=500,now);put(CLUTCH_EVEN,e,e<=500,now);
                int so=u16(d,9),se=u16(d,11);put(DCT_SHAFT_ODD,so/10f,so<0xff00,now);put(DCT_SHAFT_EVEN,se/10f,se<0xff00,now);   // 0xffxx: none
                put(DCT_SLIP_ODD,(short)u16(d,15)/4f,true,now);put(DCT_SLIP_EVEN,(short)u16(d,17)/4f,true,now);} break;
            // Hyundai diesel DPF block 62 ED 03 (OBDb Hyundai-i30, CC BY-SA 4.0, not yet seen on our side): data byte 36
            // differential pressure x4.31373 (hPa, so x0.431373 kPa), 38 exhaust temperature upstream of the DPF x4.7098 + 99 °C,
            // 45..48 distance since the last regeneration in metres. The ECU keeps that distance, so it beats our odometer count.
            // 62 ED 1D (OBDb Kia-Ceed 2018): u16 at data bytes 4..5, x256/65535, read as grams (Hyundai's GDS shows soot in g;
            // a newer Tucson NX4 tool reads the same bytes little-endian, so the raw reply in the log settles the order on a PD)
            case DID_SOOT: if(n>=6){sootObd=true;put(DPF_SOOT,u16(d,4)*256f/65535,true,now);} break;
            // KWP 21 03 (OBDb Hyundai-i30, Kia-Ceed with no year limit, Tucson, Sportage; CC BY-SA 4.0): data byte 46 exhaust
            // gas temperature x4.709803922 + 99 °C, 53..56 distance since the last regeneration in metres. A diesel PD showed
            // "—" on 22 ED03; this is the other form the same engines answer.
            case LID_DPF: if(n>=47){egtDirect=(d[46]&255)*4.709803922f+99;egtDirectAt=now;put(DPF_TEMP,egtDirect,true,now);}
                if(n>=57)ecuSince(d,53,now); break;
            case DID_DPF: if(n>=56){put(DPF_DP,(d[36]&255)*0.431373f,true,now);egtCat=(d[37]&255)*4.7098f+99;put(EGT_CAT,egtCat,true,now);egtDirect=(d[38]&255)*4.7098f+99;egtDirectAt=now;put(DPF_TEMP,egtDirect,true,now);
                ecuSince(d,45,now);} break;
            // 62 E0 F1, the block a DAG3 polls: data bytes 34..37 distance since the last regeneration in metres. A diesel PD
            // with a DAG3 read 293.25 km here minutes after the DAG3 showed 287.32 km, ED03 282.2 km earlier that day.
            // 16..17 is NOT a temperature: it follows the engine speed, about 8 x rpm (2026-11-09 video beside a DAG3 whose
            // temperatures stayed at 131 / 127 C: 7,314 at 899 rpm, 18,850 at 2,327, 28,554 at 3,649). The early 0x1C89 that matched a
            // DAG3 183 C was an idle value, a coincidence. Kept only in the status line; no exhaust temperature is read while ED03 is silent.
            case DID_DPF2: if(n>=38)ecuSince(d,34,now);
                if(n>=18)egtE0f1=u16(d,16);break;
            default: obd(pid,n>0?d[0]&255:0,n>1?d[1]&255:0,now);
        }
    }
    private static int u16(byte[] d,int i){return (d[i]&255)<<8|(d[i+1]&255);}
    /** One line for the diagnostic record: OBD MAP beside the hscan boost byte, baro and the boost shown (diesel scale check). */
    /** Least squares of OBD MAP (kPa) on the hscan boost byte over the drive, every MAP reply paired with the byte then:
     *  settles the diesel boost scale (now 1.678 kPa a count +25.6, from 461 pairs at b1 52-133). Empty before two pairs or off a diesel. */
    private int fitN,fitLo=255,fitHi=0;private double fitX,fitY,fitXX,fitXY;
    public synchronized String boostFit(){
        double d=fitN*fitXX-fitX*fitX;if(fitN<2||d<=0)return "";
        double m=(fitN*fitXY-fitX*fitY)/d,c=(fitY-m*fitX)/fitN;
        return String.format(java.util.Locale.US," | boostfit n %d b1 %d-%d: MAP kPa = %.3f x b1 %+.1f (app 1.678 x b1 +25.6)",fitN,fitLo,fitHi,m,c);
    }
    public synchronized String boostCheck(long now){
        Sample s=sample(BOOST,now),r=sample(0,now),p=sample(9,now);
        return String.format(java.util.Locale.US,"MAP %d kPa | baro %.0f hPa, 0x0e b1 %d, shown %s bar, rpm %.0f, pedal %.0f %%, %s",
            mapKpa,baroHpa,boostByte,s.valid?String.format(java.util.Locale.US,"%+.2f",s.value):"-",r.valid?r.value:-1f,p.valid?displayValue(9,p.value):-1f,diesel()?"diesel":sparkSeen?"petrol":"unknown");
    }
    private boolean regenHscan;   // the EMS19 slot gave the regeneration: OBD 01 8B is ignored, so two sources that differ never alternate
    private int lastRegen=-1,regenState=-1;
    private float regenEndOdo=Float.NaN,regenFellOdo=Float.NaN;   // where the last one ended; where the bit last went off
    private float egtDirect=Float.NaN,egtCat=Float.NaN,egtE0f1=Float.NaN;   // egtE0f1: the raw u16 at E0F1 16..17 (about 8 x rpm), logged only
    private long egtDirectAt=Long.MIN_VALUE/2;
    /** Both diesel exhaust temperatures for the status line, until the E0F1 sensor's place is settled against a DAG3 photo. */
    public synchronized String egt(){
        if(Float.isNaN(egtDirect)&&Float.isNaN(egtE0f1))return "";
        return String.format(java.util.Locale.US," | egt ed03 dpf %.0f cat %.0f, e0f1 raw16 %.0f",egtDirect,egtCat,egtE0f1);
    }
    private boolean sootObd;   // 22 ED1D answered: its soot (g) replaces the hscan byte
    private long ecuSinceAt=Long.MIN_VALUE/2;   // the ECU's own distance last came: regen()'s count stays out for STALE_MS
    /** The ECU's distance since the last regeneration: u32 metres at data byte i. */
    private void ecuSince(byte[] d,int i,long now){ecuSinceAt=now;put(DPF_SINCE_KM,(((long)u16(d,i)<<16)|u16(d,i+2))/1000f,true,now);}
    /** Regeneration on (1) or off (0), from OBD 01 8B or the diesel's EMS19 slot; counts the km since the last one ended. */
    private void regen(int r,long now){
        Sample odo=sample(ODOMETER,now);
        put(DPF_REGEN,r,true,now);
        if(lastRegen==1&&r==0)regenFellOdo=odo.valid?odo.value:Float.NaN;   // over, or only a pause: dpfRegenJudged() tells
        lastRegen=r;
        if(now-ecuSinceAt>=STALE_MS&&odo.valid&&!Float.isNaN(regenEndOdo)&&odo.value>=regenEndOdo)put(DPF_SINCE_KM,odo.value-regenEndOdo,true,now);
    }
    /** DpfChime.state(), from every engine tick: a regeneration judged over counts from where the bit went off. (The bit alone
     *  took a 12 s pause at idle for the end, 2026-11-05.) */
    public synchronized void dpfRegenJudged(int state){
        if(regenState==1&&state==0&&!Float.isNaN(regenFellOdo))regenEndOdo=regenFellOdo;
        regenState=state;
    }
    private final Grade grade=new Grade();private long gradeAt;
    /** 경사, once per new accelerometer block (engine tick, before its snapshot). A bad or missing input adds nothing: the last
     *  figure stands for FAST_STALE_MS, then "—"; after such a gap it starts over. */
    public synchronized void grade(){
        long t=times[12];if(!seen[12]||t==gradeAt||!valid[12]||!valid[7]||t-times[7]>500)return;
        gradeAt=t;float g=seen[8]?values[8]:0;boolean r=g==14&&valid[8]||valid[GEAR_SELECTOR]&&values[GEAR_SELECTOR]==1;
        float p=grade.feed(t,values[7],values[12],(int)g,valid[9]?values[9]:0,r);
        if(!Float.isNaN(p))put(GRADE,p,true,t);
    }
    /** Odometer (km) where the last regeneration the app saw ended, NaN before the first; VehicleDash keeps it in prefs. */
    public synchronized float dpfRegenEnd(){return regenEndOdo;}
    public synchronized void dpfRegenEnd(float odo){regenEndOdo=odo;}
    /** pit_vehicle_ui, a float. */
    public static final String REGEN_KEY="dpf_regen_end_odo";
    private float regenSaved=Float.NaN;private boolean regenRead;   // what REGEN_KEY holds, once read
    /** Each engine state, main thread, the dashboard up or not (VehicleDash.engineMain): read once, then saved when it moved. One
     *  that ended before the read stays (the view read it at every opening until 2026-12-26: a regeneration seen with only the
     *  floating window up was put back to the one before). */
    public void dpfRegenKeep(MaintItems.Store s){
        if(!regenRead){regenRead=true;
            try{regenSaved=Float.parseFloat(s.get(REGEN_KEY));}catch(RuntimeException e){regenSaved=Float.NaN;}
            synchronized(this){if(Float.isNaN(regenEndOdo))regenEndOdo=regenSaved;}}
        float e=dpfRegenEnd();if(Float.compare(e,regenSaved)!=0){regenSaved=e;s.put(REGEN_KEY,String.valueOf(e));}}
    /** Text for enumerated signals; null means a plain number. */
    public static String label(int signal,float value) {
        if(signal==8)return gearLabel((int)value);
        if(signal==GEAR_SELECTOR)return selectorLabel((int)value);
        if(signal==SHIFT_HINT)return value==0?"—":shiftHint(value);
        if(signal==DRIVE_MODE)return driveModeLabel((int)value);
        if(signal==PARK_BRAKE||signal==BRAKE_SWITCH)return value>0?"ON":"OFF";
        if(signal==DOOR_DRIVER||signal==DOOR_PASSENGER||signal==TRUNK||signal==HOOD)return value>0?"OPEN":"CLOSED";
        if(signal==TURN_LEFT||signal==TURN_RIGHT||signal==HEAD_LAMP||signal==TAIL_LAMP||signal==HIGH_BEAM)return value>0?"ON":"OFF";
        if(signal==CLUTCH)return value>0?"IN":"OUT";
        if(signal==DPF_REGEN)return value>0?"REGEN":"OFF";
        if(signal==TCS||signal==ESC)return value>0?"OFF":"ON";
        if(signal==ABS)return value>0?"WARN":"OK";
        if(signal==WIPER)return value==0?"OFF":value==1?"LOW":value==2?"HIGH":"—";
        if(signal==MIL)return value!=0?"WARN":"OK";
        if(signal>=ENGINE_RUNTIME&&signal<=ENGINE_DRIVE)return timeLabel(value);
        return null;
    }
    /** Seconds as H:MM:SS over an hour, else M:SS. */
    public static String timeLabel(float sec){
        if(Float.isNaN(sec)||sec<0)return "—";
        int t=(int)sec,h=t/3600,m=(t%3600)/60,s=t%60;
        return h>0?com.veloster.vehicle.Fmt.f("%d:%02d:%02d",h,m,s):com.veloster.vehicle.Fmt.f("%d:%02d",m,s);
    }
    /** tm_hscan_service poller feed (read only): one decoded value into its signal slot. */
    public synchronized void tm(int sig,float v,boolean ok,long now){if(sig==BAT_REF&&ok)batRef=v>0;put(sig,v,ok,now);}
    public synchronized void speed(int raw,long now) {
        rawSpeed=raw;
        if(hscanSpeed)return; // PD: CLU11 speed is already valid; OEM events arrive with unit=-1 and would blank it.
        put(7,speedUnit==1?raw*1.609344f:raw,speedUnit>=0 && raw>=0 && raw<511,now);
    }
    public synchronized void units(byte[] b,long now) {
        speedUnit=b!=null && b.length>=3?(b[0]&1):-1;
        int unit=b!=null && b.length>=3?(b[0]>>1)&3:0;
        int raw=b!=null && b.length>=3?b[unit==2?2:1]&255:255;
        // JSN OEM ranges and offsets; the dashboard consistently shows Celsius.
        boolean ok=(unit==1&&raw<=100)||(unit==2&&raw<=180);
        put(AMBIENT,unit==2?(raw-40-32)*5f/9:raw-40,ok,now);
        if(seen[7]&&!hscanSpeed) {
            // Unit events must not refresh the timestamp or reception count of old speed.
            values[7]=speedUnit==1?rawSpeed*1.609344f:rawSpeed;
            valid[7]=speedUnit>=0 && rawSpeed>=0 && rawSpeed<511;
            changed[7]=false;
        }
    }
    public synchronized String diagnostics(long now) {
        StringBuilder s=new StringBuilder("unit=").append(speedUnit);
        for(int i=0;i<LABELS.length;i++)s.append(" ").append(i).append(":").append(counts[i])
            .append("/").append(seen[i]?now-times[i]:-1).append("ms/").append(sample(i,now).valid?"valid":"unknown");
        return s.toString();
    }
    public synchronized boolean rearCamera(){return rearView==1||rearView==3;}
    /** The stock rear view's last event as it came (0: none). */
    public synchronized int rearView(){return rearView;}
    /** 후방 보기: the lever as 'P' 'R' 'N' 'D' (S too), 0 not known. A manual has no lever (its LVR12 slot stands at P): its gear as
     *  shown, with the clutch up; '?' with the clutch pressed or no gear made out. R only while a signal says so: the shown gear
     *  keeps its R as long as the clutch stays down after it. P counts only from a lever seen alive. */
    public synchronized char lever(long now){
        if(mtReverse||rearView==1||rearView==3)return 'R';
        if(profile().trans==VehicleProfile.Trans.MT){Sample g=sample(8,now);return !g.valid||g.value==14||clutchLast==1?'?':g.value==0?'N':'D';}
        Sample s=sample(GEAR_SELECTOR,now);
        return !s.valid||!leverAlive?0:s.value==0?'P':s.value==1?'R':s.value==2?'N':'D';
    }
    public synchronized void rearView(int view) {
        rearView=view;
        if(view==1 || view==3) { valid[8]=false;changed[8]=false; }
        // A clear event alone cannot resurrect a previously received gear.
    }
    public synchronized void additional(byte[] b,long now) {
        // On a PD, hscan gives gear, pedal, brake and steering. The NAdd reply only comes when an N-mode app asks
        // (the stock one does every 2 s) and is 41 bytes, which the code below takes as "no data": it blanked the gear
        // each time, so the gear flipped between 1 and D.
        if(now-pdCoolantAt<3000)return;
        pressures(b,now);
        if(b==null || (b.length!=19 && b.length!=40)) {
            for(int i=8;i<=10;i++)put(i,0,false,now);
            put(STEERING,0,false,now);
            return;
        }
        int gear=b[4];
        int throttle=((b[6]&255)<<8)|(b[7]&255);
        int brake=b.length==19?b[0]:((b[0]&255)<<8)|(b[1]&255);
        put(8,gear,gear>=1 && gear<=6 && b[5]!=1 && rearView!=1 && rearView!=3,now); // Verified manual forward gears only.
        put(9,Math.min(100,throttle*0.3906f),throttle!=65535,now);
        put(10,b.length==19?brake:brake*0.1f,brake>=0 && brake!=65535,now);
        if(b.length==40){
            int angle=((b[20]&255)<<8)|(b[21]&255);
            put(STEERING,(short)angle*0.1f,true,now);
        }
    }
    /** Only new IL frames from the verified JSN HSCAN bridge. No cached getter polling. */
    public synchronized void hscanJsn(int cid,int funcLow,byte[] b,long now){
        if(cid!=0xc7||(funcLow&0x80)!=0||b==null)return;
        if(funcLow==0x07&&b.length==8){
            int soc=b[2]&255,voltage=((b[4]&63)<<8)|(b[3]&255);
            boolean sensorOk=(b[6]&0x80)==0&&(b[7]&0x80)==0;
            put(BAT_SOC,soc,sensorOk&&soc<=100,now);
            put(BAT_VOLTAGE,voltage*0.001f+6,sensorOk&&voltage<=12000,now);
        }else if(funcLow==0x53&&b.length==5){
            int raw=b[2]&255;put(STEERING_SPEED,raw*4,raw<255,now);
        }else if(funcLow==0x23&&b.length==8){
            // JSN/Manual DBC call CAN 0x547 EMS15; AiM names its byte2 ECU_IAT.
            // 255 is conservatively withheld until validity is checked on this car.
            int raw=b[2]&255;put(INTAKE,raw*0.75f-48,raw<255,now);
        }else if(funcLow==0x6e&&b.length==8){
            // WHL_SPD11: LE14 per wheel; upper bits carry counters/checksum, not speed.
            for(int i=0;i<4;i++){
                int raw=(b[2*i]&255)|((b[2*i+1]&63)<<8);
                put(3+i,raw*0.03125f,raw<16352,now);
            }
        }else if(funcLow==0x5a&&b.length==8){
            boolean allFF=true;for(byte v:b)if(v!=(byte)255)allFF=false;
            put(TCS,(b[1]>>1)&1,!allFF,now);put(ESC,(b[1]>>6)&1,!allFF,now);put(ABS,(b[1]>>2)&1,!allFF,now);
        }
    }
    /** i30 PD (pd_kr) hscan_mux: each slot carries a raw CAN frame. Slot numbers and byte layouts were
     * verified in-car on 2026-10-29 with action-tagged captures (i30pd_port/HSCAN_DECODE.md).
     * Every byte layout/scale is the commaai/opendbc hyundai_2015_ccan definition (the database openpilot
     * uses), so e.g. brake pressure here is the exact value openpilot reads. Oil temperature (no sensor),
     * transmission temperature and wheel speeds have no matching slot and stay unknown rather than showing a guess. */
    /** 앞유리 성에 (FRONT) on, from DATC13 (hscanPd 0x06), and when it last came (the hscan clock); TunnelAlert reads it. */
    public volatile boolean frontDefrost;public volatile long frontDefrostAt=Long.MIN_VALUE/2;
    private final CruiseLane cruiseLane=new CruiseLane();
    /** Its line when a value ran out (the engine's tick), then CruiseLane.cruise / lane: NONE on every car but the PD. */
    synchronized void cruiseTick(long now){if(CarModel.current().cruiseLane())cruiseLane.tick(now);}
    /** The two values said from outside until then: the phone's, from the car's line (CarOutlet.lane), and a bench unit's (TEST cruise). */
    private int toldCruise=CruiseLane.NONE,toldLane=CruiseLane.NONE;private long toldUntil=Long.MIN_VALUE;
    synchronized void cruiseTold(int cruise,int lane,long until){toldCruise=cruise;toldLane=lane;toldUntil=until;goneUntil=Long.MIN_VALUE;}
    /** 풀림 표시 as if let go at `at` (TEST cruise gone), with the lane not found: the screens only, the 해제음 hears nothing. */
    synchronized void laneGone(long at,long until){cruiseTold(CruiseLane.ON,CruiseLane.LOST,until);goneAt=at;goneUntil=until;}
    private long goneAt,goneUntil=Long.MIN_VALUE;
    /** LaneOff.left and lineAt; false and NEVER on every car but the PD. */
    synchronized boolean laneLeft(long now){return now<goneUntil||CarModel.current().cruiseLane()&&cruiseLane.off.left;}
    synchronized long laneLine(long now){return now<goneUntil?goneAt:CarModel.current().cruiseLane()?cruiseLane.off.lineAt:LaneOff.NEVER;}
    synchronized String laneEnded(){return cruiseLane.off.ended;}
    /** The same from the car's bits (CruiseLane.marks). */
    public void cruiseTold(int marks,long until){cruiseTold((marks&CruiseLane.CRUISING)!=0?CruiseLane.ON:CruiseLane.NONE,
        (marks&CruiseLane.STEERING)!=0?CruiseLane.ASSIST:(marks&CruiseLane.BOTH_SIDES)!=0?CruiseLane.BOTH:CruiseLane.NONE,until);}
    /** 네온 드라이브 · 내 차 3D (PdSignals): cruise working, both sides seen (also while steering), steering. */
    public synchronized boolean cruiseOn(long now){return cruise(now)==CruiseLane.ON;}
    public synchronized boolean laneBoth(long now){int l=lane(now);return l==CruiseLane.BOTH||l==CruiseLane.ASSIST;}
    public synchronized boolean laneAssist(long now){return lane(now)==CruiseLane.ASSIST;}
    synchronized int cruise(long now){if(now<toldUntil)return toldCruise;return CarModel.current().cruiseLane()?cruiseLane.cruise(now):CruiseLane.NONE;}
    synchronized int lane(long now){if(now<toldUntil)return toldLane;return CarModel.current().cruiseLane()?cruiseLane.lane(now):CruiseLane.NONE;}
    /** Releases by the car so far (LaneOff.count): CarState carries it to the main thread. */
    synchronized int laneOffs(){return cruiseLane.off.count;}
    synchronized void cruiseSay(String what,long now){if(CarModel.current().cruiseLane())cruiseLane.say(what,now);}
    synchronized void markSay(String what,long now){if(CarModel.current().cruiseLane())cruiseLane.say("mark",what,now);}
    synchronized java.util.List<String> cruiseLines(long now,long wall){return cruiseLane.take(now,wall);}
    public synchronized void hscanPd(int cid,int funcLow,byte[] b,long now){
        if(cid!=0xc7||b==null)return;
        if(CarModel.current().cruiseLane())cruiseLane.feed(funcLow,b,now);
        if(funcLow==0x00&&b.length==8){if(batSensor())battery(b,now);return;}
        if(funcLow==0x0f&&b.length>5)pairFuelHscan=b[5]&255;
        if(funcLow==0x02&&b.length==4){
            // CLU11: CF_Clu_Vanz 9 bit * 0.5 km/h at bits 8-16, CF_Clu_VanzDecimal 2 bit * 0.125 at bits 6-7.
            int vanz=(b[1]&255)|((b[2]&1)<<8);
            hscanSpeed=true;
            put(7,vanz*0.5f+((b[0]>>6)&3)*0.125f,vanz<511,now);
        }else if(funcLow==0x06&&b.length==8){
            // DATC13 (opendbc): CF_Datc_FrDefLed @14|2, the 앞유리 성에 (FRONT) lamp: b1 bit6 on while FRONT is on (12-16 button
            // capture, 81.3..95.1 s). The intake (IntakeDisp @10|2) stays 0 on the PD, so the recirculation itself is not known.
            frontDefrost=((b[1]>>6)&3)==1;frontDefrostAt=now;
        }else if(funcLow==0x03&&b.length==4){
            // CLU12 odometer: CF_Clu_Odometer 0|24 little-endian * 0.1 km (opendbc hyundai_2015_ccan).
            // In-car: checked against the cluster, monotonically rising.
            int raw=(b[0]&255)|((b[1]&255)<<8)|((b[2]&255)<<16);
            put(ODOMETER,raw*0.1f,raw>0,now);
        }else if(funcLow==CarModel.GW_ODO&&b.length==8){
            // Grandeur IG: its table has no cluster message, the gateway passes these on (Can2ACsm onCGW_CP1 / 2 / 5, V141 hyundaiD).
            // CGW_CP1 (0x5D0) odometer, bits as CLU12. Not seen in a car yet.
            int raw=(b[0]&255)|((b[1]&255)<<8)|((b[2]&255)<<16);
            put(ODOMETER,raw*0.1f,raw>0&&raw<0xffffff,now);
        }else if(funcLow==CarModel.GW_SPEED&&b.length==6){
            // CGW_CP2 (0x450): the stock head unit's own speed on this car, CLU11's Vanz (9 bit * 0.5 km/h) without its decimals.
            int vanz=(b[0]&255)|((b[1]&1)<<8);
            hscanSpeed=true;
            put(7,vanz*0.5f,vanz<511,now);
        }else if(funcLow==CarModel.GW_RANGE&&b.length==6){
            // CGW_CP5 (0x578): 10 bit km range, bits as the stock parser takes them.
            int range=((b[0]&255)>>2)|((b[1]&15)<<6);
            put(RANGE,range,range<1023,now);
        }else if(funcLow>=CarModel.B1_CLU1){
            other(funcLow,b,now);
        }else if(funcLow==0x08&&b.length==8){
            // EMS11 (opendbc): N @16|16 LE *0.25 rpm (bytes 2-3); TQI @32|8 *0.390625 % indicated torque
            // (byte4, engine load); VS @48|8 km/h (byte6) cross-checks CLU11.
            int n=(b[2]&255)|((b[3]&255)<<8);
            put(0,n*0.25f,n!=65535,now);
            if(n!=65535&&profile().trans==VehicleProfile.Trans.MT){
                // A match (or no match) must hold MT_HOLD_MS before it is shown: a heel-toe / rev-match blip sweeps the
                // rpm through other gears' windows with the clutch in, so the last gear stays until the clutch is let out.
                // Clutch in while rolling: the gear stays until the clutch is let out, instead of a dash at low rpm.
                float kmh=valid[7]?values[7]:0,rpm=n*0.25f;
                int g=clutchToggled&&clutchLast==1&&kmh>=1?mtShown:mtGear(rpm,kmh);
                // Neutral (N) only with the clutch known released and no gear matching: standing with the engine running
                // (a gear would stall it), or rolling off the pedal near idle while fuel still flows; a fuel cut means engine
                // braking, so in gear, and the dash stays. Pedal-off idle fuel alone is not enough: on our 7DCT logs half the
                // in-gear pedal-off frames under 1300 rpm still burn fuel. During a blip (pedal pressed) the last gear stays
                // rather than flashing N for a fraction of a second.
                // Half clutch: the EMS switch closes early in the pedal travel, so slipping at the bite point reads as clutch
                // in (gear held). If it ever reads released while slipping, the moving ratio keeps any new gear out, and
                // rolling N needs >= 15 km/h, above where a half-clutch crawl at idle would look like neutral.
                // The last gear still in (clutch out since it matched): rolling off the pedal is not N, the gear cannot have
                // come out without the clutch. Pressing the clutch makes it stale (below) and the N rules apply again.
                if(clutchLast==1)mtStale=true;else if(g>0)mtStale=false;
                boolean held=clutchToggled&&clutchLast==0&&!mtStale&&mtShown>0;
                if(g==0&&clutchToggled&&clutchLast==0&&rpm>=400&&(kmh<1||!held&&kmh>=15&&rpm<1300&&valid[9]&&values[9]<1
                    &&!(valid[FUEL_RATE]&&values[FUEL_RATE]==0)))g=MT_N;
                // Free-running at the ECU idle target while the speed drifts is neutral too, even where idle rpm happens to
                // fit a gear (6th at ~30-36 km/h). On our 7DCT logs a free-running engine sits within +-8 rpm of
                // R_NEngIdlTgC (p5-p95), and in gear off the pedal >= 15 km/h only 1.8 % of frames come within 40 rpm of
                // it; in gear the rpm follows the speed, so a 5 % speed change takes it 35+ rpm off. A steady in-gear idle
                // crawl (3rd at 16 km/h) keeps its speed and so its gear.
                boolean atIdle=!held&&clutchToggled&&clutchLast==0&&kmh>=15&&!Float.isNaN(idleTarget)&&Math.abs(rpm-idleTarget)<=15
                    &&valid[9]&&values[9]<1;
                if(!atIdle)idleKmh=0;else if(idleKmh==0)idleKmh=kmh;else if(Math.abs(kmh-idleKmh)>=idleKmh*0.05f)g=MT_N;
                // Slow or lugging (under 8 km/h, or the ratio off every gear) the last gear stays until the clutch is pressed:
                // without the clutch the gear cannot change. Once pressed, the old gear is stale until a ratio matches again.
                if(g==0&&held)g=mtShown;
                float ratio=kmh>0?rpm/kmh:0;
                if(mtReverse||rearView==1||rearView==3){
                    // Reverse (EMS_H12 R code or the rear camera view): a switch, not a ratio, so shown at once. Also keeps a
                    // slow reverse from reading as 1st (reverse 3.583 is within 8 % of 1st's 3.308).
                    mtShown=mtCand=MT_R;mtCandAt=now;mtRatioMin=mtRatioMax=ratio;
                }else{
                    if(g!=mtCand||ratio>mtRatioMin*MT_STEADY||ratio*MT_STEADY<mtRatioMax){mtCand=g;mtCandAt=now;mtRatioMin=mtRatioMax=ratio;}
                    else{mtRatioMin=Math.min(mtRatioMin,ratio);mtRatioMax=Math.max(mtRatioMax,ratio);}
                    if(now-mtCandAt>=MT_HOLD_MS)mtShown=mtCand;
                }
                // a valid 0 is N, a valid 14 is R (gearLabel / gearText)
                put(8,mtShown==MT_N?0:mtShown==MT_R?14:mtShown,mtShown!=0,now);
            }
            int tqi=b[4]&255;
            put(ENGINE_LOAD,tqi*0.390625f,tqi<255,now);
            // TQI_ACOR @8|8: indicated torque after TCS/TCU intervention (equals TQI except during cuts);
            // TQFR @40|8: engine friction/accessory loss (1.6-4.3 % in-car). Net torque is about TQI_ACOR - TQFR.
            int acor=b[1]&255,fr=b[5]&255;
            put(TORQUE_CORR,acor*0.390625f,acor<255,now);
            put(TORQUE_FRICTION,fr*0.390625f,fr<255,now);
            // Power and torque the OEM N-mode way (oemTorque / oemPower, the same as beginComputed): TQI_ACOR - TQFR as a
            // percentage of the ECU's standard torque, EMS12 TQ_STND below; the ECU sends it, so no engine constant here.
            // Shown only with the engine turning (over 300 rpm, the OEM low-rpm rule: 0 rpm hides them) and none of EMS11's
            // fault flags F_N_ENG / TQ_COR_STAT / F_SUB_TQI (mask 0xb2, opendbc; always 0 in our 10/29 and diesel logs).
            // Under 5.5 N·m (idle, overrun fuel cut) torque reads 0 as on the OEM gauge, power never below 0.
            // Limits: it is the ECU's own torque model, not a dyno; a remapped ECU reports what the map says. The byte tops
            // out at 254 = 99.2 % (255 = none): a mapped 1.6 diesel sat there at 2,900-3,200 rpm (370-372 N·m of its 400),
            // so a reading at the top is a floor. 10/29 petrol (ours): idle ~1 N·m, 245 N·m / 99 PS peak in town.
            float rpm=n*0.25f;
            boolean tqOk=n!=65535&&rpm>300&&acor<255&&fr<255&&pdStdNm>0&&now-pdStdAt<=PD_STD_MS&&(b[0]&0xb2)==0;
            float tq=tqOk?oemTorque(acor*0.390625f,fr*0.390625f,pdStdNm):0;
            put(TORQUE,tq<5.5f?0:tq,tqOk,now);put(POWER,oemPower(tq,rpm),tqOk,now);
        }else if(funcLow==0x0b&&b.length==8){
            // Intake air temperature: byte2 * 0.75 - 48 (EMS15 IntAirTemp / EMS_DCT12 IndAirTemp, bit 16).
            // Cross-checked across captures: 45C right after a drive (heat soak), 28.5C on a
            // cold start, rising 32->41C while driving - intake behaviour, not coolant (which would
            // sit near 90C when hot; coolant is EMS12 in slot 0x09). byte1 is constant; only byte2 is read.
            int raw=b[2]&255;
            put(INTAKE,raw*0.75f-48,raw<255,now);
        }else if(funcLow==0x0a&&b.length==8){
            // Battery voltage = byte3 * 0.1 V (14.2 idle, 13.8 with headlights on, 13.4-14.0 driving).
            int raw=b[3]&255;pairMilHscan=((b[0]&255)>>1)&1;
            if(!batUse||now-batAt>BAT_LOST_MS||now<batAt){batUse=false;put(BAT_VOLTAGE,raw*0.1f,raw>=60&&raw<=200,now);}   // the battery sensor's (battery) goes first
            // Same frame is EMS14: AMP_CAN @3|5 *10.731613+458.98 mmHg (998 hPa in-car), reference for boost.
            baroHpa=(((b[0]&255)>>3)*10.731613f+458.98f)*1.33322f;
        }else if(funcLow==0x09&&b.length==8){
            // EMS12 (opendbc, ENG_VOL byte7 = 1.6 L in-car): TEMP_ENG @8|8 *0.75-48 C - coolant warm-up
            // 63.8 -> 85.5 C over 15 min, 80-85 C driving (this byte was earlier misread as door lock).
            // PV_AV_CAN @48|8 *0.3906 % accelerator pedal: 0-58 % driving, r=0.90 with EMS11 TQI.
            hintEms12(b);
            int coolant=b[1]&255,pedal=b[6]&255;
            // MUL_CODE @6|2 multiplexes byte 0; mux 3 is TQ_STND @0|6 x10 N·m, what EMS11's torque percentages are of
            // (opendbc). In-car: 350 on our 1.6 T-GDI, 400 on a 1.6 diesel, never changing; 0 / 63 are no value.
            if(((b[0]&255)>>6)==3){int std=b[0]&63;pdStdNm=std>0&&std<63?std*10:0;pdStdAt=now;}
            put(2,coolant*0.75f-48,coolant>0&&coolant<255,now);pdCoolantAt=now;
            // BRAKE_ACT @32|2: 1 released, 2 pressed. The engine ECU's brake-light switch, on every PD: our car 99.7 % with
            // TCS13 DriverBraking over a 10-min drive; a diesel DCT (three drives 2026-11-05, DriverBraking always 0)
            // 100 % of samples over 5 bar and 96-97 % of those under 2 bar.
            int act=b[4]&3;
            put(BRAKE_SWITCH,act==2?1:0,act==1||act==2,now);
            // No oil temperature sensor on the PD's engines (EMS19 CR_Ems_EngOilTemp is always 0): the oil slot is the ECU's own
            // figure (22 E001, OBD) and nothing else; without OBD it shows none rather than the coolant under an oil name.
            put(9,pedal*0.390625f,pedal<255,now);
            // TPS @40|8 *0.4694836-15.0234742 % throttle plate (0.9-68.5 % driving, r=0.85 with TQI).
            int tps=b[5]&255;
            boolean whole=!CarModel.current().old();   // the 1B EMS2: only what its stock parser reads
            put(THROTTLE_POS,tps*0.4694836f-15.0234742f,whole&&tps<255,now);
            int open=(b[3]>>7)&1;if(clutchLast>=0&&open!=clutchLast)clutchToggled=true;clutchLast=open;
            put(CLUTCH,open,whole,now);   // shown only on the 6MT race page; on the DCT the same bit means P/N
        }else if(funcLow==0x0e&&b.length==8){
            // EMS19 CR_Ems_BstPre @20|12 *1.322 hPa absolute; shown as gauge bar against EMS14 baro.
            // In-car: idle -0.02 bar, peak +0.89 bar at 70 % load (r=0.72 with TQI).
            // A diesel lays this slot out differently: 20|12 runs backwards (highest at idle, r=-0.85 with rpm, read as
            // a pegged 2.4 bar) and byte1 (the DBC's DecelReq) follows load (r=0.89). Diesel drive 2026-11-05: byte1 52 at
            // idle = baro at 20 hPa a count, 129-132 flat out = +1.6 bar, the usual range of a 1.6 diesel VGT.
            // 2026-11-08 with a DAG3 asking 01 0B: 461 OBD MAP replies over byte1 52-133 fit MAP kPa = 1.678 x b1 + 25.6,
            // so idle reads +0.10 bar and flat out ~1.46 bar. On a petrol byte1 is no pressure (it rises on overrun).
            // Until the engine type is known (petrol timing seen, or a diesel's zeroed timing slot) nothing is shown.
            if(diesel()&&CarModel.current()!=CarModel.PD)return;   // the diesel formulas below are the PD 1.6's
            boolean ok;float v;
            boostByte=b[1]&255;
            if(diesel()){int r=b[1]&255;ok=r>0&&r<255&&!Float.isNaN(baroHpa);v=(r*16.78f+256f-baroHpa)/1000f;}
            else{int raw=((b[2]&255)>>4)|((b[3]&255)<<4);ok=sparkSeen&&raw!=0xfff&&!Float.isNaN(baroHpa);v=(raw*1.322f-baroHpa)/1000f;}
            boost(ok?v:0,ok,now);
            if(diesel()){
                // DPF from the same frame (diesel drives 2026-11-05): byte5 bits 0-1 (the DBC's DPF_LAMP_STAT) went 0 -> 1 a
                // minute into a drive where the owner felt a regeneration; warm idle fuel doubled meanwhile (0.59 -> 1.18 L/h)
                // and byte4 fell 21 -> 11, about one a minute (20 on a drive without a regeneration). 3 = no value.
                // byte4 x 0.625 g = the DAG3's soot: 15 -> 9.3, 16 -> 9.7, 0 -> 0.3 (just after a regeneration), so it is proportional.
                // ponytail: 0.6 fits as well (truncated); three points cannot tell them apart. 22 ED1D (g) wins once it answers.
                int lamp=b[5]&3,soot=b[4]&255;
                if(lamp!=3){regenHscan=true;regen(lamp!=0?1:0,now);}
                if(!sootObd)put(DPF_SOOT,soot*0.625f,soot<255,now);
            }
        }else if(funcLow==0x04&&b.length==8){
            // CLU13 CF_Clu_DrivingModeSwi @16|2: 0 normal, 1 sport, 3 eco (10/30 tagged captures; 2 never seen).
            int mode=b[2]&3;
            put(DRIVE_MODE,mode,mode!=2,now);
            // CF_Clu_DTE @24|10 km range; CF_Clu_AvgFCI @6|10 *0.1 trip average km/L (0x3ff until known).
            // km/L: the 10/29 drive matches FCO-integrated distance/fuel at every step (23 points, <0.05).
            int range=(b[3]&255)|((b[4]&3)<<8),avg=((b[0]&255)>>6)|((b[1]&255)<<2),unit=(b[0]>>3)&3;
            put(RANGE,range,range<1023,now);
            put(AVG_FUEL,avg*0.1f,avg<1023&&unit==0,now);
        }else if(funcLow==0x01&&b.length==8){
            // CGW1 body gateway (action-tagged 2026-10-30): byte1 bit0 = driver door, 0x04 closed / 0x05 open
            // (isolated against two closed references, the only byte that flips). byte3 = front wiper speed,
            // 0 off / 1 low / 2 high (stepped cleanly off->low->high). Both are discrete states.
            // Same opendbc CGW1 layout gives the other closures (0 closed; never opened in a capture yet):
            // AstDrSw @35|1, TrunkTgSw @12|2, HoodSw @17|2. Rear doors are CGW2, not found in hscan.
            // byte3 bit7 is HeadLampLow, so the wiper reads bits 0-2 only (DBC Int/Low/HighSw).
            put(DOOR_DRIVER,b[1]&1,true,now);
            put(DOOR_PASSENGER,(b[4]>>3)&1,true,now);
            int trunk=(b[1]>>4)&3,hood=(b[2]>>1)&3;
            put(TRUNK,trunk,trunk<2,now);
            put(HOOD,hood,hood<2,now);
            int wip=b[3]&7;
            put(WIPER,wip,wip<=3,now);
            // Turn signals (action-tagged): CGW1 byte2 bit3 left, byte7 bit6 right (opendbc TurnSigLh/Rh). The bit blinks with the lamp.
            put(TURN_LEFT,(b[2]>>3)&1,true,now);
            put(TURN_RIGHT,(b[7]>>6)&1,true,now);
            put(HEAD_LAMP,(b[3]>>7)&1,true,now);   // HeadLampLow: on 0x80 / off 0x00 (10/30 capture)
            put(TAIL_LAMP,(b[4]&0xc0)!=0?1:0,true,now);   // 미등/후미등: byte4 bit6 parking or bit7 head (11/02 lamp capture)
            put(HIGH_BEAM,b[4]&1,true,now);               // 상향등: byte4 bit0 on 0x01 (11/02 lamp capture)
        }else if(funcLow==0x21&&b.length==6){
            // EMS20 FCO @0|16 *0.128 uL injected per 10 ms message -> *0.36 = L/h (idle 0.4-0.8, drive peak 30).
            int fco=(b[0]&255)|((b[1]&255)<<8);
            put(FUEL_RATE,fco*0.04608f,fco!=65535,now);
        }else if(funcLow==0x12&&b.length==7){
            // EPB11 EPB_STATUS @19|3: 1 released, 2 applied (EPB_I_LAMP and EPB_FORCE follow); other states withheld.
            int state=(b[2]>>3)&7;
            put(PARK_BRAKE,state==2?1:0,state==1||state==2,now);
        }else if(funcLow==0x0c&&b.length==8){
            // EMS16 (TQI byte1 = EMS11 TQI r=1.00, AliveCounter/Checksum cycling): SPK_TIME_CUR @48|8 *0.375-35.625 deg.
            // In-car: idle -3.8, light cruise 31.5, >50 % load 2.3 (knock retard). Meaningless during fuel cut.
            int spark=b[6]&255;
            // raw 0 (-35.6 deg) never occurs on a running petrol engine; it is what a diesel's empty, zero-frozen slot sends.
            put(SPARK,spark*0.375f-35.625f,spark>0&&spark<255,now);
            if(spark==0&&rpmMax>400&&zeroSpark<1000)zeroSpark++;
        }else if(funcLow==0x1b&&b.length==8){
            // TCS13 DriverBraking @55|1 agrees with pressure >3 bar 98 % on our car but stays 0 on another PD (a diesel
            // DCT, a 6MT owner's race page BRAKE never lit), so the brake switch comes from EMS12 BRAKE_ACT instead.
        }else if(funcLow==0x17&&b.length==8){
            // MDPS11 CR_Mdps_DrvTq @11|12 *0.01-20.48 Nm driver steering torque (-4.3..3.3 in-car, sign not yet verified).
            int tq=(((b[1]&255)>>3)|((b[2]&255)<<5))&0xfff;
            put(STEER_TORQUE,tq*0.01f-20.48f,tq!=0xfff,now);
        }else if(funcLow==0x13&&b.length==8){
            // ESP12 (standard HKMC layout): LAT_ACCEL 0|11 and LONG_ACCEL 13|11 in m/s^2 (*0.01-10.23),
            // CYL_PRES 26|12 in bar (*0.1). DIAG bits 12 / 25 / 39 flag invalid data.
            int lat=(b[0]&255)|((b[1]&7)<<8),lon=((b[1]&255)>>5)|((b[2]&255)<<3),pres=((b[3]&255)>>2)|((b[4]&63)<<6);
            boolean latOk=(b[1]&0x10)==0,lonOk=(b[3]&0x02)==0,presOk=(b[4]&0x80)==0;
            put(11,(float)((lat*0.01-10.23)/9.80665),latOk&&lat<2047,now);
            put(12,(float)((lon*0.01-10.23)/9.80665),lonOk&&lon<2047,now);
            put(10,pres*0.1f,presOk&&pres<4095,now);
            // YAW_RATE @40|13 *0.01 - 40.95 deg/s (bytes 5-6); DIAG bit 54; raw 0 is the no-data floor.
            int yaw=(b[5]&255)|((b[6]&0x1f)<<8);boolean yawOk=(b[6]&0x40)==0&&yaw!=0;
            put(YAW,yaw*0.01f-40.95f,yawOk,now);
        }else if(funcLow==0x19&&b.length==5){
            // SAS11: angle s16 little-endian * 0.1 deg (left positive, full lock about +-470), speed byte2 * 4 deg/s.
            int angle=(b[0]&255)|((b[1]&255)<<8),speed=b[2]&255;
            put(STEERING,(short)angle*0.1f,angle!=0x8000,now);
            put(STEERING_SPEED,speed*4,speed<255,now);
        }else if(funcLow==0x1d&&b.length==8){
            // LVR12 CF_Lvr_Gear, low nibble of byte1: P=0, D=5, N=6, R=7, S=8 = manual gate (each observed in-car;
            // 8 was read as P while only 3 bits were decoded). The manual gear number itself comes from 0x1f.
            int code=b[1]&15,sel=code==0?0:code==7?1:code==6?2:code==5?3:code==8?4:-1;
            put(GEAR_SELECTOR,sel,sel>=0,now);
            // byte7 (checksum) cycles every frame from a real lever, P included (10/29 idle log: 4 values in 115 frames).
            int check=b[7]&255;
            if(leverCheck>=0){ if(check!=leverCheck)leverAlive=true; else leverFrozen++; }
            leverCheck=check;hType=(b[2]>>4)&15;
        }else if(funcLow==0x20&&b.length==6){
            // TPMS: 00 00 ff ff ff ff until the sensors report after moving, then byte1=1 and bytes 2-5 hold
            // FL/FR/RL/RR in psi (0x21/0x22 observed while the cluster showed 35). Order assumed FL FR RL RR.
            // byte1 = status (low 3 bits, 1 = valid) + unit (bits 3-4): 0 psi, 1 steps of 5 kPa, 2 steps of 0.1 bar, so a cluster set
            // to kPa or bar still reads; everything is stored as psi.
            int status=b[1]&7,unit=(b[1]>>3)&3;float k=unit==1?0.7251887f:unit==2?1.4503774f:1f;
            for(int i=0;i<4;i++){int raw=b[2+i]&255;float psi=raw*k;put(TPMS_FL+i,psi,status==1&&unit<=2&&raw<255&&psi<=100,now);}
        }else if(funcLow==0x14&&b.length==8){
            // Outside air temperature, byte3 x 0.5 - 40 C (7-18 C across our four drives); 255 = none.
            // Free on hscan and the only source on a diesel, whose engine ECU answers no OBD 01 46.
            int raw=b[3]&255;if(raw<255)ambientHscan=true;
            put(AMBIENT,raw*0.5f-40,raw<255,now);
        }else if(funcLow==0x1c&&b.length==4){
            // Stability switches (all 0xFF = no data). The signals read 1 when the system is OFF (the lamp lights) and ABS 1 = warning lamp.
            // byte0 bit0 ABS lamp, bits 1-2 TCS (1 = off); byte1 bits 0-1 ESC (2 = off; 1 = TCS off only, ESC stays on). Our logs hold
            // 00 00 (both on), 02 01 (TCS off) and 02 02 (both off); the ABS bit was never set.
            boolean allFF=true;for(byte v:b)if(v!=(byte)255)allFF=false;
            int tcsOff=(b[0]>>1)&3,escOff=b[1]&3;
            put(TCS,tcsOff==1?1:0,!allFF&&tcsOff<=1,now);
            put(ESC,escOff==2?1:0,!allFF&&escOff<=2,now);
            put(ABS,b[0]&1,!allFF,now);
        }else if(funcLow==0x1f&&b.length==8){
            // Current gear in the high nibble of byte2: 1-7 (7DCT) in D and in the manual gate; 0xe = R, 0 = P/N.
            // A 6MT has no TCU: there the slot is meaningless and the gear comes from rpm/speed (EMS11 above).
            int gear=(b[2]>>4)&15;
            hintGear(gear,now);
            // An IVT sends a target step here too, but nothing says when it is driving in steps: no gear at all rather than a made-up one.
            VehicleProfile.Trans box=profile().trans;
            if(box!=VehicleProfile.Trans.MT)put(8,gear,box!=VehicleProfile.Trans.IVT&&gear>=1&&gear<=(CarModel.current()==CarModel.PD?7:8),now);
        }else if(funcLow==0x10&&b.length==8){
            // EMS_H12 CF_Ems_DesCurGr @50|4 (byte6 bits 2-5), next to UpTarGr/DownTarGr: the cluster's shift-indicator
            // gear. Always 0 on the 7DCT (10/29 drive log, 3581 frames), so nonzero marks a manual. Not the engaged gear:
            // a 6MT owner saw v1.5 show the cluster's recommended gear, so it is the shift hint, never the gear itself.
            // SHIFT_HINT = +gear with CF_Ems_UpTarGr (bit48 = byte6 bit0), -gear with DownTarGr (bit49); no arrow = none.
            int des=(b[6]>>2)&15,up=b[6]&1,down=(b[6]>>1)&1;
            if(des>=1&&des<=7)emsGearSeen=true;
            // In reverse the 6MT owner's cluster shows R in this spot, so DesCurGr has an R code. Not captured yet: 14 (TCU
            // CUR_GR's R) and 7 (CF_Lvr_Gear's R) are both taken, neither can be a 6MT gear.
            mtReverse=(des==14||des==7)&&up==0&&down==0;
            // R_NEngIdlTgC @40|8 *10 rpm (byte5): the ECU's idle target, 630-1000 rpm in-car.
            int it=b[5]&255;idleTarget=it>0&&it<255?it*10f:Float.NaN;
            put(SHIFT_HINT,up==1?des:-des,des>=1&&des<=7&&(up^down)==1&&profile().trans!=VehicleProfile.Trans.IVT,now);
        }
    }
    /** The messages the PD does not have (CarModel.B1_*, HEV_*): the i40, the Maxcruz, the LF and Ioniq hybrids (owner 12-30). Bits as the stock parser
     *  takes them (Can1BCsm, Can2ACsmPHEV, Can2ACsmAEHEV; V141), bytes from 0. Not seen in a car yet. */
    private void other(int f,byte[] b,long now){
        int[] u=new int[8];for(int i=0;i<b.length&&i<8;i++)u[i]=b[i]&255;
        switch(f){
            case CarModel.B1_CLU1:{   // 0x4F0, not 0x4F1: PBRAKE_ACT, Vanz, odometer
                int v=u[1]|(u[2]&1)<<8,odo=u[5]|u[6]<<8|u[7]<<16;hscanSpeed=true;put(7,v*0.5f,v<511,now);
                put(ODOMETER,odo*0.1f,odo>0&&odo<0xffffff,now);put(PARK_BRAKE,u[0]>>7,u[0]!=255,now);break;}
            case CarModel.B1_CLU3:{int r=(u[4]&7)<<7|u[3]>>1;put(RANGE,r,r<1023,now);break;}
            case CarModel.HEV_RANGE:{int r=u[4]<<2|u[3]>>6;put(RANGE,r,r<1023,now);break;}
            case CarModel.B1_EMS1:   // TQI_ACOR (LF hybrid: CR_Ems_ActIndTq_Pc), the torque it makes: the load here
                put(ENGINE_LOAD,u[1]*0.390625f,u[1]<255,now);   // falls through
            case CarModel.HEV_RPM:{int n=u[2]|u[3]<<8;put(0,n*0.25f,n!=65535,now);break;}   // 0 while a hybrid's engine rests
            case CarModel.HEV_PEDAL:put(9,u[7]*0.390625f,u[7]<255,now);break;   // CF_Ems_AclAct; byte 6 is the demanded torque
            case CarModel.HEV_COOLANT:put(2,u[1]*0.75f-48,u[1]>0&&u[1]<255,now);break;
            case CarModel.HEV_OUTSIDE:if(u[4]<255)ambientHscan=true;put(AMBIENT,u[4]*0.5f-40,u[4]<255,now);break;
            case CarModel.B1_ESP2:{   // 0x220 as well, but not ESP12's layout; bit 7 of each high byte: DIAG
                int lat=u[0]|(u[1]&7)<<8,lon=u[2]|(u[3]&7)<<8,pres=u[4]|(u[5]&15)<<8,yaw=u[6]|(u[7]&31)<<8;
                put(11,(float)((lat*0.01-10.23)/9.80665),u[1]<128&&lat<2047,now);put(12,(float)((lon*0.01-10.23)/9.80665),u[3]<128&&lon<2047,now);
                put(10,pres*0.1f,u[5]<128&&pres<4095,now);put(YAW,yaw*0.01f-40.95f,u[7]<128&&yaw!=0,now);break;}
            case CarModel.B1_GWAY2:   // the switches, not the lamps: a turn signal stays on while its lever is pushed
                put(WIPER,(u[2]&4)!=0?2:(u[2]&3)!=0?1:0,u[2]!=255,now);put(TURN_RIGHT,u[2]>>4&1,u[2]!=255,now);put(TURN_LEFT,u[2]>>5&1,u[2]!=255,now);
                put(TAIL_LAMP,(u[1]&3)!=0?1:0,u[1]!=255,now);break;
            case CarModel.ABS_LAMP:put(ABS,u[0]&1,u[0]!=255,now);break;
            case CarModel.B1_TCU1:hType=u[2]>>4;lever(u,now);break;
            case CarModel.B1_TCU2:{int g=u[1]&15;hintGear(g,now);put(8,g,g>=1&&g<=8,now);break;}
            case CarModel.HEV_GEAR:{int g=u[0]>>4;put(8,g,g>=1&&g<=6,now);}   // the Ioniq's TCU sends the gear it is in; falls through
            case CarModel.HEV_LEVER:lever(u,now);break;   // the LF's and the Grandeur's only the one it aims at: no gear shown
        }
    }
    /** G_SEL_DISP / CF_Tcu_GarSelDisp, byte1 bits 0-3: the stock names P 0, D 5, N 6, R 7, sports mode 8. A frame of zeros only: nobody sends it (a manual). */
    private void lever(int[] u,long now){
        int c=u[1]&15,s=c==0?0:c==7?1:c==6?2:c==5?3:c==8?4:-1;boolean any=false;for(int x:u)any|=x!=0;
        if(any&&s>=0)leverAlive=true;put(GEAR_SELECTOR,s,any&&s>=0,now);
    }
    /** Explicit CAN-ID input only. No MICOM function has been mapped to e-LSD yet.
     * Retains the candidate scaled number without inventing a percent/current/torque unit. */
    public synchronized void canFrame(int canId,byte[] b,long now){
        if(canId!=0x3f0||b==null||b.length!=8)return;
        int raw=(b[1]&255)|((b[2]&255)<<8);
        put(ELSD,raw*0.1f,raw!=65535,now);
    }
    private void pressures(byte[] b,long now){
        // Captured NAdd40: status22, unit23, FL/FR/RL/RR BE16 at28..35.
        // Only status1/unit0 has been corroborated against this vehicle's cluster (psi).
        boolean known=b!=null&&b.length==40&&b[22]==1&&b[23]==0;
        for(int i=0;i<4;i++){
            int raw=known?((b[28+2*i]&255)<<8)|(b[29+2*i]&255):511;
            // Conservative display bound, not an asserted OEM validity enum.
            put(TPMS_FL+i,raw,known&&raw<=100,now);
        }
    }
    public synchronized void rpm(byte[] b, long now) {
        ptVersion++;ptTime=now;
        if(b==null || b.length<8) { ptValid=false;put(0,0,false,now);invalidateComputed(now);return; }
        int raw=((b[1]&255)<<8)|(b[2]&255);
        // OEM onPowerTorqueTurboBoostBitMasking: unsigned big-endian * 0.25.
        // 0xffff conservatively suppressed; protocol validity is not fully documented.
        put(0,raw*0.25f,raw!=65535,now);
        ptValid=raw!=65535;
        inputRpm=raw*0.25f;inputAcor=(b[0]&255)*0.390625f;inputTqi=(b[3]&255)*0.390625f;
        inputAmbient=(float)(((b[4]>>2)&31)*10.731613+458.98);
        inputBoost=(float)((((b[5]&255)<<4)|((b[6]>>4)&15))*1.322);
        if((b[4]&3)==3){
            inputStd=(((b[6]&15)<<2)|((b[7]>>6)&3))*10f;stdTime=now;stdSeen=inputStd>0;
        }
        if(!ptValid)invalidateComputed(now);
    }
    /** When EMS12 last gave the coolant (a PD): the stock N-mode oil / coolant and NAdd replies are then left out. */
    private long pdCoolantAt=Long.MIN_VALUE/2;
    public synchronized void temperatures(byte[] b, long now) {
        // On a PD it is no reading: oil byte 00 (no sensor) would show -40 °C and its coolant byte does not match EMS12
        // (0xA2 = 74 °C by the formula below while EMS12 read ~98). It only arrives when an N-mode app asks for it.
        if(now-pdCoolantAt<3000)return;
        for(int i=0;i<2;i++) {
            int raw=b!=null && b.length>=2 ? b[i]&255 : 255;
            // OEM onOilCoolantTemperatureBitMasking explicitly rejects 0xff.
            put(i+1,raw*0.75f-(i==0?40:48),raw<255,now);
        }
    }
    public synchronized void gforce(byte[] b,long now) {
        gfVersion++;gfTime=now;gfValid=b!=null&&b.length>=8;
        if(gfValid)friction=(b[3]&255)*0.390625f;else invalidateComputed(now);
        for(int axis=0;axis<2;axis++) {
            if(b==null || b.length<8) { put(11+axis,0,false,now);continue; }
            int offset=axis==0?0:4;
            int raw=((b[offset]&255)<<8)|(b[offset+1]&255);
            int status=(b[2]>>(axis*4))&15;
            float value=(float)(raw*0.000127465-4.17677312);
            if(axis==1)value=-value; // OEM longitudinal sign inversion.
            // Status 0 is observed in retained normal data; other states remain unknown.
            put(11+axis,value,status==0 && raw!=65535,now);
        }
    }
    /** The OEM N-mode torque (onPowerTorqueTurboBoost): the ECU's corrected indicated torque less friction, both % of its
     *  standard torque, N·m. Below 5.5 N·m the OEM shows 0. */
    static float oemTorque(float acorPct,float frictionPct,float standardNm){return (acorPct-frictionPct)*standardNm/100;}
    /** The OEM N-mode power, PS: N·m / 9.81 = kgf·m, x rpm / 716.2; never below 0. */
    static float oemPower(float torqueNm,float rpm){return Math.max(0,(float)(torqueNm*((double)rpm/716.2/9.81)));}
    private void invalidateComputed(long now){for(int i=POWER;i<=BOOST;i++)put(i,0,false,now);}
    private static boolean close(float a,float b){return !Float.isNaN(a)&&!Float.isInfinite(a)&&Math.abs(a-b)<=Math.max(0.0001f,Math.abs(b)*0.00001f);}
    /** Called at the start of OEM calculation, capturing the actual input generation. */
    public synchronized void beginComputed(float rpm,float tqi,float acor,float standard,float boost,float ambient){
        Calculation c=new Calculation();c.epoch=epoch;c.pt=ptVersion;c.gf=gfVersion;
        c.time=Math.min(ptTime,Math.min(gfTime,stdTime));
        c.valid=ptValid&&gfValid&&stdSeen&&close(rpm,inputRpm)&&close(tqi,inputTqi)&&close(acor,inputAcor)
            &&close(standard,inputStd)&&close(boost,inputBoost)&&close(ambient,inputAmbient);
        float rawTorque=oemTorque(acor,friction,standard);
        c.power=oemPower(rawTorque,rpm);
        c.torque=rawTorque<5.5f?0:rawTorque;
        float pressure=(float)(((double)boost-1.333*ambient)/10);
        c.boost=pressure<5.5f?0:pressure;
        calculation.set(c);
    }
    /** Receives instantaneous validated OEM outputs, never the peak/total log fields. */
    public synchronized void computed(float power,float torque,float boostKpa){
        Calculation c=calculation.get();calculation.remove();
        if(c==null||!c.valid||c.epoch!=epoch||c.pt!=ptVersion||c.gf!=gfVersion
                ||(c.pt==lastComputedPt&&c.gf==lastComputedGf))return;
        // Matching power also checks the friction sample used by the native calculation.
        // OEM startup/low-RPM policy may independently zero torque and boost.
        if(!close(power,c.power)||!(torque==0||close(torque,c.torque))||!(boostKpa==0||close(boostKpa,c.boost)))return;
        lastComputedPt=c.pt;lastComputedGf=c.gf;
        put(POWER,power,true,c.time);put(TORQUE,torque,true,c.time);if(CarModel.current().turbo())put(BOOST,boostKpa/100,true,c.time);
    }
    /** Standalone calculation from received source frames, using the captured OEM formula.
     * No cached OEM app fields, peak values or synthetic receipts are involved. */
    public synchronized void calculateObserved(long now){
        if(!ptValid||!gfValid||!stdSeen||now-ptTime>=STALE_MS||now-gfTime>=STALE_MS||now-stdTime>=STALE_MS)return;
        if(ptVersion==lastComputedPt&&gfVersion==lastComputedGf)return;
        beginComputed(inputRpm,inputTqi,inputAcor,inputStd,inputBoost,inputAmbient);
        Calculation c=calculation.get();if(c==null||!c.valid)return;
        float torque=c.torque,boost=c.boost;
        if(inputRpm!=observedPreviousRpm){
            observedTorqueValid=!(inputRpm<=300||(observedPreviousRpm<inputRpm&&inputRpm<400));
        }
        if(!observedTorqueValid){torque=0;boost=0;}
        observedPreviousRpm=inputRpm;
        computed(c.power,torque,boost);
    }
    public synchronized void wheels(byte[] b, long now) {
        for(int i=0;i<4;i++) {
            int raw=b!=null && b.length>=8 ? ((b[2*i]&255)<<8)|(b[2*i+1]&255) : 65535;
            float speed=raw*0.03125f;
            // OEM uses this factor, then rejects aggregate speeds >=511. Apply
            // that range conservatively per wheel; this is not the cluster speed.
            put(i+3,speed,speed<511,now);
        }
    }
}
