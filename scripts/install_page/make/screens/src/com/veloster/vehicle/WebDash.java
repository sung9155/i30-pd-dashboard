package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSExport;
import org.teavm.jso.JSObject;

/** The car app's own dashboard renderer in a web page: the install guide's 화면 둘러보기. Values come from the page (a hand-driven
 *  model), never from a car. */
public final class WebDash {
    private static PitRenderer r;private static final Telemetry m=new Telemetry();private static final MediaState media=new MediaState();private static LapTimer lap;
    private static int shown=-1;private static final GaugeLayout GAUGE=new GaugeLayout();private static final GraphLayout GRAPH=new GraphLayout();
    private static AmpSpectrum spec;private static final byte[] FFT=new byte[1024],WAVE=new byte[1024];
    public static void main(String[] a){}
    @JSExport public static void init(String lang){
        com.veloster.i18n.UiText.configure(lang,lang);
        DayNight.oemDim=1;DayNight.HOLD.night=false;PitRenderer.screenFx=true;
        LambdaCluster.FACE=android.graphics.Typeface.createFromFile("chakra_petch_medium.ttf");LambdaCluster.FACE_BOLD=android.graphics.Typeface.createFromFile("chakra_petch_bold.ttf");
        ClusterKit.ASSETS=new android.content.res.AssetManager();
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("local"));   // the visitor's: TeaVM drops the detected one
        r=new PitRenderer();lap=new LapTimer();r.setLap(lap);
    }
    @JSExport public static void lang(String lang){com.veloster.i18n.UiText.configure(lang,lang);r.trim();}
    @JSExport public static int count(){return ClusterPicker.COUNT;}
    @JSExport public static boolean has(int s){return ClusterPicker.has(s);}
    @JSExport public static String name(int s){return com.veloster.i18n.UiText.t(ClusterPicker.NAMES[s]);}
    @JSExport public static String desc(int s){return com.veloster.i18n.UiText.t(ClusterPicker.DESC[s]);}
    @JSExport public static void order(String csv,int fav){String[] p=csv.split(",");int[] o=new int[p.length];for(int i=0;i<o.length;i++)o[i]=Integer.parseInt(p[i].trim());r.setOrder(ClusterPicker.validOrder(o),0);r.setFav(fav);}
    /** As VehicleDash shows it: 게이지 and 그래프 by their layouts, 전체 조망 without the symmetric flag, F1 as the cluster, the rest pages. */
    @JSExport public static void screen(int s){
        shown=s;r.setGaugeLayout(s==ClusterPicker.GAUGES?GAUGE:null);r.setGraphLayout(s==ClusterPicker.GRAPHS?GRAPH:null);
        r.setSymmetric(s>ClusterPicker.F1);r.setPage(s>ClusterPicker.F1?ClusterPicker.page(s):0);r.enter(s);}
    @JSExport public static int looks(int s){int k=0,was=PitRenderer.look(s);if(PitRenderer.lookKey(s)==null)return 0;
        for(int i=0;i<12;i++){int v=PitRenderer.lookAt(s,i);if(v<0)break;PitRenderer.look(s,v);if(PitRenderer.look(s)!=v)break;k++;}PitRenderer.look(s,was);return k;}
    @JSExport public static void look(int s,int i){PitRenderer.look(s,PitRenderer.lookAt(s,i));}
    @JSExport public static void theme(String id){Theme.select(id);}
    @JSExport public static int accent(){return Theme.current().accent&0xffffff;}
    @JSExport public static String themes(){return String.join(",",Theme.IDS);}
    @JSExport public static String themeName(int i){return com.veloster.i18n.UiText.t(SettingsLayout.THEME_NAMES[i]);}
    @JSExport public static int themeSwatch(int i){return Theme.of(Theme.IDS[i]).swatch&0xffffff;}
    /** The name of look i of screen s ("" where the app shows none). */
    @JSExport public static String lookName(int s,int i){
        String[] n=s==ClusterPicker.TACHO?TachoCluster.NAMES:s==ClusterPicker.RETRO8?RetroCluster.NAMES:s==ClusterPicker.ANALOG?AnalogCluster.STYLE_NAMES:s==ClusterPicker.POWER?PowerCluster.TABS:s==ClusterPicker.CLASSIC?ClusterRenderer.CLASSIC_NAMES
            :s==ClusterPicker.NIGHT?NightCluster.NAMES:s==ClusterPicker.NEON?NeonCluster.NAMES:s==ClusterPicker.MANUAL?LambdaCluster.NAMES:s==ClusterPicker.TAXI?TaxiCluster.NAMES:s==ClusterPicker.NAMP?AmpFaces.NAMES:null;
        if(s==ClusterPicker.APEX)return com.veloster.i18n.UiText.t(ApexCluster.TABS[i%3])+" · "+com.veloster.i18n.UiText.t(ApexCluster.VIEWS[i/3]);
        return n==null||i>=n.length||n[i]==null?"":com.veloster.i18n.UiText.t(n[i]);}
    @JSExport public static void eco(String car,String paint){PitRenderer.ecoCar(Bitmap.art(car),Bitmap.art(paint));}
    /** A made-up beat for the music screens' bars (no sound is read): 120 a minute, low notes strongest. */
    @JSExport public static void beat(double now){
        double b=(now%500)/500,k=Math.exp(-b*5),h=Math.exp(-((now+250)%500)/500*7);
        for(int i=1;i<512;i++){double a=112*Math.exp(-i/9.0)*k+58*Math.exp(-Math.abs(i-34)/26.0)*(.55+.45*Math.sin(now/310+i*.21))+30*Math.exp(-Math.abs(i-150)/90.0)*h*(.6+.4*Math.sin(now/90+i*1.7));
            FFT[2*i]=(byte)Math.max(-127,Math.min(127,a*Math.cos(i*2.4+now/70)));FFT[2*i+1]=(byte)Math.max(-127,Math.min(127,a*Math.sin(i*2.4+now/70)));}
        for(int i=0;i<WAVE.length;i++){double t=i/1024.0;WAVE[i]=(byte)(128+(int)(70*k*Math.sin(t*19+now/40)+26*Math.sin(t*74+now/23)+12*h*Math.sin(t*310+now/9)));}
        if(spec==null)spec=new AmpSpectrum(AmpSpectrum.BLUETOOTH);spec.accept(FFT,WAVE,44100,(long)now);
        r.amp.spectrum=shown==ClusterPicker.NAMP?spec:null;CassetteCluster d=r.deck();if(d!=null)d.spectrum=shown==ClusterPicker.CASSETTE?spec:null;}
    @JSExport public static void set(int sig,double v,double now){m.tm(sig,(float)v,true,(long)now);}
    @JSExport public static void drop(int sig,double now){m.tm(sig,0,false,(long)now);}
    @JSExport public static void track(String title,String artist,String album,double pos,double len,boolean playing,double now){
        media.mode(0x36);media.update(1,true,title,true,artist,true,(long)pos,true,(long)len,false,(long)now);media.playback(1,playing?1:0);media.album(1,album);media.dismissNotice();}
    @JSExport public static void lyrics(String title,String artist,String lrc){media.lyrics(ArtCache.key(artist,title),Lrc.parse(lrc));}
    @JSExport public static void cover(String path){r.setArtwork(Bitmap.art(path));}
    @JSExport public static void stats(double now){r.stats().update(m.snapshot((long)now),(long)now);}
    @JSExport public static void lapTap(double now){lap.tap((long)now);}
    private static final int TRACK=0;private static final long CLOCK=1000000;   // 인제; the fixes' clock, ahead of a page that has just opened
    private static double[] far;private static double from;private static long fixed;   // far: metres from the line to each point, once round
    private static void fix(double s,double kmh,long t){
        int n=Circuits.points(TRACK),i=0;
        if(far==null){far=new double[n+1];for(int k=0;k<n;k++){double[] a=Circuits.point(TRACK,k),b=Circuits.point(TRACK,(k+1)%n);far[k+1]=far[k]+Math.hypot((b[1]-a[1])*111320*Math.cos(Math.toRadians(a[0])),(b[0]-a[0])*110540);}}
        s=(s%far[n]+far[n])%far[n];while(far[i+1]<s)i++;
        double[] a=Circuits.point(TRACK,i),b=Circuits.point(TRACK,(i+1)%n);double f=(s-far[i])/(far[i+1]-far[i]);
        GpsFix.set(a[0]+f*(b[0]-a[0]),a[1]+f*(b[1]-a[1]),4,Float.NaN,System.nanoTime()/1000000);CircuitTrack.NOW.fix(GpsFix.lat,GpsFix.lon,CLOCK+t);CircuitTrack.NOW.speed((float)kmh);}
    /** 서킷: the page's car goes round one circuit (metres: what it has driven), a GPS fix a second as in the car. The first call drives
     *  the lap before it, so that there is a best lap to be compared with. */
    @JSExport public static void gps(double metres,double kmh){
        long t=System.nanoTime()/1000000;
        if(far==null){double at=1.42*Circuits.lengthM(TRACK),v=26;for(int k=(int)((at+40)/v);k>0;k--)fix(at-k*v,v*3.6,t-k*1000L);from=at-metres;fixed=0;}
        if(fixed!=0&&t-fixed<1000)return;
        fixed=t;fix(from+metres,kmh,t);}
    @JSExport public static boolean tap(double x,double y){return r.clusterTap((float)x,(float)y);}
    @JSExport public static boolean lookStep(int dir){return r.lookStep(dir);}
    @JSExport public static void draw(JSObject ctx,int w,int h,double now){
        long t=(long)now;r.draw(new Canvas(ctx),w,h,shown==ClusterPicker.F1,m,t,0,false,media.snapshot(t));}
}
