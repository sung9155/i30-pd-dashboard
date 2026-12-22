import com.veloster.vehicle.DriveStats;
import com.veloster.vehicle.PowerCurve;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.TestShortcut;

/** 시험용 바로가기: set's types, and the made-up launch gives 기록 · 드래그 their 0-100 through the same DriveStats as a drive. */
public final class TestShortcutTest {
    public static void main(String[] args){
        assert TestShortcut.typed(Boolean.FALSE,"true").equals(Boolean.TRUE);
        assert TestShortcut.typed(null,"3").equals(3)&&TestShortcut.typed(7,"3").equals(3);
        assert TestShortcut.typed(1.5f,"2").equals(2f)&&TestShortcut.typed(null,"0.5").equals(.5f);
        assert TestShortcut.typed("n","3").equals("3")&&TestShortcut.typed(null,"n").equals("n");

        Telemetry t=new Telemetry();DriveStats s=new DriveStats();PowerCurve pc=new PowerCurve();
        for(long ms=0;ms<=TestShortcut.LAUNCH_END_S*1000;ms+=81){
            float[] v=TestShortcut.launchAt(ms/1000f);
            for(int i=0;i<v.length;i++){t.tm(TestShortcut.LAUNCH_SIGS[i],v[i],true,ms);assert !Float.isNaN(v[i]);}
            assert v[0]<=6500&&v[2]>=1&&v[2]<=7;
            Telemetry.Sample[] q=t.snapshot(ms);s.update(q,ms);
            pc.learn(ms,q[0].value,q[Telemetry.TORQUE].value,q[Telemetry.POWER].value,q[9].value,q[Telemetry.ENGINE_LOAD].value);   // as VehicleDash.powerTick
            pc.frame(ms,q[0].value,q[Telemetry.TORQUE].value,q[Telemetry.POWER].value,q[9].value,q[7].value);pc.launch(s.launchAt,s.launch100);
        }
        assert TestShortcut.launchKmh(TestShortcut.LAUNCH_END_S)==0&&TestShortcut.launchKmh(1)==0;
        assert s.launch100>7&&s.launch100<10:"0-100 "+s.launch100;
        assert s.launch60>3&&s.launch60<s.launch100:"0-60 "+s.launch60;
        // 드래그's tree: green 3.5 s after the stop (1.5 + 2): the launch moves after it, no jump start (12-19 K88: -1.95 s, no times)
        assert TestShortcut.launchKmh(3.6f)==0&&TestShortcut.launchKmh(TestShortcut.HOLD_S+0.2f)>0;
        assert pc.last!=null&&pc.last.t0100==s.launch100:"풀가속's run takes the launch's 0-100: "+(pc.last==null?"no run":pc.last.t0100+" vs "+s.launch100);

        // hscan cut: the fast values go "—" FAST_STALE_MS into it and come back with the next block; at most MAX_S, then by itself
        TestShortcut.Cut cut=new TestShortcut.Cut();Telemetry h=new Telemetry();
        assert TestShortcut.Cut.secs(new String[]{"hscan","cut"},2)==TestShortcut.Cut.DEFAULT_S;
        assert TestShortcut.Cut.secs(new String[]{"hscan","cut","600"},2)==TestShortcut.Cut.MAX_S&&TestShortcut.Cut.secs(new String[]{"bt","cut","0"},2)==1;
        assert !cut.on(1000)&&cut.back(1000)==null&&cut.left(1000)==0;
        boolean dashed=false;
        for(long ms=8000;ms<=17000;ms+=81){
            if(ms==8000+81*25)cut.start(10000,5);   // the command, at 10 s (the first block at or after it is dropped)
            if(!cut.on(ms))h.tm(7,50,true,ms);
            boolean valid=h.sample(7,ms).valid;
            if(ms>=10000+Telemetry.FAST_STALE_MS&&ms<15000)assert !valid:"still shown "+ms;
            if(ms>=10000+Telemetry.FAST_STALE_MS&&ms<15000)dashed=true;
            if(ms>=15000||ms<10000)assert valid:"no value "+ms;
        }
        assert dashed&&!cut.on(15000)&&cut.back(15000+40).equals("5040 ms after the cut, 40 ms after the hold")&&cut.back(16000)==null;
        cut.start(0,60);assert cut.on(59999)&&!cut.on(60000);cut.start(0,60);cut.end(3000);assert !cut.on(3000)&&cut.back(3500).startsWith("3500 ms after the cut, 500");

        // rows · tap: a row named as typed, 켬 / 끔 in either language, a row's key from SettingsLayout-like constants
        assert TestShortcut.same("화면 전환 효과","화면전환효과")&&TestShortcut.same("Screen FX","screenfx")&&TestShortcut.same("열기  ›","열기")&&!TestShortcut.same("시계","로고");
        assert TestShortcut.onOff("켬")==Boolean.TRUE&&TestShortcut.onOff("OFF")==Boolean.FALSE&&TestShortcut.onOff("계기판")==null;
        assert "MODE_FX".equals(TestShortcut.key(Keys.class,3,"MODE_"))&&TestShortcut.key(Keys.class,9,"MODE_")==null;
        assert "INFO".equals(TestShortcut.key(Keys.class,7,"UNIT_","INFO"))&&"UNIT_RPM".equals(TestShortcut.key(Keys.class,6,"UNIT_","INFO"));
        assert "MODE_COLOR".equals(TestShortcut.key(Keys.class,0,"MODE_"));   // MODE_FIRST (also 0) is a stand-in, not the row
        // play: "SECONDS COMMAND" in time order, comments aside, "cut hscan 3" as "hscan cut 3", a line without a time reported
        java.util.ArrayList<String> bad=new java.util.ArrayList<String>();
        java.util.List<TestShortcut.Step> sc=TestShortcut.scenario("# 시내 주행\n0 screen 32\n\n5 music a|b|180  # 곡\n2.5 nav TURN 270 300\n30 cut hscan 3\nshot x\n40 shot race",bad);
        assert sc.size()==5&&sc.get(1).ms==2500&&sc.get(1).cmd.equals("nav TURN 270 300")&&sc.get(2).cmd.equals("music a|b|180"):"steps";
        assert sc.get(3).cmd.equals("hscan cut 3")&&sc.get(4).cmd.equals("shot race")&&bad.size()==1&&bad.get(0).equals("shot x"):"cut alias, bad line";
        // audit: off the screen, past its clip, two texts over each other; a shadow (same text, same place) is not an overlap
        java.util.List<TestShortcut.Text> tx=java.util.Arrays.asList(
            new TestShortcut.Text("ok",10,10,50,30,0,0,800,480),new TestShortcut.Text("ok",11,11,51,31,0,0,800,480),
            new TestShortcut.Text("wide",780,100,830,120,0,0,800,480),new TestShortcut.Text("cut",100,100,160,120,100,100,140,120),
            new TestShortcut.Text("A",300,300,340,320,0,0,800,480),new TestShortcut.Text("B",320,305,360,325,0,0,800,480));
        java.util.List<String> pr=TestShortcut.audit(tx,800,480);
        assert pr.size()==3&&pr.get(0).startsWith("off \"wide\"")&&pr.get(1).startsWith("cut \"cut\" [100,100 160,120] clip [100,100 140,120]")&&pr.get(2).startsWith("overlap \"A\""):"audit "+pr;
        // 12-19 night run: a second colour over a fill (the same text whole in the same place) is not cut; NumText's pieces are one text
        // a scrolling title (marquee): both copies cut by the clip, their ink past it (over other text, past the screen) neither overlap nor off
        java.util.List<String> mq=TestShortcut.audit(java.util.Arrays.asList(new TestShortcut.Text("long title",72,315,663,339,558,310,764,341),
            new TestShortcut.Text("long title",713,315,1304,339,558,310,764,341),new TestShortcut.Text("주행 시간",202,309,249,321,0,0,800,480)),800,480);
        assert mq.size()==2&&mq.get(0).startsWith("cut \"long title\" [72,315 663,339]")&&mq.get(1).startsWith("cut \"long title\" [713,315"):"marquee "+mq;
        java.util.List<String> two=TestShortcut.audit(java.util.Arrays.asList(new TestShortcut.Text("16%",613,343,645,355,0,0,800,480),
            new TestShortcut.Text("16%",613,343,645,355,592,336,604,364)),800,480);
        assert two.isEmpty():"two-tone "+two;
        TestShortcut.Text m=new TestShortcut.Text("-",335,300,338,302,0,0,800,480).with(new TestShortcut.Text("0.2",336,296,351,305,0,0,800,480));
        assert m.s.equals("-0.2")&&m.box().equals("[335,296 351,305]"):"pieces "+m.s+" "+m.box();
        System.out.println("TestShortcutTest PASS 0-60 "+s.launch60+" 0-100 "+s.launch100+" 201 m "+s.eighthS);
    }
    public static final class Keys{public static final int MODE_COLOR=0,MODE_FIRST=0,MODE_FX=3,UNIT_RPM=6,INFO=7;public static final float MODE_HEAD_H=9;}
}
