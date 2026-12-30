// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.diagnostics;

import java.io.File;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.*;

/** 멈춤 기록 (StallWatch, ProcLoad) on a made-up clock: a watch that woke late makes no record, a real stall's time is the real one,
 *  logcat is not read while the main thread hangs, the new lines outlive every cut, and /proc files that are missing are left out. */
public final class StallWatchTest {
    static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    /** The main thread answers `block` ms after the question; each sleep of the watch takes `lag` ms more than asked (once: only the first). */
    static final class Sim implements StallWatch.Host {
        long now=1000000,block,lag,answerAt=-1;boolean once;Runnable asked;int stacks;long logAt=-1,done=-1,readyAt;
        final List<String> texts=new ArrayList<String>();final List<Long> at=new ArrayList<Long>(),ids=new ArrayList<Long>();
        Sim(long block,long lag,boolean once){this.block=block;this.lag=lag;this.once=once;}
        public void post(Runnable r){asked=r;answerAt=now+block;if(block==0){asked=null;readyAt=now;r.run();}}
        public long up(){return now;}
        public long boot(){return now-929000;}
        public long wall(){return 1797000000000L+now;}
        public void sleep(long ms){long to=now+ms+lag;if(once)lag=0;if(asked!=null&&answerAt<=to){now=answerAt;Runnable r=asked;asked=null;readyAt=now;r.run();}now=Math.max(now,to);}
        public StackTraceElement[] stack(){stacks++;return new StackTraceElement[]{new StackTraceElement("java.lang.Object","wait",null,-2),new StackTraceElement("com.veloster.vehicle.Fake"+stacks,"m","F.java",stacks)};}
        public List<String> log(){check(asked==null,"logcat only once the main thread answered");logAt=now;
            List<String> l=new ArrayList<String>();for(int i=0;i<200;i++)l.add("12-11 14:03:10.000  4321  4330 I VehicleDash: "+new String(new char[120]).replace('\0','x')+" "+i);return l;}
        public void keep(long wall,String t){texts.add(t);at.add(now);ids.add(wall);}
        public void done(long ms){done=ms;}
    }
    static Sim run(long block,long lag,boolean once,ProcLoad p){Sim s=new Sim(block,lag,once);new StallWatch(s,p).round();return s;}
    static void put(File f,String t)throws Exception{f.getParentFile().mkdirs();Files.write(f.toPath(),t.getBytes("UTF-8"));}
    static String stat(String name,long u,long s,int nice){return "1 ("+name+") S 1 1 0 0 -1 4 0 0 0 0 "+u+" "+s+" 0 0 20 "+nice+" 9 0 100\n";}
    static void proc(File p,int main,int sys,int warm,int idle,int all)throws Exception{
        put(new File(p,"stat"),"cpu  "+(all-idle-5)+" 0 0 "+idle+" 5 0 0 0 0 0\ncpu0 1 1 1 1\n");put(new File(p,"loadavg"),"22.30 9.1 4.0 3/900 77\n");
        put(new File(p,"42/stat"),stat("sh.dashboard",main+warm,0,0));put(new File(p,"42/cmdline"),"com.fake.dash\0");
        put(new File(p,"7/stat"),stat("a) b (c",sys-1,1,-2));put(new File(p,"7/cmdline"),"system_server\0");
        put(new File(p,"self-not-a-number/stat"),"x");
        put(new File(p,"42/task/42/stat"),stat("main",main,0,10));put(new File(p,"42/task/42/comm"),"main\n");put(new File(p,"42/task/42/cgroup"),"2:cpu:/bg_non_interactive\n1:cpuacct:/uid/1\n");
        put(new File(p,"42/task/50/stat"),stat("screen-warm",warm,0,10));put(new File(p,"42/task/50/comm"),"screen-warm\n");put(new File(p,"42/task/50/cgroup"),"2:cpu:/bg_non_interactive\n");
        put(new File(p,"42/task/51/stat"),stat("Binder_1",3,0,0));put(new File(p,"42/task/51/comm"),"Binder_1\n");put(new File(p,"42/task/51/cgroup"),"2:cpu:/apps\n");
    }
    public static void main(String[] a)throws Exception{
        File none=new File("no-such-proc");
        // ---- no stall: nothing kept, however late the watch woke ----
        for(long lag:new long[]{0,5000,60000})for(long block:new long[]{0,30,3900}){Sim s=run(block,lag,false,new ProcLoad(none,42));check(s.texts.isEmpty()&&s.stacks==0&&s.logAt<0&&s.done<0,"block "+block+", watch late "+lag+": no record");}
        check(run(5900,0,false,new ProcLoad(none,42)).texts.isEmpty(),"5.9 s: under the limit");
        // ---- real stalls: the time is the main thread's, and it is on the disk before it ends ----
        for(long block:new long[]{6100,7300,9400,20000})for(long lag:new long[]{0,700}){
            Sim s=run(block,lag,false,new ProcLoad(none,42));String t=s.texts.get(s.texts.size()-1);
            check(s.done==block,"block "+block+" measured "+s.done);
            check(t.startsWith("앱 멈춤 "+block/1000+"s ")&&t.contains(String.format(Locale.US,"main no answer %.1f s, watch late %.1f s, up ",block/1000f,lag/1000f)),t);
            check(s.logAt>=s.readyAt+StallWatch.LOG_MS,"logcat after the answer");
            check(new HashSet<Long>(s.ids).size()==1,"one record, not two");
            if(block>=9400){check(s.texts.size()==2&&s.at.get(0)<s.readyAt&&s.texts.get(0).contains(" so far,")&&!s.texts.get(0).contains("-- log --"),"kept while it hangs");
                check(t.contains("Fake1.m")&&t.contains("-- 1 s later --\n")&&t.contains("Fake2.m"),"two stacks: "+t);}
            check(t.length()<=CarCrash.CHARS&&t.contains("x 199\n"),"bounded, the newest log lines kept: "+t.length());}
        {Sim s=run(8000,20000,true,new ProcLoad(none,42));check(s.done==8000&&s.stacks==0&&s.texts.size()==1&&s.texts.get(0).startsWith("앱 멈춤 8s ")&&s.texts.get(0).contains("watch late 20.0 s")&&s.texts.get(0).contains("over before the watch woke"),"over before the watch woke: the real 8 s, the late apart");}
        check(StallWatch.before(Arrays.asList("12-11 14:03:10.000 a","12-11 14:03:12.000 b","--"),"12-11 14:03:11.000").equals(Arrays.asList("12-11 14:03:10.000 a","--")),"log up to the answer");
        // ---- who had the CPU ----
        File p=Files.createTempDirectory("vn-proc-").toFile();
        try{
            proc(p,100,1000,50,1000,5000);put(new File(p,"42/task/42/schedstat"),"1000000000 2000000000 5\n");
            ProcLoad l=new ProcLoad(p,42);l.ask();l.first(5000);
            proc(p,102,1090,60,1002,5200);put(new File(p,"42/task/42/schedstat"),"2200000000 7900000000 9\n");
            l.second(6000);List<String> o=new ArrayList<String>();l.lines(o);String t=o.toString();
            check(t.contains("main ran 1.2 s, waited for the CPU 5.9 s, nice 10 bg, boot yield on"),t);
            check(t.contains("cpu 99% (io wait 0%), load 22.30; top: system_server 90%, com.fake.dash 12%"),t);
            check(t.contains("threads: screen-warm 10% n10, main 2% n10")&&t.contains("bg group: screen-warm]")&&!t.contains("Binder_1"),t);
            check(ProcLoad.background("4:cpuset:/background\n")&&!ProcLoad.background("4:cpuset:/foreground\n2:cpu:/\n"),"newer Androids' group");
            // a stall's text with all of it: the new lines first, read by the phone's title and the QR as before
            Sim s=new Sim(9400,0,false);StackTraceElement[] deep=new StackTraceElement[60];Arrays.fill(deep,new StackTraceElement("com.veloster.vehicle.VehicleDash","method","VehicleDash.java",1234));
            String r=CarCrash.stall(s.wall(),9400,"test-1230x · pd_kr",o,deep,deep,s.log(),null);
            check(r.length()<=CarCrash.CHARS&&r.indexOf("main ran")<r.indexOf("  at ")&&r.contains("bg group")&&r.contains("-- 1 s later: the same --"),r);
            check(CarCrash.title(r).matches("앱 멈춤 9s \\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d"),CarCrash.title(r));
            check(QrReport.brief(r).startsWith("S9 ")&&QrReport.brief(r).contains("VehicleDash.method:1234"),QrReport.brief(r));
            // the form's 28,000 bytes, with a full log and five records: the newest record's new lines are in
            StringBuilder cars=new StringBuilder(),log=new StringBuilder();for(int i=0;i<5;i++)cars.append(r.replace("load 22.30","load "+i+".00"));for(int i=0;i<3000;i++)log.append("기록 줄 ").append(i).append('\n');
            String rep=Report.text("폰 앱","v","d",null,null,cars.toString(),"앱 기록",log.toString());
            check(Report.bytes(rep)<=Report.MAX_BYTES&&rep.contains("load 4.00")&&rep.contains("main ran 1.2 s"),"in the report: "+Report.bytes(rep));
            // files missing one by one, and all: no throw, what is left still said
            for(String f:new String[]{"42/task/42/schedstat","42/task/42/cgroup","stat","loadavg","7/stat","42/task/50/comm","42/cmdline"}){
                check(new File(p,f).delete(),f);ProcLoad q=new ProcLoad(p,42);q.ask();q.first(0);q.second(1000);q.lines(new ArrayList<String>());}
            put(new File(p,"7/stat"),"garbage");put(new File(p,"stat"),"cpu");put(new File(p,"42/task/42/schedstat"),"x y");
            {ProcLoad q=new ProcLoad(p,42);q.ask();q.first(0);q.second(0);q.lines(new ArrayList<String>());}
            {ProcLoad q=new ProcLoad(none,42);q.ask();q.first(0);q.second(1000);List<String> e=new ArrayList<String>();q.lines(e);check(e.isEmpty(),"no /proc: nothing said "+e);}
        }finally{del(p);}
        // ---- no thread of the car's app in the background group but the boot rush's own (a collection waits for it with the app stopped) ----
        List<String> low=new ArrayList<String>();
        for(String root:new String[]{"shared/src","apps/dashboard/src"})scan(new File(root),low);
        check(low.isEmpty(),"background group threads: "+low);
        System.out.println("PASS StallWatchTest");
    }
    static void scan(File d,List<String> out)throws Exception{
        for(File f:d.listFiles()){if(f.isDirectory()){scan(f,out);continue;}if(!f.getName().endsWith(".java"))continue;
            String n=f.getName();if(n.equals("BootReceiver.java")||n.equals("HscanDataClient.java")||n.equals("FloatService.java")||n.equals("SynthRig.java"))continue;   // the boot yield and its way back; SynthRig bakes in native code, which no collection waits for
            for(String l:new String(Files.readAllBytes(f.toPath()),"UTF-8").split("\n"))if(Pattern.compile("etThreadPriority\\([^)]*BACKGROUND|setPriority\\(Thread\\.MIN|Priority\\(1\\d\\)").matcher(l).find())out.add(n+": "+l.trim());}
    }
    static void del(File f){File[] l=f.listFiles();if(l!=null)for(File c:l)del(c);f.delete();}
}
