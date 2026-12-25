package com.veloster.vehicle;

import android.graphics.Canvas;
import java.util.Calendar;

/**
 * 엔진 (owner 2026-12-24, the larger one of two drafts): an airliner's engine display (EICAS). N1 (rpm in % of the redline) is the one
 * large dial with the rpm large under it; coolant and engine load are two small ones; fuel flow, boost, spark (diesel: the DPF), oil
 * temperature and torque five cells along the bottom, each with its normal range under its bar; a message stack (red warning, amber
 * caution, green advisory, white status), then the gear in a green box and the speed in a white one.
 * Black, white and three colours that mean something; the names wear the accent on show (owner 12-24).
 */
final class EngineCluster extends PlateKit {
    { byH=true; }
    private static final int WH=0xfff2f2f2,AM=0xffffb000,RD=0xffff3030,GR=0xff3ddc56,BLACK=0xff000000;
    /** This frame's names, lit bar and a sector's fill; the kit's fg is the white, mut the scales' and units' grey. The three colours as a scale
     *  or a normal state wears them (밤: dimmer); a value or a message that warns has them full. */
    private int cap,bar,sector,am,rd,gr;
    @Override protected void ink(){super.ink();
        cap=dusk(mix(acc,0xff9fabb1,.8f),.3f,BLACK);am=dusk(AM,.25f);rd=dusk(RD,.25f);gr=dusk(GR,.25f);
        bg=col(BLACK);fg=dusk(WH,.25f);mut=dusk(0xff93aab5,.3f);trk=dusk(0xff1b2126,.3f);line=dusk(0xff2a3238,.3f);sector=dusk(0xff33383d,.3f);bar=dusk(0xffc3c9cd,.25f);
    }
    private boolean diesel(){return prof.fuel==VehicleProfile.Fuel.DIESEL;}
    private int lamp(int level){return level==2?RD:level==1?AM:fg;}

    // ---- dials: 210 degrees from 9 o'clock, the arc itself in its range's colour, the figures outside it ----
    /** N1, TEMP, LOAD: from, to, caution, warning, step between figures, ticks a step. */
    private static final float[][] DIAL={{0,110,92,100,10,2},{40,130,100,110,30,3},{0,110,95,105,50,5}};
    private static final String[] DN={"N1 %","TEMP °C","LOAD %"};
    private float at(int i){if(i==0){float q=v(0);return prof.unknown(prof.redline)?Float.NaN:q/prof.redline*100;}return v(i==1?2:Telemetry.ENGINE_LOAD);}
    private static float part(int i,float v){return clamp((v-DIAL[i][0])/(DIAL[i][1]-DIAL[i][0]),0,1);}
    private int ink(int i,float v){return Float.isNaN(v)?mut:lamp(v>=DIAL[i][3]?2:v>=DIAL[i][2]?1:0);}
    private static float deg(float f){return 180+210*f;}
    private void dialStill(Canvas c,int i,float x,float y,float rad,float w,float size,boolean under){
        float[] d=DIAL[i];float a=part(i,d[2]),r=part(i,d[3]);
        arc(c,x,y,rad,180,210*a,w,fg);arc(c,x,y,rad,deg(a),210*(r-a),w,am);arc(c,x,y,rad,deg(r),210*(1-r),w,rd);
        for(int k=0;;k++){float v=d[0]+k*d[4]/d[5];if(v>d[1]+.01f)break;boolean big=k%(int)d[5]==0;int q=v>=d[3]?rd:v>=d[2]?am:0;ray(c,x,y,rad-(big?w+8:w+4),rad,deg(part(i,v)),big?2.5f:1.5f,q!=0?q:fg);
            if(!big)continue;String n=fmt("%.0f",v);if(k==0&&under)text(c,n,x-rad-w*.5f,y+w+size*.72f,size,mut,LEFT,scale());   // under its tick: beside it the next dial's last figure would touch
            else at(c,n,x,y,rad+w*.5f+3+size*.78f,deg(part(i,v)),size,q!=0?q:mut);}
    }
    /** The sector filled as a ring (its inside is the number's place) and a needle over the ring alone; in: the hole's share of the radius. */
    private void dialLive(Canvas c,int i,float x,float y,float rad,float w,float in){float v=at(i);if(Float.isNaN(v))return;int k=ink(i,v);
        DialArt.sweep(c,x,y,rad*(in+1)*.5f-w*.5f,180,210*part(i,v),rad*(1-in)-w,k==fg?sector:mix(k,BLACK,.34f));ray(c,x,y,rad*in-3,rad+w*.5f+1,deg(part(i,v)),4,k);}
    private void number(Canvas c,int i,float x,float y,float size){float v=at(i);mono(c,fmt(i==0?"%.1f":"%.0f",v),x,y,size,ink(i,v),MID);}
    /** 냉간 한계 on N1. */
    private void cold(Canvas c,float x,float y,float r0,float r1,float w){float f=ColdRpm.at(prof.redline*1.1f);if(!Float.isNaN(f))ray(c,x,y,r0,r1,deg(f),w,ColdRpm.AMBER);}

    // ---- the five cells: name, number, unit, how far, ink, and the ends of the normal and the caution range (0..1) ----
    private final String[] n=new String[5],t=new String[5],u=new String[5];private final float[] f=new float[5];private final int[] k=new int[5];
    private void rows(){
        float ff=v(Telemetry.FUEL_RATE),map=v(Telemetry.BOOST),spark=v(Telemetry.SPARK),oil=v(Telemetry.OIL_ECU),nm=v(Telemetry.TORQUE),top=boostTop();
        set(0,"FF",fmt("%.1f",ff),"L/h",ff/40,fg);
        set(1,"MAP",fmt("%+.2f",map),"bar",BoostCluster.scale(Glide.bar(Telemetry.BOOST,map),top),map>top*.9f?AM:fg);
        if(diesel()){int q=Tiles.dpfLead(v(Telemetry.DPF_SOOT),v(Telemetry.DPF_TRIGGER),v(Telemetry.DPF_DP));float x=v(q);set(2,"DPF",Tiles.text(q,x),Telemetry.UNITS[q],Tiles.fraction(q,x),v(Telemetry.DPF_REGEN)>0?AM:fg);}   // no ignition timing: soot g, else trigger %, else delta pressure
        else set(2,"SPK",fmt("%+.1f",spark),"°",(spark+15)/55,fg);
        set(3,"OIL",fmt("%.0f",oil),"°C",(oil-40)/100,lamp(Tiles.level(Telemetry.OIL_ECU,oil)));
        set(4,"TRQ",fmt(Telemetry.torqueFormat(),nm),Telemetry.UNITS[Telemetry.TORQUE],nm/Telemetry.displayValue(Telemetry.TORQUE,400),fg);
    }
    private void set(int i,String name,String value,String unit,float part,int ink){n[i]=name;t[i]=Float.isNaN(part)?"—":value;u[i]=unit;f[i]=part;k[i]=Float.isNaN(part)?mut:ink;}
    @Override protected int own(){rows();int q=Float.floatToIntBits(boostTop());for(int i=0;i<5;i++)q=(q*31+n[i].hashCode())*31+u[i].hashCode();return q;}
    /** A bar's track and, under it, its ranges (MAP: from 0 to 90 % of the scale; OIL: warm from 80 °C, then Tiles.level's 120 and 130). */
    private void barStill(Canvas c,int i,float l,float t,float rr,float b){
        rect(c,l,t,rr,b,trk);if(i!=1&&i!=3)return;
        float top=boostTop(),w=rr-l,g=port?6:3,y=b+g,e=y+g,a=l+w*(i==1?BoostCluster.scale(0,top):.4f),m=l+w*(i==1?BoostCluster.scale(top*.9f,top):.8f),r=i==1?rr:l+w*.9f;
        rect(c,a,y,m,e,gr);rect(c,m+1,y,r,e,am);if(r<rr)rect(c,r+1,y,rr,e,rd);}
    private void barLive(Canvas c,int i,float l,float t,float rr,float b){if(Float.isNaN(f[i]))return;float x=l+(rr-l)*clamp(f[i],0,1),q=port?4:2;int ink=k[i];rect(c,l,t,x,b,ink==fg?bar:ink);rect(c,Math.max(l,x-q),t-2*q,Math.min(rr,x+q),b+q,ink);}

    // ---- the stack: warnings and cautions first, a colour bar before each; advisories; status ----
    private final String[] said=new String[16];private final int[] tone=new int[16];private int lines,hot;
    private void say(boolean on,String s,int color){if(on&&lines<16){said[lines]=s;tone[lines++]=color;}}
    private void messages(){lines=0;float rpm=v(0),cool=v(2),boost=v(Telemetry.BOOST),fuel=v(Telemetry.FUEL_RATE),odd=v(Telemetry.CLUTCH_ODD),even=v(Telemetry.CLUTCH_EVEN),mode=v(Telemetry.DRIVE_MODE);
        int oil=Tiles.level(Telemetry.OIL_ECU,v(Telemetry.OIL_ECU)),cl=Math.max(Telemetry.clutchLevel(odd),Telemetry.clutchLevel(even));
        String dct=join(0,join(1,"CLUTCH ",fmt("%.0f",odd)),join(2,"/",join(3,fmt("%.0f",even),"°C")));   // 7DCT, once the TCU answers
        say(rpm>prof.redline,"RPM LIMIT",RD);say(cool>=110,"ENG TEMP",RD);say(oil==2,"OIL TEMP",RD);say(cl==2,dct,RD);
        say(v(Telemetry.MIL)>0,"CHECK ENGINE",AM);say(cl==1,dct,AM);say(oil==1,"OIL TEMP",AM);say(v(Telemetry.DOOR_DRIVER)>0||v(Telemetry.DOOR_PASSENGER)>0,"DOOR OPEN",AM);
        say(v(Telemetry.PARK_BRAKE)>0,"PARK BRAKE",AM);say(v(10)>35,"HARD BRAKING",AM);say(v(Telemetry.DPF_REGEN)>0,"DPF REGEN",AM);
        for(int i=Telemetry.TPMS_FL;i<=Telemetry.TPMS_RR;i++)if(v(i)<30){say(true,"TIRE PRESS",AM);break;}
        hot=lines;
        say(boost>.4f,"TURBO BOOST",gr);say(fuel==0&&v(7)>0,"FUEL CUT",gr);
        say(cl==0&&!(Float.isNaN(odd)&&Float.isNaN(even)),dct,fg);say(true,join(4,"MODE ",Float.isNaN(mode)?"—":Telemetry.driveModeLabel((int)mode)),fg);say(true,join(5,"ODO ",fmt("%.0f",v(Telemetry.ODOMETER))),fg);
    }
    private void stack(Canvas c,float l,float t,float rr,float size,float step,int max,int cols){float w=(rr-l-12*(cols-1))/cols;
        for(int i=0;i<Math.min(max*cols,lines);i++){float y=t+step*(i%max+.5f),x=l+(w+12)*(i/max);int q=tone[i];boolean lit=i<hot;
            if(lit)rect(c,x,y-step*.44f,x+w,y+step*.44f,mix(q,BLACK,q==RD?.42f:.30f));rect(c,x,y-step*.44f,x+size*.3f,y+step*.44f,lit||q==gr?q:line);
            mono(c,said[i],x+size*.82f,y+size*.36f,size,lit?0xffffffff:q,LEFT);}}
    private String time="";private long timeAt=-1;
    private String clock(){Calendar q=wallClock();if(q.getTimeInMillis()!=timeAt){timeAt=q.getTimeInMillis();time=Fmt.f("%02d:%02d:%02d",q.get(Calendar.HOUR_OF_DAY),q.get(Calendar.MINUTE),q.get(Calendar.SECOND));}return time;}
    private String intake(){return join(6,fmt("%.0f",v(Telemetry.INTAKE)),"°C");}
    private int intakeInk(){return lamp(Tiles.level(Telemetry.INTAKE,v(Telemetry.INTAKE)));}
    private String volts(){return join(7,fmt("%.1f",v(Telemetry.BAT_VOLTAGE)),"V");}
    private String range(){return join(8,fmt("%.0f",v(Telemetry.RANGE))," km");}

    // ---- the car's screen ----
    /** N1's middle and radius (PageCeremony's light too). */
    static float n1x(){return port?330:180;}
    static float n1r(){return port?Math.min(low()?186:262,(H-(low()?856:972))/2.13f):140;}   // a short one: room for two or three lines of the stack
    static float n1y(){return port?n1r()+58:226;}
    @Override protected void ground(Canvas c){rows();
        rect(c,0,port?0:52,800,port?H:480,bg);if(port){portGround(c);return;}
        dialStill(c,0,180,226,140,8,17,false);dialStill(c,1,448,130,54,5,14,false);dialStill(c,2,448,284,54,5,14,false);
        mono(c,DN[0],180,200,17,cap,MID);mono(c,DN[1],448,194,15,cap,MID);mono(c,DN[2],448,348,15,cap,MID);mono(c,"RPM",304,372,16,mut,LEFT);
        rect(c,12,388,540,389,line);rect(c,552,60,553,472,line);
        for(int i=0;i<5;i++){float x=14+i*106.5f;mono(c,n[i],x,411,15,cap,LEFT);mono(c,u[i],x+n[i].length()*9+6,411,13,mut,LEFT);barStill(c,i,x,451,x+96,461);}
        mono(c,"GEAR",599,306,15,cap,MID);mono(c,"SPD km/h",716,306,15,cap,MID);edge(c,566,314,632,372,2,gr);edge(c,644,314,788,372,2,fg);
        mono(c,"IAT",566,402,15,cap,LEFT);mono(c,"BATT",676,402,15,cap,LEFT);mono(c,"RANGE",566,436,15,cap,LEFT);mono(c,"TIME",566,466,15,cap,LEFT);
    }
    @Override protected void live(Canvas c){rows();messages();if(port){portLive(c);return;}
        dialLive(c,0,180,226,140,8,.66f);cold(c,180,226,118,146,5);number(c,0,180,234,30);
        val(c,fmt("%.0f",RpmText.step(v(0))),296,372,100,ink(0,at(0)),RIGHT);
        dialLive(c,1,448,130,54,5,.5f);dialLive(c,2,448,284,54,5,.5f);number(c,1,448,170,30);number(c,2,448,324,30);
        for(int i=0;i<5;i++){float x=14+i*106.5f;mono(c,t[i],x,440,27,k[i],LEFT);barLive(c,i,x,451,x+96,461);}
        if(overlay)stack(c,562,64,788,lines>3?13:17,26,3,lines>3?2:1);else stack(c,562,64,788,17,26,8,1);   // a phone's arrangement (Shapes) has room for three lines: two columns, the warnings first
        String g=gear();mono(c,g,599,357,g.length()>1?34:40,gr,MID);mono(c,fmt("%.0f",v(7)),774,357,40,fg,RIGHT);
        mono(c,intake(),604,402,16,intakeInk(),LEFT);mono(c,volts(),788,402,16,fg,RIGHT);mono(c,range(),788,436,20,fg,RIGHT);mono(c,clock(),788,466,20,gr,RIGHT);
    }

    // ---- 폰 세로 (800 x H): N1 on top, the two small dials with the gear and the speed beside them, the cells as rows, the stack ----
    private static boolean low(){return H<1450;}
    private static float rpmY(){return n1y()+n1r()*1.13f;}
    private static float dialsY(){return rpmY()+(low()?122:150);}
    private static float rowsY(){return dialsY()+118;}
    private static float step(){return low()?64:72;}
    private static float rowsEnd(){return rowsY()+step()*5+10;}
    private void portGround(Canvas c){
        dialStill(c,0,330,n1y(),n1r(),15,28,false);mono(c,DN[0],330,n1y()-(low()?34:44),28,cap,MID);mono(c,"RPM",rpmX()+18,rpmY(),30,mut,LEFT);
        float y=dialsY();for(int i=1;i<3;i++){float x=136+232*(i-1);dialStill(c,i,x,y,84,8,22,true);mono(c,DN[i],x,y+100,26,cap,MID);}
        mono(c,"GEAR",564,y-60,26,cap,MID);mono(c,"SPD",702,y-60,26,cap,MID);edge(c,512,y-44,616,y+62,4,gr);edge(c,628,y-44,776,y+62,4,fg);
        rect(c,24,rowsY(),776,rowsY()+2,line);rect(c,24,rowsEnd(),776,rowsEnd()+2,line);
        for(int i=0;i<5;i++){float r=rowY(i);mono(c,n[i],28,r+12,34,cap,LEFT);mono(c,u[i],300,r+12,24,mut,LEFT);barStill(c,i,378,r-14,772,r+10);}
        mono(c,"IAT",28,H-70,26,cap,LEFT);mono(c,"BATT",28,H-24,26,cap,LEFT);mono(c,"RANGE",400,H-70,26,cap,LEFT);mono(c,"TIME",400,H-24,26,cap,LEFT);
    }
    /** The rpm's right end: left of the scale's last figure. */
    private static float rpmX(){return 287+.866f*(n1r()+32);}
    private static float rowY(int i){return rowsY()+4+step()*(i+.5f);}
    private void portLive(Canvas c){float x=330,y=n1y(),rad=n1r();
        dialLive(c,0,x,y,rad,15,.66f);cold(c,x,y,rad*.84f,rad+11,8);number(c,0,x,y+(low()?14:18),low()?46:58);
        val(c,fmt("%.0f",RpmText.step(v(0))),rpmX(),rpmY(),rad*.80f,ink(0,at(0)),RIGHT);
        y=dialsY();for(int i=1;i<3;i++){x=136+232*(i-1);dialLive(c,i,x,y,84,8,.52f);number(c,i,x,y+64,48);}
        float b=Math.min(low()?58:80,rad*.32f);String g=gear();mono(c,g,564,y+9+b*.35f,g.length()>1?b*.8f:b,gr,MID);mono(c,fmt("%.0f",v(7)),764,y+9+b*.31f,b*.88f,fg,RIGHT);
        for(int i=0;i<5;i++){float r=rowY(i);mono(c,t[i],284,r+15,44,k[i],RIGHT);barLive(c,i,378,r-14,772,r+10);}
        float e=rowsEnd();int max=Math.max(1,(int)((H-131-e)/48));stack(c,28,e+18,772,low()?28:32,48,max,lines>max?2:1);
        mono(c,intake(),350,H-70,32,intakeInk(),RIGHT);mono(c,volts(),350,H-24,32,fg,RIGHT);mono(c,range(),772,H-70,32,fg,RIGHT);mono(c,clock(),772,H-24,32,gr,RIGHT);
        shiftEdge(c);
    }
}
