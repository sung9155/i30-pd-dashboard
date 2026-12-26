package com.i30pd.seconddisplay;

import static com.i30pd.seconddisplay.Pile.across;
import static com.i30pd.seconddisplay.Pile.down;

import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.Theme;
import java.util.List;

/** The phone's own arrangements of a car screen (owner 12-24: the layout larger first, then re-arranged, a value card last): its
 *  pieces piled for the phone's shape (Pile), and for a screen whose graph or window can simply be drawn wider or taller, how much
 *  (ex, ey: PitRenderer.room). Of a screen's piles and its placement in Pages, the one that covers most of the phone shows. */
final class Shapes {
    final Pile pile;
    /** Car px the screen is drawn wider and taller than the car's 800 x 480. */
    final float ex,ey;
    /** Page px left free at the bottom for the look dots; none where the car's whole page is drawn wider, it keeps their place itself. */
    final float foot;
    /** The car's page is in it whole, as the car draws it: nothing to leave out of it or to cut round. */
    final boolean page;
    private Shapes(Pile p,float x,float y,float f){pile=p;ex=x;ey=y;foot=f;boolean all=false;for(float[] o:p.place(800,480))all|=o[2]==800&&o[3]==428;page=all&&x==0&&y==0;}

    private static int lastS,lastSub;private static float lastW,lastH,lastD;private static Shapes last;
    /** The arrangement of page pg on a w x h px area, d px to a dp; null: Pages' own placement covers as much. */
    static Shapes of(Pages.Page pg,float w,float h,float d,int sub){
        if(pg.type!=Pages.DASH||w<=0||h<=0)return null;
        if(pg.screen!=lastS||sub!=lastSub||w!=lastW||h!=lastH||d!=lastD){last=find(pg,w,h,d,sub);lastS=pg.screen;lastSub=sub;lastW=w;lastH=h;lastD=d;}
        return last;
    }
    /** Car px arrangement i draws its screen wider and taller, set by pile() (its flexible part: e, taller upright, else wider). */
    private static float rx,ry;
    /** The page's width over its height while its arrangement is sought. */
    private static float as;
    /** Drawn for any shape (MaintLayout, CarAudioPhone): no room is left under it. */
    private static boolean shaped(int s){return s==ClusterPicker.MAINT||s==ClusterPicker.CARAUDIO;}
    private static Pile pile(Pages.Page pg,int sub,boolean port,int i,float e){
        if(!port&&as<SQUARE&&!shaped(pg.screen)){rx=ry=0;return i>0?null:tablet(pg.screen,sub,e);}
        rx=port?0:e;ry=port?e:0;return pile(pg.screen,sub,port,i,e);}
    /** Lying down, a screen squarer than this (a 4:3 or 3:2 tablet) has room under the car's page, which is as wide as it already. */
    private static final float SQUARE=1.6f;
    /** There: two of the page's own signals over the last 30 s, side by side, instead of value cards that have nothing to do with it. null: a page with
     *  cells of its own look (Pages) or that fills the screen; 야간 stays small and dark. */
    private static Pile tablet(int s,int sub,float e){
        Pile page=down(new float[]{0,52,800,428});int a=0,b=7;
        switch(s){
            case 17:return page;
            case 3:case 5:case 10:case 12:case 13:case 21:case 22:case 23:case 25:case 26:case 27:case 32:case 34:case 36:break;
            case 16:case 37:a=11;b=12;break;   // lateral and longitudinal G
            case 18:b=12;a=7;break;
            case 19:case 40:a=Telemetry.BOOST;b=1;break;
            case 20:a=9;b=Telemetry.BOOST;page=across(new float[]{12,62,390,250},down(new float[]{410,64,378,140},new float[]{410,205,378,260}));break;   // no well of keys
            case 24:a=Telemetry.FUEL_RATE;break;
            case 33:a=Telemetry.POWER;b=Telemetry.TORQUE;break;
            case 38:a=Telemetry.BOOST;b=0;break;
            case 39:if(sub>3)return null;a=9;b=Telemetry.BOOST;break;
            default:return null;}
        return down(page,across(strip(90+e,30,a),strip(90+e,30,b)));}
    /** The colour of a page with a palette of its own, for its graphs (TimeStack.ink); 0: the theme's. 80년대 and HUD follow the theme, as their pages do. */
    static int ink(int s,int sub){
        switch(s){
            case 12:return Theme.current().tint(0xff4ff3d3,0xff4ff3d3);
            case 13:return Theme.current().tint(0xff7dff8e,0xff7dff8e);
            case 19:return 0xff3ddc56;
            case 20:return 0xff5effc0;
            case 27:return 0xff19f0ff;
            case 32:return sub<RETRO.length?RETRO[sub]:0;
            case 39:return sub==0?0xff00f414:0;
            default:return 0;}}
    private static final int[] RETRO={0xff45ff8f,0xff3cf6c9,0xff5effb4,0xffff7b1c,0xff48ff98,0xff52ffa3,0xffffa31f,0xffd9ff3e,0xff4ff3d3};
    private static Shapes find(Pages.Page pg,float w,float h,float d,int sub){
        boolean port=h>w;as=w/h;if(!port&&as<800/428f&&as>=SQUARE&&!shaped(pg.screen))return null;   // about the car's shape: its page fills it
        float dots=Pages.dots(pg.screen)?Math.round(14*d):0;Shapes best=null;
        if(pile(pg,sub,port,0,0)==null)return null;
        // A new pile may cover a little less than the page's own placement; F1 upright more so, there its pedals' words are too small, and 카세트
        // lying down, there the well of the deck's keys stays empty (a phone has none), and 야간, dark round its figures instead of value cards.
        float most=score(Pages.plain(pg,w,port?h-dots:h,d,sub))/(w*h)-(port&&(pg.screen==3||pg.screen==13)||pg.screen==17?.1f:!port&&pg.screen==20?.14f:.02f);
        for(int i=0;;i++){Pile p=pile(pg,sub,port,i,0);if(p==null)return best;
            float foot=port||!p.one()&&as>=SQUARE?dots:0,b=h-foot,a0=Pile.aspect(p),a1=Pile.aspect(pile(pg,sub,port,i,400));
            if(a0!=a1){   // its flexible part drawn as large as fills the shape
                float e=0,lo=0,hi=1600;for(int n=0;n<30;n++){e=(lo+hi)/2;if(Pile.aspect(pile(pg,sub,port,i,e))<w/b==a1<a0)hi=e;else lo=e;}p=pile(pg,sub,port,i,e);}
            else p=pile(pg,sub,port,i,0);
            float x=rx,y=ry,c=score(p.place(w,b))/(w*h);if(c>most){most=c;best=new Shapes(p,x,y,foot);}}
    }
    /** px of the page its own pieces and time strips take, less the value cards that only fill room. */
    static float score(List<float[]> ps){float a=0;for(float[] o:ps)if(o[8]>0)a+=(o[0]>=0||Pages.strip(o)?1:-1)*o[6]*o[7];return a;}

    private static float[] strip(float h,int winSec,int... sig){return java.util.Arrays.copyOfRange(Pages.strips(Math.max(90*sig.length,h),winSec,sig),1,5);}
    private static Pile at(int i,Pile... p){return i<p.length?p[i]:null;}
    /** Arrangement i of screen s's look sub, upright or lying down, or null; e: car px its flexible part is larger. */
    private static Pile pile(int s,int sub,boolean port,int i,float e){
        switch(s){
            case 5:{   // 레이스
                final float[] lamps={8,54,784,29},lampsL={8,54,392,29},lampsR={400,54,392,29},bar={8,83,784,17},rpm={10,100,291,85},clutch={10,185,75,44},brake={86,185,215,44},
                    boost={10,229,291,88},cool={10,317,145,66},intake={156,317,145,66},thr={10,383,145,66},spark={156,383,145,66},gear={304,100,190,234},
                    g={304,334,190,115},speed={498,100,292,85},accel={498,185,292,44},tpms={498,229,292,88},steer={498,317,292,132},line={8,449,784,29},
                    lineL={8,449,392,29},lineR={400,449,392,29};
                if(port)return at(i,down(lampsL,lampsR,bar,across(gear,down(boost,tpms,steer)),rpm,speed,across(g,down(across(clutch,brake),accel)),across(cool,intake,thr,spark),lineL,lineR),
                    down(lampsL,lampsR,bar,across(gear,down(steer,g)),rpm,speed,across(down(cool,intake,thr,spark),down(across(clutch,brake),accel,boost,tpms)),lineL,lineR));
                return at(i,down(lamps,bar,across(down(rpm,across(clutch,brake),tpms,boost),down(cool,intake,thr,spark),down(gear,g),down(speed,accel,steer)),line));}
            case 8:switch(sub){   // 클래식
                case 0:{
                    final float[] lamps={8,54,784,21},lampA={10,54,392,18},lampB={400,54,392,18},bar={8,73,784,55},centre={288,136,228,252},cool={10,133,125,127},intake={139,133,125,127},boost={10,261,125,127},
                        accel={139,261,125,127},tpms={536,133,125,127},amb={665,133,125,127},fuel={536,261,125,127},clu={665,261,125,127},infoL={8,391,392,40},
                        infoR={400,391,392,40},lamps2L={8,432,392,43},lamps2R={400,432,392,43};
                    if(port)return at(i,down(lampA,lampB,bar,across(centre,down(cool,intake,boost,accel)),across(tpms,amb,fuel,clu),infoL,infoR,lamps2L,lamps2R),
                        down(lampA,lampB,bar,centre,across(cool,intake,tpms,amb),across(boost,accel,fuel,clu),infoL,infoR,lamps2L,lamps2R));
                    return at(i,down(lamps,bar,across(down(across(cool,intake,boost,accel),infoL,infoR,lamps2L,lamps2R),centre,down(across(tpms,amb),across(fuel,clu)))));}
                case 1:{
                    final float[] lamps={8,54,784,24},lampA={10,54,392,24},lampB={400,54,392,24},temp={14,86,244,44},mode={298,82,204,44},fuelbar={508,86,256,44},centre={271,134,258,256},cool={10,133,125,127},
                        intake={139,133,125,127},boost={10,261,125,127},accel={139,261,125,127},tpms={536,133,125,127},amb={665,133,125,127},fuel={536,261,125,127},
                        clu={665,261,125,127},infoL={8,391,392,40},infoR={400,391,392,40},lamps2L={8,432,392,43},lamps2R={400,432,392,43};
                    if(port)return at(i,down(lampA,lampB,across(temp,mode,fuelbar),across(centre,down(cool,intake,boost,accel)),across(tpms,amb,fuel,clu),infoL,infoR,lamps2L,lamps2R),
                        down(lampA,lampB,across(temp,mode,fuelbar),centre,across(cool,intake,tpms,amb),across(boost,accel,fuel,clu),infoL,infoR,lamps2L,lamps2R));
                    return at(i,down(lamps,across(temp,mode,fuelbar),across(down(across(cool,intake,boost,accel),infoL,infoR,lamps2L,lamps2R),centre,down(across(tpms,amb),across(fuel,clu)))));}
                case 4:{
                    final float[] lamps={8,54,784,24},lampA={10,54,392,24},lampB={400,54,392,24},temp={14,86,244,34},mode={326,86,146,34},fuelbar={540,86,244,34},centre={271,134,258,256},cool={10,133,125,127},
                        intake={139,133,125,127},boost={10,261,125,127},accel={139,261,125,127},tpms={536,133,125,127},amb={665,133,125,127},fuel={536,261,125,127},
                        clu={665,261,125,127},infoL={8,391,392,40},infoR={400,391,392,40},lamps2L={8,432,392,43},lamps2R={400,432,392,43};
                    if(port)return at(i,down(lampA,lampB,across(temp,mode,fuelbar),across(centre,down(cool,intake,boost,accel)),across(tpms,amb,fuel,clu),infoL,infoR,lamps2L,lamps2R),
                        down(lampA,lampB,across(temp,mode,fuelbar),centre,across(cool,intake,tpms,amb),across(boost,accel,fuel,clu),infoL,infoR,lamps2L,lamps2R));
                    return at(i,down(lamps,across(temp,mode,fuelbar),across(down(across(cool,intake,boost,accel),infoL,infoR,lamps2L,lamps2R),centre,down(across(tpms,amb),across(fuel,clu)))));}
                case 3:{
                    final float[] lamps={8,54,784,21},lampA={10,54,392,18},lampB={400,54,392,18},bar={4,73,792,48},centre={278,134,244,256},cool={10,133,125,127},intake={139,133,125,127},boost={10,261,125,127},
                        accel={139,261,125,127},tpms={536,133,125,127},amb={665,133,125,127},fuel={536,261,125,127},clu={665,261,125,127},infoL={8,391,392,40},
                        infoR={400,391,392,40},lamps2L={8,432,392,43},lamps2R={400,432,392,43};
                    if(port)return at(i,down(lampA,lampB,bar,across(centre,down(cool,intake,boost,accel)),across(tpms,amb,fuel,clu),infoL,infoR,lamps2L,lamps2R),
                        down(lampA,lampB,bar,centre,across(cool,intake,tpms,amb),across(boost,accel,fuel,clu),infoL,infoR,lamps2L,lamps2R));
                    return at(i,down(lamps,bar,across(down(across(cool,intake,boost,accel),infoL,infoR,lamps2L,lamps2R),centre,down(across(tpms,amb),across(fuel,clu)))));}
                default:return null;}
            case 9:{   // 레트로
                final float[] bar={8,53,784,40},boost={10,93,252,282},centre={328,102,144,268},tpms={538,93,252,282},c0={10,377,193,98},c1={205,377,193,98},c2={400,377,193,98},
                    c3={596,377,193,98};
                if(port)return at(i,down(bar,across(centre,down(c0,c1,c2,c3)),across(boost,tpms)));
                return at(i,down(bar,across(boost,centre,down(c0,c1,c2,c3),tpms)));}
            case 10:{   // 랠리
                final float[] bar={8,54,784,44},speed={8,100,256,64},tyre={8,166,256,192},gear={266,98,268,260},boost={536,100,256,64},cool={536,166,256,192},mode={8,361,256,70},
                    rpm={266,361,132,70},range={401,361,132,70},pedal={536,361,256,70},lamps={8,433,784,42};
                if(as<2.15f)return null;
                return port?null:at(i,down(bar,across(down(across(speed,pedal),across(mode,boost),across(tyre,down(rpm,range),cool)),gear),lamps),
                    down(bar,across(down(speed,tyre,mode),down(rpm,range),gear,down(boost,cool,pedal)),lamps));}
            case 12:{   // 80년대
                final float[] sbar={20,78,760,74},speed={76,176,246,154},rpm={330,168,452,186},words={40,331,296,22},fuel={20,354,146,112},temp={170,354,145,112},
                    gear={318,354,100,112},boost={422,354,174,112},odo={600,354,180,112};
                if(port)return at(i,down(sbar,speed,words,rpm,across(down(gear,temp,fuel),down(boost,odo))));
                return at(i,down(sbar,across(down(speed,words),down(rpm,across(fuel,temp,boost)),down(gear,odo))));}
            case 13:{   // HUD
                final float[] speed={50,82,111,334},ltxt={161,108,98,90},hor={259,72,282,330},rtxt={541,108,102,112},rpm={637,82,112,334},yaw={252,404,296,64},odo={54,452,94,20},
                    clock={660,452,88,20};
                if(port)return at(i,down(across(speed,hor,rpm),across(ltxt,rtxt),yaw,across(odo,clock)),
                    down(across(hor).share(.72f),across(speed,down(ltxt,rtxt),rpm),yaw,across(odo,clock).share(.62f)));
                return at(i,down(across(speed,down(ltxt,odo),hor,down(rtxt,clock),rpm),across(yaw).share(.35f)));}
            case 19:{   // 엔진
                final float[] big={8,56,356,328},s1={366,56,176,152},s2={366,208,176,176},cells={8,386,540,90},txt={558,62,238,82},gs={558,290,238,86},lines={558,378,238,100};
                return port?null:at(i,across(down(across(big,down(s1,s2)),cells),down(txt,gs,lines).share(.7f)),
                    across(big,down(s1,s2),down(new float[]{8,386,106,90},new float[]{114.5f,386,106,90},new float[]{221,386,106,90},new float[]{327.5f,386,106,90},new float[]{434,386,106,90}),down(txt,gs,lines).share(.8f)));}
            case 22:{   // 서킷
                final float[] map={12,56,460,418},lap={480,60,312,78},delta={480,146,312,56},best={480,208,312,88},speed={480,304,312,64},info={480,370,312,76},
                    reset={676,446,116,30};
                if(port)return at(i,down(map,lap,across(delta,reset),across(info,best),speed),
                    down(map,lap,across(delta,reset),best,speed,info));
                return at(i,across(map,down(lap,delta,best,speed,new float[]{480,370,312,106})),
                    across(map,down(lap,across(delta,reset),across(info,new float[]{480,208,70,88},new float[]{682,208,110,88}),speed)));}
            case 23:switch(sub){   // 람다
                case 0:{
                    final float[] la={36,102,274,372},grid={330,58,140,90},arcs={332,150,138,118},a0={332,148,69,59},a1={401,148,69,59},a2={332,207,69,59},a3={401,207,69,59},
                        clu={334,272,134,58},last={350,332,100,50},rev={338,400,124,56},ra={474,102,306,372};
                    if(port)return at(i,down(across(la,down(a0,a1)),across(down(grid,last,clu,rev,across(a2,a3)),ra)));
                    return at(i,across(la,down(across(grid,last),arcs,across(clu,rev)),ra),
                        across(la,down(across(down(arcs,rev),down(grid,last)),clu),ra));}
                case 1:{
                    final float[] gears={16,80,48,392},lamps={80,192,122,186},dial={204,128,358,278},speed={616,112,150,86},last={616,230,150,68},rev={594,320,194,70},
                        clu={606,404,172,54};
                    if(port)return at(i,across(gears,down(dial,across(lamps,down(speed,last)),rev,clu)),
                        down(across(gears,down(speed,dial)),across(lamps,down(last,rev)),clu));
                    return at(i,across(gears,dial,down(across(lamps,down(speed,last,rev)),clu)),
                        across(gears,dial,down(across(lamps,down(speed,last)),across(rev,clu))));}
                case 2:{
                    final float[] bar={32,88,744,140},gears={28,244,428,58},rpm={76,310,128,68},gear={290,302,98,80},lamps={16,408,408,46},speed={552,216,176,106},
                        last={576,324,128,66},rev={506,408,268,70};
                    if(port)return at(i,down(bar,gears,across(gear,rpm),speed,lamps,across(last,rev)),
                        down(bar,gears,across(gear,rpm),speed,last,lamps,rev));
                    return at(i,down(bar,across(down(gears,across(rpm,last),lamps),gear,down(speed,rev))));}
                default:return null;}
            case 24:{   // 에코
                final float[] car={18,57,218,244},three={258,58,272,62},eco={258,126,272,140},pedal={258,268,272,34},cost={548,57,236,244},graph={16,306,768,168};
                if(port)return at(i,down(three,eco,pedal,across(car,cost),graph),
                    down(three,eco,pedal,across(car,cost),graph,strip(218,120,7,37)));
                return at(i,across(down(three,eco,pedal),down(across(car,cost),graph)));}
            case 25:switch(sub){   // RPM
                case 0:{
                    if(port&&as>.7f){rx=120;return at(i,down(new float[]{196,54,528,426+e}));}return at(i,down(port?new float[]{196,54,408,426+e}:new float[]{0,52,800+e,428}));}
                case 1:{
                    final float[] dial={22,60,384,340},tg={440,62,348,92},bl={440,176,348,82},in1={440,288,348,52},in2={440,372,348,52};
                    if(port)return at(i,down(dial,tg,bl,in1,in2));
                    return at(i,across(dial,down(tg,bl,in1,in2)));}
                case 2:{
                    final float[] bar={24,56,752,152},gear={24,244,282,182},tg={312,214,248,90},ped={572,218,208,112},bl={322,356,316,58},inL={17,425,382,50},inR={399,425,382,50},
                        i0={17,425,191,50},i1={208,425,191,50},i2={399,425,191,50},i3={590,425,191,50};
                    if(port)return at(i,down(bar,gear,across(tg,ped),bl,inL,inR),
                        down(bar,gear,across(tg,ped),bl,i0,i1,inR));
                    return at(i,down(bar,across(gear,down(i0,i1,i2,i3),down(across(tg,ped),bl))));}
                case 3:{
                    final float[] dial={202,76,372,312},tg={8,60,194,162},bl={10,232,190,62},spd={58,418,142,56},ped={608,66,172,138},in={604,206,184,264};
                    if(port)return at(i,down(across(dial).share(.7f).edged(),across(down(tg,bl),in),across(ped,spd)),
                        down(across(dial).edged(),across(down(tg,ped,bl),in),spd));
                    return at(i,across(down(tg,bl,spd),dial,down(ped,in)),
                        across(down(tg,across(bl,spd)),dial,down(ped,in)));}
                case 4:{
                    final float[] dial={24,72,376,376},tg={414,60,378,106},bl={414,166,378,102},in={414,268,378,204},d={30,76,364,364},t={417,63,372,100},b={417,169,372,96},
                        i1={417,271,372,79},i2={417,366,372,70},i3={417,452,372,17};
                    if(port)return at(i,down(across(d).share(.74f).edged(),across(t).share(.94f),across(b).share(.94f),down(i1,i2,i3).share(.94f)),
                        down(across(dial).edged(),tg,bl,in));
                    return at(i,across(dial,down(across(bl,tg),in)));}
                default:return null;}
            case 26:switch(sub){   // 아날로그
                case 4:{
                    if(port&&as>.7f){rx=120;return at(i,down(new float[]{194,52,532,428+e}));}return at(i,down(port?new float[]{194,52,412,428+e}:new float[]{0,52,800+e,428}));}
                case 0:{
                    final float[] speed={4,90,352,352},tach={444,90,352,352},boost={334,90,132,130},gear={354,228,92,78},cool={302,310,166,138},b={334,90,132,132},g={354,227,92,79},
                        c={334,310,132,132},h={300,392,36,79};
                    if(port)return at(i,down(tach,across(boost,gear,cool),across(speed).share(.6f)));
                    return at(i,across(speed,down(b,across(h,g),c),tach));}
                case 1:{
                    final float[] speed={12,98,336,336},tach={452,98,336,336},boost={340,100,120,112},gear={354,232,92,70},cool={300,320,164,132},b={344,100,112,88},g={357,237,86,61},
                        c={344,320,112,132},h={300,379,36,61};
                    if(port)return at(i,down(tach,across(boost,gear,cool),across(speed).share(.6f)));
                    return at(i,across(speed,down(b,across(h,g),c),tach));}
                case 2:{
                    final float[] speed={12,98,336,336},tach={452,98,336,336},boost={340,100,120,112},gear={354,232,92,70},cool={300,320,164,132};
                    return port?at(i,down(tach,across(boost,gear,cool),across(speed).share(.6f))):null;}
                case 3:{
                    final float[] speed={12,98,336,336},tach={452,98,336,336},boost={340,100,120,112},gear={354,232,92,70},cool={300,320,164,132},b={344,106,112,80},g={357,237,86,61},
                        c={344,324,112,128},h={300,379,36,61};
                    if(port)return at(i,down(tach,across(boost,gear,cool),across(speed).share(.6f)));
                    return at(i,across(speed,down(b,across(h,g),c),tach));}
                default:return null;}
            case 32:switch(sub){   // 레트로 9종
                case 0:{
                    final float[] strip={2,56,796,45},spd={14,119,382,331},rpm={405,119,382,331},ml={16,66,42,26},mr={740,66,42,26},m0={89,66,60,26},m1={227,66,60,26},
                        m2={365,66,60,26},m3={503,66,60,26},m4={641,66,60,26};
                    if(port&&as>.57f)return null;   // a 16:9 phone: no larger than now, its lamps narrower
                    if(port)return at(i,down(strip,spd,rpm),
                        down(across(m0,m1,m2),across(ml,m3,m4,mr),spd,rpm));
                    return at(i,across(spd,rpm,down(across(ml,mr),m0,m1,m2,m3,m4)));}
                case 1:{
                    final float[] lamps={144,62,512,46},L={105,131,294,294},R={401,131,294,294},a={1,75,146,146},b={1,334,146,146},c={653,75,146,146},d={653,334,146,146};
                    if(port)return at(i,down(lamps,across(L,down(across(a,c),across(b,d))),R));
                    return at(i,down(lamps,across(down(a,b),L,R,down(c,d))));}
                case 2:{
                    final float[] spd={293,61,216,118},temp={197,65,97,108},gear={507,65,97,108},plot={142,184,515,238},thr={27,185,117,216},bst={656,185,117,216},la={26,66,164,106},
                        lb={610,66,164,106};
                    if(port)return at(i,down(spd,across(thr,down(across(la,lb),across(temp,gear)),bst),plot),
                        down(spd,across(la,lb),across(thr,down(temp,gear),bst),plot));
                    return at(i,across(down(across(la,lb),plot),down(across(spd,bst),across(thr,temp,gear))));}
                case 3:{
                    final float[] mid={200,58,400,286},tq={200,347,400,122},kl={14,60,186,285},kr={600,60,186,285},lat={18,348,178,120},lon={604,348,178,120};
                    if(port)return at(i,down(mid,tq,across(kl,down(lat,lon),kr)));
                    return at(i,across(mid,down(across(kl,down(lat,lon),kr),tq)));}
                case 4:{
                    final float q=port?Math.min(40,e/6):0;final float[] main={148,60,504,360},bars={660,63,125,338},al={164,428,50,38},pw={300,428,200,38},ar={586,428,50,38};
                    final float[][] l=new float[6][];for(int k=0;k<6;k++)l[k]=new float[]{21,67+k*(58+q),118,56+q};   // upright the lamps as tall as is left
                    final Pile foot=across(al,pw,ar);
                    if(port)return at(i,as>.5f?down(main,across(down(l[0],l[1],l[2]),bars,down(l[3],l[4],l[5])),foot):down(main,across(down((Object[])l),bars).share(.8f),foot));
                    return at(i,across(down(across(al,ar),l[0],l[1],l[2],l[3],l[4],l[5]),main,down(bars,new float[]{283,436,100,24},new float[]{363,430,100,34})),
                        across(down(l[0],l[1],l[2],across(al,ar)),main,bars,down(l[3],l[4],l[5],pw)));}
                case 5:{
                    final float[] road={38,64,526,262},spd={236,330,156,84},rpm={52,330,104,84},gear={446,330,104,84},oil={36,427,530,36},k0={588,64,188,56},k1={588,124,188,56},
                        k2={588,184,188,56},k3={588,244,188,56},k4={588,304,188,56},k5={588,364,188,56};
                    return port?null:at(i,across(down(road,oil),down(spd,across(rpm,gear),across(k0,k1),across(k2,k3),across(k4,k5))));}
                case 6:{
                    final float[] strip={28,54,744,32},mid={259,86,282,310},left={17,86,240,310},right={543,86,240,310},time={288,398,224,44};
                    return port?null:at(i,down(across(left,mid,right),across(strip,time)));}
                case 7:{
                    final float[] L={17,106,352,352},R={431,106,352,352},to={368,102,66,328},pw={326,424,148,37},ml={18,65,40,26},mr={742,65,40,26},m0={175,63,90,28},m1={265,63,90,28},
                        m2={355,63,90,28},m3={445,63,90,28},m4={535,63,90,28};
                    if(port)return at(i,down(R,across(L,to,down(across(ml,mr),m0,m1,m2,m3,m4,pw))));
                    return at(i,across(L,to,R,down(across(ml,mr),m0,m1,m2,m3,m4,pw)));}
                case 8:{
                    final float[] ramp={44,112,712,108},spd={44,218,284,122},gear={328,218,128,122},bst={458,218,298,122},oil={44,342,236,70},cool={282,342,236,70},
                        volt={520,342,236,70},warn={44,412,712,26},wL={44,412,356,26},wR={400,412,356,26};
                    return port?at(i,down(spd,ramp,bst,across(gear,down(oil,cool,volt)),warn),
                        down(spd,ramp,across(gear,bst),oil,cool,volt,wL,wR)):null;}
                default:return null;}
            case 36:{   // 파워트레인
                final float[] boost={8,60,244,412},head={258,60,280,131},c1={258,191,280,140},c2={258,329,280,140},table={544,60,248,412};
                if(port)return at(i,down(head,across(boost,table),across(c1,c2)),
                    down(head,across(boost,table),c1,c2));
                return at(i,across(boost,down(head,across(c1,c2)),table));}
            case 3:{   // F1: upright the gear's plate as wide as the page and as tall as is left, the pedals under each other
                final float[] strip={12,59,775,54},speed={16,131,256,185},revs={520,131,256,185},accel={14,371,384,61},brake={402,371,384,61},music={14,435,174,45},target={542,435,245,44};
                if(port){ry=160+e;return at(i,down(strip,new float[]{12,480,775,160+e},across(speed,revs),accel,brake,across(music,target)));}
                return at(i,down(strip,across(down(new float[]{13,113,267,203},accel,new float[]{14,435,278,45}),new float[]{288,114,224,257},down(new float[]{520,113,267,203},brake,new float[]{528,435,272,44}))));}   // the two sides of one shape: their rows level
            case 4:case 6:case 7:case 17:case 21:case 27:case 34:   // 퍼포먼스, 기록 and 쇼 (their cards), 야간 (upright it stays small and dark), 워프 (the window and the console), 신스웨이브, 음악 (the lyrics): wider
                return port?null:at(i,down(new float[]{0,52,800+e,428}));
            case 11:   // 택시: the meter and the radio wider; upright one over the other, the fare as wide as the meter
                if(!port)return at(i,down(new float[]{0,52,800+e,428}));
                rx=-264;ry=420+e;return at(i,down(new float[]{0,52,536,848+e}));
            case 16:{   // G 원: its values beside the circle wider; upright under it, a long phone as wide as the page
                final float[] circle={45,55,384,424};
                if(!port)return at(i,down(new float[]{0,52,800+e,428}));
                if(i==1){rx=Math.min(200,e);ry=0;return down(circle,new float[]{484,66,312+rx,402});}
                return at(i,down(circle,across(new float[]{484,70,188,92},down(new float[]{484,164,312,38},new float[]{484,202,312,38},new float[]{484,240,312,40},new float[]{484,280,312,42})),
                    across(new float[]{484,324,300,138},new float[]{668,82,128,68})));}
            case 18:{   // 드래그: the tree beside its figures, the graph as tall as is left (a long phone: the last 30 s under it)
                if(!port)return at(i,down(new float[]{0,52,800+e,428}));
                final float g=e>330?190:e;rx=318;ry=g;
                final Pile top=across(new float[]{0,52,268,428},new float[]{800,52,318,428});final float[] times={269,196,531,147},graph={269,343,531,137+g};
                return at(i,g<e?down(top,times,graph,strip((e-g)*459/531,30,7,0)):down(top,times,graph));}
            case 20:{   // 카세트: the tape, the meters and the counter's screen beside or under each other; upright the screen's bars as tall as is left
                final float[] tape={12,62,390,250},vu={410,64,378,140},screen={410,205,378,260+(port?e:0)};
                if(port)return at(i,down(tape,vu,screen));
                if(i==1&&as<2.35f){rx=0;ry=e;return across(down(tape,vu),new float[]{410,205,378,260+e});}
                return at(i,across(tape,down(vu,screen)));}
            case 30:{   // 정비: its cards placed for the phone's shape (MaintLayout.shape): wider, on a squarer tablet taller, upright one over the other
                if(!port){if(i==1){rx=0;ry=e;return down(new float[]{0,52,800,428+e});}return at(i,down(new float[]{0,52,800+e,428}));}
                final float w=Math.max(400,660*as);rx=w-800;return at(i,down(new float[]{0,52,w,428+e}));}
            case 41:   // 카오디오: a front panel of the phone's own shape (CarAudioPhone); on a squarer tablet lying down taller
                if(port){rx=-264;ry=e;return at(i,down(new float[]{0,52,536,428+e}));}
                if(i==1){rx=0;ry=e;return down(new float[]{0,52,800,428+e});}return at(i,down(new float[]{0,52,800+e,428}));
            case 40:   // 트리플 게이지: its cards wider; upright the first dial as wide as the page (a phone longer than 18:9 has it so already)
                if(!port)return at(i,down(new float[]{0,52,800+e,428}));
                if(as<.5f)return null;
                rx=as>.65f?-100:-264;return at(i,down(new float[]{0,52,800+rx,428+e}));
            case 33:{   // 출력·토크: the plot larger; upright the last 30 s under it (owner 12-15 P3)
                final float[] tabs={8,53,784,40};
                if(!port)return at(i,sub==0&&as>=2.2f?down(tabs,across(new float[]{8,94,556+e,384},down(new float[]{580+e,98,216,84},new float[]{580+e,182,216,82},across(new float[]{580+e,264,216,82},new float[]{580+e,346,216,76})))):down(tabs,new float[]{0,93,800+e,387}));   // the tabs in one place on all five
                final int pw=Telemetry.POWER,tq=Telemetry.TORQUE;final float t=e*.4f;ry=t;
                switch(sub){
                    case 1:rx=-240;ry=e/2;return at(i,down(tabs,new float[]{6,94,548,386+e/2},strip(90+e/2*459/548,30,7)));   // narrower: larger figures
                    case 2:rx=-240;ry=Math.min(200,e/2);return at(i,down(tabs,new float[]{0,94,560,386+ry},strip((e-ry)*459/560,30,pw,tq)));
                    case 3:return at(i,down(tabs,new float[]{8,94,540,376+t},across(new float[]{544,108,248,140},new float[]{544,248,248,140}),strip((e-t)*459/540,30,pw,tq)));
                    case 4:return at(i,down(tabs,new float[]{14,94,534,376+t},across(new float[]{546,96,240,156},down(new float[]{546,256,240,116},new float[]{546,376,240,48})),strip((e-t)*459/534,30,pw,tq)));
                    default:return at(i,down(tabs,new float[]{8,94,556,384+t},across(new float[]{580,100,216,82},new float[]{580,182,216,82}),across(new float[]{580,264,216,82},new float[]{580,346,216,76}),strip((e-t)*459/556,30,pw,tq)));}}
            case 37:{   // N 에이펙스: the tab's lower box as a column beside the dial; a long phone upright: under it, as in the car
                final float fh=sub%3==2?274:242;final float[] dial={6,54,404,422},tabs={412,60,380,54},face={412,116,380,fh},low={412,118+fh,380,362-fh};
                if(i==0){rx=80;final float[] side={800,56,80,420};return port?down(across(side,dial),tabs,face):across(side,dial,down(tabs,face));}
                return port?at(i-1,down(dial,tabs,face,low)):null;}
            case 38:{   // 부스트: the gauge full size with its values larger, beside or under it; a long phone upright: the last 30 s below
                final int g=sub>>1;final boolean wide=g>2&&g<5;final float x=Math.max(-10,e-300);
                if((sub&1)!=0){
                    if(!port)return at(i,down(new float[]{4,56,792+e,420}));
                    final float t=e*.6f;ry=t;
                    return at(i,down(new float[]{4,56,548,420+t},across(down(new float[]{552,58,244,148},new float[]{552,206,244,81}),down(new float[]{552,290,244,96},new float[]{552,386,244,88})),strip(183+(e-t)*459/548,30,Telemetry.BOOST,0)));}
                if(!port){if((g<3||g==5)&&as<2.15f)return null;if(g!=3)return at(i,down(new float[]{4,56,792+e,420}));rx=x;return at(i,down(new float[]{4,56,792+x,328}));}
                final float w=wide?592:548,most=wide?346:430,rest=e-most;if(rest<120)return at(i,down(new float[]{4,56,w,420+e}));
                ry=most;return at(i,down(new float[]{4,56,w,420+most},rest<240?strip(rest*459/w,30,Telemetry.BOOST):strip(rest*459/w,30,Telemetry.BOOST,0)));}
            case 39:{   // N앰프: its windows under each other upright (as wide as they are, so larger), wider lying down; the pictures cover the page
                final int g=sub&7;
                if(!port)return g>3?null:at(i,down(new float[]{0,52,800+e,428}));
                final float w=g==1?496:g==3?432:g==0?488:484;rx=w-800;return at(i,down(new float[]{0,52,w,428+e}));}
            default:return null;}
    }
}
