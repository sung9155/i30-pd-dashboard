package k88;

/**
 * 집 헤드유닛 대역: the car's signals, made up. A drive is keyframes ("sec:kmh:lever:pedal:brake", straight lines between
 * them); at() gives the state, block() the hscan bytes for it (HscanFrameDecoder's framing, Telemetry.hscanPd's bits), obd()
 * an ECU's reply. No Android in here, so tests/test_k88_head.py puts its output through the app's own decoder.
 */
public final class HeadSignals {
    /** The PD's slot to this car's, -1 = the car does not send it (CarModel.slot the other way round). */
    public interface Slots { int car(int pd); int size(int pd,int full); }
    public static final int EMS=0x27,TCU=0x26,BCM=0x30;
    private static final double[] RPM_PER_KMH={0,149,87,55,37,29.5,24,20};   // made-up gears, near a 7-speed's
    private static final int[] HEADER={255,11,142,1,139,199,1,0};

    public static final class State {
        public double kmh,pedal,brake,rpm,lat,lon,steer,boost,coolant=86,oil=92,volt=14.1;
        public char lever='P';public int gear;public boolean engine=true;public int mode;   // mode: 0 normal, 1 sport, 3 eco (CLU13)
        public int odd,even;
    }
    private final double[][] keys;private final char[] levers;private final boolean loop;
    public final State now=new State();private double last=-1,rpm=0;

    /** engine off: "off" as the lever of a keyframe ('X'). */
    public HeadSignals(String drive,boolean loop){
        String[] k=drive.trim().split("\\s+");keys=new double[k.length][];levers=new char[k.length];this.loop=loop;
        for(int i=0;i<k.length;i++){String[] f=k[i].split(":");
            if(f.length!=5||f[2].length()!=1||"PRNDX".indexOf(f[2])<0)throw new IllegalArgumentException("keyframe sec:kmh:lever:pedal:brake: "+k[i]);
            keys[i]=new double[]{Double.parseDouble(f[0]),Double.parseDouble(f[1]),Double.parseDouble(f[3]),Double.parseDouble(f[4])};levers[i]=f[2].charAt(0);
            if(i>0&&keys[i][0]<=keys[i-1][0])throw new IllegalArgumentException("time goes back: "+k[i]);}
    }
    public double length(){return keys[keys.length-1][0];}
    public State at(double t){
        double end=length();if(loop&&end>0)t%=end;
        int i=0;while(i+1<keys.length&&keys[i+1][0]<=t)i++;
        double[] a=keys[i],b=i+1<keys.length?keys[i+1]:a;double f=b==a?0:(t-a[0])/(b[0]-a[0]);
        double dt=last<0||t<last?0.081:Math.max(0.001,t-last);last=t;
        State s=now;double was=s.kmh;
        s.kmh=a[1]+(b[1]-a[1])*f;s.pedal=a[2]+(b[2]-a[2])*f;s.brake=a[3]+(b[3]-a[3])*f;s.lever=levers[i];s.engine=levers[i]!='X';
        double top=1700+s.pedal*45;   // where the gearbox shifts up
        if(s.lever!='D')s.gear=0;
        else{if(s.gear<1)s.gear=1;
            while(s.gear<7&&s.kmh*RPM_PER_KMH[s.gear]>top)s.gear++;
            while(s.gear>1&&s.kmh*RPM_PER_KMH[s.gear]<1150)s.gear--;}
        double want=!s.engine?0:Math.max(780+s.pedal*12,s.gear>0?s.kmh*RPM_PER_KMH[s.gear]:0);
        rpm+=(want-rpm)*(1-Math.exp(-dt/0.15));s.rpm=s.engine?Math.max(rpm,700):rpm<30?0:rpm;
        s.lon=dt>0.5?0:s.lon+((s.kmh-was)/3.6/dt/9.80665-s.lon)*0.3;s.lat=s.kmh>5?0.15*Math.sin(t*0.4):0;s.steer=s.kmh>5?20*Math.sin(t*0.4):0;
        s.boost=!s.engine?0:Math.max(-0.05,s.pedal/100*1.1);s.volt=s.engine?14.1:12.4;
        s.odd=s.gear%2==1?s.gear:s.gear>0&&s.gear<7?s.gear+1:0;s.even=s.gear>0&&s.gear%2==0?s.gear:s.gear>0?s.gear+1>6?6:s.gear+1:0;
        return s;
    }

    private byte[] f;private int at,count,tick;
    private void put(Slots m,int pd,int... all){
        int[] d=java.util.Arrays.copyOf(all,m.size(pd,all.length));
        int slot=m.car(pd);if(slot<0||slot>255)return;
        if(at+2+d.length>263)throw new IllegalStateException("block full at slot "+pd);
        f[at++]=(byte)slot;f[at++]=(byte)d.length;for(int v:d)f[at++]=(byte)v;count++;
    }
    private void open(){f=new byte[264];for(int i=0;i<8;i++)f[i]=(byte)HEADER[i];f[8]=(byte)0xc7;at=11;count=0;}
    private byte[] shut(){f[9]=(byte)count;int x=0;for(int i=0;i<263;i++)x^=f[i]&255;f[263]=(byte)x;return f;}
    private static int lim(double v,int max){return (int)Math.max(0,Math.min(max,Math.round(v)));}

    /** One 81 ms block: two frames of 264 bytes. slots in the PD's numbers, sent under the car's (m); an IG has its speed elsewhere. */
    public byte[] block(Slots m){
        State s=now;tick++;byte[] out=new byte[528];
        open();
        int v=lim(s.kmh*2,510),n=lim(s.rpm*4,65534),tq=lim(4+s.pedal*0.8,99),tqi=lim(tq/0.390625,254);
        put(m,0x02,0,v&255,v>>8,0);
        put(m,0x101,v&255,v>>8,0,0,0,0);                                               // GW_SPEED (IG)
        int odo=123450;put(m,0x03,odo&255,odo>>8&255,odo>>16,0);put(m,0x100,odo&255,odo>>8&255,odo>>16,0,0,0,0,0);   // 12345 km
        put(m,0x04,(78&3)<<6,78>>2,s.mode,420&255,420>>8,0,0,0);                        // 7.8 L/100km, 420 km
        put(m,0x102,(420&63)<<2,420>>6,0,0,0,0);
        put(m,0x08,0,tqi,n&255,n>>8,tqi,8,lim(s.kmh,254),0);
        put(m,0x09,(3<<6)|27,lim((s.coolant+48)/0.75,254),0,0,s.brake>0.5?2:1,lim((s.pedal*0.6+4+15.02)/0.46948,254),lim(s.pedal/0.390625,254),16);
        put(m,0x0a,(17<<3),0,0,lim(s.volt*10,200),0,0,0,0);
        put(m,0x0b,0,0,lim((31+48)/0.75,254),0,0,0,0,0);
        put(m,0x0c,0,0,0,0,0,0,lim(((s.pedal>70?8:22)+35.625)/0.375,254),0);
        double baro=(17*10.731613+458.98)*1.33322;int bst=lim((s.boost*1000+baro)/1.322,4000);
        put(m,0x0e,0,40,(bst&15)<<4,bst>>4,0,0,0,0);
        put(m,0x10,0,0,0,0,0,78,0,0);
        byte[] one=shut();System.arraycopy(one,0,out,0,264);
        open();
        put(m,0x01,0,0,0,0,0,0,0,0);
        put(m,0x12,0,0,(s.lever=='P'?2:1)<<3,0,0,0,0);
        int la=lim((s.lat*9.80665+10.23)*100,2046),lo=lim((s.lon*9.80665+10.23)*100,2046),br=lim(s.brake*10,4000),yaw=4095;
        put(m,0x13,la&255,(la>>8)|((lo&7)<<5),lo>>3,(br&63)<<2,br>>6,yaw&255,yaw>>8,0);
        put(m,0x14,0,0,0,lim((18+40)*2,254),0,0,0,0);
        put(m,0x17,0,(2048&31)<<3,2048>>5,0,0,0,0,0);
        int a=(int)Math.round(s.steer*10);put(m,0x19,a&255,a>>8&255,0,0,0);
        put(m,0x1b,0,0,0,0,0,0,0,0);put(m,0x1c,0,0,0,0);
        put(m,0x1d,0,s.lever=='R'?7:s.lever=='N'?6:s.lever=='D'?5:0,0,0,0,0,0,tick&255);
        put(m,0x1f,0,0,s.gear<<4,0,0,0,0,0);
        put(m,0x20,0,1,34,34,33,33);
        int fuel=lim(s.engine?s.rpm*(0.006+s.pedal*0.0006)/0.04608:0,60000);put(m,0x21,fuel&255,fuel>>8,0,0,0,0);
        int amp=lim(((s.engine?4:-9)+327)*100,65534),mv=lim((s.volt-6)*1000,16000),bt=130;
        put(m,0x00,amp&255,amp>>8,68,mv&255,(mv>>8)|((bt&3)<<6),bt>>2,0,0);
        byte[] two=shut();System.arraycopy(two,0,out,264,264);
        return out;
    }

    /** An ECU's whole reply; a 7F refusal; null = no answer. The petrol 1.6 with the 7DCT. */
    public byte[] obd(int ecu,byte[] q){
        State s=now;int sid=q[0]&255,id=q.length>2?(q[1]&255)<<8|q[2]&255:q.length>1?q[1]&255:0;
        if(sid==0x19)return new byte[]{0x59,q.length>1?q[1]:0,(byte)0xff};   // no trouble codes
        if(sid==0x03||sid==0x07||sid==0x0a)return new byte[]{(byte)(sid+0x40),0};
        if(ecu==EMS&&sid==1)switch(id){
            case 0x00:return ok(q,6,0xbe,0x3f,0xa8,0x13);
            case 0x01:return ok(q,6,0,7,0xe1,0);
            case 0x0b:return ok(q,3,lim(98+s.boost*100,255));
            case 0x2f:return ok(q,3,158);                                    // 62 %
            case 0x3c:{int c=lim((520+s.pedal*2+40)*10,65535);return ok(q,4,c>>8,c&255);}
            case 0x43:{int l=lim((18+s.pedal)*2.55,65535);return ok(q,4,l>>8,l&255);}
            case 0x46:return ok(q,3,18+40);
            default:return null;}
        if(ecu==EMS&&sid==0x22&&(id==0xE001||id==0xE003||id==0xE00A)){byte[] r=ok(q,54);r[3+34]=(byte)lim((s.oil+49.2)/0.7435,254);return r;}
        if(ecu==TCU&&sid==0x22&&id==0x01A4){byte[] r=ok(q,37);int t=lim(70+s.pedal*0.6,400);w(r,29,t);w(r,31,t+6);w(r,9,lim(s.gear%2==1?s.rpm*10:0,65000));w(r,11,lim(s.gear>0&&s.gear%2==0?s.rpm*10:0,65000));return r;}
        if(ecu==TCU&&sid==0x22&&id==0x01A5){byte[] r=ok(q,37);r[3+24]=(byte)s.odd;r[3+25]=(byte)s.even;return r;}
        if(ecu==BCM&&sid==0x22&&id==0xC00B){byte[] r=ok(q,23);for(int i=0;i<4;i++){r[3+4+4*i]=(byte)0xad;r[3+5+4*i]=(byte)(50+27+i);}return r;}
        return new byte[]{0x7f,q[0],0x31};
    }
    private static byte[] ok(byte[] q,int size,int... d){
        byte[] r=new byte[Math.max(size,q.length+d.length)];r[0]=(byte)(q[0]+0x40);System.arraycopy(q,1,r,1,q.length-1);
        for(int i=0;i<d.length;i++)r[q.length+i]=(byte)d[i];return r;}
    private static void w(byte[] r,int at,int v){r[3+at]=(byte)(v>>8);r[3+at+1]=(byte)v;}
}
