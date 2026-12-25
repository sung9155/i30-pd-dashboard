package com.hkmc.media;
/** Compile-only V141 automotive API. The head unit supplies the implementation. */
public class StreamTypeParameter {
    public String getName(){return null;}
    public int getChannel(){return -1;}
    public int getType(){return -1;}
    public int getTypeGroup(){return -1;}
    public int getVolumeGroup(){return -1;}
    public boolean isHasNoVolume(){return true;}
    public boolean isNotAdjustVolumeByKnob(){return true;}
    public boolean isNotShowVolume(){return true;}
    public int getSoundPriority(){return -1;}
    public boolean isMuteMain(){return false;}
    public void setSoundPriority(int priority){}
    public void setMuteMain(boolean mute){}
    /** POSITION_DRIVER 1 · PASSENGER 2 · FRONT 3 · REAR 4 · CENTER 5 · FRONT_REAR 6, -1 unset (V141 automotive.odex). */
    public int getSoundPosition(){return -1;}
    public void setSoundPosition(int position){}
}
