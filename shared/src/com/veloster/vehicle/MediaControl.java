package com.veloster.vehicle;

import android.content.Context;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Short OEM seek/track key pair, routed by ModeManager to the active media service. */
public final class MediaControl {
    private static int mode(Context context)throws Exception{
        Class<?> type=Class.forName("com.hkmc.mode.ModeManager");
        Object manager=type.getConstructor(Context.class).newInstance(context);
        return ((Integer)type.getMethod("getCurrentMode").invoke(manager)).intValue();
    }
    /** Native transport requests. Success means dispatch only; displayed state comes from OEM updates. */
    public static boolean toggle(Context context,int displayedMode,int playState)throws Exception{
        if(mode(context)!=displayedMode)return false;
        if(displayedMode==MY_MUSIC)return av(context,displayedMode,"PLAY",playState==1?0:1);   // 0 the app's own toggle, 1 play
        if(displayedMode==0x31||displayedMode==0x34){
            if(playState!=0&&playState!=1)return false;
            Intent request=new Intent("android.intent.action.VIT_NOTI_AV_PLAY_CONTROL");
            request.setPackage(displayedMode==0x31?"com.daudio.av.app.usbmusic":"com.daudio.av.app.ipodmusic");
            request.putExtra("Value1",displayedMode==0x31?9:12);request.putExtra("Value2",playState==1?0:1);
            context.sendBroadcast(request);return true;
        }
        // BT: sendBTAudioCommand (27) 4 play, 5 pause, as the stock BT app. 3 is the stack's own toggle (MobisAvrcp mNextPlay),
        // flipped only by the head unit's own commands: after a play / pause on the phone it sent play again, so ❚❚ did nothing.
        if(displayedMode==0x36)return bound(context,displayedMode,"com.android.bluetooth",
            "com.broadcom.bt.service.avrcp.AvrcpControllerService",BT_API,27,new int[]{playState==1?5:playState==0?4:3,0},true);
        if(displayedMode==0x74){
            if(playState!=0&&playState!=1)return false;
            return bound(context,displayedMode,"com.google.android.projection.sink",
                "com.google.android.projection.service.GalReceiverService","com.google.android.projection.service.IGalReceiverService",6,new int[]{playState==1?127:126},false);
        }
        // ponytail: CarPlay (0x73) has no pause from outside DiPO: its key table has no play / pause keycode, its pause() is
        // called by nobody and the service binds nothing (onBind null, V141). Only the CarPlay screen or the iPhone pause it.
        return false;
    }
    private static final int MY_MUSIC=0x37;
    /** An order to the stock USB or 내 음악 player, as the stock voice control sends it: PLAY (0 toggle, 1 play, 2 next, 3
     *  previous), RANDOM, REPEAT (1 on, 0 off; on: the one song). To that app only. */
    private static boolean av(Context context,int mode,String what,int value)throws Exception{
        if(calling(context))return false;
        boolean usb=mode==0x31;
        context.sendBroadcast(new Intent("android.intent.action.VIT_NOTI_AV_"+what+"_CONTROL").setPackage(usb?"com.daudio.av.app.usbmusic":"com.daudio.av.app.mymusic")
            .putExtra("Value1",usb?9:8).putExtra("Value2",value));
        android.util.Log.i("VehicleDash","Media "+what+" "+value+" sent for mode="+mode);return true;
    }
    /** A call on the hands-free or CarPlay: the stock call goes first, no order meanwhile. */
    private static boolean calling(Context context)throws Exception{
        Class<?> type=Class.forName("com.hkmc.mode.ModeManager");
        return Boolean.TRUE.equals(type.getMethod("isCallingStatus").invoke(type.getConstructor(Context.class).newInstance(context)));
    }
    /** 랜덤 · 반복 on or off (USB, 내 음악). */
    static boolean order(Context context,int displayedMode,boolean random,boolean on)throws Exception{
        if(displayedMode!=0x31&&displayedMode!=MY_MUSIC||mode(context)!=displayedMode)return false;
        return av(context,displayedMode,random?"RANDOM":"REPEAT",on?1:0);
    }
    /** The stock radio to a saved station (kHz): only while the radio is on, its screen left where it is (Value3 0). */
    static boolean tune(Context context,int khz)throws Exception{
        boolean fm=MediaState.fm(khz);int m=mode(context);
        if(!fm&&!MediaState.am(khz)||m!=2&&m!=4||calling(context))return false;
        context.sendBroadcast(new Intent("android.intent.action.VIT_NOTI_AV_RADIO_SET_FREQUENCY").setPackage("com.hkmc.av.app.radioge")
            .putExtra("Value1",fm?1:2).putExtra("Value2",khz).putExtra("Value3",0));
        android.util.Log.i("VehicleDash","Radio tune sent: "+khz);return true;
    }
    private static final String BT_API="com.broadcom.bt.avrcp.IBluetoothAvrcpController";
    /** The album of the BT song on, as the phone gives it (AVRCP; getBTAudioMetaData, 29: 2 title, 3 album, as the stock BTAudio
     *  asks), from the service toggle() talks to; reading only (from upstream d31bf932). {album, title} "" for what the phone
     *  leaves out, null: no service or it does not answer. The title is read on both sides: another song meanwhile is not title. */
    static String[] bluetoothAlbum(Context context)throws Exception{
        final String[] out=new String[3];
        if(!bound(context,0x36,"com.android.bluetooth","com.broadcom.bt.service.avrcp.AvrcpControllerService",BT_API,new Call(){
            public boolean on(IBinder b)throws Exception{int[] ask={2,3,2};
                for(int i=0;i<3;i++){
                    Parcel request=Parcel.obtain(),reply=Parcel.obtain();
                    try{
                        request.writeInterfaceToken(BT_API);request.writeInt(ask[i]);
                        if(!b.transact(29,request,reply,0))return false;
                        reply.readException();out[i]=reply.readString();if(out[i]==null)out[i]="";
                    }finally{reply.recycle();request.recycle();}
                }
                return true;}}))return null;
        return new String[]{out[1],out[0].equals(out[2])?out[0]:""};
    }
    private interface Call{boolean on(IBinder binder)throws Exception;}
    private static boolean bound(Context context,int displayedMode,String pkg,String cls,final String descriptor,final int transaction,final int[] arguments,final boolean intResult)throws Exception{
        return bound(context,displayedMode,pkg,cls,descriptor,new Call(){public boolean on(IBinder binder)throws Exception{
            Parcel request=Parcel.obtain(),reply=Parcel.obtain();
            try{
                request.writeInterfaceToken(descriptor);for(int value:arguments)request.writeInt(value);
                if(!binder.transact(transaction,request,reply,0))return false;
                reply.readException();return !intResult||reply.readInt()==0;
            }finally{reply.recycle();request.recycle();}
        }});
    }
    private static boolean bound(Context context,int displayedMode,String pkg,String cls,final String descriptor,Call call)throws Exception{
        final CountDownLatch ready=new CountDownLatch(1);
        final AtomicReference<IBinder> service=new AtomicReference<IBinder>();
        ServiceConnection connection=new ServiceConnection(){
            public void onServiceConnected(ComponentName name,IBinder binder){service.set(binder);ready.countDown();}
            public void onServiceDisconnected(ComponentName name){service.set(null);ready.countDown();}
        };
        // No AUTO_CREATE: attach only to the already running media service.
        if(!context.bindService(new Intent(descriptor).setClassName(pkg,cls),connection,0))return false;
        try{
            if(!ready.await(1500,TimeUnit.MILLISECONDS)||mode(context)!=displayedMode)return false;
            IBinder binder=service.get();if(binder==null||!descriptor.equals(binder.getInterfaceDescriptor()))return false;
            return call.on(binder);
        }finally{context.unbindService(connection);}
    }
    /** A single Android media keycode (play 126 / pause 127 / stop 86) through ModeManager, like step(). BT, CarPlay and
     *  Android Auto take none of 85 / 126 / 127 from ModeManager (their key tables, V141): play / pause is toggle(). */
    public static boolean key(Context context,int displayedMode,int keyCode)throws Exception{
        Class<?> type=Class.forName("com.hkmc.mode.ModeManager");
        Object manager=type.getConstructor(Context.class).newInstance(context);
        int mode=((Integer)type.getMethod("getCurrentMode").invoke(manager)).intValue();
        if(mode!=displayedMode)return false;
        Method send=type.getMethod("handleKeyForService",Integer.TYPE,Integer.TYPE,Integer.TYPE,Integer.TYPE,Integer.TYPE,Boolean.TYPE);
        try{send.invoke(manager,Integer.valueOf(0),Integer.valueOf(keyCode),Integer.valueOf(0),Integer.valueOf(0),Integer.valueOf(0),Boolean.FALSE);}
        finally{send.invoke(manager,Integer.valueOf(1),Integer.valueOf(keyCode),Integer.valueOf(0),Integer.valueOf(0),Integer.valueOf(0),Boolean.FALSE);}
        android.util.Log.i("VehicleDash","Media key "+keyCode+" requested for mode="+mode);
        return true;
    }
    private static boolean quiet(Context context){return android.provider.Settings.System.getInt(context.getContentResolver(),"media_notification",1)!=1;}
    /** The BT song's name on the car's own cluster while 곡 바뀜 알림 is off (owner 12-29). With the setting off the stock BTAudio skips,
     *  with its band, the name it sends the cluster for a song that came by itself (BluetoothPlayerManager$7, V141); the other music
     *  apps send theirs whatever the setting is. The same call goes out here, once a song (MediaReceiver): ClusterManager's
     *  updateClusterInfo(mode, track 0, seconds 0, title, user input 1). The stock service makes the messages, cuts the title at
     *  64 letters and drops another source's. A stock band up (first): the driver's wheel key, for which BTAudio sends the
     *  name itself. SONG_WAIT: a call or guidance is on, nothing sent. */
    static final int SONG_NONE=0,SONG_SENT=1,SONG_WAIT=2;
    static int clusterSong(Context context,String title,boolean first)throws Exception{
        boolean guided=Tbt.current(android.os.SystemClock.elapsedRealtime()).active;if(guided&&!first)return SONG_WAIT;   // a long drive: cheap
        if(!quiet(context)||mode(context)!=0x36)return SONG_NONE;
        if(first){
            IBinder osd=system("com.mobis.auto.server.OsdService");Parcel q=Parcel.obtain(),r=Parcel.obtain();
            try{q.writeInterfaceToken("com.mobis.auto.server.IOsdService");
                if(osd!=null&&osd.transact(4,q,r,0)){r.readException();if(r.readInt()!=0)return SONG_NONE;}   // isOsdShowing
            }finally{r.recycle();q.recycle();}
        }
        if(guided||calling(context))return SONG_WAIT;
        IBinder cluster=system("com.hkmc.micom.cluster");if(cluster==null)return SONG_NONE;
        Parcel q=Parcel.obtain(),r=Parcel.obtain();
        try{q.writeInterfaceToken("com.hkmc.cluster.IClusterService");
            q.writeInt(0x36);q.writeInt(0);q.writeInt(0);q.writeString(title.length()>64?title.substring(0,64):title);q.writeInt(1);
            if(!cluster.transact(3,q,r,0))return SONG_NONE;   // updateClusterInfo
            r.readException();return SONG_SENT;
        }finally{r.recycle();q.recycle();}
    }
    private static IBinder system(String name)throws Exception{return (IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,name);}
    private static boolean muted(Context context){
        try{Class<?> type=Class.forName("com.hkmc.media.MicomAudioManager");
            return Boolean.TRUE.equals(type.getMethod("getUserMuteState").invoke(type.getConstructor(Context.class).newInstance(context)));}
        catch(Exception e){return true;}   // unknown: the key, as before
    }
    public static boolean step(Context context,boolean next,int displayedMode)throws Exception{
        Class<?> type=Class.forName("com.hkmc.mode.ModeManager");
        Object manager=type.getConstructor(Context.class).newInstance(context);
        int mode=((Integer)type.getMethod("getCurrentMode").invoke(manager)).intValue();
        if(mode!=displayedMode)return false;
        if(mode==MY_MUSIC)return av(context,mode,"PLAY",next?2:3);
        if(mode!=0x31 && mode!=0x34 && mode!=0x36 && mode!=0x73 && mode!=0x74)return false;
        // 곡 바뀜 알림 off (내 앱, on the dashboard): the stock BT app shows its band for a key whatever the setting is, so the order goes
        // to the BT service as that app's own ▶▶ does (7 next, 8 previous). Muted by the driver: the key, which also unmutes.
        if(mode==0x36&&quiet(context)&&!calling(context)&&!muted(context)&&bound(context,mode,"com.android.bluetooth",
            "com.broadcom.bt.service.avrcp.AvrcpControllerService",BT_API,27,new int[]{next?7:8,0},true)){
            android.util.Log.i("VehicleDash","Track "+(next?"next":"previous")+" sent to the BT service");return true;}
        Method send=type.getMethod("handleKeyForService",Integer.TYPE,Integer.TYPE,Integer.TYPE,
            Integer.TYPE,Integer.TYPE,Boolean.TYPE);
        int key=next?0xde:0xdf;
        try{send.invoke(manager,Integer.valueOf(0),Integer.valueOf(key),Integer.valueOf(0),Integer.valueOf(0),Integer.valueOf(0),Boolean.FALSE);}
        finally{send.invoke(manager,Integer.valueOf(1),Integer.valueOf(key),Integer.valueOf(0),Integer.valueOf(0),Integer.valueOf(0),Boolean.FALSE);}
        android.util.Log.i("VehicleDash","Track "+(next?"next":"previous")+" requested for mode="+mode);
        return true;
    }
    private MediaControl(){}
}
