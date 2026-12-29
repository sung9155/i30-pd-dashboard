package com.veloster.vehicle;

/**
 * 미리듣기 (2026-12-03 as REV 미리 듣기, held down; owner 12-23: one tap on, another off): while 설정 → 엔진 사운드 is open and the
 * car stands still, the engine sound follows a virtual engine instead of the real one, so the settings can be heard without
 * driving, also with 엔진 사운드 off (nothing saved changes). foot() presses and lifts by itself: up through the gears to 4th,
 * off, down with a blip to idle, a second there, again. Pressed: the pedal eases to 60 %, the rpm climbs (faster in the low
 * gears) and shifts up near the redline; lifted: the pedal drops, the rpm falls and the gears come down.
 * Our own model (i30 PD 6-speed ratios); no Android: host-tested. EngineSound steps it on its audio thread.
 */
public final class RevPreview {
    /** The preview is on. Set by a tap on 미리듣기; cleared by the next tap, on leaving the pane or the app, and as soon as the car
     *  moves or its speed is not known (VehicleDash.revCheck, and EngineSound on its own: the real values take over at once). */
    public static volatile boolean held;
    static final double IDLE=720,PEDAL=.6;
    /** i30 PD 6MT (1st 3.308; the rest close to the published set): only their steps matter here. */
    static final double[] RATIO={0,3.308,1.962,1.257,0.976,0.778,0.643};
    public double rpm=IDLE,pedal,boost=-.5;public int gear=1;
    private double shiftLeft,shiftFrom,shiftTo,hold;
    /** Standing still by the car's own speed (the dashboard's, never the navi's), fresh: the only time a preview may play. */
    public static boolean still(boolean valid,long ageMs,float kmh){return valid&&ageMs<=2000&&kmh<0.5f;}
    private boolean foot=true;private double idle;
    /** The virtual foot after dt seconds: on the pedal? */
    public boolean foot(double dt){
        if(foot){if(gear>=4&&shiftLeft<=0&&rpm>=4000)foot=false;}
        else if(gear==1&&rpm<IDLE+80){idle+=dt;if(idle>=1){idle=0;foot=true;}}
        return foot;}
    /** Back to idle in 1st (when the preview starts). */
    public void reset(){rpm=IDLE;pedal=0;boost=-.5;gear=1;shiftLeft=0;hold=0;foot=true;idle=0;camStage=0;camTime=0;camLift=false;kmh=0;}
    /** One step of dt seconds; down = the button is held. */
    public void step(double dt,boolean down,double redline){
        double top=Math.max(3000,redline);
        pedal+=((down?PEDAL:0)-pedal)*(1-Math.exp(-dt/.08));
        double spool=down?Math.max(0,Math.min(1,(rpm-1500)/1800))*pedal/PEDAL:0;
        double want=down?-.1+1.15*spool:-.55;boost+=(want-boost)*(1-Math.exp(-dt/(want>boost?.35:.12)));
        hold=Math.max(0,hold-dt);
        if(shiftLeft>0){   // a shift: the rpm slides to the new gear's over SHIFT s
            shiftLeft=Math.max(0,shiftLeft-dt);double t=1-shiftLeft/SHIFT;rpm=shiftFrom+(shiftTo-shiftFrom)*t*t*(3-2*t);return;}
        if(down)rpm+=(700+2600*RATIO[gear]/RATIO[1])*(pedal/PEDAL)*dt;   // a low gear revs quicker
        else rpm-=(rpm>2500?1600:900)*dt;
        if(rpm>=top){rpm=top-260;}   // the cut at the redline (top gear, or before the shift lands)
        rpm=Math.max(IDLE,rpm);
        if(hold>0)return;
        if(down&&rpm>=top*.9&&gear<6)shift(gear+1);
        else if(!down&&gear>1&&rpm<=2000)shift(gear-1);
    }
    // The early-cam engine's own preview (사용자 기여). The speed here is purely virtual. It must
    // never replace Telemetry or the vehicle's stationary/REV safety checks.
    // 7DCT overall ratios and nominal wheel constant from GearRpm, 225/40 R18.
    private static final double[] DCT={0,16.913,10.093,6.594,4.756};
    private static final double K=8.1, RADIUS=1000/(120*Math.PI*K);
    private static final double[] ENTRY={0,0,2950,3450,3810};
    private static final double[] DWELL={0,.205,.235,.265};
    private static final double MASS=1450, VMAX=150;
    private static final int RISE=0,TOP=1,UP=2,FALL=3,DOWN=4,REST=5;
    private int camStage;
    private double camTime,kmh;
    private boolean camLift;
    public double camSpeed(){return kmh;}
    public boolean camFinished(){return camStage==REST;}
    private static double smooth(double t){
        t=Math.min(1,Math.max(0,t));return t*t*(3-2*t);
    }
    private static double pullTorque(double r){
        // Approximate envelope. 27.0 kgf m plateau and 204 PS at 6000 rpm.
        if(r<1500)return 155+109.78*smooth((r-720)/780);
        if(r<4500)return 264.78;
        if(r<5500)return 264.78-(r-4500)*.01178;
        if(r<6000)return 253-(r-5500)*.02842;
        return 238.79-(r-6000)*.052;
    }
    private double roadForce(){
        double v=kmh/3.6;
        return MASS*9.81*.012+.5*1.225*.66*v*v;
    }
    public void stepCam(double dt, boolean heldDown) {
        if(!heldDown)camLift=true;
        if(camLift&&(camStage==RISE||camStage==TOP))camStage=FALL;
        camTime+=dt;
        double factor=K*DCT[gear];
        if(camStage==RISE){
            pedal=Math.min(1,pedal+dt*3.1);
            double tractive=Math.min(MASS*9.81*.52,pullTorque(rpm)*DCT[gear]*.89/RADIUS);
            double grip=gear==1?smooth(camTime/.35):1;
            double a=Math.max(0,(tractive*pedal*grip-roadForce())/(MASS*1.04));
            kmh=Math.min(VMAX,kmh+dt*a*3.6);
            rpm=kmh*factor;
            if(gear==1){
                double clutch=IDLE+1570*smooth(camTime/.68);
                double lock=smooth((rpm-1750)/1100);
                rpm=clutch+(rpm-clutch)*lock;
            }
            if(gear==4&&kmh>=VMAX){
                camLift=true;camTime=0;camStage=FALL;
            }else if(gear<4&&rpm>=(UserSynth.maxRpm()-50)){
                rpm=(UserSynth.maxRpm()-50);kmh=rpm/factor;camTime=0;camStage=TOP;
            }
        }else if(camStage==TOP){
            // Short listening window, with an explicit sample at both endpoints.
            double duration=DWELL[gear];
            rpm=(UserSynth.maxRpm()-50)+(UserSynth.maxRpm()-(UserSynth.maxRpm()-50))*Math.min(1,camTime/(duration-.057));
            kmh=rpm/factor;
            if(camTime>=duration)camShift(gear+1,UP);
        }else if(camStage==UP||camStage==DOWN){
            double f=Math.min(1,camTime/(camStage==UP?.155:.215));
            rpm=shiftFrom+(shiftTo-shiftFrom)*smooth(f);
            if(f>=1){camStage=camLift?FALL:RISE;camTime=0;}
        }else if(camStage==FALL){
            // Engine drag and road load. Ease back to idle as the clutch opens.
            double resist=(25+37*Math.min(1,rpm/6000))*DCT[gear]/(RADIUS*.91);
            double decel=(resist+roadForce())/(MASS*1.04);
            kmh=Math.max(0,kmh-dt*3.6*decel);
            double coupled=Math.max(IDLE,kmh*factor);
            rpm=Math.max(coupled,rpm-2300*dt);
            if(gear>1&&rpm<=ENTRY[gear])camShift(gear-1,DOWN);
            else if(kmh==0&&rpm<=IDLE){rpm=IDLE;camStage=REST;camTime=0;}
        }else{rpm=IDLE;if(heldDown&&camTime>=1){reset();return;}}   // a second there, again: the preview stays on until the next tap
        if(camLift)pedal=0;
        boost=-.5;
    }
    private void camShift(int to,int stage){
        shiftFrom=rpm;
        shiftTo=Math.min(UserSynth.maxRpm(),Math.max(IDLE,kmh*K*DCT[to]));
        camTime=0;camStage=stage;gear=to;
    }
    static final double SHIFT=.25;
    private void shift(int to){shiftFrom=rpm;shiftTo=Math.min(Math.max(IDLE,rpm*RATIO[to]/RATIO[gear]),6000);gear=to;shiftLeft=SHIFT;hold=1.2;}
}
