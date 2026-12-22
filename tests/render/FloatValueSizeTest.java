package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;
import java.util.*;

/** 플로팅 숫자 크기 (owner 12-22: 아이들 → 1000 rpm에서 글자가 작아짐): every shape x skin x graph at the smallest, the usual and the largest size, Korean and English, draws each reading over its range
 *  (740, 999, 1000, 6500 rpm; 9, 87, 187 km/h; -0.20, +1.29 bar ...) in the first and the last cell: the size, the baseline and the unit's place stay the same;
 *  owner 12-22, 안 C: the number starts on its name's left line where the shape is left-aligned (else its right end or middle stays), and the unit is as large beside every reading.
 *  -Dreport=true prints what differs instead of failing. */
public final class FloatValueSizeTest {
    static final List<Object[]> T=new ArrayList<Object[]>();
    /** Signal, then the values it runs through. */
    static final float[][] RUN={{0,740,999,1000,6500},{7,9,87,187},{Telemetry.TORQUE,-8,95,265},{Telemetry.POWER,8,95,202},{Telemetry.BOOST,-.2f,0,.42f,1.29f},{2,9,88,112},{Telemetry.INTAKE,-9,34,104},
        {Telemetry.AMBIENT,-12,4,31},{10,.4f,35.5f,101.5f},{9,0,35,100},{Telemetry.BAT_VOLTAGE,9.8f,13.8f},{Telemetry.RANGE,48,412},{Telemetry.AVG_FUEL,8.4f,12.1f},{Telemetry.FUEL_RATE,.8f,41.2f},
        {Telemetry.STEERING,-3,45,-420},{12,-.02f,.61f},{Telemetry.STEERING_SPEED,4,80,420},{Telemetry.CLUTCH_ODD,64,121}};
    /** Text drawn at value v: size and baseline of the number, left end of the unit, the number's left and right ends, the unit's size, the name's left end
     *  ({size, baseline, unit, left, right, unit size, name}; NaN for a place not drawn as text). */
    static float[] look(Telemetry.Sample[] q,int sh,int n,int size,int sig,float v){
        q[sig]=new Telemetry.Sample(v,true,false,true,false,0);T.clear();FloatLayouts.own=0;
        BufferedImage img=new BufferedImage(FloatPanel.width(sh,n,size),FloatPanel.height(sh,n,size),BufferedImage.TYPE_INT_ARGB);
        FloatPanel.drawStill(new Canvas(img.createGraphics()),sh,n,size,q,VehicleProfile.PETROL_DCT,1000);
        String val=Tiles.text(sig,Telemetry.displayValue(sig,v)),unit=FloatPanel.unit(sig);float[] r={FloatLayouts.own,0,0,FloatLayouts.own>0?FloatLayouts.ownX:Float.NaN,Float.NaN,Float.NaN,Float.NaN};String name=FloatPanel.label(sig);
        // the last number of that text (narrow digits come in pieces: any piece of it with a digit), and the unit drawn on its own
        for(Object[] o:T){String s=(String)o[0];float[] b=(float[])o[1];if(s.equals(unit)&&!unit.isEmpty()){r[2]=b[0];r[5]=b[3];}if(s.equals(name))r[6]=b[0];
            String num=unit.isEmpty()?s:s.replace(" "+unit,"");if(num.matches(".*[0-9].*")&&val.contains(num)){r[0]=b[3];r[1]=b[2];}}
        if(r[1]!=0){r[3]=Float.MAX_VALUE;r[4]=0;for(Object[] o:T){String s=(String)o[0];float[] b=(float[])o[1];String num=unit.isEmpty()?s:s.replace(" "+unit,"");   // all its pieces, the sign and a unit in the same string too
            if(val.contains(num)&&b[2]==r[1]&&b[3]==r[0]){r[3]=Math.min(r[3],b[0]);r[4]=Math.max(r[4],b[1]);}}}
        return r;
    }
    /** A digit is centred in its cell: a 1 starts this much of the size inside it. A digit's cell is over half the size, so a missing digit's shift is still seen. */
    static final float EDGE=.15f;
    /** The shapes and skins whose number has always started at the left, under its name. */
    static boolean left(int sh,int sk,int cell,int g){
        switch(sh){case FloatPanel.CARD:case FloatPanel.STRIP:case FloatPanel.SIDE:return sk==FloatSkin.PIXEL||sk==FloatSkin.CARD||sk==FloatSkin.WHITE;
            case FloatPanel.PILL:case FloatPanel.WEDGE:case FloatPanel.VRPM:case FloatPanel.TOWER:return true;
            case FloatPanel.HERO:case FloatPanel.MUSIC:case FloatPanel.DIAG:return cell==0;case FloatPanel.VCAP:return cell>0;default:return false;}}
    /** 에코's rpm: 28 at every reading (it was 38 below 1000). The phone's page is cut from this same drawing (Pages, graphPort). */
    static void eco(){
        EcoCluster k=new EcoCluster();Telemetry m=new Telemetry();
        for(float v:new float[]{0,740,999,1000,6500}){
            Telemetry.Sample[] q=m.snapshot(1000).clone();q[0]=new Telemetry.Sample(v,true,false,true,false,0);T.clear();Canvas.textHook=(s,b)->T.add(new Object[]{s,b.clone()});
            try{k.frame(new Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()),q,m,new DriveStats(),VehicleProfile.PETROL_DCT,1000,null);}finally{Canvas.textHook=null;}
            float[] u=null,n=null;String t=Telemetry.format("%.0f",RpmText.step(v));for(Object[] o:T)if(o[0].equals("rpm"))u=(float[])o[1];
            for(Object[] o:T){float[] b=(float[])o[1];if(t.contains((String)o[0])&&Math.abs(b[0]+b[1]-u[0]-u[1])<80&&b[2]<u[2]&&b[2]>u[2]-30)n=b;}
            if(n==null||n[3]!=28)throw new AssertionError("에코 rpm "+t+" at "+(n==null?"no place":n[3]+" px"));}
    }
    static boolean same(float a,float b){return Math.abs(a-b)<.05f;}
    public static void main(String[] a){
        int shard=Integer.getInteger("shard",0),shards=Integer.getInteger("shards",1);   // -Dshard=K -Dshards=N: every Nth 색감 from the Kth, side by side
        boolean report=Boolean.getBoolean("report");Map<String,float[]> worst=new TreeMap<String,float[]>();Map<String,Float> units=new HashMap<String,Float>();int n0=0,bad=0,lefts=0;StringBuilder log=new StringBuilder();
        int shape0=FloatPanel.shape;FloatPanel.skin=0;FloatPanel.glideOn=false;Canvas.textHook=(s,b)->T.add(new Object[]{s,b.clone()});DayNight.HOLD.night=true;FloatPanel.dn=DayNight.NIGHT;
        try{for(String lang:new String[]{"ko","en"})for(int sh:FloatPanel.FORMS)for(int sk=0;sk<FloatPanel.skinCount();sk++)for(int n:FloatPanel.counts(sh))for(int[] zs:new int[][]{{0,80},{1,100},{3,150}})for(float[] run:RUN){
            int size=zs[0],sc=zs[1];if(size==3&&run[0]!=0&&run[0]!=Telemetry.BOOST)continue;if(shards>1&&(sk%shards)!=shard)continue;
            if(lang.equals("en")&&(size!=1||(sk!=FloatSkin.VU&&run[0]!=0)))continue;   // the names' language does not touch the numbers' room but for 카세트
            int graphs=sk==0&&FloatPanel.CARD<=sh&&sh<=FloatPanel.SIDE&&size==1?4:1;
            for(int g=0;g<graphs;g++){
                com.veloster.i18n.UiText.configure(lang,lang);FloatPanel.skinNight=sk;FloatPanel.shape=sh;FloatPanel.count=n;FloatPanel.size=size;FloatPanel.scale=sc;Arrays.fill(FloatPanel.graphs,g);
                int sig=(int)run[0];FloatPanel.lyricBar=FloatPanel.cleanLyricBar(sig);Telemetry.Sample[] q=FloatPanel.example().clone();q[8]=q[Telemetry.GEAR_SELECTOR]=new Telemetry.Sample(Float.NaN,false,false,false,false,0);   // no gear, no rpm bar in 가사: their digits are not the reading's
                if(sig!=0)q[0]=q[8];
                for(int cell=0;cell<FloatPanel.used(sh,n);cell+=Math.max(1,FloatPanel.used(sh,n)-1)){Arrays.fill(FloatPanel.cells,FloatSettings.READY);FloatPanel.cells[cell]=sig;   // the others: a gear, no number of this reading
                    float[] first=null;boolean L=left(sh,sk,cell,g);
                    for(int i=1;i<run.length;i++){float[] r=look(q,sh,n,size,sig,run[i]);n0++;
                        
                        String at=FloatPanel.SHAPE_NAMES[sh]+" / "+FloatSkin.NAMES[sk]+" / "+FloatPanel.name(sig),win=lang+" "+at+" n"+n+" size"+size+" "+sc+"% graph"+g+" cell"+cell+" at "+run[i]+": ";
                        if(!Float.isNaN(r[5])&&sh>=FloatPanel.PILL){String key=lang+sh+"/"+sk+"/"+n+"/"+size+"/"+g+"/"+cell;Float u=units.get(key);   // not the cards: their graphs differ in the unit's size
                            if(u==null)units.put(key,r[5]);else if(!same(u,r[5])&&bad++<20)log.append(win+"unit "+r[5]+", beside another reading "+u+"\n");}
                        if(L&&!Float.isNaN(r[3])){lefts++;if(!Float.isNaN(r[6])&&Math.abs(r[3]-r[6])>1+EDGE*r[0]&&bad++<20)log.append(win+"starts at "+r[3]+", its name at "+r[6]+"\n");}
                        if(first==null){first=r;continue;}
                        if(L&&!Float.isNaN(r[3])&&Math.abs(r[3]-first[3])>.3f+EDGE*r[0]&&bad++<20)log.append(win+"left end "+first[3]+" -> "+r[3]+"\n");
                        if(!Float.isNaN(r[4])&&Math.min(Math.abs(r[3]-first[3]),Math.min(Math.abs(r[4]-first[4]),Math.abs(r[3]+r[4]-first[3]-first[4])/2))>EDGE*r[0]&&bad++<20)log.append(win+"neither end nor the middle stays: "+Arrays.toString(first)+" -> "+Arrays.toString(r)+"\n");
                        if(r[0]==0&&first[0]==0)continue;
                        if(same(r[0],first[0])&&same(r[1],first[1])&&Math.abs(r[2]-first[2])<.3f)continue;
                        float d=Math.abs(1-r[0]/first[0]);float[] w=worst.get(at);
                        if(w==null||d>w[0])worst.put(at,new float[]{d,first[0],r[0],Math.abs(r[2]-first[2])});
                        if(bad++<20)log.append(win+Arrays.toString(first)+" -> "+Arrays.toString(r)+"\n");}}}}}
        finally{Canvas.textHook=null;FloatPanel.shape=shape0;FloatPanel.scale=100;FloatPanel.size=1;FloatPanel.lyricBar=0;Arrays.fill(FloatPanel.cells,-1);Arrays.fill(FloatPanel.graphs,FloatPanel.BAR);com.veloster.i18n.UiText.configure("ko","ko");}
        if(report)for(Map.Entry<String,float[]> e:worst.entrySet()){float[] w=e.getValue();System.out.printf("%s\t%.0f%%\t%.1f\t%.1f\t%.1f%n",e.getKey(),w[0]*100,w[1],w[2],w[3]);}
        else if(bad>0)throw new AssertionError(bad+" numbers change size or place:\n"+log);
        System.out.println("PASS: FloatValueSizeTest ("+n0+" windows, "+lefts+" left-aligned, "+bad+" differ)");eco();
    }
}
