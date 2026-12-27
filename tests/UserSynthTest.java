package com.veloster.vehicle;

import java.io.FileInputStream;
import java.io.InputStream;

/** 사용자 기여 engines (EngineSynth 20..24, UserSynth) and 런치 소리 (LaunchWatch, UserLaunch): the samples are those of the sounds as
 *  they were received (HELD was read from that code, not from ours); every older engine is untouched by them; the launch sound only
 *  standing, in N, on the parking brake, with live values, and never by itself. */
public final class UserSynthTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static final int R=EngineSynth.RATE;
    private static double rms(float[] x,int a,int b){double s=0;for(int i=a;i<b;i++)s+=x[i]*x[i];return 10*Math.log10(s/(b-a)+1e-12);}
    /** A drive: idle, a pull with three upshifts, the limiter, a lift, two gears down, a steady pedal. The same lines made HELD. */
    interface Set{void set(double rpm,double pedal,double boost,int gear,boolean dct,double kmh);}
    interface Out{void render(float[] out,int off,int n);}
    static float[] drive(Set s,Out o){
        int blocks=520;float[] x=new float[blocks*512];
        for(int b=0;b<blocks;b++){double t=b*512.0/11025,rpm,ped=0;int gear=1;
            if(t<3)rpm=760;
            else if(t<11){ped=1;double u=(t-3)%2;gear=1+(int)((t-3)/2)+(u>1.86?1:0);rpm=(t<5?1500:4200)+u/2*(t<5?4900:2200);}
            else if(t<13){ped=1;gear=5;rpm=6480;}
            else if(t<18){gear=t<15.5?5:4;rpm=t<15.5?5200-(t-13)*900:4000-(t-15.5)*1000;}
            else{rpm=2200+(b&1);ped=.15;gear=3;}
            if(b%2==0)s.set(rpm,ped,ped>0?.8:-.5,gear,true,t<3?0:20+t*4);o.render(x,b*512,512);}
        return x;}
    /** The samples as the head unit gets them, to one step of 1/32000. */
    static long crc(float[] x){java.util.zip.CRC32 c=new java.util.zip.CRC32();for(float v:x){int s=(int)Math.round(v*32000.0);c.update(s);c.update(s>>8);}return c.getValue();}
    static final long[] HELD={2574252800L,1931961516L,3314272381L,1142853751L,215589326L};
    static void seed(Object cam,String field)throws Exception{java.lang.reflect.Field f=cam.getClass().getDeclaredField(field);f.setAccessible(true);f.setInt(cam,0x1234567);}   // its limiter is drawn anew each time: held still here
    private static EngineSynth synth(int e)throws Exception{EngineSynth s=new EngineSynth(R,EngineSynth.voice(e,1));s.lead=.08;
        if(e==23){java.lang.reflect.Field f=EngineSynth.class.getDeclaredField("user");f.setAccessible(true);Object u=f.get(s);f=UserSynth.class.getDeclaredField("camv");f.setAccessible(true);seed(f.get(u),"cutSeed");}return s;}
    private static float[] drive(final EngineSynth s){return drive(new Set(){public void set(double a,double b,double c,int g,boolean d,double k){s.set(a,b,c,g,d,k);}},new Out(){public void render(float[] o,int off,int n){s.render(o,off,n,.7f);}});}
    public static void main(String[] a)throws Exception{
        SettingsLayout.TRIAL_SOUNDS=true;
        InputStream in=new FileInputStream(System.getProperty("vn.root",".")+"/apps/dashboard/assets/sounds/user_v6.bin");try{UserV6.prepare(in);}finally{in.close();}
        check(SettingsLayout.USER_NAMES.length==5&&SettingsLayout.USER_NOTES.length==5&&EngineSynth.USERS.length==5&&SettingsLayout.USER_FIRST==20&&SettingsLayout.USER_V6==24,"20..24");
        for(int e=0;e<20;e++)check(EngineSynth.voice(e,0).user==0&&!SettingsLayout.user(e),"engine "+e+" is not one of them");
        for(int k=0;k<5;k++){String n=SettingsLayout.engineName(20+k);EngineSynth s=synth(20+k);check(s.finished(),n+": no tone of ours over it");float[] x=drive(s);
            double top=0;for(float v:x){check(v==v,n+" a number");top=Math.max(top,Math.abs(v));}check(top<=1,n+" peak "+top);
            check(crc(x)==HELD[k],n+": not the sound that was received, "+crc(x));check(rms(x,4*R,5*R)>-30,n+" is heard");
            // off: silent; to an older engine: that one as if it had always played
            float[] off=new float[3*R/512*512];for(int i=0;i<off.length;i+=512){s.set(Double.NaN,0,0,-1,true,0);s.render(off,i,512,.7);}check(rms(off,off.length-2048,off.length)<-70,n+" engine off");}
        check(EngineSynth.camVolume(.7f)==1.5&&EngineSynth.camVolume(0)==0&&EngineSynth.camVolume(2)==2,"the early cam's own 150 % at our 70 %");
        rows();launch();watch();
        System.out.println("UserSynthTest: "+checks+" checks");
    }
    /** A setting an engine follows is shown, one it does not is not. */
    private static void rows()throws Exception{
        String[] f={"engineVol","popRate","turboVol","bovVol","lead","popLen","limiterVol","crackVol","bubbleVol"};
        for(int e=20;e<25;e++){float[] was=null;for(int q=-1;q<f.length;q++){EngineSynth s=synth(e);if(q>=0)EngineSynth.class.getField(f[q]).setDouble(s,q>=6?1:q==4?0:.3);
            java.util.Random r=new java.util.Random(3);float[] x=new float[1500*512];double rpm=800,p=0;int g=2;
            for(int i=0;i<1500;i++){if(r.nextInt(30)==0)p=r.nextBoolean()?1:0;if(r.nextInt(40)==0){int h=1+r.nextInt(7);rpm*=h>g?.75:1.2;g=h;}rpm=Math.max(700,Math.min(6600,rpm+(p>0?r.nextInt(200):-r.nextInt(120))));s.set(rpm,p,p>0?1.1:-.5,g,true,50);s.render(x,i*512,512,.7);}
            if(q<0)was=x;else check(java.util.Arrays.equals(was,x)==SettingsLayout.soundUnused(SettingsLayout.SOUND_MIX+q,e),SettingsLayout.engineName(e)+": "+f[q]);}
            check(SettingsLayout.soundUnused(SettingsLayout.SOUND_BASS,e)&&SettingsLayout.soundUnused(SettingsLayout.SOUND_LOUD,e)&&!SettingsLayout.soundUnused(SettingsLayout.SOUND_VOLUME,e),"finished: no 저음, no 음악 중 크게");
            check(SettingsLayout.soundUnused(SettingsLayout.SOUND_LAUNCH,e)==!EngineSynth.launches(EngineSynth.USERS[e-20]),"런치 소리 where there is one");}
    }
    private static float[] launch(int e,boolean on)throws Exception{EngineSynth s=synth(e);UserLaunch u=new UserLaunch();float[] x=new float[260*512];
        for(int b=0;b<260;b++){boolean now=on&&b>=40&&b<150;s.launch(u.step(now,b>=150,b>90&&b<110?.5:0));s.set(760,0,-.6,0,true,0);s.render(x,b*512,512,.7);}return x;}
    private static void launch()throws Exception{
        for(int e=20;e<25;e++){float[] x=launch(e,true),y=launch(e,false);double in=rms(x,70*512,90*512)-rms(y,70*512,90*512),after=rms(x,220*512,260*512)-rms(y,220*512,260*512);
            if(e<22)check(!java.util.Arrays.equals(x,y)&&in>-6&&in<20&&Math.abs(after)<2,"engine "+e+" launch "+in+" "+after);else check(java.util.Arrays.equals(x,y),"engine "+e+" has none");}
        UserLaunch u=new UserLaunch();check(u.step(false,true,0).mode==UserLaunch.Mode.NORMAL_ENGINE&&!u.step(false,true,0).driveSelectedNow,"nothing by itself");
        check(u.step(true,false,.5).mode==UserLaunch.Mode.LAUNCH_MODE_ACTIVATION&&u.step(true,false,.5).mode==UserLaunch.Mode.LAUNCH_MODE_ACTIVATION,"a pedal held since before: not yet");
        u.step(true,false,0);check(u.step(true,false,.5).mode==UserLaunch.Mode.LAUNCH_POP_AND_BANG&&u.step(true,false,0).mode==UserLaunch.Mode.LAUNCH_POP_AND_BANG,"pressed: the second pattern, and it stays");
        UserLaunch.Output o=u.step(false,true,0);check(o.driveSelectedNow&&o.driveLive&&!u.step(false,true,0).driveSelectedNow,"its time over: glides back, once");
        u.step(true,false,0);o=u.step(false,false,0);check(!o.driveSelectedNow&&!o.driveLive,"a value gone, the brake: over at once");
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
