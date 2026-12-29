package com.veloster.vehicle;

import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import java.io.FileInputStream;

/**
 * Reads the stock navigation's guidance (Tbt) every POLL_MS while the dashboard is up or a phone reads the outlet (hold): the dump of the cluster service
 * `com.hkmc.micom.cluster`, which keeps the last values the navigation sent to the instrument cluster. The service checks
 * android.permission.DUMP; the platform-signed app declares it. A daemon thread of its own: a slow dump never holds a
 * frame. The text is a few KB, well under a pipe's buffer, so the dump writes it all before we read.
 */
final class TbtReader {
    static final String SERVICE="com.hkmc.micom.cluster";
    static final long POLL_MS=1500;
    private static volatile Thread thread;
    private TbtReader(){}

    /** Who wants the guidance: the dashboard on screen (its band, chip and card), an outlet client (the phone's HUD pages,
     *  VehicleDash.naviOut). The dump is read while either does. */
    static final int VIEW=1,OUTLET=2;private static int holders;
    static synchronized void hold(int who,boolean on){holders=on?holders|who:holders&~who;if(holders!=0)start();else thread=null;}
    private static synchronized void start(){
        if(!SettingsLayout.NAVI_ON)return;   // 정식: 길안내 없음, the cluster dump is not read
        if(thread!=null)return;
        Thread t=new Thread("tbt"){public void run(){
            IBinder b=null;byte[][] buf={new byte[8192]};int fails=0;boolean logged=false,held=false;
            while(thread==this){
                try{
                    if(b==null)b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,SERVICE);
                    if(b!=null){String text=dump(b,buf);
                        if(Tbt.set(Tbt.parse(text),SystemClock.elapsedRealtime())&&!held){held=true;   // once: the dump behind a sudden 0 m (12-17)
                            android.util.Log.i("VehicleDash","TBT 0 m held: "+Tbt.section(text,"Navigation Cluster:"));}
                        if(!logged){logged=true;android.util.Log.i("VehicleDash","TBT dump "+text.length()+" chars, guidance "+Tbt.parse(text).active);}}
                }catch(Throwable e){b=null;if(fails++<3)android.util.Log.w("VehicleDash","TBT dump: "+e);}
                SystemClock.sleep(POLL_MS);
            }
        }};
        t.setDaemon(true);thread=t;t.start();
    }

    /** buf[0]: this thread's, kept from one dump to the next and made larger when one does not fit. */
    private static String dump(IBinder b,byte[][] buf) throws Exception {
        ParcelFileDescriptor[] p=ParcelFileDescriptor.createPipe();
        try{b.dump(p[1].getFileDescriptor(),new String[0]);}finally{p[1].close();}
        FileInputStream in=new FileInputStream(p[0].getFileDescriptor());
        try{return read(in,buf);}finally{in.close();p[0].close();}
    }
    static String read(java.io.InputStream in,byte[][] buf) throws java.io.IOException {
        int n=0;for(int k;(k=in.read(buf[0],n,buf[0].length-n))>0;)if((n+=k)==buf[0].length)buf[0]=java.util.Arrays.copyOf(buf[0],2*n);
        return new String(buf[0],0,n,"UTF-8");
    }
}
