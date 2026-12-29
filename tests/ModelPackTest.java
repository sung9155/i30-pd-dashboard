// SPDX-License-Identifier: GPL-3.0-only
import com.veloster.vehicle.BtUpdate;
import com.veloster.vehicle.CarModel;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.ModelPack;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;

/** 벨로스터 3D 모델 (ModelPack): the ZIP scripts/modelpack.py makes from this checkout is the pinned one; a stick's or the
 *  phone's copy is taken only whole, its files read out as they are; without it a Veloster misses it and the i30 never does. */
public final class ModelPackTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static String cmd(String rest){return CarOutlet.command("{\"cmd\":\"model\",\"a\":"+rest+"}");}
    static void clear(File d){File[] l=d.listFiles();if(l!=null)for(File f:l){clear(f);f.delete();}}
    public static void main(String[] args)throws Exception{
        File tmp=Files.createTempDirectory("vn-model-").toFile(),app=new File(tmp,"app"),usb=new File(tmp,"usb"),none=new File(tmp,"none");app.mkdir();usb.mkdir();
        File root=new File(System.getProperty("vn.root","."));
        try{
            CarModel.use("js_kr");check(CarModel.current().pack3d()&&!CarModel.current().i30()&&!ModelPack.find()&&ModelPack.missing(),"no folder yet: missing");
            java.lang.Process p=new ProcessBuilder(System.getProperty("os.name").startsWith("Windows")?"python":"python3","-X","utf8",new File(root,"scripts/modelpack.py").getPath(),"--out",tmp.getPath()).inheritIO().start();check(p.waitFor()==0,"modelpack.py");
            byte[] zip=Files.readAllBytes(new File(tmp,ModelPack.NAME).toPath());check(zip.length==ModelPack.SIZE,"the pinned size (ModelPack.SIZE after a change): "+zip.length);
            ModelPack.use(app,none,usb);check(!ModelPack.find()&&!ModelPack.ready,"nowhere");
            byte[] bad=zip.clone();bad[bad.length/2]^=1;File stick=new File(usb,ModelPack.NAME);
            Files.write(stick.toPath(),bad);check(!ModelPack.find()&&app.list().length==0,"one byte off: refused, nothing kept");
            Files.write(stick.toPath(),java.util.Arrays.copyOf(zip,999));check(!ModelPack.find(),"cut short: refused");stick.delete();
            new File(usb,"i30dashboard").mkdir();Files.write(new File(usb,"i30dashboard/"+ModelPack.NAME).toPath(),zip);
            check(ModelPack.find()&&ModelPack.ready&&!ModelPack.missing(),"off the stick");
            clear(usb);check(ModelPack.find(),"the stick is out: its own copy");
            for(String n:new String[]{"js.bin","lamp_base.png","lamp_glow.png"}){InputStream in=ModelPack.open(n);java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();byte[] b=new byte[65536];
                try{for(int k;(k=in.read(b))>0;)o.write(b,0,k);}finally{in.close();}check(java.util.Arrays.equals(o.toByteArray(),Files.readAllBytes(new File(root,"modelpack/veloster/"+n).toPath())),n);}
            InputStream l=ModelPack.open("LICENSE.txt");byte[] t=new byte[4000];int n=l.read(t);l.close();String s=new String(t,0,n,"UTF-8");
            for(String x:new String[]{"Ddiaz Design","by-nc-sa/4.0/legalcode","Changes:","not covered by the licence of the app's code"})check(s.contains(x),"in its licence: "+x);
            try{ModelPack.open("x");check(false,"no such file");}catch(java.io.IOException e){/* right */}
            ModelPack.use(app);check(ModelPack.ready,"the next start has it");
            clear(app);ModelPack.use(app);check(ModelPack.missing(),"gone: missing");
            check(cmd("\"ask\"").contains("\"ack\":\"model\"")&&cmd("\"ask\"").contains("\"have\":0"),"the phone asks");
            check(cmd("\"begin\",\"sha\":\""+ModelPack.SHA+"\",\"size\":"+ModelPack.SIZE).contains("\"got\":0"),"from 0");
            for(int o=0;o<zip.length;o+=6144)check(cmd("\"part\",\"o\":"+o+",\"d\":\""+BtUpdate.b64(zip,o,Math.min(6144,zip.length-o))+"\"").contains("recv"),"part "+o);
            check(cmd("\"end\"").contains("\"r\":\"done\"")&&!ModelPack.missing()&&cmd("\"ask\"").contains("\"have\":1"),"sent by the phone");
            clear(app);ModelPack.use(app);CarModel.use("pd_kr");check(!CarModel.current().pack3d()&&CarModel.current().i30()&&!ModelPack.missing(),"the i30's is in the app");
            CarModel.use("ad_kr");check(!CarModel.current().pack3d()&&!ModelPack.missing(),"no model at all: nothing to get");CarModel.use("pd_kr");
        }finally{clear(tmp);tmp.delete();}
        System.out.println("PASS: ModelPackTest");
    }
}
