// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

/** 스마트 크루즈 작동 · 차로 인식 (CruiseLane) through the PD's own way in (Telemetry.hscanPd), with made-up frames only. */
public final class CruiseLaneTest {
    static int checks;
    static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
    /** The {"lane"} lines a phone gets that connects now, joined; null none. */
    static String sent(final long now)throws Exception{
        final java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();CarOutlet.open=true;
        Thread c=new Thread(){public void run(){try{CarOutlet.stream(out);}catch(java.io.IOException e){throw new RuntimeException(e);}}};c.start();Thread.sleep(250);CarOutlet.open=false;c.join(2000);
        String r=null;for(String l:out.toString("UTF-8").split("\n"))if(l.startsWith("{\"lane\":"))r=(r==null?"":r+",")+l.substring(8,l.length()-1);return r;}
    static final int NONE=CruiseLane.NONE,OFF=CruiseLane.OFF,ON=CruiseLane.ON;

    static byte[] set(byte[] b,int from,int n,int v){for(int i=0;i<n;i++)if((v>>i&1)!=0)b[from+i>>3]|=1<<(from+i&7);else b[from+i>>3]&=~(1<<(from+i&7));return b;}
    static byte[] scc(int mode,int count){return set(set(set(new byte[8],13,2,mode),24,11,0x3ff),56,4,count);}
    static byte[] lane(int sys,int toi,int count){return set(set(set(set(new byte[8],2,4,sys),27,1,toi),16,11,1024),36,4,count);}
    static byte[] ems(int act,int brake){return set(set(new byte[8],30,1,act),32,2,brake);}
    static byte[] tcs(int req){return set(set(new byte[8],54,1,req),52,1,1);}

    /** A car sending blocks 80 ms apart: its values can be stopped, frozen or emptied. */
    static final class Car{
        final Telemetry t=new Telemetry();long now=100000;int count,mode,act,req,sys=1,toi,brake=1;boolean frozen,empty,cut;
        void block(){
            now+=80;if(!frozen)count=count+5&15;
            if(!cut){t.hscanPd(0xc7,0x09,ems(act,brake),now);t.hscanPd(0xc7,0x15,empty?new byte[8]:lane(sys,toi,count),now);
                t.hscanPd(0xc7,0x1a,empty?new byte[8]:scc(mode,count),now);t.hscanPd(0xc7,0x1b,empty?new byte[8]:tcs(req),now);}
            t.cruiseTick(now+5);
        }
        Car run(long ms){for(long end=now+ms;now<end;)block();return this;}
        void cruise(int on){mode=act=req=on;}
        int c(){return t.cruise(now+5);}int l(){return t.lane(now+5);}
        List<String> said(){return t.cruiseLines(now,1000000000000L);}
    }

    public static void main(String[] a)throws Exception{
        // on and off
        Car c=new Car();check(c.c()==NONE&&c.l()==NONE,"nothing yet");
        c.block();check(c.c()==NONE&&c.l()==NONE,"one frame does not show a moving counter");
        c.run(400);check(c.c()==OFF&&c.l()==CruiseLane.WAIT,"alive, off");
        c.cruise(1);c.run(400);check(c.c()==ON,"working");c.cruise(0);c.run(400);check(c.c()==OFF,"off again");
        // the engine's and the brakes' bits come a little later, or stay apart
        c.mode=1;c.run(400);check(c.c()==ON,"a short lag is no doubt");c.run(1200);check(c.c()==NONE,"apart for long: no value");
        c.act=1;c.run(200);check(c.c()==ON,"one of them agrees");c.req=1;c.run(200);check(c.c()==ON,"both agree");
        c.mode=0;c.run(1600);check(c.c()==NONE,"off against both: no value");c.cruise(0);c.run(200);check(c.c()==OFF,"back");
        // the driver's override and a fault are not settled
        for(int m=2;m<4;m++){c.cruise(1);c.mode=m;c.run(400);check(c.c()==NONE,"mode "+m+" is not shown");}
        // the lane states
        int[][] want={{0,0,NONE},{1,0,CruiseLane.WAIT},{2,0,CruiseLane.LOST},{3,0,CruiseLane.BOTH},{3,1,CruiseLane.ASSIST},{4,0,CruiseLane.BOTH},{4,1,CruiseLane.ASSIST},
            {5,0,NONE},{6,0,NONE},{5,1,NONE},{7,0,NONE},{15,1,NONE}};
        for(int[] w:want){c.sys=w[0];c.toi=w[1];c.run(160);check(c.l()==w[2],"state "+w[0]+" assist "+w[1]+" -> "+c.l());}
        // all zero: a car without the units, at once
        c=new Car();c.cruise(1);c.sys=3;c.run(400);check(c.c()==ON&&c.l()==CruiseLane.BOTH,"alive");c.empty=true;c.block();check(c.c()==NONE&&c.l()==NONE,"all zero");
        Car none=new Car();none.empty=true;none.run(5000);check(none.c()==NONE&&none.l()==NONE,"always zero: never off, never waiting");
        // the counter stands still
        c.empty=false;c.run(400);check(c.c()==ON,"alive again");c.frozen=true;c.run(2000);check(c.c()==ON,"a short stand");c.run(1000);check(c.c()==NONE&&c.l()==NONE,"the counter stands still");
        c.frozen=false;c.run(400);check(c.c()==ON&&c.l()==CruiseLane.BOTH,"moving again");
        // no frames
        c.cut=true;c.run(2000);check(c.c()==ON,"a short gap");c.run(1000);check(c.c()==NONE&&c.l()==NONE,"cut off");
        c.cut=false;c.run(400);check(c.c()==ON,"back after the cut");
        // the engine hands both on
        CarEngine.CarState s=CarEngine.tick(c.t,c.now+5,0);check(s.cruise==ON&&s.lane==CruiseLane.BOTH,"CarState has them");
        check(CarEngine.judge(s.samples,s.profile,0,c.now).cruise==NONE,"judged from samples alone: none");
        // short frames
        c.t.hscanPd(0xc7,0x15,new byte[7],c.now);c.t.hscanPd(0xc7,0x1a,new byte[3],c.now);c.t.hscanPd(0xc7,0x02,new byte[2],c.now);check(c.c()==ON,"a frame of another length is left");

        // another car: nothing, from the same frames
        for(String p:new String[]{"ad_kr","js_kr","lffl_kr","adpe_kr","ig_kr","os_kr","os19_kr","tlfl_kr","qx_kr","tm_kr","ig19_kr","vf_kr","vfsd_kr","nc18_kr","lfflhev_kr","lfflphev_kr","aehev_kr","aephev_kr","ighev_kr","ighev19_kr","jsn_kr","xx_kr"}){
            CarModel.use(p);check(c.c()==NONE&&c.l()==NONE,p+": the PD's last values do not stay");
            Car o=new Car();o.cruise(1);o.sys=3;o.run(800);check(o.c()==NONE&&o.l()==NONE&&o.said()==null,p+": no value, no line");}
        CarModel.use("pd_kr");

        // the log: a line a change
        c=new Car();c.run(1000);List<String> l=c.said();check(l!=null&&l.size()==2&&l.get(0).contains("scc=- lane=-")&&l.get(1).contains("scc=off lane=wait"),"the start: "+l);
        c.run(5000);check(c.said()==null,"nothing changed, nothing said");
        c.t.hscanPd(0xc7,0x02,new byte[]{10,0,0,0},c.now+20);c.t.hscanPd(0xc7,0x02,new byte[]{0,0,0,0},c.now+60);c.cruise(1);c.brake=2;c.sys=5;c.run(400);l=c.said();
        check(l.size()==3&&l.get(0).contains("btn 2 main 1")&&l.get(1).contains("btn 0 main 0")&&l.get(2).contains("scc=on lane=- | mode 1")&&l.get(2).contains("sys 5")&&l.get(2).contains("act 1 req 1")&&l.get(2).contains("brake 2 | turn 0/0 | opt"),
            "a button, then one block in one line: "+l);
        c.cut=true;c.run(4000);l=c.said();check(l.size()==1&&l.get(0).contains("scc=- lane=-"),"cut off, said once: "+l);
        c.cut=false;c.run(400);c.said();
        for(int i=0;i<40;i++){c.t.hscanPd(0xc7,0x01,set(new byte[8],19,1,i/5%2),c.now+1);c.block();}   // a lamp going on and off
        l=c.said();check(l.size()==1&&l.get(0).contains("| turn 1/0 |"),"the blinking is one line: "+l);for(int i=0;i<30;i++){c.t.hscanPd(0xc7,0x01,new byte[8],c.now+1);c.block();}l=c.said();check(l.size()==1&&l.get(0).contains("| turn 0/0 |"),"and its end: "+l);
        String stamp=l.get(0).substring(0,18);check(stamp.matches("\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d\\d\\d"),"its time: "+stamp);
        for(int i=0;i<3000;i++){c.brake=1+i%2;c.block();}l=c.said();check(l.size()==CruiseLane.MAX_LINES,"no writer: the last "+l.size());

        // the file and its limit
        File dir=new File(Files.createTempDirectory("cruise").toFile(),"i30dashboard");
        for(int i=0;i<30;i++)CruiseLane.write(dir,Arrays.asList("line "+i),50);
        File f=new File(dir,CruiseLane.FILE),old=new File(dir,CruiseLane.OLD);
        check(f.length()<=60&&old.length()<=60&&old.length()>50&&dir.list().length==2,"two files, each a line past the limit at most: "+f.length()+" "+old.length());
        check(new String(Files.readAllBytes(f.toPath()),"UTF-8").endsWith("line 29\n"),"the last line is there");
        // what the screens may draw (CruiseLane.marks), from every pair of values
        for(int cr=-1;cr<2;cr++)for(int ln=-1;ln<5;ln++){int k=CruiseLane.marks(cr,ln);
            check((k&CruiseLane.CRUISING)!=0==(cr==ON)&&(k&CruiseLane.BOTH_SIDES)!=0==(ln==CruiseLane.BOTH)&&(k&CruiseLane.STEERING)!=0==(ln==CruiseLane.ASSIST),"marks "+cr+" "+ln);
            check((k&CruiseLane.SHOW)==0==(cr!=ON&&ln!=CruiseLane.BOTH&&ln!=CruiseLane.ASSIST),"nothing to show "+cr+" "+ln);}
        // told from outside (the phone, TEST cruise): only until then
        Telemetry t=new Telemetry();t.cruiseTold(CruiseLane.CRUISING|CruiseLane.STEERING,5000);
        check(t.cruiseOn(4999)&&t.laneBoth(4999)&&t.laneAssist(4999)&&!t.cruiseOn(5000)&&!t.laneBoth(5000),"told, then let go");
        t.cruiseTold(CruiseLane.BOTH_SIDES,9000);check(!t.cruiseOn(6000)&&t.laneBoth(6000)&&!t.laneAssist(6000),"both sides alone");
        t.cruiseTold(0,9000);check(!t.cruiseOn(6000)&&!t.laneBoth(6000),"0: nothing");
        // to the phone (CarOutlet.lane): when it changes, again every 2 s while there is something, never from a car without it
        CarOutlet.lane(0,1000);CarOutlet.lane(CruiseLane.DOTTED,1100);check(sent(2000)==null,"nothing ever shown: no line");
        CarOutlet.lane(9,3000);CarOutlet.lane(1,3500);check("1".equals(sent(4000)),"the bits without the dotted one, a phone that comes later gets them");
        CarOutlet.lane(0,5000);check(sent(6000)==null,"over before the phone came: no line");
        System.out.println("PASS "+checks+" cruise and lane checks");
    }
}
