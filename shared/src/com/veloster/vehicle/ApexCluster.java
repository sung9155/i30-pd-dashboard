package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * N 에이펙스 (ClusterPicker.APEX, from upstream af19dfe3 ApexCluster): speed, gear and RPM fixed on the left, a panel on the
 * right picked by its tabs: 코너 (G circle with a 2 s trail, steering, throttle, brake pressure), 엔진 (boost and its 10 s
 * graph, our power and torque, oil / coolant / intake / ambient) and 타이어 (TPMS, as a top view drawn here or as numbers).
 * Ours, not upstream's: the red zone and the 15 lights are our shift target (PitRenderer's cue); oil is ECU 22 E001
 * (slot 1); the tyres' second line is their temperature (22 C00B), the PD has no wheel speeds; the voltage
 * has the row, with the battery sensor's charge, current and temperature beside it once it is heard; no logo and no Veloster tyre pictures; values are shown as they are, no entry sweep.
 * The tab and the tyre view are one look (PitRenderer.LOOK_SCREENS, "apex_look"): panel + 3 x view.
 * Every value is one the engine already has: nothing is asked more often.
 */
final class ApexCluster extends ClusterKit {
    private static final int ICE=0xff96e6ff,WHITE=0xfff4faff,BLUE=0xff55caff,RED=0xffff3956,AMBER=0xffffb94a,
        INK=0xff060b12,PLATE=0xff101d2a,EDGE=0xff2b4358,MUTED=0xff9eb7ca,TRAIL=0xff4acfff;
    { tintKey=ICE;keep=new int[]{RED,AMBER,0xffffcb58,0xffff5266};modeTint=true; }
    private static final float X=207,Y=260,START=135,SWEEP=270,MAX_RPM=8000;
    static final String[] TABS={"코너","엔진","타이어"},VIEWS={"그림","숫자"};
    private static final String[] CORNERS={"FL","FR","RL","RR"};
    private static final int[] TEMPS={1,2,Telemetry.INTAKE,Telemetry.AMBIENT};
    private static final String[] TEMP_NAMES={"오일","냉각수","흡기","외기온"};
    static final float TAB_L=415,TAB_T=63,TAB_W=124,TAB_B=111,VIEW_X=615,VIEW_Y=124,VIEW_W=82,VIEW_H=38;
    private static final float[] COS=new float[81],SIN=new float[81],DIVIDERS=new float[79*4];
    static{
        for(int i=0;i<=80;i++){
            double a=Math.toRadians(START+i*SWEEP/80);COS[i]=(float)Math.cos(a);SIN[i]=(float)Math.sin(a);
            if(i>0&&i<80){int j=(i-1)*4;DIVIDERS[j]=X+175*COS[i];DIVIDERS[j+1]=Y+175*SIN[i];DIVIDERS[j+2]=X+187*COS[i];DIVIDERS[j+3]=Y+187*SIN[i];}
        }
    }
    /** The tab (0 코너, 1 엔진, 2 타이어) and the tyre view (0 그림, 1 숫자): VehicleDash keeps look() as "apex_look". */
    static volatile int panel,view;
    static int look(){return panel+3*view;}
    static void look(int v){if(v<0||v>=6)v=0;panel=v%3;view=v/3;}
    int shiftTarget=6000;
    ShiftGuide.Cue cue;
    private final Path needle=new Path();
    private Bitmap plate;private long plateKey;
    private Telemetry.Series lateral,longitudinal,boost;private long trailAt,boostAt;

    ApexCluster(){needle.moveTo(148,0);needle.lineTo(170,-5);needle.lineTo(189,0);needle.lineTo(170,5);needle.close();}

    @Override boolean tap(float x,float y){
        int v=viewAt(x,y);if(v>=0){view=v;return true;}
        int k=tabAt(x,y);if(k<0)return false;
        panel=k;return true;
    }
    /** The 타이어 panel's 그림 / 숫자 button under x, y (only that panel has them), or -1. */
    private int viewAt(float x,float y){return panel==2&&y>=VIEW_Y&&y<VIEW_Y+VIEW_H&&x>=VIEW_X&&x<VIEW_X+VIEWS.length*VIEW_W?(int)((x-VIEW_X)/VIEW_W):-1;}
    private static int tabAt(float x,float y){return y<TAB_T||y>TAB_B||x<TAB_L||x>=TAB_L+3*TAB_W?-1:(int)((x-TAB_L)/TAB_W);}
    @Override void taps(Taps t){
        String[] n=new String[TABS.length];for(int i=0;i<n.length;i++)n[i]=tr(TABS[i]);
        t.probe("apex.tab",new Taps.Hit(){public int at(float x,float y){return tabAt(x,y);}},n,"",Taps.TAP);
        String[] v=new String[VIEWS.length];for(int i=0;i<v.length;i++)v[i]=tr(VIEWS[i]);
        t.probe("apex.view",new Taps.Hit(){public int at(float x,float y){return viewAt(x,y);}},v,"",Taps.TAP);
    }
    @Override boolean control(float x,float y){return y>=TAB_T&&y<=TAB_B&&x>=TAB_L&&x<TAB_L+3*TAB_W||panel==2&&y>=VIEW_Y&&y<VIEW_Y+VIEW_H&&x>=VIEW_X&&x<VIEW_X+VIEWS.length*VIEW_W;}
    @Override boolean lookStep(int dir){panel=stepped(panel,dir,3);return true;}
    @Override void trim(){super.trim();plate=recycle(plate);lateral=longitudinal=boost=null;trailAt=boostAt=0;}

    private int accent(){return col(ICE);}
    private static Typeface num(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}
    /** Text shrunk to max px wide. */
    private void fit(Canvas c,String s,float x,float y,float size,int color,float max,Paint.Align a,boolean numeric){fitText(c,s,x,y,size,max,color,a,numeric?num():Typeface.DEFAULT_BOLD);}
    private void center(Canvas c,String s,float x,float y,float size,int color,float w){fit(c,s,x,y,size,color,w,Paint.Align.CENTER,true);}
    /** The gear and rpm under the dial: B's thin digits (owner 12-19 item 366: the rest as before B, these as B). */
    private void thin(Canvas c,String s,float x,float y,float size,int color,float w){fitText(c,s,x,y,size,w,color,Paint.Align.CENTER,ThemeShapes.num(size,num()));}
    private void label(Canvas c,String s,float x,float y,float w){fit(c,t(s),x,y,13,MUTED,w,Paint.Align.LEFT,false);}
    private void number(Canvas c,String s,float x,float y,float size,float w,int color){fit(c,s,x,y,size,color,w,Paint.Align.RIGHT,true);}
    private void box(Canvas c,float l,float t,float rr,float b,float rad,int color){round(c,l,t,rr,b,rad,color);}
    private void arc(Canvas c,float x,float y,float rad,float start,float sweep,float w,int color){DialArt.arc(c,x,y,rad,start,sweep,w,col(color));}
    private static int warn(int id,float v,int normal){int l=Tiles.level(id,v);return Float.isNaN(v)?MUTED:l==2?RED:l==1?AMBER:normal;}

    @Override protected void draw(Canvas c){
        fill(c,0,52,800+ex,480,INK);
        dial(c);tabs(c);if(ex>0)side(c);
        if(panel==0)corner(c);else if(panel==1)engine(c);else tyres(c);
    }
    /** A phone's shape (Shapes): the tab's lower box as a column, 80 px right of the car's screen, for the dial's side: the pedals, the four
     *  temperatures or the battery. */
    private void side(Canvas c){
        box(c,802,60,878,472,14,PLATE);
        if(panel==1){for(int i=0;i<4;i++){float y=60+103*i,val=v(TEMPS[i]);if(i>0)line(c,812,y,868,y,1,EDGE);
            fit(c,t(TEMP_NAMES[i]),840,y+27,14,MUTED,68,Paint.Align.CENTER,false);center(c,fmt("%.0f",val),840,y+65,34,warn(TEMPS[i],val,WHITE),70);center(c,"°C",840,y+87,14,ICE,60);}return;}
        if(panel==2&&battery()){   // four rows, as the temperatures: the voltage largest
            for(int i=0;i<4;i++){float y=60+103*i;if(i>0)line(c,812,y,868,y,1,EDGE);
                fit(c,i==0?t("배터리"):batLabel(i-1),840,y+27,14,MUTED,70,Paint.Align.CENTER,false);
                center(c,i==0?fmt("%.1f",v(Telemetry.BAT_VOLTAGE)):batText(i-1),840,y+65,i==0?34:i==2?22:26,WHITE,72);
                center(c,i==0?"V":PitRenderer.BAT_U[i-1],840,y+87,14,i==0?MUTED:ICE,40);}
            batMark(c,864,148,16);return;}
        if(panel==2){float v=v(Telemetry.BAT_VOLTAGE),f=clamp((v-11)/4,0,1);int on=Float.isNaN(f)?0:Math.round(f*30);
            fit(c,t("배터리"),840,84,14,MUTED,70,Paint.Align.CENTER,false);for(int i=0;i<30;i++)segment(c,840,396-i*10.2f,26,i<on?ICE:EDGE);
            center(c,fmt("%.1f",v),840,436,28,WHITE,70);center(c,"V",840,458,14,MUTED,60);return;}
        for(int j=0;j<2;j++){int id=j==0?10:9;float x=821+38*j,v=v(id),f=clamp(v/100,0,1);int on=Float.isNaN(f)?0:Math.round(f*42);   // the brake left of the accelerator, as in the car
            center(c,j==0?"B":"A",x,85,16,MUTED,32);for(int i=0;i<42;i++)segment(c,x,402-i*7.3f,11,i<on?j==0?0xffff5266:BLUE:EDGE);
            center(c,fmt(id==9?"%.0f":"%.1f",v),x,434,21,WHITE,35);center(c,id==9?"%":"bar",x,456,13,MUTED,33);}
    }
    private void segment(Canvas c,float x,float y,float w,int color){line(c,x-w,y,x+w,y-w*.3f,4.6f,color);}
    private void tabs(Canvas c){
        box(c,TAB_L,TAB_T,TAB_L+3*TAB_W-2,TAB_B,12,PLATE);
        float l=TAB_L+3+TAB_W*panel;box(c,l,66,l+118,108,9,ICE);
        for(int i=0;i<3;i++){
            float x=TAB_L+62+TAB_W*i;int color=i==panel?INK:MUTED;
            fit(c,t(TABS[i]),x+10,93,16,color,81,Paint.Align.CENTER,false);
            float a=x-36;
            if(i==0){arc(c,a,87,8,0,360,1.5f,color);dot(c,a+3,84,2.4f,color);line(c,a-10,87,a+10,87,1,color);line(c,a,77,a,97,1,color);}
            else if(i==1){for(int j=0;j<4;j++)line(c,a-7+4*j,94,a-5+4*j,89-j*3,2.6f,color);}
            else{arc(c,a,87,8,0,360,2.5f,color);arc(c,a,87,3,0,360,1.6f,color);}
        }
    }
    private void tick(Canvas c,int i,float from,float to,float w,int color){line(c,X+from*COS[i],Y+from*SIN[i],X+to*COS[i],Y+to*SIN[i],w,color);}
    /** The dial's still parts, once per shift target, theme and language (410 x 428 at the body's top left). */
    private void buildPlate(int target,long key){
        plate=recycle(plate);plate=sheet(410,428,false);plateKey=key;
        if(stored(plate,"apex",key))return;
        Canvas c=on(plate);c.translate(0,-52);
        p.setShader(new RadialGradient(X,Y,199,new int[]{col(0xff0a131f),col(0xff0d1a28),col(0xff142c40),col(0xff0b1523),col(INK)},new float[]{0,.53f,.76f,.94f,1},Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);c.drawCircle(X,Y,199,p);p.setShader(null);
        float stop=SWEEP*target/MAX_RPM;
        arc(c,X,Y,191,START-2,SWEEP+4,1.3f,EDGE);
        arc(c,X,Y,181,START,stop,11,0xff21394c);
        arc(c,X,Y,181,START+stop,SWEEP-stop,11,0xff672036);
        arc(c,X,Y,189,START+stop,SWEEP-stop,2,RED);
        arc(c,X,Y,116,START,SWEEP,1,0xff456c83);
        arc(c,X,Y,111,START,SWEEP,4,0xff203444);
        DialArt.ticks(c,X,Y,197,START,SWEEP,160,10,7,col(0xff6897b7));
        DialArt.plate(c,112,397,302,445,17,col(0xff112535),col(EDGE));
        for(int i=0;i<=80;i++){
            boolean major=i%10==0,hot=i*100>=target;
            tick(c,i,major?151:i%5==0?157:163,171,major?3:1.5f,hot?RED:major?WHITE:0xff7793ad);
            if(major)center(c,Integer.toString(i/10),X+135*COS[i],Y+135*SIN[i]+8,24,hot?RED:WHITE,30);
        }
        center(c,"×1000",X,163,11,MUTED,66);
        center(c,"APEX",X,195,19,ICE,80);
        center(c,"km/h",X,298,17,MUTED,94);
        line(c,49,422,117,422,1.2f,EDGE);line(c,297,422,365,422,1.2f,EDGE);
        center(c,"RPM",X,457,14,MUTED,80);
        store(plate,"apex",key);
    }
    private void dial(Canvas c){
        int target=shiftTarget;Theme th=Theme.current();
        long key=target*31L+th.id.hashCode()*961L+Theme.modeAccent()*29791L+com.veloster.i18n.UiText.language().hashCode()*923521L;
        if(stale(plate,410,428)||plateKey!=key)buildPlate(target,key);
        put(c,plate,0,52,410,428);
        float rpm=v(0),f=clamp(rpm/MAX_RPM,0,1);
        boolean shift=cue!=null&&cue.shift;int leds=cue==null?0:cue.leds;
        if(!Float.isNaN(rpm)){
            float stop=SWEEP*target/MAX_RPM,sweep=SWEEP*f;
            // Short lines that follow the reading (DialArt.sweep, from upstream 760eed8f): a new drawArc each frame was a new texture on 4.2.
            float end=Math.min(stop,sweep);
            DialArt.sweep(c,X,Y,181,START,end,11,col(ICE));
            if(sweep>stop)DialArt.sweep(c,X,Y,181,START+stop,sweep-stop,11,col(RED));
        }
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.6f);p.setColor(col(INK));c.drawLines(DIVIDERS,0,DIVIDERS.length,p);p.setStyle(Paint.Style.FILL);
        if(!Float.isNaN(rpm)){
            c.save();c.rotate(START+SWEEP*f,X,Y);c.translate(X,Y);
            p.setColor(col(rpm>=target?RED:WHITE));c.drawPath(needle,p);
            line(c,174,0,188,0,2.5f,RED);c.restore();
        }
        center(c,fmt("%.0f",v(7)),X,278,100,WHITE,213);
        int gearColor=shift?RED:accent();
        DialArt.plate(c,143,310,271,369,17,gearColor,0);
        for(int side=-1;side<=1;side+=2)for(int k=0;k<2;k++){float x=X+side*(70+k*7);line(c,x,340,x+side*5,321,4,gearColor);}
        fit(c,"GEAR",168,345,13,INK,37,Paint.Align.LEFT,true);
        thin(c,gear(),228,356,46,INK,40);
        for(int i=0;i<15;i++){
            float x=X-98+i*14;
            box(c,x-5,379,x+5,389,2,i>=leds?EDGE:i<9?BLUE:i<12?0xffffcb58:RED);
        }
        thin(c,fmt("%.0f",rpm),X,436,46,shift?RED:WHITE,166);
    }
    private void corner(Canvas c){
        box(c,415,121,787,355,14,PLATE);
        float cx=526,cy=238,rad=89;
        DialArt.lens(c,cx,cy,rad+2);
        DialArt.ticks(c,cx,cy,rad,0,354,59,5,9,col(0xff72879b));
        for(int j=0;j<4;j++)arc(c,cx,cy,rad+4,45+j*90+4,82,3,j==1?0xff56e2c9:j==3?RED:BLUE);
        for(int i=1;i<=4;i++)arc(c,cx,cy,rad*i/4,0,360,1.2f,i==4?0xff46617a:EDGE);
        line(c,cx-rad-5,cy,cx+rad+5,cy,1.2f,0xff47647b);line(c,cx,cy-rad-5,cx,cy+rad+5,1.2f,0xff47647b);
        center(c,"1.0 G",cx,141,12,MUTED,70);center(c,"0.5",cx+35,cy-34,11,MUTED,32);
        fit(c,t("2초 궤적"),cx,346,12,MUTED,108,Paint.Align.CENTER,false);
        float lat=v(11),lon=v(12);
        if(!Float.isNaN(lat)&&!Float.isNaN(lon)&&model!=null){
            // the history at most every 0.1 s (it copies); both axes share a G frame's time, never joined across a drop
            if(lateral==null||now-trailAt>=100||now<trailAt){lateral=model.history(11,now,2000);longitudinal=model.history(12,now,2000);trailAt=now;}
            float px=Float.NaN,py=0;long previous=0;int trail=col(TRAIL)&0xffffff;
            for(int i=0,j=0;i<lateral.size()&&j<longitudinal.size();){
                long a=lateral.times[i],b=longitudinal.times[j];
                if(a!=b){if(a<b)i++;else j++;px=Float.NaN;continue;}
                if(lateral.breakBefore[i]||longitudinal.breakBefore[j]||a-previous>300)px=Float.NaN;
                if(lateral.valid[i]&&longitudinal.valid[j]&&now-a<=2000){
                    float gx=lateral.values[i],gy=longitudinal.values[j],k=Telemetry.pinG(gx,gy,1);
                    float x=cx+gx*k*rad,y=cy+gy*k*rad,age=clamp(1-(now-a)/2000f,0,1);
                    if(!Float.isNaN(px)){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2+4*age);p.setColor(((int)(200*age)<<24)|trail);c.drawLine(px,py,x,y,p);}
                    px=x;py=y;
                }else px=Float.NaN;
                previous=a;i++;j++;
            }
            float pin=Telemetry.pinG(lat,lon,1),x=cx+lat*pin*rad,y=cy+lon*pin*rad;
            line(c,cx,cy,x,y,1.5f,0xff6aa7cd);
            p.setStyle(Paint.Style.FILL);p.setColor((col(BLUE)&0xffffff)|0x49000000);c.drawCircle(x,y,14,p);
            arc(c,x,y,10,0,360,1.6f,ICE);dot(c,x,y,5.4f,WHITE);
        }
        line(c,637,140,637,336,1,EDGE);
        reading(c,148,"횡가속",lat,"G",ICE);
        reading(c,216,"종가속",lon,"G",WHITE);
        reading(c,284,"조향각",v(Telemetry.STEERING),"°",WHITE);
        if(ex>0)return;   // side()
        box(c,415,365,787,468,14,PLATE);
        pedal(c,389,9,"스로틀","%",BLUE);
        pedal(c,437,10,"브레이크 압력","bar",0xffff5266);
    }
    private void reading(Canvas c,int y,String name,float value,String unit,int color){
        label(c,name,655,y,119);
        number(c,fmt("°".equals(unit)?"%+.1f":"%+.2f",value),751,y+35,31,99,color);
        center(c,unit,766,y+34,16,MUTED,18);
    }
    private void pedal(Canvas c,float y,int signal,String name,String unit,int color){
        float val=v(signal),f=clamp(val/100,0,1);
        label(c,name,431,y,170);
        number(c,fmt(signal==9?"%.0f":"%.1f",val),740,y+1,22,92,WHITE);
        number(c,unit,771,y,13,26,MUTED);
        int on=Float.isNaN(f)?0:Math.round(f*42);
        for(int i=0;i<42;i++){float x=433+i*8.1f;line(c,x,y+16,x+3,y+8,5.5f,i<on?color:EDGE);}
    }
    private void engine(Canvas c){
        DialArt.plate(c,415,121,787,255,16,col(PLATE),col(EDGE));
        box(c,568,130,780,249,9,INK);
        label(c,"부스트",431,147,136);
        float bst=v(Telemetry.BOOST);
        number(c,fmt("%+.2f",bst),539,211,39,113,ICE);
        number(c,"bar",539,236,15,74,MUTED);
        line(c,560,138,560,238,1,EDGE);
        // the last ten seconds over a fixed -0.2 .. +2 bar (owner 12-16); lines at 2, 1, 0 (marked) and the -0.2 floor; gaps stay blank
        float l=577,rr=769,top=148,b=222;
        for(int i=0;i<3;i++){float y=b-(b-top)*BoostCluster.scale(2-i,2);line(c,l,y,rr,y,1,i==2?0xff54718a:EDGE);}
        line(c,l,b,rr,b,1,EDGE);
        fit(c,"−10 s",l,242,12,MUTED,60,Paint.Align.LEFT,true);
        number(c,"0 s",rr,242,12,56,MUTED);
        if(model!=null){
            if(boost==null||now<boostAt||now-boostAt>=100){boost=model.history(Telemetry.BOOST,now,10000);boostAt=now;}
            float px=Float.NaN,py=0;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.7f);p.setColor(col(BLUE));
            for(int i=0;i<boost.size();i++){
                if(!boost.valid[i]||boost.times[i]<now-10000){px=Float.NaN;continue;}
                float x=rr-(rr-l)*(now-boost.times[i])/10000f,y=b-(b-top)*clamp(BoostCluster.scale(boost.values[i],2),0,1);
                if(!Float.isNaN(px)&&!boost.breakBefore[i]&&boost.times[i]-boost.times[i-1]<=350)c.drawLine(px,py,x,y,p);
                px=x;py=y;
            }
            if(!Float.isNaN(px)&&!Float.isNaN(bst))dot(c,px,py,4,WHITE);
        }
        for(int i=0;i<2;i++){
            float x=415+190*i;int id=i==0?Telemetry.POWER:Telemetry.TORQUE;
            DialArt.plate(c,x,265,x+182,356,14,col(PLATE),col(EDGE));
            float raw=i==0?v(id):(s!=null&&id<s.length&&s[id].valid?s[id].value:Float.NaN);   // the bar on N·m whatever the torque unit
            int on=Float.isNaN(raw)?0:Math.round(24*clamp(raw/(i==0?300:400),0,1));
            for(int j=0;j<24;j++){float x0=x+15+j*6.4f;line(c,x0,351,x0+2,344,4,j<on?ICE:EDGE);}
            label(c,Telemetry.name(id),x+16,290,153);
            fit(c,fmt("%.1f",v(id)),x+15,337,36,WHITE,109,Paint.Align.LEFT,true);
            number(c,Telemetry.UNITS[id],x+167,336,14,47,ICE);
        }
        if(ex>0)return;
        box(c,415,366,787,468,14,PLATE);
        for(int i=0;i<4;i++){
            float x=462+i*93;int id=TEMPS[i];float val=v(id);
            if(i>0)line(c,x-47,380,x-47,454,1,EDGE);
            fit(c,t(TEMP_NAMES[i]),x,393,13,MUTED,80,Paint.Align.CENTER,false);
            center(c,fmt("%.0f",val),x,432,31,warn(id,val,WHITE),84);
            center(c,"°C",x,454,14,ICE,68);
        }
    }
    /** Front above rear, left to right as in the car. 그림: a top view drawn here (no picture); 숫자: four larger cards. */
    private void tyres(Canvas c){
        DialArt.plate(c,415,121,787,386,18,col(PLATE),col(EDGE));
        fit(c,"TPMS / "+Telemetry.UNITS[Telemetry.TPMS_FL],431,149,16,WHITE,170,Paint.Align.LEFT,true);
        for(int i=0;i<VIEWS.length;i++){
            float x=VIEW_X+i*VIEW_W;
            box(c,x+2,VIEW_Y+2,x+VIEW_W-2,VIEW_Y+VIEW_H-2,7,i==view?ICE:INK);
            fit(c,t(VIEWS[i]),x+VIEW_W/2,149,15,i==view?INK:MUTED,VIEW_W-10,Paint.Align.CENTER,false);
        }
        boolean top=view==0;
        if(top){
            box(c,556,178,646,376,34,0xff16283a);outline(c,556,178,646,376,34,1.5f,EDGE);
            box(c,566,236,636,318,14,0xff0b1722);
            line(c,566,236,636,236,2,0xff2f5068);line(c,572,318,630,318,2,0xff2f5068);
        }
        for(int i=0;i<4;i++){
            boolean left=(i&1)==0,front=i<2;
            int id=Telemetry.TPMS_FL+i;float psi=v(id);int color=warn(id,psi,ICE);
            String temp=fmt("%.0f",v(Telemetry.TIRE_TEMP_FL+i))+"°C";
            float x=top?(left?479:723):(left?510:692),y=front?167:276,w=top?108:172;
            DialArt.plate(c,x-w/2,y,x+w/2,y+101,11,col(INK),col(EDGE));
            center(c,CORNERS[i],x,y+20,16,MUTED,75);
            center(c,fmt("%.0f",psi),x,y+66,top?45:54,color,w-8);
            center(c,temp,x,y+91,top?15:17,WHITE,w-10);
            if(top){
                float wl=left?540:646,wy=y+25;
                box(c,wl,wy,wl+16,wy+48,4,color);
                line(c,left?533:662,y+49,left?540:669,y+49,1.5f,color);
            }else line(c,x-68,y+16,x-45,y+16,4,color);
        }
        if(ex>0)return;
        box(c,415,396,787,468,14,PLATE);
        label(c,"배터리 전압",432,418,150);
        fit(c,fmt("%.2f",v(Telemetry.BAT_VOLTAGE))+" V",431,451,28,WHITE,battery()?110:330,Paint.Align.LEFT,true);
        if(!battery())return;
        batMark(c,555,451,24);
        for(int k=0;k<3;k++){   // each number ends at its unit, which stays put; 18: "-00.0" fits, so only past 100 A (the starter) is smaller
            float l=BAT_X[k],rr=BAT_X[k+1];line(c,l,406,l,458,1,EDGE);
            fit(c,batLabel(k),l+10,418,13,MUTED,rr-l-16,Paint.Align.LEFT,false);
            float u=k==2?21:16;number(c,batText(k),rr-7-u,451,18,rr-l-14-u,WHITE);
            fit(c,PitRenderer.BAT_U[k],rr-5-u,451,13,ICE,u,Paint.Align.LEFT,true);}
    }
    // ---- the battery sensor (12-30): the overview's signals, names and mark (PitRenderer.batteryCard) ----
    private static final float[] BAT_X={572,640,724,787};
    /** Heard since the start; a car without the sensor keeps the voltage alone. */
    private boolean battery(){return FloatPanel.now(FloatPanel.BAT4,s)==FloatPanel.BAT4;}
    private String batLabel(int k){return k==0&&v(Telemetry.BAT_REF)>0?t("충전율 참고"):PitRenderer.batName(k);}
    private String batText(int k){return Tiles.text(PitRenderer.BAT[k],v(PitRenderer.BAT[k]));}
    private void batMark(Canvas c,float cx,float b,float h){float a=v(Telemetry.BAT_CURRENT);if(!Float.isNaN(a)&&a!=0)BatteryMark.draw(c,p,cx,b,h,a>0,col(a>0?BLUE:WHITE));}
}
