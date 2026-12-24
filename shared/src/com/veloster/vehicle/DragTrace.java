package com.veloster.vehicle;

/** The first twelve seconds of one launch (from upstream d937f2e4) on the graph; the shifts of the whole run (up to 20 s)
 *  with the RPM before and after each (upstream 85e7f167), and the launch RPM, peak RPM and top speed. Sampling is
 *  independent of the display refresh rate.
 *  Gears 1..7 (7DCT: the TCU's gear; 6MT: Telemetry's calculated gear, its change timed at the clutch release before it, as
 *  the calculated gear settles a little later). No change is shown without a valid gear. */
final class DragTrace {
    static final int WINDOW_MS=12000, STEP_MS=50, POINTS=WINDOW_MS/STEP_MS+1;
    private static final int MAX_CHANGES=24;
    final float[] speed=new float[POINTS],rpm=new float[POINTS];
    final int[] time=new int[POINTS],changeTime=new int[MAX_CHANGES];
    final String[] change=new String[MAX_CHANGES],detail=new String[MAX_CHANGES];
    int size,changes;
    float top=140;
    private int previousGear,lastGearAt,clutchUpAt=-1;
    private boolean clutchDown;
    /** Shifts of the run, SHIFT ints each: from, to, ms, km/h, the old gear's last RPM, the new gear's first RPM (-1 unknown). */
    static final int SHIFT=6,MAX_SHIFTS=8;
    final int[] shifts=new int[SHIFT*MAX_SHIFTS];
    int shiftCount,launchRpm=-1,peakRpm=-1,topSpeed;
    private int lastRpm=-1,lastRpmAt;

    void reset(){
        size=changes=previousGear=shiftCount=topSpeed=0;clutchUpAt=-1;clutchDown=false;launchRpm=peakRpm=lastRpm=-1;
        top=140;
    }

    void record(long elapsed,float kmh,float revs,Telemetry.Sample gear,Telemetry.Sample clutch){record(elapsed,kmh,revs,0,gear,clutch);}
    void record(long elapsed,float kmh,float revs,long rpmAge,Telemetry.Sample gear,Telemetry.Sample clutch){record(elapsed,kmh,revs,rpmAge,gear,clutch,0);}
    /** rpmAge: how old revs is (its packet), so a shift's RPM is the one before / after the gear's packet; snapAt: when the
     *  snapshot gear and clutch come from was taken (Telemetry.Sample.age). */
    void record(long elapsed,float kmh,float revs,long rpmAge,Telemetry.Sample gear,Telemetry.Sample clutch,long snapAt){
        if(elapsed<0||elapsed>20000)return;
        int ms=(int)elapsed;
        if(ms<=WINDOW_MS){
            // Keep the most recent observation in each bucket. Never bridge a missing RPM sample with zero.
            int at=size-1;
            if(at<0||ms/STEP_MS!=time[at]/STEP_MS)at=size++;
            time[at]=ms;
            speed[at]=kmh;
            rpm[at]=revs;
            if(kmh>top)top+=20*(float)Math.ceil((kmh-top)/20);
        }
        int r=Float.isNaN(revs)||rpmAge>500||revs<0||revs>16000?-1:Math.round(revs),rAt=r<0?-1:ms-(int)rpmAge;
        if(launchRpm<0&&r>=0&&ms<=250)launchRpm=r;
        peakRpm=Math.max(peakRpm,r);if(!Float.isNaN(kmh))topSpeed=Math.max(topSpeed,Math.round(kmh));

        // Neutral during a manual shift is not a change. Time the new forward gear from its
        // packet timestamp, independently of chart sampling and of the advisory shift light.
        // 6MT: the clutch pedal switch (valid only on a manual car); its release is when the new gear takes the drive.
        if(clutch!=null&&clutch.valid){boolean down=clutch.value>0;if(clutchDown&&!down)clutchUpAt=Math.max(0,ms-(int)clutch.age(snapAt));clutchDown=down;}
        if(!gear.valid||gear.age(snapAt)>500||gear.value<1||gear.value>7)return;
        int g=(int)gear.value,received=Math.max(0,ms-(int)gear.age(snapAt));
        if(previousGear!=0&&previousGear!=g&&received-lastGearAt<=1500){
            if(clutchUpAt>=0&&clutchUpAt<=received&&received-clutchUpAt<=1500)received=clutchUpAt;   // the manual's release, not the calculated gear's settling
            clutchUpAt=-1;
            if(received<=WINDOW_MS&&changes<MAX_CHANGES){
                changeTime[changes]=received;
                change[changes]=previousGear+"→"+g;
                detail[changes]=change[changes]+"  "+Fmt.f("%.2f s",received/1000.0);
                changes++;
            }
            if(g>previousGear&&shiftCount<MAX_SHIFTS){int at=SHIFT*shiftCount++;   // upshifts only: braking after the run is not a shift of it
                shifts[at]=previousGear;shifts[at+1]=g;shifts[at+2]=received;shifts[at+3]=Math.round(kmh);
                shifts[at+4]=lastRpm>=0&&lastRpmAt<=received&&received-lastRpmAt<=1000?lastRpm:-1;shifts[at+5]=-1;}
        }
        if(r>=0){   // the new gear's first RPM after its packet; the last one in the old gear
            int i=SHIFT*(shiftCount-1);
            if(g!=previousGear)lastRpm=-1;
            if(i>=0&&shifts[i+5]<0&&shifts[i+1]==g&&rAt>=shifts[i+2]&&rAt-shifts[i+2]<=500)shifts[i+5]=r;
            if(g==previousGear||previousGear==0){lastRpm=r;lastRpmAt=rAt;}
        }
        previousGear=g;
        lastGearAt=received;
    }
}
