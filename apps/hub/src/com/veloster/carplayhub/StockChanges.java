package com.veloster.carplayhub;

import com.veloster.i18n.UiText;
import com.veloster.vehicle.UsbDebugControl;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Every OEM setting My Apps changes, in one list: 바꾼 순정 설정 shows each one's live state and puts it back, and
 * 대시보드 앱 삭제 restores them all. A new feature that changes an OEM setting adds itself to ALL.
 * State is always read live (never from our own record), so a change undone elsewhere shows as undone.
 */
final class StockChanges {
    private StockChanges(){}

    abstract static class Change {
        /** star, usb, brightness, notice, hotspot: QuickEntryPolicy.restoredOnRemove decides what 대시보드 앱 삭제 puts back. */
        abstract String key();
        abstract String name();
        /** TRUE changed, FALSE stock, null could not read. */
        abstract Boolean changed(Context c);
        abstract String state(Context c);
        /** Puts the stock value back; false when refused. Off the UI thread: the USB lines take about 2.4 s. */
        abstract boolean restore(Context c)throws Exception;
        /** False: restoring needs its own screen (the hotspot trial needs the Wi-Fi radio code in HubActivity). */
        boolean automatic(){return true;}
    }

    static final Change STAR=new Change(){
        String key(){return "star";}
        String name(){return UiText.t("☆ 버튼");}
        // ours, or lent: on the dashboard ☆ holds its stock function only until the dashboard leaves (StarKey toggle)
        Boolean changed(Context c){try{return QuickEntryPolicy.STAR_ACTION.equals(StarKey.get(c))||StarKey.lent(c);}catch(Exception e){return null;}}
        String state(Context c){return StarKey.status(c);}
        boolean restore(Context c)throws Exception{return StarKey.set(c,false);}   // only when ☆ is still ours
    };
    static final Change USB=new Change(){
        String key(){return "usb";}
        String name(){return UiText.t("USB 디버깅");}
        Boolean changed(Context c){
            try{return QuickEntryPolicy.usbChanged(prop("sys.usb.config"),prop("persist.sys.dipo.state"),UsbDebugControl.immediate());}
            catch(Exception e){return null;}
        }
        String state(Context c){return UsbDebugControl.status();}
        boolean restore(Context c)throws Exception{return UsbDebugControl.request(c,false);}
    };
    static final Change HOTSPOT=new Change(){
        String key(){return "hotspot";}
        String name(){return UiText.t("시험 핫스팟");}
        Boolean changed(Context c){return c.getSharedPreferences("radio_trial",Context.MODE_PRIVATE).contains("backup");}
        String state(Context c){return Boolean.TRUE.equals(changed(c))?UiText.t("기존 무선 설정 백업이 남아 있음 (복구 필요)"):UiText.t("변경 없음");}
        boolean restore(Context c){return false;}
        boolean automatic(){return false;}
    };
    static final Change BRIGHTNESS=new Change(){
        String key(){return "brightness";}
        String name(){return UiText.t("화면 밝기");}
        Boolean changed(Context c){return BrightnessService.changed(c);}
        String state(Context c){return UiText.t(BrightnessService.pending(c)?"되돌리기 필요":BrightnessService.enabled(c)?"상황별 밝기":"순정 설정");}
        boolean restore(Context c){return BrightnessService.off(c);}
    };
    /** 곡 바뀜 알림 (owner 12-27): the band the stock players, CarPlay and Android Auto show over other screens when the song
     *  changes (Settings.System, 1 on; each reads it at the next song). Left as it is until [알림 끄기] here; only that counts as
     *  changed, not one switched off in the stock settings. */
    static final class Notice extends Change{
        static final String SETTING="media_notification",OFF="notice_off";
        String key(){return "notice";}
        String name(){return UiText.t("곡 바뀜 알림");}
        private static int now(Context c){return android.provider.Settings.System.getInt(c.getContentResolver(),SETTING,-1);}
        private static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("stock_changes",Context.MODE_PRIVATE);}
        Boolean changed(Context c){try{return QuickEntryPolicy.noticeChanged(now(c),prefs(c).getBoolean(OFF,false));}catch(RuntimeException e){return null;}}
        String state(Context c){int n;try{n=now(c);}catch(RuntimeException e){n=-1;}return UiText.t(n==1?"켬":n==0?"끔":"확인 불가");}
        boolean canOff(Context c){try{return now(c)==1;}catch(RuntimeException e){return false;}}
        boolean off(Context c){return canOff(c)&&prefs(c).edit().putBoolean(OFF,true).commit()&&put(c,0);}
        boolean restore(Context c){if(!put(c,1))return false;prefs(c).edit().remove(OFF).commit();return true;}
        private static boolean put(Context c,int v){try{return android.provider.Settings.System.putInt(c.getContentResolver(),SETTING,v)&&now(c)==v;}catch(RuntimeException e){Log.w("VNCarPlayHub","media notification not written",e);return false;}}
    }
    static final Notice NOTICE=new Notice();
    static final Change[] ALL={STAR,USB,BRIGHTNESS,NOTICE,HOTSPOT};

    static int count(Context c){int n=0;for(Change x:ALL)if(Boolean.TRUE.equals(x.changed(c)))n++;return n;}

    /** 대시보드 앱 삭제: what QuickEntryPolicy.restoredOnRemove names goes back if still changed (not USB debugging: owner 12-06). */
    static void restoreAll(Context c){
        for(Change x:ALL)if(x.automatic()&&QuickEntryPolicy.restoredOnRemove(x.key())&&Boolean.TRUE.equals(x.changed(c))){
            try{if(!x.restore(c))Log.w("VNCarPlayHub","remove: "+x.name()+" refused");}
            catch(Exception e){Log.w("VNCarPlayHub","remove: "+x.name()+" not restored",e);}
        }
    }

    /** The dashboard's own 시동 때 USB 디버깅 켜기, which turns USB debugging back on at every start (BootReceiver). */
    interface Answer{void answer(int usbAtBoot);}
    /** 1 on, 0 off, -1 unknown (no dashboard, or one built before this query). Answers on the main thread. */
    static void usbAtBoot(Context c,final Answer a){
        Intent query=new Intent(UsbDebugControl.AT_BOOT_QUERY).setClassName(SelfRemove.DASHBOARD,"com.veloster.dashboard.BootReceiver").addFlags(32);   // 32 = FLAG_INCLUDE_STOPPED_PACKAGES
        try{c.sendOrderedBroadcast(query,null,new BroadcastReceiver(){public void onReceive(Context x,Intent i){a.answer(getResultCode());}},null,-1,null,null);}
        catch(RuntimeException e){a.answer(-1);}
    }

    private static String prop(String key)throws Exception{
        return (String)Class.forName("android.os.SystemProperties").getMethod("get",String.class,String.class).invoke(null,key,"");
    }
}
