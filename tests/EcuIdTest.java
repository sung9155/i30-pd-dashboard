// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.util.List;

/** ECU 번호: the requests, the replies (many frames, refused, cut, not text) and what is kept. Every number is made up. */
public final class EcuIdTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static byte[] b(int... v){byte[] r=new byte[v.length];for(int i=0;i<v.length;i++)r[i]=(byte)v[i];return r;}
    private static byte[] f(int did,String text,int... tail){byte[] r=new byte[3+text.length()+tail.length];r[0]=0x62;r[1]=(byte)0xf1;r[2]=(byte)did;
        for(int i=0;i<text.length();i++)r[3+i]=(byte)text.charAt(i);for(int i=0;i<tail.length;i++)r[3+text.length()+i]=(byte)tail[i];return r;}
    private static EcuId.Item item(String key){for(EcuId.Item i:EcuId.ITEMS)if(i.key.equals(key))return i;throw new AssertionError(key);}
    private static String read(String key,byte[] r){String v=EcuId.value(item(key).req,r);return v==null?null:EcuId.text(key,v);}
    private static String all(List<Dtc.Row> rows){StringBuilder s=new StringBuilder();for(Dtc.Row r:rows)s.append(r.text).append('\n');return s.toString();}
    private static EcuId.Read of(int[] ecus,String... kv){EcuId.Read r=new EcuId.Read();for(int e:ecus)r.ecus.add(e);for(int i=0;i<kv.length;i+=2)r.got.put(kv[i],kv[i+1]);return r;}

    public static void main(String[] a){
        // reads only, and nothing that names one car
        java.util.Set<String> keys=new java.util.HashSet<String>();
        for(EcuId.Item i:EcuId.ITEMS){int s=i.req[0]&255;check(s==0x22&&i.req.length==3&&(i.req[1]&255)==0xf1||s==0x09&&i.req.length==2,i.key+": a read");
            check(!i.key.equals("F190")&&!i.key.equals("F18C")&&!i.key.equals("0902"),"no VIN, no serial number");check(keys.add(i.key),i.key+" twice");}

        // asked only when the car is seen standing; a 시험 car without a speed is not
        for(String car:new String[]{"pd_kr","ig_kr"}){CarModel.use(car);boolean pd=car.equals("pd_kr");
            check(EcuId.refuse(true,0)==null&&EcuId.refuse(true,.9f)==null&&EcuId.refuse(true,1)!=null&&EcuId.refuse(true,60)!=null,car+": the speed");
            check((EcuId.refuse(false,0)==null)==pd&&(EcuId.refuse(true,Float.NaN)==null)==pd&&EcuId.title().equals(com.veloster.i18n.UiText.t("ECU 번호"))==pd,car+": no speed, the title");}
        CarModel.use("pd_kr");

        // 09 00: only what the ECU says it has
        byte[] has=b(0x49,0,0x55,0x40,0,0);   // 02 04 06 08 0A
        check(EcuId.supports(has,4)&&EcuId.supports(has,6)&&EcuId.supports(has,10)&&!EcuId.supports(has,1)&&!EcuId.supports(has,11),"the support bits");
        for(byte[] r:new byte[][]{null,{},b(0x7f,9,0x11),b(0x49,0,0x55),b(0x49,4,0x55,0x40,0,0)})check(!EcuId.supports(r,4),"no list: nothing of it asked");

        // text, long replies (the micom hands them over whole), several values
        check("99999-0TEST".equals(read("F187",f(0x87,"99999-0TEST",0x20,0x20,0))),"the padding dropped");
        StringBuilder big=new StringBuilder();for(int i=0;i<240;i++)big.append((char)('A'+i%26));
        check(big.toString().equals(read("F197",f(0x97,big.toString()))),"240 bytes");
        byte[] cal=new byte[3+32];cal[0]=0x49;cal[1]=4;cal[2]=2;for(int i=0;i<16;i++)cal[3+i]=(byte)('A'+i);cal[19]='X';cal[20]='1';
        check("ABCDEFGHIJKLMNOP  X1".equals(read("0904",cal)),"two calibration IDs: "+read("0904",cal));
        check("0012AB00 00000001".equals(read("0906",b(0x49,6,2,0,0x12,0xab,0,0,0,0,1))),"two CVNs, zeros kept");
        check("00000000".equals(read("0906",b(0x49,6,1,0,0,0,0))),"a CVN of zeros is an answer");
        // not text: as bytes, whole; text with bytes behind it
        check("26 12 01 00".equals(read("F195",f(0x95,"",0x26,0x12,0x01,0x00))),"a number: "+read("F195",f(0x95,"",0x26,0x12,0x01,0x00)));
        check("00 01 02".equals(read("F193",f(0x93,"",0,1,2))),"a number from 00: "+read("F193",f(0x93,"",0,1,2)));
        check("TEST_A1  TEST0002  8B 5B 01".equals(read("F100",f(0,"TEST_A1\0\0TEST0002",0,0x8b,0x5b,0x01))),"mixed: "+read("F100",f(0,"TEST_A1\0\0TEST0002",0,0x8b,0x5b,0x01)));
        for(int n=1;n<9;n++)for(int x=0;x<4000;x++){byte[] r=new byte[3+n];r[0]=0x62;r[1]=(byte)0xf1;r[2]=(byte)0x91;int h=x*7919+n;for(int i=0;i<n;i++){r[3+i]=(byte)(h>>>i%4*7);h=h*31+x;}
            String t=read("F191",r);check(t==null||!t.isEmpty(),"every byte string reads as something");if(t!=null)for(int i=0;i<t.length();i++)check(t.charAt(i)>=' '&&t.charAt(i)<=0x7e,"no control characters on the screen");}
        // no value: silence, a refusal, "wait", another request's reply, cut, padding only
        for(byte[] r:new byte[][]{null,{},b(0x7f,0x22,0x31),b(0x7f,0x22,0x78),b(0x62,0xe0,0x01,0x31),f(0x88,"TEST"),b(0x62,0xf1,0x87),b(0x62,0xf1),b(0x62),f(0x87,"",0xff,0xff,0xff),f(0x87,"  ",0,0)})
            check(EcuId.value(item("F187").req,r)==null,"no value: "+java.util.Arrays.toString(r));
        for(byte[] r:new byte[][]{b(0x49,6),b(0x49,6,0),b(0x49,6,1,1,2,3),b(0x49,6,2,1,2,3,4),b(0x49,4,1,'A')})check(EcuId.value(item("0906").req,r)==null,"a cut CVN is none");
        check(EcuId.value(item("0904").req,java.util.Arrays.copyOf(cal,30))==null,"a cut calibration ID is none");

        // what is kept
        com.veloster.i18n.UiText.configure("ko",null);
        int[] both={EcuId.EMS,EcuId.TCU},engine={EcuId.EMS};
        EcuId.Log none=EcuId.Log.parse("");check(all(EcuId.report(none,false)).equals("조회 기록 없음\n"),"never read");
        EcuId.Log l=none.add(of(both,"27.F187","54455354","27.0906","00000001"),20260101);String s=all(EcuId.report(l,false));
        check(s.startsWith("첫 조회 · 비교할 값 없음\n마지막 조회 2026-01-01\n")&&s.contains("TEST\n")&&s.contains("변속기 (TCU) — 답 없음")&&!s.contains("바뀌"),"the first read: "+s);
        check(EcuId.Log.parse(l.toString()).toString().equals(l.toString()),"kept and read again");
        EcuId.Log same=l.add(of(both,"27.F187","54455354","27.0906","00000001"),20260202);s=all(EcuId.report(same,false));
        check(s.startsWith("지난 조회와 같음\n마지막 조회 2026-02-02\n"),"the same: "+s);
        EcuId.Log quiet=same.add(of(both,"27.F187","54455354"),20260303);s=all(EcuId.report(quiet,false));
        check(quiet.changed==0&&s.contains("이번 답 없음 · 2026-02-02\n00000001"),"no answer this time is no change: "+s);
        EcuId.Log other=EcuId.Log.parse(quiet.add(of(both,"27.F187","54455355","27.0906","00000002"),20260404).toString());s=all(EcuId.report(other,false));
        check(other.changed==2&&s.startsWith("바뀐 항목 2\n")&&s.contains("TESU\n바뀌기 전 (2026-03-03): TEST\n")&&s.contains("00000002\n바뀌기 전 (2026-02-02): 00000001\n"),"what changed: "+s);
        s=all(EcuId.report(other.add(of(both,"27.F187","54455355"),20260505),false));
        check(s.startsWith("지난 조회와 같음\n")&&s.contains("바뀌기 전 (2026-03-03): TEST"),"the change stays to be seen: "+s);
        s=all(EcuId.report(l.add(of(both,"27.F187","54455354","27.0906","00000002"),20260202),false));check(s.indexOf("CVN")<s.indexOf("F187"),"what changed comes first: "+s);
        check(other.add(of(both),20260606)==other&&all(EcuId.report(other,true)).startsWith("응답한 제어기 없음 · 시동 켜고 다시\n마지막 조회 2026-04-04"),"nobody answered: the record stays");
        check(all(EcuId.report(none,true)).equals("응답한 제어기 없음 · 시동 켜고 다시\n"),"nobody answered, nothing kept");
        s=all(EcuId.report(none.add(of(engine,"27.F187","54455354"),20260101),false));check(!s.contains("변속기"),"a manual has no transmission: "+s);
        for(String bad:new String[]{"x","20260101","20260101;0;27;27.F187=","20260101;0;27;27.F187=2026:","20260101;0;27;=;;"})check(EcuId.Log.parse(bad).date==0||EcuId.report(EcuId.Log.parse(bad),false)!=null,"a broken record: "+bad);
        for(String cut=other.toString();cut.length()>0;cut=cut.substring(0,cut.length()-1))EcuId.report(EcuId.Log.parse(cut),false);
        for(String w:new String[]{"맵핑","순정"})check(!all(EcuId.report(other,false)).contains(w),"no judgement");
        System.out.println("PASS "+checks+" ECU number checks");
    }
}
