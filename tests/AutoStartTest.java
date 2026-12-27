package com.i30pd.seconddisplay;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/** 차 켜지면 자동 실행: when the car's link opens the display (AutoStart), once a drive, the drive by 10 min gaps. */
public final class AutoStartTest {
    static final long m=60000L;
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static AutoStart.State none(){return new AutoStart.State(0,0,0,false);}
    static String src(String n)throws Exception{return new String(Files.readAllBytes(Paths.get(System.getProperty("vn.root","."),"apps/seconddisplay/src/com/i30pd/seconddisplay/"+n)),StandardCharsets.UTF_8);}
    public static void main(String[] a)throws Exception{
        // alive behind (shown=false whether the activity is there or not): each drive opens it once
        AutoStart.State s=none();
        check(AutoStart.car(s,100*m,true,false),"first link: open");
        check(!AutoStart.car(s,100*m+5000,false,true)&&!AutoStart.car(s,100*m+9000,true,true),"on show: left alone");
        check(!AutoStart.car(s,105*m,false,false)&&!AutoStart.car(s,105*m+9000,true,false),"left by the home key, the link lost and back: no");
        check(!AutoStart.car(s,170*m,false,false),"an hour linked, then the link goes: no");
        check(!AutoStart.car(s,170*m+8000,true,false),"and comes back: the same drive, no");
        AutoStart.car(s,180*m,false,false);
        check(AutoStart.car(s,900*m,true,false),"the next drive, still alive behind: open");
        check(!AutoStart.car(s,900*m+30000,true,false),"the car's next try: no");
        // on show at the drive's first link: that was its turn
        AutoStart.State f=none();
        check(!AutoStart.car(f,100*m,true,true),"already on show: no");
        check(!AutoStart.car(f,101*m,true,false),"then left by the home key: no");
        AutoStart.car(f,130*m,false,false);
        check(!AutoStart.car(f,139*m,true,false),"9 min without the car: this drive");
        AutoStart.car(f,140*m,false,false);check(AutoStart.car(f,151*m,true,false),"11 min without the car: the next drive");
        // closed by the user
        AutoStart.State h=new AutoStart.State(150*m,150*m,150*m,false);AutoStart.closed(h,24*60*m,false);   // closed at home the next day, no car
        check(AutoStart.car(h,24*60*m+5*m,true,false),"closed at home, the car 5 min later: open");
        AutoStart.State c=new AutoStart.State(200*m,200*m,200*m,true);   // connected for an hour (no link events), then closed
        AutoStart.closed(c,260*m,true);
        check(!AutoStart.car(c,260*m+5000,true,false),"closed after an hour connected: the car's retry does not reopen it");
        AutoStart.State r=new AutoStart.State(600*m,600*m,0,false);AutoStart.closed(r,605*m,false);   // the car tried 5 min ago (BTCM dropped it), closed
        check(!AutoStart.car(r,606*m,true,false),"closed 5 min after the car's last try: this drive");
        AutoStart.State b=new AutoStart.State(500*m,500*m,500*m,true);
        check(AutoStart.car(b,100*m,true,false),"the clock went back: a new drive");
        // the charger (Android 7 and older)
        AutoStart.State p=none();
        check(AutoStart.power(p,100*m,false)&&!AutoStart.power(p,100*m,true),"the charger, no car: as before; on show: no");
        AutoStart.car(p,101*m,true,false);
        check(!AutoStart.power(p,161*m,false),"the plug out and in an hour into the drive: no");
        AutoStart.car(p,170*m,false,false);
        check(!AutoStart.power(p,175*m,false)&&AutoStart.power(p,181*m,false),"after the drive: as before");
        // 설정 off: the receiver leaves before it reads, moves or saves anything
        String sr=src("StartReceiver.java"),ma=src("MainActivity.java");
        int off=sr.indexOf("if(a==null||!p.getBoolean(\"autostart\",false))return;"),st=sr.indexOf("state(p)");
        check(off>0&&st>off&&sr.indexOf("save(p,s)")>off&&sr.indexOf("start(c)")>off&&sr.indexOf("note(c)")>off,"off: nothing before the setting is asked");
        // on show = started, not merely created; a finished start (the report) never is
        check(sr.contains("shown=MainActivity.shown()")&&ma.contains("onStart(){super.onStart();visible=true;}")&&ma.contains("onStop(){visible=false;super.onStop();}"),"on show: onStart .. onStop");
        System.out.println("PASS AutoStartTest");
    }
}
