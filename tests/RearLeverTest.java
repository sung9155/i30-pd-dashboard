package com.veloster.vehicle;

/** 후방 보기: speed and lever as the gate reads them, per car: each car's own hscan slots, a manual's neutral, and what is not known. */
public final class RearLeverTest {
    static int checks;
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static byte[] b(int... v){byte[] r=new byte[v.length];for(int i=0;i<v.length;i++)r[i]=(byte)v[i];return r;}
    static void lever(Telemetry t,int slot,int code,int n,long at){t.hscanPd(0xc7,CarModel.current().slot(slot),b(0,code,0x70,0,0,0,0,n),at);}
    public static void main(String[] a){
        String was=CarModel.current().product;
        try{
            // the lever's slot in each car's own numbering (CarModel): all of them come out as the same letter
            Object[][] cars={{"pd_kr",0x1d},{"ad_kr",0x1d},{"js_kr",0x1d},{"lffl_kr",0x1a},{"adpe_kr",0x5e},{"ig_kr",0x1c},{"os_kr",0x1c},{"os19_kr",0x1c},{"tlfl_kr",0x5e},{"qx_kr",0x5e},{"tm_kr",0x5e},{"ig19_kr",0x5e},{"vf_kr",0x1c},{"vfsd_kr",0x1c},{"nc18_kr",0x1a},{"lfflhev_kr",0x24},{"lfflphev_kr",0x24},{"aehev_kr",0x20},{"aephev_kr",0x21},{"ighev_kr",0x20},{"ighev19_kr",0x20}};
            for(Object[] c:cars){CarModel.use((String)c[0]);Telemetry t=new Telemetry();int slot=(Integer)c[1];
                check(t.lever(1000)==0,c[0]+": nothing heard");
                lever(t,slot,0,1,1000);check(t.lever(1000)==(CarModel.current().slot(slot)<256?0:'P'),c[0]+": one P frame may be a manual's frozen slot; the i40's and the hybrids' gearbox sends this one itself");
                for(int i=2;i<6;i++)lever(t,slot,0,i,1000+i);check(t.lever(1010)=='P',c[0]+": P from a live lever");
                int[][] codes={{5,'D'},{6,'N'},{7,'R'},{8,'D'},{0,'P'}};int n=6;
                for(int[] k:codes){lever(t,slot,k[0],n++,1100);check(t.lever(1100)==k[1],c[0]+": code "+k[0]+" is "+(char)k[1]);}
                check(t.lever(1100+Telemetry.FAST_STALE_MS+1)==0,c[0]+": the slot fell silent: not known");
                lever(t,slot,0,n++,5000);t.rearView(1);check(t.lever(5000)=='R',c[0]+": the stock rear view is on");t.rearView(0);check(t.lever(5000)=='P',c[0]+": and off");
            }
            // a manual: LVR12 frozen at P is never P
            CarModel.use("pd_kr");Telemetry m=new Telemetry();
            for(int i=0;i<60;i++)lever(m,0x1d,0,0,1000+i);
            check(m.profile().trans==VehicleProfile.Trans.MT&&m.lever(1060)=='?',"a frozen lever: a manual, its gear not known");
            // its neutral: engine running, the clutch up, standing still; the clutch pressed (as before every R) is not known at once
            long t=2000;m.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),t);m.hscanPd(0xc7,0x02,b(0,0,0,0),t);
            m.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t);m.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t+=10);
            m.hscanPd(0xc7,0x08,b(0,0,0x80,0x0c,0,0,0,0),t+=10);m.hscanPd(0xc7,0x08,b(0,0,0x80,0x0c,0,0,0,0),t+=400);
            check(m.lever(t)=='N'&&m.sample(7,t).value==0,"a manual in neutral, clutch up");
            m.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t+=10);
            check(m.lever(t)=='?',"the clutch pressed: not neutral any more");
            m.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,14<<2,0),t+=10);check(m.lever(t)=='R',"a manual's R from the engine ECU, at once");
            // out of R with the clutch still down, rolling: the gear on the screen stays R, the lever does not
            m.hscanPd(0xc7,0x02,b(0,10,0,0),t+=10);m.hscanPd(0xc7,0x08,b(0,0,0x80,0x0c,0,0,0,0),t+=10);check(m.sample(8,t).value==14&&m.lever(t)=='R',"in R");
            m.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),t+=10);for(int i=0;i<9;i++)m.hscanPd(0xc7,0x08,b(0,0,0x80,0x0c,0,0,0,0),t+=100);m.hscanPd(0xc7,0x02,b(0,10,0,0),t);
            check(m.sample(8,t).value==14&&m.lever(t)=='?',"R is over, the clutch down");
            m.rearView(1);check(m.lever(t)=='R',"the stock rear view");m.rearView(0);check(m.lever(t)=='?',"and off");
        }finally{CarModel.use(was);}
        System.out.println("PASS: "+checks+" rear view lever checks");
    }
}
