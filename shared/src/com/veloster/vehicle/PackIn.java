// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A file the phone fetches for the car and hands over the outlet's line link in parts (녹음 엔진음 음원팩: EnginePackIn, the
 *  Veloster's 3D model: ModelPack). Only the pinned bytes are kept: size and SHA-256 at begin and again at end.
 *  <pre>
 *  {"cmd":NAME,"a":"ask"}  → {"ack":NAME,"r":"idle","have":0|1,"got":BYTES}   (have: installed; got: a part kept to resume)
 *  {"cmd":NAME,"a":"begin","sha":SHA,"size":N}  → {"ack":NAME,"r":"recv","got":X}   (another sha or size: r bad)
 *  {"cmd":NAME,"a":"part","o":OFFSET,"d":"&lt;b64&gt;"}  → {"ack":NAME,"r":"recv","got":X} (X ≠ OFFSET+len: go back to X)
 *  {"cmd":NAME,"a":"end"}  → {"ack":NAME,"r":"done","n":FILES} or {"ack":NAME,"r":"fail","why":..}
 *  </pre>
 *  Plain Java: host-tested (EnginePackInTest, ModelPackTest). */
abstract class PackIn {
    static final int MAX_PART=8192;
    private static final Pattern A=Pattern.compile("\"a\"\\s*:\\s*\"(\\w+)\""),O=Pattern.compile("\"o\"\\s*:\\s*(\\d+)"),
        D=Pattern.compile("\"d\"\\s*:\\s*\"([A-Za-z0-9+/=]*)\""),S=Pattern.compile("\"sha\"\\s*:\\s*\"([0-9a-f]{64})\""),N=Pattern.compile("\"size\"\\s*:\\s*(\\d+)");
    private final String name,sha,part;private final int size;
    PackIn(String name,String sha,int size,String part){this.name=name;this.sha=sha;this.size=size;this.part=part;}
    /** The app's files folder; null: not ready. */
    abstract File files();
    abstract boolean installed();
    /** The checked bytes into place; how many files. */
    abstract int install(byte[] pack)throws IOException;
    private String ack(String r,String more){return "{\"ack\":\""+name+"\",\"r\":\""+r+"\""+more+"}";}
    synchronized String command(String line){
        File f=files();if(f==null)return ack("busy","");
        Matcher a=A.matcher(line);String act=a.find()?a.group(1):"";
        File p=new File(f,part);long got=p.length();
        try{
            if(act.equals("ask"))return ack("idle",",\"have\":"+(installed()?1:0)+",\"got\":"+got);
            if(act.equals("begin")){Matcher s=S.matcher(line),n=N.matcher(line);
                if(!s.find()||!n.find()||!sha.equals(s.group(1))||Long.parseLong(n.group(1))!=size)return ack("bad","");
                if(got>size){p.delete();got=0;}
                return ack("recv",",\"got\":"+got);}
            if(act.equals("part")){Matcher o=O.matcher(line),d=D.matcher(line);
                if(!o.find()||!d.find())return ack("bad","");
                byte[] b=BtUpdate.unb64(d.group(1));long at=Long.parseLong(o.group(1));
                if(b==null||b.length>MAX_PART||at+b.length>size)return ack("bad","");
                if(at==got){RandomAccessFile w=new RandomAccessFile(p,"rw");try{w.seek(at);w.write(b);}finally{w.close();}got+=b.length;}
                return ack("recv",",\"got\":"+got);}
            if(act.equals("end")){
                if(got!=size)return ack("recv",",\"got\":"+got);
                byte[] all=new byte[size];RandomAccessFile r=new RandomAccessFile(p,"r");try{r.readFully(all);}finally{r.close();}
                p.delete();   // checked or not, it is not kept: a bad one starts again from 0
                if(!sha.equals(sha(all)))return ack("fail",",\"why\":\"sha256\"");
                return ack("done",",\"n\":"+install(all));}
            if(act.equals("cancel")){p.delete();return ack("idle",",\"have\":"+(installed()?1:0)+",\"got\":0");}
        }catch(IOException|RuntimeException e){return ack("fail",",\"why\":"+quote(String.valueOf(e.getMessage())));}
        return ack("bad","");
    }
    static String sha(byte[] b){
        try{StringBuilder s=new StringBuilder();for(byte v:java.security.MessageDigest.getInstance("SHA-256").digest(b)){s.append(Character.forDigit((v>>4)&15,16));s.append(Character.forDigit(v&15,16));}return s.toString();}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static String quote(String s){StringBuilder b=new StringBuilder();MediaLine.json(b,s.length()>80?s.substring(0,80):s);return b.toString();}
}
