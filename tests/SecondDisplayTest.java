import com.i30pd.seconddisplay.Frame;
import com.i30pd.seconddisplay.Pages;
import com.i30pd.seconddisplay.Recorder;
import com.i30pd.seconddisplay.Trace;
import com.veloster.vehicle.CarEngine;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.RemoteState;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.VehicleProfile;
import java.io.File;
import java.util.List;

/** apps/seconddisplay: the adapter (sender's JSON -> Telemetry + CarEngine.state), the pages' editing and JSON, the drive
 *  recordings (prune, CSV). */
public final class SecondDisplayTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** Night mode switching (the phone's own dark theme at sunset) must not recreate the activity: that closed the car's
     *  link and the recording, and cancelled a car update (Mi A1, 12-12). The app draws its own colours. */
    private static void manifest()throws java.io.IOException{
        String m=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/seconddisplay/AndroidManifest.xml")),"UTF-8");
        java.util.regex.Matcher x=java.util.regex.Pattern.compile("configChanges=\"([^\"]*)\"").matcher(m);int n=0;
        while(x.find()){n++;check(java.util.Arrays.asList(x.group(1).split("\\|")).contains("uiMode"),"configChanges without uiMode: "+x.group(1));}
        check(n>0,"configChanges found");
    }
    /** Pages.n writes a page set's numbers by hand: the same text as the format it stands for. */
    private static void numbers()throws Exception{
        java.lang.reflect.Method n=Pages.class.getDeclaredMethod("n",double.class);n.setAccessible(true);java.util.Random r=new java.util.Random(7);
        double[] s={0,-0.0,1,-1,.1,.0001,-.0001,.00005,-.00005,.99995,.99999,9999999.99995,1e7,1e9,1e12,1e-8,-1e-8,.0625,.03125,Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,Float.MAX_VALUE};
        for(int i=0;i<s.length+200000;i++){
            double d=i<s.length?s[i]:i%4==0?(r.nextInt(2000001)-1000000)/1e4:i%4==1?(float)((r.nextInt(2000001)-1000000)/1e4):i%4==2?r.nextFloat()*1000:(r.nextInt(2000001)-1000000)/1e4+(r.nextInt(201)-100)*1e-6;
            String was=Double.isNaN(d)?"null":String.format(java.util.Locale.US,"%.4f",d).replaceAll("0+$","").replaceAll("\\.$",".0");
            check(was.equals(n.invoke(null,d)),"number "+d+": "+n.invoke(null,d)+", was "+was);}
    }
    /** The linked car has no 3D model of its own (CarModel.model3d, owner 12-25): its 내 차 page is out of both sets, saved with them, and back with a car that has one. */
    private static void noModel(){
        final int C3=com.veloster.vehicle.ClusterPicker.CAR3D;Pages p=Pages.defaults();
        for(boolean port:new boolean[]{false,true}){Pages.Page x=new Pages.Page();x.screen=C3;x.rows=Pages.rowsFor(C3,port);p.of(port).add(2,x);}String json=p.toJson();int n=p.land.size();Pages.Page own=p.land.get(2);
        check(!p.fit()&&p.land.size()==n&&Pages.dashScreens().contains(C3),"the PD: as before");
        try{com.veloster.vehicle.CarModel.use("ad_kr");
            check(p.fit()&&p.land.size()==n-1&&p.port.size()==n-1&&!p.land.contains(own),"AD: the page out of both sets");
            check(!p.fit(),"fitted already");check(p.toJson().equals(json),"saved and exported with it, at its place");
            check(!Pages.dashScreens().contains(C3),"not offered");for(Pages.Page o:Pages.others(p.land))check(!Pages.missing(o),"nor in 미사용");
            Pages q=Pages.parse(json);q.fit();check(q.land.size()==n-1&&q.toJson().equals(json),"read back the same");
            com.veloster.vehicle.CarModel.use("js_kr");check(p.fit()&&p.land.get(2)==own&&p.port.get(2).screen==C3,"JS: back at its place");
            Pages one=Pages.parse("{\"land\":[{\"type\":\"phone\",\"screen\":0,\"off\":true},{\"type\":\"dash\",\"screen\":"+C3+"}],\"port\":[]}");
            com.veloster.vehicle.CarModel.use("lffl_kr");one.fit();check(one.land.size()>=1&&Pages.onCount(one.land)>=1&&one.land.size()==one.port.size(),"the only page on: another one on");
        }finally{com.veloster.vehicle.CarModel.use("pd_kr");}
    }
    public static void main(String[] args)throws Exception{
        noModel();
        numbers();
        adapter();pages();recorder();manifest();arrives();
        System.out.println("PASS: SecondDisplayTest");
    }

    /** 폰 화면 전환 효과 (owner 12-18): an entrance only on arriving at another car screen. */
    static void arrives(){
        Pages.Page d=new Pages.Page();d.type=Pages.DASH;d.screen=5;
        Pages.Page g=new Pages.Page();g.type=Pages.DASH;g.screen=com.veloster.vehicle.ClusterPicker.GAUGES;
        Pages.Page ph=new Pages.Page();ph.type=Pages.PHONE;
        check(Pages.arrives(Pages.NONE_YET,d)<0,"the app's start: the sweep, no entrance");
        check(Pages.arrives(3,d)==5,"a swipe to another car screen: its entrance");
        check(Pages.arrives(5,d)<0,"the same screen again (a turn, a setting, pageChanged twice): none");
        check(Pages.arrives(5,g)<0&&Pages.arrives(5,ph)<0,"게이지 cards, a phone page: none (nothing would draw it to its end)");
        check(Pages.arrives(Pages.carScreen(ph),d)==5,"back from a phone page: the entrance again");
    }

    /** The head unit's own lines (CarOutlet) through Frame into RemoteState give back the same values and profile. */
    static void adapter(){
        Telemetry car=new Telemetry();long t=5000;
        car.tm(0,3210,true,t);car.tm(7,88,true,t);car.tm(Telemetry.STEERING,12.5f,true,t);car.tm(Telemetry.TORQUE,200,true,t);car.tm(2,96,true,t);car.tm(1,0,false,t);
        Telemetry.setTorqueUnit(1);   // the head unit shows kgf·m
        CarEngine.CarState s=CarEngine.tick(car,t,0);
        String labels=CarOutlet.labels().replace("]}",",\"새 값\"]}"),state=CarOutlet.json(s).replace("]}",",7.5]}");
        float sentTorque=Telemetry.displayValue(Telemetry.TORQUE,200);
        Telemetry.setTorqueUnit(0);CarEngine.state=null;   // the phone starts in N·m; the hello tells it
        Frame f=new Frame();RemoteState r=new RemoteState();
        f.feed(CarOutlet.hello().replace("\"torque\":0","\"torque\":1"));check(f.torque==1,"hello torque");RemoteState.torque(f.torque);
        f.feed(labels);r.labels(f.labels());check(r.unknown.size()==1&&r.unknown.get(0).equals("새 값"),"unknown key listed: "+r.unknown);
        check(f.feed(state),"state");
        long now=900000;CarEngine.CarState got=r.apply(f.values,f.fields.get("fuel"),f.fields.get("trans"),now);
        check(CarEngine.state==got&&CarEngine.fresh(now)&&got.seq==1,"published as the engine's state");
        check(got.samples[0].valid&&got.samples[0].value==3210&&got.samples[7].value==88&&got.samples[2].value==96,"rpm, speed, coolant");
        check(got.samples[Telemetry.STEERING].value==12.5f,"steering back to the stored sign: "+got.samples[Telemetry.STEERING].value);
        check(Math.abs(Telemetry.displayValue(Telemetry.TORQUE,got.samples[Telemetry.TORQUE].value)-sentTorque)<1e-3,"torque shows as sent");
        check(!got.samples[1].valid&&!got.samples[3].valid,"null and never-sent values are not valid");
        check(got.profile==s.profile&&f.values.get("새 값")==7.5,"profile from the line; the unknown value kept");
        java.util.Map<String,Double> none=new java.util.HashMap<String,Double>();
        check(!r.apply(none,"DIESEL","MT",now+100).samples[0].valid&&CarEngine.state.profile.fuel==VehicleProfile.Fuel.DIESEL,"a value gone is not valid; diesel MT");
        check(r.apply(none,null,"X",now+200).profile==VehicleProfile.PETROL_DCT,"an unknown profile falls back");
        Telemetry.setTorqueUnit(0);
        // 배터리 센서 (12-23): the charge, its 참고, the current's sign and the temperature arrive; a car from before sends only the voltage
        car=new Telemetry();car.hscanPd(0xc7,0x00,new byte[]{(byte)0x98,0x7a,63,(byte)0xf0,0x1e,(byte)0x9c,-1,-1},t);s=CarEngine.tick(car,t,0);
        f=new Frame();r=new RemoteState();f.feed(CarOutlet.labels());r.labels(f.labels());f.feed(CarOutlet.json(s));got=r.apply(f.values,"PETROL","DCT",now+300);
        check(got.samples[Telemetry.BAT_SOC].value==63&&got.samples[Telemetry.BAT_CURRENT].value==-13&&got.samples[Telemetry.BAT_TEMP].value==16&&r.unknown.isEmpty()&&"충전율 참고".equals(Telemetry.name(Telemetry.BAT_SOC)),
            "the battery on the phone: "+got.samples[Telemetry.BAT_SOC].value+" "+got.samples[Telemetry.BAT_CURRENT].value+" "+got.samples[Telemetry.BAT_TEMP].value);
        String[] all=f.labels();StringBuilder old=new StringBuilder("{\"labels\":["),line=new StringBuilder("{\"seq\":1,\"at\":1,\"shift\":false,\"v\":[");
        for(int i=0;i<=Telemetry.GRADE;i++){old.append(i>0?",":"").append('"').append(all[i]).append('"');line.append(i>0?",":"").append(i==Telemetry.BAT_VOLTAGE?"13.9":"null");}
        f=new Frame();f.feed(old+"]}");r.labels(f.labels());check(f.feed(line+"]}"),"an older car's line");got=r.apply(f.values,"PETROL","DCT",now+400);
        check(got.samples[Telemetry.BAT_VOLTAGE].valid&&!got.samples[Telemetry.BAT_SOC].valid&&!got.samples[Telemetry.BAT_CURRENT].valid&&!got.samples[Telemetry.BAT_TEMP].valid,"an older car: —");
        car.tm(Telemetry.BAT_REF,0,true,t);   // the name is one for the app
    }

    /** owner 2026-12-10: the same screen twice. Every way in (＋ 추가's 계기판 화면 · 폰 화면 · 빈 페이지, ☷'s 페이지로 추가,
     *  화면 바꾸기) asks Pages.find first (MainActivity.add); a set saved with copies is cleaned when read, order kept. */
    static void dedup(){
        for(boolean port:new boolean[]{false,true}){List<Pages.Page> set=Pages.defaults().of(port);
            for(Pages.Page x:set)check(Pages.find(set,x)<0,"a page is not its own copy");
            for(int i=0;i<set.size();i++){Pages.Page x=set.get(i),c;List<Pages.Page> cs=Pages.parse("{\"land\":["+Pages.key(x).substring(1)+",\"port\":["+Pages.key(x).substring(1)+"}").of(port);c=cs.get(cs.size()-1);   // a set without a phone page gets them first (redo): the copy is last
                check(c!=x&&Pages.find(set,c)==i,"the same page again is found where it is: "+i+" "+Pages.key(c));}
            Pages.Page d=new Pages.Page();d.type=Pages.DASH;d.screen=5;d.rows=Pages.rowsFor(5,port);check(Pages.find(set,d)>=0,"계기판 화면 · 클래식 again (＋ 추가): found");
            check(Pages.find(set,Pages.phone(1))==1,"폰 화면 again: found");
            for(Pages.Page o:Pages.others(set)){if(o.type==Pages.DASH)o.rows=Pages.rowsFor(o.screen,port);check(Pages.find(set,o)<0,"☷'s 다른 화면 are never pages already: "+o.screen);}
            Pages.Page g=new Pages.Page();g.type=Pages.DASH;g.screen=com.veloster.vehicle.ClusterPicker.GAUGES;g.rows=Pages.rowsFor(g.screen,port);
            List<Pages.Page> s2=new java.util.ArrayList<Pages.Page>(set);s2.add(g);
            Pages.Page g2=new Pages.Page();g2.type=g.type;g2.screen=g.screen;g2.rows=g.rows;g2.vals[0]=7;check(Pages.find(s2,g2)<0,"게이지 with other cards is another page");
            Pages.Page n=new Pages.Page();n.type=Pages.DASH;n.screen=5;n.rows=Pages.rowsFor(5,port);n.name="내 클래식";check(Pages.find(set,n)<0,"renamed: another page");
            Pages.Page b1=new Pages.Page(),b2=new Pages.Page();b1.type=b2.type=Pages.FREE;b1.name=b2.name="새 페이지";s2.add(b1);
            check(Pages.find(s2,b2)==s2.size()-1,"빈 페이지 twice: the blank one already there");
            Pages.place(b2.tiles,6,6,3,2).key="차량 속도";check(Pages.find(s2,b2)<0,"a tile page edited differently is another page");}
        // a saved set with copies: later copies go, the first stays where it was, edits that differ stay
        String cls="{\"type\":\"dash\",\"name\":\"\",\"screen\":5}",gau="{\"type\":\"dash\",\"name\":\"\",\"screen\":"+com.veloster.vehicle.ClusterPicker.GAUGES;
        Pages s=Pages.parse("{\"land\":[{\"type\":\"phone\",\"screen\":0},"+cls+",{\"type\":\"phone\",\"screen\":1},"+cls+",{\"type\":\"phone\",\"screen\":0},"
            +gau+",\"vals\":[\"차량 속도\"]},"+gau+",\"vals\":[\"엔진 회전수\"]},"+gau+",\"vals\":[\"차량 속도\"]},"+cls+"],\"port\":[{\"type\":\"phone\",\"screen\":2}]}",false);
        check(s.dropped==4&&s.land.size()==6&&s.land.get(5).screen==2&&s.port.size()==6,"4 copies dropped, then 세로's own page (one list): "+s.dropped+" / "+s.land.size());
        int[] want={0,5,1,com.veloster.vehicle.ClusterPicker.GAUGES,com.veloster.vehicle.ClusterPicker.GAUGES};
        for(int i=0;i<want.length;i++)check(s.land.get(i).screen==want[i],"order kept: "+i+" "+s.land.get(i).screen);
        check(s.land.get(3).vals[0]==7&&s.land.get(4).vals[0]==0,"two 게이지 with other cards both kept, in order");
        check(Pages.parse(s.toJson()).dropped==0&&Pages.parse(Pages.defaults().toJson()).dropped==0,"a clean set: nothing dropped");
        List<Pages.Page> one=new java.util.ArrayList<Pages.Page>();one.add(Pages.phone(0));one.add(Pages.phone(0));check(Pages.dedup(one)==1&&one.size()==1,"never empties a set");
    }

    /** ☷ 편집 (owner 2026-12-10): the order dragged is the turns' order and is saved; an off page stays in the list but the
     *  turns skip it; the last page on cannot go off; both survive a restart (toJson → parse); 켬 · 끔 is not an edit (find). */
    static void order(){
        Pages p=Pages.defaults();List<Pages.Page> l=p.land;Pages.Page a=l.get(1),b=l.get(4),pb=p.port.get(4);
        p.move(4,1);check(l.get(1)==b&&l.get(2)==a&&p.port.get(1)==pb,"dragged to 2nd: the rest make room, in both sets");
        check(p.toggle(2)&&a.off&&p.port.get(2).off&&Pages.onCount(l)==l.size()-1,"off, in both sets");
        check(Pages.step(l,1,1)==3&&Pages.step(l,3,-1)==1,"the turns skip an off page, both ways");
        check(Pages.step(l,l.size()-1,1)==0&&Pages.step(l,0,-1)==l.size()-1,"wrapping");
        check(Pages.step(l,2,1)==3,"from an off page on show: the next on");
        Pages q=Pages.parse(p.toJson());
        for(int i=0;i<l.size();i++)check(Pages.key(q.land.get(i)).equals(Pages.key(l.get(i)))&&q.land.get(i).off==l.get(i).off,"order and 끔 kept after a restart: "+i);
        check(q.dropped==0&&Pages.find(q.land,Pages.phone(1))==2,"an off page is still the same page (Pages.find: 이미 있음, turned on by MainActivity.add)");
        check(p.toJson().split("\"off\"",-1).length==3&&!Pages.key(a).contains("off"),"only the off page carries off (in each set), never in its key");
        List<Pages.Page> two=new java.util.ArrayList<Pages.Page>();two.add(Pages.phone(0));two.add(Pages.phone(1));
        check(Pages.toggle(two,0)&&!Pages.toggle(two,1)&&!two.get(1).off,"the last page on cannot go off");
        check(Pages.toggle(two,0)&&!two.get(0).off,"and back on");
        check(Pages.step(two,0,1)==1&&Pages.step(two,1,1)==0,"two on: both");
        two.get(1).off=true;check(Pages.step(two,0,1)==0&&Pages.step(two,0,-1)==0,"one on: stays");
        String offs="[{\"type\":\"phone\",\"screen\":0,\"off\":true},{\"type\":\"phone\",\"screen\":1,\"off\":true}]";
        Pages all=Pages.parse("{\"land\":"+offs+",\"port\":"+offs+"}");
        check(!all.land.get(0).off&&all.land.get(1).off&&!all.port.get(0).off,"a file with every page off: the first one on");
    }

    /** 가로 · 세로 한 목록 (owner 2026-12-10): one list of pages in two sets, each placed for its shape. Two sets saved before
     *  are merged on the shape in use (else 세로): its order, the other's own pages after; editing one edits both. */
    static void shared(){
        String land="[{\"type\":\"phone\",\"screen\":0},{\"type\":\"dash\",\"screen\":5,\"rows\":[[1,0,52,800,428]]},{\"type\":\"dash\",\"screen\":3},{\"type\":\"free\",\"name\":\"내 칸\",\"tiles\":[{\"key\":\"차량 속도\",\"x\":8,\"y\":0,\"w\":4,\"h\":3}]}]";
        String port="[{\"type\":\"dash\",\"screen\":8},{\"type\":\"phone\",\"screen\":0,\"off\":true},{\"type\":\"dash\",\"screen\":5}]";
        String f="{\"land\":"+land+",\"port\":"+port+"}";
        Pages p=Pages.parse(f,true);int[] want={8,0,5,3,-1};
        check(p.land.size()==5&&p.port.size()==5,"merged: 세로's 3 then 가로's own 2: "+p.land.size()+" / "+p.port.size());
        for(int i=0;i<5;i++){Pages.Page a=p.land.get(i),b=p.port.get(i);
            check(a.type==b.type&&a.screen==b.screen&&a.off==b.off&&a.name.equals(b.name),"twins at "+i);
            if(want[i]>=0)check(b.screen==want[i],"order: "+i+" "+b.screen);}
        check(p.land.get(1).off&&p.port.get(1).off,"끔 follows the set in use");
        check(java.util.Arrays.deepEquals(p.land.get(2).rows,new float[][]{{1,0,52,800,428}}),"가로 keeps its own placement of a page both had");
        check(java.util.Arrays.deepEquals(p.land.get(0).rows,null)||java.util.Arrays.deepEquals(p.land.get(0).rows,Pages.rowsFor(8,false)),"a page only 세로 had: placed for 가로");
        check(java.util.Arrays.deepEquals(p.port.get(3).rows,Pages.rowsFor(3,true)),"a page only 가로 had: placed for 세로");
        Pages.Page free=p.port.get(4);
        check(free.type==Pages.FREE&&free.name.equals("내 칸")&&free.tiles.size()==1&&free.tiles.get(0).x+free.tiles.get(0).w<=Pages.cols(true),"a tile page only 가로 had: its tile inside 세로's grid");
        Pages q=Pages.parse(f,false);
        check(q.land.get(0).screen==0&&q.land.get(3).type==Pages.FREE&&q.port.get(4).screen==8,"merged on 가로: its order, 세로's own after");
        check(!q.land.get(0).off&&!q.port.get(0).off,"끔 follows 가로 then");
        check(Pages.parse(p.toJson(),false).toJson().equals(p.toJson()),"one list: read back on either shape, unchanged");
        // editing one edits both
        Pages.Page add=new Pages.Page();add.type=Pages.DASH;add.screen=com.veloster.vehicle.ClusterPicker.TAXI;add.rows=Pages.rowsFor(add.screen,true);
        p.add(add,true);check(p.port.get(5)==add&&p.land.get(5).screen==add.screen&&java.util.Arrays.deepEquals(p.land.get(5).rows,Pages.rowsFor(add.screen,false)),"added: both sets, each placed for its shape");
        p.move(5,0);check(p.port.get(0)==add&&p.land.get(0).screen==add.screen,"moved: both");
        check(p.toggle(0)&&p.land.get(0).off&&p.port.get(0).off,"off: both");
        p.remove(0);check(p.land.size()==5&&p.port.size()==5&&p.port.get(0).screen==8,"deleted: both");
        Pages d=Pages.defaults();for(int i=0;i<d.land.size();i++)check(Pages.key(d.land.get(i)).equals(Pages.key(Pages.twin(d.port.get(i),false))),"the defaults: each 가로 page = its 세로 twin placed for 가로: "+i);
    }
    /** ☷'s previews (owner 2026-12-10): made again only when the page, the shape or the look changes. */
    static void thumbs(){
        com.i30pd.seconddisplay.ThumbCache<int[]> c=new com.i30pd.seconddisplay.ThumbCache<int[]>(100,new com.i30pd.seconddisplay.ThumbCache.Size<int[]>(){public int of(int[] b){return b.length;}});
        Object theme=new Object();check(c.look(theme,1,"ko"),"first look");
        Pages.Page pg=Pages.defaults().port.get(5);String k=com.i30pd.seconddisplay.ThumbCache.key(pg,1080,1920);
        c.put(k,new int[40]);check(c.get(k)!=null&&!c.look(theme,1,"ko"),"kept while nothing changes");
        pg.off=true;check(com.i30pd.seconddisplay.ThumbCache.key(pg,1080,1920).equals(k),"끔 only dims: the same preview");
        check(!com.i30pd.seconddisplay.ThumbCache.key(pg,1920,1080).equals(k),"another shape: another preview");
        {int ty=pg.type;pg.type=Pages.DASH;check(!com.i30pd.seconddisplay.ThumbCache.key(pg,1080,1920,3).equals(com.i30pd.seconddisplay.ThumbCache.key(pg,1080,1920,0)),"another look: another preview (넘긴 하위 페이지)");pg.type=ty;}
        float[][] r0=pg.rows;pg.rows=Pages.rowsFor(8,true);check(!com.i30pd.seconddisplay.ThumbCache.key(pg,1080,1920).equals(k),"another placement: another preview");pg.rows=r0;
        int s0=pg.screen;pg.screen=8;check(!com.i30pd.seconddisplay.ThumbCache.key(pg,1080,1920).equals(k),"another screen: another preview");pg.screen=s0;
        Pages.Page g=new Pages.Page();g.type=Pages.DASH;g.screen=com.veloster.vehicle.ClusterPicker.GAUGES;String gk=com.i30pd.seconddisplay.ThumbCache.key(g,1080,1920);g.vals[0]=7;
        check(!com.i30pd.seconddisplay.ThumbCache.key(g,1080,1920).equals(gk),"another card: another preview");
        check(c.look(theme,2,"ko")&&c.get(k)==null&&c.size()==0,"the car's paint changed: all made again");
        c.look(theme,2,"en");check(c.size()==0,"the language");c.put(k,new int[40]);check(c.look(new Object(),2,"en")&&c.get(k)==null,"the theme");
        c.put("a",new int[40]);c.put("b",new int[40]);c.get("a");c.put("c",new int[40]);
        check(c.get("b")==null&&c.get("a")!=null&&c.get("c")!=null&&c.bytes()<=100,"over the limit: the least used goes, never the new one: "+c.bytes());
        c.put("big",new int[300]);check(c.get("big")!=null,"one bigger than the limit still shows");
    }

    static void pages(){
        Pages p=Pages.defaults();
        check(p.land.size()==10&&p.port.size()==10,"defaults: 10 landscape, 10 portrait");
        for(int k=0;k<5;k++)check(p.land.get(k).type==Pages.PHONE&&p.land.get(k).screen==k&&p.port.get(k).type==Pages.PHONE&&p.port.get(k).screen==k,"주행 · 성능 · 상태 · 리포트 · 텔레메트리 first");
        check(p.land.get(5).screen==0&&p.land.get(5).type==Pages.DASH,"then the dashboard's, 세로's order (one list)");
        for(int i=0;i<p.land.size();i++)check(p.land.get(i).screen==p.port.get(i).screen&&p.land.get(i).type==p.port.get(i).type,"defaults: one list "+i);
        for(boolean port:new boolean[]{false,true})for(Pages.Page pg:p.of(port))check(pg.type!=Pages.FLOAT,"no floating page (owner 2026-12-08)");
        // a set saved with a floating page: dropped quietly when read, the rest kept; 리포트 added once after the phone's pages
        String fl="[{\"type\":\"phone\",\"screen\":0},{\"type\":\"float\",\"shape\":1},{\"type\":\"dash\",\"screen\":5}]";
        Pages flo=Pages.parse("{\"land\":"+fl+",\"port\":"+fl+"}");
        check(flo.land.size()==2&&flo.land.get(1).type==Pages.DASH,"floating dropped from a saved set: "+flo.land.size());
        Pages fo=Pages.parse("{\"land\":[{\"type\":\"float\",\"shape\":2}]}");
        check(!fo.port.isEmpty()&&fo.port.get(0).type!=Pages.FLOAT&&fo.land.get(0).type!=Pages.FLOAT,"a set of only a floating page falls back to the defaults");
        // the games left the app (owner 2026-12-09): a set saved with game pages reads without them, and is written without
        Pages gm=Pages.parse("{\"land\":[{\"type\":\"game\",\"name\":\"\",\"screen\":0},{\"type\":\"phone\",\"screen\":0},{\"type\":\"game\",\"screen\":4},{\"type\":\"dash\",\"screen\":5}],\"port\":[{\"type\":\"game\",\"screen\":2}]}",false);
        check(gm.land.size()>=2&&gm.land.get(0).type==Pages.PHONE&&gm.land.get(1).type==Pages.DASH&&gm.land.get(1).screen==5,"game pages dropped from a saved set: "+gm.land.size());
        Pages g2=Pages.parse("{\"land\":[{\"type\":\"game\",\"screen\":2}],\"port\":[{\"type\":\"game\",\"screen\":2}]}");
        check(g2.port.size()==Pages.defaults().port.size()&&!gm.toJson().contains("game")&&!g2.toJson().contains("game"),"a set of only game pages falls back to the defaults");
        check(Pages.addReport(flo.land)&&flo.land.get(1).type==Pages.PHONE&&flo.land.get(1).screen==Pages.REPORT&&!Pages.addReport(flo.land),"리포트 added once, after the phone pages");
        check(Pages.addPhone(flo.land,Pages.TELEMETRY)&&flo.land.get(2).screen==Pages.TELEMETRY&&!Pages.addPhone(flo.land,Pages.TELEMETRY),"텔레메트리 added once, after 리포트");
        for(boolean port:new boolean[]{false,true})for(Pages.Page pg:p.of(port))check(pg.type!=Pages.FREE,"no tile page by default");
        cuts(p);
        for(int s:Pages.dashScreens())check(s!=31&&s!=35,"no empty number: "+s);
        {Pages q=Pages.parse("{\"land\":[{\"type\":\"dash\",\"screen\":35},{\"type\":\"dash\",\"screen\":8}],\"port\":[{\"type\":\"dash\",\"screen\":35},{\"type\":\"dash\",\"screen\":8}]}",false);
         boolean eight=false;for(Pages.Page x:q.land){check(x.type!=Pages.DASH||x.screen!=35,"a saved 커스텀 화면 (35) page is dropped (removed 12-11)");eight|=x.type==Pages.DASH&&x.screen==8;}
         check(eight,"the rest kept");}
        check(Pages.dashScreens().containsAll(java.util.Arrays.asList(1,2,28,29,34))&&Pages.dashScreens().size()==com.veloster.vehicle.ClusterPicker.LISTED,"every dashboard screen can be a page (2026-12-09: 게이지 · 그래프 · 내 차 · 네온 드라이브 too)");
        {List<Pages.Page> set=Pages.defaults().land,o=Pages.others(set);   // ☷'s 다른 화면 (owner 2026-12-09: every layout one tap away)
            check(o.size()==Pages.dashScreens().size()-5+2,"다른 화면 = every screen the set has no page of, and the two HUD pages: "+o.size());
            check(o.get(0).type==Pages.PHONE&&o.get(0).screen==Pages.HUD&&o.get(1).type==Pages.PHONE&&o.get(1).screen==Pages.HUD_CRUISE,"HUD 주행 · HUD 크루징 (2026-12-11) not pages by default: in 미사용, first");
            for(Pages.Page x:o.subList(2,o.size()))check(x.type==Pages.DASH&&x.screen!=5&&x.screen!=0&&x.screen!=31,"no page twice, no empty number: "+x.screen);
            check(Pages.others(new java.util.ArrayList<Pages.Page>()).size()==Pages.PHONE_PAGES+Pages.dashScreens().size(),"an empty set: every phone page and screen");
            check(Pages.others(new java.util.ArrayList<Pages.Page>()).get(0).type==Pages.PHONE,"phone pages first");}
        dedup();
        order();
        // the tile pages a user makes
        Pages u=Pages.parse("{\"land\":[{\"type\":\"free\",\"name\":\"내 칸\",\"tiles\":[{\"key\":\"차량 속도\",\"x\":0,\"y\":0,\"w\":3,\"h\":3},{\"key\":\"엔진 회전수\",\"x\":3,\"y\":0,\"w\":3,\"h\":3},"
            +"{\"key\":\"부스트 (계산)\",\"kind\":\"graph\",\"x\":6,\"y\":0,\"w\":6,\"h\":3},{\"key\":\"냉각수 온도\",\"x\":0,\"y\":3,\"w\":6,\"h\":3,\"hi\":110},{\"key\":\"배터리 전압\",\"x\":6,\"y\":3,\"w\":6,\"h\":3,\"lo\":11.8}]},"
            +"{\"type\":\"phone\",\"screen\":1}],\"port\":[{\"type\":\"free\",\"tiles\":[{\"key\":\"엔진 회전수\",\"kind\":\"bar\",\"x\":0,\"y\":0,\"w\":6,\"h\":1}]}]}",false);
        check(u.land.size()==5&&u.land.get(0).type==Pages.FREE&&u.land.get(1).type==Pages.PHONE&&u.land.get(1).screen==1,"a set with a new page is kept as it is (가로 in use: first)");
        check(u.port.size()==5&&u.port.get(2).type==Pages.PHONE&&u.port.get(4).type==Pages.FREE&&u.port.get(4).tiles.size()==1,"a set without: the three first, the user's tile page kept, after 가로's (one list)");
        check(u.graphKeys().contains("부스트 (계산)"),"graph keys");
        Pages.Page f=u.land.get(0);List<Pages.Tile> ts=f.tiles;int n=ts.size();
        Pages.Tile t=ts.get(0);
        check(!Pages.set(ts,t,3,0,3,3,12,6),"moving onto another tile is refused");
        check(t.x==0&&t.y==0,"refused leaves it");
        check(Pages.set(ts,t,0,0,2,3,12,6)&&t.w==2,"shrink");
        check(Pages.set(ts,t,-5,-9,2,2,12,6)&&t.x==0&&t.y==0&&t.h==2,"clamped into the grid");
        Pages.set(ts,t,0,0,3,3,12,6);
        check(Pages.place(ts,12,6,3,3)==null&&ts.size()==n,"full grid: nowhere");
        check(t.warn(null)==0&&f.tiles.get(3).warn(111.0)==1&&f.tiles.get(3).warn(90.0)==0&&f.tiles.get(4).warn(11.5)==-1,"warn above / below");
        Pages.Tile bar=u.port.get(4).tiles.get(0);check(bar.kind==Pages.BAR&&bar.scale()[1]==7000,"rpm bar 0..7000");
        bar.max=6500;check(bar.scale()[1]==6500,"own scale");
        Pages.move(p.land,0,2);check(p.land.get(2).screen==0&&p.land.get(2).type==Pages.PHONE,"reorder");
        f.tiles.get(1).name="이름 \"따옴표\"";
        Pages q=Pages.parse(u.toJson());
        check(q.toJson().equals(u.toJson()),"JSON round trip:\n"+u.toJson()+"\n"+q.toJson());
        Pages tx=Pages.parse("{\"land\":[{\"type\":\"dash\",\"screen\":"+com.veloster.vehicle.ClusterPicker.TAXI+",\"rows\":[[1,0,52,530,244,530,52,270,236],[1,0,296,530,184,530,288,270,184]]}]}");
        Pages.Page txp=null;for(Pages.Page pp:tx.land)if(pp.type==Pages.DASH)txp=pp;
        check(txp!=null&&java.util.Arrays.deepEquals(txp.rows,Pages.rowsFor(com.veloster.vehicle.ClusterPicker.TAXI,false)),"old taxi cut migrated: "+(txp==null?"none":java.util.Arrays.deepToString(txp.rows)));
        check(q.port.get(4).tiles.get(0).max==6500&&q.land.get(0).tiles.get(2).kind==Pages.GRAPH&&Math.abs(q.land.get(0).tiles.get(4).lo-11.8)<1e-4,"kinds, scales and limits kept");
        Pages old=Pages.parse("{\"land\":[{\"type\":\"free\",\"name\":\"주행\",\"tiles\":[]},{\"type\":\"free\",\"name\":\"그래프\",\"tiles\":[]},{\"type\":\"dash\",\"screen\":5}]}",false);
        check(old.land.get(0).type==Pages.PHONE&&old.land.get(3).screen==5&&old.land.get(3).type==Pages.DASH,"the old first-run 주행 · 그래프 tile pages replaced by the new three");
        for(Pages.Page x:old.land)check(x.type!=Pages.FREE,"no old tile page left");
        boolean bad=false;try{Pages.parse("{\"x\":1}");}catch(IllegalArgumentException e){bad=true;}check(bad,"not ours: refused");
        bad=false;try{Pages.parse("not json");}catch(IllegalArgumentException e){bad=true;}check(bad,"not JSON: refused");
        Pages o=Pages.parse("{\"port\":[{\"type\":\"free\",\"tiles\":[{\"key\":\"a\",\"x\":0,\"y\":0,\"w\":4,\"h\":4},{\"key\":\"b\",\"x\":1,\"y\":1,\"w\":2,\"h\":2},{\"key\":\"c\",\"kind\":\"what\",\"x\":0,\"y\":11,\"w\":9,\"h\":1}]}]}");
        check(o.port.get(3).tiles.size()==2&&o.port.get(3).tiles.get(1).w==6&&o.land.size()==o.port.size(),"overlap dropped, too wide clamped to the portrait grid, unknown kind a number, missing landscape set = default (one list)");
        shared();
        thumbs();
        Trace tr=new Trace();long[] tt=new long[Trace.N];float[] tv=new float[Trace.N];
        for(int i=0;i<1500;i++)tr.add(i*100L,i);
        int k=tr.copy(149900,tt,tv);check(k==601&&tt[0]==89900&&tv[k-1]==1499,"trace: the last minute, oldest first ("+k+")");
        tr.add(150000,Double.NaN);k=tr.copy(150000,tt,tv);check(Float.isNaN(tv[k-1]),"a gap stays a gap");
    }
    /** 계기판 pages on any phone shape: every piece from inside the car screen, inside the phone, not stretched, none over
     *  another; with two rows or more the pieces reach every edge on the set's own way round (the rest is even gaps over filled bands); JSON keeps them. */
    static void cuts(Pages p){
        int n=0;float[][] shapes={{1080,1920},{1080,2160},{1080,2400},{720,1100},{1920,1080},{2160,1080},{2400,1080},{1080,700}};
        for(boolean port:new boolean[]{false,true})for(Pages.Page pg:p.of(port))if(pg.type==Pages.DASH){
            check(pg.rows==Pages.rowsFor(pg.screen,port)||java.util.Arrays.deepEquals(pg.rows,Pages.rowsFor(pg.screen,port)),"placement by screen "+pg.screen);
            if(pg.rows!=null)n++;
            for(float[] wh:shapes){List<float[]> ps=Pages.cut(pg.rows,wh[0],wh[1]);String at=pg.screen+(port?" port ":" land ")+(int)wh[0]+"x"+(int)wh[1];
                float l=1e9f,r=-1,t=1e9f,bt=-1;int pc=0;
                check(ps.get(0)[8]==0&&ps.get(0)[6]==wh[0]&&ps.get(0)[7]==wh[1],at+": the background under all");
                for(int i=0;i<ps.size();i++){float[] o=ps.get(i);
                    check(o[8]>0&&(Pages.cardSig(o)>=0||Pages.strip(o))||o[0]>=0&&o[1]>=0&&o[0]+o[2]<=800&&o[1]+o[3]<=480,at+": inside the car screen (or a value card) "+java.util.Arrays.toString(o));
                    check(o[4]>=-.5f&&o[5]>=-.5f&&o[4]+o[6]<=wh[0]+.5f&&o[5]+o[7]<=wh[1]+.5f,at+": inside the phone "+java.util.Arrays.toString(o));
                    if(o[8]==0)continue;pc++;
                    check(Math.abs(o[6]/o[2]-o[7]/o[3])<1e-3,at+": not stretched");
                    l=Math.min(l,o[4]);r=Math.max(r,o[4]+o[6]);t=Math.min(t,o[5]);bt=Math.max(bt,o[5]+o[7]);
                    for(int j=0;j<i;j++){float[] q=ps.get(j);if(q[8]==0)continue;check(!(o[4]+.5f<q[4]+q[6]&&q[4]+.5f<o[4]+o[6]&&o[5]+.5f<q[5]+q[7]&&q[5]+.5f<o[5]+o[7]),at+": pieces "+i+","+j+" overlap");}}
                if(pg.rows!=null&&(wh[1]>wh[0])==port)check(l<1&&r>wh[0]-1&&t<1&&bt>wh[1]-1,at+": edge to edge "+l+" "+r+" "+t+" "+bt);}}
        check(n==10&&Pages.rowsFor(28,true)==null&&Pages.rowsFor(28,false)==null,"전체 조망 · F1 · 레이스 · 클래식 · 택시 placed both ways; others whole");
        { // 세로 전용 배치 (owner 12-12): each designed screen on 16:9 to 20:9 phones under the 상단바: its own pieces, uniform, inside, apart,
          // the main gauge (the first row) as wide as the phone or nearly, side bands and gaps small; none on a landscape phone
          int d=0;float[][] phones={{1080,1794},{1080,2034},{1080,2214},{1080,2274},{720,1152},{1440,3016}};
          for(int s=0;s<com.veloster.vehicle.ClusterPicker.COUNT;s++){Pages.Page pg=new Pages.Page();pg.type=Pages.DASH;pg.screen=s;
            for(int sub=0;sub<8;sub++){if(!Pages.designed(pg,1080,1794,sub))continue;d++;
              check(s==0||!Pages.designed(pg,2274,1080,sub),s+": landscape keeps its own placement");   // 전체 조망: one grid both ways up
              for(float[] wh:phones){List<float[]> ps=Pages.placeOwn(pg,wh[0],wh[1],sub);String at=s+"/"+sub+" "+(int)wh[0]+"x"+(int)wh[1];
                float l=1e9f,r=-1,t=1e9f,bt=-1,first=0,firstH=0;
                for(int i=0;i<ps.size();i++){float[] o=ps.get(i);
                  if(o[8]>0&&Pages.strip(o)){int[] q=new int[3];int k=Pages.stripSigs(o,q);boolean ok=k>=2&&o[2]==3*Pages.CARD_PW&&Pages.stripWindow(o)>=10000&&Pages.stripWindow(o)<=com.veloster.vehicle.Telemetry.HISTORY_MS;
                    for(int j=0;j<k;j++)ok&=q[j]>=0&&q[j]<com.veloster.vehicle.Telemetry.LABELS.length;check(ok,at+": a time strip piece "+java.util.Arrays.toString(o));}
                  else if(o[8]>0&&o[0]<0)check(Pages.cardSig(o)<com.veloster.vehicle.Telemetry.LABELS.length&&(o[1]<0?Pages.cardSig2(o)<com.veloster.vehicle.Telemetry.LABELS.length&&Math.abs(o[2]/o[3]-Pages.CARD_PW/(2*Pages.CARD_PH))<1e-3:o[2]==Pages.CARD_PW&&o[3]==Pages.CARD_PH),at+": a whole value card (or two, a stack) "+java.util.Arrays.toString(o));
                  else check(o[0]>=0&&o[1]>=0&&o[0]+o[2]<=800&&o[1]+o[3]<=Pages.tall(s,wh[0],wh[1]),at+": inside the car screen (퍼포먼스 · 기록 · 쇼 · 엔진 · 워프: their own drawing) "+java.util.Arrays.toString(o));
                  check(o[4]>=-.5f&&o[5]>=-.5f&&o[4]+o[6]<=wh[0]+.5f&&o[5]+o[7]<=wh[1]+.5f,at+": inside the phone "+java.util.Arrays.toString(o));
                  if(o[8]==0)continue;check(Math.abs(o[6]/o[2]-o[7]/o[3])<1e-3,at+": not stretched");if(firstH==0){firstH=o[7];t=o[5];}if(o[5]==t)first+=o[6];
                  l=Math.min(l,o[4]);r=Math.max(r,o[4]+o[6]);t=Math.min(t,o[5]);bt=Math.max(bt,o[5]+o[7]);
                  for(int j=0;j<i;j++){float[] q=ps.get(j);if(q[8]==0)continue;check(!(o[4]+.5f<q[4]+q[6]&&q[4]+.5f<o[4]+o[6]&&o[5]+.5f<q[5]+q[7]&&q[5]+.5f<o[5]+o[7]),at+": pieces "+i+","+j+" overlap");}}
                check(s==14||s==15||l<wh[0]*.12f&&r>wh[0]*.88f&&t<1&&bt>wh[1]-1,at+": nearly edge to edge "+l+" "+r+" "+t+" "+bt);
                check(first>wh[0]*.5f||firstH>wh[1]*.3f,at+": the first row large (half the width, or a third of the height: 드래그's tree)");}}}
          check(d>=20,"designed portrait screens: "+d);
          { // 세로 그래프 (owner 12-15 시안 P3): the graph screens put their values over time under the graph, on one time axis
            int[][] g={{com.veloster.vehicle.ClusterPicker.BOOST,1},{com.veloster.vehicle.ClusterPicker.POWER,0},{com.veloster.vehicle.ClusterPicker.POWER,1},{com.veloster.vehicle.ClusterPicker.POWER,3},
                {com.veloster.vehicle.ClusterPicker.POWER,4},{com.veloster.vehicle.ClusterPicker.ECO,0},{com.veloster.vehicle.ClusterPicker.DRAG,0}};
            for(int[] x:g){Pages.Page pg=new Pages.Page();pg.type=Pages.DASH;pg.screen=x[0];int strips=0;
              for(float[] o:Pages.placeOwn(pg,1080,x[0]==com.veloster.vehicle.ClusterPicker.DRAG?2214:1794,x[1]))if(o[8]>0&&Pages.strip(o))strips++;   // 드래그: a 20:9 phone
              check(strips==1,x[0]+"/"+x[1]+": one time strip piece, "+strips);}
            Pages.Page bo=new Pages.Page();bo.type=Pages.DASH;bo.screen=com.veloster.vehicle.ClusterPicker.BOOST;
            for(float[] o:Pages.placeOwn(bo,1080,1794,0))check(!(o[8]>0&&Pages.strip(o)),"부스트 게이지: no strips");
            int[] q=new int[3];float[] o=Pages.strips(300,30,com.veloster.vehicle.Telemetry.BOOST,0,com.veloster.vehicle.Telemetry.THROTTLE_POS);float[] pc={o[1],o[2],o[3],o[4]};
            check(Pages.strip(pc)&&Pages.cardSig(pc)==-1&&Pages.stripWindow(pc)==30000&&Pages.stripSigs(pc,q)==3&&q[0]==com.veloster.vehicle.Telemetry.BOOST&&q[1]==0&&q[2]==com.veloster.vehicle.Telemetry.THROTTLE_POS,"a strip piece reads back its window and values"); }
          { Pages.Page an=new Pages.Page();an.type=Pages.DASH;an.screen=com.veloster.vehicle.ClusterPicker.ANALOG;   // 다이얼 레이스 (owner 12-15): its one tacho on top, not cut as the two dials
            check(Pages.rounds(an.screen,Pages.ANALOG_RACE)==null&&Pages.rounds(an.screen,0)!=null&&Pages.fit(an,1080,1794,Pages.ANALOG_RACE)[0][1]==194,"아날로그 레이스 세로: the tacho alone, no two-dial clip");
            for(int sub=0;sub<2;sub++){int whole=0;for(float[] o:Pages.placeOwn(an,1080,1794,sub))if(o[8]>0)for(float[] rd:Pages.rounds(an.screen,sub))if(rd[0]-rd[2]>=o[0]&&rd[0]+rd[2]<=o[0]+o[2]&&rd[1]-rd[2]>=o[1]&&rd[1]+rd[2]<=o[1]+o[3])whole++;check(whole==2,"아날로그 세로 look "+sub+": both dials whole, "+whole);} }}
        List<float[]> w=Pages.cut(null,1600,856);check(w.size()==4&&w.get(3)[4]==0&&w.get(3)[5]==0&&Math.abs(w.get(3)[7]-856)<.01,"whole at 800:428: exactly the screen");
        w=Pages.cut(null,2400,1080);check(Math.abs(w.get(3)[7]-1080)<.01&&Math.abs(w.get(3)[4]-(2400-1080*800/428f)/2)<.01&&w.get(1)[0]==0&&w.get(2)[0]==799&&w.get(1)[6]+w.get(2)[6]==2400,"whole on 20:9: full height, the sides from its own two edges");
        w=Pages.cut(Pages.rowsFor(3,false),1920,952);check(w.get(3)[0]==0&&w.get(4)[0]==799&&w.get(4)[4]==960,"F1 lying down: its three-piece row between its own two edges, no lighter band at the right");
        { Pages.Page nd=new Pages.Page();nd.type=Pages.DASH;nd.screen=com.veloster.vehicle.ClusterPicker.NEON_DRIVE;
          check(Pages.fit(nd,2400,950)[0][2]==0,"네온 드라이브 whole from y 0: its own clock at the top, no car header"); }
        // the car's header (tabs, clock, its buttons: y 0-52) never on the phone, under its own 상단바 (owner 2026-12-09: two bars)
        for(int s:Pages.dashScreens())for(boolean port:new boolean[]{false,true})for(float[] o:Pages.cut(s==com.veloster.vehicle.ClusterPicker.NEON_DRIVE?null:Pages.rowsFor(s,port),port?1080:2400,port?2000:950,150,Pages.tileSize(Pages.tileLayout(s))))
            check(o[8]==0||o[0]<0||o[1]>=Pages.HEADER,"screen "+s+(port?" portrait":" landscape")+": no car header, a piece from y "+o[1]);   // fills: a 1 px column at x 0 (the background)
        Pages q=Pages.parse(p.toJson());check(q.port.get(6).rows.length==7&&q.port.get(6).rows[1][0]==.7f,"rows kept in JSON");
        Pages o=Pages.parse("{\"port\":[{\"type\":\"dash\",\"screen\":3,\"rows\":[[1,0,0,\"x\",10,5],[0,1,1,1,1],[1,2]]}]}");
        check(o.port.get(3).rows.length==1&&o.port.get(3).rows[0].length==5&&o.port.get(3).rows[0][3]==0,"bad rows: a stray number dropped, share 0 or too short skipped");
    }
    static void recorder()throws Exception{
        File dir=java.nio.file.Files.createTempDirectory("sd-rec").toFile();
        Recorder r=new Recorder(dir);long t0=1796636480000L;
        r.start(t0);File first=r.current();
        r.line(t0,CarOutlet.hello());r.line(t0+1,"{\"labels\":[\"엔진 회전수\",\"차량 속도\",\"a,b\"]}");
        r.line(t0+100,"{\"seq\":1,\"shift\":false,\"v\":[700.0,null,1]}");r.line(t0+1100,"{\"hb\":5}");r.line(t0+1600,"{\"seq\":2,\"shift\":true,\"v\":[6500.5,12.0,2]}");
        check(first.length()==0,"held in the writer under FLUSH_MS");
        r.line(t0+Recorder.FLUSH_MS,"{\"hb\":6}");long kept=first.length();
        check(kept>0&&Recorder.span(first)[2]==6,"flushed after FLUSH_MS: a killed app keeps the drive up to here ("+kept+" B)");
        r.stop();
        check(first.getName().endsWith(".jsonl")&&first.getName().startsWith("drive_"),"name: "+first.getName());
        long[] sp=Recorder.span(first);check(sp[1]-sp[0]==Recorder.FLUSH_MS&&sp[2]==6,"span "+java.util.Arrays.toString(sp));
        check(Recorder.describe(first).endsWith(" · 0:05 · 1 KB"),"describe: "+Recorder.describe(first));
        check(Recorder.size(0).equals("0 KB")&&Recorder.size(300).equals("1 KB")&&Recorder.size(406528).equals("397 KB")&&Recorder.size(4299162).equals("4.1 MB")&&Recorder.size(250L<<20).equals("250 MB")&&Recorder.size(1288490189L).equals("1.2 GB"),"sizes");
        {long[] e=Recorder.ends(first);check(e[0]==sp[0]&&e[1]==sp[1],"ends from head and tail = span: "+java.util.Arrays.toString(e));}
        java.io.StringWriter w=new java.io.StringWriter();int rows=Recorder.toCsv(first,w);
        String[] l=w.toString().split("\r\n");
        check(rows==2&&l.length==3,"CSV rows: "+w);
        check(l[0].equals("time_ms,t_s,shift,엔진 회전수,차량 속도,\"a,b\""),"header: "+l[0]);
        check(l[1].equals((t0+100)+",0.000,0,700.0,,1.0")&&l[2].equals((t0+1600)+",1.500,1,6500.5,12.0,2.0"),"rows: "+l[1]+" | "+l[2]);
        r.start(t0+86400000L);File second=r.current();r.line(t0,"{\"hb\":1}");r.line(t0,"{\"seq\":1,\"v\":[1]}");r.stop();
        check(Recorder.list(dir).get(0).equals(second),"newest first");
        check(first.setLastModified(System.currentTimeMillis()-40L*86400000L),"age the first");
        check(Recorder.prune(dir,0,30L*86400000L,System.currentTimeMillis(),null)==1&&!first.exists()&&second.exists(),"older than 30 days goes");
        r.start(t0+2*86400000L);File third=r.current();for(int i=0;i<200;i++)r.line(t0,"{\"hb\":1234567890}");r.line(t0,"{\"seq\":1,\"v\":[1]}");r.stop();
        check(Recorder.prune(dir,third.length(),0,System.currentTimeMillis(),null)==1&&third.exists()&&!second.exists(),"over the size: the oldest goes");
        check(Recorder.prune(dir,1,0,System.currentTimeMillis(),third)==0&&third.exists(),"never the one being written");
        r.start(t0+3*86400000L);File empty=r.current();r.stop();check(!empty.exists()&&third.exists(),"a link that dropped at once leaves no 0-byte file");
        r.start(t0+4*86400000L);File noVals=r.current();r.line(t0,CarOutlet.hello());r.line(t0,"{\"labels\":[\"a\"]}");r.line(t0,"{\"hb\":1}");r.stop();check(!noVals.exists(),"no state line (dropped before values): no empty drive left");
        {long t=t0+5*86400000L;r.start(t);File a=r.current();r.line(t,"{\"seq\":1,\"v\":[1]}");r.pause(t+1000);
            check(!r.on()&&a.exists(),"pause: the file closed and kept");
            r.start(t+1000+Recorder.RESUME_MS);check(r.current().equals(a)&&Recorder.span(a)[2]==1,"back within RESUME_MS: the same file (owner 12-12)");
            r.line(t+70000,"{\"labels\":[\"a\"]}");r.line(t+70001,"{\"seq\":2,\"v\":[2]}");r.pause(t+71000);
            r.start(t+71001+Recorder.RESUME_MS);File b=r.current();r.stop();check(!b.equals(a)&&Recorder.span(a)[2]==3,"back later: a new file, the first one whole");
            r.start(t+200000);File c=r.current();r.line(t+200000,"{\"seq\":1,\"v\":[1]}");r.stop();r.start(t+202000);check(!r.current().equals(c),"after a stop (기록 중지): a new file, never the stopped one");r.stop();
            r.start(t+300000);File d=r.current();r.line(t+300000,"{\"hb\":1}");r.pause(t+300001);check(!d.exists(),"paused without a state line: gone as at stop");
            r.start(t+302000);check(!r.current().equals(d),"and nothing to go on with");r.stop();}
        File zero=new File(dir,"drive_20200101_000000.jsonl");zero.createNewFile();check(Recorder.prune(dir,0,0,System.currentTimeMillis(),null)==1&&!zero.exists()&&third.exists(),"old 0-byte files go at the next prune");
    }
}
