import com.veloster.carplayhub.QuickEntryPolicy;

public final class QuickEntryPolicyTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        for(int mode=-2;mode<=4;mode++){
            boolean enabled=mode==1||mode==2;
            check(QuickEntryPolicy.restore(mode)==enabled,"unknown/off setting must never restore");
            for(boolean screen:new boolean[]{false,true})for(boolean locked:new boolean[]{false,true})
                check(QuickEntryPolicy.visible(mode,screen,locked)==(mode==2&&screen&&!locked),"locked/off/notification-only overlay hidden");
        }
        check(QuickEntryPolicy.fraction(Float.NaN)==0.5f,"corrupt NaN preference");
        check(QuickEntryPolicy.fraction(Float.POSITIVE_INFINITY)==0.5f,"corrupt infinite preference");
        check(QuickEntryPolicy.fraction(-1)==0&&QuickEntryPolicy.fraction(2)==1,"out of range preference");
        for(int width:new int[]{0,24,48,800,1280})for(int height:new int[]{0,24,48,480,720}){
            int size=48;
            for(int x:new int[]{-999,0,20,600,99999}){
                int bound=QuickEntryPolicy.bound(x,width,size);
                check(bound>=0&&bound<=Math.max(0,width-size),"drag outside screen");
                int edge=QuickEntryPolicy.edge(QuickEntryPolicy.right(bound,width,size),width,size);
                check(edge==0||edge==Math.max(0,width-size),"snap to either edge");
            }
            for(float fraction:new float[]{-1,0,0.3f,0.5f,1,2,Float.NaN}){
                int y=QuickEntryPolicy.y(fraction,height,size);
                check(y>=0&&y<=Math.max(0,height-size),"vertical bound on rotation/small display");
                float normalized=QuickEntryPolicy.relativeY(y,height,size);
                check(normalized>=0&&normalized<=1,"stored relative position");
                check(QuickEntryPolicy.y(normalized,height,size)==y,"position roundtrip");
            }
        }
        float saved=QuickEntryPolicy.relativeY(216,480,48);
        check(QuickEntryPolicy.y(saved,800,48)==376,"relative position survives rotation");
        check(QuickEntryPolicy.starRestore("com.hkmc.intent.action.MYMENU_SHORTCUT").equals("com.hkmc.intent.action.MYMENU_SHORTCUT"),"star key restores the remembered action");
        for(String lost:new String[]{null,"",QuickEntryPolicy.STAR_ACTION})
            check(QuickEntryPolicy.starRestore(lost).equals("com.mobis.intent.action.CUSTOM_SHORTCUT"),"star key never restores itself or nothing");
        // ☆ toggle: on the dashboard ☆ is the stock function it had before us, and ours again when the dashboard leaves
        String ours=QuickEntryPolicy.STAR_ACTION,stock="com.hkmc.intent.action.MYMENU_SHORTCUT",other="com.hkmc.intent.action.OTHER_SHORTCUT";
        check(QuickEntryPolicy.starLendable(stock),"a remembered stock function can be handed back");
        for(String none:new String[]{null,"",ours,QuickEntryPolicy.STAR_NONE})
            check(!QuickEntryPolicy.starLendable(none)&&QuickEntryPolicy.starToggle(true,true,ours,none,false)==null&&QuickEntryPolicy.starToggle(true,false,none,none,true)==null,
                "no stock function before us: the toggle moves nothing");
        check(stock.equals(QuickEntryPolicy.starToggle(true,true,ours,stock,false)),"dashboard on screen: ours becomes the stock function");
        check(QuickEntryPolicy.starToggle(false,true,ours,stock,false)==null,"toggle off: ☆ stays ours on the dashboard");
        check(QuickEntryPolicy.starToggle(true,true,stock,stock,true)==null,"the 20 s repeat while on screen changes nothing");
        check(QuickEntryPolicy.starToggle(true,true,other,stock,false)==null&&QuickEntryPolicy.starToggle(true,true,QuickEntryPolicy.STAR_NONE,stock,false)==null,
            "☆ not ours (switched off, or released by the stock settings): never taken on the dashboard");
        check(ours.equals(QuickEntryPolicy.starToggle(true,false,stock,stock,true)),"dashboard gone: what we lent is ours again");
        check(ours.equals(QuickEntryPolicy.starToggle(false,false,stock,stock,true)),"lent, then the toggle switched off: still handed back");
        check(QuickEntryPolicy.starToggle(true,false,stock,stock,false)==null,"not lent by us: a stock function stays (☆ switched off by the user)");
        check(QuickEntryPolicy.starToggle(true,false,other,stock,true)==null&&QuickEntryPolicy.starToggle(true,false,QuickEntryPolicy.STAR_NONE,stock,true)==null,
            "the user picked another function meanwhile: left alone");
        check(QuickEntryPolicy.starToggle(true,false,ours,stock,true)==null,"already ours: nothing to do");
        // MODE 버튼 → 계기판: the stock list has to be empty; the app only from the dashboard; one press acted on once
        check(QuickEntryPolicy.modeListBlocks(new int[]{116,115})&&!QuickEntryPolicy.modeListBlocks(new int[0])&&!QuickEntryPolicy.modeListBlocks(null),"sources in the stock MODE list block; empty works; unread is not known to block");
        check(QuickEntryPolicy.modeNames(new int[]{116,115}).equals("[Android Auto, CarPlay]")&&QuickEntryPolicy.modeNames(new int[]{0x36,0x99}).equals("[Bluetooth Audio, 0x99]")&&QuickEntryPolicy.modeNames(new int[0]).equals("[]")&&QuickEntryPolicy.modeNames(null).equals("?"),"the stock list by name, an unknown number as it is");
        check(QuickEntryPolicy.modeOnDashboard(1000,1000+QuickEntryPolicy.MODE_SHOWN_FOR)&&!QuickEntryPolicy.modeOnDashboard(26000,25000)&&!QuickEntryPolicy.modeOnDashboard(5,0),"on the dashboard only while its signal is fresh; never after it left");
        check(QuickEntryPolicy.modeSamePress(2340658,2340658,9000,100)&&!QuickEntryPolicy.modeSamePress(2340700,2340658,5010,5000),"same time stamp = the same press, however far apart; another stamp = another press, however close");
        check(QuickEntryPolicy.modeSamePress(-1,2340658,5100,5000)&&!QuickEntryPolicy.modeSamePress(-1,-1,5400,5000)&&!QuickEntryPolicy.modeSamePress(2340658,-1,5400,5000),"without a stamp: within 300 ms is the same press");
        // a held MODE: running state 1 in the broadcast (2 for the short press); it opens My Apps only with its option on
        check(QuickEntryPolicy.modeHeld(1)&&!QuickEntryPolicy.modeHeld(2)&&!QuickEntryPolicy.modeHeld(-1)&&!QuickEntryPolicy.modeHeld(0),"held is running state 1; 2, none and anything else are a short press");
        check(QuickEntryPolicy.modeOpens(true,true,false,false,false)==QuickEntryPolicy.MODE_HUB&&QuickEntryPolicy.modeOpens(true,true,false,false,true)==QuickEntryPolicy.MODE_HUB,"held with the option on: My Apps, from the dashboard too");
        check(QuickEntryPolicy.modeOpens(true,false,false,false,false)==QuickEntryPolicy.MODE_DASHBOARD&&QuickEntryPolicy.modeOpens(true,false,false,false,true)==QuickEntryPolicy.MODE_APP,"held with the option off: as a short press");
        check(QuickEntryPolicy.modeOpens(false,true,false,false,false)==QuickEntryPolicy.MODE_DASHBOARD&&QuickEntryPolicy.modeOpens(false,true,false,false,true)==QuickEntryPolicy.MODE_APP&&QuickEntryPolicy.modeOpens(false,false,false,false,true)==QuickEntryPolicy.MODE_APP,"short: the dashboard, or the picked app from the dashboard, whatever the option");
        // 후방 카메라 picked for the short, the held or both presses, wherever the driver is
        for(boolean dash:new boolean[]{false,true}){
            check(QuickEntryPolicy.modeOpens(false,false,false,true,dash)==QuickEntryPolicy.MODE_REAR&&QuickEntryPolicy.modeOpens(true,false,false,true,dash)==QuickEntryPolicy.MODE_REAR,"short = camera: a held press without its own choice too");
            check(QuickEntryPolicy.modeOpens(true,true,false,true,dash)==QuickEntryPolicy.MODE_HUB,"short = camera, held = My Apps");
            check(QuickEntryPolicy.modeOpens(true,false,true,false,dash)==QuickEntryPolicy.MODE_REAR&&QuickEntryPolicy.modeOpens(false,false,true,false,dash)==(dash?QuickEntryPolicy.MODE_APP:QuickEntryPolicy.MODE_DASHBOARD),"held = camera, short as before");}
        check(QuickEntryPolicy.starLends(true,false)&&!QuickEntryPolicy.starLends(true,true)&&!QuickEntryPolicy.starLends(false,false),"☆ = camera is never lent to its stock function: it has to close the camera");
        check(QuickEntryPolicy.REAR_KEY==com.veloster.vehicle.SettingsLayout.REAR_VIEW,"내 앱 offers 후방 카메라 exactly where the dashboard has it");
        check(QuickEntryPolicy.modeProjection("com.daudio.app.dipo")&&QuickEntryPolicy.modeProjection("com.example.AndroidAuto")&&!QuickEntryPolicy.modeProjection("com.android.settings")&&!QuickEntryPolicy.modeProjection(null),"phone projection apps by name");
        check(QuickEntryPolicy.modeProjection(QuickEntryPolicy.ANDROID_AUTO),"Android Auto (com.google.android.projection.sink) is a projection app");
        // Android Auto's label on this unit is "HKMC_GPM": shown and sorted as Android Auto, next to Apple CarPlay
        check(QuickEntryPolicy.appName(QuickEntryPolicy.ANDROID_AUTO,"HKMC_GPM").equals("Android Auto")&&QuickEntryPolicy.appName("com.hkmc.av.app.AvAux"," AUX ").equals("AUX")
            &&QuickEntryPolicy.appName("com.mobis.systempopup","").equals("")&&QuickEntryPolicy.appName("x",null).equals(""),"names in the lists");
        java.util.List<String> sorted=new java.util.ArrayList<String>(java.util.Arrays.asList("BT_Audio","Apple CarPlay",QuickEntryPolicy.appName(QuickEntryPolicy.ANDROID_AUTO,"HKMC_GPM"),"AUX","Apps/정보"));
        java.util.Collections.sort(sorted,String.CASE_INSENSITIVE_ORDER);
        check(sorted.toString().equals("[Android Auto, Apple CarPlay, Apps/정보, AUX, BT_Audio]"),"Android Auto sorts before Apple CarPlay: "+sorted);
        check(!QuickEntryPolicy.modeListed("com.mobis.systempopup","","com.daudio.app.dipo")&&QuickEntryPolicy.modeListed("com.mobis.systempopup","","com.mobis.systempopup")
            &&QuickEntryPolicy.modeListed(QuickEntryPolicy.ANDROID_AUTO,"Android Auto",""),"a nameless row only when picked before");
        check(QuickEntryPolicy.modeAutoAbsent(QuickEntryPolicy.ANDROID_AUTO,1)&&QuickEntryPolicy.modeAutoAbsent(QuickEntryPolicy.ANDROID_AUTO,0)&&!QuickEntryPolicy.modeAutoAbsent(QuickEntryPolicy.ANDROID_AUTO,3)
            &&!QuickEntryPolicy.modeAutoAbsent(QuickEntryPolicy.ANDROID_AUTO,6)&&!QuickEntryPolicy.modeAutoAbsent(QuickEntryPolicy.ANDROID_AUTO,-1)&&!QuickEntryPolicy.modeAutoAbsent("com.daudio.app.dipo",1),
            "MODE leaves Android Auto shut below connected (3); a status not read opens it; other apps never");
        // 바꾼 순정 설정: USB debugging read from the two properties; unreadable is unknown, not stock
        for(boolean ium:new boolean[]{false,true}){
            check(Boolean.TRUE.equals(QuickEntryPolicy.usbChanged("iap2,adb","",ium)),"adb on the port is a change");
            check(Boolean.FALSE.equals(QuickEntryPolicy.usbChanged("iap2","",ium)),"normal port is stock");
            check(QuickEntryPolicy.usbChanged("","",ium)==null&&QuickEntryPolicy.usbChanged(null,null,ium)==null,"unreadable is unknown, not stock");
        }
        check(Boolean.TRUE.equals(QuickEntryPolicy.usbChanged("iap2","debug",false)),"PD: a saved debug boot is a change");
        check(Boolean.FALSE.equals(QuickEntryPolicy.usbChanged("iap2","debug",true)),"ium: setSystem switched at once, no pending boot");
        check(QuickEntryPolicy.restoredOnRemove("star")&&QuickEntryPolicy.restoredOnRemove("brightness")&&QuickEntryPolicy.restoredOnRemove("notice")&&!QuickEntryPolicy.restoredOnRemove("usb")&&!QuickEntryPolicy.restoredOnRemove("hotspot"),"removal puts back ☆ and the brightness, never USB debugging");
        // 곡 바뀜 알림: off while the dashboard shows, back when it leaves; only a 1 is taken and only ours given back
        for(boolean on:new boolean[]{false,true})for(boolean shown:new boolean[]{false,true})for(boolean lent:new boolean[]{false,true})for(int now=-1;now<=1;now++){
            int want=on&&shown&&now==1?0:!(on&&shown)&&lent&&now==0?1:-1;
            check(QuickEntryPolicy.noticeWrite(on,shown,now,lent)==want,"song pop-up: on "+on+", shown "+shown+", lent "+lent+", now "+now);}
        // 바로 열기: the two sides' numbers never mixed
        check(QuickEntryPolicy.projection(4,-1)==QuickEntryPolicy.CARPLAY&&QuickEntryPolicy.projection(0,3)==QuickEntryPolicy.AUTO&&QuickEntryPolicy.projection(1,2)==QuickEntryPolicy.NONE&&QuickEntryPolicy.projection(-1,-1)==QuickEntryPolicy.NONE,"connected ones only");
        check(QuickEntryPolicy.openAction(QuickEntryPolicy.CARPLAY).endsWith(".DIPO_CUSTOM_SHORTCUT")&&java.util.Arrays.equals(QuickEntryPolicy.openModes(QuickEntryPolicy.CARPLAY),new int[]{1,5,2})
            &&QuickEntryPolicy.openAction(QuickEntryPolicy.AUTO).endsWith(".GPM_CUSTOM_SHORTCUT")&&java.util.Arrays.equals(QuickEntryPolicy.openModes(QuickEntryPolicy.AUTO),new int[]{1,2}),"map, now playing, phone");
        // 돌아갈 길 (owner 12-08): every off combination of the floating window, the shortcut (off / notice / button), ☆ and MODE;
        // the edge button is switched on only when all of them are off
        int on=0;
        for(boolean fl:new boolean[]{false,true})for(int q:new int[]{QuickEntryPolicy.OFF,QuickEntryPolicy.NOTIFICATION,QuickEntryPolicy.FLOATING,7})
            for(boolean st:new boolean[]{false,true})for(boolean md:new boolean[]{false,true}){
                boolean need=QuickEntryPolicy.wayBackNeeded(fl,q,st,md);if(need)on++;
                check(need==(!fl&&(q==QuickEntryPolicy.OFF||q==7)&&!st&&!md),"way back: floating "+fl+", shortcut "+q+", star "+st+", mode "+md);}
        check(on==2,"only all-off turns the button on (an unknown shortcut value reads as off)");
        // MODE left on with sources back in the stock list opens nothing: not a way back (overnight 12-12)
        check(QuickEntryPolicy.modeWorks(true,new int[0])&&QuickEntryPolicy.modeWorks(true,null),"MODE on, empty or unread list: a way back");
        check(!QuickEntryPolicy.modeWorks(true,new int[]{0x73})&&!QuickEntryPolicy.modeWorks(false,new int[0]),"MODE blocked by the stock list, or off: no way back");
        check(QuickEntryPolicy.wayBackNeeded(false,QuickEntryPolicy.OFF,false,QuickEntryPolicy.modeWorks(true,new int[]{0x73,0x74})),"floating, shortcut, ☆ off and a blocked MODE: the edge button goes on");
        System.out.println("PASS: quick-entry opt-in restore, lock/screen visibility, drag bounds, rotation position, star key restore and toggle, MODE key list check and press, USB change reading, way back");
    }
}
