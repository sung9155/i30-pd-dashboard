// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * ECU 번호 (owner 12-28): the numbers an engine or transmission ECU gives about itself, to compare after an ECU update or a map
 * change. What is asked is this table and nothing else: standard OBD service 09 and UDS 22 identifiers, no scan, no write, no
 * session change. Not in it on purpose, as they name one car: the VIN (09 02, 22 F190) and the ECU's serial number (22 F18C).
 *
 * Sources: ISO 14229-1's identifiers as listed in commaai/opendbc opendbc/car/uds.py (DATA_IDENTIFIER_TYPE); F100 is Hyundai's,
 * asked by opendbc/car/hyundai/values.py (FW_QUERY_CONFIG); service 09 and its reply layout from rnd-ash/ecu_diagnostics
 * src/obd2/service09.rs (SAE J1979). No judgement ("mapped", "stock"): nothing here can tell. No Android: host-tested.
 */
public final class EcuId {
    private EcuId(){}
    /** The store's key; "maint_" so that it stays with 정비's records (SettingsBackup leaves those out of its file). */
    static final String KEY="maint_ecu_id";
    static final int EMS=0x27,TCU=0x26;
    /** "ECU 번호", and 시험 on a car it was never tried in. */
    static String title(){return UiText.t("ECU 번호")+(CarModel.current().asks()?"":" · "+UiText.t("시험"));}
    /** Why nothing may be asked now, null = standing. A speed that is not coming: the PD's says standing (as 고장코드), any other car's may
     *  just not be read right yet, so it is no. */
    static String refuse(boolean known,float kmh){
        if(known&&!Float.isNaN(kmh))return kmh<1?null:"주행 중 불가 · 정차 후";
        return CarModel.current().asks()?null:"속도 신호 없음 · 조회 불가";}
    static String name(int ecu){return ecu==EMS?"엔진 (EMS)":"변속기 (TCU)";}

    public static final class Item {
        public final byte[] req;public final String key,name;
        private Item(String name,int... q){this.name=name;req=new byte[q.length];StringBuilder s=new StringBuilder();
            for(int i=0;i<q.length;i++){req[i]=(byte)q[i];if(i>0||q[0]!=0x22)s.append(String.format("%02X",q[i]));}key=s.toString();}
    }
    /** 09 00: which of service 09 the ECU has; only those are asked. */
    static final byte[] SUPPORT={0x09,0x00};
    static final Item[] ITEMS={
        new Item("부품 번호",0x22,0xF1,0x87),
        new Item("시스템 이름",0x22,0xF1,0x97),
        new Item("현대 식별 문자",0x22,0xF1,0x00),
        new Item("ECU 이름 (OBD)",0x09,0x0A),
        new Item("보정 ID (OBD)",0x09,0x04),
        new Item("보정 검증값 CVN",0x09,0x06),
        new Item("응용 소프트웨어",0x22,0xF1,0x81),
        new Item("보정 데이터",0x22,0xF1,0x82),
        new Item("부트 소프트웨어",0x22,0xF1,0x80),
        new Item("소프트웨어 번호",0x22,0xF1,0x88),
        new Item("소프트웨어 버전",0x22,0xF1,0x89),
        new Item("하드웨어 번호",0x22,0xF1,0x91),
        new Item("공급사",0x22,0xF1,0x8A),
        new Item("공급사 하드웨어 번호",0x22,0xF1,0x92),
        new Item("공급사 하드웨어 버전",0x22,0xF1,0x93),
        new Item("공급사 소프트웨어 번호",0x22,0xF1,0x94),
        new Item("공급사 소프트웨어 버전",0x22,0xF1,0x95)};

    /** Is PID pid in the reply to 09 00 (49 00, then 32 bits from PID 1)? A short or other reply: no, so it is not asked. */
    static boolean supports(byte[] r,int pid){
        return r!=null&&r.length>=6&&(r[0]&255)==0x49&&r[1]==0&&pid>0&&pid<=32&&(r[2+(pid-1)/8]&0x80>>(pid-1)%8)!=0;}

    /** The value in a reply, as hex; null for none, a refusal, another request's reply, a cut one, or nothing but padding. */
    static String value(byte[] req,byte[] r){
        if(r==null||r.length<=req.length||(r[0]&255)!=(req[0]&255)+0x40)return null;
        for(int i=1;i<req.length;i++)if(r[i]!=req[i])return null;
        int from=req.length,to=r.length;
        if(req[0]==0x09){   // the count of values, then each at its fixed length
            int n=r[from++]&255,size=req[1]==0x04?16:req[1]==0x06?4:20;
            if(n==0||to-from<n*size)return null;to=from+n*size;}
        boolean any=req[0]==0x09&&req[1]==0x06;StringBuilder s=new StringBuilder();   // a CVN of zeros is a value
        for(int i=from;i<to;i++){int b=r[i]&255;if(b!=0&&b!=0xff&&b!=' ')any=true;s.append(String.format("%02X",b));}
        return any?s.toString():null;
    }

    /** A kept value to read: text where it is text (padding dropped), the bytes in hex where it is not. */
    static String text(String key,String hex){
        int n=hex.length()/2;int[] b=new int[n];for(int i=0;i<n;i++)b[i]=Integer.parseInt(hex.substring(2*i,2*i+2),16);
        StringBuilder out=new StringBuilder();
        if(key.equals("0906")){for(int i=0;i<n;i++)out.append(i>0&&i%4==0?" ":"").append(String.format("%02X",b[i]));return out.toString();}
        if(key.equals("0904")&&n>16){for(int i=0;i<n;i+=16)out.append(i>0?"  ":"").append(text(key,hex.substring(2*i,Math.min(hex.length(),2*i+32))));return out.toString();}   // 16 letters each, no gap between full ones
        int all=n;while(n>0&&(b[n-1]==0||b[n-1]==0xff||b[n-1]==' '))n--;
        boolean plain=true;for(int i=0;i<n;i++)if(b[i]!=0&&(b[i]<0x20||b[i]>0x7e||n<4&&b[i]!=0&&!Character.isLetterOrDigit(b[i])))plain=false;
        if(!plain){boolean word=false;for(int i=0;i<n;i++)word|=run(b,i,n);if(!word)n=all;}   // a number: its last 00 is part of it
        for(int i=0;i<n;){int e=i;while(e<n&&b[e]>=0x20&&b[e]<=0x7e)e++;
            String run="";if(e-i>=4||plain&&e>i){StringBuilder t=new StringBuilder();for(int k=i;k<e;k++)t.append((char)b[k]);run=t.toString().trim();}   // under 4 letters among other bytes: chance
            else{e=i;while(e<n&&(b[e]!=0||n==all)&&!run(b,e,n)){run+=(run.isEmpty()?"":" ")+String.format("%02X",b[e]);e++;}}
            if(!run.isEmpty())out.append(out.length()>0?"  ":"").append(run);
            i=e;while(i<n&&b[i]==0)i++;}
        return out.toString();
    }
    private static boolean run(int[] b,int i,int n){for(int k=i;k<i+4;k++)if(k>=n||b[k]<0x20||b[k]>0x7e)return false;return true;}

    /** One read: "27.F187" -> hex. The ECUs that were asked, in order (a manual has no transmission ECU). */
    public static final class Read {
        public final Map<String,String> got=new TreeMap<String,String>();public final List<Integer> ecus=new ArrayList<Integer>();
        static String at(int ecu,Item it){return String.format("%02X.",ecu)+it.key;}
    }
    /** What is kept of a value: the last one and when it was read; the one before its last change, and when that was last read (0: never changed). */
    static final class Kept { String hex,was;int date,wasDate; }
    /** The kept record: the last read's date and how many values changed in it, -1 for the first read (nothing to compare with) ("20261228;2;27.F187=20261228:3132,20260101:3131;..."). */
    public static final class Log {
        public int date,changed=-1;final Map<String,Kept> all=new TreeMap<String,Kept>();final List<Integer> ecus=new ArrayList<Integer>();
        public static Log parse(String s){
            Log l=new Log();if(s==null||s.isEmpty())return l;
            try{String[] p=s.split(";");l.date=Integer.parseInt(p[0]);l.changed=Integer.parseInt(p[1]);
                for(String e:p[2].split(","))l.ecus.add(Integer.parseInt(e,16));
                for(int i=3;i<p.length;i++){int q=p[i].indexOf('=');String[] v=p[i].substring(q+1).split("[,:]");Kept k=new Kept();
                    k.date=Integer.parseInt(v[0]);k.hex=v[1];if(v.length>3){k.wasDate=Integer.parseInt(v[2]);k.was=v[3];}l.all.put(p[i].substring(0,q),k);}
                return l;}
            catch(RuntimeException e){return new Log();}   // cut or from another build: as if never read
        }
        @Override public String toString(){
            StringBuilder s=new StringBuilder().append(date).append(';').append(changed).append(';');
            for(int i=0;i<ecus.size();i++)s.append(i>0?",":"").append(String.format("%02X",ecus.get(i)));
            for(Map.Entry<String,Kept> e:all.entrySet()){Kept k=e.getValue();s.append(';').append(e.getKey()).append('=').append(k.date).append(':').append(k.hex);
                if(k.was!=null)s.append(',').append(k.wasDate).append(':').append(k.was);}
            return s.toString();}
        /** This read into the record. No answer this time changes nothing: the value kept stays, with its own date. */
        Log add(Read r,int today){
            if(r.got.isEmpty())return this;
            Log l=date==0?new Log():parse(toString());l.changed=date==0?-1:0;l.date=today;l.ecus.clear();l.ecus.addAll(r.ecus);
            for(Map.Entry<String,String> e:r.got.entrySet()){Kept k=l.all.get(e.getKey());
                if(k==null)l.all.put(e.getKey(),k=new Kept());
                else if(!k.hex.equals(e.getValue())){k.was=k.hex;k.wasDate=k.date;l.changed++;}
                k.hex=e.getValue();k.date=today;}
            return l;}
    }

    /** The window's rows: the record as last read. silent: a read was just made and no ECU answered. Amber: a value that has changed. */
    static List<Dtc.Row> report(Log l,boolean silent){
        List<Dtc.Row> out=new ArrayList<Dtc.Row>();
        if(silent)out.add(new Dtc.Row(UiText.t("응답한 제어기 없음 · 시동 켜고 다시"),17,Dtc.RED,true,0));
        if(l.date==0){if(!silent)out.add(new Dtc.Row(UiText.t("조회 기록 없음"),17,Dtc.WHITE,true,0));return out;}
        if(!silent)out.add(new Dtc.Row(l.changed>0?UiText.t("바뀐 항목")+" "+l.changed:UiText.t(l.changed<0?"첫 조회 · 비교할 값 없음":"지난 조회와 같음"),17,l.changed>0?Dtc.AMBER:Dtc.WHITE,true,0));
        out.add(new Dtc.Row(UiText.t("마지막 조회")+" "+date(l.date),14,Dtc.GREY,false,0));
        for(int ecu:l.ecus){
            StringBuilder none=new StringBuilder();List<Dtc.Row> rows=new ArrayList<Dtc.Row>(),rest=new ArrayList<Dtc.Row>();boolean answered=false;
            for(Item it:ITEMS){Kept k=l.all.get(Read.at(ecu,it));String label=UiText.t(it.name)+" "+(it.req[0]==0x09?"09 "+it.key.substring(2):it.key);
                if(k==null){none.append(none.length()>0?", ":"").append(label);continue;}
                boolean now=k.date==l.date,changed=k.was!=null;answered|=now;List<Dtc.Row> to=changed?rows:rest;   // what has changed comes first
                to.add(new Dtc.Row(label+(now?"":" · "+UiText.t("이번 답 없음")+" · "+date(k.date)),14,Dtc.GREY,false,10));
                to.add(new Dtc.Row(text(it.key,k.hex),17,!now?Dtc.GREY:changed?Dtc.AMBER:Dtc.WHITE,true,0));
                if(changed)to.add(new Dtc.Row(UiText.t("바뀌기 전")+" ("+date(k.wasDate)+"): "+text(it.key,k.was),14,Dtc.BODY,false,0));}
            out.add(new Dtc.Row(UiText.t(name(ecu))+(answered?"":" — "+UiText.t("답 없음")),15,Dtc.GREY,true,16));
            out.addAll(rows);out.addAll(rest);
            if(answered&&none.length()>0)out.add(new Dtc.Row(UiText.t("답 없음")+": "+none,13,Dtc.GREY,false,10));
        }
        out.add(new Dtc.Row(UiText.t("읽기만 함 · 차대번호와 일련번호는 읽지 않음"),13,0xff78909c,false,16));
        return out;
    }
    static String date(int ymd){return String.format(java.util.Locale.US,"%04d-%02d-%02d",ymd/10000,ymd/100%100,ymd%100);}
}
