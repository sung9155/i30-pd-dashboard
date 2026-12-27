package com.veloster.vehicle;

import android.content.Context;
import java.io.InputStream;

/** Read and check the fixed model only when the preset is requested. */
public final class UserV6Load {
    private UserV6Load(){}
    private static boolean pending;
    public static synchronized void prepare(final Context context){
        if(pending||UserV6.ready())return;
        pending=true;
        final Context application=context.getApplicationContext();
        new Thread("V6 model"){
            public void run(){
                try{
                    InputStream stream=application.getAssets().open("sounds/user_v6.bin");
                    try{UserV6.prepare(stream);}finally{stream.close();}
                    android.util.Log.i("VehicleDash","V6 model ready");
                }catch(Exception e){android.util.Log.e("VehicleDash","V6 model unavailable",e);}
                finally{synchronized(UserV6Load.class){pending=false;}}
            }
        }.start();
    }
}
