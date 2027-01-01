package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import com.i30pd.seconddisplay.DriveLog;
import com.i30pd.seconddisplay.LastCar;
import java.util.List;
import java.util.Locale;

/** 세컨드 디스플레이 리포트 page: 차 상태 (the last values, greyed when old), the chosen drive's report (its numbers and a small
 *  speed / rpm graph) and the drives by date under this week's and month's totals, a list that scrolls. The dashboard's look
 *  (PhonePage's palette, cells, bold numbers), any phone shape edge to edge, in units where the short side is 480. Draws
 *  what it is given only; the app owns the drives (DriveLog) and the last state (LastCar). */
public final class ReportPage extends ClusterKit {
    /** What the page shows; Board fills it. scroll: the list's offset in units (clamped here). */
    public static final class In {
        public List<DriveLog.Trip> trips;public DriveLog.Trip sel;public LastCar car;public boolean live,driving;public float scroll;public long wall;
        /** Out: the list rows on screen, {left, top, right, bottom} px in the page, and which drive each is. */
        public final java.util.ArrayList<float[]> rows=new java.util.ArrayList<float[]>();public final java.util.ArrayList<DriveLog.Trip> rowTrip=new java.util.ArrayList<DriveLog.Trip>();
        /** Out: the list's area px (the scroll's), and the units a px is. */
        public final float[] list=new float[4];public float unit=1;
        /** DCT 클러치 잔량 추이: the log (MainActivity), whether its graph is open (Board), and out: the 차 상태 cell that opens it, px
         *  (all 0 when not drawn). */
        public ClutchLife.Log clutch=ClutchLife.EMPTY;public boolean clutchOpen;public final float[] clutchBox=new float[4];
        /** 12 V 배터리 주별: open (Board), and out: what opens it, px: the 차 상태 cell, the drive's battery line (0s: not drawn). */
        public boolean batOpen;public final float[] batBox=new float[8];
        /** Out: where a tap opens AI 질문 (AskAi), px, larger than its pill; 0s: not drawn. */
        public final float[] aiBox=new float[4];
    }
    private static final ReportPage P=new ReportPage();
    { themed=true; }
    private In in;private float W,H,k;private List<DriveLog.Week> weeks;private List<DriveLog.Trip> weeksOf;
    static final int BG=PitRenderer.BG,PANEL=PitRenderer.PANEL,LINE=PitRenderer.LINE,TRACK=RaceRenderer.TRACK,TEXT=PitRenderer.WHITE,MUTED=PitRenderer.MUTED,
        ACC=PitRenderer.BLUE,AMBER=PitRenderer.AMBER,OK=RaceRenderer.GREEN;
    static final float G=8,ROW=74;

    public static void draw(Canvas c,int w,int h,In in){
        float k=Math.min(w,h)/480f;
        synchronized(P){P.in=in;P.k=k;P.W=w/k;P.H=h/k;in.rows.clear();in.rowTrip.clear();in.unit=1/k;java.util.Arrays.fill(in.clutchBox,0);java.util.Arrays.fill(in.batBox,0);java.util.Arrays.fill(in.aiBox,0);if(P.weeks==null||P.weeksOf!=in.trips){P.weeksOf=in.trips;P.weeks=DriveLog.weeks(in.trips);}   // DriveLog makes a new list on each change
            
            c.save();c.scale(k,k);P.draw(c);c.restore();}
    }
    /** B (owner 12-19): big numbers (Look.VALUE and up) thin, names (text 2) at normal weight, as PhonePage. */
    @Override protected void text(Canvas c,String str,float x,float y,float size,int color,Paint.Align align,Typeface face){
        super.text(c,str,x,y,size,color,align,face==Typeface.DEFAULT_BOLD?face(size,color):face);}
    private static Typeface face(float size,int color){return color==MUTED?Typeface.DEFAULT:size>=Look.VALUE?TachoCluster.light():Typeface.DEFAULT_BOLD;}
    @Override protected void draw(Canvas c){
        fill(c,0,0,W,H,BG);
        if(W>=H){float a=Math.max(230,W*0.27f),l=Math.max(250,W*0.30f);
            if(W-a-l-4*G<300){float x=W-2*G-l,d=(H-3*G)*0.62f;report(c,G,G,x,G+d);carCard(c,G,2*G+d,x,H-G);}   // a tablet: no room for three columns, the car under the drive as upright
            else{carCard(c,G,G,G+a,H-G);report(c,2*G+a,G,W-2*G-l,H-G);}
            list(c,W-G-l,G,W-G,H-G);}
        else{float d=H*0.42f,s=H*0.24f;
            report(c,G,G,W-G,G+d);carCard(c,G,2*G+d,W-G,2*G+d+s);list(c,G,3*G+d+s,W-G,H-G);}
    }
    private void panel(Canvas c,float l,float t,float r,float b,String label,int edge){
        SpareCell.panel(c,p,path,this.r,l,t,r,b,col(PANEL),col(edge),edge==LINE?1:2);
        if(label!=null)text(c,t(label),l+14,t+28,19,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
    }
    /** The largest value: under B's thin digits (Look.VALUE), so the numbers on this page, each fitted to its box, are one weight. */
    private static final float MOST=Look.VALUE-1;
    /** A label's least size: 10 dp on a phone (read at arm's length); a tablet's units are larger. */
    private float least(){return Math.max(W,H)<Math.min(W,H)*1.5f?11:13;}
    /** The size a value takes in a box w x h under its label, beside its unit (short ones as wide as 888: no jumping). */
    private float fit(float w,float h,String value,String unit){
        float ls=Math.max(least(),Math.min(16,h*0.24f)),uw=unit.isEmpty()?0:width(unit,Math.max(Math.max(10,least()*.85f),ls*0.85f),Typeface.DEFAULT)+5;
        return Math.min(MOST,Math.min(h-ls-6,(w-uw)/Math.max(.01f,width(value.length()<4?"888":value,1,Typeface.DEFAULT_BOLD))));
    }
    /** A label over a value with its unit, the value as big as the box takes. */
    private void stat(Canvas c,float l,float t,float r,float b,String label,String value,String unit,int color){stat(c,l,t,r,b,label,value,unit,color,MOST);}
    private void stat(Canvas c,float l,float t,float r,float b,String label,String value,String unit,int color,float most){
        float ls=Math.max(least(),Math.min(16,(b-t)*0.24f));
        fitText(c,t(label),l,t+ls,ls,r-l,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        float us=unit.isEmpty()?0:Math.max(Math.max(10,least()*.85f),ls*0.85f),uw=unit.isEmpty()?0:width(unit,us,Typeface.DEFAULT)+5,size=Math.max(10,Math.min(most,fit(r-l,b-t,value,unit)));
        float y=Math.min(b-4,t+ls+4+Math.min(most,b-t-ls-6)*0.95f);   // under its label, not at the foot of a tall cell; a long value kept small by its width stands on its row's line
        bold(c,value,l,y,size,color,Paint.Align.LEFT);
        if(uw>0)text(c,unit,l+width(value,size,face(size,color))+5,y,us,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private static String f(String fmt,double v){return Double.isNaN(v)||Double.isInfinite(v)?"—":String.format(Locale.US,fmt,v);}
    private static String hm(long ms){long m=Math.round(ms/60000.0);return m/60+":"+(m%60<10?"0":"")+m%60;}
    private static String when(long wall){java.util.Calendar c=java.util.Calendar.getInstance();c.setTimeInMillis(wall);
        return String.format(Locale.US,"%02d-%02d %02d:%02d",c.get(java.util.Calendar.MONTH)+1,c.get(java.util.Calendar.DAY_OF_MONTH),c.get(java.util.Calendar.HOUR_OF_DAY),c.get(java.util.Calendar.MINUTE));}

    // ---- 차 상태 ----
    private void carCard(Canvas c,float l,float t,float r,float b){
        LastCar lc=in.car;boolean any=lc!=null&&lc.any(),old=any&&!in.live&&lc.old(in.wall);
        panel(c,l,t,r,b,"차 상태",LINE);
        String age=!any?"":in.live?t("지금"):LastCar.ago(in.wall-lc.at);
        if(!age.isEmpty())text(c,age,r-14,t+28,17,in.live?OK:old?AMBER:MUTED,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
        if(!any){text(c,t("받은 값 없음"),(l+r)/2,(t+b)/2,20,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);return;}
        int ink=old?MUTED:TEXT;
        double[] v=lc.v;double ml=lc.maintLeft();
        boolean life=Telemetry.DCT_LIFE_KNOWN&&(!Double.isNaN(v[LastCar.LIFE_ODD])||in.clutch.n>0);int cells=life?7:6;   // a DCT: its clutch life, which opens the trend; wide: 4 + 3, not a third row
        int cols=r-l>(b-t)*1.3f?(cells>6?4:3):2,rows=(cells+cols-1)/cols;float x0=l+14,y0=t+40,cw=(r-l-28)/cols,ch=(b-12-y0)/rows;
        for(int i=0;i<cells;i++){float cl=x0+(i%cols)*cw,ct=y0+(i/cols)*ch,cr=i==cells-1?x0+cols*cw-10:cl+cw-10,cb=ct+ch-6;   // the last one takes the rest of its row
            switch(i){
                case 0:stat(c,cl,ct,cr,cb,"주행거리",f("%,.0f",Math.floor(v[LastCar.ODO])),"km",ink);break;
                case 1:stat(c,cl,ct,cr,cb,"연료",f("%.0f",v[LastCar.FUEL]),"%",warn(v[LastCar.FUEL]<15,old));break;
                case 2:stat(c,cl,ct,cr,cb,"주행 가능",f("%.0f",v[LastCar.RANGE]),"km",warn(v[LastCar.RANGE]<50,old));break;
                case 3:stat(c,cl,ct,cr,cb,"배터리",f("%.1f",v[LastCar.BAT]),"V",in.batOpen?ACC:warn(v[LastCar.BAT]<12.2,old));
                    if(!weeks.isEmpty())batBox(0,cl,ct,cr,cb);break;
                case 4:tyres(c,cl,ct,cr,cb,v,old);break;
                case 6:stat(c,cl,ct,cr,cb,"클러치 잔량",f("%.1f",v[LastCar.LIFE_ODD])+" · "+f("%.1f",v[LastCar.LIFE_EVEN]),"%",in.clutchOpen?ACC:ink);
                    in.clutchBox[0]=cl*k;in.clutchBox[1]=ct*k;in.clutchBox[2]=cr*k;in.clutchBox[3]=cb*k;break;
                default:stat(c,cl,ct,cr,cb,lc.maint.isEmpty()?"정비":lc.maint,f("%,.0f",ml),"km",warn(ml<1000,old));break;}}
    }
    private int warn(boolean bad,boolean old){return old?MUTED:bad?AMBER:TEXT;}
    private void tyres(Canvas c,float l,float t,float r,float b,double[] v,boolean old){
        float ls=Math.max(least(),Math.min(16,(b-t)*0.24f));
        String tl=t("타이어");text(c,tl,l,t+ls,ls,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);   // the unit after the label: at the cell's right edge it read as the next cell's ('psi 정비', 12-12)
        text(c,Telemetry.UNITS[Telemetry.TPMS_FL],l+width(tl,ls,Typeface.DEFAULT)+6,t+ls,ls*0.85f,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        float y=t+ls+4,hh=Math.min((b-y)/2,50),s=Math.max(10,Math.min(hh*0.85f,(r-l)/2/Math.max(.01f,width("88",1,Typeface.DEFAULT_BOLD))*0.8f));
        for(int i=0;i<4;i++){double p=v[LastCar.FL+i];bold(c,f("%.0f",p),i%2==0?l:(l+r)/2+4,y+hh*(i/2+1)-3,s,warn(p<30,old),Paint.Align.LEFT);}
    }

    // ---- the drive's report ----
    /** Its twelve values at their longest. */
    private static final String[] LONGEST={"888.8","8:88","888","888","88.8","888","8.88","8888","888","888","88","88"};
    private void report(Canvas c,float l,float t,float r,float b){
        if(in.clutchOpen){panel(c,l,t,r,b,null,ACC);ClutchGraph.draw(c,l,t,r,b,in.clutch,false);return;}
        if(in.batOpen&&!weeks.isEmpty()){weeks(c,l,t,r,b);return;}
        DriveLog.Trip d=in.sel;
        panel(c,l,t,r,b,"주행 리포트",LINE);float ai=ai(c,l+14+width(t("주행 리포트"),19,Typeface.DEFAULT)+12,t);
        if(in.driving)text(c,t("주행 중"),r-14,t+28,17,OK,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
        if(d==null){text(c,t("기록 없음"),(l+r)/2,(t+b)/2,22,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
            text(c,t("연결 후 주행 시 자동 생성"),(l+r)/2,(t+b)/2+28,16,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);return;}
        String at=when(d.start),own=t("차 요약")+" · "+at;if(d.car>0&&width(own,13,Typeface.DEFAULT_BOLD)<=r-26-ai)at=own;   // a narrow column: the time alone, not too small to read
        if(!in.driving)fitText(c,at,r-14,t+28,17,r-26-ai,ACC,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);   // 차 요약: the car's own sums (TripSummary, ACC off)
        String[] lab={"거리","주행 시간","평균","최고","연비","승차감","부스트","RPM","냉각수","유온","급가속","급제동"};
        String[] val={f("%.1f",d.km),hm(d.ms),f("%.0f",d.avgKmh()),f("%.0f",d.maxKmh),f("%.1f",d.kmPerL()),d.smooth<0?"—":String.valueOf(d.smooth),
            f("%.2f",d.maxBoost),f("%.0f",d.maxRpm),f("%.0f",d.maxCool),f("%.0f",d.maxOil),String.valueOf(d.launches),String.valueOf(d.brakes)};
        String[] unit={"km","","km/h","km/h","km/L","%","bar","rpm","°C","°C","",""};
        float y0=t+40,gh=Math.max(90,(b-t)*0.36f),bl=d.bat.any()?Math.max(20,least()*1.7f):0;gh+=bl;int cols=3;float best=0;   // 3, 4 or 6 a row: the largest size all twelve fit in, the same whatever the drive
        for(int n=3;n<=6;n+=n/4+1){float z=MOST;for(int i=0;i<12;i++)z=Math.min(z,fit((r-l-28)/n-10,(b-12-gh-y0)*n/12-6,LONGEST[i],unit[i]));if(z>best){best=z;cols=n;}}
        int rows=12/cols;float cw=(r-l-28)/cols,ch=(b-12-gh-y0)/rows;
        for(int i=0;i<12;i++){float cl=l+14+(i%cols)*cw,ct=y0+(i/cols)*ch;
            int ink=i==5&&d.smooth>=0?(d.smooth>=80?OK:d.smooth>=50?TEXT:AMBER):i>=10&&!val[i].equals("0")?AMBER:TEXT;
            stat(c,cl,ct,cl+cw-10,ct+ch-6,lab[i],val[i],unit[i],ink,best);}
        float gt=b-12-gh+bl,gm=gt+(gh-bl)/2;
        if(bl>0)battery(c,d.bat,l+14,gt-bl,r-14,gt);
        graph(c,l+14,gt,r-14,gm-4,d.kmh,"km/h",ACC,d.bucket);graph(c,l+14,gm+4,r-14,b-12,d.rpm,"rpm",AMBER,d.bucket);
        if(d.kmh!=null&&d.kmh.length<2)text(c,t("그래프 없음"),(l+r)/2,(gt+gm)/2+5,15,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);   // the car's summary alone: the phone was away
    }
    /** AI 질문 beside the title, an accent pill; its right edge. The tap's box: 64 units (48 dp on a phone) high. */
    private float ai(Canvas c,float x,float t){
        String s=t("AI 질문");float e=x+width(s,16,Typeface.DEFAULT_BOLD)+26;
        this.r.set(x,t+7,e,t+36);p.setStyle(Paint.Style.FILL);p.setColor(Look.accentBg());c.drawRoundRect(this.r,14.5f,14.5f,p);
        text(c,s,(x+e)/2,t+27,16,ACC,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        in.aiBox[0]=(x-8)*k;in.aiBox[1]=Math.max(0,t-8)*k;in.aiBox[2]=(e+8)*k;in.aiBox[3]=(t+56)*k;return e;
    }
    private void batBox(int i,float l,float t,float r,float b){in.batBox[i]=l*k;in.batBox[i+1]=t*k;in.batBox[i+2]=r*k;in.batBox[i+3]=b*k;}
    private String socName(boolean ref){return t(ref?"충전율 참고":"충전율");}
    /** The drive's 12 V battery on one line over the graphs: the charge at its start → end, the voltage's lowest – highest; › the weeks. */
    private void battery(Canvas c,TripSummary.Battery d,float l,float t,float r,float b){
        float s=Math.max(least(),14),y=b-(b-t-s)/2-2;String more=t("주별")+" ›";
        text(c,more,r,y,s,ACC,Paint.Align.RIGHT,Typeface.DEFAULT);
        fitText(c,socName(d.ref)+" "+f("%.0f",d.soc0)+" → "+f("%.0f",d.soc1)+" % · "+t("전압")+" "+f("%.1f",d.vMin)+"–"+f("%.1f",d.vMax)+" V",l,y,s,r-l-width(more,s,Typeface.DEFAULT)-12,TEXT,Paint.Align.LEFT,Typeface.DEFAULT);
        batBox(4,l,t,r,b);
    }
    // ---- 12 V 배터리 주별: in the report's place, as the clutch trend ----
    private void weeks(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"12V 배터리 주별",ACC);
        text(c,t("닫기"),r-14,t+28,17,ACC,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
        boolean ref=false;for(DriveLog.Week w:weeks)ref|=w.ref;
        float m=(t+40+b-30)/2;
        weekGraph(c,l+14,t+40,r-14,m-4,true,socName(ref),"%.0f","%");weekGraph(c,l+14,m+4,r-14,b-30,false,t("전압"),"%.1f","V");
        float s=Math.max(least(),13);int n=weeks.size();   // Mondays
        String first=when(weeks.get(0).start).substring(0,5),last=when(weeks.get(n-1).start).substring(0,5);
        if(n==1)text(c,first,(l+r)/2,b-11,s,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);
        else{text(c,first,l+14,b-11,s,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);text(c,last,r-14,b-11,s,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);}
    }
    /** A bar a week from its lowest to its highest, in its place by date (a week without a drive stays empty); soc: a dot at the
     *  average its drives started with. The graph's own highest and lowest at the left (owner: a graph shows its min and max). */
    private void weekGraph(Canvas c,float l,float t,float r,float b,boolean soc,String name,String fmt,String unit){
        fill(c,l,t,r,b,TRACK);
        double mn=Double.NaN,mx=Double.NaN;for(DriveLog.Week w:weeks){double lo=soc?w.socMin:w.vMin,hi=soc?w.socMax:w.vMax;if(!(lo<mn)&&!Double.isNaN(mn))lo=mn;mn=lo;if(!(hi>mx)&&!Double.isNaN(mx))hi=mx;mx=hi;}
        float s=Math.max(least(),13),pl=l+10+width("88.8",s,Typeface.DEFAULT_BOLD)+8,pr=r-8,top=t+s+14,bot=b-8;
        text(c,name+" "+unit,l+6,t+s+4,s,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        String key=t("최저–최고")+(soc?" · ● "+t("시작 평균"):"");float kw=r-l-width(name+" "+unit,s,Typeface.DEFAULT)-26;
        fitText(c,key,r-6,t+s+4,s,kw,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
        if(Double.isNaN(mn)){text(c,"—",(l+r)/2,(top+bot)/2,s,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);return;}
        boolean one=mx-mn<1e-6;double span=one?1:mx-mn;
        text(c,f(fmt,mx),l+6,top+s,s,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        if(!one&&bot-top>2*s+4)text(c,f(fmt,mn),l+6,bot,s,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        long w0=weeks.get(0).start;int cols=(int)Math.round((weeks.get(weeks.size()-1).start-w0)/(7*86400000.0))+1;   // rounded: a summer-time hour
        float cw=(pr-pl)/cols,hw=Math.min(9,Math.max(1,cw*.35f));
        for(DriveLog.Week w:weeks){double lo=soc?w.socMin:w.vMin,hi=soc?w.socMax:w.vMax;if(Double.isNaN(lo))continue;
            float x=pl+cw*(Math.round((w.start-w0)/(7*86400000.0))+.5f),y1=bot-(float)((bot-top)*(hi-mn)/span),y0=bot-(float)((bot-top)*(lo-mn)/span);
            p.setStyle(Paint.Style.FILL);p.setColor(col(ACC)&0xffffff|0x80000000);c.drawRect(x-hw,Math.min(y1,y0-2),x+hw,y0,p);   // the dot reads on it
            if(soc)dot(c,x,bot-(float)((bot-top)*(w.socStart-mn)/span),Math.min(4,hw+1),TEXT);}
    }
    /** A small line graph of a drive's buckets (-1: none, the line breaks) from its lowest to its highest point, both written
     *  at the left (owner: a graph shows its min and max); the right says they are bucket averages, so they can sit under the
     *  drive's 최고 above (design review 3). */
    private void graph(Canvas c,float l,float t,float r,float b,int[] v,String unit,int color,long bucket){
        fill(c,l,t,r,b,TRACK);
        if(v==null||v.length<2)return;
        int mx=Integer.MIN_VALUE,mn=Integer.MAX_VALUE;for(int x:v)if(x>=0){mx=Math.max(mx,x);mn=Math.min(mn,x);}
        if(mx<mn)return;float span=Math.max(1,mx-mn),top=t+22,bot=b-18;
        path.reset();boolean pen=false;float n=v.length-1;
        for(int i=0;i<v.length;i++){if(v[i]<0){pen=false;continue;}float x=l+(r-l)*i/n,y=bot-(bot-top)*(v[i]-mn)/span;if(pen)path.lineTo(x,y);else path.moveTo(x,y);pen=true;}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);p.setColor(col(color));c.drawPath(path.kept(),p);p.setStyle(Paint.Style.FILL);
        text(c,mx+" "+unit,l+6,t+16,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        text(c,String.valueOf(mn),l+6,b-4,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        text(c,bucket/1000+t("초 평균"),r-6,t+16,13,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
    }

    // ---- totals and the list ----
    private void list(Canvas c,float l,float t,float r,float b){
        List<DriveLog.Trip> ts=in.trips;long w=in.wall;
        float th=96,m=(l+r)/2;
        total(c,l,t,m-G/2,t+th,"이번 주",DriveLog.total(ts,DriveLog.weekStart(w),Long.MAX_VALUE));
        total(c,m+G/2,t,r,t+th,"이번 달",DriveLog.total(ts,DriveLog.monthStart(w),Long.MAX_VALUE));
        float lt=t+th+G;
        in.list[0]=l*k;in.list[1]=lt*k;in.list[2]=r*k;in.list[3]=b*k;
        if(ts.isEmpty()){panel(c,l,lt,r,b,null,LINE);text(c,t("기록 없음"),(l+r)/2,(lt+b)/2,18,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);return;}
        float max=Math.max(0,ts.size()*(ROW+G)-G-(b-lt));in.scroll=clamp(in.scroll,0,max);
        float end=lt+ts.size()*(ROW+G);
        if(b-end>=ROW){total(c,l,end,r,b,"전체",DriveLog.total(ts,0,Long.MAX_VALUE));b=end-G;}   // few drives: all of them summed fills the column's foot (design review 3), not an empty band
        c.save();c.clipRect(l,lt,r,b);
        for(int i=0;i<ts.size();i++){float y=lt+i*(ROW+G)-in.scroll;if(y+ROW<lt)continue;if(y>b)break;
            DriveLog.Trip d=ts.get(i);boolean on=d==in.sel;
            panel(c,l,y,r,y+ROW,null,on?ACC:LINE);
            bold(c,when(d.start),l+14,y+30,20,on?ACC:TEXT,Paint.Align.LEFT);
            bold(c,f("%.1f",d.km)+" km",r-14,y+30,20,TEXT,Paint.Align.RIGHT);
            String s=hm(d.ms)+" · "+f("%.0f",d.avgKmh())+" km/h"+(Double.isNaN(d.kmPerL())?"":" · "+f("%.1f",d.kmPerL())+" km/L")+(d.smooth<0?"":" · "+d.smooth+" %");
            fitText(c,s,l+14,y+58,15,r-l-28,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
            in.rows.add(new float[]{l*k,Math.max(lt,y)*k,r*k,Math.min(b,y+ROW)*k});in.rowTrip.add(d);}
        c.restore();
    }
    private void total(Canvas c,float l,float t,float r,float b,String label,double[] s){
        panel(c,l,t,r,b,label,LINE);
        double kpl=s[3]>0.01?s[2]/s[3]:Double.NaN;
        stat(c,l+14,t+34,r-14,t+70,"",f("%.1f",s[0]),"km",TEXT);
        fitText(c,hm((long)s[1])+(Double.isNaN(kpl)?"":" · "+f("%.1f",kpl)+" km/L"),l+14,b-10,14,r-l-28,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
    }
}
