package com.veloster.vehicle;

import java.util.Arrays;

/** FloatSettings' plain copies (the phone's 플로팅 sheet, the car's edit checks) = FloatPanel's and FloatSkin's own. */
public final class FloatSettingsTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] a)throws Exception{
        check(Arrays.equals(FloatSettings.row("float_shape").names,FloatPanel.SHAPE_NAMES)&&FloatPanel.SHAPE_NAMES.length==FloatPanel.LAST_SHAPE+1,"shapes");
        check(Arrays.equals(FloatSettings.row("float_size").names,FloatPanel.SIZE_NAMES),"sizes");
        check(Arrays.equals(FloatSettings.row("float_alpha").names,FloatPanel.ALPHA_NAMES),"alpha");
        {SoundSettings.Row r=FloatSettings.row("float_scale");   // 배율: the car's range and step, 100 = as before
         check(r.min==FloatPanel.SCALE_MIN&&r.max==FloatPanel.SCALE_MAX&&r.step==FloatPanel.SCALE_STEP&&r.def==100,"scale range");
         check(FloatPanel.cleanScale(95)==100&&FloatPanel.cleanScale(10)==80&&FloatPanel.cleanScale(400)==150&&FloatPanel.cleanScale(130)==130,"scale clean");}
        check(Arrays.equals(FloatSettings.row("float_graph_0").names,FloatPanel.GRAPH_NAMES),"graphs");
        check(Arrays.equals(FloatSettings.row("float_dn").names,SettingsLayout.F_DN_NAMES),"day / night");
        check(FloatSettings.MAX_CELLS==FloatPanel.MAX_CELLS&&FloatSettings.row("float_count").max==FloatPanel.MAX_CELLS,"cells");
        check(Arrays.equals(FloatSettings.row("float_skin_day").names,FloatSkin.NAMES),"skins");
        check(FloatSettings.WHITE==FloatSkin.WHITE&&FloatSettings.row("float_skin_day").def==FloatSettings.WHITE,"the day look");
        SoundSettings.Row c=FloatSettings.row("float_cell_0");
        int nc=FloatSettings.CALC.length+FloatPanel.TRAIN.length+1;   // the 계산 값, then the 파워트레인 칸 and 배터리 종합
        check(c.vals.length==1+Telemetry.LABELS.length+4+nc&&c.vals[0]==-1,"cell choices: 자동, the short list, every other signal, four pseudo, the 계산 값");
        for(int i=0;i<FloatPanel.CHOICES.length;i++)check(c.vals[i+1]==FloatPanel.CHOICES[i]&&c.names[i+1].equals(FloatPanel.CHOICE_NAMES[i]),"cell "+i);
        for(int s=0;s<Telemetry.LABELS.length;s++)check(c.index(s)>0,"every signal the car's chooser offers is taken from the phone: "+s);
        int e=c.vals.length-nc;
        check(c.vals[e-4]==FloatPanel.QUAD_P&&c.vals[e-3]==FloatPanel.QUAD_T&&c.vals[e-2]==FloatPanel.DCT2&&c.vals[e-1]==FloatPanel.WX,"pseudo");
        for(int i=e-4;i<c.vals.length;i++)check(c.names[i].equals(FloatPanel.name(c.vals[i]))&&FloatPanel.pseudo(c.vals[i]),"pseudo / 계산 값 names "+c.names[i]);
        {VehicleProfile pr=VehicleProfile.PETROL_DCT;   // the car's chooser (and the phone's, the same lists): every listed value is one the car takes, the 계산 값 in their groups
         java.util.Set<Integer> seen=new java.util.HashSet<Integer>();
         for(int g:FloatPanel.groups(pr))for(int s:FloatPanel.group(g,pr)){check(c.index(s)>0,"listed "+s+" is accepted");seen.add(s);
             check(s!=Telemetry.RETIRED_77,"no retired slot");}
         for(int s:new int[]{Telemetry.DCT_LIFE_ODD,Telemetry.DCT_LIFE_EVEN})check(seen.contains(s)==Telemetry.DCT_LIFE_KNOWN,"DCT clutch life listed: "+s);
         check("78".equals(FloatPanel.valText(null,Telemetry.DCT_LIFE_ODD,77.778f))&&"—".equals(FloatPanel.valText(null,Telemetry.DCT_LIFE_ODD,Float.NaN)),"clutch life in a floating cell: whole percent");
         check(seen.contains(FloatPanel.BAT4)&&FloatPanel.groupOf(FloatPanel.BAT4)==Tiles.groupOf(Telemetry.BAT_VOLTAGE),"배터리 종합 listed with the battery");
         for(int s:FloatSettings.CALC)check(seen.contains(s),"계산 값 listed: "+s);
         for(int s:new int[]{FloatPanel.READY,FloatPanel.SLIP2,FloatPanel.UPDN})check(seen.contains(s),"파워트레인 칸 listed on a 7DCT: "+s);
         check(!seen.contains(FloatPanel.MATCH),"no 레브 매칭 on a 7DCT");
         for(int g:FloatPanel.groups(pr))check(FloatPanel.group(g,pr).length<=SettingsLayout.S_MAX_VALUES,"7DCT group "+g+" fits the car's sheet");
         check(FloatPanel.group(Tiles.groupOf(Telemetry.AVG_FUEL),pr).length<=SettingsLayout.S_MAX_VALUES&&FloatPanel.group(Tiles.groupOf(7),pr).length<=SettingsLayout.S_MAX_VALUES,"fits the car's sheet");
         for(int g:FloatPanel.groups(VehicleProfile.of(VehicleProfile.Fuel.DIESEL,VehicleProfile.Trans.MT)))check(FloatPanel.group(g,VehicleProfile.of(VehicleProfile.Fuel.DIESEL,VehicleProfile.Trans.MT)).length<=SettingsLayout.S_MAX_VALUES,"diesel 6MT fits");}
        {VehicleProfile mt=VehicleProfile.PETROL_MT;java.util.Set<Integer> seen=new java.util.HashSet<Integer>();   // a 6MT: up / down and the rev match, no DCT cells
         for(int g:FloatPanel.groups(mt))for(int s:FloatPanel.group(g,mt))seen.add(s);
         check(seen.contains(FloatPanel.UPDN)&&seen.contains(FloatPanel.MATCH)&&!seen.contains(FloatPanel.READY)&&!seen.contains(FloatPanel.SLIP2),"6MT 파워트레인 칸");
         VehicleProfile dm=VehicleProfile.of(VehicleProfile.Fuel.DIESEL,VehicleProfile.Trans.MT);seen.clear();   // a diesel before its gears are learned: no gear rpm to show
         for(int g:FloatPanel.groups(dm))for(int s:FloatPanel.group(g,dm))seen.add(s);
         check(!seen.contains(FloatPanel.UPDN)&&!seen.contains(FloatPanel.MATCH),"diesel without learned ratios: no gear rpm cells");}
        {VehicleProfile pr=VehicleProfile.PETROL_DCT;Telemetry.Sample[] q=new Telemetry.Sample[Telemetry.LABELS.length];   // 파워트레인 칸 from a frame's readings: 3rd at 62 km/h, 4th waiting
         for(int i=0;i<q.length;i++)q[i]=new Telemetry.Sample(Float.NaN,false,false,false,false,0);
         float[] pk=GearRpm.fill(pr,null,new float[9]);float kmh=62;
         float[][] v={{8,3},{7,kmh},{Telemetry.DCT_SHAFT_ODD,kmh*pk[3]},{Telemetry.DCT_SHAFT_EVEN,kmh*pk[4]},{Telemetry.DCT_SLIP_ODD,-12},{Telemetry.DCT_SLIP_EVEN,850}};
         for(float[] x:v)q[(int)x[0]]=new Telemetry.Sample(x[1],true,false,true,false,0);
         FloatPanel.track(0,q,pr,1000);
         float r=FloatPanel.value(q,FloatPanel.READY);check(r==4&&"4".equals(FloatPanel.valText(q,FloatPanel.READY,r)),"대기 단 4: "+r);
         r=FloatPanel.value(q,FloatPanel.SLIP2);check(r==850&&"•12·850".equals(FloatPanel.valText(q,FloatPanel.SLIP2,r)),"슬립 •12·850: the odd clutch drives");
         Telemetry.Sample[] ev=q.clone();ev[Telemetry.DCT_SLIP_ODD]=new Telemetry.Sample(-850,true,false,true,false,0);ev[Telemetry.DCT_SLIP_EVEN]=new Telemetry.Sample(3,true,false,true,false,0);
         check("850·3•".equals(FloatPanel.valText(ev,FloatPanel.SLIP2,FloatPanel.value(ev,FloatPanel.SLIP2))),"the even clutch closed: the dot on the right");
         ev[Telemetry.GEAR_SELECTOR]=new Telemetry.Sample(2,true,false,true,false,0);check("850·3".equals(FloatPanel.valText(ev,FloatPanel.SLIP2,FloatPanel.value(ev,FloatPanel.SLIP2))),"N: no dot");
         String up=Telemetry.format("%.0f",Math.round(kmh*pk[4]/50f)*50f),dn=Telemetry.format("%.0f",Math.round(kmh*pk[2]/50f)*50f);
         r=FloatPanel.value(q,FloatPanel.UPDN);String t=FloatPanel.valText(q,FloatPanel.UPDN,r);check(t.equals(up+"·"+dn),"올림·내림 "+t);
         check(FloatPanel.level(FloatPanel.UPDN,r)==(r>=pr.redline?2:0),"down past the redline is red");
         q[8]=new Telemetry.Sample(7,true,false,true,false,0);r=FloatPanel.value(q,FloatPanel.UPDN);t=FloatPanel.valText(q,FloatPanel.UPDN,r);
         check(t.startsWith("—·"),"top gear: no gear up "+t);
         check("—".equals(FloatPanel.valText(q,FloatPanel.READY,FloatPanel.value(q,FloatPanel.READY))),"7th: shafts do not match, no ready gear");
         q[8]=new Telemetry.Sample(Float.NaN,false,false,false,false,0);check("—".equals(FloatPanel.valText(q,FloatPanel.UPDN,FloatPanel.value(q,FloatPanel.UPDN))),"no gear: —");
         VehicleProfile mt=VehicleProfile.PETROL_MT;float[] mk=GearRpm.fill(mt,null,new float[9]);q[8]=new Telemetry.Sample(3,true,false,true,false,0);FloatPanel.track(0,q,mt,1000);
         r=FloatPanel.value(q,FloatPanel.MATCH);check(r==Math.round(kmh*mk[2]/50f)*50f,"레브 매칭 = 2nd at this speed "+r);
         check(FloatPanel.kilo("2400·5050",99).equals("2.4·5.1")&&FloatPanel.kilo("2400·5050",30).equals("24·51")&&FloatPanel.kilo("—·5050",99).equals("—·5.1")&&FloatPanel.kilo("98·91",9).equals("98·91")&&FloatPanel.kilo("1012.5",9).equals("1012.5")&&FloatPanel.kilo("4,120",9).equals("4,120"),"8-bit thousands: "+FloatPanel.kilo("2400·5050",99));}
        {SoundSettings.Row lb=FloatSettings.row("float_lyric_bar");   // 가사 막대: the cells' readings (no 자동, no pseudo), RPM by default
         check(lb!=null&&lb.def==0&&java.util.Arrays.equals(lb.vals,FloatPanel.CHOICES)&&Arrays.equals(lb.names,FloatPanel.CHOICE_NAMES),"lyric bar row = CHOICES");
         check(FloatPanel.cleanLyricBar(Telemetry.BOOST)==Telemetry.BOOST&&FloatPanel.cleanLyricBar(FloatPanel.QUAD_P)==0&&FloatPanel.cleanLyricBar(-1)==0,"lyric bar clean");
         check(CarOutlet.synced("float_lyric_bar"),"lyric bar synced to the phone");}
        check(FloatSettings.row("float_hide_button").def==1&&FloatSettings.row("float_count").def==4&&FloatSettings.row("float_size").def==1&&FloatSettings.row("float_dn").def==2,"defaults = loadFloat's");
        check((FloatSettings.row("float_power_strip")!=null)==SettingsLayout.POWER_ON,"power strip row with POWER_ON");
        // 단속 표시 칸: the row (default 맨 아래 칸) and which cell the camera takes
        SoundSettings.Row cr=FloatSettings.row("float_cam_slot");check(cr!=null&&cr.def==FloatSettings.CAM_LAST&&cr.ok(-1)&&cr.ok(FloatSettings.CAM_LAST),"cam slot row");
        int cs0=FloatPanel.camSlot;
        FloatPanel.camSlot=FloatSettings.CAM_LAST;check(FloatPanel.camSlotIn(FloatPanel.CARD,4)==3&&FloatPanel.camSlotIn(FloatPanel.STRIP,2)==1&&FloatPanel.camSlotIn(FloatPanel.PILL,4)==1,"맨 아래 = the last cell shown");
        check(FloatPanel.camSlotIn(FloatPanel.MUSIC,2)==0,"음악: its named first reading");
        FloatPanel.camSlot=1;check(FloatPanel.camSlotIn(FloatPanel.CARD,4)==1&&FloatPanel.camSlotIn(FloatPanel.CARD,1)==0&&FloatPanel.camSlotOn(FloatPanel.CARD,4,1),"a cell, kept inside the count");
        FloatPanel.camSlot=-1;check(FloatPanel.camSlotIn(FloatPanel.CARD,4)==-1&&!FloatPanel.camSlotOn(FloatPanel.CARD,4,3),"끔");
        // the window redraws when the warning starts, moves on or ends, not while it stays the same
        FloatPanel.camSlot=FloatSettings.CAM_LAST;int s0=FloatPanel.shape;FloatPanel.shape=FloatPanel.CARD;Telemetry.Sample[] q=FloatPanel.example();long t=5_000_000;
        FloatPanel.tick(4,1,q,VehicleProfile.PETROL_DCT,t);FloatPanel.tick(4,1,q,VehicleProfile.PETROL_DCT,t);
        SpeedCam.set(SpeedCam.parse("[Camera][1] [pos:0 rd:230 spdLmt:70 chkType:0]"),t);check(FloatPanel.tick(4,1,q,VehicleProfile.PETROL_DCT,t+10),"camera on: redraw");
        check(!FloatPanel.tick(4,1,q,VehicleProfile.PETROL_DCT,t+20),"same camera: no redraw");
        SpeedCam.set(SpeedCam.parse("[Camera][1] [pos:0 rd:180 spdLmt:70 chkType:0]"),t+30);check(FloatPanel.tick(4,1,q,VehicleProfile.PETROL_DCT,t+40),"nearer: redraw");
        check(FloatPanel.tick(4,1,q,VehicleProfile.PETROL_DCT,t+30+SpeedCam.STALE_MS+1),"passed: back to the reading");
        SpeedCam.set(SpeedCam.NONE,0);FloatPanel.shape=s0;FloatPanel.camSlot=cs0;
        System.out.println("PASS FloatSettingsTest: the phone's floating rows = FloatPanel / FloatSkin / SettingsLayout");
    }
}
