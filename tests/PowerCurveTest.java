import com.veloster.vehicle.PowerCurve;

/** The 출력·토크 screen's data: the learned curve (hard pulls only, best per 100 rpm), peak and band, and the full-throttle run recorder. */
public final class PowerCurveTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static float tqx(int k){return k<3000?150+(k-2000)*0.12f:k<4500?270:270-(k-4500)*0.06f;}   // 150 N·m at 2000 up to a 270 plateau
    static float tq(float rpm){return 300-Math.abs(rpm-3900)*0.06f;}   // a made-up curve peaking at 3900
    public static void main(String[] args){
        PowerCurve c=new PowerCurve();
        c.learn(3950,250,200,30,90);check(c.bins()==0,"pedal at 30 % is not a hard pull");
        c.learn(3950,250,200,90,40);check(c.bins()==0,"a torque cut (TQI 40) is not a hard pull");
        for(int r=1500;r<=6500;r+=50)c.learn(r,tq(r),tq(r)*r/7025f,90,80);
        check(c.bins()==51,"bins 1500..6500: "+c.bins());
        c.learn(3950,tq(3950)-20,0,90,80);check(c.tq[29]==tq(3900),"a bin keeps its best, a weaker pull does not lower it");
        float[] pk=PowerCurve.peak(PowerCurve.smooth(c.tq));check(Math.abs(pk[1]-3950)<=100&&pk[0]>295,"torque peak near 3900: "+pk[0]+" @"+pk[1]);
        check(Float.isNaN(PowerCurve.at(c.tq,1000)),"no value where nothing was learned");
        check(Math.abs(PowerCurve.at(c.tq,3950)-tq(3950))<4,"value between bins");
        float[] b=PowerCurve.band(PowerCurve.smooth(c.tq),0.95f);check(b[0]<3950&&b[1]>3950&&b[1]-b[0]>=400&&b[1]-b[0]<=1400,"95 % band around the peak: "+b[0]+"-"+b[1]);
        // runs: a pull from a standstill: 0-100 and 60-120, a DCT shift lift (0.5 s) in the middle
        PowerCurve p=new PowerCurve();long t=0;float v=0;com.veloster.vehicle.DriveStats ds=new com.veloster.vehicle.DriveStats();   // 0-100 is DriveStats' (owner 12-18)
        for(int i=0;i<30;i++){p.frame(t,2000,200,100,10,0);ds.update(t,0,t,2000,0,0,0,t,90);t+=40;}
        check(!p.recording()&&p.last==null,"a light pedal records nothing");
        for(int i=0;i<400;i++){
            boolean lift=i>=150&&i<162;   // 0.48 s
            p.frame(t,3000+i*10,250,150,lift?0:95,v);ds.update(t,v,t,3000+i*10,0,0,0,t,90);p.launch(ds.launchAt,ds.launch100);if(!ds.running[3])p.rolling(ds.runStart[3],ds.last[3]);   // as VehicleDash.powerTick
            if(i==9)check(p.recording(),"recording after 0.3 s of pedal");
            v+=lift?0.1f:0.45f;t+=40;
        }
        check(p.recording()&&p.cur.t0100>5&&p.cur.t0100<10,"a short lift keeps the run: 0-100 "+p.cur.t0100);
        check(p.cur.t0100==ds.launch100&&ds.launch100==ds.last[0],"the run's 0-100 is DriveStats': "+p.cur.t0100+" vs "+ds.launch100);
        check(p.cur.t60120>2&&p.cur.t60120<7&&p.cur.t60120==ds.last[3],"60-120 is DriveStats' too (all_dup 10A): "+p.cur.t60120+" vs "+ds.last[3]);
        for(int i=0;i<50;i++){p.frame(t,3000,0,0,0,v);t+=40;}
        check(!p.recording()&&p.last!=null&&p.best==p.last,"a lift of 1.2 s+ ends the run");
        float ps=p.last.peakPs;
        PowerCurve.Run r=p.last;check(r.peakPs==150&&r.n>300,"run keeps its peak and samples: "+r.n);
        for(int i=0;i<10;i++){p.frame(t,3000,250,100,95,50);t+=40;}for(int i=0;i<60;i++){p.frame(t,3000,0,0,0,50);t+=40;}
        check(p.last==r,"a 0.4 s blip is not a run, the last one is kept: "+p.last.peakPs+" vs "+ps);
        // saved form: the curve and the best run survive encode -> decode; junk is refused and changes nothing
        String enc=p.encode();PowerCurve q2=new PowerCurve();
        check(q2.decode(enc)&&q2.best!=null&&Math.abs(q2.best.peakPs-p.best.peakPs)<0.1f&&Math.abs(q2.best.t0100-p.best.t0100)<0.01f&&q2.best.n<=PowerCurve.KEEP+1,"a saved best run reads back: "+q2.best.n+" points");
        check(q2.bins()==p.bins()&&q2.bestVersion>0,"the curve reads back");
        check(q2.encode().equals(enc),"read back and written again: the same text");
        {PowerCurve w=new PowerCurve();w.decode(enc);PowerCurve.Copy k=w.copy();w.best.peakPs=1;w.best.rpm[0]=1;w.learn(3000,900,900,90,80);check(k.text().equals(enc)&&!w.encode().equals(enc),"a copy's text is the curve of then, learning on meanwhile");}
        check(enc.length()<12000,"one preference stays small: "+enc.length());
        PowerCurve q3=new PowerCurve();q3.learn(3000,250,100,90,80);int v0=q3.version;
        check(!q3.decode("junk")&&!q3.decode("1|1,2|3|")&&!q3.decode("9|"+enc.substring(2))&&q3.version==v0&&q3.bins()==1,"junk is refused, nothing changed");
        q3.reset();check(q3.bins()==0&&q3.best==null&&q3.last==null&&q3.version>v0&&q3.bestVersion>0,"곡선·기록 지우기 clears the curve and the runs");
        PowerCurve e0=new PowerCurve();check(new PowerCurve().decode(e0.encode())&&!new PowerCurve().encode().contains(";"),"an empty curve round-trips");
        // taps: the strip picks its tab, the halves step round the five tabs, the header and below the body are none
        check(PowerCurve.tabAt(0,16+152*2+50,52+20)==2&&PowerCurve.tabAt(3,30,52+20)==0&&PowerCurve.tabAt(1,5,52+20)==-1&&PowerCurve.tabAt(1,16+152*5+4,52+20)==-1&&PowerCurve.tabAt(0,16+152*4+50,52+20)==4,"a tap on the strip picks its tab");
        check(PowerCurve.tabAt(0,600,300)==1&&PowerCurve.tabAt(3,600,300)==4&&PowerCurve.tabAt(4,600,300)==0&&PowerCurve.tabAt(0,100,300)==4&&PowerCurve.tabAt(2,100,300)==1&&PowerCurve.tabAt(1,399,300)==0&&PowerCurve.tabAt(1,400,300)==2,"right half = next tab, left half = previous, round the ends (400 is right)");
        check(PowerCurve.tabAt(0,600,30)==-1&&PowerCurve.tabAt(0,600,52+430)==-1,"the header and what is below the body are no tab taps");
        check(!PowerCurve.onBody(52+20)&&PowerCurve.onBody(52+60)&&!PowerCurve.onBody(20)&&PowerCurve.onBody(300),"a long press clears only from under the strip (never from the strip: a tab tap is no hold)");
        // RPM 바에 토크 농담: counts per bin, nothing shown until 30 % of 2000..(redline - 500) is sure, then lit fades where torque is weak
        PowerCurve zb=new PowerCurve();PowerCurve.Shade z0=zb.shade(6500);
        check(!z0.shown&&z0.pct==0&&z0.lit(4000)==1&&z0.tint(4000)==0&&zb.shade(6500)==z0,"nothing learned: the bars as before, the same shade next frame");
        for(int k=1500;k<6500;k+=100){float nm=tqx(k);zb.learn(k+50,nm,nm*(k+50)/7022f,95,85);}
        PowerCurve.Shade z1=zb.shade(6500);
        check(!z1.shown&&z1.lit(3000)==1&&z1.pct==0,"one pull: not sure yet, the bars as before");
        zb.learn(3050,200,90,50,40);zb.learn(3050,200,90,95,30);check(zb.cnt[20]==1,"partial load and torque cuts are not counted: "+zb.cnt[20]);
        for(int n=0;n<PowerCurve.CONF_N;n++)for(int k=2000;k<4000;k+=100)zb.learn(k+50,tqx(k),100,95,85);   // bins 2000..3900: 20 of the 40
        PowerCurve.Shade z2=zb.shade(6500);
        check(z2.shown&&z2.pct==50,"half learned: shown, "+z2.pct+" %");
        check(z2.lit(3500)==1&&z2.tint(3500)==1,"full torque, sure: the bar's own colour, the track fully tinted");
        check(z2.lit(2050)<0.5f&&z2.tint(2050)<0.25f,"weak torque (150 of 270), sure: faint lit, no tint: "+z2.lit(2050));
        check(z2.lit(5000)==1&&z2.tint(5000)<=0.0625f,"a bin seen once: near the plain bar: "+z2.lit(5000)+" / "+z2.tint(5000));
        zb.learn(3550,260,100,95,85);check(zb.shade(6500)==z2,"a sample that changes nothing shown keeps the same object (no rebuild)");
        check(zb.learned(6500)==.5f,"learned share");
        PowerCurve zc=new PowerCurve();check(zc.decode(zb.encode())&&java.util.Arrays.equals(zc.cnt,zb.cnt)&&zc.shade(6500).pct==50,"the counts are saved");
        String v1="1|"+zb.encode().substring(2,zb.encode().lastIndexOf('|'));PowerCurve zd=new PowerCurve();
        check(zd.decode(v1)&&zd.cnt[20]==PowerCurve.CONF_N/2&&zd.cnt[0]==0,"a curve saved before the counts reads half sure");
        zb.reset();check(zb.cnt[20]==0&&!zb.shade(6500).shown,"곡선·기록 지우기 clears the counts");
        System.out.println("PowerCurveTest ok, "+checks+" checks");
    }
}
