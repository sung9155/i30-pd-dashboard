package com.i30pd.seconddisplay;

import java.util.List;

/** 내비 목적지 on the phone (from upstream 7c68a868): Photon's answer as places in Korea, the car's dest line (which the car's
 *  NaviDest takes), and the kept lists. */
public final class PlacesTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] a)throws Exception{
        String json="{\"features\":["
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[126.9706,37.5547]},\"properties\":{\"countrycode\":\"KR\",\"name\":\"서울역\",\"city\":\"서울\",\"district\":\"중구\",\"street\":\"한강대로\",\"housenumber\":\"405\"}},"
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[126.9706,37.5547]},\"properties\":{\"countrycode\":\"KR\",\"name\":\"서울역\"}},"
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[139.69,35.68]},\"properties\":{\"countrycode\":\"JP\",\"name\":\"東京\"}},"
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[129.04,35.11]},\"properties\":{\"countrycode\":\"KR\",\"city\":\"부산\",\"street\":\"중앙대로\",\"housenumber\":\"206\"}}]}";
        List<Places.Place> l=Places.photon(json);
        check(l.size()==2,"Korea only, each place once: "+l.size());
        check(l.get(0).name.equals("서울역")&&l.get(0).addr.equals("서울 중구 한강대로 405")&&l.get(0).lat.equals("37.554699"),"name and address: "+l.get(0).addr+" "+l.get(0).lat);
        check(l.get(1).name.equals("부산 중앙대로 206")&&l.get(1).addr.isEmpty(),"no name: the address is the name");
        // the same place listed twice by Photon (12-17 서울역): same name and address, same name close by, any name on one spot
        String dupJson="{\"features\":["
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[126.9726,37.5559]},\"properties\":{\"countrycode\":\"KR\",\"name\":\"서울역\",\"city\":\"서울\",\"street\":\"세종대로\"}},"
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[126.9700,37.5540]},\"properties\":{\"countrycode\":\"KR\",\"name\":\"서울역\",\"city\":\"서울\",\"street\":\"세종대로\"}},"
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[126.97265,37.55595]},\"properties\":{\"countrycode\":\"KR\",\"name\":\"서울역\",\"city\":\"서울\",\"street\":\"한강대로\"}},"
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[126.97261,37.55591]},\"properties\":{\"countrycode\":\"KR\",\"name\":\"서울역 광장\"}},"
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[126.9680,37.5500]},\"properties\":{\"countrycode\":\"KR\",\"name\":\"서울역\",\"city\":\"서울\",\"street\":\"청파로\"}},"
            +"{\"geometry\":{\"type\":\"Point\",\"coordinates\":[127.0,37.6]},\"properties\":{\"countrycode\":\"KR\",\"name\":\"서울역\"}}]}";
        List<Places.Place> d=Places.photon(dupJson);
        check(d.size()==3&&d.get(1).addr.equals("서울 청파로")&&d.get(2).addr.isEmpty(),"one row per place, far ones and other addresses kept: "+d.size());
        String line=Places.line(l.get(0),"0123456789abcdef");
        check(line.startsWith("{\"cmd\":\"dest\",\"id\":\"0123456789abcdef\",\"t\":\"route\",\"n\":\"서울역\"")&&line.contains("\"lo\":\"126.970596\""),line);
        check(com.veloster.vehicle.CarOutlet.command(line).contains("\"r\":\"wait\""),"the car takes the line (no car data here: wait, not bad)");
        check(com.veloster.vehicle.CarOutlet.command(Places.line(Places.words("서울역"),"00000000000000aa")).contains("\"r\":\"wait\""),"words only too");
        check(Places.words("  서울\u0007  역\n ")!=null&&Places.words("  서울\u0007  역\n ").name.equals("서울 역")&&Places.words(" \n")==null,"typed words cleaned");
        List<Places.Place> kept=Places.load(Places.save(l),10);
        check(kept.size()==2&&kept.get(0).key().equals(l.get(0).key())&&kept.get(1).name.equals(l.get(1).name),"kept and read back");
        List<Places.Place> r=Places.front(kept,l.get(1),10);
        check(r.size()==2&&r.get(0).name.equals(l.get(1).name),"the newest first, once");
        check(Places.load("broken",10).isEmpty(),"a broken list: empty");
        List<Places.Place> m=Places.move(kept,1,0);
        check(m.get(0).key().equals(kept.get(1).key())&&m.get(1).key().equals(kept.get(0).key())&&kept.get(0).key().equals(l.get(0).key()),"moved to the top, the old list kept");
        check(Places.move(kept,0,99).get(1).key().equals(kept.get(0).key())&&Places.move(kept,5,0).size()==2,"moves past the end clamp");
        Places.Place home=Places.named(kept.get(0),"  home ");
        check(home!=null&&home.name.equals("home")&&home.key().equals(kept.get(0).key())&&Places.named(kept.get(0)," ")==null,"renamed: same place, blank refused");
        check(Places.RECENT==20,"recent keeps 20");
        check("내비로 보냄".equals(Places.result("sent"))&&Places.result("dup")==null&&"정차 중에만".equals(Places.result("moving"))&&"보내기 실패".equals(Places.result("bad")),"answers");
        // 내비 검색 (from upstream 3a23e795): the car's list as places with distance · address · fuel, odd rows skipped, the words cut to 60
        java.util.List<String> rows=new java.util.ArrayList<String>();
        java.util.List<Places.Place> nv=Places.navi(com.veloster.vehicle.SettingsBackup.parseJson("{\"l\":[[\"GS칼텍스\",\"서울 중구\",570,\"37.554700\",\"126.970600\",\"1689\"],[\"서울역\",\"\",1100,\"37.556\",\"126.972\",\"\"],[\"x\",\"\",1,\"0\",\"0\",\"\"],[\"y\"]]}").get("l"),rows);
        check(nv.size()==2&&rows.size()==2&&nv.get(0).route&&"37.554700".equals(nv.get(0).lat),"navi rows: "+nv.size());
        check(rows.get(0).equals("GS칼텍스\n570 m · 서울 중구 · 1,689원")&&rows.get(1).equals("서울역\n1.1 km"),"navi row text: "+rows);
        check(Places.naviLine(new String(new char[70]).replace('\0','가'),"ab").contains("\"q\":\""+new String(new char[60]).replace('\0','가')+"\"}"),"words cut to 60");
        // 음성 입력 (owner 12-16): the mic only with a recognizer the app can see (Android 11+: the manifest's queries), its words into the box
        String dest=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/seconddisplay/src/com/i30pd/seconddisplay/Dest.java")),"UTF-8");
        String man=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/seconddisplay/AndroidManifest.xml")),"UTF-8");
        String act=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/seconddisplay/src/com/i30pd/seconddisplay/MainActivity.java")),"UTF-8");
        check(dest.contains("if(voice(a)){")&&dest.contains("else box.addView(q);")&&dest.contains("\"ko-KR\"")&&man.contains("android.speech.action.RECOGNIZE_SPEECH")
            &&act.contains("Dest.heard(this,res,data)")&&dest.contains("if(res!=android.app.Activity.RESULT_OK||data==null||q==null)return;"),"voice input: hidden without a recognizer, Korean, a failure quiet");
        // 연결 시 보내기 (12-26: the same place kept again was never offered again until the app restarted)
        Places.Once once=new Places.Once();Places.Place at=Places.photon(json).get(0);
        check(!once.first(null)&&once.first(at)&&!once.first(at),"offered once, not at each reconnect");once.kept();check(once.first(at),"kept again: offered again");
        check(dest.contains("if(a.link==null){offered.kept();")&&dest.contains("if(!offered.first(p))return;"),"Dest asks it");
        // the ongoing link notification and the drive summary had one number (12-26): each wrote over the other
        String link=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/seconddisplay/src/com/i30pd/seconddisplay/LinkService.java")),"UTF-8");
        java.util.regex.Matcher tn=java.util.regex.Pattern.compile("TRIP_NOTE=(\\d+);").matcher(act),ln=java.util.regex.Pattern.compile("startForeground\\((\\w+)").matcher(link);
        check(tn.find()&&ln.find(),"both numbers found");String no=ln.group(1);
        if(!no.matches("\\d+")){java.util.regex.Matcher c=java.util.regex.Pattern.compile("\\b"+no+"=(\\d+)").matcher(link);check(c.find(),"LinkService's number");no=c.group(1);}
        check(!tn.group(1).equals(no)&&Integer.parseInt(tn.group(1))>2,"notification numbers differ: "+tn.group(1)+" "+no);
        System.out.println("PASS: PlacesTest");
    }
}
