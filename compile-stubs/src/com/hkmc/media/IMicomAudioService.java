package com.hkmc.media;

import android.os.RemoteException;

/** Compile-only subset of the V141 audio setup service (automotive.odex): the head unit's own AIDL proxy is used. */
public interface IMicomAudioService {
    int getCurStreamType() throws RemoteException;
    StreamTypeParameter getStreamTypeParameter(int stream) throws RemoteException;
    int getVolume(int stream,int flags) throws RemoteException;
    boolean getUserMuteState() throws RemoteException;
    void adjustsuggestedStreamVolume(int suggested,int direction,int repeat,int flags) throws RemoteException;
    abstract class Stub extends android.os.Binder implements IMicomAudioService {
        public static IMicomAudioService asInterface(android.os.IBinder binder){return null;}
    }
}
