package com.veloster.diagnostics;

import java.io.File;
import java.io.FileOutputStream;

/** Small private diagnostic log. No exception messages, vehicle values or media metadata. */
public final class ErrorLog implements Thread.UncaughtExceptionHandler {
    public static final int LIMIT=32768;
    private static volatile ErrorLog installed;
    /** The app's version and process id (logcat's pid field) for the crash records (CarCrash); null on the host. */
    public static volatile String version="?",pid;
    /** The car this runs in, asked when a record is written (toString: product, engine, gearbox, auto or picked); null: not said. */
    public static volatile Object car;
    public static String app(){Object c=car;String s=null;try{if(c!=null)s=c.toString();}catch(RuntimeException e){/* the record without it */}return s==null||s.isEmpty()?version:version+" · "+s;}
    /** The phone link's last tries for the crash records (LinkRetry.note sets them); null: none. */
    public static volatile java.util.List<String> link;
    /** Run before the record is written: what must not wait for a dying app (후방 보기 gives the camera back). */
    public static volatile Runnable onCrash;
    private final File directory;
    private final Thread.UncaughtExceptionHandler previous;
    public ErrorLog(File directory,Thread.UncaughtExceptionHandler previous){this.directory=directory;this.previous=previous;}
    public static synchronized void install(File directory){
        if(installed!=null)return;
        ErrorLog logger=new ErrorLog(directory,Thread.getDefaultUncaughtExceptionHandler());
        Thread.setDefaultUncaughtExceptionHandler(logger);installed=logger;
    }
    public static void record(String source,Throwable error){ErrorLog logger=installed;if(logger!=null)logger.write(source,error);}
    /** The installed logger's folder (the crash records the outlet hands to the phone), null before install. */
    public static File dir(){ErrorLog logger=installed;return logger==null?null:logger.directory;}
    public void uncaughtException(Thread thread,Throwable error){
        try{Runnable r=onCrash;if(r!=null)r.run();}catch(Throwable ignored){/* the record all the same */}
        try{write("uncaught",error);long now=System.currentTimeMillis();CarCrash.keep(directory,now,CarCrash.text(now,CarCrash.CRASH,app(),thread.getName(),error,null,recentLog(),link));}
        catch(Throwable ignored){/* the record is best effort */}
        finally{if(previous!=null)previous.uncaughtException(thread,error);else error.printStackTrace(System.err);}
    }
    /** This process's last logcat lines (oldest first), empty when unknown: logcat -t, our pid only (CarCrash.ours). */
    public static java.util.List<String> recentLog(){return recentLog(pid,400);}
    /** The same for a process that may be gone (RearMark), among the last lines lines. */
    public static java.util.List<String> recentLog(String me,int lines){
        java.util.List<String> out=new java.util.ArrayList<String>();if(me==null)return out;
        try{Process p=new ProcessBuilder("logcat","-d","-v","threadtime","-t",String.valueOf(lines)).redirectErrorStream(true).start();
            try{java.io.BufferedReader in=new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream(),"UTF-8"));
                java.util.List<String> pids=java.util.Collections.singletonList(me);
                for(String l;(l=in.readLine())!=null;)if(CarCrash.ours(l,pids))out.add(l);}
            finally{p.destroy();}}
        catch(Throwable ignored){/* no logcat: the stack alone */}
        return out;
    }
    private static String label(String value){
        if(value==null)return "unknown";
        StringBuilder out=new StringBuilder();
        for(int i=0;i<value.length()&&i<120;i++){
            char c=value.charAt(i);out.append(Character.isLetterOrDigit(c)||c=='.'||c=='_'||c=='$'||c=='-'?c:'_');
        }
        return out.toString();
    }
    public synchronized void write(String source,Throwable error){
        // Logging must never replace the original error or interrupt retry/cleanup.
        try{
            StringBuilder out=new StringBuilder("VN-ERROR 1 ");out.append(System.currentTimeMillis()).append(' ').append(label(source)).append('\n');
            Throwable cause=error;
            for(int depth=0;cause!=null&&depth<3;depth++){
                out.append("type ").append(label(cause.getClass().getName())).append('\n');
                StackTraceElement[] frames=cause.getStackTrace();
                for(int i=0;i<frames.length&&i<12;i++){
                    StackTraceElement f=frames[i];out.append(" at ").append(label(f.getClassName())).append('.').append(label(f.getMethodName())).append(':').append(f.getLineNumber()).append('\n');
                }
                Throwable next=cause.getCause();if(next==cause)break;cause=next;
            }
            byte[] bytes=out.toString().getBytes("UTF-8");
            if(bytes.length>LIMIT)return;
            if(!directory.isDirectory()&&!directory.mkdirs())return;
            File current=new File(directory,"errors.log"),old=new File(directory,"errors.previous.log");
            if(current.length()+bytes.length>LIMIT){
                if(old.exists()&&!old.delete())return;
                if(!current.renameTo(old))return;
            }
            FileOutputStream stream=new FileOutputStream(current,true);
            try{stream.write(bytes);}finally{stream.close();}
        }catch(Throwable ignored){/* Best effort, including a full/unavailable filesystem. */}
    }
}
