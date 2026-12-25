package com.veloster.vehicle;

import com.hkmc.media.IMicomAudioService;
import com.hkmc.media.StreamTypeParameter;

/** VehicleVolume's port to the head unit's audio setup service (from upstream 4c1937d4). Android's own STREAM_MUSIC and the phone's
 *  volume are never touched. Read from the V141 firmware's files only; not yet tried in the car. */
final class MicomVolume implements VehicleVolume.Port {
    private IMicomAudioService service;private int seen=-9;private boolean ok;
    public void open()throws Exception{
        android.os.IBinder b=(android.os.IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"com.hkmc.micom.audiosetup");
        service=b==null?null:IMicomAudioService.Stub.asInterface(b);
        if(service==null)throw new IllegalStateException("no AV volume service");
    }
    public VehicleVolume.Reading read()throws Exception{
        int s=service.getCurStreamType();if(s<0)return null;
        StreamTypeParameter p=service.getStreamTypeParameter(s);
        // channel 1, group 20, type 21 / 22: the music sources. Calls, guidance, chimes and our engine sound (channel 4) have others.
        boolean music=!(p==null||p.getChannel()!=1||p.getTypeGroup()!=20||p.getType()!=21&&p.getType()!=22||p.isHasNoVolume()||p.isNotShowVolume()
            ||p.isNotAdjustVolumeByKnob()||p.getVolumeGroup()<0||"ANNOUNCE".equals(p.getName()));
        if(s!=seen||music!=ok){seen=s;ok=music;   // one line a change of sound: what the car calls it, and whether the knob may move it
            android.util.Log.i("VehicleDash","Car audio volume: stream 0x"+Integer.toHexString(s)+(p==null?" unknown":" "+p.getName()+" channel "+p.getChannel()+" type "+p.getTypeGroup()+"/"+p.getType()+" volume group "+p.getVolumeGroup())+(music?", music":", not music: VOL —"));}
        if(!music)return null;
        int level=service.getVolume(s,0);boolean muted=service.getUserMuteState();
        if(s!=service.getCurStreamType()||level<0||level>VehicleVolume.MAX)return null;
        return new VehicleVolume.Reading(s,p.getVolumeGroup(),level,muted);
    }
    /** As the car's own volume knob: suggested stream 3, one detent, FLAG_VOLUME_REPEAT_DIRECT | FLAG_VOLUME_SHOW_UI. */
    public void step(int direction)throws Exception{android.util.Log.i("VehicleDash","Car audio volume: "+(direction>0?"+1":"-1"));service.adjustsuggestedStreamVolume(3,direction,1,0x08|0x01);}
    public void close(){service=null;}
}
