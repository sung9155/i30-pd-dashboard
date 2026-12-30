import com.veloster.vehicle.CarEngine;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.CarSense;
import com.veloster.vehicle.Telemetry;

/** CarOutlet over Bluetooth (CarBtOut): the flag file's address/channel line, and the stream loop that ends with btOpen
 *  without touching the local outlet's switch. */
public final class CarBtOutTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args)throws Exception{com.veloster.vehicle.SettingsLayout.TRIAL_SOUNDS=true;   // the sounds on trial too, on either branch
        String[] t=CarOutlet.btTarget("aa:bb:cc:dd:ee:ff 7\n");
        check(t!=null&&t[0].equals("AA:BB:CC:DD:EE:FF")&&t[1].equals("7"),"address upper-cased, channel kept");
        t=CarOutlet.btTarget(" AA:BB:CC:DD:EE:FF");check(t!=null&&t[1].equals("22"),"default channel 22");
        check(CarOutlet.btTarget("AA:BB:CC:DD:EE:FF 99")[1].equals("22")&&CarOutlet.btTarget("AA:BB:CC:DD:EE:FF x")[1].equals("22"),"bad channel -> 22");
        check(CarOutlet.btTarget("aa:bb:cc:dd:ee:ff SDP")[1].equals("0"),"sdp -> 0 (by UUID)");
        java.io.File ff=java.io.File.createTempFile("bt_out",null);   // 설정 → 진단 → 폰 연결: "<MAC> sdp", 끄기 deletes
        CarOutlet.btWrite(ff,"aa:bb:cc:dd:ee:01");
        t=CarOutlet.btTarget(new String(java.nio.file.Files.readAllBytes(ff.toPath()),"UTF-8"));
        check(t!=null&&t[0].equals("AA:BB:CC:DD:EE:01")&&t[1].equals("0"),"chosen phone -> sdp line");
        CarOutlet.btWrite(ff,null);check(!ff.exists(),"끄기 removes the file");
        CarOutlet.btWrite(ff,null);check(!ff.exists(),"끄기 twice: fine");
        boolean bad=false;try{CarOutlet.btWrite(ff,"phone");}catch(IllegalArgumentException e){bad=true;}
        check(bad&&!ff.exists(),"not an address: refused, nothing written");
        check(CarOutlet.btTarget("")==null&&CarOutlet.btTarget(null)==null&&CarOutlet.btTarget("pi")==null,"no address, off");
        final Telemetry m=new Telemetry();m.tm(0,3000,true,1000);CarEngine.tick(m,1000,0);
        final java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        CarOutlet.open=false;CarOutlet.btOpen=true;
        final java.io.PipedOutputStream cmd=new java.io.PipedOutputStream();final java.io.PipedInputStream cmdIn=new java.io.PipedInputStream(cmd);
        Thread c=new Thread(){public void run(){try{CarOutlet.stream(cmdIn,out,true);}catch(java.io.IOException e){throw new RuntimeException(e);}}};c.start();
        Thread.sleep(250);check(c.isAlive(),"runs on btOpen alone");
        java.util.Map<String,Object> ui=new java.util.HashMap<String,Object>();ui.put("theme","red");ui.put("torque_unit",1);ui.put("float_x",5);
        CarOutlet.config(ui,"ko");Thread.sleep(150);CarOutlet.config(ui,"ko");Thread.sleep(150);   // the same again: nothing sent
ui.put("theme","navy");ui.put("tile_race_0",3);CarOutlet.config(ui,"ko");
        CarOutlet.taxi("{\"taxi\":1,\"fare\":4800}");Thread.sleep(150);CarOutlet.taxi("{\"taxi\":1,\"fare\":4800}");Thread.sleep(150);CarOutlet.taxi("{\"taxi\":1,\"fare\":4900}");
        cmd.write("{\"cmd\":\"ping\",\"t\":42}\n{\"cmd\":\"rec\",\"on\":true}\n{\"cmd\":\"what\"}\n{\"cmd\":\"taxi\",\"a\":\"button\"}\n{\"cmd\":\"taxi\",\"a\":\"rm -rf\"}\n".getBytes("UTF-8"));cmd.flush();
        Thread.sleep(1300);check(CarOutlet.remoteRec,"rec command");CarOutlet.btOpen=false;c.join(2000);
        check(!c.isAlive(),"ends when btOpen goes false");
        String[] lines=out.toString("UTF-8").split("\n");
        check(lines.length>=5&&lines[0].startsWith("{\"hello\":5,")&&lines[1].startsWith("{\"labels\":[")&&lines[2].startsWith("{\"cfg\":")&&lines[3].startsWith("{\"seq\":"),"hello, labels, the settings, the state: "+java.util.Arrays.toString(lines));
        String all=out.toString("UTF-8");
        check(all.contains("{\"pong\":42}")&&all.contains("{\"ack\":\"rec\",\"on\":true}")&&all.contains("{\"hb\":1000}"),"pong, ack and a heartbeat after a quiet second: "+all.substring(all.indexOf("{\"seq")));
        int taxis=0;for(String l:lines)if(l.startsWith("{\"taxi\":"))taxis++;
        check(taxis==2&&all.contains("{\"taxi\":1,\"fare\":4900}"),"taxi meter: sent when it changes only: "+taxis);
        check(all.contains("{\"ack\":\"taxi\",\"a\":\"button\"}")&&all.contains("{\"ack\":\"taxi\",\"ok\":false}")&&"button".equals(CarOutlet.taxiCmds.poll())&&CarOutlet.taxiCmds.isEmpty(),
            "taxi press queued for the main thread, an unknown one refused");
        int cfgs=0;for(String l:lines)if(l.startsWith("{\"cfg\":"))cfgs++;
        check(cfgs==3&&all.contains("{\"cfg\":1,\"v\":{\"car_icon\":\"i30\",\"car_product\":\"pd_kr\",\"car_spec\":\""+CarSense.text()+"\",\"engine_sound_b_b4t_pops\":200,\"engine_sound_b_engines\":10,\"engine_sound_b_f6_pops\":200,\"engine_sound_b_i4_pops\":200,\"engine_sound_b_i4_shift\":100,\"engine_sound_b_i6t_pops\":200,\"engine_sound_b_r2_pops\":200,\"engine_sound_b_r6_pops\":0,\"engine_sound_b_r6_shift\":0,\"engine_sound_b_v10_pops\":200,\"engine_sound_b_v12_pops\":200,\"engine_sound_b_v8f_pops\":200,\"engine_sound_b_v8x_pops\":200,\"engine_sound_kind\":0,\"engine_sound_launch\":false,\"engine_sound_user_engines\":5,\"language\":\"ko\",\"lyric_sync_all\":0,\"shift_beep_rpm\":0,\"theme\":\"red\",\"torque_unit\":1}}")&&all.contains("{\"cfg\":1,\"v\":{\"theme\":\"navy\",\"tile_race_0\":3}}")&&!all.contains("float_x"),
            "settings: all once, then only what changed, unsynced keys never: "+all.substring(0,Math.min(all.length(),600)));
        java.util.Map<String,Object> a=new java.util.TreeMap<String,Object>(),b=new java.util.TreeMap<String,Object>();a.put("x","q\"\\");a.put("r",1.5f);b.put("r",1.5f);b.put("gone",true);
        check(CarOutlet.cfgLine(a,b).equals("{\"cfg\":1,\"v\":{\"gone\":null,\"x\":\"q\\\"\\\\\"}}")&&CarOutlet.cfgLine(b,b)==null,"cfg diff: removed is null, quotes escaped: "+CarOutlet.cfgLine(a,b));
        check(CarOutlet.command("{\"cmd\":\"rec\",\"on\":false}").equals("{\"ack\":\"rec\",\"on\":false}")&&!CarOutlet.remoteRec&&CarOutlet.command("{\"seq\":1}")==null&&CarOutlet.command(null)==null,"commands");
        String mf=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/dashboard/AndroidManifest.xml")),"UTF-8");
        check(mf.contains("android.permission.BLUETOOTH\"")&&!mf.contains("BLUETOOTH_ADMIN")&&!mf.contains("android.permission.INTERNET"),"BLUETOOTH only");
        // Bluetooth back (12-18): the wait between tries ends at once; a wake with no nap going is not kept; an ACL (after 2 s) not at a nap's start
        final long[] took={-1};final boolean[] early={false};
        Thread n=new Thread(){public void run(){long t0=System.nanoTime();try{early[0]=CarOutlet.btNap(5000);}catch(InterruptedException e){}took[0]=(System.nanoTime()-t0)/1000000;}};
        n.start();Thread.sleep(100);CarOutlet.btWake(0);n.join(3000);
        check(early[0]&&took[0]>=0&&took[0]<2000,"adapter on: the nap ends at once: "+took[0]+" ms");
        CarOutlet.btWake(0);long t1=System.nanoTime();
        check(!CarOutlet.btNap(150)&&(System.nanoTime()-t1)/1000000>=140,"a wake with no nap is not kept for the next");
        n=new Thread(){public void run(){try{early[0]=CarOutlet.btNap(400);}catch(InterruptedException e){}}};
        n.start();Thread.sleep(50);CarOutlet.btWake(2000);n.join(3000);
        check(!early[0],"an ACL just after a try (its own): the back-off stays");
        System.out.println("PASS: CarBtOutTest");
    }
}
