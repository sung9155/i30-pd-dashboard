package com.veloster.vehicle;

/** 카오디오's and N앰프's volume (VehicleVolume, KnobDrag) against a stand-in for the head unit's service: nothing is sent but for a finger,
 *  one step at a time and not faster than GAP_MS, never to another sound than the one the finger began on, never muted;
 *  every call off the caller's thread; closed when hidden; gone when the service fails. */
public final class VehicleVolumeTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    interface Is{boolean ok();}
    static void await(String s,Is i)throws Exception{long end=System.nanoTime()+4_000_000_000L;while(!i.ok()){check(System.nanoTime()<end,"timed out: "+s);Thread.sleep(3);}}
    static final class Fake implements VehicleVolume.Port{
        volatile int stream=15,group=21,level=16,steps,last,opens,closes;volatile boolean music=true,muted,missing,ui;volatile long at,least=Long.MAX_VALUE;
        final Thread caller=Thread.currentThread();
        void who(){if(Thread.currentThread()==caller)ui=true;}
        public void open()throws Exception{who();if(missing)throw new IllegalStateException("none");opens++;}
        public VehicleVolume.Reading read()throws Exception{who();if(missing)throw new java.io.IOException("dead");return music?new VehicleVolume.Reading(stream,group,level,muted):null;}
        public void step(int d){who();long n=System.nanoTime();if(steps>0)least=Math.min(least,n-at);at=n;last=d;steps++;level+=d;}
        public void close(){who();closes++;}
    }
    public static void main(String[] a)throws Exception{
        final Fake f=new Fake();final VehicleVolume v=new VehicleVolume(f);
        check(v.value()==-1,"not known before it is read");v.step(v.reading(),1);
        v.show(true);v.show(true);await("read",()->v.value()==16);Thread.sleep(700);check(f.steps==0&&f.opens==1,"opening and waiting send nothing");
        v.step(v.reading(),1);await("one up",()->v.value()==17);check(f.steps==1&&f.last==1,"one step");
        v.step(v.reading(),-1);await("one down",()->v.value()==16);check(f.steps==2&&f.last==-1,"one back");
        v.step(v.reading(),0);v.step(v.reading(),2);v.step(null,1);Thread.sleep(200);check(f.steps==2,"only +1 and -1 of a known volume");
        // spun hard for a second: at most one step a GAP_MS, and it stops with the finger
        int from=f.steps;f.at=0;f.least=Long.MAX_VALUE;long end=System.nanoTime()+1_000_000_000L;VehicleVolume.Reading g=v.reading();while(System.nanoTime()<end){v.step(g,1);Thread.sleep(4);}
        int spun=f.steps-from;check(spun>=2&&spun<=1000/VehicleVolume.GAP_MS+2,"a second of spinning: "+spun+" steps");check(f.least>=(VehicleVolume.GAP_MS-2)*1000000L,"apart "+f.least/1000000+" ms");
        Thread.sleep(VehicleVolume.KEEP_MS+VehicleVolume.GAP_MS);int still=f.steps;Thread.sleep(400);check(f.steps==still&&still-from<=spun+1,"no backlog after it");
        // muted, at the ends
        f.level=16;f.muted=true;await("muted",()->v.reading()!=null&&v.reading().muted);check(v.value()==-1,"muted: VOL —");int s0=f.steps;v.step(v.reading(),1);v.step(v.reading(),-1);Thread.sleep(300);check(f.steps==s0,"muted: not sent");
        f.muted=false;f.level=45;await("45",()->v.value()==45);v.step(v.reading(),1);f.level=0;await("0",()->v.value()==0);v.step(v.reading(),-1);Thread.sleep(300);check(f.steps==s0,"not past the ends");
        // the sound changes under the finger: guidance, a call, another source
        f.level=10;await("10",()->v.value()==10);VehicleVolume.Reading old=v.reading();f.music=false;v.step(old,1);await("guidance",()->v.value()==-1);v.step(old,1);v.step(v.reading(),1);Thread.sleep(300);check(f.steps==s0,"not music: not sent");
        f.music=true;f.stream=38;f.group=26;f.level=8;await("the radio",()->v.value()==8);v.step(old,1);Thread.sleep(300);check(f.steps==s0,"a gesture on the last source is not this one's");
        old=v.reading();f.stream=15;v.step(old,1);Thread.sleep(500);check(f.steps==s0,"changed just before sending: dropped");
        // out of sight, and back
        v.show(false);await("closed",()->f.closes==f.opens);check(v.value()==-1&&!v.gone(),"nothing kept");v.step(old,1);Thread.sleep(200);check(f.steps==s0,"hidden: not sent");
        for(int i=0;i<20;i++){v.show(true);v.show(false);}v.show(true);await("back",()->v.value()==8);check(f.steps==s0,"coming back sends nothing");
        // the service dies, then answers again
        f.missing=true;await("gone",()->v.gone()&&v.value()==-1);v.step(v.reading(),1);f.missing=false;await("back again",()->!v.gone()&&v.value()==8);check(f.steps==s0,"no step from before");
        v.show(false);await("all closed",()->f.closes==f.opens);check(!f.ui,"never on the caller's thread");
        VehicleVolume none=new VehicleVolume(new VehicleVolume.Port(){public void open(){throw new NoClassDefFoundError("no such service here");}public VehicleVolume.Reading read(){return null;}public void step(int d){}public void close(){}});
        none.show(true);await("a missing class is a missing service",()->none.gone());none.show(false);

        KnobDrag k=new KnobDrag();int[] dial={102,374,58};
        check(!k.begin(null,102,374)&&!k.begin(dial,300,374)&&k.move(300,300,false)==0,"off the knob");
        check(k.begin(dial,142,374)&&k.move(142,376,true)==1&&!k.held(),"a tap on its right: up");check(k.begin(dial,62,374)&&k.move(62,374,true)==-1,"left: down");check(k.begin(dial,102,374)&&k.move(102,374,true)==0,"its middle: nothing");
        check(turn(k,dial,0,120)>=9&&turn(k,dial,0,120)<=11,"120° about ten steps: "+turn(k,dial,0,120));check(turn(k,dial,0,-120)<=-9,"and back");
        k.begin(dial,150,374);check(Math.abs(k.move(102,326,false))<=1&&Math.abs(k.move(54,374,false))<=1&&k.move(150,374,false)==0,"a jump of the finger is one step, a jump across none");
        k.begin(dial,104,374);int up=0;for(int y=374;y>374-130;y-=5)up+=k.move(104,y,false);check(up>=8&&up<=10,"slid up from the middle: "+up);
        k.begin(dial,150,374);k.cancel();check(k.move(102,426,false)==0,"a second finger ends it");
        // N앰프's bar: LINE_PX a step, a tap on a half one step, from anywhere on it, going on outside it
        float[] bar={187,148,316,181};int L=KnobDrag.LINE_PX;
        check(!k.slide(null,200,160)&&!k.slide(bar,186,160)&&!k.slide(bar,200,182)&&k.move(300,160,false)==0,"off the bar");
        check(k.slide(bar,300,160)&&k.move(301,161,true)==1&&k.slide(bar,200,160)&&k.move(200,160,true)==-1&&k.slide(bar,251,160)&&k.move(251,160,true)==0,"a tap: right up, left down, the middle nothing");
        k.slide(bar,190,160);check(k.move(196,160,false)==0&&k.move(190,175,false)==0,"a finger that shakes or goes down: nothing");
        k.slide(bar,200,160);int right=0;for(int x=205;x<=500;x+=5)right+=k.move(x,300,false);check(right==300/L,"slid right 300 px: "+right);
        int left=0;for(int x=495;x>=200;x-=5)left+=k.move(x,20,false);check(left==-300/L,"and back: "+left);check(k.move(200,20,true)==0&&!k.held(),"lifting after a slide is no tap");
        k.slide(bar,200,160);check(Math.abs(k.move(700,160,false))==1,"a jump of the finger is one step");
        k.slide(bar,200,160);k.cancel();check(k.move(300,160,true)==0,"a second finger ends it");
        k.begin(dial,150,374);check(turn(k,dial,0,120)>=9,"the knob after the bar is a knob");
        System.out.println("VehicleVolumeTest PASS");
    }
    static int turn(KnobDrag k,int[] d,int from,int to){int n=0,s=to>from?4:-4;k.begin(d,d[0]+(float)Math.cos(Math.toRadians(from))*50,d[1]+(float)Math.sin(Math.toRadians(from))*50);
        for(int a=from;a!=to+s;a+=s)n+=k.move(d[0]+(float)Math.cos(Math.toRadians(a))*50,d[1]+(float)Math.sin(Math.toRadians(a))*50,false);return n;}
}
