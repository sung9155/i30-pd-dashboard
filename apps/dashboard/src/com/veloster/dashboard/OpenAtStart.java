package com.veloster.dashboard;

/** 시동 때 계기판 열기 (owner 12-25, 화면 옵션, off by default): the dashboard opens by itself once a start, over the stock home only.
 *  The rules, plain Java (tests/OpenAtStartTest); BootReceiver sets the one alarm and asks the head unit when it fires.
 *  A start: a boot (BOOT_COMPLETED, QUICKBOOT_POWERON), or the ignition on again while the head unit stayed up (ObdLive.started).
 *  Not one: an update, a crash, a restart of this app. Something in the way when it is due: not in this start any more. */
public final class OpenAtStart {
    private OpenAtStart(){}
    public static final String KEY="open_at_start";
    /** How long after the start: the end of the boot rush (BootQuiet), at the least the 12 s the ignition gets to itself
     *  (ObdSchedule.AccHold; OBD keeps its own gate), when the stock screens and CarPlay come back too. */
    public static long delayMs(long uptimeMs){return Math.max(com.veloster.vehicle.ObdSchedule.AccHold.WAIT_MS,BootQuiet.holdMs(uptimeMs));}
    /** Why the dashboard stays shut now, or null: open it. acc: the stock status (0 on, -1 not said: a bench unit); front: the
     *  package on screen, home: the stock home's. Anything but the home is left alone: CarPlay, Android Auto, a call, the
     *  navigation, whatever was opened meanwhile, and not to be read. */
    public static String stop(boolean on,boolean shown,int acc,boolean camera,boolean call,String front,String home){
        return !on?"off":shown?"already open":acc>0?"ignition off":camera?"rear camera":call?"call":home==null||!home.equals(front)?"in front "+front:null;}
}
