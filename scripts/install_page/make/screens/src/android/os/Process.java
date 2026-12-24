package android.os;
/** PC stand-in: priorities are the head unit's business. */
public final class Process{
    public static final int THREAD_PRIORITY_BACKGROUND=10;
    public static int myTid(){return 1;}
    public static void setThreadPriority(int priority){}
    public static void setThreadPriority(int tid,int priority){}
}
