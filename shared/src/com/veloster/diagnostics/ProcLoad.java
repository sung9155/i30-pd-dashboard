// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.diagnostics;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Who had the CPU while the main thread hung (StallWatch): the main thread's own run and wait time (schedstat), the busiest
 *  processes, this app's busiest threads and the ones in the background group (Android gives that group about 5 % of a busy
 *  head unit). A file that is not there or not ours to read (newer Androids) leaves its part out, without a word.
 *  Figures are parsed in one buffer: a pile of garbage now would stop the app once more. Plain Java, the watch's thread only. */
final class ProcLoad {
    private static final int TOP=4,NAMES=8;
    private final File proc,self;private final String me;
    private final byte[] buf=new byte[2048];private int n;
    private long run0,wait0,run=-1,wait=-1,at0,ms;private long[] cpu0,cpu;private int nice=Integer.MIN_VALUE;
    private Map<Integer,Long> procs0,threads0,procs,threads;
    private String load="";private List<String> bg=new ArrayList<String>();private final Map<Integer,Integer> nices=new TreeMap<Integer,Integer>();private boolean mainBg,groups;
    /** proc: /proc; pid: this process (its main thread has the same number). */
    ProcLoad(File proc,int pid){this.proc=proc;me=String.valueOf(pid);self=new File(proc,me+"/task");}

    /** Every question: one small file. */
    void ask(){run=wait=-1;cpu0=cpu=null;procs0=threads0=procs=threads=null;nice=Integer.MIN_VALUE;mainBg=groups=false;load="";ms=0;
        long[] s=sched();run0=s==null?-1:s[0];wait0=s==null?0:s[1];}
    void first(long up){at0=up;threads0=ticks(self,false);cpu0=total();procs0=ticks(proc,false);end();}
    /** The same again, about 1 s on, and who is in the background group. */
    void second(long up){
        ms=Math.max(1,up-at0);nices.clear();threads=ticks(self,true);cpu=total();procs=ticks(proc,false);end();
        if(read(new File(proc,"loadavg"))){String l=text();int i=l.indexOf(' ');load=i<0?l:l.substring(0,i);}
        bg=new ArrayList<String>();if(threads==null)return;
        Integer own=nices.get(Integer.valueOf(me));if(own!=null)nice=own;
        for(Integer t:threads.keySet()){if(!read(new File(self,t+"/cgroup")))continue;groups=true;
            if(!background(text()))continue;
            if(me.equals(String.valueOf(t)))mainBg=true;else bg.add(comm(t));}
    }
    /** The main thread's share so far since ask(). */
    void end(){long[] s=sched();if(s!=null&&run0>=0){run=s[0]-run0;wait=s[1]-wait0;}}
    static boolean background(String cgroup){return cgroup.contains("bg_non_interactive")||cgroup.contains(":/background");}

    void lines(List<String> out){
        StringBuilder b=new StringBuilder();
        if(run>=0)b.append(String.format(Locale.US,"main ran %.1f s, waited for the CPU %.1f s",run/1e9,wait/1e9));
        if(nice!=Integer.MIN_VALUE)b.append(b.length()>0?", ":"main ").append("nice ").append(nice).append(groups?mainBg?" bg":" fg":"").append(nice>=10?", boot yield on":", boot yield off");
        add(out,b);
        if(cpu0!=null&&cpu!=null&&cpu[0]>cpu0[0]){float t=cpu[0]-cpu0[0];b.append(String.format(Locale.US,"cpu %.0f%% (io wait %.0f%%)",100-(cpu[1]-cpu0[1]+cpu[2]-cpu0[2])*100/t,(cpu[2]-cpu0[2])*100/t));}
        if(load.length()>0)b.append(b.length()>0?", ":"").append("load ").append(load);
        top(b,procs0,procs,false);add(out,b);
        top(b,threads0,threads,true);add(out,b);
        if(!bg.isEmpty()){b.append("bg group: ");for(int i=0;i<bg.size()&&i<NAMES;i++)b.append(i>0?", ":"").append(bg.get(i));if(bg.size()>NAMES)b.append(" +").append(bg.size()-NAMES);add(out,b);}
    }
    private static void add(List<String> out,StringBuilder b){if(b.length()>0)out.add(b.length()>240?b.substring(0,240):b.toString());b.setLength(0);}
    /** The busiest of the two samples, % of one core. */
    private void top(StringBuilder b,Map<Integer,Long> was,Map<Integer,Long> now,boolean thread){
        if(was==null||now==null)return;
        List<long[]> l=new ArrayList<long[]>();
        for(Map.Entry<Integer,Long> e:now.entrySet()){Long w=was.get(e.getKey());long d=e.getValue()-(w==null?e.getValue():w);if(d>0)l.add(new long[]{d,e.getKey()});}
        java.util.Collections.sort(l,new java.util.Comparator<long[]>(){public int compare(long[] x,long[] y){return x[0]>y[0]?-1:x[0]<y[0]?1:0;}});
        for(int i=0;i<l.size()&&i<TOP;i++){int id=(int)l.get(i)[1];
            b.append(i>0?", ":thread?"threads: ":b.length()>0?"; top: ":"top: ").append(thread?comm(id):name(id)).append(' ').append(l.get(i)[0]*1000/ms).append('%');   // a tick is 10 ms: ticks x 10 / ms x 100
            Integer k=thread?nices.get(id):null;if(k!=null&&k!=0)b.append(" n").append(k);}
    }
    private String name(int pid){
        if(read(new File(proc,pid+"/cmdline"))&&n>0){int e=0;while(e<n&&buf[e]>' ')e++;if(e>0){String s=new String(buf,0,e);return s.substring(s.lastIndexOf('/')+1);}}
        return read(new File(proc,pid+"/comm"))?text().trim():String.valueOf(pid);
    }
    private String comm(int tid){return read(new File(self,tid+"/comm"))?text().trim():String.valueOf(tid);}
    private String text(){return new String(buf,0,n);}
    private long[] sched(){
        if(!read(new File(self,me+"/schedstat")))return null;
        long a=num(0);if(a<0)return null;int i=0;while(i<n&&buf[i]!=' ')i++;long b=num(i+1);return b<0?null:new long[]{a,b};
    }
    /** /proc/stat's first line: {all, idle, io wait} ticks of every core. */
    private long[] total(){
        if(!read(new File(proc,"stat"))||n<5||buf[0]!='c')return null;
        long all=0,idle=0,io=0;int i=0;
        for(int f=0;f<8;f++){while(i<n&&buf[i]!=' ')i++;while(i<n&&buf[i]==' ')i++;long v=num(i);if(v<0)break;all+=v;if(f==3)idle=v;if(f==4)io=v;}
        return new long[]{all,idle,io};
    }
    /** CPU ticks of every process (/proc) or thread (/proc/PID/task). */
    private Map<Integer,Long> ticks(File dir,boolean nice){
        String[] l=null;try{l=dir.list();}catch(RuntimeException e){/* not ours to read */}if(l==null)return null;
        Map<Integer,Long> o=new TreeMap<Integer,Long>();
        for(String s:l){char c=s.charAt(0);if(c<'0'||c>'9'||!read(new File(dir,s+"/stat")))continue;
            int i=n-1;while(i>=0&&buf[i]!=')')i--;if(i<0)continue;   // the name may hold blanks and brackets
            i+=2;long t=0;int k=0;boolean ok=true;
            for(int f=3;f<=19&&ok;f++){if(f==14||f==15){long v=num(i);ok=v>=0;t+=v;}else if(f==19){boolean m=i<n&&buf[i]=='-';k=(int)num(m?i+1:i);if(m)k=-k;}
                while(i<n&&buf[i]!=' ')i++;i++;}
            if(!ok)continue;
            try{Integer id=Integer.valueOf(s);o.put(id,t);if(nice)nices.put(id,k);}catch(NumberFormatException e){/* not a process */}}
        return o;
    }
    private long num(int i){long v=0;int s=i;while(i<n&&buf[i]>='0'&&buf[i]<='9')v=v*10+buf[i++]-'0';return i==s?-1:v;}
    private boolean read(File f){
        n=0;FileInputStream in=null;
        try{in=new FileInputStream(f);for(int k;n<buf.length&&(k=in.read(buf,n,buf.length-n))>0;)n+=k;return n>0;}
        catch(java.io.IOException e){return false;}catch(RuntimeException e){return false;}
        finally{if(in!=null)try{in.close();}catch(java.io.IOException e){/* read */}}
    }
}
