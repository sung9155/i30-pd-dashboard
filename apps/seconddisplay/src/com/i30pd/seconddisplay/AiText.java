// SPDX-License-Identifier: GPL-3.0-only
package com.i30pd.seconddisplay;

import com.veloster.diagnostics.Report;
import com.veloster.i18n.UiText;
import com.veloster.vehicle.Dtc;
import com.veloster.vehicle.TripSummary;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** AI 질문 글 (owner 2027-01-01): the question the user takes to an AI app by hand (AskAi: copy or share; the app itself sends
 *  nothing). Made of what the phone holds: the typed symptom and trouble codes, the car, the chosen drive beside the ten
 *  before it, the last car state. A value never received has no line. Never in it: a place, a date or time of day, the
 *  exact odometer, the top speed. Plain Java: host-tested (AiTextTest). */
public final class AiText {
    private AiText(){}
    static final int BEFORE=10;
    private static final Pattern CODE=Pattern.compile("(?<![0-9A-Z])([PCBU][0-3][0-9A-F]{3})(?:-[0-9A-F]{2})?(?![0-9A-Z])");

    /** The trouble codes in what was typed, each once, as "P0299 터보 과급 압력 부족 (언더부스트)". */
    public static List<String> codes(String typed){
        java.util.LinkedHashSet<String> l=new java.util.LinkedHashSet<String>();Matcher m=CODE.matcher(up(typed));
        while(m.find())l.add(m.group(1)+" "+new Dtc(m.group(1),-1,-1).description());
        return new java.util.ArrayList<String>(l);
    }
    /** Something typed there is not a code (P12, P0G99, a word). */
    public static boolean wrong(String typed){
        String s=CODE.matcher(up(typed)).replaceAll(" ");
        for(int i=0;i<s.length();i++)if(Character.isLetterOrDigit(s.charAt(i)))return true;
        return false;
    }
    private static String up(String s){return s==null?"":s.toUpperCase(Locale.US);}

    /** What the user typed without what names a car or a person: Report.mask's, a VIN, a number plate. */
    public static String mask(String s){
        String r=Report.mask((s==null?"":s).replaceAll("(?i)(?<![0-9A-Z])(?=[A-Z]*[0-9])(?=[0-9]*[A-Z])[A-HJ-NPR-Z0-9]{17}(?![0-9A-Z])","<차대번호>")
            .replaceAll("(?<![0-9])[0-9]{2,3}\\s?[\\uac00-\\ud7a3]\\s?[0-9]{4}(?![0-9])","<차량 번호>"));
        for(String k:new String[]{"<차대번호>","<차량 번호>","<메일>","<전화번호>","<기기번호>"})r=r.replace(k,t(k));
        return r.replaceAll("\\s+"," ").trim();
    }

    /** car: "현대 i30 PD · 1.6 터보 · 7단 DCT", null while no car was ever connected. sel: the drive shown, null without one;
     *  trips: all of them, the newest first. */
    public static String make(String symptom,String typed,String car,DriveLog.Trip sel,List<DriveLog.Trip> trips,LastCar lc,long wall){
        StringBuilder b=new StringBuilder();
        line(b,t("내 차 상태를 보고 원인을 찾아 줘."));
        head(b,"[답하는 방법]");
        for(String s:new String[]{"운전하면 위험한 상태면 맨 앞에 말해 줘","쉬운 말로, 가능성 높은 원인부터","원인마다 근거로 쓴 값을 함께","돈 안 드는 점검부터, 부품 교환은 마지막에","값이 모자라면 짐작하지 말고 무엇을 더 확인할지 말해 줘"})line(b,"- "+t(s));
        String sy=mask(symptom);head(b,"[증상]");line(b,sy.isEmpty()?t("적지 않음"):sy);
        List<String> c=codes(typed);head(b,"[고장 코드]");
        for(String s:c)line(b,s.substring(0,5)+" · "+s.substring(6));
        line(b,t(c.isEmpty()?"적지 않음 (조회했는지 모름)":"내가 적은 코드, 지금도 고장인지는 모름"));
        double[] v=lc==null?null:lc.v;boolean any=lc!=null&&lc.any(),odo=any&&ok(v[LastCar.ODO]);
        if(car!=null||odo){head(b,"[차]");if(car!=null)line(b,car);
            if(odo)line(b,f("주행거리 약 %s km",n(Math.max(1,Math.round(v[LastCar.ODO]/1000))*1000)));}
        if(sel!=null)drive(b,sel,trips);
        TripSummary.Battery q=sel==null?null:sel.bat;boolean bat=any&&ok(v[LastCar.BAT]);
        if(q!=null&&q.any()||bat){head(b,"[12V 배터리]");
            if(q!=null&&q.any())line(b,f(q.ref?"주행 중 충전율(참고) %s":"주행 중 충전율 %s",n(q.soc0)+(ok(q.soc1)?" → "+n(q.soc1):"")+" %")+(ok(q.vMin)&&ok(q.vMax)?" · "+f("전압 %s V",range(q.vMin,q.vMax,1)):""));
            if(bat)line(b,f("마지막 전압 %s V",d(v[LastCar.BAT],1)));}
        if(any)state(b,lc,wall);
        head(b,"[이 글에 없는 것]");line(b,t("엔진 경고등, 고장 순간의 값, 변속기 온도, 소리와 진동"));
        if(sel!=null)line(b,t("최고값은 주행 전체에서 가장 높은 값이고 언제인지는 모름"));
        return b.toString().trim();
    }
    private static void drive(StringBuilder b,DriveLog.Trip s,List<DriveLog.Trip> trips){
        java.util.ArrayList<DriveLog.Trip> w=new java.util.ArrayList<DriveLog.Trip>();boolean newest=true;
        if(trips!=null)for(DriveLog.Trip x:trips){if(x.start>s.start)newest=false;else if(x.start<s.start&&w.size()<BEFORE)w.add(x);}
        head(b,newest?"[이번 주행]":"[고른 주행]");   // an older one picked in the list
        if(!w.isEmpty()){b.setLength(b.length()-1);line(b,"  "+f("괄호는 이전 %s회 범위",String.valueOf(w.size())));}
        line(b,f("거리 %s km",d(s.km,1))+" · "+f("%s분",String.valueOf(Math.round(s.ms/60000.0)))+(ok(s.avgKmh())?" · "+f("평균 %s km/h",n(s.avgKmh())):""));
        String[] lab={"부스트 최고 %s bar","엔진 회전수 최고 %s rpm","냉각수 최고 %s °C","엔진오일 최고 %s °C","연비 %s km/L","승차감 %s %%"};
        for(int i=0;i<lab.length;i++){double x=of(s,i);if(!ok(x))continue;
            int dig=i==0?2:i==4?1:0;double lo=Double.NaN,hi=Double.NaN;
            for(DriveLog.Trip o:w){double y=of(o,i);if(!ok(y))continue;lo=ok(lo)?Math.min(lo,y):y;hi=ok(hi)?Math.max(hi,y):y;}
            line(b,f(lab[i],d(x,dig))+(ok(lo)?" ("+range(lo,hi,dig)+")":"")+(i==5?", "+t("높을수록 부드러운 앱 점수"):""));}
        line(b,f("급가속 %s회",String.valueOf(s.launches))+" · "+f("급제동 %s회",String.valueOf(s.brakes)));
    }
    private static double of(DriveLog.Trip x,int i){
        switch(i){case 0:return x.maxBoost;case 1:return x.maxRpm;case 2:return x.maxCool;case 3:return x.maxOil;case 4:return x.kmPerL();default:return x.smooth<0?Double.NaN:x.smooth;}
    }
    private static void state(StringBuilder b,LastCar lc,long wall){
        double[] v=lc.v;StringBuilder s=new StringBuilder();
        if(ok(v[LastCar.FUEL]))line(s,f("연료 %s %%",n(v[LastCar.FUEL])));
        if(ok(v[LastCar.FL])||ok(v[LastCar.FR])||ok(v[LastCar.RL])||ok(v[LastCar.RR]))
            line(s,String.format(Locale.US,t("타이어 앞 %s·%s / 뒤 %s·%s psi"),n(v[LastCar.FL]),n(v[LastCar.FR]),n(v[LastCar.RL]),n(v[LastCar.RR])));
        if(ok(v[LastCar.LIFE_ODD])&&ok(v[LastCar.LIFE_EVEN]))line(s,String.format(Locale.US,t("DCT 클러치 잔량 홀수단 %s %% · 짝수단 %s %%"),d(v[LastCar.LIFE_ODD],1),d(v[LastCar.LIFE_EVEN],1)));
        double left=lc.maintLeft();
        if(ok(left)&&!lc.maint.isEmpty())line(s,t("정비")+": "+mask(t(lc.maint))+" "+f(left<0?"%s km 지남":"%s km 남음",n(Math.abs(left))));
        if(s.length()==0)return;
        long days=Math.max(0,wall-lc.at)/86400000L;
        head(b,"[차 상태]");b.setLength(b.length()-1);line(b,"  "+(days<1?t("마지막으로 받은 값, 하루 안"):f("마지막으로 받은 값, %s일 전",String.valueOf(days))));b.append(s);
    }
    private static boolean ok(double x){return !Double.isNaN(x)&&!Double.isInfinite(x);}
    private static String d(double x,int dig){return ok(x)?String.format(Locale.US,"%,."+dig+"f",x):"—";}
    private static String n(double x){return d(x,0);}
    private static String range(double lo,double hi,int dig){String a=d(lo,dig),z=d(hi,dig);return a.equals(z)?a:a+"~"+z;}
    private static String t(String s){return UiText.t(s);}
    private static String f(String fmt,String x){return String.format(Locale.US,t(fmt),x);}
    private static void line(StringBuilder b,String s){b.append(s).append('\n');}
    private static void head(StringBuilder b,String s){b.append('\n');line(b,t(s));}
}
