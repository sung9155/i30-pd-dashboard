package com.veloster.diagnostics;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** QR 신고: what the car's QR says, and the address it opens. Nothing goes from the car: a phone's camera opens the address, the user
 *  reads the report and sends it. Only the fields below exist, each cut to plain letters: no chassis number, place, speed, distance,
 *  phone name or address is ever asked for. The number is Report.number()'s, so scripts/answer.py works.
 *  Plain Java (tests/QrReportTest.java). */
public final class QrReport {
    /** The report's number; the app's version; Build.PRODUCT; the head unit's build (Build.VERSION.INCREMENTAL). */
    public String no="",version="",car="",build="";
    public boolean diesel,can,obd,phone;
    /** VehicleProfile's: DCT MT AT IVT. */
    public String gearbox="";
    /** A crash or stall record each (CarCrash.text), the newest first. */
    public final List<String> records=new ArrayList<String>();
    /** Records a QR takes at most, and the module (px of the 800 x 480 screen) it should not go under: fewer records first. 5 px is
     *  1.1 mm on the 8 inch screen; at 4 a soft picture from 45 cm was no longer read (2026-12-26, a made-up phone camera). */
    public static final int RECORDS=2,PX=5;
    /** How many of the records this report's QR carries (qr sets it). */
    public int taken=RECORDS;
    /** The QR for a square of room px: as many records as PX allows. Without records it always fits (the longest is under 200 letters). */
    public Qr qr(int room){
        for(taken=Math.min(RECORDS,records.size());;taken--){Qr q=Qr.fit(bytes(pageUrl()),room,PX);if(q!=null||taken==0)return q;}
    }
    /** The guide page it opens. It fills Report's form in when its link is pressed. */
    public static final String PAGE="https://sung9155.github.io/i30-pd-dashboard/install/qr.html";

    private static byte[] bytes(String s){byte[] b=new byte[s.length()];for(int i=0;i<b.length;i++)b[i]=(byte)s.charAt(i);return b;}   // plain ASCII
    static String plain(String s,int max){s=s==null?"":s.replaceAll("[^A-Za-z0-9._:$-]","");return s.length()>max?s.substring(0,max):s;}

    private static final Pattern HEAD=Pattern.compile("^(\\S+ \\S+?)(?: (\\d+)s)? \\d{4}-(\\d\\d-\\d\\d) (\\d\\d:\\d\\d):\\d\\d · ([^ \\n]+)"),
        FRAME=Pattern.compile("(?m)^  at ([\\w.$]+)\\.([\\w$<>]+)\\((?:[^:)]*:(\\d+))?");
    /** A record in one line of plain letters: C (꺼짐) or S (멈춤, its seconds), when, the version, the error, the first place and our first
     *  two. No log lines, no messages. null: not a record. */
    public static String brief(String t){
        Matcher h=HEAD.matcher(t==null?"":t);if(!h.find())return null;
        boolean stall=h.group(1).startsWith(CarCrash.STALL);
        StringBuilder b=new StringBuilder(stall?"S"+(h.group(2)==null?"":h.group(2)):"C").append(' ').append(h.group(3)).append('_').append(h.group(4)).append(' ').append(plain(h.group(5),24));
        int end=t.indexOf("\n-- ");String body=end<0?t:t.substring(0,end);
        if(!stall){String[] l=body.split("\n");String e="";for(int i=1;i<l.length;i++)if(!l[i].startsWith("  "))e=l[i].replace("Caused by: ","");   // the last cause
            b.append(' ').append(plain(e.substring(e.lastIndexOf('.')+1),40));}
        Matcher f=FRAME.matcher(body);int n=0,ours=0;
        while(f.find()){boolean o=f.group(1).startsWith("com.veloster.");if(n++>0&&!o)continue;
            String c=f.group(1);b.append(' ').append(plain(c.substring(c.lastIndexOf('.')+1)+"."+f.group(2)+(f.group(3)==null?"":":"+f.group(3)),48));
            if(o&&++ours==2)break;}
        return b.toString();
    }
    /** The newest records' lines. */
    public List<String> briefs(){List<String> l=new ArrayList<String>();for(String r:records){String s=brief(r);if(s!=null&&l.size()<taken)l.add(s);}return l;}

    /** The address: the page, the report after # (a browser keeps that part to itself): 1~number~version~build~car~P|D gearbox~flags~records. */
    public String pageUrl(){
        StringBuilder b=new StringBuilder(PAGE).append("#1~").append(no).append('~').append(plain(version,24)).append('~').append(plain(build,40)).append('~').append(plain(car,16))
            .append('~').append(diesel?'D':'P').append(plain(gearbox,4)).append('~').append(can?1:0).append(obd?1:0).append(phone?1:0);
        for(String s:briefs())b.append('~').append(s.replace(' ','!'));
        return b.toString();
    }
}
