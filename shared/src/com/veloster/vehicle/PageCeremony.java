package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import static com.veloster.vehicle.DashMotion.sweep;

/**
 * One short lighting sequence on the incoming instruments (from upstream af19dfe3 · 4236b2ea · f67af01f PageCeremony, its 드래그 ·
 * 카세트 · 레트로 9종 parts; screens are ClusterPicker numbers). Works in the same 800 x 480 coordinates as their faces. Only the
 * rim, glass and trim animate here. Needles, warnings and values stay live.
 */
final class PageCeremony {
    private static final int WHITE=0xfff4fbff, ICE=0xff86dcff, MINT=0xff57f8cf, GOLD=0xffffbf57;
    private static final int DRAG=ClusterPicker.DRAG,CASSETTE=ClusterPicker.CASSETTE,RETRO=ClusterPicker.RETRO8;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    // One small batch of trailing dashes. No per-frame bitmap, path or blur-mask allocations.
    private final float[] ticks=new float[24*4];
    private int accent;
    private float fade;

    /** The incoming face settles (not the header, the tab strip or the navigation band drawn after): 7.5 % smaller (워프 15 %),
     *  or 26 px to the left (그래프 · 기록 · 택시), back in place by t .46. 드래그 · 카세트 · 레트로 9종 move on their own. Ends in finish(). */
    void begin(Canvas c,int screen,float t){
        c.save();
        boolean tall=PlateKit.port;c.clipRect(0,52,800+Math.max(0,ClusterKit.ex),tall?2000:foot(screen));
        if(screen==DRAG||screen==CASSETTE||screen==RETRO||screen==ClusterPicker.TRIPLE)return;
        float travel=DashMotion.remaining(t,0,.46f);
        if(screen==ClusterPicker.GRAPHS||screen==ClusterPicker.TAXI||screen==6)c.translate(-26*travel,0);   // 6: 기록
        else{float z=1-(screen==21?.15f:.075f)*travel;c.translate(400*(1-z),(tall?730:(52+foot(screen))/2)*(1-z));c.scale(z,z);}   // 21: 워프
    }

    /** The body's foot: the car's 480, or 음악's own in the phone's shape. */
    private static float foot(int screen){return screen==ClusterPicker.MUSIC?MusicCluster.foot():480+ClusterKit.ey;}
    /** 폰 세로 (PlateKit.port): each card's top edge {left, right, y}, in the order the phone has them. */
    private static final float[][] PORT_PERF={{26,774,58},{26,774,546},{26,774,858},{26,774,1126}},
        PORT_RECORDS={{26,774,58},{26,380,388},{420,774,388},{26,380,690},{420,774,690},{26,774,992}};
    /** The lights over the face begin() moved, then the face's own transform undone. */
    void finish(Canvas c,int screen,float t,int retro,GaugeLayout gauges,OverviewLayout overview,int apex){
        accent=Theme.current().accent|0xff000000;{int m=Theme.modeAccent();if(m!=0)accent=0xff000000|m;}
        fade=clamp((1-t)*5);
        // Low ambient light rises as the face seats. Do not blank out the live instruments.
        if(t<.3f&&screen!=DRAG)box(c,0,52,800+Math.max(0,ClusterKit.ex),PlateKit.port?2000:foot(screen),Look.BG,.37f*(1-t/.3f));   // B: the warm black (Look), not the blue-black
        boolean port=PlateKit.port;float y0=port?52:0;   // 폰 세로's 쇼, 엔진 and 워프 have their 0 at the body's top (PlateKit.byH)
        if(port&&(screen==4||screen==6)){float[][] e=screen==4?PORT_PERF:PORT_RECORDS;for(int i=0;i<e.length;i++)rails(c,e[i][0],e[i][1],e[i][2],delay(t,.05f*i),accent);c.restore();return;}
        if((ClusterKit.ex!=0||ClusterKit.ey!=0)&&screen!=21){c.restore();return;}   // a phone's wider or taller page (Shapes): its frames stand elsewhere, it only fades in
        int look=PitRenderer.look(screen);
        switch(screen){
            // ---- ours (12-14): each screen's own frame, dial rims and glass, in its 800 x 480 coordinates (look 0 where it has
            // looks; the other looks, whose faces move, get the body's top and bottom edge)
            case ClusterPicker.OVERVIEW:   // each card's top edge, row by row
                if(overview!=null)for(int k=0;k<overview.count();k++){int sg=overview.signalAt(k);if(!overview.placed(sg))continue;
                    float l=overview.left(sg),top=overview.top(sg),in=Look.R_CARD;rail(c,l+in,l+overview.width(sg)-in,top,delay(t,.035f*k),Look.accent());}   // B: along the straight of the rounded card, B's accent
                break;
            case ClusterPicker.GAUGES:
                if(gauges!=null)gauges(c,t,gauges);
                break;
            case ClusterPicker.GRAPHS:
                for(int i=0;i<3;i++){
                    float top=GraphLayout.top(i),f=delay(t,i*.09f);
                    scan(c,80,top+12,775,top+92,f,accent);
                    rail(c,15,785,top+118,f,accent);
                }
                break;
            case ClusterPicker.F1:
                rails(c,18,782,104,t,accent);
                for(int side=-1;side<=1;side+=2)trace(c,400+side*108,120,400+side*108,368,delay(t,.12f),accent);
                glint(c,294,120,506,368,delay(t,.24f));
                rail(c,18,276,276,delay(t,.3f),accent);rail(c,782,524,276,delay(t,.3f),accent);
                break;
            case 4:   // 퍼포먼스
                rim(c,718,227,52,127,286,t,accent);
                rails(c,26,774,64,t,accent);
                scan(c,28,112,772,154,delay(t,.18f),accent);
                break;
            case 5:   // 레이스
                rails(c,12,788,82,t,accent);
                for(int side=-1;side<=1;side+=2)trace(c,400+side*95,103,400+side*95,327,delay(t,.1f),accent);
                glint(c,307,103,493,327,delay(t,.22f));
                break;
            case 6:   // 기록
                for(int i=0;i<5;i++){float l=12+i*156.8f;rail(c,l+14,l+135,60,delay(t,i*.048f),accent);rail(c,l+14,l+135,300,delay(t,.2f+i*.048f),accent);}
                break;
            case 7:   // 쇼: the dial, then (the car's places) the G circle and the curve
                rim(c,400,y0+ShowRenderer.dialY(),ShowRenderer.dialR(),140,260,t,accent);
                if(!port){rim(c,96,180,70,0,360,delay(t,.16f),accent);scan(c,636,110,772,234,delay(t,.12f),accent);}
                break;
            case 10:   // 랠리
                rails(c,12,788,96,t,accent);
                glint(c,270,103,530,360,delay(t,.2f));
                break;
            case ClusterPicker.TAXI:
                rails(c,20,520,96,t,accent);
                glint(c,33,140,500,293,delay(t,.15f));
                break;
            case 12:   // 80년대
                rail(c,42,520,132,t,accent);
                glint(c,83,177,317,302,delay(t,.15f));
                rails(c,20,780,362,delay(t,.25f),accent);
                break;
            case 13:   // HUD
                rim(c,400,270,173,220,100,t,accent);
                trace(c,150,432,150,102,t,accent);
                trace(c,650,432,650,102,t,accent);
                break;
            case 14:   // 8비트: the message box
                rails(c,28,775,415,t,accent);
                break;
            case 15:   // 아케이드: the turbo and speed boxes
                rail(c,13,233,413,t,accent);rail(c,783,647,413,t,accent);
                break;
            case 16:   // G 원
                rim(c,237,262,188,90,360,t,accent);
                echo(c,237,262,170,t,accent);
                for(int i=0;i<4;i++)rail(c,488,787,196+40*i,delay(t,.1f+i*.08f),accent);
                break;
            case ClusterPicker.NIGHT:
                fade*=.53f;
                if(look==2||look==0)rail(c,120,683,423,t,accent);else frame(c,t);
                break;
            case 19:   // 엔진 (aircraft gauges): N1, then the car's two small dials and its dividing lines
                rim(c,EngineCluster.n1x(),y0+EngineCluster.n1y(),EngineCluster.n1r(),180,210,t,accent);
                if(!port){for(int i=0;i<2;i++)rim(c,448,130+154*i,54,180,210,delay(t,.08f+i*.08f),accent);
                    rail(c,12,540,388,delay(t,.2f),accent);trace(c,552,60,552,472,delay(t,.15f),accent);}
                break;
            case 21:   // 워프: out of the reticle, along the window's top edge
                for(int i=0;i<3;i++)echo(c,400+ClusterKit.ex/2,y0+WarpCluster.sightY(),WarpCluster.sightR()*2.7f,delay(t,i*.15f),accent);
                rim(c,400+ClusterKit.ex/2,y0+WarpCluster.sightY(),WarpCluster.sightR(),147,246,t,accent);
                rails(c,port?34:58,port?766:742+ClusterKit.ex,port?174:92,delay(t,.1f),accent);
                break;
            case 22:   // 서킷
                echo(c,242,260,167,t,accent);
                scan(c,18,62,466,456,t,accent);
                rail(c,487,780,146,delay(t,.12f),accent);
                break;
            case ClusterPicker.MANUAL:   // 람다
                if(look==0)for(int i=0;i<2;i++){
                    float x=i==0?172:628;
                    for(int side=-1;side<=1;side+=2)trace(c,x+126*side,446,x+40*side,108,t,accent);
                }else frame(c,t);
                break;
            case ClusterPicker.ECO:
                for(int i=0;i<3;i++){float l=i==0?20:i==1?262:550,r=i==0?247:i==1?533:792;rail(c,l+4,r-4,62,delay(t,i*.08f),accent);}
                scan(c,20,315,780,470,delay(t,.2f),accent);
                break;
            case ClusterPicker.TACHO:
                if(look==0){rim(c,400,258,184,135,270,t,accent);rim(c,400,258,97,135,270,delay(t,.08f),accent);}
                else frame(c,t);
                break;
            case ClusterPicker.ANALOG:
                if(look==0){rim(c,180,266,AnalogCluster.C_FACE,135,270,t,accent);rim(c,620,266,AnalogCluster.C_FACE,135,270,delay(t,.08f),accent);}
                else frame(c,t);
                break;
            case ClusterPicker.NEON:   // 신스웨이브: under the bar, over the cells
                rails(c,14,786,92,t,accent);
                rails(c,14,786,372,delay(t,.15f),accent);
                break;
            case ClusterPicker.MAINT:
                rails(c,12,788,100,t,accent);
                trace(c,256,105,256,468,delay(t,.15f),accent);
                break;
            case ClusterPicker.POWER:
                rails(c,17,783,90,t,accent);
                scan(c,20,92,555,455,delay(t,.15f),accent);
                break;
            case ClusterPicker.MUSIC:
                if(MusicCluster.rail()>0){rails(c,24,776,MusicCluster.rail(),t,accent);break;}   // 가사 전체 화면, 폰 세로: along the progress line
                glint(c,17,53,287,332,delay(t,.1f));
                rails(c,300,780,363,t,accent);
                break;
            case ClusterPicker.TRAIN:
                rim(c,129,202,96,135,270,t,accent);
                rail(c,262,534,60,delay(t,.1f),accent);
                scan(c,546,62,792,470,delay(t,.18f),accent);
                break;
            case ClusterPicker.APEX:
                rim(c,207,260,197,135,270,t,accent);
                if(apex==0)rim(c,526,238,98,135,270,delay(t,.12f),accent);
                else scan(c,420,124,782,414,delay(t,.1f),accent);
                rail(c,419,784,116,t,accent);
                break;
            case ClusterPicker.BOOST:
                if(look==0){rim(c,BoostCluster.DX,52+BoostCluster.DY,BoostCluster.DR,135,270,t,accent);scan(c,BoostCluster.SPLIT+4,60,792,472,delay(t,.12f),accent);}
                else{scan(c,8,60,BoostCluster.SPLIT-4,472,t,accent);rail(c,BoostCluster.SPLIT+20,776,202,delay(t,.12f),accent);}
                break;
            case ClusterPicker.NAMP:   // N앰프: the player window, the sliders, the playlist
                if(NAmpCluster.style>0){int[] g=AmpFaces.STAGE[NAmpCluster.style];scan(c,g[0],g[1],g[0]+g[2],g[1]+g[3],t,accent);break;}
                scan(c,18,93,469,200,t,accent);
                rail(c,19,469,345,delay(t,.1f),accent);
                scan(c,501,90,778,414,delay(t,.16f),accent);
                break;
            case ClusterPicker.TRIPLE:   // 트리플 게이지: a light round each rim; its needles sweep by themselves (TripleCluster)
                for(int i=0;i<3;i++)rim(c,TripleCluster.X[i],TripleCluster.Y,TripleCluster.R0-1,90,270,delay(t,i*.07f),accent);
                break;
            case ClusterPicker.CARAUDIO:{   // 카오디오: the deck's window
                int[] g=ClusterKit.phone&&CarAudioPhone.scope!=null?CarAudioPhone.scope:CarAudioFace.scope(CarAudioCluster.deck);scan(c,g[0],52+g[1],g[2],52+g[3],t,accent);break;}
            case ClusterPicker.CLASSIC:case 9:   // 클래식 (its looks), 레트로
                frame(c,t);
                break;
            case DRAG:
                // A pair of cool streaks runs along the guardrails, never across a signal lens.
                for(int side=-1;side<=1;side+=2){
                    trace(c,134+side*71,333,134+side*134,351,t,ICE);
                    trace(c,134+side*75,349,134+side*134,389,delay(t,.07f),ICE);
                }
                trace(c,268,480,268,52,t,accent);
                rail(c,286,782,193,delay(t,.12f),ICE);
                rail(c,286,782,343,delay(t,.23f),accent);
                break;
            case CASSETTE:
                if(CassetteCluster.deck()>0){int[] g=DeckFace.lid(CassetteCluster.deck());if(t>.49f)glint(c,g[0],52+g[1],g[2],52+g[3],delay(t,.49f));break;}
                if(t>.49f)glint(c,31,81,390,293,delay(t,.49f));
                rim(c,506,184,59,207,126,delay(t,.12f),GOLD);
                rim(c,692,184,59,207,126,delay(t,.18f),GOLD);
                rail(c,440,758,352,delay(t,.34f),MINT);
                break;
            case RETRO:
                RetroFascia.align(c,retro);
                retro(c,retro,t);
                break;
        }
        c.restore();
    }

    /** The body's top and bottom edge, from the middle out: for faces that change with their look. */
    private void frame(Canvas c,float t){rails(c,14,786,56,t,accent);rails(c,14,786,476,delay(t,.12f),accent);}
    private void gauges(Canvas c,float t,GaugeLayout g){
        boolean d=g.dense();
        for(int i=0;i<g.count();i++){
            float x=g.left(i)+g.width()/2,y=g.top(i);
            float f=delay(t,.02f*i);
            if(g.style(i)==0&&Telemetry.label(g.signal(i),0)==null)rim(c,x,y+(d?75:119),d?46:82,180,180,f,accent);
            else rails(c,g.left(i)+14,g.left(i)+g.width()-14,y+(d?30:38),f,accent);
        }
    }
    private void echo(Canvas c,float x,float y,float radius,float t,int ink){
        if(t<=0||t>=1)return;
        float r=radius*(1-(1-t)*(1-t));
        arc(c,x,y,r,0,360,10,ink,.12f*(1-t));
        arc(c,x,y,r,0,360,2,ink,.86f*(1-t));
    }
    private void rails(Canvas c,float l,float r,float y,float t,int ink){rail(c,(l+r)/2,l,y,t,ink);rail(c,(l+r)/2,r,y,t,ink);}
    private void scan(Canvas c,float l,float top,float r,float bottom,float t,int ink){
        if(t<=0||t>=1)return;
        float x=l+(r-l)*t;
        box(c,Math.max(l,x-36),top,x,bottom,ink,.06f);
        box(c,Math.max(l,x-12),top,x,bottom,ink,.13f);
        line(c,x,top,x,bottom,2,ink,.81f);
        line(c,x-4,top,x+4,top,3,WHITE,1);
        line(c,x-4,bottom,x+4,bottom,3,WHITE,1);
    }

    private void retro(Canvas c,int style,float t){
        RetroFascia.Screen screen=RetroFascia.screen(style);
        if(screen!=null)powerOn(c,screen,t);
        // Use only the native trim and unnumbered edges of the scales. Indicators keep their real values.
        switch(style){
            case 0: // Two banks start at the centre divider and run out towards the pods.
                for(int i=0;i<14;i++){
                    float a=trail(delay(t,.34f),13-i,14);
                    if(a>0){
                        float x=38+i*4;
                        line(c,x,249,x+18,135,6,0xff47ffb3,.21f*a);
                        line(c,x,249,x+18,135,2,0xff7affe2,a);
                    }
                }
                for(int i=0;i<40;i++){
                    float a=trail(t,39-i,40);
                    if(a>0)cap(c,47+i*8,293,6,4,0xff50ff98,a);
                }
                for(int i=0;i<48;i++){
                    float a=trail(t,i,48);
                    if(a>0)cap(c,RetroCluster.podBarX(i)+2,239-RetroCluster.podBarH(i),5,5,0xff50ff98,a);
                }
                break;
            case 1: // The four small bezels follow the main pair.
                for(int side=0;side<2;side++){
                    rim(c,252+side*296,278,144,145,250,t,0xff43f6c1);
                    for(int row=0;row<2;row++)
                        rim(c,62+side*676,148+row*247,69,side==0?115:-65,130,delay(t,.1f+row*.13f),0xff43f6c1);
                }
                break;
            case 2: // Pick up the curve from the left bank, then chase down the boost bank.
                for(int i=0;i<12;i++){
                    float y=393-(i+1)*14.5f;
                    cap(c,138-i*5.5f,y,5,9,MINT,trail(t,i,12));
                    cap(c,662+i*5.5f,y,5,9,MINT,trail(delay(t,.25f),11-i,12));
                }
                for(int i=0;i<64;i++){
                    float a=trail(t,i,64);
                    if(a>0)cap(c,RetroCluster.zx(i)+2.5f,381-RetroCluster.zh(i),5,6,0xff57ffb4,a);
                }
                break;
            case 3: // The same 5x7 dot pitch as the amber and ice-blue displays.
                matrix(c,236,84,13,3,t,0xffff9028);
                matrix(c,230,370,5,11,delay(t,.17f),ICE);
                matrix(c,230,416,5,11,delay(t,.26f),ICE);
                break;
            case 5: // Two pairs of lights accelerate down the edges of the perspective road.
                for(int j=0;j<2;j++){
                    float u=(t-.32f-j*.13f)/.53f;
                    if(u<=0||u>=1)continue;
                    for(int side=-1;side<=1;side+=2){
                        float x=301+side*(50+186*u*u),y=145+178*u*u;
                        float span=4+24*u*u;
                        line(c,x-side*span,y-span,x,y,4+u*7,0xff4fffa7,.24f);
                        line(c,x-side*span,y-span,x,y,1+u*3,0xffadffdc,.96f);
                    }
                }
                break;
            case 6: // Stagger the side mouldings of the three amber modules.
                amberFrame(c,22,252,t);
                amberFrame(c,264,536,delay(t,.13f));
                amberFrame(c,548,778,delay(t,.26f));
                for(int i=0;i<RetroCluster.T_N;i++){
                    float a=trail(delay(t,.25f),i,RetroCluster.T_N);
                    if(a>0)cap(c,RetroCluster.tcx(i)-7,RetroCluster.tcy(i)-9,4,5,GOLD,a);
                }
                break;
            case 7: // The brass rings close towards one another.
                rim(c,205,282,169,135,270,t,0xffdef94d);
                c.save();c.translate(800,0);c.scale(-1,1);
                rim(c,205,282,169,135,270,t,0xffdef94d);
                c.restore();
                break;
            case 8: // VFD: up the rpm ramp, then along the boost cells.
                for(int i=0;i<RetroCluster.V_N;i++){
                    float a=trail(t,i,RetroCluster.V_N);
                    if(a>0)cap(c,RetroCluster.vx(i+1),RetroCluster.vy(i),4,5,0xff4ff3d3,a);
                }
                for(int i=0;i<20;i++){
                    float a=trail(delay(t,.3f),i,20);
                    if(a>0)cap(c,479+i*13.2f,305,4,8,0xff4ff3d3,a);
                }
                break;
        }
    }


    // A pinprick, one white-hot bloom and a decaying green phosphor tail. No repeating flash.
    private void powerOn(Canvas c,RetroFascia.Screen screen,float t){
        if(t>=.65f)return;
        float fire=RetroFascia.Screen.ease(t,0,.17f);
        float decay=1-RetroFascia.Screen.ease(t,.17f,.48f);
        float core=RetroFascia.Screen.ease(t,.075f,.13f);
        float open=RetroFascia.Screen.ease(t,.12f,.16f);
        c.save();screen.clip(c);
        c.translate(screen.x,screen.y);
        // Reach zero alpha before the edge of the lens, including at maximum expansion.
        c.scale((8+(screen.rx-8)*(.62f*core+.38f*open))/100,(8+(screen.ry-8)*(.42f*core+.58f*open))/100);
        p.setStyle(Paint.Style.FILL);
        p.setShader(TubeLight.BLOOM);
        p.setColor(color(WHITE,(.26f+.74f*fire)*decay*decay));
        c.drawCircle(0,0,100,p);
        p.setShader(null);
        c.restore();
    }

    private static final class TubeLight {
        static final Shader BLOOM=new RadialGradient(0,0,100,
            new int[]{0xffffffff,0xf4e9fff8,0xba99ffdf,0x5366fadd,0x0013c7c7},
            new float[]{0,.14f,.40f,.68f,1},Shader.TileMode.CLAMP);
    }

    private static float trail(float t,int i,int count){
        if(t<=0||t>=1)return 0;
        float behind=t*1.24f-i/(count-1f);
        return behind<0?0:clamp(1-behind/.24f);
    }

    private void cap(Canvas c,float x,float y,float w,float h,int ink,float a){
        if(a<=0)return;
        box(c,x-w,y-h,x+w,y+h,ink,.21f*a);
        box(c,x-w*.5f,y-h*.5f,x+w*.5f,y+h*.5f,ink,a);
        if(a>.82f)box(c,x-1.5f,y-1.5f,x+1.5f,y+1.5f,WHITE,a);
    }

    private void matrix(Canvas c,float x,float y,float pitch,int digits,float t,int ink){
        if(t<=0||t>=1)return;
        float head=t*(digits*6+10)-6;
        for(int row=0;row<7;row++){
            int first=Math.round(head+row);
            for(int i=first-4;i<=first;i++){
                if(i<0||i>=digits*6||i%6==5)continue;
                float cx=x+i*pitch,cy=y+row*pitch;
                box(c,cx,cy,cx+.77f*pitch,cy+.77f*pitch,ink,.52f-.1f*(first-i));
            }
        }
    }

    private void amberFrame(Canvas c,float l,float r,float t){
        if(t<=0||t>=1)return;
        for(int side=-1;side<=1;side+=2){
            float x=side<0?l:r;
            for(int dir=-1;dir<=1;dir+=2){
                trace(c,x,241,x,241+dir*141,t,GOLD);
                if(t>.55f)trace(c,x,241+dir*141,x-side*29,241+dir*141,delay(t,.55f),GOLD);
            }
        }
    }

    private static float clamp(float f){return Math.max(0,Math.min(1,f));}
    private static float delay(float t,float start){return clamp((t-start)/(1-start));}
    private int color(int ink,float strength){return (ink&0xffffff)|(Math.round(255*clamp(strength*fade))<<24);}
    private void box(Canvas c,float l,float y,float r,float b,int ink,float strength){
        p.setStyle(Paint.Style.FILL);p.setColor(color(ink,strength));c.drawRect(l,y,r,b,p);
    }
    private void line(Canvas c,float x,float y,float ex,float ey,float w,int ink,float strength){
        p.setStyle(Paint.Style.STROKE);p.setColor(color(ink,strength));p.setStrokeWidth(w);
        c.drawLine(x,y,ex,ey,p);
    }
    private void arc(Canvas c,float x,float y,float r,float a,float length,float w,int ink,float strength){
        if(Math.abs(length)<.5f)return;
        p.setColor(color(ink,strength));
        DialArt.sweep(c,x,y,r,a,length,w,p);   // a sweep that grows every frame: lines, not a new arc texture (from upstream 760eed8f)
    }

    /** Tapered light on the outer bezel, then a cooler, shorter return stroke. */
    private void rim(Canvas c,float x,float y,float r,float start,float angle,float t,int ink){
        if(t<=0||t>=1)return;
        float end=sweep(t)*angle,head=start+end;
        int dir=t<.54f?1:-1;
        float trail=Math.min(dir>0?end:angle-end,dir>0?88:55);
        float w=r<75?2.5f:4;
        arc(c,x,y,r,start,end,1.5f,ink,.6f);
        // Rotate the canvas so Android 4.2 can reuse the fixed-length trail arcs as the head moves.
        c.save();c.translate(x,y);c.rotate(head);
        if(r>=90&&trail>5){
            double step=Math.toRadians(-dir*trail/24f);
            float dx=1,dy=0,cs=(float)Math.cos(step),sn=(float)Math.sin(step);
            int n=0;
            for(int j=0;j<24;j++){
                float inner=r-(10-j*.29f);
                ticks[n++]=dx*(r-2);
                ticks[n++]=dy*(r-2);
                ticks[n++]=dx*inner;
                ticks[n++]=dy*inner;
                float nextX=dx*cs-dy*sn;
                dy=dx*sn+dy*cs;
                dx=nextX;
            }
            p.setStyle(Paint.Style.STROKE);p.setColor(color(ink,.74f));p.setStrokeWidth(2);
            c.drawLines(ticks,0,n,p);
        }
        arc(c,0,0,r,-dir*trail,dir*trail,w+9,ink,.12f);
        arc(c,0,0,r,-dir*trail,dir*trail,w,ink,.42f);
        arc(c,0,0,r,-dir*trail*.60f,dir*trail*.60f,w,ink,.96f);
        arc(c,0,0,r,-dir*trail*.22f,dir*trail*.22f,w,WHITE,.94f);
        line(c,r-w*2,0,r+w*1.5f,0,3,WHITE,1);
        c.restore();
    }

    private void rail(Canvas c,float l,float r,float y,float t,int ink){trace(c,l,y,r,y,t,ink);}
    private void trace(Canvas c,float x,float y,float ex,float ey,float t,int ink){
        if(t<=0||t>=1)return;
        float head=clamp(t*1.36f),tail=clamp(t*1.36f-.36f);
        float dx=ex-x,dy=ey-y;
        line(c,x,y,x+dx*head,y+dy*head,1,ink,.40f);
        line(c,x+dx*tail,y+dy*tail,x+dx*head,y+dy*head,10,ink,.14f);
        line(c,x+dx*tail,y+dy*tail,x+dx*head,y+dy*head,3,ink,.91f);
        float core=.72f*head+.28f*tail;
        line(c,x+dx*core,y+dy*core,x+dx*head,y+dy*head,2,WHITE,1);
    }
    private void glint(Canvas c,float l,float top,float r,float bottom,float t){
        if(t<=0||t>=1)return;
        float x=l-160+(r-l+320)*t;
        c.save();c.clipRect(l,top,r,bottom);
        line(c,x+98,top,x-98,bottom,62,WHITE,.14f);
        line(c,x+149,top,x-47,bottom,13,WHITE,.27f);
        c.restore();
    }
}
