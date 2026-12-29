package com.veloster.vehicle;

import java.io.File;
import java.io.IOException;

/** 녹음 엔진음 음원팩 (from upstream 1662568e · 1fbe28d3 · e1540180): the car has no internet, so the phone fetches upstream's
 *  release asset vn-engine-nemesis-v1.zip (NEMESIS recordings, AGPL-3.0, its license and SOURCE.json inside; not in any
 *  APK) and hands it over the link (PackIn). Then EnginePackZip unpacks the known names and checks every recording before it
 *  replaces the old folder. Plain Java: host-tested (EnginePackInTest). */
public final class EnginePackIn {
    private EnginePackIn(){}
    public static final String URL="https://github.com/reikop/veloster-n-dashboard/releases/download/v1.19.6/vn-engine-nemesis-v1.zip",
        SHA="1854f5eb175a274b55133362caab8f504fa5a102b2ef25fc32dadb18664ff7d4",PART="engine-pack.part";
    public static final int SIZE=2063281;
    /** The app's files folder (VehicleDash); null: not ready. */
    public static volatile File files;
    /** Bumped after each install: EngineSound reopens the pack. */
    public static volatile int gen;
    /** installed() as last looked (the settings row reads it: no file access while drawing). */
    public static volatile boolean ready;
    private static final PackIn IN=new PackIn("pack",SHA,SIZE,PART){
        File files(){return files;}
        boolean installed(){return EnginePackIn.installed();}
        int install(byte[] zip)throws IOException{int n=EnginePackZip.install(zip,EngineSamplePack.folder(files));ready=true;gen++;return n;}};
    public static boolean installed(){File f=files;return f!=null&&EngineSamplePack.installed(EngineSamplePack.folder(f));}
    /** The files folder, and ready from it (VehicleDash at the engine's start). */
    public static void use(File dir){files=dir;ready=installed();}
    public static String command(String line){return IN.command(line);}
}
