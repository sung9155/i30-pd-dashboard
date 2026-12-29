package com.veloster.vehicle;

/** 사용자 기여 engines (RaceVoice) and 런치 소리 (LaunchWatch): no tick, no clip, the level of our own engines; one cut an upshift, at the
 *  rpm's fall and not at the number; pops off the pedal only, as 팝 빈도 says; the launch sound only standing, in N, on the
 *  parking brake, with live values, and never by itself. Every older engine: not a trace of it. */
public final class RaceVoiceTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static final int R=EngineSynth.RATE;
    private static double rms(float[] x,int a,int b){double s=0;for(int i=a;i<b;i++)s+=x[i]*x[i];return 10*Math.log10(s/(b-a)+1e-12);}
    /** The loudest 3 ms of x over 1.8 kHz against the median of the 0.4 s around it, dB: a tick stands alone there. */
    private static double tick(float[] x,int a,int b){
        int n=33,m=(b-a)/n;double[] e=new double[m];double h1=0,h2=0,p1=0,p2=0,k=Math.exp(-2*Math.PI*1800/R);
        for(int i=0;i<m*n;i++){double v=x[a+i];h1=k*(h1+v-p1);p1=v;h2=k*(h2+h1-p2);p2=h1;e[i/n]+=h2*h2/n;}
        double top=-99;for(int i=0;i<m;i++){double[] w=java.util.Arrays.copyOfRange(e,Math.max(0,i-66),Math.min(m,i+67));java.util.Arrays.sort(w);
            double d=10*Math.log10(e[i]+1e-9);if(d>-46)top=Math.max(top,d-10*Math.log10(w[w.length/2]+1e-9));}
        return top;}
    /** A drive in 46 ms blocks, a value of the car every other one: idle, a pull with three upshifts (the number 0.14 s before the fall), the limiter, a lift, a gear down. */
    private static float[] drive(EngineSynth s){
        int blocks=520;float[] x=new float[blocks*512];double rpm=760;int gear=1;double ped=0;
        for(int b=0;b<blocks;b++){double t=b*512.0/R;
            if(t<3){rpm=760;ped=0;}
            else if(t<11){ped=1;double u=(t-3)%2;gear=1+(int)((t-3)/2)+(u>1.86?1:0);rpm=(t<5?1500:4200)+u/2*(t<5?4900:2200);}
            else if(t<13){rpm=6560;}
            else if(t<18){ped=0;gear=t<15.5?5:4;rpm=t<15.5?5200-(t-13)*900:4000-(t-15.5)*1000;}
            else{rpm=2200;ped=.15;gear=4;}
            if(b%2==0)s.set(rpm,ped,ped>0?.8:-.5,gear,true);s.render(x,b*512,512,.7);}
        return x;}
    private static float[] launch(EngineSynth s,boolean on){float[] x=new float[160*512];for(int b=0;b<160;b++){s.launch=on&&b>=40&&b<100;s.set(760,0,-.6,-1,true);s.render(x,b*512,512,.7);}return x;}
    public static void main(String[] a){
        SettingsLayout.TRIAL_SOUNDS=true;
        check(SettingsLayout.USER_NAMES.length==RaceVoice.ENGINES.length&&SettingsLayout.USER_NOTES.length==RaceVoice.ENGINES.length&&RaceVoice.EXHAUSTS.length==RaceVoice.ENGINES.length&&SettingsLayout.USER_FIRST==20&&RaceVoice.ENGINES.length==5,"20..24");
        for(int e=0;e<20;e++)check(EngineSynth.voice(e,0).race<0&&!SettingsLayout.user(e),"engine "+e+" has none of it");
        for(int e=0;e<11;e++){EngineSynth p=new EngineSynth(R,EngineSynth.voice(e,1)),q=new EngineSynth(R,EngineSynth.voice(e,1));check(java.util.Arrays.equals(launch(p,false),launch(q,true)),"engine "+e+" has no launch sound");}
        double ref=rms(drive(new EngineSynth(R,EngineSynth.voice(0,0))),(int)(5.2*R),(int)(6.7*R));
        for(int k=0;k<5;k++){String n=SettingsLayout.engineName(20+k);EngineSynth s=new EngineSynth(R,EngineSynth.voice(20+k,k));s.limiterVol=1;float[] x=drive(s);
            double top=0,step=0;for(int i=1;i<x.length;i++){top=Math.max(top,Math.abs(x[i]));check(x[i]==x[i],"a number");}
            check(top<.8,n+" peak "+top);double t=tick(x,R/2,x.length);check(t<20,n+" ticks: "+t);
            double pull=rms(x,(int)(5.2*R),(int)(6.7*R)),idle=rms(x,R,3*R);check(SettingsLayout.hasTurbo(20+k)==(k!=3),n+" turbo");check(Math.abs(pull-ref)<4,n+" pull "+pull+" against "+ref);check(idle<pull-6,n+" idle "+idle);
            RaceVoice v=s.raceForTest();check(v.cuts==3,n+" one cut an upshift: "+v.cuts);check(v.thumps>(k==0?6:12),n+" pops: "+v.thumps);
            EngineSynth z=new EngineSynth(R,EngineSynth.voice(20+k,0));z.popRate=0;z.limiterVol=0;drive(z);check(z.raceForTest().thumps==0&&z.flames==0,n+" 팝 빈도 0: none");
            // the number alone cuts nothing; the fall within 0.6 s does, once; a fall much later does not
            RaceVoice r=new RaceVoice(k,R);r.set(5000,1,2,true,6500,0,1,1,.08);r.set(5010,1,3,true,6500,0,1,1,.08);check(r.cuts==0,"the number: none yet");
            r.set(4700,1,3,true,6500,0,1,1,.08);r.set(4300,1,3,true,6500,0,1,1,.08);check(r.cuts==1,"the first fall: one");
            r=new RaceVoice(k,R);r.set(5000,1,2,true,6500,0,1,1,.08);r.set(5010,1,3,true,6500,0,1,1,.08);for(int i=0;i<R*.7;i++)r.step(5010,1);r.set(4700,1,3,true,6500,0,1,1,.08);check(r.cuts==0,"late: none");
            // on the pedal, or idling, nothing pops
            r=new RaceVoice(k,R);r.set(3000,.6,3,true,6500,0,1,1,.08);for(int i=0;i<4000;i++){r.step(3000,.6);if(i%50==0)r.fire(3000,.6);}check(r.thumps==0,"on the pedal: none");
            r.set(1400,0,3,true,6500,0,1,1,.08);for(int i=0;i<4000;i++){r.step(1400,0);if(i%50==0)r.fire(1400,0);}check(r.thumps==0,"under 1500 rpm: none");
            // 런치 소리: heard, eased, back to the same idle
            EngineSynth l=new EngineSynth(R,EngineSynth.voice(20+k,0));float[] y=launch(l,true);double before=rms(y,20*512,40*512),in=rms(y,60*512,100*512),after=rms(y,135*512,160*512);
            check(in>before+6&&Math.abs(after-before)<3,n+" launch "+before+" "+in+" "+after);t=tick(y,R/2,y.length);check(t<20,n+" launch ticks "+t);check(l.rpmForTest()<800,"the car's rpm is not touched");
            l.set(Double.NaN,0,0,-1,true);l.launch=true;float[] off=new float[R*2];for(int i=0;i+512<=off.length;i+=512)l.render(off,i,512,.7);check(rms(off,R+R/2,off.length-512)<-70,"engine off: silent, launch or not");}
        bodies();watch();
        System.out.println("RaceVoiceTest: "+checks+" checks");
    }
    /** A held rpm's energy over 1 kHz (two poles), dB of the whole, and the whole. */
    private static double[] held(int e,double rpm,double from,double pedal){EngineSynth s=new EngineSynth(R,EngineSynth.voice(e,0));float[] x=new float[60*512];
        for(int b=0;b<60;b++){s.set(b<20?from+(b&1)*.01:rpm+(b&1)*.01,pedal,-.5,3,true);s.render(x,b*512,512,.7);}
        double k=Math.exp(-2*Math.PI*1000/R),h=0,p=0,g=0,q=0,hi=0;for(int i=30*512;i<x.length;i++){h=k*(h+x[i]-p);p=x[i];g=k*(g+h-q);q=h;hi+=g*g;}
        double all=rms(x,30*512,x.length);return new double[]{10*Math.log10(hi/(30*512)+1e-12)-all,all};}
    /** The two with their own cycle: the early cam (in at 3100, out under 2850, by the car's rpm) and the V6. */
    private static void bodies(){
        double[] under=held(23,3090,2700,1),over=held(23,3110,2700,1),kept=held(23,2900,3300,1),back=held(23,2840,3300,1),low=held(23,2900,2500,1);
        check(over[0]>under[0]+4&&over[1]>under[1]+4,"the cam at 3100: brighter and louder, "+under[0]+" "+over[0]+", "+under[1]+" "+over[1]);
        check(kept[0]>low[0]+4&&Math.abs(back[0]-low[0])<1.5,"kept down to 2850, then off: "+kept[0]+" "+low[0]+" "+back[0]);
        check(held(23,3300,3300,0)[1]>held(23,3300,3300,1)[1]-1,"and as loud off the pedal");
        double[] a=held(24,4500,4500,1),b=held(24,4500,4500,0);check(a[1]>b[1]+2&&a[1]<b[1]+6&&Math.abs(a[0]-b[0])<1.5,"the V6: the pedal is its loudness, not its colour, "+a[1]+" "+b[1]+", "+a[0]+" "+b[0]);
    }
    private static long now;
    private static boolean hold(LaunchWatch w,boolean ready,boolean brake,long ms){boolean on=false;for(long e=now+ms;now<e;now+=46)on=w.step(now,ready,brake);return on;}
    private static LaunchWatch taps(long third){LaunchWatch w=new LaunchWatch();now=1000;hold(w,true,false,500);hold(w,true,true,300);hold(w,true,false,300);hold(w,true,true,300);hold(w,true,false,300);check(!hold(w,true,true,third),"not while held");return w;}
    private static void watch(){
        LaunchWatch w=taps(2300);check(hold(w,true,false,100),"two taps and 2 s, let go: on");check(hold(w,true,false,5000),"still");check(!hold(w,true,false,1500),"6 s: over");check(!hold(w,true,false,20000),"and stays off");
        check(!hold(taps(1500),true,false,3000),"held too short");
        w=taps(2300);hold(w,true,false,100);check(!hold(w,false,false,46),"N, the parking brake or a value gone: off at once");check(!hold(w,true,false,3000),"not again by itself");
        w=taps(2300);hold(w,true,false,100);check(!hold(w,true,true,46),"the brake: off");
        w=new LaunchWatch();now=0;hold(w,false,true,1000);hold(w,true,true,5000);check(!hold(w,true,false,1000),"held since before: no press");
        w=new LaunchWatch();now=0;hold(w,true,false,100);hold(w,true,true,3000);check(!hold(w,true,false,1000),"one long press: nothing");
        w=new LaunchWatch();now=0;hold(w,true,false,100);for(int i=0;i<3;i++){hold(w,true,true,i==2?2300:300);hold(w,true,false,i==2?46:3000);}check(!hold(w,true,false,100),"too far apart: nothing");
        check(LaunchWatch.fresh(true,2500)&&!LaunchWatch.fresh(true,2501)&&!LaunchWatch.fresh(false,0),"2.5 s");
    }
}
