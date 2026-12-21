import com.veloster.vehicle.ObdSchedule;
import com.veloster.vehicle.Telemetry;

public final class ObdScheduleTest {
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    /** ms to the first answer of E001 / 3C / 46 / 2F after a start, and the requests in 300 s. */
    static long[] startFirst(boolean show){
        ObdSchedule c=ObdSchedule.standard();if(show)ObdSchedule.show(ObdSchedule.missing(null));
        int[] keys={Telemetry.DID_E001,0x3c,0x46,0x2f};long[] r={-1,-1,-1,-1,0};long t=0;
        while(t<300000){ObdSchedule.Poll p=c.next(t);if(p==null){long w=c.untilNext(t);t+=w<0?1000:Math.min(w,500);continue;}
            boolean ok=!(p.dropAfter()>0&&p.ecu==0x27&&p.key!=Telemetry.DID_E001&&p.key!=0x0b);   // the diesel ones: refused or silent
            long sent=t;t+=ok?(p.req[0]==1?80:150):(p.req[0]==1?300:1200);t+=ObdSchedule.gapAfter(ok?(p.req[0]==1?4:40):0);r[4]++;
            for(int i=0;i<4;i++)if(ok&&p.key==keys[i]&&r[i]<0)r[i]=t;
            c.done(p,sent,t,ok,ok||p.req[0]==1?0:0x31);}
        return r;
    }
    public static void main(String[] args){
        long[] before=startFirst(false),after=startFirst(true);   // first: no 대기 단 shown yet (wantGears below holds 3 s)
        ObdSchedule s=ObdSchedule.standard();
        // 2026-12-05: the engine restarted under a live app and nothing answered again; SILENT_MAX silent requests ask for a re-register
        {ObdSchedule z=ObdSchedule.standard();boolean fired=false;
         for(int i=1;i<ObdSchedule.SILENT_MAX;i++)fired|=z.silent(false);
         check(!fired&&!z.silent(true),"a reply resets the silence");
         for(int i=1;i<ObdSchedule.SILENT_MAX;i++)check(!z.silent(false),"not yet "+i);
         check(z.silent(false),"SILENT_MAX in a row: register again");check(!z.silent(false),"then counted afresh");}
        // 2026-12-11 (and 12-05, 12-07): ACC off 24 s and on again, the micom's 0x2F status packet 1 s before ACCON, then no reply
        // for the rest of the drive. Nothing is asked while ACC is off, nor for 5 s after ACCON or that packet; a plain start waits not.
        {ObdSchedule.AccHold h=new ObdSchedule.AccHold();long R=ObdSchedule.AccHold.RESUME_MS;
         check(!h.hold(0),"unknown ACC: asks as before");
         h.acc(0,0,true);check(!h.hold(0),"app started with ACC on: asks at once");
         h.micomStatus(10);check(!h.hold(10),"the status packet at a plain engine start (no ACC off seen): no wait");
         h.acc(6,1000,false);check(h.hold(1000)&&h.hold(30000),"DELAYMODE: paused");
         h.micomStatus(24000);check(h.hold(24500),"the status packet while off: still paused");
         h.acc(0,25000,false);check(h.hold(25000)&&h.hold(25000+R-1)&&!h.hold(25000+R),"ACCON again: 5 s, then asks");
         h.micomStatus(40000);check(h.hold(40000+R-1)&&!h.hold(40000+R),"a later status packet once an ACC off was seen: 5 s");
         ObdSchedule.AccHold f=new ObdSchedule.AccHold();f.acc(6,0,true);check(f.hold(0),"app started in DELAYMODE: paused");
         f.acc(0,100,false);check(f.hold(100)&&!f.hold(100+R),"then ACCON: 5 s");}
        check(s.perSecond()<=ObdSchedule.BUDGET,"the live table fits the request budget ("+s.perSecond()+"/s)");
        {ObdSchedule.Poll f=null;for(ObdSchedule.Poll p:s.polls())if(p.key==Telemetry.DID_TCU_LIFE_F)f=p;check(f!=null&&f.every==120000&&f.req[2]==(byte)0xA9,"22 01A9 (candidate F) every 2 min");}
        for(ObdSchedule.Poll p:s.polls())check(p.every>=1000,"nothing is asked more than once a second");
        check(ObdSchedule.gapAfter(5)==ObdSchedule.GAP_MS&&ObdSchedule.gapAfter(37)>ObdSchedule.GAP_MS
            &&ObdSchedule.gapAfter(104)>ObdSchedule.gapAfter(37),"a longer reply waits longer");

        // 2026-12-05: a petrol asks 0B every 10 s and 00 once a minute (a diesel as before), and never more requests than before
        {ObdSchedule pe=ObdSchedule.standard(),di=ObdSchedule.standard();di.diesel=true;
         ObdSchedule.Poll b=null,z=null;for(ObdSchedule.Poll p:pe.polls()){if(p.key==0x0b)b=p;if(p.key==0x00&&p.req[0]==1)z=p;}
         check(pe.period(b)==10000&&di.period(b)==2000&&pe.period(z)==60000&&di.period(z)==10000,"0B / 00 periods: petrol 10 s / 60 s, diesel 2 s / 10 s");
         check(pe.perSecond()<di.perSecond(),"a petrol asks less ("+pe.perSecond()+" < "+di.perSecond()+")");
         // all due at once: load 43 and the clutch 01A4 go first, whatever their due time
         ObdSchedule.Poll first=pe.next(0);pe.done(first,0,true);ObdSchedule.Poll second=pe.next(0);
         check((first.key==0x43||first.key==Telemetry.DID_CLUTCH)&&(second.key==0x43||second.key==Telemetry.DID_CLUTCH)&&first!=second,"43 and 01A4 first ("+first.key+","+second.key+")");
         // the car's pace (2026-12-05: one request at a time, each waits its reply; mode 01 ~80 ms, mode 22 ~150 ms, then gapAfter):
         // 43 and 01A4 about every second (were 1.33 s), the slow ones still asked, about 3 requests a second as before
         ObdSchedule car=ObdSchedule.standard();int n43=0,nCl=0,nE001=0,n0b=0,tot=0;long t=0;
         while(t<300000){ObdSchedule.Poll p=car.next(t);if(p==null){long w=car.untilNext(t);t+=w<0?1000:Math.min(w,500);continue;}
             long sent=t;t+=(p.req[0]==1?80:150)+ObdSchedule.gapAfter(p.req[0]==1?4:40);tot++;
             if(p.key==0x43)n43++;if(p.key==Telemetry.DID_CLUTCH)nCl++;if(p.key==Telemetry.DID_E001)nE001++;if(p.key==0x0b)n0b++;
             boolean ok=!(p.dropAfter()>0&&p.ecu==0x27&&p.key!=Telemetry.DID_E001&&p.key!=0x0b&&p.key!=Telemetry.DID_DPF2);car.done(p,sent,t,ok);}
         check(n43>=270&&nCl>=270,"43 / 01A4 near once a second ("+n43+", "+nCl+" in 300 s)");
         check(nE001>=50&&n0b>=25&&n0b<=31,"the slow ones go on (E001 "+nE001+", 0B "+n0b+")");
         check(tot<=300*3.2,"about 3 requests a second, as the car did before ("+tot/300.0+")");}
        ObdSchedule.Poll fast=new ObdSchedule.Poll(0x27,new byte[]{1,0x43},0x43,1000,0);
        ObdSchedule.Poll slow=new ObdSchedule.Poll(0x27,new byte[]{1,0x46},0x46,30000,0);
        ObdSchedule.Poll dct=new ObdSchedule.Poll(0x26,new byte[]{0x22,1,(byte)0xA4},Telemetry.DID_CLUTCH,2000,3);
        ObdSchedule t=new ObdSchedule(fast,slow,dct);
        long now=0;int nf=0,ns=0;
        // two minutes at the budget: fast every second, slow every 30 s, nothing starves
        for(;now<120000;now+=ObdSchedule.GAP_MS){
            ObdSchedule.Poll p=t.next(now);if(p==null)continue;
            if(p==fast)nf++;if(p==slow)ns++;
            t.done(p,now,p!=dct);   // the TCU never answers here (a 6MT)
        }
        check(nf>=110&&nf<=121,"fast value about once a second ("+nf+")");
        check(ns==4,"slow value every 30 s ("+ns+")");
        check(!dct.active()&&dct.misses()>=3,"three misses in a row drop a request (then a retry a minute on)");
        check(t.untilNext(now)>=0,"the others stay scheduled");

        // a late request is sent once, then waits a full period (no catch-up burst)
        ObdSchedule.Poll q=new ObdSchedule.Poll(0x27,new byte[]{1,0x3c},0x3c,5000,0);ObdSchedule u=new ObdSchedule(q);
        check(u.next(0)==q,"due at start");u.done(q,60000,true);
        check(u.next(60000)==null&&u.untilNext(60000)==5000,"next one a period after the late answer");
        ObdSchedule.Poll r=new ObdSchedule.Poll(0x26,new byte[]{0x22,1,(byte)0xA4},1,2000,3);ObdSchedule v=new ObdSchedule(r);
        v.done(r,0,false);v.done(r,2000,false);v.done(r,4000,true);check(r.active()&&r.misses()==0,"an answer resets the miss count");
        r.bad="7F 22 31";v.done(r,6000,false);v.done(r,8000,false);v.done(r,10000,false);
        check(v.summary(10000).equals("01A4 1/6 7F 22 31 retry 6s"),"summary: answered/sent, last bad reply; refused after answering: tried again ("+v.summary(10000)+")");
        check(r.retrying()&&v.next(15999)==null&&v.next(16000)==r,"a refusal after an answer (another tester's reply taken for ours): asked again three periods later");
        {ObdSchedule.Poll sl=new ObdSchedule.Poll(0x26,new byte[]{0x22,1,(byte)0xA5},2,30000,3);ObdSchedule w=new ObdSchedule(sl);   // a 30 s request that answered, then missed three times
         w.done(sl,0,true);w.done(sl,30000,false);w.done(sl,40000,false);w.done(sl,50000,false);
         check(sl.retrying()&&w.untilNext(50000)<=ObdSchedule.RETRY_MS,"a slow request that answered before waits no longer than one that never did ("+w.untilNext(50000)+")");}
        {ObdSchedule.Poll n=new ObdSchedule.Poll(0x27,new byte[]{0x22,(byte)0xED,0x03},0xED03,2000,3);ObdSchedule z=new ObdSchedule(n);
         n.bad="7F 22 31";z.done(n,0,false);z.done(n,2000,false);z.done(n,4000,false);
         check(!n.active()&&n.retrying()&&z.next(5000)==null&&z.next(64000)==n&&z.summary(5000).endsWith("7F 22 31 retry 59s"),"refused and never answered: still tried again a minute on, not off for the drive ("+z.summary(5000)+")");}
        // a Bluelink remote start (11-27 07:35, boot mode SMS_MESSAGE): another tester's 7F taken for ours from the first request,
        // so E001 (oil) and 01A4 (clutch) never answered and went off for the whole drive. Now: refused, then a minute on it answers
        {ObdSchedule.Poll e=new ObdSchedule.Poll(0x27,new byte[]{0x22,(byte)0xE0,0x01},Telemetry.DID_E001,5000,3);ObdSchedule rs=new ObdSchedule(e);long t0=0;
         e.bad="7F 22 31";for(int i=0;i<3;i++){check(rs.next(t0)==e,"remote start: asked at "+t0);rs.done(e,t0,false);t0+=5000;}
         check(!e.active()&&rs.untilNext(10000)==ObdSchedule.RETRY_MS,"remote start: dropped, retry a minute on");
         t0=10000;for(int i=0;i<5;i++){long rest=i==0?ObdSchedule.RETRY_MS:ObdSchedule.RETRY_MAX_MS;t0+=rest;
             check(rs.next(t0-1)==null&&rs.next(t0)==e,"still refused, retry "+(i+1)+" "+rest/1000+" s later");rs.done(e,t0,false);}
         t0+=ObdSchedule.RETRY_MAX_MS;rs.done(e,t0,true);check(e.active()&&rs.untilNext(t0)==5000&&rs.summary(0).startsWith("E001 1/"),"answers once the car settles: back to its period ("+rs.summary(0)+")");}
        // 2026-12-06 (owner): never answered (a petrol's ED03, 12-05 0/26): rests 60 s, then 2 min at most, never off;
        // a HUD pulled out mid-drive: the first answer brings it back to its period at once
        {ObdSchedule.Poll d=new ObdSchedule.Poll(0x27,new byte[]{0x22,(byte)0xED,0x03},0xED03,2000,3);ObdSchedule ds=new ObdSchedule(d);long dt=0;
         d.bad="none";for(int i=0;i<3;i++){ds.done(d,dt,false);dt+=2000;}dt-=2000;
         long[] want={60000,120000,120000,120000};
         for(long w2:want){check(ds.untilNext(dt)==w2,"never answered: rests "+w2/1000+" s ("+ds.untilNext(dt)+")");dt+=w2;check(ds.next(dt)==d,"asked again");ds.done(d,dt,false);}
         check(ds.summary(dt+30000).endsWith("none retry 90s"),"status shows the rest left ("+ds.summary(dt+30000)+")");
         dt+=ObdSchedule.RETRY_MAX_MS;ds.done(d,dt,true);check(d.active()&&ds.untilNext(dt)==2000&&!ds.summary(dt).contains("retry"),"answered: back to every 2 s at once");}
        // 2026-12-06 (owner): our petrol refuses ED03 / ED1D (7F 22 31) and 2103 (7F 21 11) whatever is plugged in: after the three that
        // drop it and the retry a minute on, not asked again this run; silence, busy, pending and a refusal after an answer never do this
        {byte[] ed03={0x22,(byte)0xED,0x03},kwp={0x21,0x03};
         check(ObdSchedule.refusedNrc(new byte[]{0x7f,0x22,0x31},ed03)==0x31&&ObdSchedule.refusedNrc(new byte[]{0x7f,0x21,0x11},kwp)==0x11
             &&ObdSchedule.refusedNrc(new byte[]{0x7f,0x22,0x12},ed03)==0x12,"11 / 12 / 31 mean unsupported");
         check(ObdSchedule.refusedNrc(new byte[]{0x7f,0x22,0x78},ed03)==0&&ObdSchedule.refusedNrc(new byte[]{0x7f,0x22,0x21},ed03)==0
             &&ObdSchedule.refusedNrc(new byte[]{0x7f,0x21,0x31},ed03)==0&&ObdSchedule.refusedNrc(null,ed03)==0
             &&ObdSchedule.refusedNrc(new byte[]{0x62,(byte)0xED,0x03,1},ed03)==0,"pending, busy, another service's 7F, none, a positive: passing");
         ObdSchedule.Poll un=new ObdSchedule.Poll(0x27,ed03,0xED03,2000,3);ObdSchedule uns=new ObdSchedule(un);long unt=0;un.bad="7F 22 31";
         for(int i=0;i<3;i++){uns.done(un,unt,unt,false,0x31);unt+=2000;}unt-=2000;
         check(un.retrying()&&un.unsupported==0&&uns.untilNext(unt)==ObdSchedule.RETRY_MS,"three refusals: rests a minute first (a foreign 7F at a remote start must last that long)");
         unt+=ObdSchedule.RETRY_MS;check(uns.next(unt)==un,"asked once more");uns.done(un,unt,unt,false,0x31);
         check(un.unsupported==0x31&&!un.active()&&!un.retrying()&&uns.next(unt+3600000)==null&&uns.untilNext(unt)==-1,"refused again: not asked for the rest of the run");
         check(uns.summary(unt).equals("ED03 0/4 7F 22 31 unsupported 31"),"status: unsupported 31 ("+uns.summary(unt)+")");
         check(new ObdSchedule(new ObdSchedule.Poll(0x27,ed03,0xED03,2000,3)).polls()[0].active(),"a new run (next start) asks again");
         ObdSchedule.Poll b=new ObdSchedule.Poll(0x27,ed03,0xED03,2000,3);ObdSchedule bs=new ObdSchedule(b);
         for(int i=0;i<20;i++)bs.done(b,i*60000L,i*60000L,false,i%2==0?0x31:0);
         check(b.unsupported==0&&b.retrying(),"refusals broken by silence / busy: not in a row, keeps retrying");
         ObdSchedule.Poll a=new ObdSchedule.Poll(0x26,new byte[]{0x22,1,(byte)0xA4},Telemetry.DID_CLUTCH,1000,3);ObdSchedule as=new ObdSchedule(a);
         as.done(a,0,0,true,0);for(int i=1;i<20;i++)as.done(a,i*60000L,i*60000L,false,0x31);
         check(a.unsupported==0&&a.retrying(),"answered before: a 7F is another tester's (the Pi sweep 11-27), keeps retrying");
         ObdSchedule.Poll o=new ObdSchedule.Poll(0x27,new byte[]{0x22,(byte)0xE0,0x01},Telemetry.DID_E001,5000,3);ObdSchedule os=new ObdSchedule(o);
         long ot=1000000;ObdSchedule.otherTesterAt=ot;for(int i=0;i<10;i++)os.done(o,ot+i,ot+i,false,0x31);ObdSchedule.otherTesterAt=Long.MIN_VALUE/2;
         check(o.unsupported==0&&o.retrying(),"another tester heard: its 7F may be taken for ours, keeps retrying");}
        // timeouts alone (a DAG3 holding the engine) drop it to a retry a minute on; an answer brings it back
        ObdSchedule.Poll w=new ObdSchedule.Poll(0x27,new byte[]{0x22,(byte)0xED,0x03},2,2000,3);ObdSchedule x=new ObdSchedule(w);
        w.bad="none";x.done(w,0,false);x.done(w,2000,false);x.done(w,4000,false);
        check(!w.active()&&w.retrying()&&x.next(5000)==null&&x.next(64000)==w&&x.summary(5000).endsWith("none retry 59s"),"timeouts: tried again a minute later ("+x.summary(5000)+")");
        x.done(w,64000,true);check(w.active()&&x.untilNext(64000)==2000,"an answer brings it back");
        x.skip(w,70000);check(w.misses()==0&&x.untilNext(70000)==2000,"skipped while another tester asks: no miss");
        // a slow value (fuel level, 30 s): a miss is asked again in 5 s, an answer goes back to 30 s; never answered: 10 quick tries
        ObdSchedule.Poll fuelP=new ObdSchedule.Poll(0x27,new byte[]{1,0x2f},0x2f,30000,0);ObdSchedule fuelS=new ObdSchedule(fuelP);
        fuelS.done(fuelP,0,true);check(fuelS.untilNext(0)==30000,"answered: next in 30 s");
        fuelS.done(fuelP,30000,false);check(fuelS.untilNext(30000)==5000,"missed: next in 5 s");
        fuelS.done(fuelP,35000,false);check(fuelS.untilNext(35000)==5000,"still missing: 5 s again");
        fuelS.done(fuelP,40000,true);check(fuelS.untilNext(40000)==30000,"answered: back to 30 s");
        ObdSchedule.Poll fuelNever=new ObdSchedule.Poll(0x27,new byte[]{1,0x2f},0x2f,30000,0);ObdSchedule fuelNS=new ObdSchedule(fuelNever);long fuelT=0;
        for(int i=0;i<10;i++){fuelNS.done(fuelNever,fuelT,false);check(fuelNS.untilNext(fuelT)==5000,"never answered, try "+(i+1)+": 5 s");fuelT+=5000;}
        fuelNS.done(fuelNever,fuelT,false);check(fuelNS.untilNext(fuelT)==30000,"never answered after 10 quick tries: back to 30 s");
        ObdSchedule.Poll loadP=new ObdSchedule.Poll(0x27,new byte[]{1,0x43},0x43,1000,0);ObdSchedule loadS=new ObdSchedule(loadP);
        loadS.done(loadP,0,false);check(loadS.untilNext(0)==1000,"a fast value keeps its period on a miss");
        // a request that answered before (the TCU's clutch block) and then misses three: asked again in 3 s, so its values never go stale
        ObdSchedule.Poll tc=new ObdSchedule.Poll(0x26,new byte[]{0x22,1,(byte)0xA4},Telemetry.DID_CLUTCH,1000,3);ObdSchedule y=new ObdSchedule(tc);
        y.done(tc,0,true);tc.bad="none";y.done(tc,1000,false);y.done(tc,2000,false);y.done(tc,3000,false);
        check(!tc.active()&&y.untilNext(3000)==3000&&y.next(6000)==tc,"an ECU that answered before: retried in 3 s, not a minute");
        y.done(tc,6000,true);check(tc.active()&&y.untilNext(6000)==1000,"and back to every second on its answer");
        // replies another tester asked for (an OBD dongle on a diesel PD, 2026-11-06): used when they answer one of our requests
        ObdSchedule m=ObdSchedule.standard();
        ObdSchedule.Poll cl=m.match(0x26,new byte[]{0x62,0x01,(byte)0xA4,1,2,3});
        check(cl!=null&&cl.key==com.veloster.vehicle.Telemetry.DID_CLUTCH,"a dongle's 62 01 A4 from the TCU is our clutch request");
        check(m.match(0x27,new byte[]{0x41,0x0b,0x7d}).key==0x0b&&m.match(0x27,new byte[]{0x41,0x10,0x08})==null,"41 0B is ours (MAP), 41 10 (MAF) is not");
        check(m.match(0x26,new byte[]{0x41,0x0b,0x7d})==null&&m.match(0x27,new byte[]{0x62,(byte)0xED,0x01,0})==null&&m.match(0x27,new byte[]{0x7f,0x22,0x31})==null,"another ECU, an unknown identifier, a refusal: none");
        // another tester's refusal (a HUD / the Pi's sweep: 7F 22 31, no identifier) arrives before our multi-frame 62 01 A5
        {byte[] req={0x22,1,(byte)0xA5},nrc={0x7f,0x22,0x31},pend={0x7f,0x22,0x78},pos={0x62,1,(byte)0xA5,3,(byte)0xCB},
             odd={0x62,1,(byte)0xA4,0},kwp={0x7f,0x21,0x11};
         check(ObdSchedule.pick(java.util.Arrays.asList(nrc,pos),req)==pos,"a positive reply after a foreign 7F wins");
         check(ObdSchedule.pick(java.util.Arrays.asList(nrc,pend),req)==nrc,"only a refusal: the refusal (78 pending is not one)");
         check(ObdSchedule.pick(java.util.Arrays.asList(odd,kwp,pend),req)==null,"another DID's reply, another service's 7F, pending: no answer");}
        // 12-11: 22 01A5 (the shafts' gears) every second only while a 대기 단 is on show, else a minute; on show it is asked at once
        {ObdSchedule g=ObdSchedule.standard();ObdSchedule.Poll a5=null;for(ObdSchedule.Poll p:g.polls())if(p.key==Telemetry.DID_TCU_GEARS)a5=p;
         check(g.period(a5)==60000,"01A5: a minute when nothing shows it");
         long t0=System.currentTimeMillis();ObdSchedule.Poll qq;int guard=0;while((qq=g.next(t0))!=null&&guard++<100)g.done(qq,t0,t0,true);   // everything asked once
         ObdSchedule.Poll later=g.next(t0+1500);while(later!=null&&later!=a5&&guard++<200){g.done(later,t0+1500,t0+1500,true);later=g.next(t0+1500);}
         check(later==null,"01A5 waits its minute while not on show");
         ObdSchedule.wantGears();check(g.period(a5)==1000&&g.next(t0+1500)==a5,"on show: every second, asked now");
         g.done(a5,t0+1500,t0+1500,true);ObdSchedule.Poll c1=null;for(ObdSchedule.Poll p:g.polls())if(p.key==Telemetry.DID_CLUTCH)c1=p;
         ObdSchedule.Poll n2=g.next(t0+2600);while(n2!=null&&n2!=c1&&guard++<300){g.done(n2,t0+2600,t0+2600,true);n2=g.next(t0+2600);}
         check(n2==c1,"01A4 due again");g.done(c1,t0+2600,t0+2700,true);check(g.next(t0+2700)==a5,"01A5 right after 01A4's answer");
         double ps=0;for(ObdSchedule.Poll p:g.polls())ps+=1000.0/g.period(p);check(ps<=ObdSchedule.BUDGET,"still inside the budget ("+ps+"/s)");}
        // 12-20 보이는 칸 먼저: an app start on a petrol 7DCT, every request due at once. The car's pace: mode 01 ~80 ms, a PID the
        // petrol lacks waits the 300 ms window, the diesel blocks' 7F waits the whole 1.2 s window (ObdLive.pick). The screen's "—"
        // slow values (show) come right after 43 / 01A4 instead of behind the diesel and TCU blocks; no request more over 5 min.
        {
         String line="first oil/cat/ambient/fuel ms: before "+java.util.Arrays.toString(java.util.Arrays.copyOf(before,4))+" after "+java.util.Arrays.toString(java.util.Arrays.copyOf(after,4));
         System.out.println("  "+line+", requests in 300 s "+before[4]+" -> "+after[4]);
         for(int i=0;i<4;i++)check(after[i]<=3000&&after[i]<before[i],"pulled ahead: "+line);
         check(after[4]<=before[4]+6,"no more requests ("+before[4]+" -> "+after[4]+")");
         ObdSchedule.Poll none=null;ObdSchedule dd=ObdSchedule.standard();ObdSchedule.show(new int[]{Telemetry.DID_DPF});
         ObdSchedule.Poll f1=dd.next(0);dd.done(f1,0,true);ObdSchedule.Poll f2=dd.next(0);dd.done(f2,0,true);
         check(dd.next(0).key!=Telemetry.DID_DPF,"a petrol does not pull the diesel block");ObdSchedule.show(new int[]{0x46});
         Telemetry.Sample ok=new Telemetry.Sample(20,true,false,true,false,0),no=new Telemetry.Sample(0,false,false,false,false,0);
         Telemetry.Sample[] qs=new Telemetry.Sample[90];java.util.Arrays.fill(qs,ok);qs[Telemetry.CAT_TEMP]=no;
         check(java.util.Arrays.equals(ObdSchedule.missing(qs),new int[]{0x3c}),"only the '—' ones: "+java.util.Arrays.toString(ObdSchedule.missing(qs)));
         check(ObdSchedule.missing(null).length==13,"no state yet: all");}
        System.out.println("PASS "+checks+" OBD schedule checks");
    }
}
