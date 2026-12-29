// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** The Veloster's 3D model, apart from the apps (owner 2026-12-28): CC BY-NC-SA 4.0, non-commercial, so no APK carries it.
 *  i30pd-veloster-3d.zip (scripts/modelpack.py) is a release file; the phone app fetches it and sends it to the car (PackIn,
 *  "model"), or it lies on a USB stick as it is. Only the pinned size and SHA-256 are taken, into the app's own folder, and
 *  the ZIP is read from there. Without it a Veloster shows no 3D car but how to get one, never the i30.
 *  Plain Java: host-tested (ModelPackTest). */
public final class ModelPack {
    private ModelPack(){}
    public static final String NAME="i30pd-veloster-3d.zip",SHA="ec80f7cc67997a3924fe8f38a4da7a000e08734258e0997d9aaee258ba385d43";
    public static final int SIZE=2038768;
    private static final String AT="https://github.com/sung9155/i30-pd-dashboard/releases/";
    /** The stable release's file, else the test one's: the same bytes. */
    public static final String[] URLS={AT+"latest/download/"+NAME,AT+"download/test/"+NAME};
    private static volatile File files;private static volatile File[] roots={};
    /** The pack is in the app's folder (no file access: drawing reads it). */
    public static volatile boolean ready;
    private static final PackIn IN=new PackIn("model",SHA,SIZE,"model-pack.part"){
        File files(){return files;}
        boolean installed(){return ready;}
        int install(byte[] zip)throws IOException{put(zip);return 1;}};
    /** The app's files folder, and where else find() looks (USB sticks, the head unit's storage; none on the phone). */
    public static void use(File dir,File... more){roots=more;files=dir;ready=file().length()==SIZE;}   // its sha256 was checked before it was kept
    private static File file(){return new File(files,NAME);}
    /** This car's model comes in the pack and the pack is not here. */
    public static boolean missing(){return CarModel.current().pack3d()&&!ready;}
    public static String command(String line){return IN.command(line);}
    /** The pack here, or copied in from a stick that has it (at its root or in i30dashboard/). Reads files: not on the main thread. */
    public static synchronized boolean find(){
        if(files==null||ready)return ready;
        for(File r:roots)for(String d:new String[]{"","i30dashboard/"}){File f=new File(r,d+NAME);
            if(f.length()==SIZE)try{put(read(f));return true;}catch(IOException e){/* another file of that size, a stick pulled out: the next */}}
        return false;
    }
    private static byte[] read(File f)throws IOException{
        byte[] b=new byte[SIZE];java.io.DataInputStream in=new java.io.DataInputStream(new FileInputStream(f));try{in.readFully(b);}finally{in.close();}return b;}
    /** The bytes into place when they are the pinned ones (written aside first: a kill leaves no half file). */
    public static synchronized void put(byte[] zip)throws IOException{
        if(zip.length!=SIZE||!SHA.equals(PackIn.sha(zip)))throw new IOException("sha256");
        File t=new File(files,NAME+".new");FileOutputStream o=new FileOutputStream(t);try{o.write(zip);o.getFD().sync();}finally{o.close();}
        if(!t.renameTo(file())){t.delete();throw new IOException("rename");}
        ready=true;
    }
    /** One file of the pack. */
    public static InputStream open(String name)throws IOException{
        final ZipFile z=new ZipFile(file());ZipEntry e=z.getEntry(name);
        if(e==null){z.close();throw new IOException("not in the pack: "+name);}
        return new FilterInputStream(z.getInputStream(e)){@Override public void close()throws IOException{try{super.close();}finally{z.close();}}};
    }
}
