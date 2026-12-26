package com.i30pd.seconddisplay;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import com.veloster.vehicle.NumText;
import com.veloster.vehicle.Peaks;
import com.veloster.vehicle.PitRenderer;
import com.veloster.vehicle.SpareCell;
import com.veloster.vehicle.Telemetry;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** 칸 배치's tile (Board.free; both sets draw with this): the dashboard's cell, the name and unit, the value as a number, bar,
 *  graph, gauge or gear, and this drive's peak (최고값, owner 12-23: "▲ 118" in yellow, 전체 조망's figure: Peaks). The peak never
 *  makes the value smaller: it goes where the tile has room, else smaller itself (LEAST at least: "265" of torque where "51" PS
 *  went in at full size, owner 12-25), and a tile without room for that has none. No View: host-tested
 *  (TilePeakTest). */
public final class TileDraw {
    private static final int PANEL=PitRenderer.PANEL,LINE=PitRenderer.LINE,TRACK=com.veloster.vehicle.RaceRenderer.TRACK,
        BLUE=PitRenderer.BLUE,WHITE=PitRenderer.WHITE,MUTED=PitRenderer.MUTED,AMBER=PitRenderer.AMBER;
    /** 최고값's yellow, as 전체 조망's (PitRenderer.PEAK). */
    static final int PEAK=0xffffd23f;
    private static int T(int c){return com.veloster.vehicle.Look.map(c);}
    private static int D(){return com.veloster.vehicle.Theme.current().danger;}
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF q=new RectF(),ov=new RectF();private final Path path=new Path();
    private final long[] gt=new long[Trace.N];private final float[] gv=new float[Trace.N];
    /** The smallest a peak gets, dp. */
    private static final float LEAST=7;
    /** px a dp (Board: a "shot" draws at another density). */
    public float dp=1;

    /** The signal whose peak a tile shows, -1 for none: 전체 조망's list (Peaks) and power and torque (Telemetry.Peak). */
    public static int peakOf(int idx){int s=Telemetry.pick(idx);return s>=0&&(Peaks.has(s)||Telemetry.peak(s)!=null)?s:-1;}
    private final float[] pkV=new float[Telemetry.LABELS.length];private final String[] pkS=new String[pkV.length];private int pkUnit;
    /** "▲ 118" in the tile's own digits (a boost of 1.23, not 전체 조망's +1.23); null for none yet. Made again only when it changes. */
    private String peak(int s){
        float v=Peaks.value(s);if(Float.isNaN(v))return null;
        if(pkUnit!=Telemetry.torqueUnit){pkUnit=Telemetry.torqueUnit;java.util.Arrays.fill(pkS,null);}
        if(pkS[s]==null||pkV[s]!=v){pkV[s]=v;pkS[s]="▲ "+text(s,v);}
        return pkS[s];
    }
    /** The width of text at the paint's size now, the wider of the value and the peak's own digits: a place that takes both
     *  does not come and go as the value's digits do. */
    private float wide(String txt,String pk){float w=NumText.width(txt,p);return pk==null?w:Math.max(w,NumText.width(pk.substring(2),p));}
    private void peakText(Canvas c,String pk,float x,float y,float size,Paint.Align al,boolean fresh){
        if(pk==null)return;p.setTypeface(Typeface.DEFAULT);p.setTextSize(size);p.setColor(fresh?PEAK:T(MUTED));p.setTextAlign(al);NumText.draw(c,pk,x,y,p);}
    /** The peak's size in w px: size, or as much smaller as it takes. */
    private float fitPeak(String pk,float size,float w){if(pk==null||w<=0)return 0;float k=peakWidth(pk,size);return k<=w?size:size*w/k*.99f;}
    private float peakWidth(String pk,float size){if(pk==null)return 0;Typeface f=p.getTypeface();float z=p.getTextSize();p.setTypeface(Typeface.DEFAULT);p.setTextSize(size);float w=NumText.width(pk,p);p.setTypeface(f);p.setTextSize(z);return w;}

    /** One tile in rect b: the dashboard's cell (the theme's shape, PANEL, LINE edge; a warning edges it in the danger colour,
     *  under its low mark in amber), the name and unit MUTED, the number bold at fixed digit width (NumText), bars and the
     *  graph in the accent, amber near the top, the danger colour over the mark. shift: the shift lamp is on for this tile.
     *  peaks: 최고값 on. marks: 모드별 색 on and the car's drive mode known (the accent is the mode's). rings: 계속 경고음 sounds for this tile: its face
     *  blinks in the danger colour, name and value white on it. */
    public void draw(Canvas c,Pages.Tile t,RectF b,Map<String,Double> v,boolean fresh,boolean shift,Trace tr,boolean peaks,boolean marks,boolean rings,long now){
        Double d=t.kind==Pages.GEAR?null:v.get(t.key);int warn=t.warn(d),wc=warn>0?D():T(AMBER),dc=D();
        c.save();c.scale(dp,dp);SpareCell.panel(c,p,path,q,b.left/dp,b.top/dp,b.right/dp,b.bottom/dp,T(PANEL),warn!=0?wc:T(LINE),warn!=0?2:1);c.restore();
        if(rings){int wash=now%TileAlarm.GAP<TileAlarm.GAP/2?0xa0000000:0x50000000;c.save();c.scale(dp,dp);SpareCell.panel(c,p,path,q,b.left/dp,b.top/dp,b.right/dp,b.bottom/dp,wash|D()&0xffffff,D(),4);c.restore();wc=dc=T(WHITE);warn=1;}
        if(marks&&warn==0){p.setStyle(Paint.Style.FILL);p.setColor(T(BLUE));float m=14*dp;q.set(b.left+m,b.top,b.right-m,b.top+3*dp);c.drawRoundRect(q,1.5f*dp,1.5f*dp,p);}   // 모드별 색상: on the top edge, clear of the name; a tile over its limit has only its warning colour
        int idx=index(t.key),ps=peaks&&t.kind!=Pages.GEAR?peakOf(idx):-1;String unit=t.kind==Pages.GEAR||idx<0?"":Telemetry.UNITS[idx],pk=ps<0?null:peak(ps);
        float lab=Math.min(Math.min(b.height()*0.3f,18*dp),b.height()/2.4f),pad=8*dp,pz=lab*0.78f;   // pz: the peak's size
        if(pk==null)ps=-1;else{float pw=peakWidth(pk,pz),in=b.width()-2*pad;if(pw>in)pz*=in/pw;}   // a tile narrower than its figure (엔진 회전수 on one cell)
        if(pz<LEAST*dp){ps=-1;pk=null;}   // too small to read
        String txt=t.kind==Pages.GEAR?gear(v):d==null?"—":text(idx,d);
        p.setTypeface(Typeface.DEFAULT);p.setTextSize(lab);
        String name=com.veloster.i18n.UiText.t(t.title());float nm=p.measureText(name),full=b.width()-2*pad;
        boolean down=t.kind==Pages.NUM&&!unit.isEmpty()&&nm+p.measureText(unit)+4*dp>full;   // a narrow number tile: its unit goes after the value, the name keeps the line
        if(!down){p.setColor(warn!=0?wc:T(MUTED));p.setTextAlign(Paint.Align.RIGHT);c.drawText(unit,b.right-pad,b.top+lab*1.2f,p);}
        float nroom=down?full:full-p.measureText(unit)-4*dp;
        if(t.kind==Pages.BAR){p.setTypeface(val());p.setTextSize(lab*1.15f);nroom-=NumText.width(txt,p)+6*dp;p.setTypeface(Typeface.DEFAULT);p.setTextSize(lab);}   // the bar's value is on this line too
        if(nm>nroom&&t.name.isEmpty()&&idx>=Telemetry.TIRE_TEMP_FL&&idx<=Telemetry.TIRE_TEMP_RR){String s=t.key.substring(0,1)+t.key.charAt(2);   // 앞왼 온도, or 앞왼: cut, the four read much the same
            name=com.veloster.i18n.UiText.t(s+" 온도");nm=p.measureText(name);if(nm*0.75f>nroom){name=com.veloster.i18n.UiText.t(s);nm=p.measureText(name);}}
        if(nm>nroom&&nroom>0)p.setTextSize(Math.max(lab*0.75f,lab*nroom/nm));   // a narrow tile shrinks its name a little before cutting it
        name=ellipsize(name,nroom+2*dp);if(t.kind==Pages.BAR&&p.measureText(name)>nroom+4*dp)name="";   // no room for one letter beside "-50.5 A": the value alone
        float nameEnd=b.left+pad+p.measureText(name);
        p.setColor(warn!=0?wc:T(MUTED));p.setTextAlign(Paint.Align.LEFT);c.drawText(name,b.left+pad,b.top+lab*1.2f,p);p.setTextSize(lab);
        float hr=b.right-pad-(down||unit.isEmpty()?0:p.measureText(unit)+8*dp);float hz=fitPeak(pk,pz,hr-nameEnd-8*dp),least=LEAST*dp;boolean head=ps>=0&&hz>=pz,small=ps>=0&&hz>=least;   // the title line's free middle: where a peak goes when the value leaves it no other place; small: at hz
        if(idx==Telemetry.GRADE&&d!=null&&t.kind!=Pages.BAR&&nameEnd+14*dp+lab*1.2f<=hr)com.veloster.vehicle.GradeMark.draw(c,p,hr,b.top+lab*1.15f,lab*1.2f,d.floatValue(),fresh?T(BLUE):T(MUTED));   // 경사: its mark, where a peak would be
        int fg=!fresh?T(MUTED):warn!=0?wc:T(WHITE);
        if(t.kind>=Pages.RING){   // 원형 · 반원 게이지, 세로 막대 (owner 12-11)
            double[] sc=t.scale();float f=d==null?0:(float)Math.max(0,Math.min(1,(d-sc[0])/(sc[1]-sc[0])));
            int fc=!fresh?T(MUTED):shift||warn>0?dc:warn<0||f>0.85f?T(AMBER):T(BLUE);
            float top=b.top+lab*1.6f,bot=b.bottom-pad*0.6f,w=b.width()-2*pad,h=bot-top;p.setTypeface(val());p.setTextAlign(Paint.Align.CENTER);
            if(t.kind==Pages.VBAR){float tw=Math.max(6*dp,Math.min(16*dp,b.width()*0.14f)),x1=b.right-pad-tw,cx=(b.left+pad+x1-6*dp)/2,vw=x1-6*dp-b.left-pad;
                p.setColor(T(TRACK));c.drawRect(x1,top,b.right-pad,bot,p);p.setColor(fc);if(f>0)c.drawRect(x1,bot-(bot-top)*f,b.right-pad,bot,p);
                float z=fit(txt,vw,h),y=top+h/2,tall=z*0.72f+pz*1.1f;boolean room=ps>=0&&tall<=h&&peakWidth(pk,pz)<=vw;float vz=pz;
                if(!room&&!head&&ps>=0){vz=Math.min(fitPeak(pk,pz,vw),(h-z*0.72f)/1.1f);room=vz>=least&&vz>=hz;tall=z*0.72f+vz*1.1f;}
                if(room)y=top+(h-tall)/2+z*0.36f;   // the value and its peak in the middle together
                p.setColor(fg);NumText.draw(c,txt,cx,y+z*0.36f,p);
                if(room)peakText(c,pk,cx,y+z*0.36f+vz*1.06f,vz,Paint.Align.CENTER,fresh);else if(small)peakText(c,pk,hr,b.top+lab*1.2f,hz,Paint.Align.RIGHT,fresh);}
            else{boolean ring=t.kind==Pages.RING;float tall=ring?1.5f:1f,sw=Math.max(3*dp,Math.min(12*dp,Math.min(w,h)*0.09f)),rad=Math.max(4*dp,Math.min(w/2-sw/2,(h-sw)/tall));
                float cx=b.centerX(),slack=Math.max(0,(h-sw-rad*tall)/2),cy=top+sw/2+rad+slack,from=ring?150:180,sweep=ring?240:180;
                float z=fit(txt,rad*(ring?1.45f:1.5f),rad*(ring?0.8f:0.62f)),mid=ring?0:-rad*0.32f,in=rad-sw/2-2*dp;
                // under the value: in the ring's opening, or in the half ring's foot (moved up into its slack for it); else in the free corner beside it
                float rz=Math.min(pz,rad*0.34f),py=mid+z*0.36f+rz*1.06f;boolean room=ps>=0&&rz>=least&&inside(pk,rz,py,ring,rad,sw,in);
                float sz=ps<0?0:fitPeak(pk,pz,b.right-pad-cx-rad-sw/2-6*dp);boolean out=sz>=pz||head;   // it fits whole outside the ring
                if(ps>=0&&!room&&!out)for(float s=rz*0.94f;s>=least&&!room;s*=0.94f){float at=mid+z*0.36f+s*1.06f;if(inside(pk,s,at,ring,rad,sw,in)){room=true;rz=s;py=at;}}
                if(room&&cy+py>b.bottom-pad*0.4f){float up=cy+py-(b.bottom-pad*0.4f);if(up<=slack)cy-=up;else room=false;}
                boolean side=!room&&sz>=pz&&ps>=0;
                float bz=Math.min(pz,2*slack/1.2f);boolean below=ps>=0&&!room&&!side&&!head&&bz>=least&&bz>=hz;if(below)cy=top+sw/2+rad;else side|=!room&&!head&&ps>=0&&sz>=least&&sz>=hz;   // a tall, narrow tile: under the ring, which moves up for it
                ov.set(cx-rad,cy-rad,cx+rad,cy+rad);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(sw);
                p.setColor(T(TRACK));c.drawArc(ov,from,sweep,false,p);if(f>0){p.setColor(fc);c.drawArc(ov,from,sweep*f,false,p);}p.setStyle(Paint.Style.FILL);
                p.setColor(fg);NumText.draw(c,txt,cx,cy+mid+z*0.36f,p);
                if(room)peakText(c,pk,cx,cy+py,rz,Paint.Align.CENTER,fresh);else if(side)peakText(c,pk,b.right-pad,b.bottom-pad*0.8f,sz,Paint.Align.RIGHT,fresh);
                else if(below)peakText(c,pk,cx,cy+(ring?rad*0.5f:0)+sw/2+bz*1.1f,bz,Paint.Align.CENTER,fresh);
                else if(small)peakText(c,pk,hr,b.top+lab*1.2f,hz,Paint.Align.RIGHT,fresh);}
            p.setTypeface(Typeface.DEFAULT);return;
        }
        if(t.kind==Pages.BAR){
            float ty=b.top+lab*1.2f,uw=unit.isEmpty()?0:p.measureText(unit)+6*dp;p.setTypeface(val());p.setColor(fg);p.setTextSize(lab*1.15f);p.setTextAlign(Paint.Align.RIGHT);
            float vl=b.right-pad-uw-wide(txt,pk);NumText.draw(c,txt,b.right-pad-uw,ty,p);p.setTypeface(Typeface.DEFAULT);
            double[] sc=t.scale();float f=d==null?0:(float)Math.max(0,Math.min(1,(d-sc[0])/(sc[1]-sc[0])));
            float bt=Math.max(ty+lab*0.4f,b.top+lab*1.6f),bb=b.bottom-pad*0.8f;if(bb-bt<4*dp)bt=bb-4*dp;
            if(ps>=0){
                if(bb-bt-pz*1.25f>=Math.max(12*dp,lab)){peakText(c,pk,b.right-pad,bt+pz*0.8f,pz,Paint.Align.RIGHT,fresh);bt+=pz*1.25f;}   // a tall bar: a line of its own under the value
                else{float tz=fitPeak(pk,pz,vl-16*dp-nameEnd),lz=Math.min(pz,(bb-bt-12*dp)/1.25f);   // a low one: on the title's line when free, else smaller, there or over a thinner bar
                    if(tz>=pz||tz>=least&&tz>=lz)peakText(c,pk,vl-8*dp,ty,tz,Paint.Align.RIGHT,fresh);else if(lz>=least){peakText(c,pk,b.right-pad,bt+lz*0.8f,lz,Paint.Align.RIGHT,fresh);bt+=lz*1.25f;}}}
            p.setColor(T(TRACK));c.drawRect(b.left+pad,bt,b.right-pad,bb,p);   // the dashboard's bars: square, on the track colour
            p.setColor(!fresh?T(MUTED):shift||warn>0?dc:warn<0||f>0.85f?T(AMBER):T(BLUE));
            if(f>0)c.drawRect(b.left+pad,bt,b.left+pad+(b.width()-2*pad)*f,bb,p);
            return;
        }
        if(t.kind==Pages.GRAPH){
            int n=tr==null?0:tr.copy(now,gt,gv);
            p.setTypeface(val());p.setColor(fg);p.setTextSize(lab*1.6f);p.setTextAlign(Paint.Align.RIGHT);
            float vl=b.right-pad-wide(txt,pk),vy=b.top+lab*1.2f+lab*1.8f;NumText.draw(c,txt,b.right-pad,vy,p);p.setTypeface(Typeface.DEFAULT);
            float gl=b.left+pad,gr=b.right-pad,gtop=b.top+lab*3.4f,gb=b.bottom-pad;boolean low=gb-gtop<8*dp;if(low)gtop=gb-8*dp;
            float gz=low?0:fitPeak(pk,pz,vl-8*dp-gl);
            if(ps>=0&&gz>=pz)peakText(c,pk,gl,vy,pz,Paint.Align.LEFT,fresh);else if(head)peakText(c,pk,hr,b.top+lab*1.2f,pz,Paint.Align.RIGHT,fresh);   // the value's line, at its left
            else if(ps>=0&&gb-gtop-pz*1.25f>=24*dp){peakText(c,pk,b.right-pad,gtop+pz*0.6f,pz,Paint.Align.RIGHT,fresh);gtop+=pz*1.25f;}   // a tall, narrow one: a line of its own under the value
            else if(ps>=0&&gz>=least&&gz>=hz)peakText(c,pk,gl,vy,gz,Paint.Align.LEFT,fresh);else if(small)peakText(c,pk,hr,b.top+lab*1.2f,hz,Paint.Align.RIGHT,fresh);
            double lo=t.min,hi=t.max;
            if(Double.isNaN(lo)||Double.isNaN(hi)){double mn=Double.MAX_VALUE,mx=-Double.MAX_VALUE;for(int i=0;i<n;i++)if(!Float.isNaN(gv[i])){mn=Math.min(mn,gv[i]);mx=Math.max(mx,gv[i]);}
                double[] us=Pages.range(t.key);if(mn>mx){mn=us[0];mx=us[1];}double pd=Math.max((mx-mn)*0.1,(us[1]-us[0])*0.02);/* a flat line still gets a readable scale */if(Double.isNaN(lo))lo=mn-pd;if(Double.isNaN(hi))hi=mx+pd;}
            p.setColor(T(LINE));p.setStrokeWidth(1);c.drawLine(gl,gb,gr,gb,p);c.drawLine(gl,gtop,gr,gtop,p);
            p.setTextSize(lab*0.7f);p.setColor(T(MUTED));p.setTextAlign(Paint.Align.LEFT);NumText.draw(c,fmt(hi),gl+2*dp,gtop+lab*0.75f,p);NumText.draw(c,fmt(lo),gl+2*dp,gb-3*dp,p);
            p.setTextAlign(Paint.Align.RIGHT);c.drawText(com.veloster.vehicle.PhoneText.tr("60초"),gr,gb-3*dp,p);
            if(!Double.isNaN(t.hi)&&t.hi>lo&&t.hi<hi){p.setColor(0x80000000|D()&0xffffff);float y=(float)(gb-(t.hi-lo)/(hi-lo)*(gb-gtop));c.drawLine(gl,y,gr,y,p);}
            path.reset();boolean pen=false;
            for(int i=0;i<n;i++){if(Float.isNaN(gv[i])){pen=false;continue;}
                float x=gr-(now-gt[i])*(gr-gl)/Trace.SPAN_MS,y=(float)(gb-(gv[i]-lo)/(hi-lo)*(gb-gtop));y=Math.max(gtop,Math.min(gb,y));
                if(pen)path.lineTo(x,y);else path.moveTo(x,y);pen=true;}
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f*dp);p.setColor(!fresh?T(MUTED):warn>0?dc:T(BLUE));c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
            return;
        }
        String more=down&&d!=null?unit:"";txt+=more;
        p.setTypeface(val());p.setTextAlign(Paint.Align.CENTER);p.setColor(t.kind==Pages.GEAR&&fresh?T(BLUE):fg);
        float room=b.height()-lab*1.6f-pad,size=Math.max(8,Math.min(Math.min(room*0.9f,(b.width()-2*pad)/Math.max(0.6f,NumText.width(txt,p)/Math.max(1,p.getTextSize()))),180*dp));
        p.setTextSize(size);float y=b.bottom-pad*0.6f-(room-size)/2-size*0.1f,py=b.bottom-pad*0.75f,desc=more.indexOf('p')>=0||more.indexOf('g')>=0?size*0.22f:0,up=py-pz*1.1f-desc;   // "rpm", "kgf·m" after the value hang below its line
        boolean under=ps>=0&&up-size*0.72f>=b.top+lab*1.5f;float vr=b.centerX()+wide(txt,pk==null?null:pk+more)/2;
        float uz=pz,bz=fitPeak(pk,pz,b.right-pad-vr-6*dp);boolean beside=ps>=0&&!under&&bz>=pz;
        if(ps>=0&&!under&&!beside&&!head){uz=Math.min(pz,(py-desc-size*0.72f-b.top-lab*1.5f)/1.1f);   // nowhere at its size: smaller, beside the value first (it stays level with the next tile's)
            beside=bz>=least;if(!beside&&uz>=least&&uz>=hz){under=true;up=py-uz*1.1f-desc;}}
        if(under)y=Math.min(y,up);   // the value makes room by moving up, never by getting smaller
        NumText.draw(c,txt,b.centerX(),y,p);
        if(under)peakText(c,pk,b.centerX(),py,uz,Paint.Align.CENTER,fresh);
        else if(beside)peakText(c,pk,b.right-pad,y,bz,Paint.Align.RIGHT,fresh);   // a low, wide tile: beside the value
        else if(small)peakText(c,pk,hr,b.top+lab*1.2f,hz,Paint.Align.RIGHT,fresh);
        p.setTypeface(Typeface.DEFAULT);
    }
    /** A tile's number: B's thin digits (Roboto Light, as the car's cards), else bold. */
    private static Typeface val(){return SpareCell.light();}
    /** The size txt takes in w x h (set in the paint), at most as large as fits. */
    private float fit(String txt,float w,float h){
        float size=Math.min(h*1.3f,180*dp);p.setTextSize(Math.max(8,size));float tw=NumText.width(txt,p);if(tw>w&&w>0)p.setTextSize(Math.max(8,size*w/tw));
        return p.getTextSize();
    }
    /** Whether the peak at size s and baseline py (from the centre) is inside the ring's opening, or the half ring's foot. */
    private boolean inside(String pk,float s,float py,boolean ring,float rad,float sw,float in){
        return peakWidth(pk,s)<=2*(ring&&py-s*0.8f>rad*0.5f+sw/2?in:ring?(float)Math.sqrt(Math.max(0,in*in-Math.pow(Math.min(py,rad*0.5f+sw/2),2))):in);}
    private String ellipsize(String s,float room){if(room<=0)return "";if(p.measureText(s)<=room)return s;while(s.length()>1&&p.measureText(s+"…")>room)s=s.substring(0,s.length()-1);return s+"…";}
    private static final Map<String,Integer> IDX=new HashMap<String,Integer>();
    static{for(int i=0;i<Telemetry.LABELS.length;i++)IDX.put(Telemetry.LABELS[i],i);}
    public static int index(String key){Integer i=IDX.get(key);return i==null?-1:i;}
    /** The dashboard's own text for state values (gear, TCS ON/OFF, ...), else the number. */
    public static String text(int idx,double v){
        if(idx>=0){String s=Telemetry.label(idx,(float)v);if(s!=null)return s;
            if(idx==Telemetry.GRADE||idx==Telemetry.BAT_CURRENT||idx==Telemetry.ODOMETER)return com.veloster.vehicle.Tiles.text(idx,(float)v);   // signed, as on the car
            if(idx==Telemetry.TORQUE)return fmt0(Telemetry.torqueFormat(),v);   // power and torque whole (0.13 PS on the owner's phone, 12-23); kgf·m keeps one decimal, as on the car
            String u=Telemetry.UNITS[idx];if(idx==Telemetry.POWER||u.equals("rpm")||u.equals("km/h")||u.equals("%")||u.equals("km")||u.equals("°C"))return fmt0("%.0f",v);}
        return fmt(v);
    }
    /** EMS gear 1..7 when driving, else the lever (P R N D M), as the dashboard shows it. */
    static String gear(Map<String,Double> v){
        Double g=v.get(Telemetry.LABELS[8]),l=v.get(Telemetry.LABELS[Telemetry.GEAR_SELECTOR]);
        if(g!=null&&g>=1&&g<=7)return String.valueOf(Math.round(g));
        if(l!=null){String s=Telemetry.selectorLabel((int)Math.round(l));if(s!=null&&!s.equals("—"))return s;}
        return g!=null?Telemetry.gearLabel((int)Math.round(g)):"—";
    }
    private static String fmt0(String f,double v){return unsigned(String.format(Locale.US,f,v));}
    static String fmt(double v){double x=Math.abs(v);return unsigned(String.format(Locale.US,x>=100?"%.0f":x>=10?"%.1f":"%.2f",v));}
    private static String unsigned(String s){return s.matches("-0[.0]*")?s.substring(1):s;}
}
