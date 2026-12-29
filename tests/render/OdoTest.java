package com.veloster.vehicle;

import java.awt.image.BufferedImage;
import java.util.TreeSet;

/** 주행거리 (owner 12-26): two screens read 1 km apart, one cut off the tenths and one rounded them. The car's own meter shows
 *  whole km gone by, so every screen, card, window and phone text reads Telemetry.odoKm: 65432.6 is 65432 everywhere. */
public final class OdoTest {
    private static final TreeSet<String> seen=new TreeSet<String>(),bad=new TreeSet<String>();
    private static final class Rec extends android.graphics.Canvas{
        final String where;private String line="";private float at;Rec(BufferedImage b,String w){super(b.createGraphics());where=w;}
        /** A number can come glyph by glyph (NumText): what is drawn on one line, joined. */
        @Override public void drawText(String t,float x,float y,android.graphics.Paint p){if(y!=at){see(where,line);line="";at=y;}line+=t;super.drawText(t,x,y,p);}
        void end(){see(where,line);}
    }
    private static void see(String where,String t){
        String d=t.replace(",","");if(d.contains("65432")&&!d.contains("65432."))seen.add(where);else if(d.contains("65432")||d.contains("65433"))bad.add(where+" \""+t+"\"");}
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] a)throws Exception{
        for(int i=1;i<1000000;i++)check((int)Telemetry.odoKm(i*10*.1f)==i&&(int)Telemetry.odoKm((i*10-1)*.1f)==i-1,"a whole km stays, a tenth under it is the one before: "+i);
        check(Telemetry.odoKm(65432.9f)==65432&&Float.isNaN(Telemetry.odoKm(Float.NaN)),"cut, not rounded");
        VehicleProfile p=VehicleProfile.PETROL_DCT;Telemetry m=new Telemetry();long t=1_000_000;
        m.tm(Telemetry.ODOMETER,65432.6f,true,t);m.tm(0,1500,true,t);m.tm(7,40,true,t);
        for(int s=0;s<ClusterPicker.COUNT;s++){if(ClusterPicker.hole(s))continue;
            boolean many=PitRenderer.lookKey(s)!=null;int was=PitRenderer.look(s);
            for(int l=0;l<(many?24:1);l++){if(many){PitRenderer.look(s,l);if(PitRenderer.look(s)!=l)continue;}
                PitRenderer r=new PitRenderer();if(s==ClusterPicker.GAUGES)r.setGaugeLayout(new GaugeLayout());if(s==ClusterPicker.GRAPHS)r.setGraphLayout(new GraphLayout());
                r.setSymmetric(s>ClusterPicker.F1);r.setPage(s>ClusterPicker.F1?ClusterPicker.page(s):0);
                for(int k=0;k<2;k++){Rec c=new Rec(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB),"screen "+s+"/"+l);r.draw(c,800,480,s==ClusterPicker.F1,m,t+k*50);c.end();}}
            if(many)PitRenderer.look(s,was);}
        int o=Telemetry.ODOMETER;Telemetry.Sample[] q=m.snapshot(t);float shown=Telemetry.displayValue(o,q[o].value);
        see("tile",Tiles.text(o,shown));see("tile, as read",Tiles.text(o,q[o].value));see("window",FloatPanel.valText(q,o,FloatPanel.value(q,o)));see("graph",GraphSpan.number(o,shown));
        see("phone tile",com.i30pd.seconddisplay.TileDraw.text(o,Telemetry.outValue(o,q[o].value)));
        GaugeLayout g=new GaugeLayout();g.set(0,o,2);PitRenderer r=new PitRenderer();r.setGaugeLayout(g);Rec c=new Rec(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB),"gauge");r.draw(c,800,480,false,m,t);c.end();
        check(Math.abs(Telemetry.outValue(o,65432.6f)-65432.6f)<.01f,"the phone gets the tenths (its drive's distance), and cuts them itself");
        System.out.println("shown on: "+seen);
        check(bad.isEmpty(),"not the whole km gone by: "+bad);
        for(String w:new String[]{"screen 8/0","screen 26/0","screen 19/0","screen 30/0","tile","window","graph","phone tile","gauge"})check(seen.contains(w),"no odometer seen on "+w);
        // the texts made outside a page: none rounds by itself
        for(String f:new String[]{"shared/src/com/veloster/vehicle/MaintDialogs.java","shared/src/com/veloster/vehicle/RemoteEdits.java","shared/src/com/veloster/vehicle/MaintenanceCluster.java",
            "apps/seconddisplay/src/com/i30pd/seconddisplay/MainActivity.java"}){
            String src=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)),"UTF-8");
            check(!src.matches("(?s).*Math\\.round\\((odo|r\\.odo|edits\\.odo\\(\\)|o)\\).*"),f+" rounds the odometer");}
        System.out.println("PASS: one odometer on every screen");
    }
}
