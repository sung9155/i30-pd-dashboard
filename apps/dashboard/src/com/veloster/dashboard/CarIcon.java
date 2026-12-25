package com.veloster.dashboard;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;
import com.veloster.vehicle.CarModel;

/** This app's icon with the car's name on it (owner 12-25, B): one alias of DashboardActivity per car in the manifest, one of them on.
 *  A fresh install shows the nameless one until this runs (the installer's WAY_BACK_ASK, a start-up, or the first opening).
 *  Everything that opens the dashboard by name uses DashboardActivity itself, which is never switched off. */
final class CarIcon {
    private CarIcon(){}
    /** Off the main thread; five short questions to the package manager, and nothing written when the right one is already on. */
    static void follow(final Context c){
        final Context app=c.getApplicationContext();final String want=CarModel.icon(CarModel.bench!=null?CarModel.bench:android.os.Build.PRODUCT);
        new Thread(new Runnable(){public void run(){
            synchronized(CarIcon.class){try{
                PackageManager p=app.getPackageManager();
                set(p,app,want,true);   // on first: there is always one that opens
                for(String s:CarModel.ICONS)if(!s.equals(want))set(p,app,s,false);
            }catch(RuntimeException e){Log.w("VehicleDash","car icon not set: "+e);}}}},"car-icon").start();
    }
    private static void set(PackageManager p,Context app,String icon,boolean on){
        ComponentName n=new ComponentName(app.getPackageName(),"com.veloster.dashboard.Icon_"+icon);int s=p.getComponentEnabledSetting(n);
        boolean now=s==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT?icon.equals(CarModel.ICONS[0]):s==PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        if(now==on)return;
        p.setComponentEnabledSetting(n,on?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
        Log.i("VehicleDash","ICON "+icon+(on?" on":" off"));
    }
}
