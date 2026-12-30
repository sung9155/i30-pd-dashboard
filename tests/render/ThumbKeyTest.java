package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

/** 화면 list's previews kept on the disk (owner 12-24): 1. the car's values, clock and records never reach a picture; 2. every setting
 *  that changes a picture changes its key (lookKey, screenKey), and one the phone and car share (CarOutlet.SYNC) that is not tried here
 *  fails the test; 3. a stored picture is the drawn one, px for px, and is written once; 4. a cut, changed or foreign file is not shown. */
public final class ThumbKeyTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static Object get(Object o,String name)throws Exception{java.lang.reflect.Field f=PitRenderer.class.getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    static final int N=ClusterPicker.COUNT;
    static OverviewLayout ov=new OverviewLayout();static Telemetry live=new Telemetry();static int target;static boolean c12;
    static int[] px(Bitmap b){int w=b.getWidth(),h=b.getHeight();int[] a=new int[w*h];b.getPixels(a,0,w,0,0,w,h);return a;}
    /** Every preview made anew by a list opened now; null: the screen has none. frames[0]: the frames it took. */
    static int[][] list(int[] frames)throws Exception{
        PitRenderer p=new PitRenderer();p.setOverviewLayout(ov);p.clock12=c12;p.setPicker(true,true,0);p.setSettings(SettingsLayout.SCREENS,"ko",-1,new int[]{-1,-1,-1});
        int n=0;long end=System.currentTimeMillis()+20000;
        do{p.draw(new Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()),800,480,false,live,3_000_000+n,target,false,null);n++;if(PitRenderer.thumbDisk!=null)PitRenderer.thumbDisk.settle();}while(p.previewsPending()&&System.currentTimeMillis()<end);
        check(!p.previewsPending(),"previews never all made");
        if(frames!=null)frames[0]=n;
        Bitmap[] t=(Bitmap[])get(p,"thumbs");int[][] o=new int[N][];for(int s=0;s<N;s++)if(t[s]!=null)o[s]=px(t[s]);return o;
    }
    /** The same pictures without a list (the settings' loop: no page drawn around them); 0 for the two that are a name. */
    static int[][] shots()throws Exception{
        PitRenderer p=new PitRenderer();p.setOverviewLayout(ov);p.clock12=c12;frameOf(p);int w=(Integer)get(p,"TW"),h=(Integer)get(p,"TH");int[][] o=new int[N][];
        for(int s=0;s<N;s++){Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.RGB_565);Canvas c=new Canvas(b);c.drawColor(Theme.current().map(PitRenderer.BG));EcoCluster.ready();p.picture(c,s,w,w*428/800f);o[s]=px(b);}
        return o;
    }
    /** -Dvn.out=DIR: the screens large, to look at. */
    static void big(String tag)throws Exception{
        String out=System.getProperty("vn.out");if(out==null)return;
        for(int s=0;s<N;s++){PitRenderer p=new PitRenderer();p.setOverviewLayout(ov);frameOf(p);BufferedImage i=new BufferedImage(800,428,BufferedImage.TYPE_INT_RGB);if(s==ClusterPicker.DRAG||s==ClusterPicker.ECO)EcoCluster.ready();p.picture(new Canvas(i.createGraphics()),s,800,428);javax.imageio.ImageIO.write(i,"png",new java.io.File(out,"s"+s+"-"+tag+".png"));}
    }
    static void frameOf(PitRenderer p){p.draw(new Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()),800,480,false,live,3_000_000,target,false,null);}
    /** Every screen's first look, or its second (coins, 전체 화면, 휠 다이노). */
    static void base(boolean second){for(int sc:PitRenderer.LOOK_SCREENS)PitRenderer.look(sc,!second?0:sc==ClusterPicker.POWER?4:1);EcoCluster.coins=MusicCluster.full=second;car();}
    static long[] keys(){ClusterKit.clock12=c12;Look.sync(DayNight.HOLD.night);long[] k=new long[N+1];k[N]=PitRenderer.lookKey(live.profile(),target);for(int s=0;s<N;s++)k[s]=PitRenderer.screenKey(s,live.profile(),ov);return k;}
    static String diff(int[][] a,int[][] b){StringBuilder o=new StringBuilder();for(int s=0;s<N;s++)if(!Arrays.equals(a[s],b[s])){int n=0;for(int i=0;i<a[s].length;i++)if(a[s][i]!=b[s][i])n++;o.append(' ').append(ClusterPicker.NAMES[s]).append(':').append(n);}return o.toString();}

    /** A setting: what it sets (on), and back (off). none: pictures do not follow it (checked: they must not). */
    interface Set{void to(boolean on);}
    static final List<String> names=new ArrayList<String>();static final List<Set> sets=new ArrayList<Set>();
    static void add(String key,Set s){names.add(key);sets.add(s);}
    static Set look(final int screen,final int v){return new Set(){public void to(boolean on){PitRenderer.look(screen,on?v:0);}};}
    static void fill(){
        add("theme",new Set(){public void to(boolean on){Theme.select(on?"red":"n");}});
        add("mode_color",new Set(){public void to(boolean on){Theme.mode(on?1:-1);}});
        add("mode_theme mode_theme_eco mode_theme_sport",new Set(){public void to(boolean on){Theme.modeThemeOn=on;Theme.show(on?Theme.forMode(3):null);}});
        add("car_paint",new Set(){public void to(boolean on){CarPaint.select(on?"red":"blue");}});
        add("sky_8bit",new Set(){public void to(boolean on){Weather.selectSky(on?"cloudy":"auto");}});
        add("torque_unit",new Set(){public void to(boolean on){Telemetry.setTorqueUnit(on?1:0);}});
        add("grade_unit",new Set(){public void to(boolean on){Telemetry.setGradeUnit(on?1:0);}});
        add("rpm_step",new Set(){public void to(boolean on){RpmText.set(on?RpmText.next():RpmText.DEFAULT);}});
        add("clock_12h",new Set(){public void to(boolean on){c12=on;}});
        add("shift_target",new Set(){public void to(boolean on){target=on?4500:0;}});
        add("redline",new Set(){public void to(boolean on){VehicleProfile.setRedline(on?5500:0);}});
        for(int i=0;i<PitRenderer.LOOK_SCREENS.length;i++)for(int v=1;v<14;v++){int s=PitRenderer.LOOK_SCREENS[i];PitRenderer.look(s,v);boolean own=PitRenderer.look(s)==v;PitRenderer.look(s,0);
            if(own&&(v<4||v==13))add(PitRenderer.lookKey(s),look(s,v));}
        add(PitRenderer.AUDIO_OWN,new Set(){public void to(boolean on){PitRenderer.look(ClusterPicker.CARAUDIO,0);PitRenderer.audioOwn(on?1:0);}});
        add("eco_coins",new Set(){public void to(boolean on){EcoCluster.coins=on;}});
        add("eco_coins eco_price",new Set(){public void to(boolean on){EcoCluster.coins=on;EcoCluster.prices[0]=on?2000:0;}});
        add("lambda_down_always",new Set(){public void to(boolean on){LambdaCluster.downAlways=on;}});
        add("eco_l100",new Set(){public void to(boolean on){EcoCluster.l100=on;}});add("eco_vsavg",new Set(){public void to(boolean on){EcoCluster.vsAvg=on;}});
        add("eco_goal",new Set(){public void to(boolean on){EcoCluster.goal=on?150:0;}});add("eco_grade",new Set(){public void to(boolean on){EcoCluster.grade=on?1:0;}});
        add("language",new Set(){public void to(boolean on){UiText.configure(on?"en":"ko","en");}});
        add("lyric_size",new Set(){public void to(boolean on){MusicCluster.lyricSize=on?3:1;}});add("lyric_color",new Set(){public void to(boolean on){AlbumColor.on=!on;}});
        add("music_full",new Set(){public void to(boolean on){MusicCluster.full=on;}});
        add(PlatePixels.NARROW_KEY,new Set(){public void to(boolean on){PlatePixels.narrow=on?"12가3456":"";}});
        add(OverviewLayout.KEY,new Set(){public void to(boolean on){ov=new OverviewLayout();if(on)ov.on(ov.signalAt(ov.count()-1),false);}});
        add("overview_style_",new Set(){public void to(boolean on){ov=new OverviewLayout();if(on)for(int i=0;i<Telemetry.LABELS.length;i++)try{ov.style(i,1);}catch(IllegalArgumentException e){/* none */}}});
        for(int l=0;l<Tiles.KEYS.length;l++){final int k=l;add("tile_"+Tiles.KEYS[l],new Set(){public void to(boolean on){for(int i=0;i<Tiles.picked[k].length;i++)Tiles.picked[k][i]=on?Telemetry.BAT_VOLTAGE:-1;}});}
        add("power_line",new Set(){public void to(boolean on){RaceRenderer.powerLine=on;}});
        add("power_bars",new Set(){public void to(boolean on){PowerBand.onBars=on;}});
        add("shift_cold_rpm",new Set(){public void to(boolean on){ColdRpm.rpm=on?ColdRpm.clamp(3000):ColdRpm.DEFAULT;}});
        add("dyno_mass dyno_k dyno_sheet dyno_pin",new Set(){public void to(boolean on){VirtualDyno.configure(on?1500:VirtualDyno.MASS_DEFAULT,on?93:VirtualDyno.K_DEFAULT,on?"2000:80,4000:150,6000:204":"","0");if(!on)PitRenderer.look(ClusterPicker.POWER,0);else PitRenderer.look(ClusterPicker.POWER,4);}});
        for(final VehicleProfile.Fuel f:VehicleProfile.Fuel.values())for(final VehicleProfile.Trans t:VehicleProfile.Trans.values())for(final boolean tb:new boolean[]{true,false}){if(f==VehicleProfile.Fuel.DIESEL&&(!tb||t.ordinal()>1)||!tb&&t!=VehicleProfile.Trans.AT)continue;
            add("car "+f+" "+t+(tb?"":" NA"),new Set(){public void to(boolean on){live.as=on?VehicleProfile.of(f,t,tb):null;}});}
        add("car_product",new Set(){public void to(boolean on){CarModel.use(on?"ad_kr":"pd_kr");}});
        add("night",new Set(){public void to(boolean on){DayNight.HOLD.night=on;Look.sync(on);}});
    }
    /** Shared settings no preview draws, and why. */
    static final String[] NOT_DRAWN={"header_logo","header_logo_n",   // the header: a preview is the body
        "speed_cal","speed_cal_ratio","speed_cal_samples",   // the car's speed: a preview has the example's
        LyricSync.KEY,LyricSync.ALL_KEY,PlatePixels.WIDE_KEY,"screen_fx"};   // the lyrics' time; 내 차 · 네온 드라이브 are names; the entrances

    /** The drive goes on: what a screen could read by itself is other than at the first pictures. */
    static void drive()throws Exception{
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("GMT+7"));
        GpsFix.set(37,127,5);Records.store(new Records.Store(){java.util.HashMap<String,String> m=new java.util.HashMap<String,String>();public String get(String k){return m.get(k);}public void put(String k,String v){m.put(k,v);}public void clear(){m.clear();}});
        for(String k:new String[]{"0-100","launch100","zero100"})Records.add(k,8.12f);
        TripSummary.driveKm=88;TripSummary.sumKm=88;TripSummary.sumFuelKm=88;TripSummary.sumFuelL=7;Wx.level=2;Wx.night=true;
        for(int i=0;i<4000;i++)PowerCurve.shared().learn(i*100L,1500+i%50*100,200,120,90,90);
        Telemetry.Sample[] ex=Example.data(VehicleProfile.PETROL_DCT).snapshot(Example.NOW);
        for(int k=0;k<60;k++){long t=2_990_000+k*150;for(int i=0;i<ex.length;i++)if(ex[i]!=null&&ex[i].valid)live.tm(i,ex[i].value*(1.1f+k%5*.05f),true,t);live.tm(0,3000+k*20,true,t);live.tm(7,60+k,true,t);live.tm(Telemetry.FUEL_RATE,9,true,t);CarEngine.stats.update(live.snapshot(t),t);}
        ClusterKit.artwork=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);ClusterKit.artwork.eraseColor(0xffff8800);ClusterKit.driving=true;ColdRpm.shown=3000;EcoCluster.hintDone=true;NewMarks.quiet=false;
        MaintenanceCluster.detail=true;PowerCluster.dynoSel=5;VirtualDyno.pulling=true;Telemetry.speedScale=1.3f;Telemetry.peak(Telemetry.POWER).take(77,2222);
        // every screen itself, on the car's values
        for(int s=1;s<N;s++){PitRenderer q=new PitRenderer();q.setSymmetric(s>ClusterPicker.F1);q.setPage(s>ClusterPicker.F1?ClusterPicker.page(s):0);
            for(int k=0;k<3;k++)q.draw(new Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()),800,480,s==ClusterPicker.F1,live,2_999_000+k*200,0,false,null);}
    }
    static Bitmap pic(int rgb){Bitmap b=Bitmap.createBitmap(428,480,Bitmap.Config.ARGB_8888);b.eraseColor(rgb);return b;}
    static void car(){EcoCluster.CAR=pic(0xff808080);EcoCluster.PAINT=pic(0xffc0c0c0);}

    public static void main(String[] a)throws Exception{
        UiText.configure("ko","en");EcoCluster.grade=0;DayNight.HOLD.night=false;car();fill();
        int[][] first=list(null);
        String d=diff(first,list(null));check(d.length()==0,"two lists in a row differ:"+d);
        base(true);int[][] second=shots();base(false);
        big("a");drive();car();big("b");d=diff(first,list(null));check(d.length()==0,"the car's values are in the pictures:"+d);
        base(true);d=diff(second,shots());base(false);check(d.length()==0,"the car's values are in the second looks' pictures:"+d);

        // 2. settings and keys
        TreeSet<String> tried=new TreeSet<String>();for(String n:names)tried.addAll(Arrays.asList(n.split(" ")));
        for(String k:CarOutlet.SYNC)check(tried.contains(k)||Arrays.asList(NOT_DRAWN).contains(k),"a shared setting this test does not try: "+k+" (in a preview's key, or NOT_DRAWN)");
        for(int l=0;l<PitRenderer.LOOK_SCREENS.length;l++)check(tried.contains(PitRenderer.lookKey(PitRenderer.LOOK_SCREENS[l])),"a look not tried");
        StringBuilder miss=new StringBuilder(),table=new StringBuilder();
        for(int base=0;base<2;base++){   // on every screen's first look, then on its second (coins, 전체 화면, 휠 다이노)
            base(base==1);final int[][] was=shots();final long[] k0=keys();
            for(int i=0;i<sets.size();i++){String nm=names.get(i);
                if(base==1&&(nm.endsWith("_look")||nm.endsWith("_style")||nm.contains("coins")||nm.equals("power_view")||nm.equals("maint_tab")||nm.equals("cassette_needles")||nm.equals("music_full")||nm.equals(PitRenderer.AUDIO_OWN)))continue;   // the base itself
                sets.get(i).to(true);car();int[][] p=shots();long[] k=keys();sets.get(i).to(false);if(base==1)PitRenderer.look(ClusterPicker.POWER,4);car();check(Arrays.equals(k0,keys()),nm+" not put back");
                int n=0;String one="";for(int s=0;s<N;s++)if(!Arrays.equals(was[s],p[s])){n++;one=ClusterPicker.NAMES[s];if(k[s]==k0[s]&&k[N]==k0[N])miss.append("\n  ").append(nm).append(" -> ").append(ClusterPicker.NAMES[s]);}
                table.append(base==0?"":"2: ").append(nm).append(" | ").append(n).append(n==1?" ("+one+")":"").append(k[N]!=k0[N]?" | look":" | screen").append('\n');
            }
        }
        base(false);
        if(System.getProperty("vn.table")!=null)System.out.print(table);
        check(miss.length()==0,"a setting changes a picture but not its key:"+miss);
        d=diff(first,list(null));check(d.length()==0,"pictures after the settings are back:"+d);

        // 3. the disk
        first=list(null);
        java.io.File root=java.nio.file.Files.createTempDirectory("thumbs").toFile();new java.io.File(root,"0123-old").mkdirs();java.io.File old=new java.io.File(root,"0123-old/s1.565");java.nio.file.Files.write(old.toPath(),new byte[9]);
        int kept=-2;for(int[] x:first)if(x!=null)kept++;   // 내 차 · 네온 드라이브 are a name: not kept
        ThumbDisk disk=PitRenderer.thumbDisk=new ThumbDisk(root,"build 1",3);
        check(disk.reads==0&&root.list().length==1,"files touched before the list asks");
        int[] f=new int[1];d=diff(first,list(f));check(d.length()==0,"drawn with the disk on:"+d);int made=disk.writes;disk.settle();made=disk.writes;
        check(!old.exists(),"another build's previews kept");check(made==kept&&disk.reads==0,"written "+made);
        ThumbDisk again=PitRenderer.thumbDisk=new ThumbDisk(root,"build 1",3);int[] g=new int[1];
        d=diff(first,list(g));again.settle();check(d.length()==0,"a stored picture differs from the drawn one:"+d);check(again.writes==0&&again.reads==kept,"the second start wrote "+again.writes+", read "+again.reads);
        long bytes=0;java.io.File[] fs=root.listFiles()[0].listFiles();for(java.io.File x:fs)bytes+=x.length();
        // 4. broken files: each drawn again, right, and written once
        java.util.Arrays.sort(fs);byte[] b=java.nio.file.Files.readAllBytes(fs[0].toPath());
        java.nio.file.Files.write(fs[0].toPath(),Arrays.copyOf(b,b.length/2));java.nio.file.Files.write(fs[1].toPath(),new byte[0]);
        b=java.nio.file.Files.readAllBytes(fs[2].toPath());b[b.length-5]^=1;java.nio.file.Files.write(fs[2].toPath(),b);
        java.nio.file.Files.copy(fs[4].toPath(),fs[3].toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);   // another screen's
        ThumbDisk br=PitRenderer.thumbDisk=new ThumbDisk(root,"build 1",3);d=diff(first,list(null));br.settle();check(d.length()==0,"a broken file shown:"+d);check(br.writes==4,"broken files written again: "+br.writes);
        // looks: kept up to 3, back to a kept one writes nothing
        for(String t:new String[]{"red","n","wine","n","red","copper"}){Theme.select(t);list(null);}Theme.select("n");br.settle();   // copper: the first made (n) goes
        check(root.list().length==3,"looks kept: "+root.list().length);check(br.writes==4+3*kept,"written over the looks: "+br.writes);
        // no folder to write to: drawn as before
        java.io.File none=new java.io.File(root,"file");java.nio.file.Files.write(none.toPath(),new byte[1]);PitRenderer.thumbDisk=new ThumbDisk(none,"build 1",3);
        d=diff(first,list(null));check(d.length()==0,"without a folder:"+d);
        PitRenderer.thumbDisk=null;for(java.io.File x:root.listFiles()){java.io.File[] in=x.listFiles();if(in!=null)for(java.io.File y:in)y.delete();x.delete();}root.delete();
        System.out.println("PASS ThumbKeyTest ("+sets.size()+" settings, "+kept+" pictures "+bytes/1024+" KB a look; frames "+f[0]+" drawn, "+g[0]+" stored)");
    }
}
