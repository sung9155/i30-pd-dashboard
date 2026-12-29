package com.veloster.vehicle;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads stored trouble codes from each ECU through the head unit's diagnostic service, the way the stock telematics
 * (com.hkmc.telematics.hscan DiagManager) does it. READ ONLY: it sends UDS 19 02 (or KWP 18 00 FF 00 when an ECU
 * refuses UDS) and, once per read, the engine's OBD 01 (lamp and
 * counters) and 0A (permanent codes); for ECU 번호 the reads in {@link EcuId}'s table (09, 22). Nothing else: no clear (14), no session change (10), no security access (27).
 * The status mask is FF (every code the ECU keeps, as a scan tool asks), not the stock 0D/0C: 0C (pending or
 * confirmed) hid a C1620-78 a scan tool read on a PD (2026-11-05). FF also brings codes whose test has not run yet:
 * {@link Dtc#untested} keeps those out of the count. An ECU that refuses FF (7F 19 31) is asked again
 * with the stock mask. Every raw reply goes to the log (tag VehicleDash) for the diagnostic record.
 *
 *   ServiceManager "com.hkmc.micom.hscanmicomservice", IHscanMicomService (no permission check)
 *   request  sendPacket(0xC7, 0x40, 0x80, 0x40, 0x80|ECU, service bytes)            transact 3
 *   reply    IHscanMicomListener.onEventFromMicom(0xC7, -, 0x80|ECU, reply bytes)    broadcast to every listener;
 *            MICOM reassembles multi-frame replies, so one event carries the whole list.
 * ECU codes are MiComDefine TP_DEVICE_* (CAN 7E0 engine = 0x27 ...). Pacing follows the stock code: 1.75 s for a
 * reply, up to 6 s more while the ECU answers 7F xx 78 (pending).
 */
public final class DtcReader {
    private static final String SERVICE="com.hkmc.micom.hscanmicomservice";
    private static final String SERVICE_IFACE="com.hkmc.hscan.IHscanMicomService";
    private static final String LISTENER_IFACE="com.hkmc.hscan.IHscanMicomListener";
    private static final long REPLY_MS=1750,PENDING_MS=6000,FOREVER=Long.MAX_VALUE/2;

    /** ECUs an i30 PD can carry: name, MICOM code, UDS status mask (stock: 0D powertrain, 0C chassis/body). */
    private static final Object[][] ECUS={
        {"엔진 (EMS)",0x27,0x0D},{"변속기 (TCU)",0x26,0x0D},{"제동 (ABS/ESC)",0x28,0x0C},
        {"조향 (MDPS)",0x21,0x0C},{"에어백 (ACU)",0x23,0x0C},{"바디 (BCM)",0x30,0x0C}};
    private static final int EMS=0x27,ACU=0x23;

    public interface Progress { void step(String ecu); }

    private final Object lock=new Object();
    private final List<byte[]> replies=new ArrayList<byte[]>();
    private int expectEcu=-1;

    /** Reads every ECU in turn on the calling (background) thread. Throws only when the service itself is missing. */
    public static synchronized List<Dtc.Ecu> readAll(final Progress progress) throws Exception {   // one read at a time: the first to end would let the poller back in under the second
        if(!CarModel.current().asks())throw new IllegalStateException("no requests on "+CarModel.current().tag());   // before anything is sent
        final List<Dtc.Ecu> out=new ArrayList<Dtc.Ecu>();
        session(new Job(){public void run(DtcReader r,IBinder svc) throws Exception {
            for(Object[] e:ECUS){
                String name=(String)e[0];int ecu=(Integer)e[1];
                if(progress!=null)progress.step(name);
                Dtc.Ecu got=r.read(svc,name,ecu,(Integer)e[2]);
                out.add(ecu==EMS?r.engine(svc,got):got);
            }}});
        return out;
    }

    /** ECU 번호: each of EcuId's items once, the engine and (tcu) the transmission; what is refused or silent is not asked again. An ECU
     *  silent SILENT times in a row is left. progress is called before every request; what it throws ends the read. */
    static synchronized EcuId.Read readIds(final boolean tcu,final Progress progress) throws Exception {
        if(!CarModel.current().asks())throw new IllegalStateException("no requests on "+CarModel.current().tag());   // before anything is sent
        final EcuId.Read out=new EcuId.Read();
        session(new Job(){public void run(DtcReader r,IBinder svc) throws Exception {
            for(int ecu:tcu?new int[]{EcuId.EMS,EcuId.TCU}:new int[]{EcuId.EMS}){
                out.ecus.add(ecu);int silent=0;byte[] has=null;String name=EcuId.name(ecu);
                for(int i=-1;i<EcuId.ITEMS.length&&silent<SILENT;i++){
                    byte[] q=i<0?EcuId.SUPPORT:EcuId.ITEMS[i].req;
                    if(i>=0&&q[0]==0x09&&!EcuId.supports(has,q[1]))continue;   // the ECU says it has none
                    if(progress!=null)progress.step(name);
                    byte[] a=r.ask(svc,ecu,q,ID_PENDING_MS);
                    StringBuilder s=new StringBuilder();for(byte x:q)s.append(String.format("%02X ",x&255));
                    log(name,s.toString().trim(),a);
                    silent=a==null?silent+1:0;
                    if(i<0)has=a;else{String v=EcuId.value(q,a);if(v!=null)out.got.put(EcuId.Read.at(ecu,EcuId.ITEMS[i]),v);}
                }
            }}});
        return out;
    }
    private static final int SILENT=3;
    /** All the "pending" (7F xx 78) one ECU 번호 request is waited for: some ECUs work a CVN out for seconds, none may hold the channel. */
    private static final long ID_PENDING_MS=15000;

    private interface Job { void run(DtcReader r,IBinder svc) throws Exception; }
    /** The channel for one read: our listener on, the live poller off, and both back whatever happens. */
    private static void session(Job job) throws Exception {
        IBinder svc=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,SERVICE);
        if(svc==null)throw new IllegalStateException(SERVICE+" not found");
        DtcReader r=new DtcReader();
        Binder listener=r.new Listener(),token=new Binder();
        call(svc,1,listener,token);   // registerHscanMicomListener
        ObdLive.diagBusy=true;        // pause the live OBD poller while a read owns the channel
        try{
            for(int i=0;i<30&&ObdLive.asking;i++)Thread.sleep(50);   // the poller sees the flag at its loop's top: let the request it has in flight end first
            job.run(r,svc);
        }finally{try{call(svc,2,listener,token);}finally{ObdLive.diagBusy=false;}}   // unregisterHscanMicomListener; a failed unregister must not leave the OBD poller paused
    }

    /** The engine's lamp, counters and permanent codes, each asked once with the list (no polling): one multi-PID request (the
     *  engine answers the PIDs it has; 01 01 alone when that brings nothing), then mode 0A. What does not come stays "—". */
    private Dtc.Ecu engine(IBinder svc,Dtc.Ecu r) throws Exception {
        byte[] m1=ask(svc,EMS,new byte[]{0x01,0x01,0x21,0x31,0x4d,0x4e},FOREVER);
        log(r.name,"01 01 21 31 4D 4E",m1);
        Dtc.Obd obd=Dtc.parseMode1(m1);
        if(obd==null){m1=ask(svc,EMS,new byte[]{0x01,0x01},FOREVER);log(r.name,"01 01",m1);obd=Dtc.parseMode1(m1);}
        byte[] m0a=ask(svc,EMS,new byte[]{0x0a},FOREVER);
        log(r.name,"0A",m0a);
        List<Dtc> perm=Dtc.parseObd(m0a);
        Dtc.Ecu out=new Dtc.Ecu(r.name,Dtc.markPermanent(r.codes,perm),r.error,r.detail);
        out.lamp=true;out.obd=obd;out.permanent=perm==null?-1:perm.size();
        return out;
    }

    private Dtc.Ecu read(IBinder svc,String name,int ecu,int mask) throws Exception {
        byte[] uds=ask(svc,ecu,new byte[]{0x19,0x02,(byte)0xff},FOREVER);
        log(name,"19 02 FF",uds);
        if(uds!=null&&uds.length>=3&&(uds[0]&255)==0x7f&&(uds[2]&255)==0x31){   // FF out of range: the stock mask
            uds=ask(svc,ecu,new byte[]{0x19,0x02,(byte)mask},FOREVER);
            log(name,String.format("19 02 %02X",mask),uds);
        }
        List<Dtc> codes=Dtc.parseUds(uds);
        if(codes==null){
            byte[] kwp=ask(svc,ecu,new byte[]{0x18,0x00,(byte)0xff,0x00},FOREVER);
            log(name,"18 00 FF 00",kwp);
            codes=Dtc.parseKwp(kwp);
            // Both refused: show the UDS refusal (the one that matters on a UDS car), the KWP one only without it.
            if(codes==null)return uds==null&&kwp==null?new Dtc.Ecu(name,null,"응답 없음 (미장착일 수 있음)",null)
                                                      :new Dtc.Ecu(name,null,"읽기 거부",hex(uds!=null?uds:kwp));
        }
        if(ecu==ACU){
            // The airbag unit's status byte means the opposite on this car's stock code (0 = lamp on); show no status
            // rather than a wrong one.
            List<Dtc> plain=new ArrayList<Dtc>();
            for(Dtc d:codes)plain.add(new Dtc(d.code,d.failureType,-1));
            codes=plain;
        }
        return new Dtc.Ecu(name,codes,null,null);
    }

    /** One request; the positive reply (SID+0x40) or the final negative one (7F SID NRC), null on timeout. Behind ObdLive's 12 s
     *  gate too: waits the rest of them out, and with ACC off sends nothing (no reply would come). pendingMs: how long "pending" may go on in all. */
    private byte[] ask(IBinder svc,int ecu,byte[] request,long pendingMs) throws Exception {
        while(ObdLive.held()){if(ObdLive.ACC.acc()>0)return null;Thread.sleep(200);}
        int sid=request[0]&255;
        synchronized(lock){replies.clear();expectEcu=ecu;}
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(SERVICE_IFACE);
            in.writeByte((byte)0xc7);in.writeByte((byte)0x40);in.writeByte((byte)0x80);
            in.writeByte((byte)0x40);in.writeByte((byte)(0x80|ecu));
            in.writeByteArray(request);
            svc.transact(3,in,out,0);   // sendPacket
            out.readException();
        }finally{in.recycle();out.recycle();}
        long end=android.os.SystemClock.elapsedRealtime()+REPLY_MS,last=end-REPLY_MS+pendingMs;
        synchronized(lock){
            try{
                while(true){
                    while(!replies.isEmpty()){
                        byte[] a=replies.remove(0);
                        if(a.length>=1&&(a[0]&255)==sid+0x40&&(sid!=0x22&&sid!=0x09||echo(a,request)))return a;
                        if(a.length>=3&&(a[0]&255)==0x7f&&(a[1]&255)==sid){
                            if((a[2]&255)==0x78){end=Math.min(last,android.os.SystemClock.elapsedRealtime()+PENDING_MS);continue;}
                            return a;
                        }
                    }
                    long left=end-android.os.SystemClock.elapsedRealtime();
                    if(left<=0)return null;
                    lock.wait(left);
                }
            }finally{expectEcu=-1;}
        }
    }

    /** A value's reply names what was asked: another tester's 22, or our poller's late one, is not it. */
    private static boolean echo(byte[] a,byte[] q){for(int i=1;i<q.length;i++)if(a.length<=i||a[i]!=q[i])return false;return true;}

    /** IHscanMicomListener stub: 1 onSystemReadyChanged(Z), 2 onMicomReadyChanged(Z), 3 onEventFromMicom(BBB[B). */
    private final class Listener extends Binder {
        @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) throws android.os.RemoteException {
            if(code==INTERFACE_TRANSACTION){reply.writeString(LISTENER_IFACE);return true;}
            if(code<1||code>3)return super.onTransact(code,data,reply,flags);
            data.enforceInterface(LISTENER_IFACE);
            if(code==3){
                int rcv=data.readByte()&255;data.readByte();int fl=data.readByte()&255;
                byte[] d=data.createByteArray();
                // Only diagnostic replies (0xC7 with bit 7 of funcL) from the ECU being asked; 0x2F is not a reply.
                if(rcv==0xc7&&(fl&0x80)!=0&&d!=null)synchronized(lock){if((fl&0x7f)==expectEcu){replies.add(d);lock.notifyAll();}}
            }
            if(reply!=null)reply.writeNoException();
            return true;
        }
    }

    private static void call(IBinder svc,int code,IBinder listener,IBinder token) throws Exception {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(SERVICE_IFACE);
            in.writeStrongBinder(listener);in.writeStrongBinder(token);
            svc.transact(code,in,out,0);
            out.readException();
        }finally{in.recycle();out.recycle();}
    }
    private static void log(String ecu,String request,byte[] reply){
        StringBuilder s=new StringBuilder();
        if(reply==null)s.append("no reply");else for(byte x:reply)s.append(String.format("%02X ",x&255));
        android.util.Log.i("VehicleDash","DTC "+ecu+" "+request+": "+s.toString().trim());
    }
    private static String hex(byte[] b){
        StringBuilder s=new StringBuilder();
        for(int i=0;i<b.length&&i<4;i++)s.append(String.format("%02X ",b[i]&255));
        return s.toString().trim();
    }
}
