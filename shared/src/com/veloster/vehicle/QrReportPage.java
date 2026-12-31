package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.Qr;
import com.veloster.diagnostics.QrReport;
import com.veloster.i18n.UiText;
import java.io.File;

/** QR 신고 (설정 → 진단, the status row's button; owner 12-26 "담긴 내용"): the QR on the left, all it says on the right, on 800 x 480.
 *  QrReportWin is the window. Nothing leaves the car: a phone's camera reads it and opens the guide page (docs/install/qr.html). */
public final class QrReportPage {
    /** In pit_vehicle_ui: the last report's "number|time" (not a setting: SettingsBackup). */
    public static final String KEY="qr_last";
    static final float QL=12,QT=12,SIDE=456,L=492,R=788;
    static final float[] CLOSE={664,412,788,468};
    /** What a report says of this car. dir: ErrorLog.dir(), null = no records. */
    static QrReport report(String no,String version,String build,Telemetry.Sample[] s,VehicleProfile prof,boolean phone,File dir){
        QrReport r=new QrReport();r.no=no;r.version=version;r.build=build;r.car=CarModel.current().product;
        r.diesel=prof.fuel==VehicleProfile.Fuel.DIESEL;r.gearbox=prof.trans.name();r.can=can(s);r.obd=obd(s);r.phone=phone;
        File[] f=dir==null?new File[0]:CarCrash.kept(dir);   // oldest first
        for(int i=f.length-1;i>=0;i--)try{String t=com.veloster.diagnostics.Report.read(f[i]);if(QrReport.brief(t)!=null)r.records.add(t);}catch(java.io.IOException e){/* the report without it */}
        return r;
    }
    static boolean can(Telemetry.Sample[] s){return !ObdOnly.on&&(ok(s,0)||ok(s,7));}   // OBD로 읽기: they are the engine's replies
    static boolean obd(Telemetry.Sample[] s){return ObdOnly.on&&(ok(s,0)||ok(s,7))||ok(s,Telemetry.FUEL_LEVEL)||ok(s,Telemetry.ABS_LOAD)||ok(s,Telemetry.CAT_TEMP);}
    private static boolean ok(Telemetry.Sample[] s,int i){return s!=null&&s[i]!=null&&s[i].valid;}

    private final QrReport q;private final Qr z;private final String last,lastDay;
    /** last: KEY's value as it was before this report. */
    QrReportPage(QrReport report,String was){q=report;z=q.qr((int)SIDE);String[] w=was==null?new String[0]:was.split("\\|");String d="";
        if(w.length==2&&com.veloster.diagnostics.Report.isNumber(w[0]))try{d=new java.text.SimpleDateFormat("MM-dd HH:mm",java.util.Locale.US).format(new java.util.Date(Long.parseLong(w[1])));}catch(NumberFormatException e){/* none */}
        last=d.isEmpty()?null:w[0];lastDay=d;}

    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF box=new RectF();
    /** The smallest text drawn (the test). */
    float least=99;
    void draw(Canvas c){
        c.drawColor(Look.BG);round(c,QL,QT,QL+SIDE,QT+SIDE,Look.R_CARD,Look.night?0xffc8c8c8:0xffffffff);
        int px=(int)SIDE/(z.size+2*Qr.QUIET);float at=(int)((SIDE-z.size*px)/2);
        p.setAntiAlias(false);p.setColor(0xff000000);   // whole pixels, a run of squares at a time
        for(int y=0;y<z.size;y++)for(int x=0;x<z.size;x++){int e=x;while(e<z.size&&z.dark[y][e])e++;if(e>x){c.drawRect(QL+at+x*px,QT+at+y*px,QL+at+e*px,QT+at+(y+1)*px,p);x=e;}}
        p.setAntiAlias(true);
        text(c,UiText.t("QR 신고"),L,36,20,R-L,Look.TEXT,true);
        text(c,UiText.t("신고 번호"),L,66,14,R-L,Look.TEXT2,false);text(c,q.no,L,102,34,R-L,Look.accent(),true);
        round(c,L,118,R,384,Look.R_CARD,Look.S1);
        String name=UiText.t(CarModel.current().name);
        String[] k={UiText.t("앱 버전"),UiText.t("차"),UiText.t("내비"),UiText.t("연결")},
            v={q.version,(name.isEmpty()?q.car:name)+" · "+UiText.t(q.diesel?"디젤":"가솔린")+" · "+UiText.t(VehicleProfile.transName(VehicleProfile.Trans.valueOf(q.gearbox))),q.build,
                UiText.t(q.can?"CAN 수신":"CAN 없음")+" · "+UiText.t(q.obd?"OBD 응답":"OBD 없음")+" · "+UiText.t(q.phone?"폰 연결됨":"폰 없음")};
        float kw=0,y=143;for(String s:k)kw=Math.max(kw,width(s,13,false));
        for(int i=0;i<4;i++,y+=25){text(c,k[i],L+12,y,13,kw+1,Look.TEXT2,false);text(c,v[i],L+22+kw,y,15,R-12-(L+22+kw),Look.TEXT,false);}
        p.setColor(Look.LINE);c.drawRect(L+12,y-13,R-12,y-12,p);y+=9;
        String n=q.records.isEmpty()?UiText.t("없음"):q.taken+(q.taken<q.records.size()?" / "+q.records.size():"");float nw=width(n,14,false);
        text(c,UiText.t("최근 오류"),L+12,y,15,R-L-36-nw,Look.TEXT,true);text(c,n,R-12-nw,y,14,nw+1,Look.TEXT2,false);
        y+=12;
        for(String b:q.briefs()){String[] w=b.split(" ");boolean stall=w[0].charAt(0)=='S';String day=w[1].replace('_',' '),what=w.length>4&&stall?w[4]:w.length>3?w[3]:"";float dw=width(day,13,false);   // a stall's first place is Android's, the second ours
            round(c,L+10,y,R-10,y+46,10,Look.S2);
            text(c,UiText.t(stall?"앱 멈춤":"앱 꺼짐")+(w[0].length()>1?" "+w[0].substring(1)+UiText.t("초"):""),L+22,y+19,15,R-L-54-dw,Look.TEXT,false);text(c,day,R-22-dw,y+19,13,dw+1,Look.TEXT2,false);
            text(c,what.replaceAll(":\\d+$",""),L+22,y+37,13,R-L-44,Look.TEXT2,false);y+=51;}
        if(last!=null){text(c,UiText.t("지난 번호")+" · "+lastDay,L,430,13,CLOSE[0]-L-10,Look.TEXT2,false);text(c,last,L,455,17,CLOSE[0]-L-10,Look.TEXT,false);}
        round(c,CLOSE[0],CLOSE[1],CLOSE[2],CLOSE[3],Look.R_BTN,Look.S2);String s=UiText.t("닫기");text(c,s,(CLOSE[0]+CLOSE[2]-width(s,18,true))/2,447,18,124,Look.TEXT,true);
    }
    private void round(Canvas c,float l,float t,float r,float b,float rad,int color){box.set(l,t,r,b);p.setColor(color);c.drawRoundRect(box,rad,rad,p);}
    private float width(String s,float z,boolean b){p.setTypeface(b?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);p.setTextSize(z);return p.measureText(s);}
    /** One line, smaller when it is wider than max. */
    private void text(Canvas c,String s,float x,float y,float z,float max,int color,boolean b){
        float w=width(s,z,b);if(w>max)p.setTextSize(z*=max/w);if(!s.isEmpty())least=Math.min(least,z);p.setColor(color);c.drawText(s,x,y,p);}
}
