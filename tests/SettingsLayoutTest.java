import com.veloster.vehicle.CarModel;
import com.veloster.vehicle.CarPaint;
import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.FloatSettings;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.Theme;

/** Settings: categories on the left, every category's choices fit the right pane and hit themselves. */
public final class SettingsLayoutTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    public static void main(String[] args){
        int n=SettingsLayout.CATS.length;
        check(SettingsLayout.CATS[SettingsLayout.DONE].equals("완료")&&SettingsLayout.DONE==n-1,"완료 last");
        check(SettingsLayout.catTop(n-1)+SettingsLayout.CAT_H<=SettingsLayout.BOTTOM,"categories fit the height");
        for(int i=0;i<n;i++)if(SettingsLayout.shown(i))check(SettingsLayout.cat(SettingsLayout.CAT_L+10,SettingsLayout.catTop(i)+10)==i,"category "+i+" hits itself");
        check(SettingsLayout.NAVI_ON||SettingsLayout.catTop(SettingsLayout.DIAG)==SettingsLayout.catTop(SettingsLayout.NAVI),"stable: 내비 and 길안내 띠 hidden, 진단 moves up");
        check(SettingsLayout.POWER_ON||SettingsLayout.RPM_POWER<0&&SettingsLayout.RPM_BARS<0&&SettingsLayout.count(SettingsLayout.RPM)==SettingsLayout.RPM_COLD_RPM+2&&SettingsLayout.count(SettingsLayout.DEV)==SettingsLayout.DEV_POWER&&SettingsLayout.floatHit(SettingsLayout.floatBox(SettingsLayout.F_POWER)[0]+5,SettingsLayout.floatBox(SettingsLayout.F_POWER)[1]+5,2,2,40,30)!=SettingsLayout.F_POWER,"stable: 파워 밴드·토크 농담 줄, 곡선 지우기, 플로팅 파워 밴드 띠 hidden");
        check(SettingsLayout.cat(SettingsLayout.PANE_L+10,SettingsLayout.TOP+10)==-1&&SettingsLayout.cat(SettingsLayout.CAT_L+10,30)==-1&&SettingsLayout.cat(2,SettingsLayout.catTop(1)+SettingsLayout.CAT_H+.5f)==1&&SettingsLayout.cat(SettingsLayout.PANE_L-6,SettingsLayout.catTop(4))==4,"the pane is no category; a gap goes to the nearer one, from the screen's edge to the pane");
        check(SettingsLayout.THEME_NAMES.length==Theme.IDS.length,"a name per theme");
        check(SettingsLayout.count(SettingsLayout.SCREENS)==ClusterPicker.LISTED&&SettingsLayout.count(SettingsLayout.PAINT)==CarPaint.IDS.length+5&&SettingsLayout.PAINT_ICON==SettingsLayout.PAINT_TRANS+1&&SettingsLayout.PAINT_TRANS==SettingsLayout.PAINT_NARROW_PLATE+1&&SettingsLayout.PAINT_SKY==CarPaint.IDS.length&&SettingsLayout.PAINT_NARROW_PLATE==SettingsLayout.PAINT_WIDE_PLATE+1&&SettingsLayout.PAINT_WIDE_PLATE==CarPaint.IDS.length+1,"every screen and paint listed, then the 8-bit sky, the two plates, 변속기 and 앱 아이콘");
        for(int p=0;p<SettingsLayout.count(SettingsLayout.PAINT);p++)check(SettingsLayout.row(SettingsLayout.PAINT,p)==p,"차 · 번호판: the places are the rows");
        check(SettingsLayout.count(SettingsLayout.DONE)==0&&SettingsLayout.item(SettingsLayout.DONE,400,200)==-1,"완료 has no pane");
        {int M=SettingsLayout.MODE,nm=SettingsLayout.count(M);   // 화면 옵션 (owner 12-14): 주행 모드 | 상단 바 | 기타, each row once
        check(nm==(SettingsLayout.NAVI_ON?16:15)+(com.veloster.vehicle.TunnelAlert.ENABLED?1:0)+(SettingsLayout.REAR_VIEW?1:0)+(SettingsLayout.CRUISE_LANE?2:0)&&SettingsLayout.MODE_LYR_COLOR==SettingsLayout.MODE_FIRST+ClusterPicker.MODES.length,"화면 옵션: 16 rows and 후방 보기");
        java.util.Set<Integer> seen=new java.util.HashSet<Integer>();for(int p=0;p<nm;p++)seen.add(SettingsLayout.row(M,p));
        check(seen.size()==nm&&seen.contains(SettingsLayout.MODE_LOGO)&&seen.contains(SettingsLayout.MODE_CLOCK)&&seen.contains(SettingsLayout.MODE_WEATHER)&&seen.contains(SettingsLayout.MODE_TBT)==SettingsLayout.NAVI_ON&&seen.contains(SettingsLayout.MODE_TUNNEL)==com.veloster.vehicle.TunnelAlert.ENABLED&&seen.contains(SettingsLayout.MODE_FX)&&seen.contains(SettingsLayout.MODE_OPEN)&&seen.contains(SettingsLayout.MODE_REAR)==SettingsLayout.REAR_VIEW&&seen.contains(SettingsLayout.MODE_TAXI)&&seen.contains(SettingsLayout.MODE_TAPE)&&seen.contains(SettingsLayout.MODE_TRIPLE),"화면 옵션: every row once, 로고 · 시계 · 날씨 · 길안내 · 화면 전환 효과 · 택시 미터 there");
        check("ECO".equals(ClusterPicker.MODE_NAMES[0])&&"SPORT".equals(ClusterPicker.MODE_NAMES[2]),"주행 모드: ECO · NORMAL · SPORT");
        check(seen.contains(SettingsLayout.MODE_CRUISE)==SettingsLayout.CRUISE_LANE,"크루즈 · 차로: on the i30 PD");check(seen.contains(SettingsLayout.MODE_LANE_OFF)==SettingsLayout.CRUISE_LANE,"차로 보조 해제음: with it");
        CarModel.use("js_kr");{int o=SettingsLayout.count(M);java.util.Set<Integer> os=new java.util.HashSet<Integer>();for(int p=0;p<o;p++)os.add(SettingsLayout.row(M,p));
        check(!os.contains(SettingsLayout.MODE_CRUISE)&&!os.contains(SettingsLayout.MODE_LANE_OFF)&&os.size()==nm-(SettingsLayout.CRUISE_LANE?2:0),"another car: neither 크루즈 · 차로 cell, every other one");}CarModel.use("pd_kr");
        for(int i=0;i<=SettingsLayout.MODE_TBT;i++)check((SettingsLayout.modeSlot(i)>=0)==(i>=SettingsLayout.MODE_FIRST&&i<SettingsLayout.MODE_LYR_COLOR),"mode slot "+i);}
        check(SettingsLayout.count(SettingsLayout.RPM)==(SettingsLayout.POWER_ON?9:5)&&SettingsLayout.row(SettingsLayout.RPM,0)==SettingsLayout.RPM_SHIFT&&SettingsLayout.row(SettingsLayout.RPM,1)==SettingsLayout.RPM_BEEP&&SettingsLayout.row(SettingsLayout.RPM,2)==SettingsLayout.RPM_RED&&SettingsLayout.row(SettingsLayout.RPM,SettingsLayout.RPM_BEEP)==SettingsLayout.RPM_BEEP-1&&SettingsLayout.itemH(SettingsLayout.RPM)>=40&&!SettingsLayout.scrolls(SettingsLayout.RPM),"RPM: the numbers (and 파워 밴드 · 토크 음영 · 차량 무게 · 다이노 보정), no scroll");
        check(SettingsLayout.count(SettingsLayout.DIAG)==7&&SettingsLayout.DIAG_DEV==6&&SettingsLayout.DEV_BACK==0&&!SettingsLayout.carplayTest&&SettingsLayout.count(SettingsLayout.DEV)==(SettingsLayout.POWER_ON?5:4),"진단: 4 rows, 연결 상태, status, 개발자 항목; DEV: ◂ 진단 then the developer rows");
        check(SettingsLayout.OBD_ONLY==true&&SettingsLayout.DIAG_OBD==7,"OBD로 읽기: its row is the last");
        check(SettingsLayout.count(SettingsLayout.LINK)==SettingsLayout.LINK_LOG+Math.max(1,com.veloster.vehicle.WhyLog.SHARED.size())&&SettingsLayout.itemH(SettingsLayout.DIAG)>=48,"연결 상태: ◀ 진단, 지금, the drops (기록 없음); 진단 rows still 48 tall");
        check(SettingsLayout.NAVI_STATE==0&&SettingsLayout.count(SettingsLayout.NAVI)==(SettingsLayout.MAP_PACE?9:8)&&(SettingsLayout.grid(SettingsLayout.NAVI).at(SettingsLayout.NAVI_MAP)>=0)==SettingsLayout.MAP_PACE,"내비: the patch first (길안내 went to 화면 옵션)");
        check(SettingsLayout.CAT_H>=30,"categories 30 tall (M8)");
        check(SettingsLayout.screenZone(SettingsLayout.useL()+10)==4&&SettingsLayout.screenZone(SettingsLayout.PANE_L+200)==0&&SettingsLayout.useL()>SettingsLayout.PANE_L+SettingsLayout.THUMB_W+150,"화면 list: 사용 chip, the body does nothing");
        for(int c:new int[]{SettingsLayout.RPM,SettingsLayout.FX})for(int i=0;i<SettingsLayout.count(c);i++)
            check(SettingsLayout.stepRow(c,i)==(c==SettingsLayout.RPM?i==SettingsLayout.RPM_SHIFT||i==SettingsLayout.RPM_BEEP||i==SettingsLayout.RPM_RED||i==SettingsLayout.RPM_COLD_RPM||i==SettingsLayout.RPM_DYNO_MASS||i==SettingsLayout.RPM_DYNO_K:i==SettingsLayout.FX_BEEP_VOL||i==SettingsLayout.FX_CHIME||i==SettingsLayout.FX_VOL),"− / + row "+c+" "+i);
        {int L=SettingsLayout.LANG,info=SettingsLayout.INFO;   // 정보 (앱 버전 · 업데이트 내역): the last row of 언어 · 단위, set apart as its own group
        check(SettingsLayout.count(L)==info+1&&SettingsLayout.top(L,info)-SettingsLayout.top(L,info-1)-SettingsLayout.itemH(L)>=SettingsLayout.INFO_GAP,"정보 last in 언어 · 단위, after a gap");}
        check(SettingsLayout.count(SettingsLayout.PICK)==ClusterPicker.LISTED+1&&SettingsLayout.top(SettingsLayout.PICK,0)>=SettingsLayout.TOP+SettingsLayout.TITLE_H,"chooser: every screen and 원래 화면, under its title");
        SettingsLayout.carplayTest=true;check(SettingsLayout.count(SettingsLayout.DEV)==SettingsLayout.DEV_CARPLAY+1,"a test build: 카플레이 목적지 시험 last");
        for(int cat=0;cat<=SettingsLayout.DEV;cat++){
            for(int i=0;i<SettingsLayout.count(cat);i++){
                float l=SettingsLayout.left(cat,i),t=SettingsLayout.top(cat,i),w=SettingsLayout.itemW(cat,i),h=SettingsLayout.itemH(cat);
                check(l>=SettingsLayout.PANE_L&&l+w<=SettingsLayout.PANE_R+0.01f&&t>=SettingsLayout.TOP&&t+h<=SettingsLayout.BOTTOM+0.01f,"cat "+cat+" item "+i+" inside the pane");
                check(SettingsLayout.item(cat,l+w/2,t+h/2)==i,"cat "+cat+" item "+i+" hits itself");
                check(h>=40,"cat "+cat+" items tall enough to tap");
            }
        }
        check(SettingsLayout.item(SettingsLayout.THEME,SettingsLayout.CAT_L+10,SettingsLayout.TOP+10)==-1,"the category column is not a choice");
        check(SettingsLayout.downScreen(0,ClusterPicker.MANUAL)&&SettingsLayout.downScreen(0,ClusterPicker.TACHO)&&!SettingsLayout.downScreen(0,ClusterPicker.F1)&&SettingsLayout.downScreen(1,ClusterPicker.F1+2)&&!SettingsLayout.downScreen(1,ClusterPicker.CLASSIC)&&SettingsLayout.downScreen(2,ClusterPicker.CLASSIC),"downshift-sound screens: 람다 and RPM, then +F1/퍼포먼스/레이스, then all");
        // 플로팅 pane: its cells are GridPaneTest's; the preview
        {float w=2*124,h=2*64,k=SettingsLayout.floatPreviewScale(w,h),x=SettingsLayout.floatPreviewX(w,h),y=SettingsLayout.floatPreviewY(w,h);
            check(k>.7f&&x>=SettingsLayout.FW_L&&x+w*k<=SettingsLayout.FW_R&&y+h*k<=SettingsLayout.FW_B-SettingsLayout.FW_CAPTION,"a 2 x 2 card at 보통 near its real size, inside the well");
            check(SettingsLayout.floatPreviewScale(20,10)==2,"a tiny window at most twice its size");
            check(SettingsLayout.floatHit(x+(124+30)*k,y+(64+30)*k,2,2,124,64)==SettingsLayout.F_CELL+3,"the bottom right preview cell is cell 4");
            float ws=4*124*1.5f,ks=SettingsLayout.floatPreviewScale(ws,64*1.5f);check(ks<1&&SettingsLayout.floatPreviewX(ws,96)>=SettingsLayout.FW_L,"a wide strip is scaled down to fit");}
        // the chooser sheet: tabs (자동 + 9 groups) on the left, up to 15 readings, graph buttons under them, 닫기
        for(int t=0;t<10;t++){float[] b=SettingsLayout.sheetTab(t);check(b[3]<=SettingsLayout.SH_B-10&&b[2]<SettingsLayout.S_GX,"tab "+t+" on the sheet, left of the readings");
            check(SettingsLayout.sheetHit((b[0]+b[2])/2,(b[1]+b[3])/2,10,15,4)==SettingsLayout.S_TAB+t,"tab "+t+" hits");}
        for(int i=0;i<SettingsLayout.S_MAX_VALUES;i++){float[] b=SettingsLayout.sheetValue(i);check(b[3]<SettingsLayout.S_GRAPH_Y-6&&b[1]>SettingsLayout.S_CELL_Y+64,"reading "+i+" between the cell preview and the graph buttons");
            check(b[2]-b[0]>=140&&b[3]-b[1]>=40,"reading "+i+" at least 140 x 40");
            check(SettingsLayout.sheetHit((b[0]+b[2])/2,(b[1]+b[3])/2,10,15,4)==SettingsLayout.S_VAL+i,"reading "+i+" hits");}
        for(int g=0;g<4;g++){float[] b=SettingsLayout.sheetGraph(g);check(b[3]-b[1]>=50&&b[2]-b[0]>=100&&b[2]<=SettingsLayout.SH_R-10&&b[3]<SettingsLayout.S_CLOSE_BOX[1],"graph button "+g+" big and on the sheet");
            check(SettingsLayout.sheetHit((b[0]+b[2])/2,(b[1]+b[3])/2,10,15,4)==SettingsLayout.S_GRAPH+g,"graph button "+g+" hits");}
        check(SettingsLayout.sheetHit(500,430,10,15,4)==SettingsLayout.S_IN&&SettingsLayout.sheetHit(620,430,10,15,4)==SettingsLayout.S_CLOSE,"닫기 alone: a value is the cell's at once");
        check(SettingsLayout.sheetHit(30,30,10,15,4)==-1&&SettingsLayout.sheetHit(300,440,10,15,4)==SettingsLayout.S_IN,"outside / empty sheet");
        check(SettingsLayout.sheetHit(300,124,10,2,4)==SettingsLayout.S_VAL&&SettingsLayout.sheetHit(300,170,10,2,4)==SettingsLayout.S_IN,"only the readings there are hit (2 readings: row 2 is empty)");
        // the shape sheet: 9 tiles, each big enough and hit by its middle
        for(int i=0;i<SettingsLayout.FORM_SLOTS.length;i++){float[] b=SettingsLayout.tile5(SettingsLayout.FORM_SLOTS[i]);check(b[2]<=SettingsLayout.F_SH_R-10&&b[0]>=SettingsLayout.F_SH_L+10&&b[3]<=SettingsLayout.SH_B-10&&b[2]-b[0]>=130&&b[3]-b[1]>=90,"shape tile "+i+" big and on the sheet");
            check(SettingsLayout.hitForm((b[0]+b[2])/2,(b[1]+b[3])/2,SettingsLayout.FORM_SLOTS)==i,"shape tile "+i+" hits");}
        {float[][] cells={{38,0,119,40},{119,0,200,40}};float w=206*1.5f,h=40*1.5f,k=SettingsLayout.floatPreviewScale(w,h),x=SettingsLayout.floatPreviewX(w,h),y=SettingsLayout.floatPreviewY(w,h);
            for(float[] cc:cells){cc[0]*=1.5f;cc[1]*=1.5f;cc[2]*=1.5f;cc[3]*=1.5f;}
            check(SettingsLayout.floatHit(x+150*1.5f*k,y+20*1.5f*k,w,h,cells)==SettingsLayout.F_CELL+1&&SettingsLayout.floatHit(x+10*k,y+20*k,w,h,cells)==-1,"a layout's cells hit by their rectangles, the gear ring is no cell");}
        // the skin sheet: 9 tiles on the sheet, each big enough and hit by its middle; outside the sheet closes
        for(int i=0;i<12;i++){float[] b=SettingsLayout.tile4(i);check(b[2]<=SettingsLayout.SH_R-10&&b[3]<=SettingsLayout.SH_B-10&&b[2]-b[0]>=130&&b[3]-b[1]>=100,"look tile "+i+" big and on the sheet");
            check(SettingsLayout.hit4((b[0]+b[2])/2,(b[1]+b[3])/2,12)==i,"look tile "+i+" hits");}
        check(SettingsLayout.hit4(30,30,12)==-2&&SettingsLayout.hit4(SettingsLayout.SH_L+4,SettingsLayout.SH_T+10,12)==-1,"outside closes, the sheet's edge does nothing");
        check(SettingsLayout.F_DN_NAMES.length==3&&SettingsLayout.SKIN_SHEET_DAY!=SettingsLayout.SKIN_SHEET&&SettingsLayout.SKIN_SHEET_DAY!=SettingsLayout.FORM_SHEET,"three choices, a day sheet of its own");
        // groups: 화면 · 주행 모드 · 플로팅 | 테마 · 차량 색 · 언어 | RPM · 엔진 사운드 · 효과음 | 진단 | 완료, a gap between groups
        check(SettingsLayout.CATS[SettingsLayout.SCREENS].equals("화면")&&SettingsLayout.CATS[SettingsLayout.MODE].equals("화면 옵션")&&SettingsLayout.CATS[SettingsLayout.FLOAT].equals("플로팅")
            &&SettingsLayout.CATS[SettingsLayout.THEME].equals("테마")&&SettingsLayout.CATS[SettingsLayout.PAINT].equals("차 · 번호판")&&SettingsLayout.CATS[SettingsLayout.LANG].equals("언어 · 단위")
            &&SettingsLayout.CATS[SettingsLayout.RPM].equals("RPM")&&SettingsLayout.CATS[SettingsLayout.SOUND].equals("엔진 사운드")&&SettingsLayout.CATS[SettingsLayout.FX].equals("알림음")
            &&SettingsLayout.CATS[SettingsLayout.DIAG].equals("진단")&&SettingsLayout.CATS[SettingsLayout.FONT].equals("글꼴"),"categories in their groups");
        // 글꼴 pane: every target inside the pane, tall enough, apart from the others, and hit by its own centre
        for(int t=SettingsLayout.FONT_UP;t<SettingsLayout.FONT_PICK+SettingsLayout.FONT_ROWS;t++){float[] b=SettingsLayout.fontBox(t);if(b==null)continue;
            check(b[0]>=SettingsLayout.PANE_L&&b[2]<=SettingsLayout.PANE_R&&b[1]>=SettingsLayout.TOP&&b[3]<=SettingsLayout.BOTTOM&&b[3]-b[1]>=40,"font target "+t+" inside the pane, tappable");
            check(SettingsLayout.fontHit((b[0]+b[2])/2,(b[1]+b[3])/2)==t,"font target "+t+" hits itself");
            for(int u=t+1;u<SettingsLayout.FONT_PICK+SettingsLayout.FONT_ROWS;u++){float[] o=SettingsLayout.fontBox(u);if(o==null)continue;
                check(b[2]<=o[0]||o[2]<=b[0]||b[3]<=o[1]||o[3]<=b[1],"font targets "+t+" and "+u+" apart");}}
        check(SettingsLayout.fontBox(SettingsLayout.FONT_PICK+SettingsLayout.FONT_ROWS-1)[3]<SettingsLayout.FB_T&&SettingsLayout.FS_B<SettingsLayout.FA_T&&SettingsLayout.FP_B<SettingsLayout.FS_T,"font list above its buttons, preview above the state, state above apply");
        check(SettingsLayout.fontHit(SettingsLayout.CAT_L+10,SettingsLayout.TOP+10)==-1&&SettingsLayout.count(SettingsLayout.FONT)==0,"the font pane is its own layout");
        check(SettingsLayout.PICK>SettingsLayout.DONE,"the chooser is not a category");
        float step=SettingsLayout.CAT_H+SettingsLayout.CAT_GAP;
        check(SettingsLayout.catTop(1)-SettingsLayout.catTop(0)==step&&SettingsLayout.catTop(3)-SettingsLayout.catTop(2)==step+SettingsLayout.GROUP_GAP
            &&SettingsLayout.catTop(SettingsLayout.RPM)-SettingsLayout.catTop(SettingsLayout.RPM-1)==step+SettingsLayout.GROUP_GAP&&(!SettingsLayout.NAVI_ON||SettingsLayout.catTop(SettingsLayout.NAVI)-SettingsLayout.catTop(SettingsLayout.NAVI-1)==step+SettingsLayout.GROUP_GAP&&SettingsLayout.catTop(SettingsLayout.DIAG)-SettingsLayout.catTop(SettingsLayout.NAVI)==step)
            &&SettingsLayout.catTop(SettingsLayout.FONT)-SettingsLayout.catTop(SettingsLayout.LANG)==step,"a gap before each group; 글꼴 in the 테마 group");
        check(SettingsLayout.CAT_H>=28,"categories tall enough to tap (28 since 내비 made thirteen rows; 31 with twelve)");
        check(SettingsLayout.NAVI_ALPHA==7&&SettingsLayout.NAVI_MAP==8&&SettingsLayout.NAVI_MINI==SettingsLayout.NAVI_HUD+1&&SettingsLayout.NAVI_SAFETY==SettingsLayout.NAVI_HUD+2&&SettingsLayout.NAVI_ALPHAS.length==SettingsLayout.NAVI_ALPHA_NAMES.length&&SettingsLayout.NAVI_ALPHAS[0]==255&&SettingsLayout.NAVI_PATCH_STATES.length==6&&SettingsLayout.CATS[SettingsLayout.NAVI].equals("내비"),"내비 pane: state, 설치, 원래대로, OSD, 안내 카드, 앞길 지도, 제한속도 · 카메라, opacity (opaque first)");
        // 효과음: the four sounds that are not the engine
        check(SettingsLayout.count(SettingsLayout.FX)==13+(SettingsLayout.TAPE_SOUND?1:0)+(SettingsLayout.GEAR_VOICE?1:0)&&SettingsLayout.FX_DRAG==SettingsLayout.FX_CLICK+1&&SettingsLayout.count(SettingsLayout.SOUND)==(SettingsLayout.ENGINE_SOUND?0:1)&&SettingsLayout.SOUND_REV==SettingsLayout.SOUND_BOOST+1&&SettingsLayout.SOUND_STEP_LAST==SettingsLayout.SOUND_BUBBLE&&SettingsLayout.SOUND_FAST==SettingsLayout.SOUND_STEP_LAST+1&&SettingsLayout.SOUND_BOOST==SettingsLayout.SOUND_YIELD+1&&SettingsLayout.SOUND_YIELD==SettingsLayout.SOUND_FAST+1,"effects pane, engine sound pane ends at 양보 and 속도 따라 키우기");
        // 차량 색 shown by colour family: every paint once
        {boolean[] seen=new boolean[CarPaint.IDS.length];check(SettingsLayout.PAINT_ORDER.length==CarPaint.IDS.length,"a slot per paint");
            for(int p:SettingsLayout.PAINT_ORDER){check(p>=0&&p<seen.length&&!seen[p],"paint "+p+" once");seen[p]=true;}
            check(CarPaint.IDS[SettingsLayout.PAINT_ORDER[0]].equals("white")&&CarPaint.IDS[SettingsLayout.PAINT_ORDER[4]].equals("blue")&&CarPaint.IDS[SettingsLayout.PAINT_ORDER[8]].equals("red"),"white first, blues from 5, reds from 9");}
        // 화면 list: drag by the grip, drop rows clamp, auto-scroll at the edges
        check(SettingsLayout.onGrip(SettingsLayout.PANE_L+10)&&!SettingsLayout.onGrip(SettingsLayout.PANE_L+SettingsLayout.THUMB_W+2)&&!SettingsLayout.onGrip(SettingsLayout.PANE_L-4),"grip = the thumbnail column");
        check(SettingsLayout.dropRow(SettingsLayout.TOP+1,0)==0&&SettingsLayout.dropRow(SettingsLayout.TOP-50,0)==0&&SettingsLayout.dropRow(SettingsLayout.BOTTOM+50,SettingsLayout.maxScreenScroll())==ClusterPicker.LISTED+1
            &&SettingsLayout.dropRow(SettingsLayout.TOP+SettingsLayout.SCREEN_ROW_H*1.5f,0)==1,"drop rows clamp to the list");
        check(SettingsLayout.screenRow(SettingsLayout.BOTTOM-1,SettingsLayout.maxScreenScroll())==ClusterPicker.LISTED+1,"the list has two rows more than screens: the favourites line and the 미사용 line");
        check(SettingsLayout.screenZone(SettingsLayout.upBtnL()+5)==1&&SettingsLayout.screenZone(SettingsLayout.downBtnL()+5)==2&&SettingsLayout.screenZone(SettingsLayout.upBtnL()-5)==4&&SettingsLayout.screenZone(SettingsLayout.useL()-20)==0
            &&SettingsLayout.useL()+SettingsLayout.USE_W<=SettingsLayout.upBtnL(),"▲, ▼ side by side; the 사용 chip left of them, no 맨 위로 (12-14 owner: the grip drags), the rest of the row nothing");
        check(SettingsLayout.autoScroll(SettingsLayout.TOP+5)<0&&SettingsLayout.autoScroll(SettingsLayout.BOTTOM-5)>0&&SettingsLayout.autoScroll(260)==0,"auto-scroll near the edges only");
        check(SettingsLayout.scrolls(SettingsLayout.SCREENS)&&!SettingsLayout.scrolls(SettingsLayout.SOUND)&&!SettingsLayout.scrolls(SettingsLayout.FX)&&!SettingsLayout.scrolls(SettingsLayout.RPM)&&!SettingsLayout.scrolls(SettingsLayout.THEME),"only the 화면 list scrolls");
        // 플로팅: size / transparency bars snap to their stops
        check(SettingsLayout.cols(SettingsLayout.THEME)==7&&SettingsLayout.itemW(SettingsLayout.THEME)>=80,"themes 7 across under the preview, tiles 80 wide");
        check(SettingsLayout.top(SettingsLayout.THEME,Theme.IDS.length-1)+SettingsLayout.itemH(SettingsLayout.THEME)<=SettingsLayout.BOTTOM&&SettingsLayout.itemH(SettingsLayout.THEME)>=44,"20 themes fit without scrolling, rows still tappable");
        // − / + rows: wide buttons, a gap goes to the nearer one, the value and the name do nothing, [기본값] resets
        {float m=SettingsLayout.stepMinusL(),p=SettingsLayout.stepPlusL(),w=SettingsLayout.STEP_W;
            check(SettingsLayout.stepZone(m+w/2)==1&&SettingsLayout.stepZone(p+w/2)==2&&SettingsLayout.stepZone(m-6)==1,"− and + by their centres, a little left of − is −");
            check(SettingsLayout.stepZone((m+w+p)/2-1)==1&&SettingsLayout.stepZone((m+w+p)/2+1)==2,"the gap between goes to the nearer button");
            check(SettingsLayout.stepZone(m-60)==-1&&SettingsLayout.stepZone(SettingsLayout.PANE_L+30)==-1&&SettingsLayout.stepZone(SettingsLayout.defL()+SettingsLayout.DEF_W/2)==0,"the value and the name do nothing, the [기본값] chip resets");
            check(w>=64&&SettingsLayout.STEP_H>=40&&SettingsLayout.STEP_H<SettingsLayout.itemH(SettingsLayout.RPM),"buttons at least 64 x 40, lower than a row");}
        System.out.println("PASS "+checks+" settings layout checks");
    }
}
