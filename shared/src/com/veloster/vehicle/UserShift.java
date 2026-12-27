package com.veloster.vehicle;

/** One trigger per measured DCT upshift. All timers are in rendered audio seconds. */
final class UserShift {
    static final int WHINE=0,RALLY=1,V8=2;
    private static final double[][] RPM={{.25,.40,.60,.80,1},{.35,.55,.75,.90,1},{.30,.50,.70,.85,1}};
    private static final double[] LOAD={0,.40,.60,.75,.90,1};
    private final double[] curve;
    private final double[] times=new double[64],revs=new double[64],pedals=new double[64];
    private double now,seen; private int count,head,prior;
    private boolean gap;
    boolean up,down; double gain,peak,load;
    UserShift(int voice){curve=RPM[voice];}
    static boolean finite(double x){return !Double.isInfinite(x)&&!Double.isNaN(x);}
    void reset(){prior=count=head=0;up=down=gap=false;gain=load=peak=0;}
    void advance(double seconds){now+=seconds;}
    private static double interp(double[] table,double x){
        if(x>=table.length-1)return table[table.length-1];
        if(x<=0)return table[0];
        int i=(int)x;return table[i]+(table[i+1]-table[i])*(x-i);
    }
    void input(double rpm,double pedal,int gear,boolean enabled,double speed){
        up=down=false;gain=0;
        if(!enabled||!finite(rpm)||rpm<=300||!(speed>0&&speed<=260)||gear==0||gear>7||gear< -1){reset();return;}
        if((gap||gear==-1)&&now-seen>.300001)reset();
        gap=gear==-1;if(gap)return;
        up=prior!=0&&gear>prior;down=prior!=0&&gear<prior;
        double current=finite(pedal)?Math.max(0,Math.min(1,pedal)):0;
        peak=rpm;load=current;
        if(up){
            for(int k=1;k<=count;k++){
                int j=(head-k)&63;double age=now-times[j];if(age>.200001)break;
                peak=Math.max(peak,revs[j]);
                load=Math.max(load,pedals[j]*Math.min(1,Math.max(0,(.20-age)/.10)));
            }
            if(peak>=1000)gain=interp(curve,(peak-1000)/500)*interp(LOAD,load*10);
        }
        if(up||down)count=0;
        prior=gear;seen=now;times[head]=now;revs[head]=rpm;pedals[head]=current;
        head=(head+1)&63;if(count<64)count++;
    }
}
