package com.veloster.vehicle;

import android.content.Context;
import com.hkmc.media.MicomAudioManager;
import com.hkmc.media.StreamTypeParameter;

/** 음악과 섞기 (from upstream 6095b96b · 9ae46ddd · 67d589cf): an app-owned alert channel (createStreamType) mixed beside the
 *  music source at the same priority, so a continuous engine sound does not take the alarm or navi path over the music.
 *  Upstream checked it on the Veloster's V141. Ours (HYUNDAIA V141 automotive.odex, 2026-12-19): StreamTypeParameter
 *  CHANNEL_TTS 4, CREATESTREAM_TYPE_TTS_BEEP_NAVI_PRIORITY 1000, TYPE_TTS_BEEP 0x3c, TYPE_GROUP_NAVI 0x32,
 *  VolumeGroup.VOLUMEGROUP_VOICE_GUIDANCE 0x26, SoundPriorityOption.SAME_MIX_AV_NAVI 3: the same. The allocated id (from
 *  0x44) and the mix itself are not tried in our car yet; anything different and EngineSound goes back to route 0.
 *  소리 위치 (2026-12-20, owner): StreamTypeParameter.mSoundPosition picks the speakers. V141 MicomAudioService.startAudioImplTTS
 *  sends 0x207 AUDIO_SET_NAVI_TTS_MODE_C with mode 3 KAKAO_TTS (front) for FRONT 3, 4 REAR_TTS for REAR 4 and 5 KAKAO_TTS_ALL
 *  (every speaker) for FRONT_REAR 6 (ro.product.opt.stepofspec >= 0x50; ours 90). Unset (-1) it is 1 NAVI_MODE, which NEMESIS
 *  (Gen5W NaviBus) heard on the driver's speaker alone: this channel never starts without a position. The stock SYSTEM ALARM
 *  0x41 (route 0) has FRONT in the firmware's own table, which is why the engine sound was front only. */
final class EngineAudioRoute {
    static final int PCM_STREAM=5; // STREAM_NOTIFICATION, independent of the selected music source
    private static final int CHANNEL=4,REQUEST_TYPE=1000,TYPE=0x3c,GROUP=0x32;
    private static final int VOICE_VOLUME=0x26,PRIORITY_SAME=3; // V141; Gen5W's voice volume group differs
    private final MicomAudioManager manager;
    private final String owner;
    private final int type,position;
    private boolean refused;
    /** StreamTypeParameter.POSITION_FRONT, POSITION_REAR, POSITION_FRONT_REAR. */
    static final int FRONT=3,REAR=4,ALL=6;
    /** The 0x207 mode the firmware sends for a position (startAudioImplTTS), for the log: -1 not one of ours. */
    static int mode(int position){return position==ALL?5:position==REAR?4:position==FRONT?3:-1;}

    private EngineAudioRoute(Context context,String client,int position){
        if(mode(position)<0)throw new IllegalArgumentException("No speaker position");
        this.position=position;
        manager=new MicomAudioManager(context);
        owner=context.getPackageName()+"."+client;
        type=manager.createStreamType(owner,CHANNEL,REQUEST_TYPE);
        // Allocated IDs start at 0x44. Never configure or close a built-in music/navigation source.
        if(type<0x44||type>0x43+1000)throw new IllegalStateException("No private audio channel");
        apply();
        if(!manager.setStreamTypeVolumeGroup(type,VOICE_VOLUME)||!configured(parameters()))
            throw new IllegalStateException("Audio mix settings were not accepted");
        // Every global/source volume and every stock type's parameters stay unchanged: only our own type is set.
    }
    /** Our type's mix: same priority as the music, music not muted, the speaker position. startAudio reads it, so before it. */
    private void apply(){
        StreamTypeParameter p=parameters();
        p.setSoundPriority(PRIORITY_SAME);
        p.setMuteMain(false);
        p.setSoundPosition(position);
        manager.setStreamTypeParameter(type,p);
    }

    static EngineAudioRoute prepare(Context context,int position){return prepare(context,"engine",position);}
    /** 카세트's sounds (from upstream 6e165dac): a channel of their own (the micom keeps one id per client name), so that a short one still
     *  ending when the engine sound comes on closes nothing but itself. Front speakers, as the alarm path they had. */
    static EngineAudioRoute prepareCassette(Context context){return prepare(context,"cassette",FRONT);}
    private static EngineAudioRoute prepare(Context context,String client,int position){
        try{return new EngineAudioRoute(context,client,position);}
        catch(RuntimeException|LinkageError e){
            android.util.Log.w("VehicleDash",client+": private mix unavailable",e);return null;
        }
    }
    int type(){return type;}
    Object router(){return manager;}

    private StreamTypeParameter parameters(){
        StreamTypeParameter p=manager.getStreamTypeParameter(type);
        if(p==null||!owner.equals(p.getName())||p.getChannel()!=CHANNEL||p.getType()!=TYPE||p.getTypeGroup()!=GROUP)
            throw new IllegalStateException(owner+": channel identity changed");
        return p;
    }
    private boolean configured(StreamTypeParameter p){
        return p.getSoundPriority()==PRIORITY_SAME&&!p.isMuteMain()&&p.getVolumeGroup()==VOICE_VOLUME&&p.getSoundPosition()==position;
    }
    boolean start(){
        if(refused)return false;
        boolean started=false;
        try{
            if(!configured(parameters()))throw new IllegalStateException(owner+": mix changed");
            started=manager.startAudio(type);
            if(!started){refused=true;return false;}
            apply();   // once more after the start, as NEMESIS does, in case the start rebuilt the type from its defaults (endAudio reads it too)
            StreamTypeParameter p=parameters();
            if(!configured(p))throw new IllegalStateException(owner+": mix changed during start");
            android.util.Log.i("VehicleDash",owner+": mix 0x"+Integer.toHexString(type)+" position "+p.getSoundPosition()+" 0x207 mode "+mode(p.getSoundPosition()));
            return true;
        }catch(RuntimeException|LinkageError e){
            // A confirmed start belongs to us; a false/ambiguous start must never end another route.
            if(started)close();
            refused=true;android.util.Log.w("VehicleDash",owner+": mix start refused",e);return false;
        }
    }
    void close(){
        if(refused)return;
        try{parameters();manager.endAudio(type);}
        catch(RuntimeException|LinkageError e){
            refused=true;android.util.Log.w("VehicleDash",owner+": mix close refused",e);
        }
    }
}
