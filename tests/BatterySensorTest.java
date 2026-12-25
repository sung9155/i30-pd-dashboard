import com.veloster.vehicle.CarModel;
import com.veloster.vehicle.OverviewLayout;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.Tiles;
import com.veloster.vehicle.VehicleProfile;

/** 배터리 센서 (hscan 0x00 = BAT11, owner 12-23): what a frame gives, which are thrown away, which of the two voltages shows and
 *  that it does not hop between them. Every figure is made up. */
public final class BatterySensorTest {
    static final int SOC=Telemetry.BAT_SOC,V=Telemetry.BAT_VOLTAGE,A=Telemetry.BAT_CURRENT,T=Telemetry.BAT_TEMP;
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** A frame: amps, %, volts, °C, bytes 6 and 7. */
    static byte[] f(double amp,int soc,double volt,double temp,int b6,int b7){
        int a=(int)Math.round((amp+327)*100),v=(int)Math.round((volt-6)*1000),t=(int)Math.round((temp+40)*2);
        return new byte[]{(byte)a,(byte)(a>>8),(byte)soc,(byte)v,(byte)(v>>8&63|(t&3)<<6),(byte)(t>>2&127|0x80),(byte)b6,(byte)b7};}
    static byte[] ems14(double volt){return new byte[]{(byte)0xd8,0,0,(byte)Math.round(volt*10),0,0,0,0};}
    static void bat(Telemetry m,byte[] b,long t){m.hscanPd(0xc7,0x00,b,t);}
    static void ecu(Telemetry m,double volt,long t){m.hscanPd(0xc7,0x0a,ems14(volt),t);}
    static float v(Telemetry m,int s,long t){Telemetry.Sample x=m.sample(s,t);return x.valid?x.value:Float.NaN;}
    static void near(float got,double want,String s){check(Math.abs(got-want)<0.011,s+": "+got+", not "+want);}

    public static void main(String[] x){
        CarModel.use("pd_kr");
        // the layout, bit by bit: 3.6 A, 64 %, 14.208 V, 26 °C, not settled
        Telemetry m=new Telemetry();bat(m,new byte[]{0x24,(byte)0x81,0x40,0x10,0x20,(byte)0xa1,-1,-1},1000);
        near(v(m,SOC,1000),64,"charge");near(v(m,A,1000),3.5,"current, half amps");near(v(m,V,1000),14.2,"voltage, tenths");near(v(m,T,1000),26,"temperature");
        check("충전율 참고".equals(Telemetry.name(SOC))&&v(m,Telemetry.BAT_REF,1000)==1,"FF FF: 참고");
        check("배터리 SOC".equals(Telemetry.LABELS[SOC])&&"배터리 SOC".equals(Telemetry.key(SOC)),"the outlet's key stays");
        m=new Telemetry();bat(m,f(-12.3,81,12.61,-7.5,100,101),1000);
        near(v(m,SOC,1000),81,"charge");near(v(m,A,1000),-12.5,"discharging is minus");near(v(m,T,1000),-7.5,"frost");
        check("배터리 충전율".equals(Telemetry.name(SOC))&&v(m,Telemetry.BAT_REF,1000)==0,"a settled sensor: no 참고");
        check("-12.5".equals(Tiles.text(A,-12.5f))&&"+4.0".equals(Tiles.text(A,4))&&"78".equals(Tiles.text(SOC,78))&&"—".equals(Tiles.text(SOC,Float.NaN)),"texts");
        for(int s=0;s<=255;s++)for(float q=0;q<=100;q+=25)check(Tiles.level(SOC,q)==0&&Tiles.level(A,q-50)==0&&Tiles.level(T,q-40)==0,"no warning colour");
        // frames that make no sense, whole: nothing on screen, 0x0a's voltage kept
        Object[][] bad={{"0 %",f(1,0,14,20,0,0)},{"101 %",f(1,101,14,20,0,0)},{"255",f(1,255,14,20,-1,-1)},{"7.9 V",f(1,60,7.9,20,-1,-1)},{"16.1 V",f(1,60,16.1,20,-1,-1)},
            {"all 0",new byte[8]},{"all FF",new byte[]{-1,-1,-1,-1,-1,-1,-1,-1}},{"SOH fault",f(1,60,14,20,0x80,0)},{"error bit",f(1,60,14,20,100,0x80)},{"half FF",f(1,60,14,20,-1,0)}};
        for(Object[] b:bad){m=new Telemetry();bat(m,(byte[])b[1],1000);ecu(m,13.9,1000);
            for(int s:new int[]{SOC,A,T})check(Float.isNaN(v(m,s,1000)),b[0]+": "+Telemetry.LABELS[s]+" shown");near(v(m,V,1000),13.9,b[0]+": 0x0a's voltage");}
        m=new Telemetry();bat(m,f(1,1,8,20,0,0),1000);near(v(m,SOC,1000),1,"1 % and 8 V are readings");m=new Telemetry();bat(m,f(1,100,16,20,0,0),1000);near(v(m,SOC,1000),100,"100 % and 16 V too");
        byte[] c=f(0,60,14,20,0,0);c[0]=c[1]=0;m=new Telemetry();bat(m,c,1000);check(Float.isNaN(v(m,A,1000))&&v(m,SOC,1000)==60,"current 0x0000 is none");
        c[0]=c[1]=-1;bat(m,c,1100);check(Float.isNaN(v(m,A,1100)),"0xffff is none");
        m=new Telemetry();bat(m,f(1,60,14,90,0,0),1000);check(Float.isNaN(v(m,T,1000)),"90 °C is no battery");
        m.hscanPd(0xc7,0x00,new byte[7],1100);m.hscanPd(0xc6,0x00,f(1,70,14,20,0,0),1100);near(v(m,SOC,1100),60,"another length or CID is ignored");
        // the shown digits rest under the sensor's jitter (±5 A, ±0.05 V at 10 Hz) and follow a real change
        m=new Telemetry();java.util.Random r=new java.util.Random(7);int flips=0;float was=Float.NaN;long t=1000;
        for(int i=0;i<1200;i++,t+=100){bat(m,f(6+r.nextGaussian()*2,70,14.23+(r.nextDouble()-.5)*.1,20,-1,-1),t);ecu(m,13.9,t);float n=v(m,V,t);if(i>50&&n!=was)flips++;was=n;}
        check(flips<=2,"14.23 V ± 0.05 rests: "+flips+" changes in 2 min");near(was,14.2,"and is 14.2");check(Math.abs(v(m,A,t)-6)<=1.5,"about 6 A: "+v(m,A,t));
        for(int i=0;i<300;i++,t+=100)bat(m,f(-20,70,12.4,20,-1,-1),t);near(v(m,V,t),12.4,"follows a drop");near(v(m,A,t),-20,"and the current");
        // the sensor goes silent: its voltage stays 10 s, then 0x0a's; back only after 5 s of frames; no hop between
        java.util.List<Float> seen=new java.util.ArrayList<Float>();
        m=new Telemetry();t=1000;boolean on;
        for(int i=0;i<600;i++,t+=100){on=i<100||i>=300&&i<320||i>=400;if(on)bat(m,f(5,70,14.2,20,-1,-1),t);ecu(m,13.8,t);
            float n=v(m,V,t);if(seen.isEmpty()||seen.get(seen.size()-1)!=n)seen.add(n);
            if(i==198)near(n,14.2,"silent 9.9 s");if(i==202)near(n,13.8,"silent over 10 s");if(i==319)near(n,13.8,"2 s of frames is not back");if(i==449)near(n,13.8,"4.9 s neither");if(i==452)near(n,14.2,"5 s is");
            if(i==150)check(Float.isNaN(v(m,A,t))&&v(m,SOC,t)==70,"silent 5 s: the current is —, the charge stays a minute");}
        check(seen.size()==3,"three voltages shown, not a flicker: "+seen);
        check(Float.isNaN(v(m,SOC,t+61000))&&Float.isNaN(v(m,V,t+61000)),"hscan silent a minute: —");
        // no such sensor: 0x0a alone, as before
        m=new Telemetry();ecu(m,13.9,1000);near(v(m,V,1000),13.9,"0x0a alone");check(!m.sample(SOC,1000).seen,"no charge");
        // offered on the PD only: another model's 0x00 may be anything
        check(!Telemetry.noSource(SOC)&&!Telemetry.noSource(A)&&!Telemetry.noSource(T)&&Telemetry.noSource(Telemetry.BAT_REF),"on the lists; the 참고 flag is not");
        int[] g=Tiles.group(Tiles.groupOf(SOC),VehicleProfile.PETROL_DCT,true);int hit=0;for(int s:g)if(s==SOC||s==A||s==T)hit++;else check(s!=Telemetry.BAT_REF,"flag listed");check(hit==3,"전기 · 차체 lists the three");
        for(String car:new String[]{"ad_kr","jsn_kr"}){CarModel.use(car);m=new Telemetry();bat(m,f(5,70,14.2,20,0,0),1000);ecu(m,13.9,1000);
            check(!m.sample(SOC,1000).seen&&!m.sample(A,1000).seen,car+": 0x00 not read");near(v(m,V,1000),13.9,car+": 0x0a's voltage");
            check(Telemetry.noSource(SOC)&&Telemetry.noSource(A)&&Telemetry.noSource(T),car+": not on the lists");}
        CarModel.use("js_kr");m=new Telemetry();bat(m,f(5,70,14.2,20,0,0),1000);check(m.sample(SOC,1000).seen&&!Telemetry.noSource(SOC),"js_kr: read, all it sends is shown (owner 12-25)");
        CarModel.use("pd_kr");
        // the default overview is as before; an older one keeps its cards, the new three wait at its end, off
        OverviewLayout o=new OverviewLayout();check(o.isDefault()&&o.count()==20&&!o.on(SOC)&&!o.on(A)&&!o.on(T),"off at first");
        o.load("7,0,8,9,10,2,1,29,14,13,17,11,12,18,22,26!,27,66,74,15,89");check(o.count()==20&&o.on(Telemetry.GRADE)&&!o.on(SOC)&&o.all()==24,"an older save");
        o.on(A,true);String s=o.save();OverviewLayout p=new OverviewLayout();p.load(s);check(p.on(A)&&p.save().equals(s)&&OverviewLayout.ok(s),"round trip "+s);
        check(OverviewLayout.listRect(23)[3]<=480&&OverviewLayout.listAt(500,OverviewLayout.listRect(23)[1]+5)==23,"24 rows on the page");
        System.out.println("PASS BatterySensorTest");
    }
}
