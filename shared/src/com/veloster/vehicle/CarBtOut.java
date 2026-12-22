package com.veloster.vehicle;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

/** CarOutlet over Bluetooth serial (RFCOMM) to a paired receiver (the car Pi, later a display box), no USB needed.
 *  On while /sdcard/i30pd_bt_out exists when the tick starts; the file holds the receiver's address and, optionally,
 *  the RFCOMM channel: "AA:BB:CC:DD:EE:FF 22". The receiver must be paired first (the phone app 차에 연결 searches and pairs; the stock 신규 기기 추가 screen also works)
 *  (an app's createBond is refused by the stock stack, 2026-12-07). Sends the same lines as the local outlet
 *  (hello, {"labels":..}, one state line at most CarOutlet.HZ a second, a heartbeat; commands back: CarOutlet.command). Reconnects with a back-off of 5..30 s,
 *  cut short when Bluetooth comes back (watch). */
public final class CarBtOut {
    private CarBtOut(){}
    public static final String FLAG="i30pd_bt_out";
    static final java.util.UUID SPP=java.util.UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static volatile Thread thread;private static volatile BluetoothSocket sock;

    /** The target the running thread was started with ("MAC ch"), whether the last set() had the engine on, and whether
     *  the socket is up now (설정 → 진단 → 폰 연결 shows 연결됨 / 재시도 중). */
    private static String cur;private static boolean live;public static volatile boolean connected;
    private static java.io.File file(){return new java.io.File(android.os.Environment.getExternalStorageDirectory(),FLAG);}

    static synchronized void set(boolean on){
        live=on;java.io.File f=file();
        String[] t=null;
        if(on&&f.exists())try{java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader(f));try{t=CarOutlet.btTarget(r.readLine());}finally{r.close();}}
            catch(java.io.IOException e){android.util.Log.w("VehicleDash","BTOUT flag: "+e);}
        String want=t==null?null:t[0]+" "+t[1];
        if(want==null?thread==null:want.equals(cur)&&thread!=null)return;
        if(thread!=null){CarOutlet.btOpen=false;connected=false;BluetoothSocket s=sock;if(s!=null)try{s.close();}catch(java.io.IOException e){}
            Thread th=thread;thread=null;cur=null;if(th!=null)th.interrupt();android.util.Log.i("VehicleDash","BTOUT off");}
        if(want==null)return;
        final String mac=t[0];final int ch=Integer.parseInt(t[1]);CarOutlet.btOpen=true;cur=want;
        thread=new Thread("car-bt-out"){public void run(){loop(mac,ch);}};thread.start();
        android.util.Log.i("VehicleDash","BTOUT on: "+mac+(ch==0?" sdp":" ch "+ch));
    }

    /** 설정 → 진단 → 폰 연결: the phone (an Android receiver, "sdp") the outlet goes to, or null = 끄기 (the file goes).
     *  Applied at once while the engine runs, no restart. */
    public static synchronized void choose(String mac){
        try{CarOutlet.btWrite(file(),mac);}catch(java.io.IOException e){android.util.Log.w("VehicleDash","BTOUT choose: "+e);}
        set(live);
    }
    /** The chosen address in the file, or null. */
    public static String chosen(){
        java.io.File f=file();if(!f.exists())return null;
        try{java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader(f));try{String[] t=CarOutlet.btTarget(r.readLine());return t==null?null:t[0];}finally{r.close();}}
        catch(java.io.IOException e){return null;}
    }
    /** Whether the thread is trying (or connected). */
    public static boolean running(){return thread!=null;}

    /** "bt cut N" (시험용 바로가기): the RFCOMM link closed here (the phone sees the car go, as at a real drop) and no try for
     *  N s; then the usual back-off goes on. "bt back" ends the hold and the wait at once. */
    static final TestShortcut.Cut CUT=new TestShortcut.Cut();
    static String cut(int secs){
        if(thread==null)return "no phone chosen (설정 → 진단 → 폰 연결)";
        boolean was=connected;CUT.start(android.os.SystemClock.elapsedRealtime(),secs);BluetoothSocket s=sock;
        if(s!=null)try{s.close();}catch(java.io.IOException e){/* gone */}
        return was?"link closed":"not linked now (trying)";
    }
    static void uncut(){CUT.end(android.os.SystemClock.elapsedRealtime());CarOutlet.btWake(0);}

    private static void loop(String mac,int ch){
        long wait=5000;
        while(CarOutlet.btOpen&&Thread.currentThread()==thread){   // an old thread left by a quick off/on stops here
            for(long h;(h=CUT.left(android.os.SystemClock.elapsedRealtime()))>0&&CarOutlet.btOpen&&Thread.currentThread()==thread;)
                try{Thread.sleep(Math.min(h,200));}catch(InterruptedException e){return;}
            BluetoothSocket s=null;long t0=System.currentTimeMillis();
            try{
                BluetoothAdapter ad=BluetoothAdapter.getDefaultAdapter();
                if(ad==null||!ad.isEnabled())throw new java.io.IOException("bluetooth off");
                BluetoothDevice d=ad.getRemoteDevice(mac);
                if(d.getBondState()!=BluetoothDevice.BOND_BONDED)throw new java.io.IOException("not paired (phone app 차에 연결)");
                s=ch==0?d.createRfcommSocketToServiceRecord(SPP)   // "sdp": an Android receiver, its channel from SDP
                    :(BluetoothSocket)d.getClass().getMethod("createRfcommSocket",int.class).invoke(d,ch);   // hidden on API 17: fixed channel, no SDP
                sock=s;if(Thread.currentThread()!=thread)throw new java.io.IOException("replaced");   // off (or off→on) came before sock=s:
                // its close missed this socket, so this old thread stops here, not a second stream beside the new one
                s.connect();
                android.util.Log.i("VehicleDash","BTOUT connected "+mac+" in "+(System.currentTimeMillis()-t0)+" ms");wait=5000;connected=true;
                String back=CUT.back(android.os.SystemClock.elapsedRealtime());if(back!=null)android.util.Log.i(TestShortcut.TAG,"TEST bt back: linked "+back);
                CarOutlet.stream(s.getInputStream(),s.getOutputStream(),true);
            }catch(Throwable e){
                Throwable c=e instanceof java.lang.reflect.InvocationTargetException&&e.getCause()!=null?e.getCause():e;
                if(CarOutlet.btOpen)android.util.Log.i("VehicleDash","BTOUT "+c+" (after "+(System.currentTimeMillis()-t0)+" ms), retry in "+wait/1000+" s");
            }finally{sock=null;if(Thread.currentThread()==thread)connected=false;if(s!=null)try{s.close();}catch(java.io.IOException e){}}
            if(!CarOutlet.btOpen||Thread.currentThread()!=thread)return;
            try{wait=CarOutlet.btNap(wait)?5000:Math.min(wait*2,30000);}catch(InterruptedException e){return;}
            if(CarOutlet.btOpen&&Thread.currentThread()==thread&&wait==5000)android.util.Log.i("VehicleDash","BTOUT bluetooth back: retry now");
        }
    }

    /** Bluetooth back (owner 12-18): our adapter on again, or the receiver's ACL up (the phone's Bluetooth on again: the car's
     *  own audio link to it comes first) ends the wait between tries at once; it waited out the back-off, up to 30 s. Registered
     *  once on the app's context (VehicleDash.engine), for the app's life. */
    private static boolean watching;
    static synchronized void watch(android.content.Context c){
        if(watching)return;watching=true;
        android.content.IntentFilter f=new android.content.IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        c.registerReceiver(new android.content.BroadcastReceiver(){public void onReceive(android.content.Context x,android.content.Intent i){
            if(BluetoothAdapter.ACTION_STATE_CHANGED.equals(i.getAction())){if(i.getIntExtra(BluetoothAdapter.EXTRA_STATE,0)==BluetoothAdapter.STATE_ON)CarOutlet.btWake(0);return;}
            BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);String t=cur;
            if(d!=null&&t!=null&&t.regionMatches(true,0,d.getAddress(),0,17))CarOutlet.btWake(CarOutlet.ACL_AFTER);}},f);
    }
}
