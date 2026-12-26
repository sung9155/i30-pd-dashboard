package com.veloster.vehicle;

import com.i30pd.seconddisplay.Edits;
import com.i30pd.seconddisplay.Frame;
import java.util.Map;
import java.util.Random;

/** 세컨드 디스플레이가 받는 줄이 깨져 와도 (잘린 줄·바뀐 바이트·모르는 type·다른 규약 판) Frame과 그 뒤 소비자들
 *  (RemoteState·RemoteConfig·택시·Edits) 어느 것도 예외를 던지지 않고, 다음 정상 줄로 바로 돌아온다. */
public final class SecondDisplayFuzzTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final String LABELS="{\"labels\":[\"엔진 회전수\",\"차량 속도\",\"유온\",\"부스트\"]}";
    static final String STATE="{\"seq\":8,\"at\":37777,\"fuel\":\"PETROL\",\"trans\":\"DCT\",\"shift\":true,\"leds\":3,\"downs\":0,\"v\":[705.0,42.5,88,-0.2]}";
    static final String[] LINES={
        "{\"hello\":5,\"hz\":20,\"torque\":1,\"keys\":4}",LABELS,STATE,"{\"hb\":1}","{\"pong\":1765000000000}",
        "{\"cfg\":1,\"full\":true,\"v\":{\"theme\":\"red\",\"clock_12h\":true,\"redline\":6500,\"speed_cal_ratio\":1.02}}",
        "{\"taxi\":1,\"fare\":17100,\"sur\":4200,\"hired\":true,\"ended\":false,\"km\":3.2,\"region\":\"seoul\"}",
        "{\"maint\":1,\"odo\":52000,\"today\":20261207,\"items\":{\"oil\":{\"km\":40000,\"date\":20250115,\"every_km\":8000,\"every_mo\":12,\"dot\":0,\"at\":5}},\"at\":{\"theme\":9}}",
        "{\"ack\":\"edit\",\"id\":1,\"state\":\"refused\",\"what\":\"엔진오일\",\"why\":\"날짜 오류\"}",
        "{\"ack\":\"edit\",\"id\":2,\"state\":\"waiting\",\"what\":\"theme\"}","{\"power\":1,\"c\":\""+PowerCurve.shared().encode()+"\"}"};
    public static void main(String[] a){
        com.veloster.i18n.UiText.configure("ko","ko");
        Frame f=new Frame();RemoteState rs=new RemoteState();RemoteConfig cfg=new RemoteConfig();Edits e=new Edits();
        e.setting("theme","n",1);e.setting("redline",6000,2);
        Random r=new Random(7);int fed=0;
        String[] odd={"","{","}","{}","null","{\"v\":[","{\"seq\":1,\"v\":[1,2,3,4,5,6,7,8]}","{\"later\":9,\"v\":{}}","{\"hello\":99}","{\"hello\":\"x\"}",
            "{\"labels\":[]}","{\"cfg\":1,\"v\":[1,2]}","{\"cfg\":1,\"v\":{\"theme\":7,\"redline\":\"x\"}}","{\"taxi\":\"x\"}","{\"taxi\":1,\"fare\":\"x\",\"hired\":3}",
            "{\"maint\":1,\"items\":[1],\"odo\":\"x\"}","{\"maint\":1,\"items\":{\"oil\":5,\"warp\":{\"km\":\"x\"}}}",
            "{\"ack\":\"edit\",\"id\":\"x\"}","{\"ack\":\"edit\"}","{\"ack\":\"edit\",\"id\":1e99,\"state\":null}","{\"ack\":[","\u0000\u0000{\"seq\"","{\"seq\":1,\"v\":[NaN,Infinity,1e400,\"x\"]}"};
        for(String s:odd){feed(f,rs,cfg,e,s);fed++;}
        for(String line:LINES)for(int cut=0;cut<=line.length();cut++){feed(f,rs,cfg,e,line.substring(0,cut));fed++;}   // cut at every position
        for(int n=0;n<20000;n++){   // a few bytes changed
            char[] c=LINES[r.nextInt(LINES.length)].toCharArray();int k=1+r.nextInt(3);
            String set="{}[]\":,0-9.ex\\ 한";for(int j=0;j<k;j++)c[r.nextInt(c.length)]=set.charAt(r.nextInt(set.length()));
            feed(f,rs,cfg,e,new String(c));fed++;}
        // back at once on the next good lines
        f.feed(LABELS);check(f.feed(STATE)&&f.values.get("엔진 회전수")==705.0,"a good state line after the noise");
        check(f.feed("{\"hello\":9,\"hz\":20}")==false&&f.kind==Frame.HELLO&&f.proto==9,"a newer protocol: hello read, no throw");
        check(f.feed(STATE)&&f.kind==Frame.STATE,"and its state lines still read");
        check(!f.feed("{\"seq\":1,\"v\":[1]}".replace("seq","fuel\":\"DIESEL\",\"x"))||f.kind==Frame.STATE,"odd field order");
        // fields come from this line only: a state line without "shift" is not stuck on the last one's
        f.feed(STATE);f.feed("{\"seq\":9,\"v\":[700,0,0,0]}");check(f.fields.get("shift")==null,"stale fields: "+f.fields);
        // the car's side: the phone's commands broken the same way
        String[] cmds={"{\"cmd\":\"ping\",\"t\":1765000000000}","{\"cmd\":\"taxi\",\"a\":\"button\"}","{\"cmd\":\"rec\",\"on\":true}",
            "{\"cmd\":\"edit\",\"id\":3,\"at\":5,\"maint\":\"oil\",\"km\":51000,\"date\":20261201,\"every_km\":-1,\"every_mo\":-1,\"dot\":0}",
            "{\"cmd\":\"edit\",\"id\":4,\"at\":5,\"key\":\"theme\",\"v\":\"red\"}","{\"cmd\":\"ping\",\"t\":-99999999999999999999999}"};
        RemoteEdits.Car car=new RemoteEdits.Car(){final java.util.HashMap<String,String> st=new java.util.HashMap<String,String>();
            public float speed(){return 0;}public float odo(){return 52000;}public int today(){return 20261207;}public long now(){return 0;}
            public MaintItems.Store store(){return new MaintItems.Store(){public String get(String k){String v=st.get(k);return v==null?"":v;}public void put(String k,String v){st.put(k,v);}};}
            public Object pref(String k){return null;}public long prefAt(String k){return 0;}
            public void apply(Map<String,Object> v,Map<String,Long> at){}public void notice(String t){}public String backupJson(){return "{}";}public void restore(Map<String,Object> j){}};
        int cmdN=0;
        for(int n=0;n<20000;n++){char[] c=cmds[r.nextInt(cmds.length)].toCharArray();String set="{}[]\":,0-9.ex\\ 한";
            for(int j=1+r.nextInt(3);j>0;j--)c[r.nextInt(c.length)]=set.charAt(r.nextInt(set.length()));
            String s=new String(c);
            try{CarOutlet.command(s);String l;while((l=CarOutlet.editCmds.poll())!=null)RemoteEdits.edit(l,car);RemoteEdits.tick(car);}
            catch(RuntimeException x){throw new AssertionError("car threw on "+s,x);}
            cmdN++;}
        for(String s:cmds)for(int cut=0;cut<=s.length();cut++){CarOutlet.command(s.substring(0,cut));String l;while((l=CarOutlet.editCmds.poll())!=null)RemoteEdits.edit(l,car);cmdN++;}
        // a client that never sends a newline: dropped at LINE_MAX, the next line read
        try{StringBuilder big=new StringBuilder();for(int i=0;i<100000;i++)big.append('x');
            java.io.InputStream in=new java.io.ByteArrayInputStream((big+"\n{\"cmd\":\"ping\",\"t\":7}\n"+big).getBytes("UTF-8"));java.io.ByteArrayOutputStream buf=new java.io.ByteArrayOutputStream();
            check("".equals(CarOutlet.readLine(in,buf))&&buf.size()<=CarOutlet.LINE_MAX,"an endless line: dropped, bounded");
            check(CarOutlet.command(CarOutlet.readLine(in,buf)).equals("{\"pong\":7}"),"the next line read");
            check(CarOutlet.readLine(in,buf)==null,"a too-long tail at the end: gone");}
        catch(java.io.IOException x){throw new AssertionError(x);}
        // the car's learned curve comes through whole
        String enc=PowerCurve.shared().encode();
        check(!f.feed("{\"power\":1,\"c\":\""+enc+"\"}")&&f.kind==Frame.POWER&&enc.equals(f.power)&&PowerCurve.shared().decode(f.power),"the power line: "+f.power);
        PowerCurve.shared().reset();
        // two phones, both numbering from 1: each answer goes back to the phone that asked, with its own id
        CarOutlet.editCmds.clear();CarOutlet.replies.clear();
        CarOutlet.Client p1=new CarOutlet.Client(),p2=new CarOutlet.Client();
        CarOutlet.command("{\"cmd\":\"edit\",\"id\":1,\"at\":5,\"maint\":\"oil\",\"km\":51000,\"date\":0,\"every_km\":-1,\"every_mo\":-1,\"dot\":0}",p1);
        CarOutlet.command("{\"cmd\":\"edit\",\"id\":1,\"at\":6,\"maint\":\"air\",\"km\":51000,\"date\":0,\"every_km\":-1,\"every_mo\":-1,\"dot\":0}",p2);
        for(String l;(l=CarOutlet.editCmds.poll())!=null;)CarOutlet.reply(RemoteEdits.edit(l,car));
        String r1=p1.q.poll(),r2=p2.q.poll();
        check(r1!=null&&r1.contains("\"id\":1,")&&r1.contains("엔진오일")&&p1.q.isEmpty(),"phone 1's answer: "+r1);
        check(r2!=null&&r2.contains("\"id\":1,")&&r2.contains("에어클리너")&&p2.q.isEmpty(),"phone 2's answer: "+r2);
        check(CarOutlet.replies.isEmpty(),"nothing left for whoever comes first");
        cfg.merge(null,true);cfg.apply(true,"n",true);Theme.select("n");com.veloster.i18n.UiText.configure("ko","ko");   // what the next test expects
        System.out.println("PASS SecondDisplayFuzzTest: "+fed+" broken lines to the phone, "+cmdN+" to the car, no throw, back on the next good line");
    }
    @SuppressWarnings("unchecked")
    static void feed(Frame f,RemoteState rs,RemoteConfig cfg,Edits e,String s){
        try{
            boolean state=f.feed(s);
            if(state){rs.apply(f.values,f.fields.get("fuel"),f.fields.get("trans"),1000);return;}
            switch(f.kind){
                case Frame.CFG:cfg.merge(f.cfg,f.cfgFull);cfg.apply(true,"n",true);break;
                case Frame.TAXI:RemoteConfig.taxi(f.taxi);break;
                case Frame.MAINT:e.car(f.maint);e.odo();for(MaintItems.Id it:MaintItems.Id.values())e.carRec(it);e.due();break;
                case Frame.POWER:if(f.power!=null)PowerCurve.shared().decode(f.power);break;
                case Frame.ACK:{Map<String,Object> v=f.ack;if(v!=null&&"edit".equals(v.get("ack")))e.ack(v);break;}
                default:
            }
        }catch(RuntimeException x){throw new AssertionError("threw on "+s,x);}
    }
}
