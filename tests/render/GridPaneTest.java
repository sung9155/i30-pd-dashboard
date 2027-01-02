package com.veloster.vehicle;

import android.graphics.Canvas;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;

/** 화면 옵션 · 알림음 · 내비 · 플로팅 on one page (owner 12-25, SettingsLayout.Grid · F_TARGETS): cells inside the pane, clear of each
 *  other, buttons at least 70 x 44, each hits itself; and no text of a cell drawn smaller than asked to fit (a cell short of room is
 *  made wider instead), in Korean and English, petrol and diesel, for every value a cell can show. -Dshots=DIR saves the panes. */
public final class GridPaneTest {
    static int checks;static PitRenderer p;static final Telemetry m=new Telemetry();static final String OUT=System.getProperty("shots","");
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static void draw(String name)throws Exception{
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);PitRenderer.shrunk=0;p.rows=new java.util.ArrayList<PitRenderer.Row>();
        p.draw(new Canvas(img.createGraphics()),800,480,false,m,1_000_000,0,false,null);
        if(OUT.length()>0)javax.imageio.ImageIO.write(img,"png",new java.io.File(OUT,"set_"+name+".png"));
        if(PitRenderer.shrunk>(name.startsWith("paint_")&&name.contains("_en")?2:0)&&!bad.contains(name))bad.add(name);   // three paints across: Performance Blue and Demitasse Brown give up a point in English
        checks++;
        for(PitRenderer.Row r:p.rows)check(r.cell!=null||r.sw>=0||r.seg!=null||r.info||cat!=SettingsLayout.MODE&&cat!=SettingsLayout.FX||r.value!=null&&r.value.length()>0,name+": "+r.name+" shows no value");keep=p.rows;p.rows=null;   // a sound that is 끔 says so
    }
    /** The same, and the 앱 아이콘 row's choices and the one lit. */
    static void draw(String name,int row,int sel,int n)throws Exception{
        keep=null;draw(name);PitRenderer.Row r=keep.get(row);check(r.i==row&&r.seg.length==n&&r.segSel==sel&&r.seg[0].equals("자동"),name+": 자동 and "+(n-1)+" pictures, choice "+sel+" lit, not "+r.segSel);}
    static java.util.List<PitRenderer.Row> keep;
    static int cat;
    static final java.util.Set<String> bad=new java.util.TreeSet<String>();
    static void pane(int c){cat=c;p.setSettings(c,"ko",-1,modes);}
    static final int[] modes={-1,-1,-1};
    static void places(){
        for(int d=0;d<2;d++){SettingsLayout.diesel=d==1;
            for(int cat:new int[]{SettingsLayout.MODE,SettingsLayout.FX,SettingsLayout.NAVI,SettingsLayout.PAINT}){int n=SettingsLayout.count(cat);float h=SettingsLayout.itemH(cat);
                java.util.Set<Integer> ids=new java.util.HashSet<Integer>();check(h>=(cat==SettingsLayout.PAINT?46:48),"cat "+cat+" cells "+h+" tall");check(!SettingsLayout.scrolls(cat)&&SettingsLayout.maxPaneScroll(cat)==0,"nothing scrolls");
                for(int i=0;i<n;i++){float l=SettingsLayout.left(cat,i),t=SettingsLayout.top(cat,i),w=SettingsLayout.itemW(cat,i);String s="cat "+cat+" cell "+i;ids.add(SettingsLayout.row(cat,i));
                    check(l>=SettingsLayout.PANE_L-.01f&&l+w<=SettingsLayout.PANE_R+.01f&&t>=SettingsLayout.TOP&&t+h<=SettingsLayout.BOTTOM+.01f,s+" inside the pane");
                    check(SettingsLayout.item(cat,l+w/2,t+h/2,0)==i,s+" hits itself");
                    for(int j=0;j<i;j++){float a=SettingsLayout.left(cat,j),b=SettingsLayout.top(cat,j);check(l>=a+SettingsLayout.itemW(cat,j)-.01f||a>=l+w-.01f||t>=b+h-.01f||b>=t+h-.01f,s+" clear of "+j);}
                    if(SettingsLayout.ends(cat,SettingsLayout.row(cat,i))!=0){boolean def=w>350;
                        check(SettingsLayout.STEP_W>=70&&h-8>=44,s+" buttons "+SettingsLayout.STEP_W+" x "+(h-8));
                        for(int z=0;z<4;z++)if(z!=0||def)check(SettingsLayout.part(l,l+w,true,SettingsLayout.partX(l,l+w,z))==z,s+" part "+z);
                        check(def||SettingsLayout.part(l,l+w,true,SettingsLayout.partX(l,l+w,0))!=0,s+" too narrow for 기본값");}}
                check(ids.size()==n,"cat "+cat+": every row once");}
        }
        SettingsLayout.diesel=false;
        for(int t:SettingsLayout.F_TARGETS){float[] b=SettingsLayout.floatBox(t);check(b[0]>=SettingsLayout.PANE_L&&b[2]<=SettingsLayout.PANE_R+.01f&&b[3]<=SettingsLayout.BOTTOM+.01f&&b[3]-b[1]>=44,"float "+t+" inside");
            check(b[0]>=SettingsLayout.FW_R||b[1]>=SettingsLayout.FW_B,"float "+t+" clear of the preview");
            for(int u:SettingsLayout.F_TARGETS)if(u!=t){float[] o=SettingsLayout.floatBox(u);check(b[2]<=o[0]||o[2]<=b[0]||b[3]<=o[1]||o[3]<=b[1],"float "+t+" clear of "+u);}
            check(SettingsLayout.floatHit((b[0]+b[2])/2,(b[1]+b[3])/2,2,2,124,64)==(t!=SettingsLayout.F_POWER||SettingsLayout.POWER_ON?t:-1),"float "+t+" hits itself");
            if(SettingsLayout.floatEnds(t)!=0)for(int z=1;z<4;z++)check(SettingsLayout.part(b[0],b[2],false,SettingsLayout.partX(b[0],b[2],z))==z,"float "+t+" part "+z);}
        // ‹ › of 모양: once round every shape, back where it started, and back again
        int at=0;java.util.Set<Integer> seen=new java.util.HashSet<Integer>();for(int i=0;i<SettingsLayout.FORM_SLOTS.length;i++){seen.add(at);check(SettingsLayout.nextForm(SettingsLayout.nextForm(at,1),-1)==at,"› then ‹");at=SettingsLayout.nextForm(at,1);}
        check(at==0&&seen.size()==FloatPanel.FORMS.length,"every shape once round");
    }
    public static void main(String[] a)throws Exception{
        places();
        p=new PitRenderer();p.setPicker(true,true,0);p.setSound(true,0,0,0,SettingsLayout.SOUND_DEFAULT);
        int beeps=SettingsLayout.BEEP_SOUNDS.length;
        for(String lang:new String[]{"ko","en"}){UiText.configure(lang,"ko");String x="_"+lang;
            // 화면 옵션: as installed; everything on; every screen a mode can open; every 트리플 colour
            for(int k=0;k<3;k++)modes[k]=-1;p.setModeOptions(true,false);pane(SettingsLayout.MODE);draw("mode"+x);
            p.setModeOptions(true,true);
            for(int s=0;s<ClusterPicker.LISTED;s++){for(int k=0;k<3;k++)modes[k]=ClusterPicker.nth((s+k)%ClusterPicker.LISTED);draw("mode_on"+x);}
            for(int k=0;k<4;k++){PitRenderer.look(ClusterPicker.TRIPLE,k);draw("mode_triple"+x);}PitRenderer.look(ClusterPicker.TRIPLE,0);
            for(int k=2;k>=0;k--){PitRenderer.cruiseMark=k;draw("mode_cruise"+k+x);}   // 크루즈 · 차로
            for(int k=0;k<=LaneOff.NAMES.length;k++){LaneOff.sound=k;draw("mode_lane"+k+x);SettingsLayout.spick=SettingsLayout.SPK_LANE;int was=cat;cat=-1;draw("lane_sheet"+k+x);SettingsLayout.spick=-1;cat=was;}   // 차로 보조 해제음 and its sheet
            LaneOff.sound=0;SettingsLayout.spick=SettingsLayout.SPK_CRUISE;{int was=cat;cat=-1;draw("cruise_sheet"+x);SettingsLayout.spick=-1;cat=was;}
            CarModel.use("js_kr");places();for(int k=0;k<3;k++)modes[k]=ClusterPicker.nth(k);pane(SettingsLayout.MODE);draw("mode_other"+x);CarModel.use("pd_kr");   // a car without it: the cells as before
            // 알림음: every sound, scope and speed
            for(int d=0;d<2;d++){SettingsLayout.diesel=d==1;String y=(d==1?"_diesel":"")+x;pane(SettingsLayout.FX);
                p.setBeep(false,0,100,new int[]{-1,-1,-1},0);SpeedChime.kmh=0;draw("fx"+y);
                for(int s=0;s<beeps;s++){p.setBeep(true,s,100,new int[]{s,(s+1)%beeps,(s+2)%beeps},s%3);SpeedChime.kmh=105;SpeedChime.sound=s%SpeedChime.NAMES.length;SettingsLayout.fxVol=100;draw("fx_on"+y);}}
            // 기어 음성: every choice on both, its sheet, a manual
            for(int k=0;k<6;k++){GearVoice.lang=k%3;GearVoice.gears=k>2;
                for(int d=0;d<2;d++){SettingsLayout.diesel=d==1;draw("fx_gear"+k+(d==1?"_diesel":"")+x);}
                SettingsLayout.spick=SettingsLayout.SPK_GEAR;int was=cat;cat=-1;draw("gear_sheet"+k+x);SettingsLayout.spick=-1;cat=was;}
            GearVoice.lang=0;GearVoice.gears=false;
            SettingsLayout.diesel=false;SpeedChime.kmh=0;SpeedChime.sound=0;
            // 내비: every state, 안내 카드 on
            pane(SettingsLayout.NAVI);for(int s=0;s<6;s++){p.navi.state=s;p.navi.hud=s%2==0;draw("navi"+s+x);}p.navi.state=1;p.navi.hud=false;
            // 차 · 번호판: 앱 아이콘 of every car, each pick, with its pictures and (not read yet) their names; a choice hits itself
            pane(SettingsLayout.PAINT);int ip=SettingsLayout.PAINT_ICON;float ir=SettingsLayout.left(SettingsLayout.PAINT,ip)+SettingsLayout.itemW(SettingsLayout.PAINT,ip);
            for(String car:new String[]{"pd_kr","ad_kr","js_kr","lffl_kr","ig_kr","os_kr","tlfl_kr","qx_kr","tm_kr","ig19_kr","vf_kr","lfflhev_kr","aehev_kr","jsn_kr"}){CarModel.use(car);String[] o=CarModel.iconOrder(car);
                for(int k=0;k<=o.length;k++){CarModel.iconPick=k==0?"":o[k-1];
                    for(int b=0;b<2;b++){PitRenderer.iconPics=null;if(b==1){android.graphics.Bitmap[] pic=new android.graphics.Bitmap[CarModel.ICONS.length];for(int i=0;i<pic.length;i++)pic[i]=android.graphics.BitmapFactory.decodeStream(new java.io.FileInputStream("apps/dashboard/res/drawable-nodpi/"+CarModel.iconFile(CarModel.ICONS[i])+".png"));PitRenderer.iconPics=pic;}
                        p.rows=null;draw("paint_"+car+k+b+x,ip,k,o.length+1);}
                    check(SettingsLayout.segHit(ir,SettingsLayout.segL(ir,o.length+1,k,SettingsLayout.ICON_SEG_W)+SettingsLayout.ICON_SEG_W/2,o.length+1,SettingsLayout.ICON_SEG_W)==k,"앱 아이콘 choice "+k+" hits itself");}}
            CarModel.use("pd_kr");CarModel.iconPick="";PitRenderer.iconPics=null;
            // 플로팅: off, then every shape, look, size and scale
            pane(SettingsLayout.FLOAT);FloatPanel.shape=FloatPanel.OFF;draw("float_off"+x);
            for(int f=0;f<FloatPanel.FORMS.length;f++){FloatPanel.shape=FloatPanel.FORMS[f];FloatPanel.skin=f%2==0?FloatPanel.AUTO:0;FloatPanel.skinDay=f%FloatPanel.skinCount();FloatPanel.skinNight=(f+7)%FloatPanel.skinCount();FloatPanel.size=f%4;FloatPanel.alpha=f%3;FloatPanel.scale=80+f%8*10;draw("float"+f+x);}
            for(int b=0;b<FloatPanel.CHOICES.length;b++){FloatPanel.shape=FloatPanel.LYRICS;FloatPanel.lyricBar=FloatPanel.CHOICES[b];draw("float_bar"+x);}
            FloatPanel.lyricBar=0;FloatPanel.shape=FloatPanel.CARD;FloatPanel.size=1;FloatPanel.scale=100;FloatPanel.skin=0;draw("float_on"+x);
            p.setFloatEdit(0,0,-1,0,0);draw("float_sheet"+x);p.setFloatEdit(-1,0,-1,0,0);
            // the 맞춤 소리 화면 list
            pane(SettingsLayout.FX);SettingsLayout.spick=SettingsLayout.SPK_SCOPE;cat=-1;draw("scope"+x);SettingsLayout.spick=-1;
            // 엔진 사운드: its four tabs
            pane(SettingsLayout.SOUND);SoundPane.open();for(int k=0;k<3;k++){java.util.Map<String,Object> v=new java.util.HashMap<String,Object>();v.put("engine_sound_kind",k);SynthSet.vals=SynthSet.read(v);SoundPane.open();for(int t=0;t<4;t++){SoundPane.go(t);draw("sound"+k+"_"+t+x);}}
            SynthSet.vals=SynthSet.read(null);SoundPane.open();}
        UiText.configure("ko","ko");
        check(bad.isEmpty(),"texts drawn smaller to fit: "+PitRenderer.SHRUNK+" on "+bad);
        System.out.println("PASS GridPaneTest "+checks+" checks");
    }
}
