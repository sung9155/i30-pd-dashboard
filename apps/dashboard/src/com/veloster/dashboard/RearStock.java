package com.veloster.dashboard;

import android.content.Context;
import android.os.IBinder;
import java.lang.reflect.Method;

/** 후방 보기: what the stock camera service (IPgsService) and ModeManager say, read only. Made and asked only while the window is up. */
final class RearStock {
    private static final String API="com.hkmc.pgs.IPgsService";
    private Object pgs,mode;private Method reverse,front,detected,rear,call;private int variant=RearGate.UNKNOWN,turn;
    private final RearGate.Stock now=new RearGate.Stock();
    RearStock(Context c){
        try{
            IBinder b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"com.hkmc.micom.pgs");
            if(b!=null&&API.equals(b.getInterfaceDescriptor())){
                Class<?> api=Class.forName(API);pgs=Class.forName(API+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);
                reverse=api.getMethod("isReverseStatus");front=api.getMethod("isFrontViewOn");variant=ask(api.getMethod("getCameraVariantCode"),pgs);
                try{detected=api.getMethod("getReverseDetectedTime");}catch(NoSuchMethodException e){/* for the log only */}
            }
            Class<?> t=Class.forName("com.hkmc.mode.ModeManager");mode=t.getConstructor(Context.class).newInstance(c);
            rear=t.getMethod("isRearViewOn");call=t.getMethod("isCallingStatus");
        }catch(Exception e){android.util.Log.w("VehicleDash","REAR stock signals: "+e);}
        catch(LinkageError e){android.util.Log.w("VehicleDash","REAR stock signals: "+e);}
    }
    /** All of them now; the call, which only covers the picture, every tenth time. */
    synchronized RearGate.Stock read(){
        now.variant=variant;now.reverse=ask(reverse,pgs);now.front=ask(front,pgs);now.rear=ask(rear,mode);
        if(turn++%10==0)now.call=ask(call,mode);
        return now;
    }
    /** The call asked this time too. */
    synchronized RearGate.Stock all(){turn=0;return read();}
    /** For the log: which of them did not answer (-1). */
    String last(){return "variant "+now.variant+" reverse "+now.reverse+" front "+now.front+" rear "+now.rear+" call "+now.call;}
    private static int ask(Method m,Object o){
        if(m==null||o==null)return RearGate.UNKNOWN;
        try{Object v=m.invoke(o);return v instanceof Boolean?(Boolean)v?1:0:v instanceof Integer?(Integer)v:RearGate.UNKNOWN;}
        catch(Exception e){return RearGate.UNKNOWN;}
    }
    /** The stock service's own time of the reverse signal, for the log. */
    String detected(){try{return detected==null?"?":String.valueOf(detected.invoke(pgs));}catch(Exception e){return "?";}}
}
