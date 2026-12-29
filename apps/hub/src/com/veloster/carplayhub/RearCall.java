// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.carplayhub;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;

/**
 * ☆ · MODE → 후방 카메라: the press goes to the dashboard, which opens the camera, or closes it and goes back (its RearKey, RearGate).
 * A dashboard that does not take it (older, 정식, not there) answers nothing, and is opened as before. The PendingIntent tells it the
 * press is from here: a broadcast's sender is not known on Android 4.2.
 */
final class RearCall {
    interface Answer{void taken(boolean yes);}
    /** One ☆ or MODE press. */
    static void press(Context context){
        final Context c=context.getApplicationContext();
        send(c,false,new Answer(){public void taken(boolean yes){Log.i("VNCarPlayHub","rear camera key: "+(yes?"taken":"not taken, dashboard only"));if(!yes)dashboard(c);}});
    }
    /** Picked for a button in the settings: the dashboard's own 후방 보기 goes on with it. */
    static void enable(Context context,Answer answer){send(context.getApplicationContext(),true,answer);}
    static void dashboard(Context c){
        try{c.startActivity(QuickEntryService.dashboardIntent());}catch(RuntimeException e){Log.w("VNCarPlayHub","dashboard not opened",e);}
    }
    private static void send(Context c,boolean enable,final Answer answer){
        try{
            Intent i=new Intent("com.veloster.dashboard.REAR_KEY").setClassName(SupportLog.DASHBOARD,"com.veloster.dashboard.BootReceiver")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND|Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                .putExtra("at",SystemClock.elapsedRealtime()).putExtra("enable",enable)
                .putExtra("from",PendingIntent.getBroadcast(c,0,new Intent("com.veloster.carplayhub.REAR_CALL").setPackage(c.getPackageName()),0));
            c.sendOrderedBroadcast(i,null,new BroadcastReceiver(){public void onReceive(Context x,Intent y){answer.taken(getResultCode()==1);}},null,0,null,null);
        }catch(RuntimeException e){Log.w("VNCarPlayHub","rear camera key not sent",e);answer.taken(false);}
    }
}
