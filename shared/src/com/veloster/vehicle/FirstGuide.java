package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import com.veloster.i18n.UiText;

/** 처음 쓰는 법 (owner 12-25, 안 "나. 한 화면에 세 칸"; the idea from upstream 63c3accb's SetupGuide, the steps our own): one page with
 *  three cards — 화면 고르기, 플로팅 창, 폰 앱 · 업데이트 — once on a new install, again from 설정 → 언어 · 단위. Here: when it comes
 *  (state, at) and its drawing on 800 x 480; FirstGuideWin is the window. Nothing of it exists while it is not up. */
public final class FirstGuide {
    /** In pit_vehicle_ui: WAIT until the user closes it, then DONE. */
    public static final String KEY="first_guide",WAIT="wait",DONE="done";
    /** The state at a start. ranBefore: this app has run here (a screen order is saved from the first start on), or settings were put back. */
    public static String state(String saved,boolean ranBefore){return saved==null?(ranBefore?DONE:WAIT):WAIT.equals(saved)?WAIT:DONE;}
    public static final int HOLD=0,PASS=1,GUIDE=2,NEWS=3;
    /** An opening of the dashboard, one window at most. known: the car has said its speed or P; asked: the 저장해 둔 설정 question is
     *  answered (it comes first). HOLD: look again; PASS: opened on the move, the next opening; GUIDE; NEWS: 업데이트 내역, if there is any. */
    public static int at(boolean wait,boolean asked,boolean known,boolean moving){
        return !known?HOLD:moving?PASS:!wait?NEWS:asked?GUIDE:HOLD;}

    // ---- the page ----
    public static final int SCREENS=0,FLOAT=1,PHONE=2,CLOSE=3;
    /** Button i: {left, top, right, bottom}. */
    public static float[] button(int i){if(i==CLOSE)return new float[]{636,416,776,468};float l=CARD_L+i*CARD_STEP;return new float[]{l+12,344,l+CARD_W-12,392};}
    static final float CARD_L=24,CARD_W=244,CARD_STEP=254,CARD_T=60,CARD_B=404,PIC_W=220,PIC_H=132,PIC_T=80;
    private static final String[] TITLES={"화면 고르기","플로팅 창","폰 앱 · 업데이트"},
        LINES={"옆으로 밀어 다음 화면","점 아홉 개 = 전체 목록","내비 · 카플레이 위에 차 값","짧게 눌러 계기판으로","안드로이드 폰 전용","업데이트: 폰 앱이나 USB"},
        BUTTONS={"화면 목록","플로팅 켜기","폰 연결"},DONES={"화면 목록","켜짐","연결됨"};
    /** The AD on this release takes updates from the installer only (UsbBundle.checkDevice). */
    static String line(int i){return i==5&&CarModel.current()==CarModel.AD?"업데이트: 설치기만":LINES[i];}
    /** Done: the list was opened, the window is on, a phone is linked. */
    public final boolean[] done=new boolean[3];
    public String label(int i){return UiText.t(i==CLOSE?(done[0]||done[1]||done[2]?"완료":"건너뛰기"):done[i]?DONES[i]:BUTTONS[i]);}

    /** The install page's phone app part (docs/install #phone), as QR rows (33 x 33, bit 32 = left): the page has the pairing steps. */
    public static final String URL_KO="https://sung9155.github.io/i30-pd-dashboard/install/#phone",URL_EN="https://sung9155.github.io/i30-pd-dashboard/install/index.en.html#phone";
    static final int QR_N=33;
    private static final long[] QR_KO={0x1fcf32b7fL,0x104220f41L,0x17497835dL,0x1740a445dL,0x17409125dL,0x105ac6941L,0x1fd55557fL,0x50f900L,0x12daa2ca0L,0xd85094e3L,0x16717cf7L,0x6bd62b9bL,0x475399cbL,0x61eba857L,0x1b4e943d6L,0x724ebf72L,0x19534c952L,0xc83d8f2aL,0x13fe04d87L,0x19bc889e0L,0xdff2980L,0x1bea1dc3L,0x185adb5f5L,0x8a6b2e2aL,0x17f5dbdf0L,0x1ad3f1bL,0x1fce4115eL,0x10575d910L,0x174f2bdf8L,0x175e58250L,0x174e14b9dL,0x10488cd00L,0x1fdff0992L},
        QR_EN={0x1fc89e27fL,0x105bf8841L,0x174e31e5dL,0x175aa835dL,0x17459ff5dL,0x1054e4041L,0x1fd55557fL,0x112e00L,0x1f7dc93aaL,0xeb88fee7L,0xf5b2988aL,0x112e24984L,0xfebd8318L,0x122553263L,0x1ff57ddc2L,0x41133e64L,0x7d5ea792L,0x1f2593f6bL,0x4c6098aL,0x99076bf4L,0x1941e8592L,0x13a297a6bL,0x15ed64c5aL,0x16b21088cL,0x10cb8a1f9L,0x161f315L,0x1fdcb1f5aL,0x104266f1fL,0x1757c95faL,0x17565f9bcL,0x175131cceL,0x105d148bcL,0x1fd3cc712L};

    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);private final RectF box=new RectF();private final Path path=new Path();
    private Bitmap list,map;
    /** The two pictures as the app looks now (theme, language, the user's own list; made-up car values), made when the page opens or the look changes. */
    public void pictures(int[] order,int fav,long hidden,int screen,Telemetry m,VehicleProfile prof,long now){
        PitRenderer r=new PitRenderer();r.setOrder(order,0);r.setFav(fav);r.setPicker(true,false,hidden);
        if(screen>ClusterPicker.F1){r.setSymmetric(true);r.setPage(ClusterPicker.page(screen));}
        Bitmap full=Bitmap.createBitmap(800,480,Bitmap.Config.RGB_565);r.draw(new Canvas(full),800,480,screen==ClusterPicker.F1,m,now,0,false,null);r.trim();
        list=small(full);
        Canvas c=new Canvas(full);street(c);
        int shape=FloatPanel.CARD,w=FloatPanel.width(shape,4,1),h=FloatPanel.height(shape,4,1);   // the card with four readings: what 플로팅 starts as
        float k=Math.min(660f/w,400f/h);Bitmap win=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        FloatPanel.draw(new Canvas(win),shape,4,1,calm(),prof,now);
        box.set((800-w*k)/2,(480-h*k)/2,(800+w*k)/2,(480+h*k)/2);c.drawBitmap(win,null,box,p);win.recycle();
        map=small(full);full.recycle();
    }
    /** FloatPanel.example with an ordinary day's tyres and clutches: its middle-of-the-scale ones draw as a warning. */
    private static Telemetry.Sample[] calm(){Telemetry.Sample[] q=FloatPanel.example().clone();
        for(int i=0;i<4;i++){q[Telemetry.TPMS_FL+i]=new Telemetry.Sample(35,true,false,true,false,0);q[Telemetry.TIRE_TEMP_FL+i]=new Telemetry.Sample(28,true,false,true,false,0);}
        q[Telemetry.CLUTCH_ODD]=q[Telemetry.CLUTCH_EVEN]=new Telemetry.Sample(82,true,false,true,false,0);return q;}
    /** 800 x 480 to the card's picture in two steps: a bilinear one alone skips rows. */
    private static Bitmap small(Bitmap b){Bitmap half=Bitmap.createScaledBitmap(b,400,240,true),out=Bitmap.createScaledBitmap(half,(int)PIC_W,(int)PIC_H,true);half.recycle();return out;}
    /** A made-up map: streets and a route, no place. */
    private void street(Canvas c){
        c.drawColor(Look.night?0xff1b2229:0xff27313a);p.setStyle(Paint.Style.STROKE);p.setColor(Look.night?0xff2a343c:0xff3a4650);p.setStrokeWidth(24);
        c.drawLine(0,70,800,30,p);c.drawLine(0,450,800,410,p);c.drawLine(40,0,80,480,p);c.drawLine(740,0,770,480,p);
        p.setColor(Look.night?0xff3a7ac8:0xff4d9bff);p.setStrokeWidth(26);c.drawLine(300,0,345,480,p);p.setStyle(Paint.Style.FILL);
    }

    public void draw(Canvas c){
        c.drawColor(Look.BG);
        text(c,UiText.t("처음 쓰는 법"),24,34,18,Look.TEXT,true,0,400);
        for(int i=0;i<3;i++){float l=CARD_L+i*CARD_STEP,r=l+CARD_W;
            round(c,l,CARD_T,r,CARD_B,Look.R_CARD,Look.S1);
            if(i==PHONE)qr(c,l+(CARD_W-(QR_N+4)*4)/2,72,4);else picture(c,i==SCREENS?list:map,l+12);
            if(i==SCREENS){float k=PIC_W/800;ring(c,l+12+HeaderTabs.LIST_L*k-2,PIC_T+HeaderTabs.TOP*k-2,l+12+(HeaderTabs.LIST_L+HeaderTabs.GEAR_W)*k+3,PIC_T+(HeaderTabs.TOP+HeaderTabs.H)*k+3,6,3,Look.accent());}
            text(c,UiText.t(TITLES[i]),l+16,254,20,Look.TEXT,true,0,CARD_W-32);
            for(int n=0;n<2;n++)text(c,UiText.t(line(i*2+n)),l+16,283+n*24,15,Look.TEXT2,false,0,CARD_W-28);
            float[] b=button(i);round(c,b[0],b[1],b[2],b[3],Look.R_BTN,done[i]?Look.accentBg():Look.accent());
            if(!done[i]){text(c,label(i),(b[0]+b[2])/2,374.5f,18,Look.onAccent(),true,1,PIC_W-16);continue;}
            p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(18);float w=Math.min(PIC_W-46,p.measureText(label(i))),x=(b[0]+b[2]-w-26)/2;
            path.reset();path.moveTo(x+1,368);path.lineTo(x+6,374);path.lineTo(x+16,362);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setColor(Look.accent());c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
            text(c,label(i),x+26,374.5f,18,Look.accent(),true,0,PIC_W-46);}
        text(c,UiText.t("다시 보기: 설정 → 언어 · 단위"),24,447,15,Look.TEXT2,false,0,590);
        boolean all=done[0]&&done[1]&&done[2];float[] b=button(CLOSE);
        round(c,b[0],b[1],b[2],b[3],Look.R_BTN,all?Look.accent():Look.S2);text(c,label(CLOSE),(b[0]+b[2])/2,448.5f,18,all?Look.onAccent():Look.TEXT,all,1,b[2]-b[0]-16);
    }
    /** A picture with round corners: the card's own colour drawn as a ring round it (4.2 clips a path without smoothing). */
    private void picture(Canvas c,Bitmap b,float l){
        if(b==null)return;p.setColor(0xff000000);c.drawBitmap(b,l,PIC_T,p);ring(c,l-4,PIC_T-4,l+PIC_W+4,PIC_T+PIC_H+4,14,8,Look.S1);}
    private void qr(Canvas c,float l,float t,int u){
        long[] q="ko".equals(UiText.language())?QR_KO:QR_EN;float s=(QR_N+4)*u;round(c,l,t,l+s,t+s,8,Look.night?0xffc8c8c8:0xffffffff);p.setColor(0xff000000);
        for(int y=0;y<QR_N;y++)for(int x=0;x<QR_N;x++)if((q[y]>>(QR_N-1-x)&1)!=0)c.drawRect(l+(x+2)*u,t+(y+2)*u,l+(x+3)*u,t+(y+3)*u,p);}
    private void round(Canvas c,float l,float t,float r,float b,float rad,int color){box.set(l,t,r,b);p.setColor(color);c.drawRoundRect(box,rad,rad,p);}
    private void ring(Canvas c,float l,float t,float r,float b,float rad,float w,int color){box.set(l,t,r,b);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(color);c.drawRoundRect(box,rad,rad,p);p.setStyle(Paint.Style.FILL);}
    /** Texts drawn smaller than asked, to fit (the test: none, in either language). */
    static int shrunk;
    /** One line; al 0 from x, 1 around it; smaller when it is wider than max. */
    private void text(Canvas c,String s,float x,float y,float size,int color,boolean bold,int al,float max){
        p.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);p.setTextSize(size);float w=p.measureText(s);
        if(w>max){shrunk++;p.setTextSize(size*max/w);w=max;}
        p.setColor(color);c.drawText(s,al==1?x-w/2:x,y,p);}
}
