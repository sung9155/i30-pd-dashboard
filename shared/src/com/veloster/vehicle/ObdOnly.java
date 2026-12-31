// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.util.ArrayList;
import java.util.List;

/**
 * OBD로 읽기 · 시험 (owner 2026-12-31): a unit without Blue Link that is sent no car values (CarModel.silent) asks the engine for them instead.
 * Off unless its owner turns it on (설정 → 진단), and on no other car: neither shown nor running. Standard OBD-II service 01 alone (SAE J1979
 * current data): the list of what the engine has first (01 00, 20, 40), then only what it said it has. Never a manufacturer's 22, a write, a
 * clear, a session or a security request.
 * The way there is ObdLive.askRaw as on the i30 PD, one request at a time and the next after its reply, behind the same 12 s gate and beside
 * another tester by the same rule (ENGINE_UI_RULES 2-2). Read out of the official micom software 2026-12-31: these units pass a request on to
 * 7E0 and its reply back with the same code as the units with Blue Link. Not tried in a car.
 * Such a unit does not know that the engine runs. So: only while ACC is said to be on and the screen is lit; no answer rests it 10 s, 30 s, 1, 2
 * and 5 min, and then it asks no more until ACC comes on again or the switch is turned: an ECU gone to sleep is not kept awake.
 * No Android here: ObdLive does the talking (tests/test_obd_start.py, ObdOnlyTest).
 */
public final class ObdOnly {
    /** The switch's key in pit_vehicle_ui. */
    public static final String KEY="obd_only";
    /** On: true on such a car alone (load, turn). */
    public static volatile boolean on;
    /** The screen is off (the head unit's own 화면 끄기 or Android's). */
    static volatile boolean dark;
    /** The speed came since this ignition: from then on a missing one does not say the car stands. */
    static volatile boolean heard;
    /** This unit is one of those (정식: SettingsLayout.OBD_ONLY false, nothing of this is there). */
    public static boolean car(){return unit;}
    private static volatile boolean unit;
    /** What the head unit is (ObdLive.watch, before anything else of this). */
    static void unit(String product,String device){unit=SettingsLayout.OBD_ONLY&&CarModel.silent(CarModel.product(product),device);if(!unit)on=false;}
    static void load(boolean kept){on=kept&&car();}
    public static void turn(boolean to){heard=false;now=null;on=to&&car();}
    /** The speed was coming and is not now: whatever opens only at a stop stays shut (VehicleDash.driving, MaintDialogs, RemoteEdits). */
    static boolean unsure(){return on&&heard;}

    static final int EMS=0x27;
    /** How long one reply is waited for: a gateway may be on the way. One request at a time, so it only slows ours down. */
    static final long REPLY_MS=500;
    /** Without an answer: how long until 01 00 is tried again, then no more. */
    static final long[] REST={10000,30000,60000,120000,300000};
    /** Requests in a row unanswered that end the values: 01 00 alone from there. */
    static final int MISSES=5;
    /** PID, period: rpm and speed the most often, what drifts seldom. The formulas are Telemetry.obd's. Not ObdSchedule.FIRST_MS, which goes ahead of
     *  all others: at 0.3 s a reply (the PD's pace) those two would take the channel and load and throttle would come and go. By due time alone all
     *  four stay within their 2.5 s (ObdOnlyTests.slow). The slow ones do not fall due together. */
    private static final int MOVING=(int)ObdSchedule.FIRST_MS+1;
    static final int[][] PIDS={{0x0c,MOVING},{0x0d,MOVING},{0x04,1200},{0x11,1200},{0x05,10000},{0x0f,27000},{0x42,33000},{0x2f,39000}};
    private static final ObdSchedule.Poll[] LISTS={list(0x00),list(0x20),list(0x40)};
    private static ObdSchedule.Poll list(int pid){return new ObdSchedule.Poll(EMS,new byte[]{0x01,(byte)pid},pid,10000,0);}

    /** One ignition's asking. since: the ACC on it belongs to. */
    static final class Run{
        final long since;private int step,misses,waits;private long nextAt;boolean stopped;
        private final int[] has=new int[LISTS.length];
        /** The engine's values once its lists are in, else null. */
        ObdSchedule live;
        int asked,answered;private long waited;
        Run(long since){this.since=since;}
        ObdSchedule.Poll next(long t){return stopped||t<nextAt?null:live==null?LISTS[step]:live.next(t);}
        /** Until something is due, -1 nothing any more. */
        long untilNext(long t){return stopped?-1:t<nextAt?nextAt-t:live==null?0:live.untilNext(t);}
        /** r: the reply, null none. beside: another tester is heard on the engine: rested as on the PD, not given up. */
        void done(ObdSchedule.Poll p,long sent,long t,byte[] r,boolean beside){
            boolean ok=ObdSchedule.positive(r,p.req);asked++;if(r!=null){answered++;waited+=t-sent;}
            if(live==null){
                if(ok&&r.length>=6){has[step]=(r[2]&255)<<24|(r[3]&255)<<16|(r[4]&255)<<8|r[5]&255;misses=0;
                    if((has[step]&1)!=0&&step<LISTS.length-1)step++;else begin();}
                else if(step==0)rest(t,beside);
                else if(++misses>=2)begin();   // the later lists did not come: with what the first ones say
                return;}
            live.done(p,sent,t,ok,ObdSchedule.refusedNrc(r,p.req));
            if(r!=null){misses=0;waits=0;}else if(++misses>=MISSES){live=null;step=0;java.util.Arrays.fill(has,0);rest(t,beside);}
        }
        private void rest(long t,boolean beside){misses=0;if(beside)nextAt=t+ObdSchedule.SHARED_REST_MS;else if(waits<REST.length)nextAt=t+REST[waits++];else stopped=true;}
        boolean has(int pid){int k=pid-1;return pid>0&&k/32<has.length&&(has[k/32]>>>(31-k%32)&1)!=0;}
        private void begin(){misses=0;List<ObdSchedule.Poll> l=new ArrayList<ObdSchedule.Poll>();
            for(int[] q:PIDS)if(has(q[0]))l.add(new ObdSchedule.Poll(EMS,new byte[]{0x01,(byte)q[0]},q[0],q[1],q[1]==MOVING?0:3));
            if(l.isEmpty()){stopped=true;return;}live=new ObdSchedule(l.toArray(new ObdSchedule.Poll[l.size()]));}
        int mean(){return answered==0?0:(int)(waited/answered);}
        /** For the log: "lists BE3EA813 80018001 00000000, 412/420 answered, 63 ms, live: ...". */
        String line(long t){StringBuilder b=new StringBuilder("lists");for(int h:has)b.append(String.format(" %08X",h));
            b.append(", ").append(answered).append('/').append(asked).append(" answered, ").append(mean()).append(" ms, ");
            return b.append(stopped?"stopped":t<nextAt?"again in "+(nextAt-t+999)/1000+" s":live==null?"asking the list":"live: "+live.summary(t)).toString();}
    }
    /** The one under way, null before the first request (or off). */
    static volatile Run now;
    /** 진단's row: what comes of it, the language's own words left to the caller (UiText). {text, numbers}. */
    static String[] said(){Run r=now;
        if(!on)return new String[]{"엔진에 읽기 요청만 · 실차 확인 전","" };
        if(r==null)return new String[]{dark?"화면 꺼짐 · 묻지 않음":"시동 신호를 기다리는 중",""};
        String n=" · "+r.answered+"/"+r.asked+(r.answered>0?" · "+r.mean()+" ms":"");
        return new String[]{r.stopped?r.answered>0&&r.live==null&&r.has[0]!=0?"읽을 값 없음":"답 없음 · 다음 시동에 다시":r.live!=null?"응답 중":"지원 목록 확인 중",n};}
    static String summary(long t){Run r=now;return on?" | obdonly "+(r==null?dark?"screen off":"waiting":r.line(t)):"";}
}
