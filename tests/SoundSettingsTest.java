import com.i30pd.seconddisplay.DemoDrive;
import com.i30pd.seconddisplay.SoundPreview;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.EngineSynth;
import com.veloster.vehicle.RemoteEdits;
import com.veloster.vehicle.SettingsBackup;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.SoundSettings;
import com.veloster.vehicle.SpeedChime;
import java.util.HashMap;
import java.util.Map;

/** 소리 설정 from the phone: the dashboard's keys and ranges (SettingsLayout, SpeedChime, the shift beep's 300 %), the car
 *  takes them through RemoteEdits (types, ranges, at 0 km/h), and 미리듣기's pedal / brake / gear turn into synth input. */
public final class SoundSettingsTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** 3000 rpm, half pedal, the replay's volume (0.7): the sound's level once settled. */
    private static double rms(EngineSynth s){float[] f=new float[512];double sum=0;int n=0;
        for(int k=0;k<200;k++){s.set(3000+k*5,0.5,0.4,3,true);s.render(f,0,512,0.7);if(k>50)for(float x:f){sum+=x*x;n++;}}return Math.sqrt(sum/n);}
    public static void main(String[] a){com.veloster.vehicle.SettingsLayout.TRIAL_SOUNDS=true;   // the sounds on trial too, on either branch
        // keys and ranges = the dashboard's
        check(SoundSettings.ENGINE.length==22&&SoundSettings.FX.length==7,"22 engine rows, 7 효과음 rows");
        check(SoundSettings.row("engine_sound_place").names==SettingsLayout.SOUND_PLACES&&SoundSettings.row("engine_sound_place").def==3&&SoundSettings.get(new HashMap<String,Object>(),SoundSettings.row("engine_sound_place"))==3
            &&SoundSettings.row("engine_sound_place").clamp(1)==3&&SoundSettings.row("engine_sound_place").clamp(0)==0,"소리 위치, 자동 by default");
        for(int k=0;k<SoundSettings.SOUND_KEYS.length;k++){SoundSettings.Row r=SoundSettings.row(SoundSettings.SOUND_KEYS[k]);
            check(r.min==SettingsLayout.SOUND_MIN[k]&&r.max==SettingsLayout.SOUND_MAX[k]&&r.step==SettingsLayout.SOUND_STEP[k]&&r.def==SettingsLayout.SOUND_DEFAULT[k],"range of "+r.key);}
        check(SettingsLayout.SOUND_SYNTH==EngineSynth.engines()&&SoundSettings.row("engine_sound_engine").names.length==SettingsLayout.SOUND_SYNTH+com.veloster.vehicle.RecordedEngine.NAMES.length+2+SettingsLayout.USER_NAMES.length&&SoundSettings.row("engine_sound_exhaust").names.length==EngineSynth.exhausts(),"engines / exhausts");
        check(SoundSettings.row("engine_sound_route").names==SettingsLayout.SOUND_ROUTES&&SoundSettings.row("engine_sound_yield").names==SettingsLayout.SOUND_YIELDS&&SoundSettings.row("engine_sound_boost").names==SettingsLayout.SOUND_BOOSTS,"route / yield / boost");
        check(SoundSettings.row("speed_chime_kmh").max==250&&SpeedChime.MAX==250,"speed chime up to 250 km/h");
        check(SoundSettings.row("shift_beep_vol").max==300,"shift beep up to 300 %");
        {SoundSettings.Row b=SoundSettings.row("shift_beep_rpm");check(b.def==0&&b.ok(0)&&b.ok(2100)&&b.ok(6700)&&!b.ok(2000)&&!b.ok(6800)&&!b.ok(4550)&&!b.ok(-100),"변속 알림음 RPM: 0 (the shift target) or 2100..6700 by 100");
            check(CarOutlet.synced(b.key)&&SoundSettings.get(new HashMap<String,Object>(),b)==0,"an older car: with the target");}
        check(SoundSettings.row("speed_chime_kmh").ok(0)&&SoundSettings.row("speed_chime_kmh").ok(105)&&!SoundSettings.row("speed_chime_kmh").ok(30)&&!SoundSettings.row("speed_chime_kmh").ok(255),"chime: off or 50..250");
        for(SoundSettings.Row r:SoundSettings.ENGINE)check(CarOutlet.synced(r.key),"synced: "+r.key);
        for(SoundSettings.Row r:SoundSettings.FX)check(CarOutlet.synced(r.key),"synced: "+r.key);
        check(SoundSettings.get(new HashMap<String,Object>(),SoundSettings.row("engine_sound_volume"))==70,"missing: the default");

        // 저음 · 음악 중 크게: the car's keys, the sound as it was without them; a Hz between the steps is read as it is, but not sent
        {SoundSettings.Row b=SoundSettings.row("engine_sound_hpf"),l=SoundSettings.row("engine_sound_loud");Map<String,Object> m=new HashMap<String,Object>();
            check(SoundSettings.get(m,b)==150&&SoundSettings.get(m,l)==1&&b.ok(90)&&!b.ok(100)&&b.index(90)==7&&l.ok(false),"defaults 0 and on");
            m.put(b.key,100);m.put(l.key,false);check(SoundSettings.get(m,b)==100&&b.index(100)<0&&SoundSettings.get(m,l)==0,"what the car plays is what is read");}
        // 차분한 순정+: the phone sends 19; the rows it does not use are the ones the car dims
        {SoundSettings.Row e=SoundSettings.row("engine_sound_engine");Map<String,Object> m=new HashMap<String,Object>();
            check(e.def==0&&SoundSettings.get(m,e)==0&&e.names[e.index(19)].equals("차분한 순정+")&&e.value(e.index(19))==19,"차분한 순정+ = 19, the default still 0");
            int u=0;for(SoundSettings.Row r:SoundSettings.ENGINE){if(r.key.equals(SoundSettings.LAUNCH)){check(r.def==0&&SoundSettings.unused(r.key,0)&&SoundSettings.unused(r.key,17)&&SoundSettings.unused(r.key,19)&&!SoundSettings.unused(r.key,20)&&!SoundSettings.unused(r.key,21)&&SoundSettings.unused(r.key,22),"런치 소리: off, only the two 사용자 기여 engines that have one");continue;}
                check(!SoundSettings.unused(r.key,17)&&!SoundSettings.unused(r.key,0),"the old engines use every row: "+r.key);if(SoundSettings.unused(r.key,19))u++;}
            check(SoundSettings.unused("engine_sound_turbo",9)&&SoundSettings.unused("engine_sound_mix",12)&&!SoundSettings.unused("engine_sound_mix",17),"no turbo, a recording: as on the car");
            check(u==10&&!SoundSettings.unused("engine_sound_volume",19)&&!SoundSettings.unused("engine_sound_loud",19)&&SoundSettings.unused("engine_sound_hpf",19)&&SoundSettings.unused("engine_sound_exhaust",19),"10 rows not used: "+u);}
        for(int k=20;k<25;k++)check(SoundSettings.row("engine_sound_engine").ok(k)&&SoundSettings.unused("engine_sound_exhaust",k)&&SoundSettings.unused("engine_sound_crack",k)==(k!=23)&&SoundSettings.unused("engine_sound_loud",k)&&!SoundSettings.unused("engine_sound_volume",k)&&SoundSettings.unused("engine_sound_pop",k)==(k==21||k==24)&&SoundSettings.unused("engine_sound_turbo",k)==(k!=20&&k!=22)&&SoundSettings.unused("engine_sound_bov",k)==(k!=20&&k!=22),"사용자 기여 "+k);
        {java.util.Map<String,Object> car=new java.util.HashMap<String,Object>();check(SoundSettings.users(car)==0,"a car before test-1227g: none of them");
            car.put(SoundSettings.LAUNCH,false);check(SoundSettings.users(car)==3,"test-1227g: its three");
            car.put(SoundSettings.USERS,5);check(SoundSettings.users(car)==5,"what the car says");car.put(SoundSettings.USERS,9);check(SoundSettings.users(car)==SettingsLayout.USER_NAMES.length,"a newer car: what this phone has");}
        check(!SoundSettings.row("engine_sound_engine").ok(25),"no 25");
        // the car: right type and range waits for 0 km/h, the rest refused
        RemoteEditsTest.Car car=new RemoteEditsTest.Car();car.speed=50;
        check(RemoteEditsTest.state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":1,\"at\":5000,\"key\":\"engine_sound_volume\",\"v\":150}",car)).equals("waiting"),"volume waits while driving");
        check(RemoteEditsTest.state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":2,\"at\":5000,\"key\":\"engine_sound\",\"v\":true}",car)).equals("waiting"),"switch waits");
        check(RemoteEditsTest.state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":3,\"at\":5000,\"key\":\"engine_sound_volume\",\"v\":250}",car)).equals("refused"),"over 200 % refused");
        check(RemoteEditsTest.state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":4,\"at\":5000,\"key\":\"shift_beep_vol\",\"v\":300}",car)).equals("waiting"),"beep 300 % taken");
        check(RemoteEditsTest.state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":5,\"at\":5000,\"key\":\"engine_sound_engine\",\"v\":99}",car)).equals("refused"),"unknown engine refused");
        check(RemoteEditsTest.state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":6,\"at\":5000,\"key\":\"engine_sound\",\"v\":1}",car)).equals("refused"),"a switch as a number refused");
        check(RemoteEditsTest.state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":7,\"at\":5000,\"key\":\"speed_chime_kmh\",\"v\":250}",car)).equals("waiting"),"chime 250 taken");
        check(RemoteEdits.tick(car).isEmpty()&&car.applies==0,"not while moving");
        car.speed=0;check(RemoteEdits.tick(car).size()==4&&car.applies==1,"at 0 km/h all four together");
        check(Integer.valueOf(150).equals(car.prefs.get("engine_sound_volume"))&&Boolean.TRUE.equals(car.prefs.get("engine_sound")),"stored as the dashboard reads them");

        // the synth takes the values as the dashboard's soundPrefs
        Map<String,Object> m=new HashMap<String,Object>();m.put("engine_sound_volume",120);m.put("engine_sound_mix",40);m.put("engine_sound_lead_ms",50);m.put("engine_sound_limiter",80);
        EngineSynth s=new EngineSynth();double vol=SoundSettings.apply(m,s);
        check(vol==1.2&&s.engineVol==.4&&s.lead==.05&&s.limiterVol==.8&&s.popRate==1,"volume, mix, lead, limiter, defaults");

        // 미리듣기: N revs freely, flat out to the redline; in gear the speed builds, the brake stops it; lift = vacuum
        SoundPreview p=new SoundPreview();
        p.pedal=100;for(int i=0;i<60;i++)p.step(.05);
        check(p.rpm>p.redline*.985&&p.kmh==0,"N flat out: on the limiter, standing: "+p.rpm);
        check(p.synthGear()==-1&&p.synthPedal()==1,"N: no gear for the synth");
        p.pedal=0;for(int i=0;i<60;i++)p.step(.05);check(p.rpm<1200&&p.boost<-.3,"let go: idle, vacuum "+p.rpm+" "+p.boost);
        p.gear=1;p.pedal=80;for(int i=0;i<40;i++)p.step(.05);
        check(p.kmh>10&&Math.abs(p.rpm-Math.max(p.kmh*118,750+.8*2200))<1,"1st: speed and rpm "+p.kmh+" "+p.rpm);
        check(p.boost>0,"boost under load "+p.boost);
        double r1=p.rpm;p.gear=2;p.step(.05);check(p.rpm<r1&&p.synthGear()==2,"upshift: the rpm drops");
        p.pedal=0;p.brake=true;for(int i=0;i<100;i++)p.step(.05);check(p.kmh==0,"the brake stops it");
        p.gear=6;p.pedal=100;p.brake=false;p.kmh=280;p.step(.05);check(p.rpm<=p.redline*1.01,"the rpm never past the cut");
        // 내 차 주행: 데모 주행 in a minute: idle to near the redline, up and down the gears, a stop, and again without a jump
        {DemoDrive d=new DemoDrive();double dt=.0232,len=DemoDrive.lapSeconds(),lo=1e9,hi=0,last=0,jump=0;int top=0,up=0,down=0,g=1;double still=0;
            for(double t=0;t<2*len;t+=dt){d.lap(dt);double w=d.now()[0];lo=Math.min(lo,w);hi=Math.max(hi,w);jump=Math.max(jump,Math.abs(d.kmh()-last));last=d.kmh();if(d.gear()>g)up++;else if(d.gear()<g)down++;g=d.gear();top=Math.max(top,g);if(d.kmh()==0)still+=dt;}
            check(len>=40&&len<=61&&lo<800&&hi>6000&&hi<=6500&&top>=5&&up>=8&&down>=4&&still>4&&jump<1.6,"내 차 주행: "+len+" s, "+lo+".."+hi+" rpm, gear "+top+", up "+up+" down "+down+", still "+still+" s, jump "+jump);}
        // and the synth makes sound from it (the phone's player: set, then render)
        EngineSynth sy=new EngineSynth();double v=SoundSettings.apply(new HashMap<String,Object>(),sy);float[] f=new float[512];double peak=0;
        SoundPreview q=new SoundPreview();q.gear=0;q.pedal=60;
        for(int i=0;i<40;i++){q.step(512.0/EngineSynth.RATE);sy.set(q.rpm,q.synthPedal(),q.boost,q.synthGear(),true);sy.render(f,0,512,v);}
        for(float x:f)peak=Math.max(peak,Math.abs(x));check(peak>.01&&peak<=1,"the preview is heard: peak "+peak);
        // 재생 · 데모 엔진음 (owner 12-10): the car's voice, never its off. 엔진 사운드 끔 and 음량 never reached the phone's
        // synth; 엔진음 0 % did (only the whistle and the blow-off: near silence). voice() keeps the engine, exhaust and effects
        {Map<String,Object> off=new HashMap<String,Object>();off.put("engine_sound",false);off.put("engine_sound_volume",10);off.put("engine_sound_mix",0);
            off.put("engine_sound_engine",3);off.put("engine_sound_exhaust",2);off.put("engine_sound_pop",150);off.put("engine_sound_turbo",50);
            EngineSynth was=new EngineSynth(),now=new EngineSynth(),plain=new EngineSynth(),none=new EngineSynth();SoundSettings.apply(off,was);SoundSettings.voice(off,now);
            off.put("engine_sound_mix",100);SoundSettings.apply(off,plain);SoundSettings.voice(new HashMap<String,Object>(),none);
            check(was.engineVol==0&&now.engineVol==1&&now.popRate==1.5&&now.turboVol==0.5&&none.engineVol==1,"voice: mix 0 → the default, effects kept");
            double w=rms(was),n=rms(now),pl=rms(plain),d=rms(none);
            check(w<0.01&&n>0.1&&Math.abs(n-pl)<1e-9&&d>0.1,"the car's 끔 · 0 % no longer silence the phone: was "+w+" now "+n+" (= the car's voice at 100 % "+pl+"), no car "+d);}
        System.out.println("PASS SoundSettingsTest: dashboard keys and ranges, car takes them at 0 km/h, preview to synth input, the phone's engine sound never silenced by the car");
    }
}
