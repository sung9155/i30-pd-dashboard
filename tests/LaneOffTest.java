// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.util.List;

/** 차로 보조 해제음 (LaneOff) through the PD's own way in (Telemetry.hscanPd) and the engine's state, with made-up frames only. No sound is played. */
public final class LaneOffTest {
    static int checks;
    static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
    /** Blocks 80 ms apart, as the car sends them: `rang` counts what the main thread would ring, `at` when. */
    static final class Car{
        final Telemetry t=new Telemetry();long now=1000000;int count,sys,toi,left,right,brake=1;float torque=.3f;boolean cut;int offs,rang;long at;String log="";
        Car s(int sys,int toi){this.sys=sys;this.toi=toi;return this;}
        Car run(long ms){for(long end=now+ms;now<end;)block();return this;}
        void block(){
            now+=80;count=count+5&15;
            if(!cut){int raw=Math.round((torque+20.48f)*100);
                t.hscanPd(0xc7,0x01,CruiseLaneTest.set(CruiseLaneTest.set(new byte[8],19,1,left),62,1,right),now);
                t.hscanPd(0xc7,0x09,CruiseLaneTest.ems(0,brake),now);t.hscanPd(0xc7,0x15,CruiseLaneTest.lane(sys,toi,count),now);
                t.hscanPd(0xc7,0x17,CruiseLaneTest.set(new byte[8],11,12,raw),now);}
            CarEngine.CarState s=CarEngine.tick(t,now+5,0);
            if(s.laneOffs!=offs){offs=s.laneOffs;rang++;at=now;}
            List<String> l=t.cruiseLines(now+5,1000000000000L);if(l!=null)for(String x:l)if(x.contains("| off "))log+=x.substring(x.indexOf("| off ")+6)+",";
        }
        /** Assisting for ten seconds. */
        Car assist(){return s(3,0).run(1000).s(3,1).run(10000);}
        void is(int want,String log,String what){check(rang==want&&this.log.equals(log),what+": rang "+rang+", log "+this.log);}
    }
    static Car car(){return new Car();}

    public static void main(String[] a)throws Exception{
        long t0;Car c;
        // the car lets go
        c=car().assist();t0=c.now;c.s(1,1).run(1600).s(1,0).run(20000);c.is(1,"slow ring,","too slow");
        check(c.at-t0>=LaneOff.CONFIRM_MS&&c.at-t0<=LaneOff.CONFIRM_MS+160,"told after "+(c.at-t0)+" ms, before the assist's own bit goes (1600)");
        for(int s:new int[]{2,5,6}){c=car().assist();c.s(s,1).run(1600).s(s,0).run(20000);c.is(1,"lost ring,","the lane lost, state "+s);}
        c=car().assist();c.brake=2;c.s(1,1).run(3000);c.is(1,"slow ring,","slowed down by braking: the speed's");
        c=car().assist();c.s(4,1).run(1600).s(4,0).run(20000);c.is(1,"gone ring,","gone with nobody doing anything");
        c=car().assist();c.s(3,0).run(9000);c.brake=2;c.s(1,0).run(3000);c.is(1,"slow ring,","idle in between, still on: then too slow");
        c=car().assist();c.s(2,1).run(160).s(5,1).run(160).s(4,1).run(3000);c.is(1,"lost ring,","through several states: once, by the first");
        // the driver
        c=car().assist();c.s(0,0).run(20000);c.is(0,"switch?,","switched off");
        c=car().assist();c.s(4,1).run(240).s(0,0).run(20000);c.is(0,"switch?,","switched off through another state");
        c=car().assist();c.torque=-2.6f;c.run(80);c.s(4,1).run(1600).s(4,0).run(20000);c.is(0,"driver,","the wheel turned hard");
        c=car().assist();c.torque=2.6f;c.run(80);c.s(4,1).run(1600);c.torque=.4f;c.s(4,0).run(4000).s(1,0).run(4000);c.is(0,"driver,","let go by the driver, too slow only later: nothing was on");
        // a turn signal: before it, blinked out just before, or put on while waiting; both sides
        for(int k=0;k<2;k++)for(int s:new int[]{2,4,5,6,1}){c=car().assist();
            for(int i=0;i<12;i++){if(k==0)c.left=i/4%2;else c.right=i/4%2;c.block();}c.left=c.right=0;c.run(1500);c.s(s,1).run(1600).s(s,0).run(20000);c.is(0,"turn,","turn signal "+k+", then state "+s);}
        c=car().assist();c.s(6,1).run(240);c.right=1;c.run(3000);c.is(0,"turn,","the turn signal a moment after");
        c=car().assist();c.left=1;c.run(400);c.left=0;c.run(8000);c.s(1,1).run(3000);c.is(1,"slow ring,","an old turn signal does not count");
        // short ones, again and again
        c=car().assist();for(int i=0;i<30;i++)c.s(2,1).run(320).s(3,1).run(700);c.is(0,c.log,"blinks of the lane");check(c.log.startsWith("back,back,"),"said so: "+c.log);
        c.s(2,1).run(2000);c.is(1,c.log,"then really lost");
        c=car().assist();for(int i=0;i<50;i++)c.s(3,0).run(1000).s(3,1).run(2500);c.is(0,"","ActToi alone coming and going");
        c=car().assist();for(int i=0;i<20;i++)c.s(2,1).run(1000).s(3,1).run(1000);c.is(1,"lost ring,","off and on every second: the first only");
        c=car().assist();for(int i=0;i<4;i++)c.s(2,1).run(1000).s(3,1).run(4000);c.is(2,"lost ring,lost again,lost ring,lost again,","longer spells: 10 s between two rings");
        // no value, the ignition, the start
        c=car().assist();c.cut=true;c.run(30000);c.is(0,"novalue,","cut off");c.cut=false;c.s(1,0).run(5000);c.is(0,"novalue,","and back, waiting");
        c=car().assist();c.s(2,1).run(160);c.cut=true;c.run(200);c.cut=false;c.s(2,0).run(2000);c.is(1,"lost ring,","a gap of a few blocks while waiting");
        c=car().assist();c.s(15,0).run(5000);c.is(0,"state,","a state nobody has seen");
        c=car().s(1,0).run(60000).s(2,0).run(5000).s(4,0).run(5000).s(5,0).run(5000);c.is(0,"","never assisting");
        c=car().s(3,1).run(1200).s(1,1).run(5000);c.is(0,"","only just started, or the app was: under 3 s of assist seen");
        c=car().s(3,0).run(30000).s(1,0).run(5000);c.is(0,"","on but never steering");
        for(String p:new String[]{"ad_kr","js_kr","tm_kr"}){CarModel.use(p);c=car().assist();c.s(1,1).run(5000);c.is(0,"",p+": not read");}CarModel.use("pd_kr");

        // the main thread's half: the option, a sound still playing, the screen off
        check(LaneOff.sound==0&&LaneOff.cleanSound(0)==0&&LaneOff.cleanSound(99)==0&&LaneOff.cleanSound(-1)==0&&LaneOff.cleanSound(6)==0&&LaneOff.cleanSound(10)==0&&LaneOff.cleanSound(15)==0,"off by default, and for a value of no sound");
        for(int k=0;k<=LaneOff.NAMES.length;k++)check(LaneOff.cleanSound(LaneOff.saved(k))==k,"saved and read: "+k);
        // test-1230a, b: any of their five sounds → on with the first new one, off stays off, the volume as it was; also from their 설정 백업, both files
        for(int old=0;old<=5;old++){java.util.Map<String,Object> ui=new java.util.TreeMap<String,Object>();ui.put("lane_off_sound",old);ui.put("lane_off_vol",140);
            java.util.Map<String,java.util.Map<String,Object>> was=new java.util.TreeMap<String,java.util.Map<String,Object>>(),now=new java.util.TreeMap<String,java.util.Map<String,Object>>();was.put(SettingsBackup.PREFS,ui);
            java.util.Map<String,Object> here=new java.util.TreeMap<String,Object>();here.put("lane_off_sound",LaneOff.saved(3));here.put("lane_off_vol",60);now.put(SettingsBackup.PREFS,here);
            java.util.List<java.util.Map<String,Object>> ways=new java.util.ArrayList<java.util.Map<String,Object>>();ways.add(ui);
            ways.add(SettingsBackup.values(SettingsBackup.text(was)).get(SettingsBackup.PREFS));
            ways.add(BackupRecords.imported(SettingsBackup.parseJson(SettingsBackup.toJson("test-1230a","",was)),now).get(SettingsBackup.PREFS));
            for(java.util.Map<String,Object> p:ways)check(LaneOff.cleanSound((Integer)p.get("lane_off_sound"))==(old==0?0:1)&&LaneOff.cleanVol((Integer)p.get("lane_off_vol"))==140,"old sound "+old+", way "+ways.indexOf(p));}
        check(LaneOff.cleanVol(0)==LaneOff.VOL_STEP&&LaneOff.cleanVol(999)==LaneOff.VOL_MAX,"a volume that can be heard: off is the first tile");
        check(!LaneOff.due(1,1000)&&!LaneOff.due(1,1080),"off: silent");LaneOff.sound=2;check(!LaneOff.due(1,1160),"switched on later: the past release stays silent");
        check(LaneOff.due(2,2000)&&LaneOff.due(2,2080),"on: due until it rang");LaneOff.rang("own track, behind");check(!LaneOff.due(2,2160),"rang: once");
        check("rung own track, behind".equals(LaneOff.out())&&LaneOff.out()==null,"said once for the log");
        check(LaneOff.due(3,9000)&&LaneOff.due(3,9000+LaneOff.LATE_MS-1)&&!LaneOff.due(3,9000+LaneOff.LATE_MS),"could not play: given up, never late");
        check(LaneOff.out().equals("not rung: ?"),"and why");check(LaneOff.due(4,20000),"due");LaneOff.no="shift sound";check(!LaneOff.due(4,22000)&&LaneOff.out().equals("not rung: shift sound"),"what was in the way");
        LaneOff.sound=0;check(!LaneOff.due(5,30000)&&LaneOff.out().equals("option off"),"released with the option off");
        c=car().assist();c.t.cruiseSay("rung own track, behind",c.now);{List<String> l=c.t.cruiseLines(c.now,1000000000000L);check(l.size()==1&&l.get(0).contains("| sys 3 toi 1")&&l.get(0).endsWith("| snd rung own track, behind"),"a line in the file: "+l);}
        CarModel.use("ad_kr");c.t.cruiseSay("x",c.now);check(c.t.cruiseLines(c.now,1000000000000L)==null,"none on another car");CarModel.use("pd_kr");

        System.out.println("PASS LaneOffTest "+checks+" checks");
    }
}
